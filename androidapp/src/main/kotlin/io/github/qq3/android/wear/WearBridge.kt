package io.github.qq3.android.wear

import android.content.Context
import android.util.Log
import com.xiaomi.xms.wearable.Wearable
import com.xiaomi.xms.wearable.auth.AuthApi
import com.xiaomi.xms.wearable.auth.Permission
import com.xiaomi.xms.wearable.message.MessageApi
import com.xiaomi.xms.wearable.message.OnMessageReceivedListener
import com.xiaomi.xms.wearable.node.NodeApi
import com.xiaomi.xms.wearable.service.OnServiceConnectionListener
import com.xiaomi.xms.wearable.service.ServiceApi
import io.github.qq3.shared.AirTemperature
import io.github.qq3.shared.CommandOutcome
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.QQ3Repository
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.WearBridgeGate
import io.github.qq3.shared.WearControlPasswordStore
import io.github.qq3.shared.WindowMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * 手环 / 手表 ↔ 手机的 interconnect 桥接层。
 *
 * 协议（JSON）：
 * - 手环 → 手机：{v:1,id,t:"ping"|"snapshot"|"cmd",action?,temp?}
 * - 手机 → 手环：{v:1,id,t:"pong"|"snapshot"|"result",ok,...}
 * - 大包按 {t:"c",id,i,s,d} 分片，两端口径一致。
 *
 * 安全边界：
 * - 只接受同包名、同签名的快应用消息（由小米 SDK 保证）；
 * - 不向手环下发会话 token、控制密码；
 * - 车控走现有 [QQ3Repository]，保留「不自动重发、Uncertain 不猜」语义；
 * - 手机应用锁开启且锁定时拒绝请求。
 */
class WearBridge(
    private val context: Context,
    private val repo: QQ3Repository,
    private val scope: CoroutineScope,
) {
    private val nodeApi: NodeApi = Wearable.getNodeApi(context)
    private val messageApi: MessageApi = Wearable.getMessageApi(context)
    private val authApi: AuthApi = Wearable.getAuthApi(context)
    private val serviceApi: ServiceApi = Wearable.getServiceApi(context)
    private val commandMutex = Mutex()
    private val sendMutex = Mutex()
    private val chunks = ConcurrentHashMap<String, ChunkBuffer>()

    @Volatile
    private var nodeId: String? = null

    @Volatile
    private var serviceConnected: Boolean = false

    @Volatile
    private var listenerRegistered: Boolean = false

    @Volatile
    private var lastPermissionRequestAt: Long = 0L

    private var cachedVin: String? = null
    private var cachedVehicleName: String? = null

    private val serviceListener = object : OnServiceConnectionListener {
        override fun onServiceConnected() {
            serviceConnected = true
            Log.d(TAG, "wear service connected")
            refreshNode()
        }

        override fun onServiceDisconnected() {
            serviceConnected = false
            listenerRegistered = false
            Log.d(TAG, "wear service disconnected")
        }
    }

    private val messageListener = OnMessageReceivedListener { _, message ->
        try {
            val text = String(message, Charsets.UTF_8)
            Log.d(TAG, "recv ${text.length} chars")
            onRawMessage(text)
        } catch (e: Exception) {
            Log.w(TAG, "message parse failed", e)
        }
    }

    fun start() {
        runCatching {
            serviceApi.registerServiceConnectionListener(serviceListener)
        }.onFailure { Log.w(TAG, "register service listener failed", it) }

        scope.launch {
            while (isActive) {
                refreshNode()
                delay(15_000)
            }
        }
    }

    fun ensureStarted() {
        refreshNode()
    }

    fun stop() {
        runCatching {
            serviceApi.unregisterServiceConnectionListener(serviceListener)
        }
        nodeId?.let { id ->
            runCatching { messageApi.removeListener(id) }
        }
    }

    private fun refreshNode() {
        nodeApi.connectedNodes
            .addOnSuccessListener { nodes ->
                val node = nodes.firstOrNull() ?: return@addOnSuccessListener
                val id = node.id
                val oldId = nodeId
                if (id != oldId) {
                    if (oldId != null) {
                        runCatching { messageApi.removeListener(oldId) }
                    }
                    nodeId = id
                    listenerRegistered = false
                }
                ensurePermission(id)
                if (!listenerRegistered) {
                    messageApi.addListener(id, messageListener)
                        .addOnSuccessListener {
                            listenerRegistered = true
                            Log.d(TAG, "message listener registered for $id")
                        }
                        .addOnFailureListener { Log.w(TAG, "addListener failed", it) }
                }
            }
            .addOnFailureListener { Log.w(TAG, "getConnectedNodes failed", it) }
    }

    private fun ensurePermission(id: String) {
        authApi.checkPermissions(id, arrayOf(Permission.DEVICE_MANAGER, Permission.NOTIFY))
            .addOnSuccessListener { granted ->
                val deviceManager = granted.getOrNull(0) == true
                if (!deviceManager) {
                    val now = System.currentTimeMillis()
                    if (now - lastPermissionRequestAt > PERMISSION_RETRY_MS) {
                        lastPermissionRequestAt = now
                        authApi.requestPermission(
                            id,
                            Permission.DEVICE_MANAGER,
                            Permission.NOTIFY,
                        )
                            .addOnSuccessListener {
                                Log.d(TAG, "wear permission requested")
                            }
                            .addOnFailureListener {
                                Log.w(TAG, "wear permission request failed", it)
                            }
                    }
                }
            }
            .addOnFailureListener { Log.w(TAG, "checkPermissions failed", it) }
    }

    private fun onRawMessage(text: String) {
        val obj = JSONObject(text)
        if (obj.optString("t") == "c") {
            val id = obj.optString("id")
            val total = obj.optInt("i")
            val index = obj.optInt("s")
            val data = obj.optString("d")
            if (id.isBlank() || total <= 0 || index !in 0 until total) return
            val buffer = chunks[id] ?: ChunkBuffer(total).also { chunks[id] = it }
            buffer.put(index, data)
            if (buffer.complete()) {
                chunks.remove(id)
                handleMessage(JSONObject(buffer.join()))
            }
            return
        }
        handleMessage(obj)
    }

    private fun handleMessage(obj: JSONObject) {
        val id = obj.optString("id")
        val type = obj.optString("t")
        scope.launch {
            try {
                when (type) {
                    "ping" -> send(
                        id,
                        JSONObject()
                            .put("v", PROTOCOL_VERSION)
                            .put("id", id)
                            .put("t", "pong")
                            .put("ok", true),
                    )
                    "snapshot" -> handleSnapshot(id)
                    "cmd" -> handleCommand(id, obj)
                    else -> sendError(id, type, "未知请求")
                }
            } catch (e: Exception) {
                Log.e(TAG, "handle $type failed", e)
                sendError(id, type, "手机端处理失败")
            }
        }
    }

    private fun handleSnapshot(id: String) {
        val error = readyError()
        if (error != null) {
            sendError(id, "snapshot", error)
            return
        }
        val snapshot = repo.readSnapshot(resolveVin())
        send(
            id,
            JSONObject()
                .put("v", PROTOCOL_VERSION)
                .put("id", id)
                .put("t", "snapshot")
                .put("ok", true)
                .put("data", snapshotJson(snapshot)),
        )
    }

    private fun handleCommand(id: String, obj: JSONObject) {
        val action = obj.optString("action")
        val temp = if (obj.has("temp") && !obj.isNull("temp")) obj.optInt("temp") else null

        scope.launch {
            try {
                val outcome = commandMutex.withLock {
                    val error = readyError()
                    if (error != null) {
                        return@withLock CommandOutcome.Failed("", "not-ready", error)
                    }
                    val vin = resolveVin()
                    when (action) {
                        "lock" -> repo.submit(vin, ControlAction.LOCK)
                        "unlock" -> repo.submit(vin, ControlAction.UNLOCK)
                        "window_close" -> repo.submit(vin, ControlAction.WINDOW_CLOSE)
                        "window_vent" -> repo.submit(vin, ControlAction.WINDOW_VENT)
                        "window_open" -> repo.submit(vin, ControlAction.WINDOW_OPEN)
                        "air_off" -> repo.submit(vin, ControlAction.AIR_OFF)
                        "air_on" -> repo.turnOnAir(
                            vin,
                            (temp ?: AirTemperature.DEFAULT)
                                .coerceIn(AirTemperature.LO, AirTemperature.HI),
                        )
                        "air_temp" -> if (temp == null) {
                            CommandOutcome.Failed("", "invalid-input", "缺少空调温度")
                        } else {
                            repo.turnOnAir(
                                vin,
                                temp.coerceIn(AirTemperature.LO, AirTemperature.HI),
                            )
                        }
                        "find_car" -> {
                            val password = WearControlPasswordStore(context).load()
                            if (password.isNullOrBlank()) {
                                CommandOutcome.Failed(
                                    "",
                                    "password-missing",
                                    "请先在手机端「我的 → 手环 / 手表远控」设置控制密码",
                                )
                            } else {
                                repo.submit(vin, ControlAction.FIND_CAR, password)
                            }
                        }
                        else -> CommandOutcome.Failed("", "unsupported", "不支持的动作")
                    }
                }
                sendResult(id, action, outcome)
            } catch (e: Exception) {
                Log.e(TAG, "command $action failed", e)
                sendError(id, "cmd", "手机端处理失败")
            }
        }
    }

    private fun readyError(): String? = when {
        WearBridgeGate.isBlocked() -> "手机应用已锁定，请先解锁"
        !repo.hasSession() -> "请先在手机端登录 QQ3 远控"
        else -> null
    }

    private fun resolveVin(): String {
        cachedVin?.let { return it }
        val vehicle = repo.discoverVehicles().firstOrNull()
            ?: throw IllegalStateException("账号下未发现车辆")
        cachedVehicleName = vehicle.name ?: vehicle.model
        return vehicle.vin.also { cachedVin = it }
    }

    private fun snapshotJson(snapshot: VehicleSnapshot): JSONObject = JSONObject().apply {
        cachedVehicleName?.let { put("vehicleName", it) }
        snapshot.batteryPercent?.let { put("batteryPercent", it) }
        snapshot.rangeKm?.let { put("rangeKm", it) }
        snapshot.batteryTemperature?.let { put("batteryTemperature", it) }
        snapshot.batteryVoltage?.let { put("batteryVoltage", it) }
        snapshot.batteryCurrent?.let { put("batteryCurrent", it) }
        snapshot.batteryPowerKw?.let { put("batteryPowerKw", it) }
        snapshot.doorLocked?.let { put("doorLocked", it) }
        put(
            "windowMode",
            when (snapshot.windowMode) {
                WindowMode.Closed -> "closed"
                WindowMode.Vent -> "vent"
                WindowMode.Open -> "open"
                WindowMode.Transition -> "transition"
                WindowMode.Unknown -> "unknown"
            },
        )
        snapshot.airOn?.let { put("airOn", it) }
        snapshot.airTemperature?.let { put("airTemperature", it) }
        snapshot.online?.let { put("online", it) }
        snapshot.charging?.let { put("charging", it) }
        snapshot.parking?.let { put("parking", it) }
        snapshot.dataTime?.let { put("dataTime", it) }
    }

    private fun sendResult(id: String, action: String, outcome: CommandOutcome) {
        val status: String
        val message: String
        when (outcome) {
            is CommandOutcome.Success -> {
                status = "success"
                message = "已执行"
            }
            is CommandOutcome.Pending -> {
                status = "pending"
                message = "已受理，等待车端确认"
            }
            is CommandOutcome.Failed -> {
                status = "failed"
                message = outcome.reason.ifBlank {
                    outcome.code.ifBlank { "操作失败" }
                }
            }
            is CommandOutcome.Uncertain -> {
                status = "uncertain"
                message = "结果不确定：${outcome.message}，请稍后刷新确认"
            }
        }
        send(
            id,
            JSONObject()
                .put("v", PROTOCOL_VERSION)
                .put("id", id)
                .put("t", "result")
                .put("ok", true)
                .put("status", status)
                .put("action", action)
                .put("message", message),
        )
    }

    private fun sendError(id: String, requestType: String, message: String) {
        val obj = JSONObject()
            .put("v", PROTOCOL_VERSION)
            .put("id", id)
            .put("ok", false)
        if (requestType == "cmd") {
            obj.put("t", "result").put("status", "failed").put("message", message)
        } else {
            obj.put("t", requestType.ifBlank { "error" }).put("error", message)
        }
        send(id, obj)
    }

    private fun send(id: String, obj: JSONObject) {
        val node = nodeId ?: return
        val text = obj.toString()
        scope.launch {
            sendMutex.withLock {
                val parts = if (text.length <= MAX_MESSAGE_CHARS) {
                    listOf(text)
                } else {
                    text.chunked(MAX_MESSAGE_CHARS)
                }
                parts.forEachIndexed { index, part ->
                    val payload = if (parts.size == 1) {
                        part
                    } else {
                        JSONObject()
                            .put("t", "c")
                            .put("id", id)
                            .put("i", parts.size)
                            .put("s", index)
                            .put("d", part)
                            .toString()
                    }
                    sendRaw(node, payload)
                    if (index < parts.size - 1) delay(60)
                }
            }
        }
    }

    private fun sendRaw(node: String, text: String) {
        try {
            messageApi.sendMessage(node, text.toByteArray(Charsets.UTF_8))
                .addOnSuccessListener { Log.d(TAG, "sent ${text.length} chars") }
                .addOnFailureListener { Log.w(TAG, "sendMessage failed", it) }
        } catch (e: Exception) {
            Log.w(TAG, "sendMessage threw", e)
        }
    }

    private class ChunkBuffer(private val total: Int) {
        private val parts = arrayOfNulls<String>(total)

        @Synchronized
        fun put(index: Int, data: String) {
            if (index in 0 until total) parts[index] = data
        }

        @Synchronized
        fun complete(): Boolean = parts.all { it != null }

        @Synchronized
        fun join(): String = parts.joinToString("") { it ?: "" }
    }

    private companion object {
        const val TAG = "QQ3Wear"
        const val PROTOCOL_VERSION = 1
        const val MAX_MESSAGE_CHARS = 100
        const val PERMISSION_RETRY_MS = 60_000L
    }
}
