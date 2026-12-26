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
import io.github.qq3.shared.CommandHistoryStore
import io.github.qq3.shared.CommandOutcome
import io.github.qq3.shared.CommandRecordOutcome
import io.github.qq3.shared.CommandSource
import io.github.qq3.shared.recordReason
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.DiagLog
import io.github.qq3.shared.QQ3Repository
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.WearBridgeGate
import io.github.qq3.shared.WearControlPasswordStore
import io.github.qq3.shared.WindowMode
import io.github.qq3.shared.recordOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
    /** 手机端指令历史库：穿戴端下发的指令同样记一条，来源标记为 WEAR。 */
    private val historyStore = CommandHistoryStore(context)

    @Volatile
    private var nodeId: String? = null

    @Volatile
    private var serviceConnected: Boolean = false

    private val listenerLock = Any()

    /** 当前正在注册或已注册监听的节点 id（避免并发重复 addListener）。 */
    private var listenerNodeId: String? = null

    /** 已确认注册成功的节点 id。 */
    private var registeredNodeId: String? = null

    @Volatile
    private var lastPermissionRequestAt: Long = 0L

    private val recentRequestsLock = Any()
    private val recentRequests = LinkedHashMap<String, Long>()

    private var cachedVin: String? = null
    private var cachedVehicleName: String? = null

    private val serviceListener = object : OnServiceConnectionListener {
        override fun onServiceConnected() {
            serviceConnected = true
            logI("wear service connected")
            refreshNode()
        }

        override fun onServiceDisconnected() {
            serviceConnected = false
            synchronized(listenerLock) {
                listenerNodeId = null
                registeredNodeId = null
            }
            logI("wear service disconnected")
        }
    }

    private val messageListener = OnMessageReceivedListener { _, message ->
        try {
            val text = String(message, Charsets.UTF_8)
            logI("recv ${text.length} chars")
            onRawMessage(text)
        } catch (e: Exception) {
            logW("message parse failed", e)
        }
    }

    fun start() {
        runCatching {
            serviceApi.registerServiceConnectionListener(serviceListener)
        }.onFailure { logW("register service listener failed", it) }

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
        (nodeId ?: registeredNodeId)?.let { id ->
            runCatching { messageApi.removeListener(id) }
        }
        synchronized(listenerLock) {
            listenerNodeId = null
            registeredNodeId = null
        }
    }

    private fun refreshNode() {
        nodeApi.connectedNodes
            .addOnSuccessListener { nodes ->
                val node = nodes.firstOrNull() ?: return@addOnSuccessListener
                val id = node.id
                var oldId: String? = null
                synchronized(listenerLock) {
                    if (nodeId != id) {
                        oldId = nodeId
                        nodeId = id
                        listenerNodeId = null
                        registeredNodeId = null
                    }
                }
                oldId?.let { runCatching { messageApi.removeListener(it) } }
                ensurePermission(id)
                ensureMessageListener(id)
            }
            .addOnFailureListener { logW("getConnectedNodes failed", it) }
    }

    /**
     * 同一个节点只注册一次消息监听。
     *
     * `refreshNode` 会被启动循环、服务连接回调和 `ensureStarted` 并发调用；
     * 以前只在 addListener 的成功回调里置位，回调回来前会重复注册，
     * 导致同一条穿戴端消息被处理多次（例如一次点击重复下发多条车控）。
     */
    private fun ensureMessageListener(id: String) {
        var oldIdToRemove: String? = null
        synchronized(listenerLock) {
            if (nodeId != id) return
            if (listenerNodeId == id) return
            oldIdToRemove = registeredNodeId?.takeIf { it != id }
            listenerNodeId = id
        }
        oldIdToRemove?.let { runCatching { messageApi.removeListener(it) } }
        messageApi.addListener(id, messageListener)
            .addOnSuccessListener {
                synchronized(listenerLock) {
                    if (nodeId == id && listenerNodeId == id) {
                        registeredNodeId = id
                        logI("message listener registered for $id")
                    }
                }
            }
            .addOnFailureListener {
                synchronized(listenerLock) {
                    if (listenerNodeId == id) listenerNodeId = null
                }
                logW("addListener failed", it)
            }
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
                                logI("wear permission requested")
                            }
                            .addOnFailureListener {
                                logW("wear permission request failed", it)
                            }
                    }
                }
            }
            .addOnFailureListener { logW("checkPermissions failed", it) }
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
        if (isDuplicateRequest(obj)) {
            logI("ignore duplicate $type id=${id.take(16)}")
            return
        }
        logI("处理请求 type=$type id=${id.take(16)}")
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
                    else -> {
                        logW("未知请求 type=$type")
                        sendError(id, type, "未知请求")
                    }
                }
            } catch (e: Exception) {
                logE("handle $type failed", e)
                sendError(id, type, "手机端处理失败")
            }
        }
    }

    /**
     * 同一请求被重复投递时只处理一次。
     *
     * 穿戴端每次操作都会生成新的请求 id；重复回调/重复投递会在极短时间内
     * 到达同一 id + 同一类型/动作，因此用短 TTL 缓存兜底，避免重复下发车控。
     */
    private fun isDuplicateRequest(obj: JSONObject): Boolean {
        val id = obj.optString("id")
        if (id.isBlank()) return false
        val key = listOf(
            id,
            obj.optString("t"),
            obj.optString("action"),
            obj.optString("temp"),
        ).joinToString("|")
        val now = System.currentTimeMillis()
        synchronized(recentRequestsLock) {
            val iterator = recentRequests.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (now - entry.value > REQUEST_DEDUPE_TTL_MS) iterator.remove()
            }
            val previous = recentRequests[key]
            if (previous != null && now - previous <= REQUEST_DEDUPE_TTL_MS) return true
            recentRequests[key] = now
            while (recentRequests.size > MAX_RECENT_REQUESTS) {
                val oldest = recentRequests.entries.iterator()
                if (oldest.hasNext()) {
                    oldest.next()
                    oldest.remove()
                } else {
                    break
                }
            }
        }
        return false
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
        val label = labelFor(action, temp)
        logI("穿戴指令 action=$action temp=${temp ?: "-"} label=$label")

        scope.launch {
            var recorded = false
            try {
                var vin = ""
                val outcome = commandMutex.withLock {
                    val error = readyError()
                    if (error != null) {
                        return@withLock CommandOutcome.Failed("", "not-ready", error)
                    }
                    vin = resolveVin()
                    when (action) {
                        "lock" -> repo.submit(
                            vin,
                            ControlAction.LOCK,
                            waitMillis = QQ3Repository.WAIT_ACCEPTED_ONLY,
                        )
                        "unlock" -> repo.submit(
                            vin,
                            ControlAction.UNLOCK,
                            waitMillis = QQ3Repository.WAIT_ACCEPTED_ONLY,
                        )
                        "window_close" -> repo.submit(
                            vin,
                            ControlAction.WINDOW_CLOSE,
                            waitMillis = QQ3Repository.WAIT_ACCEPTED_ONLY,
                        )
                        "window_vent" -> repo.submit(
                            vin,
                            ControlAction.WINDOW_VENT,
                            waitMillis = QQ3Repository.WAIT_ACCEPTED_ONLY,
                        )
                        "window_open" -> repo.submit(
                            vin,
                            ControlAction.WINDOW_OPEN,
                            waitMillis = QQ3Repository.WAIT_ACCEPTED_ONLY,
                        )
                        "air_off" -> repo.submit(
                            vin,
                            ControlAction.AIR_OFF,
                            waitMillis = QQ3Repository.WAIT_ACCEPTED_ONLY,
                        )
                        "air_on" -> repo.turnOnAir(
                            vin,
                            (temp ?: AirTemperature.DEFAULT)
                                .coerceIn(AirTemperature.LO, AirTemperature.HI),
                            waitMillis = QQ3Repository.WAIT_ACCEPTED_ONLY,
                        )
                        "air_temp" -> if (temp == null) {
                            CommandOutcome.Failed("", "invalid-input", "缺少空调温度")
                        } else {
                            repo.turnOnAir(
                                vin,
                                temp.coerceIn(AirTemperature.LO, AirTemperature.HI),
                                waitMillis = QQ3Repository.WAIT_ACCEPTED_ONLY,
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
                                repo.submit(
                                    vin,
                                    ControlAction.FIND_CAR,
                                    password,
                                    waitMillis = QQ3Repository.WAIT_ACCEPTED_ONLY,
                                )
                            }
                        }
                        else -> CommandOutcome.Failed("", "unsupported", "不支持的动作")
                    }
                }
                val recordId = recordHistory(label, outcome)
                recorded = true
                logI("穿戴指令结果 action=$action -> ${outcomeSummary(outcome)}")
                val acceptedSent = sendResult(id, action, outcome)
                // 受理即回执：后台继续等车端最终结果，拿到成功/明确失败后再补发一条。
                if (outcome is CommandOutcome.Pending && outcome.seq.isNotBlank() && vin.isNotBlank()) {
                    awaitFinalReceipt(id, action, label, vin, outcome.seq, acceptedSent, recordId)
                }
            } catch (e: Exception) {
                if (!recorded) {
                    runCatching {
                        historyStore.append(
                            label,
                            CommandRecordOutcome.Uncertain,
                            CommandSource.WEAR,
                            reason = "手机端处理失败",
                        )
                    }
                }
                logE("command $action failed", e)
                sendError(id, "cmd", "手机端处理失败")
            }
        }
    }

    /**
     * 穿戴端动作名 → 与手机端一致的指令显示名。
     *
     * 空调类记录带目标温度，与手机端「空调 25℃」的口径一致；
     * 未知动作退化为协议里的原始动作名，不编造含义。
     */
    private fun labelFor(action: String, temp: Int?): String = when (action) {
        "lock" -> ControlAction.LOCK.label
        "unlock" -> ControlAction.UNLOCK.label
        "window_close" -> ControlAction.WINDOW_CLOSE.label
        "window_vent" -> ControlAction.WINDOW_VENT.label
        "window_open" -> ControlAction.WINDOW_OPEN.label
        "air_off" -> ControlAction.AIR_OFF.label
        "air_on" -> "空调 ${
            (temp ?: AirTemperature.DEFAULT).coerceIn(AirTemperature.LO, AirTemperature.HI)
        }℃"
        "air_temp" -> temp?.let {
            "空调 ${it.coerceIn(AirTemperature.LO, AirTemperature.HI)}℃"
        } ?: "空调温度"
        "find_car" -> ControlAction.FIND_CAR.label
        else -> action.ifBlank { "未知指令" }
    }

    /** 写入一条来源为穿戴端的指令记录（失败 / 未知时连同原因）；失败不影响车控本身。 */
    private fun recordHistory(label: String, outcome: CommandOutcome): Long =
        runCatching {
            historyStore.append(
                label,
                outcome.recordOutcome(),
                CommandSource.WEAR,
                reason = outcome.recordReason(CommandSource.WEAR),
            )
        }.getOrDefault(-1L)

    /** 两段回执拿到最终结果后，回填同一行记录的结果与原因。 */
    private fun updateHistory(recordId: Long, outcome: CommandOutcome) {
        if (recordId <= 0L) return
        runCatching {
            historyStore.updateOutcome(
                recordId,
                outcome.recordOutcome(),
                outcome.recordReason(CommandSource.WEAR),
            )
        }
    }

    private fun awaitFinalReceipt(
        id: String,
        action: String,
        label: String,
        vin: String,
        seq: String,
        acceptedSent: Job?,
        recordId: Long,
    ) {
        scope.launch {
            try {
                // 保证「已下发」先于后续最终结果送达穿戴端。
                acceptedSent?.join()
                val outcome = repo.waitReceipt(vin, seq, action, FINAL_RECEIPT_WAIT_MS)
                logI("最终回执 action=$action -> ${outcomeSummary(outcome)}")
                when (outcome) {
                    is CommandOutcome.Success,
                    is CommandOutcome.Uncertain -> {
                        sendResult(id, action, outcome)
                        updateHistory(recordId, outcome)
                    }
                    is CommandOutcome.Failed -> {
                        // 只有服务端明确回执的失败才补发；网络异常不作为「明确失败」打扰用户。
                        if (outcome.code.isNotBlank()) {
                            sendResult(id, action, outcome)
                            updateHistory(recordId, outcome)
                        }
                    }
                    // 超时仍未知：初始的「已下发」已经提示过，不再重复。
                    is CommandOutcome.Pending -> Unit
                }
            } catch (e: Exception) {
                logW("await receipt for $action ($label) failed", e)
            }
        }
    }

    private fun outcomeSummary(outcome: CommandOutcome): String = when (outcome) {
        is CommandOutcome.Success -> "成功"
        is CommandOutcome.Pending -> "已受理待回执 seq尾号=${outcome.seq.takeLast(8)}"
        is CommandOutcome.Failed -> "失败 code=${outcome.code.ifBlank { "—" }} ${outcome.reason.take(80)}"
        is CommandOutcome.Uncertain -> "不确定 ${outcome.message.take(80)}"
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
        // 休眠期间不上报旧温度；穿戴端收不到该字段时显示「--」
        snapshot.currentBatteryTemperature?.let { put("batteryTemperature", it) }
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

    private fun sendResult(id: String, action: String, outcome: CommandOutcome): Job? {
        val status: String
        val message: String
        when (outcome) {
            is CommandOutcome.Success -> {
                status = "success"
                message = "已执行"
            }
            is CommandOutcome.Pending -> {
                status = "pending"
                message = "已下发，等待车端确认"
            }
            is CommandOutcome.Failed -> {
                status = "failed"
                message = when {
                    outcome.code == "A00082" -> "车辆正在执行上一条指令，请稍后重试"
                    outcome.reason.isNotBlank() -> outcome.reason
                    outcome.code.isNotBlank() -> outcome.code
                    else -> "操作失败"
                }
            }
            is CommandOutcome.Uncertain -> {
                status = "uncertain"
                message = "结果不确定：${outcome.message}，请稍后刷新确认"
            }
        }
        return send(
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

    private fun send(id: String, obj: JSONObject): Job? {
        val node = nodeId ?: return null
        val text = obj.toString()
        return scope.launch {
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
                .addOnSuccessListener { logI("sent ${text.length} chars") }
                .addOnFailureListener { logW("sendMessage failed", it) }
        } catch (e: Exception) {
            logW("sendMessage threw", e)
        }
    }

    /** logcat 与诊断日志双写；诊断日志导出后可在「我的」页清理。 */
    private fun logI(message: String) {
        Log.d(TAG, message)
        DiagLog.info(TAG, message)
    }

    private fun logW(message: String, t: Throwable? = null) {
        Log.w(TAG, message, t)
        DiagLog.warn(TAG, message + (t?.let { " (${it.javaClass.simpleName})" } ?: ""))
    }

    private fun logE(message: String, t: Throwable? = null) {
        Log.e(TAG, message, t)
        DiagLog.error(TAG, message + (t?.let { " (${it.javaClass.simpleName})" } ?: ""))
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
        const val FINAL_RECEIPT_WAIT_MS = 30_000L
        const val REQUEST_DEDUPE_TTL_MS = 5_000L
        const val MAX_RECENT_REQUESTS = 128
    }
}
