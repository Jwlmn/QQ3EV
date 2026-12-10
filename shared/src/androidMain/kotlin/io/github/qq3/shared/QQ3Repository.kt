package io.github.qq3.shared

import io.github.cheryvehiclesdk.CheryClient
import io.github.cheryvehiclesdk.CheryException
import io.github.cheryvehiclesdk.CommandResult
import io.github.cheryvehiclesdk.CommandTicket
import io.github.cheryvehiclesdk.Config
import io.github.cheryvehiclesdk.Session
import org.json.JSONArray
import org.json.JSONObject

/**
 * 凭据存储抽象。
 *
 * 实现见 `KeystoreSessionStore`（AES-GCM + Android Keystore）。
 * 绝不把会话写进普通文件或日志。
 */
interface SessionStore {
    fun load(): String?
    fun save(json: String)
    fun clear()
}

/**
 * QQ3 远控仓库。
 *
 * 这里封装了三处 QQ3 特有、上游 SDK 默认路径走不通的地方：
 *
 * 1. **车辆发现**：QQ3 不在 BFF `car-manage/list` 里（实测返回 0 辆），
 *    必须用 QQ 专用接口 `myCarList`。
 * 2. **权限查询**：`permissions(vin)` 内部走 BFF 列表，对 QQ3 必然抛
 *    `ValueError: Choose one bound vehicle by VIN`。需改用显式 VIN 入口
 *    并显式传 `vehicleTypeId=0, authType=[1]`（实测可用）。
 * 3. **登录流程**：图片验证码绑定 WAF cookie，且每次调用都会换新图，
 *    因此取图→提交必须在同一个 client 实例内完成。
 *
 * 所有控制方法都要求调用方显式触发；本类不做任何自动重发。
 */
class QQ3Repository(
    private val store: SessionStore,
    config: Config = Config.bundled(),
    /**
     * 行程本地库。为 null 时退化为纯在线模式（不缓存、不落盘）——
     * 这样测试与「用户不想留痕」的场景都能显式关掉。
     */
    val tripStore: TripStore? = null,
) {
    private val client = CheryClient(config)

    // ---------------- 会话 ----------------

    /** 恢复本地会话；返回是否成功。不会发起网络请求。 */
    fun restore(): Boolean {
        val json = store.load() ?: return false
        return try {
            client.importSession(Session.fromJson(json))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun saveSession() {
        store.save(client.exportSession().toJson())
    }

    fun clearSession() {
        client.clearSession()
        store.clear()
    }

    fun hasSession(): Boolean = restore()

    // ---------------- 登录（三步，必须同一实例） ----------------

    /**
     * 第一步：取图片验证码。
     *
     * 返回值是 **data URL**（`data:image/png;base64,...`），调用方需自行解码。
     * 注意每次调用都会生成新图，且绑定当前 client 的 WAF cookie。
     */
    fun fetchImageChallenge(phone: String): String = client.qqImageChallenge(phone)

    /** 第二步：提交图片答案并发送短信（只发一次，不重试）。 */
    fun sendSms(phone: String, imageAnswer: String) = client.sendQQSMS(phone, imageAnswer)

    /** 第三步：短信验证码登录。成功后立即持久化会话。 */
    fun loginWithSms(phone: String, code: String) {
        client.loginQQSMS(phone, code)
        saveSession()
    }

    // ---------------- 车辆 ----------------

    /**
     * 车辆发现，走 QQ 专用接口。
     * 车主账号可自动发现；授权账号可能返回空列表（需手工提供 VIN）。
     */
    fun discoverVehicles(): List<Vehicle> {
        val rows = client.qqVehicles()
        return rows.mapNotNull { row ->
            val vin = row.optString("vinCode").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Vehicle(
                vin = vin,
                name = row.optString("carName").takeIf { it.isNotBlank() },
                model = row.optString("carModel").takeIf { it.isNotBlank() },
                isDefault = row.optInt("isDefault") == 1,
                imageUrl = row.optString("carImageUrl").takeIf { it.isNotBlank() },
            )
        }
    }

    /** 读取车况（只读，不发命令）。 */
    fun readSnapshot(vin: String): VehicleSnapshot {
        // queryNtspVehicle 返回 Any?；车况接口实测是 JSONObject
        val raw = client.queryNtspVehicle(vin, "/asd/v1/rt/data", JSONObject()) as? JSONObject
            ?: error("车况响应格式异常")
        val map = raw.keys().asSequence().associateWith { k -> raw.opt(k) }
        // ⚠️ 临时诊断日志：充电字段单位/枚举未核实，先取一次真实值。
        // 只打印白名单键与匹配到的键名+值，不含 VIN/token/位置。取样后删除。
        diagLogChargeFields(map)
        return VehicleSnapshot.fromRaw(map)
    }

    /** 预约充电原始响应（只读）。 */
    fun readChargePlan(vin: String): JSONObject =
        client.queryNtspVehicle(vin, "/asd/v1/vehicle/charge", JSONObject()) as? JSONObject
            ?: JSONObject()

    /**
     * 读取充电预约，解析为领域对象。
     *
     * 返回 null 表示服务端没有配置任何计划（不是错误）。
     * 服务端字段为字符串（如 "22:00"、"1,2,3,4,5,6,7"），需自行转换。
     */
    fun readChargeSchedule(vin: String): ChargeSchedule? {
        val raw = readChargePlan(vin)
        val plans = raw.optJSONArray("plans") ?: return null
        if (plans.length() == 0) return null
        // 只取第一条：QQ3 实测只有一条计划，SDK 的设置接口也是整条替换语义
        val plan = plans.optJSONObject(0) ?: return null

        val start = plan.optString("chargeStartTime").takeIf { it.isNotBlank() } ?: return null
        val mins = plan.optInt("chargeLongMins", -1)

        // 实测：写入后服务端**可能不再返回 chargeEndTime**（只有 chargeLongMins）。
        // 此时用 开始时间 + 时长 推算，避免误判为「无计划」。
        val end = plan.optString("chargeEndTime").takeIf { it.isNotBlank() }
            ?: mins.takeIf { it > 0 }?.let { formatMinutes((parseMinutes(start) ?: 0) + it) }
            ?: return null

        val days = plan.optString("weekdayArr")
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()

        return ChargeSchedule(
            startTime = start,
            endTime = end,
            weekdays = days.ifEmpty { (1..7).toSet() },
            planEnabled = plan.optString("switchStatus") != "0",
            masterEnabled = raw.optString("chargeSwitchStatus") != "0",
            durationMinutes = mins.takeIf { it >= 0 },
        )
    }

    /**
     * 写入充电预约。
     *
     * 重要语义（来自 SDK 文档）：
     * - 该接口**用传入的一条计划替换**服务端全部预约内容，不做合并。
     * - 结束时间早于开始时间时视为次日。
     * - 相同时间存在全天/零时长歧义，调用方必须先拒绝。
     *
     * 返回前会重新读取一次以确认实际生效内容——「受理」不等于「已写入」。
     */
    fun saveChargeSchedule(vin: String, schedule: ChargeSchedule): ChargeSaveResult {
        val duration = chargeDurationMinutes(schedule.startTime, schedule.endTime)
            ?: return ChargeSaveResult.Rejected("开始与结束时间不能相同")
        if (schedule.weekdays.isEmpty()) {
            return ChargeSaveResult.Rejected("至少选择一个重复日")
        }

        val ticket = try {
            client.setQQChargeSchedule(
                vin = vin,
                start = schedule.startTime,
                end = schedule.endTime,
                weekdays = schedule.weekdays.sorted(),
                enabled = schedule.masterEnabled,
                planEnabled = schedule.planEnabled,
            )
        } catch (e: CheryException) {
            return when (e.kind) {
                "business", "authentication", "http" ->
                    ChargeSaveResult.Failed(e.code, e.message ?: e.kind)
                else -> ChargeSaveResult.Uncertain(e.message ?: "网络结果不确定")
            }
        }

        // 等待回执；超时不推断失败，保留 seq 让用户自行刷新确认
        val outcome = try {
            val result = client.waitForCommand(ticket, 30_000, 3_000)
            when (result.status) {
                "success" -> ChargeSaveResult.Success(ticket.seq, duration)
                "failed" -> ChargeSaveResult.Failed(
                    result.result,
                    result.message.ifBlank { "执行失败（码 ${result.result}）" },
                )
                else -> ChargeSaveResult.Pending(ticket.seq)
            }
        } catch (e: CheryException) {
            return if (e.kind == "timeout" || e.kind == "uncertain")
                ChargeSaveResult.Pending(ticket.seq)
            else
                ChargeSaveResult.Failed(e.code, e.message ?: e.kind)
        } catch (e: Exception) {
            return ChargeSaveResult.Uncertain(e.message ?: "未知错误")
        }

        // 成功后读回验证，确认服务端真的存了。
        // 只比对开始时间与时长：服务端写入后可能不返回 chargeEndTime，
        // 此时 endTime 是本地推算值，直接比对会产生假告警。
        if (outcome is ChargeSaveResult.Success) {
            val actual = runCatching { readChargeSchedule(vin) }.getOrNull()
            if (actual == null) {
                return ChargeSaveResult.Mismatch(
                    expected = "${schedule.startTime} 起",
                    actual = "读回为空",
                )
            }
            val expectedDuration = chargeDurationMinutes(schedule.startTime, schedule.endTime)
            if (actual.startTime != schedule.startTime ||
                (expectedDuration != null && actual.durationMinutes != null &&
                    actual.durationMinutes != expectedDuration)
            ) {
                return ChargeSaveResult.Mismatch(
                    expected = "${schedule.startTime} 起 $expectedDuration 分",
                    actual = "${actual.startTime} 起 ${actual.durationMinutes} 分",
                )
            }
        }
        return outcome
    }

    // ---------------- 行驶记录 ----------------

    /** 行程记录开关状态（只读）。 */
    fun readTripSettings(vin: String): TripSettings {
        val raw = client.queryNtspVehicle(vin, "/asd/v1/vehicle/drive/record/state", JSONObject())
            as? JSONObject ?: JSONObject()
        return TripSettings.fromRaw(raw.keys().asSequence().associateWith { raw.opt(it) })
    }

    /** 有行程记录的日期列表（只读），返回降序的日期字符串。 */
    fun readTripDates(vin: String): List<String> {
        val raw = client.queryNtspVehicle(vin, "/asd/v1/vehicle/drive/record", JSONObject())
            as? JSONObject ?: return emptyList()
        val list = raw.optJSONArray("dataList") ?: return emptyList()
        return (0 until list.length())
            .mapNotNull { list.optJSONObject(it)?.optString("date")?.takeIf { d -> d.isNotBlank() } }
            .sortedDescending()
    }

    /**
     * 某一天的全部行程（只读）。
     *
     * 来源：`/asd/v1/vehicle/drive/record/day`，**参数名是 `day`**（传 `date` 会报
     * `A13105`）。实测一天最多两段（早晚通勤），`dataList` 每项含：
     * `startTime`/`endTime`、`startPlace`/`endPlace`（"lon,lat" 字符串）、
     * `mileage`（km）、`distance`（**分钟**，与 last 接口同名字段陷阱一致）、
     * `points`（轨迹点）、`id`。
     *
     * 注意：`points` 是 org.json.JSONArray，必须先经 [toPlain] 才能被
     * `TripTrack.fromPoints` 识别为 List。
     */
    fun readTripsByDay(vin: String, day: String): List<TripEntry> {
        if (day.isBlank()) return emptyList()
        val raw = client.queryNtspVehicle(
            vin,
            "/asd/v1/vehicle/drive/record/day",
            JSONObject().put("day", day),
        ) as? JSONObject ?: return emptyList()
        val list = raw.optJSONArray("dataList") ?: return emptyList()
        return (0 until list.length()).mapNotNull { i ->
            val item = list.optJSONObject(i) ?: return@mapNotNull null
            val plain = toPlain(item) as? Map<*, *> ?: return@mapNotNull null
            @Suppress("UNCHECKED_CAST")
            val map = plain.entries.associate { (k, v) -> k.toString() to v } as Map<String, Any?>
            TripEntry.fromRaw(day, map)
        }
    }

    /**
     * 读取行程：本地优先 + 厂商增量。
     *
     * 策略（[tripStore] 非空时）：
     * 1. 先返回本地已有的全部行程——历史数据秒开，且厂商已过期的记录仍可见。
     * 2. 再拉厂商最近 [maxDays] 天，按 trip id 合并覆盖（厂商可能修正里程/时长）。
     * 3. 合并结果回写本地，供下次直接使用。
     *
     * 厂商失败不影响本地数据展示：网络异常时用户仍能看到历史行程。
     * [tripStore] 为 null 时行为与旧实现一致（纯在线）。
     */
    fun readRecentTrips(vin: String, maxDays: Int = 7): List<TripEntry> {
        val local = tripStore?.loadTrips(vin).orEmpty()

        val remote = runCatching { fetchRecentTripsFromServer(vin, maxDays) }
            .getOrDefault(emptyList())

        val localStore = tripStore ?: return remote

        if (remote.isNotEmpty()) {
            runCatching { localStore.saveTrips(vin, remote) }
        }

        // 合并：厂商数据优先（同 id 覆盖），本地独有的历史记录保留
        val byId = LinkedHashMap<String, TripEntry>()
        local.forEach { t -> t.id?.let { byId[it] = t } }
        remote.forEach { t -> t.id?.let { byId[it] = t } }
        return byId.values.sortedByDescending { it.startTime ?: "" }
    }

    /** 从厂商拉最近 N 天（不含本地合并逻辑）。 */
    private fun fetchRecentTripsFromServer(vin: String, maxDays: Int): List<TripEntry> {
        val dates = readTripDates(vin).take(maxDays)
        val out = mutableListOf<TripEntry>()
        for (d in dates) {
            // 单天失败不影响其他天：行程数据偶发缺失时宁可少一条也不要整页报错
            out += runCatching { readTripsByDay(vin, d) }.getOrDefault(emptyList())
        }
        return out.sortedByDescending { it.startTime ?: "" }
    }

    /**
     * 清除本地缓存（供「我的」页的清除缓存使用）。
     *
     * 行程与地名缓存**一起清**：地名同样是位置信息（能反推出用户常去的地方），
     * 只清行程会在库里留下「家/公司」这类地名。UI 上承诺的是「行程与地点记录」，
     * 实现必须一致。
     *
     * 地名缓存是跨 VIN 共享的，因此这里一律用 [TripStore.clearAll]；
     * 多车场景下清一次即可，代价只是下次重新解析几个地名。
     */
    fun clearTripCache() {
        val store = tripStore ?: return
        runCatching { store.clearAll() }
    }

    /** 本地缓存统计；未启用本地库时返回 null。 */
    fun tripCacheStats(vin: String): TripStoreStats? =
        tripStore?.let { runCatching { it.stats(vin) }.getOrNull() }

    /**
     * 最近一次行程摘要（只读）。
     *
     * 列表页已改用 [readRecentTrips]（含起终点与时刻）；本方法保留给
     * 需要「最近一次」单项摘要的场景，字段语义与 day 接口不同，见 TripSummary。
     */
    fun readLastTrip(vin: String): TripSummary? {
        val raw = client.queryNtspVehicle(vin, "/asd/v1/vehicle/drive/record/last", JSONObject())
            as? JSONObject ?: return null
        return TripSummary.fromLast(raw.keys().asSequence().associateWith { raw.opt(it) })
    }

    /**
     * 最近一次行程详情（只读）。
     *
     * 返回的 TripDetail 只保留时长/距离/轨迹点数，坐标另外解析为 [TripTrack]。
     *
     * ⚠️ 必须先用 [toPlain] 转成纯 Kotlin 集合：`org.json.JSONArray` **不是**
     * `java.util.List`，直接塞进 Map 后 `as? List<*>` 恒为 null，轨迹点会被
     * 全部丢弃（表现为「有轨迹点数但画不出线」）。
     */
    fun readLastTripDetail(vin: String): Pair<TripDetail, TripTrack>? {
        val raw = client.queryNtspVehicle(vin, "/asd/v1/vehicle/drive/record/last/detail", JSONObject())
            as? JSONObject ?: return null
        val map = toPlain(raw) as? Map<*, *> ?: return null
        @Suppress("UNCHECKED_CAST")
        val plain = map.entries
            .associate { (k, v) -> k.toString() to v } as Map<String, Any?>
        return TripDetail.fromRaw(plain) to TripTrack.fromPoints(plain["points"])
    }

    /**
     * 车辆权限。
     *
     * 不能用 `client.permissions(vin)`——它依赖 BFF 车辆列表，QQ3 不在其中。
     * 这里直接用显式 VIN 的只读入口，参数取实测可用值。
     */
    /**
     * 下载车辆外观图。
     *
     * 官方 CDN 下发的透明 PNG，用于主页 Hero 展示。
     * 该请求不携带任何凭据，仅按 URL 取图；失败时返回 null 由 UI 降级处理。
     */
    fun fetchImageBytes(url: String): ByteArray? {
        // 只允许 https，避免明文或非法协议
        if (!url.startsWith("https://")) return null
        return try {
            val conn = java.net.URI(url).toURL().openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.instanceFollowRedirects = false
            conn.requestMethod = "GET"
            conn.inputStream.use { it.readBytes() }
        } catch (_: Exception) {
            null
        } finally {
            // no-op：连接由 inputStream 关闭
        }
    }

    fun readPermissions(vin: String): List<PermissionNode> {
        val arr = client.queryNtspVehicle(
            vin,
            "/asd/v1/baseData/vehicle/permissions",
            JSONObject().put("vehicleTypeId", 0).put("authType", JSONArray().put(1)),
        ) as? JSONArray ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            PermissionNode(
                id = o.optString("id"),
                parentId = o.optString("pid"),
                text = o.optString("text"),
            )
        }
    }

    // ---------------- 控制 ----------------

    /**
     * 提交一次车控。
     *
     * 安全约定：
     * - 提交不自动重试；网络异常转成 [CommandOutcome.Uncertain]，保留 seq。
     * - `accepted` 只代表受理，最终结果以回执为准。
     * - 车辆离线（online=0）时可能长时间无回执，UI 应提示用户。
     */
    fun submit(vin: String, action: ControlAction, waitMillis: Long = 30_000): CommandOutcome {
        val ticket: CommandTicket = try {
            client.qqControl(vin, action.wire)
        } catch (e: CheryException) {
            val seq = e.ticket?.seq ?: ""
            return when (e.kind) {
                "business", "authentication", "http" ->
                    CommandOutcome.Failed(seq, e.code, e.message ?: e.kind)
                else ->
                    CommandOutcome.Uncertain(seq, e.message ?: "网络结果不确定")
            }
        }
        return resolve(ticket, waitMillis)
    }

    /**
     * 开启空调（可指定模式与温度）。
     *
     * 协议字段（`/asc/v1/vc/airControl`）：
     * - `airType`：模式。观测值 "0"/"1"，按奇瑞电车通用约定推测
     *   0=制冷（AC 压缩机）、1=制热（PTC）。**语义未实车验证**，
     *   上游只实测过 "0"。验证后如有出入需调换映射。
     * - `airControlType="1"` 开 / `"0"` 关（实测值）
     * - `temperature` 摄氏度字符串
     *
     * **不发送 `times`（运行时长）**：按用户要求改为「开启后常开、由用户自己关」。
     * 协议目录里 `times` 是 `required: false`，省略是合法的；SDK 的
     * `validateControl` 虽然对 `action="air"` 要求 times 为正整数，但那条
     * 校验只在 `submitUnverified` 路径上跑，本方法走 `qqControlRaw`，不受其约束。
     *
     * ⚠️ 若服务端对缺省 times 返回参数错误（表现为下发失败且回执带原因），
     * 说明车端要求显式时长，此时应补回 `times` 而不是改成猜一个「足够大」的值。
     *
     * ⚠️ 温度范围协议未定义，这里做本地兜底钳制 [MIN_TEMP, MAX_TEMP]，
     * 避免把明显越界的值发给服务端。
     *
     * 注意：协议里**没有风量字段**，因此不提供风量设置。
     */
    fun turnOnAir(
        vin: String,
        mode: AirMode,
        temperature: Int,
        waitMillis: Long = 30_000,
    ): CommandOutcome {
        val t = temperature.coerceIn(MIN_TEMP, MAX_TEMP)
        val params = JSONObject()
            .put("airType", mode.wire)
            .put("airControlType", "1")
            .put("temperature", t.toString())
        return submitRaw(
            vin = vin,
            path = "/asc/v1/vc/airControl",
            params = params,
            action = "air_on",
            waitMillis = waitMillis,
        )
    }

    /**
     * 提交带自定义参数的 NTSP 控制。
     *
     * 与 [submit] 的区别：不经 ControlAction 枚举，参数由调用方提供。
     * 仍保持「不自动重发、超时保留 seq」的语义。
     */
    private fun submitRaw(
        vin: String,
        path: String,
        params: JSONObject,
        action: String,
        waitMillis: Long,
    ): CommandOutcome {
        val ticket: CommandTicket = try {
            client.qqControlRaw(vin, action, path, params)
        } catch (e: CheryException) {
            val seq = e.ticket?.seq ?: ""
            return when (e.kind) {
                "business", "authentication", "http" ->
                    CommandOutcome.Failed(seq, e.code, e.message ?: e.kind)
                else -> CommandOutcome.Uncertain(seq, e.message ?: "网络结果不确定")
            }
        }
        return resolve(ticket, waitMillis)
    }

    /**
     * 把 org.json 结构递归转成纯 Kotlin 集合（Map/List/String/Double/Boolean/null）。
     *
     * 存在的理由：领域层（commonMain）不能依赖 org.json，且 JSONArray 不实现
     * List 接口，`as? List<*>` 会静默失败。所有跨层传递的 JSON 都应先过这里。
     *
     * 放在 companion 里是为了让测试能直接覆盖这条转换，
     * 见 TripTrackParsingTest。
     */
    companion object {
        /** 温度下限：多数车型空调最低 16℃ */
        const val MIN_TEMP = 16

        /** 温度上限：多数车型空调最高 30℃ */
        const val MAX_TEMP = 30

        /** 递归转换 org.json 结构为纯 Kotlin 集合，见上方说明。 */
        internal fun toPlain(value: Any?): Any? = when (value) {
            null, JSONObject.NULL -> null
            is JSONObject -> value.keys().asSequence()
                .associateWith { key -> toPlain(value.opt(key)) }
            is JSONArray -> (0 until value.length()).map { i -> toPlain(value.opt(i)) }
            else -> value
        }
    }

    /** 查询既有票据的最终回执；不会重发命令。 */
    fun queryResult(ticket: CommandTicket): CommandOutcome = resolve(ticket, 0)

    // ---------------- 临时诊断（取样后删除） ----------------

    /**
     * 打印充电相关字段的原始值，用于确认单位与枚举。
     *
     * 为什么需要：`chargingGun`、`totalVoltage/totalCurrent`、`remainingCharge`
     * 在 SDK 文档、六端实现与测试向量里都没有单位登记，只能拿实车充电中的
     * 原始值反推。**只打印白名单键**，不打印 VIN、token、经纬度等敏感字段。
     */
    private fun diagLogChargeFields(map: Map<String, Any?>) {
        val watched = listOf(
            "chargingFlag", "chargingGun", "fastChargingGunState", "fastChargingState",
            "appointmentChargingStatus", "electricityCall",
            "remainingCharge", "remainingFastCharge",
            "instRegenPower", "totalVoltage", "totalCurrent",
            "batteryTemperature", "electricitySurplus", "time",
        )
        val parts = watched.joinToString(" | ") { k ->
            val v = map[k]
            "$k=${v?.toString() ?: "<缺失>"}"
        }
        android.util.Log.i("QQ3CHARGEDIAG", parts)
        // 同时打印所有名字里带 charg/gun/volt/current/remain 的键，避免漏字段
        val extra = map.keys
            .filter { key -> listOf("charg", "gun", "volt", "current", "remain")
                .any { key.lowercase().contains(it) } && key !in watched }
            .sorted()
            .joinToString(" | ") { k -> "$k=${map[k]}" }
        if (extra.isNotEmpty()) android.util.Log.i("QQ3CHARGEDIAG", "其他: $extra")
    }

    private fun resolve(ticket: CommandTicket, waitMillis: Long): CommandOutcome {
        val result: CommandResult = try {
            if (waitMillis > 0) client.waitForCommand(ticket, waitMillis, 3_000)
            else client.commandResult(ticket)
        } catch (e: CheryException) {
            // 超时/不确定：保留 seq，绝不自动重发
            return if (e.kind == "timeout" || e.kind == "uncertain")
                CommandOutcome.Pending(ticket.seq)
            else
                CommandOutcome.Failed(ticket.seq, e.code, e.message ?: e.kind)
        } catch (e: Exception) {
            return CommandOutcome.Uncertain(ticket.seq, e.message ?: "未知错误")
        }

        return when (result.status) {
            "success" -> CommandOutcome.Success(ticket.seq)
            "failed" -> CommandOutcome.Failed(
                ticket.seq,
                result.result,
                // SDK 层已从 reason 数组提取内文（如"车辆已启动，无法执行"）；
                // 提取不到才回退为裸码
                result.message.ifBlank { "执行失败（码 ${result.result}）" },
            )
            else -> CommandOutcome.Pending(ticket.seq)
        }
    }
}

data class PermissionNode(val id: String, val parentId: String, val text: String)

/** 充电预约保存结果。 */
sealed interface ChargeSaveResult {
    data class Success(val seq: String, val durationMinutes: Int) : ChargeSaveResult

    /** 已受理但回执超时，结果未知 */
    data class Pending(val seq: String) : ChargeSaveResult

    /** 服务端明确拒绝 */
    data class Failed(val code: String, val reason: String) : ChargeSaveResult

    /** 网络中断，结果不确定 */
    data class Uncertain(val message: String) : ChargeSaveResult

    /** 本地参数校验不通过，未发送请求 */
    data class Rejected(val reason: String) : ChargeSaveResult

    /** 回执成功但读回内容与预期不一致 */
    data class Mismatch(val expected: String, val actual: String) : ChargeSaveResult
}
