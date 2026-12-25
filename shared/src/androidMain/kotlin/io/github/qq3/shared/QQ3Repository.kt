package io.github.qq3.shared

import io.github.qq3.shared.api.CheryClient
import io.github.qq3.shared.api.CheryException
import io.github.qq3.shared.api.CommandResult
import io.github.qq3.shared.api.CommandTicket
import io.github.qq3.shared.api.Config
import io.github.qq3.shared.api.NtspPasswordReject
import io.github.qq3.shared.api.Session
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "Repo"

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
    /**
     * 行程本地库。为 null 时退化为纯在线模式（不缓存、不落盘）——
     * 这样测试与「用户不想留痕」的场景都能显式关掉。
     */
    val tripStore: TripStore? = null,
) {
    private val client = CheryClient(Config.bundled())

    /**
     * 各 VIN 上次云端同步完成的时刻（毫秒）。
     *
     * 只放内存：节流是「这一次进程内别重复打接口」的优化，
     * 冷启动后同步一次是应该的——车端可能离线期间产生了新行程。
     */
    private val lastTripSyncAt = HashMap<String, Long>()
    private val syncLock = Any()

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
    fun fetchImageChallenge(phone: String): String {
        DiagLog.info(TAG, "登录：获取图片验证码")
        return try {
            client.qqImageChallenge(phone).also { DiagLog.info(TAG, "登录：图片验证码已获取") }
        } catch (e: Exception) {
            DiagLog.warn(TAG, "登录：获取图片验证码失败 ${e.javaClass.simpleName}")
            throw e
        }
    }

    /** 第二步：提交图片答案并发送短信（只发一次，不重试）。 */
    fun sendSms(phone: String, imageAnswer: String) {
        DiagLog.info(TAG, "登录：提交图片验证码并发送短信")
        try {
            client.sendQQSMS(phone, imageAnswer)
            DiagLog.info(TAG, "登录：短信已发送")
        } catch (e: Exception) {
            DiagLog.warn(TAG, "登录：发送短信失败 ${e.javaClass.simpleName}")
            throw e
        }
    }

    /** 第三步：短信验证码登录。成功后立即持久化会话。 */
    fun loginWithSms(phone: String, code: String) {
        DiagLog.info(TAG, "登录：提交短信验证码")
        try {
            client.loginQQSMS(phone, code)
            saveSession()
            DiagLog.info(TAG, "登录：成功")
        } catch (e: Exception) {
            DiagLog.warn(TAG, "登录：失败 ${e.javaClass.simpleName}")
            throw e
        }
    }

    // ---------------- 车辆 ----------------

    /**
     * 车辆发现，走 QQ 专用接口。
     * 车主账号可自动发现；授权账号可能返回空列表（需手工提供 VIN）。
     */
    fun discoverVehicles(): List<Vehicle> {
        val rows = client.qqVehicles()
        DiagLog.info(TAG, "车辆发现：${rows.size} 辆")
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
        return try {
            // queryNtspVehicle 返回 Any?；车况接口实测是 JSONObject
            val raw = client.queryNtspVehicle(vin, "/asd/v1/rt/data", JSONObject()) as? JSONObject
                ?: error("车况响应格式异常")
            val map = raw.keys().asSequence().associateWith { k -> raw.opt(k) }
            VehicleSnapshot.fromRaw(map)
        } catch (e: Exception) {
            DiagLog.warn(TAG, "读取车况失败 ${e.javaClass.simpleName}")
            throw e
        }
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
        DiagLog.info(
            TAG,
            "预约充电保存：${schedule.startTime}-${schedule.endTime} 重复日=${schedule.weekdays.sorted()}",
        )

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

        DiagLog.info(
            TAG,
            "预约充电回执 -> ${
                when (outcome) {
                    is ChargeSaveResult.Success -> "成功"
                    is ChargeSaveResult.Pending -> "已受理待回执"
                    is ChargeSaveResult.Failed -> "失败 code=${outcome.code}"
                    is ChargeSaveResult.Uncertain -> "不确定"
                    is ChargeSaveResult.Rejected -> "本地拒绝"
                    is ChargeSaveResult.Mismatch -> "读回不一致"
                }
            }",
        )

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

    // ---------------- 行程记录 ----------------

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
     * 读取本地一页行程（**不发任何网络请求**）。
     *
     * 列表页首屏就应该用它：本地 SQLite 是历史行程的长期载体，
     * 打开页面先出本地一页，云端同步在后台跑完再合并。
     *
     * [tripStore] 为 null（纯在线模式）时返回空页 + hasMore=false，
     * 调用方据此退化为「等云端」——见 [syncRecentTrips]。
     */
    fun loadLocalTripsPage(
        vin: String,
        beforeDay: String? = null,
        limit: Int = INITIAL_PAGE_DAYS,
    ): TripPageResult {
        val store = tripStore ?: return TripPageResult(emptyList(), false)
        return runCatching { store.loadTripsPage(vin, beforeDay, limit) }
            .getOrDefault(TripPageResult(emptyList(), false))
    }

    /**
     * 云端增量同步：拉厂商最近 [maxDays] 天并写回本地。
     *
     * ## 与旧实现（readRecentTrips）的区别
     *
     * 旧实现把「读本地 + 拉云端 + 合并」耦合成一个挂起函数，调用方必须整体 await，
     * 于是每次进页都要等 8 个网络请求（1 次日期列表 + 最多 7 次按日接口，
     * 每次都带整段轨迹）跑完才能渲染——本地库实际上只起到了「补历史」的作用，
     * 没有起到「秒开」的作用。
     *
     * 现在拆成两件事：本地分页由 [loadLocalTripsPage] 同步返回，
     * 本方法只负责「把云端新数据搬进本地」，由调用方决定何时 await。
     *
     * ## 节流
     *
     * 厂商 `/drive/record` 只保留 7 天，一天的数据同步下来基本不再变化，
     * 因此 [SYNC_THROTTLE_MS] 内重复进页不必再拉。用户点刷新时传 `force = true`
     * 绕过节流——手动的语义就是「我怀疑数据旧了」。
     *
     * 单天失败不影响其他天：行程数据偶发缺失时宁可少一条，也不要整页报错。
     *
     * @return 本次同步拿到的云端行程；被节流跳过时返回 null，失败时返回空列表
     */
    fun syncRecentTrips(vin: String, maxDays: Int = RECENT_TRIP_DAYS, force: Boolean = false): List<TripEntry>? {
        val store = tripStore
        if (store == null) {
            // 纯在线模式没有节流依据，每次都拉
            return runCatching { fetchRecentTripsFromServer(vin, maxDays) }.getOrDefault(emptyList())
        }

        val now = System.currentTimeMillis()
        val throttled = synchronized(syncLock) {
            val last = lastTripSyncAt[vin]
            if (!force && last != null && now - last < SYNC_THROTTLE_MS) {
                true
            } else {
                lastTripSyncAt[vin] = now
                false
            }
        }
        if (throttled) return null

        val remote = runCatching { fetchRecentTripsFromServer(vin, maxDays) }.getOrNull()
            ?: return emptyList()

        if (remote.isNotEmpty()) {
            runCatching { store.saveTrips(vin, remote) }
        }
        return remote
    }

    /** 距上次云端同步是否已超过节流窗口（供界面判断要不要显示「同步中」）。 */
    fun syncedWithinThrottle(vin: String): Boolean = synchronized(syncLock) {
        val last = lastTripSyncAt[vin] ?: return@synchronized false
        System.currentTimeMillis() - last < SYNC_THROTTLE_MS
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
     * 列表页改用 [loadLocalTripsPage] + [syncRecentTrips]（含起终点、时刻与分页）；
     * 本方法保留给需要「最近一次」单项摘要的场景，字段语义与 day 接口不同，
     * 见 TripSummary。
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
     *
     * ⚠️ 需要控制密码的动作（[ControlAction.requiresCredential]）不能走本重载，
     * 会直接返回失败而不是「不带凭证发出去」——那样只会得到误导性的
     * `A08980 无操作权限`。请用带 [password] 的重载。
     */
    fun submit(vin: String, action: ControlAction, waitMillis: Long = 30_000): CommandOutcome {
        if (action.requiresCredential) {
            return CommandOutcome.Failed("", "credential-required", "该操作需要控制密码")
        }
        DiagLog.info(TAG, "车控提交 ${action.wire}")
        val ticket: CommandTicket = try {
            when (action) {
                // 后备箱 / 前备箱不在 qqControl 的 7 个白名单动作里，走通用 NTSP 路径。
                // 路径与参数取自上游控制目录；QQ3 未实机验证：
                // - 尾门 /asc/v1/vc/tailgateControl，controlType 字符串 "0"/"1"
                // - 电动前备箱 /asc/v1/vc/powered/frunk，controlType 整数 0/1
                // 若服务端返回 A08980，按 ControlAction 类注释改用控制密码流程。
                ControlAction.TRUNK_OPEN, ControlAction.TRUNK_CLOSE -> client.qqControlRaw(
                    vin = vin,
                    action = action.wire,
                    path = "/asc/v1/vc/tailgateControl",
                    params = JSONObject().put(
                        "controlType",
                        if (action == ControlAction.TRUNK_OPEN) "1" else "0",
                    ),
                )
                ControlAction.FRUNK_OPEN, ControlAction.FRUNK_CLOSE -> client.qqControlRaw(
                    vin = vin,
                    action = action.wire,
                    path = "/asc/v1/vc/powered/frunk",
                    params = JSONObject().put(
                        "controlType",
                        if (action == ControlAction.FRUNK_OPEN) 1 else 0,
                    ),
                )
                else -> client.qqControl(vin, action.wire)
            }
        } catch (e: CheryException) {
            val seq = e.ticket?.seq ?: ""
            val outcome = when (e.kind) {
                "business", "authentication", "http" ->
                    CommandOutcome.Failed(seq, e.code, e.message ?: e.kind)
                else ->
                    CommandOutcome.Uncertain(seq, e.message ?: "网络结果不确定")
            }
            logOutcome(action.wire, outcome)
            return outcome
        }
        return resolve(ticket, waitMillis).also { logOutcome(action.wire, it) }
    }

    /**
     * QQ 系列在 NTSP 密码接口上的渠道码。
     *
     * 上游 chery-cloud-sdk 为捷途用的是 `"jetour"`；QQ 系列实测（2026-12-13，
     * QQ3 EV 车主账号）取公钥与校验密码均以 **`"chery"`** 通过。
     */
    private val qqChannelCode = "chery"

    /**
     * 提交一次**需要控制密码**的车控（目前只有寻车）。
     *
     * ## 流程
     *
     * 1. 取公钥（1 个请求）
     * 2. 用公钥加密 PIN 并校验，换回远程控制 token（1 个请求）
     * 3. 把 token 放进 `x-Rc-Pwd` 发出指令（1 个请求 + 回执轮询）
     *
     * 寻车已于 2026-12-13 实车验证：不带凭证 `A08980`，走本流程后受理并执行。
     *
     * ⚠️ 充电启停**不走本方法**：同日带同一个有效凭证实测，开始/停止仍返回
     * `A08980`。凭证流程没问题（寻车用它通过），是服务端对该项单独不放行。
     * 不做参数轮换或重试——上游明确「不应轮换枚举试发」。
     *
     * ## 凭证与密码的生命周期
     *
     * - **每次调用都重新输入密码**：不缓存 token、不保存密码。密码只用于第 2 步，
     *   用完即不可达；token 只在第 3 步期间存在，`finally` 里一定清掉。
   * - 不缓存意味着每条指令 3 个请求。这是有意的取舍：token 是实例级状态，
   *   残留会让之后**所有**车控都带着它。
     *
     * ## 失败语义
     *
     * - 第 1、2 步被拒（密码错误、频率限制等）：返回 [CommandOutcome.Failed]，
     *   [CommandOutcome.Failed.code] 是服务端码，`reason` 带服务端原话。
     *   此时**指令没有发出**，车辆不会有任何动作。
     * - 第 3 步的结果与普通车控一致。
     * - 任何一步都不自动重试：密码错误的反复尝试可能触发服务端频率限制。
     */
    fun submit(
        vin: String,
        action: ControlAction,
        password: String,
        waitMillis: Long = 30_000,
    ): CommandOutcome {
        require(action.requiresCredential) { "${action.label} 不需要控制密码" }
        if (password.isBlank()) return CommandOutcome.Failed("", "invalid-input", "请输入控制密码")
        DiagLog.info(TAG, "车控提交 ${action.wire}（控制密码）")

        val token: String = try {
            client.verifyNtspControlPassword(password, qqChannelCode).token
        } catch (e: CheryException) {
            DiagLog.warn(TAG, "控制密码校验失败 kind=${e.kind}")
            return credentialFailure(e)
        } catch (e: IllegalArgumentException) {
            return CommandOutcome.Failed("", "invalid-input", "控制密码格式不正确")
        }

        // token 只在这一条指令期间挂在 client 上，无论成败都清掉。
        client.setControlCredential(token)
        return try {
            when (action) {
                ControlAction.FIND_CAR -> submitRaw(
                    vin = vin,
                    path = "/asc/v1/vc/findCar",
                    // controlType 是协议里的 integer（不是字符串）。模式固定 1：
                    // 2026-12-13 实车验证通过的就是它，1/2/3 各自含义未核实。
                    params = JSONObject().put("controlType", 1),
                    action = action.wire,
                    waitMillis = waitMillis,
                )
                // 走到这里说明 requiresCredential 为 true 但上面没覆盖到：
                // 属于新增动作时漏改，按不支持处理，不默默走无凭证路径。
                else -> CommandOutcome.Failed("", "unsupported", "${action.label} 暂不支持")
            }
        } finally {
            client.setControlCredential("")
        }
    }

    /**
      * 换 token 失败 → 结果。码与服务端原话都保留：这是用户判断
      * 「密码错了」还是「操作太频繁」的唯一依据。
      */
    private fun credentialFailure(e: CheryException): CommandOutcome {
        val reject = e.cause as? NtspPasswordReject
        val code = reject?.code?.takeIf { it.isNotEmpty() } ?: e.code.ifEmpty { e.kind }
        val reason = reject?.serverMessage?.takeIf { it.isNotBlank() }
            ?: when (e.kind) {
                "authentication" -> "登录已失效，请重新登录"
                "protocol" -> "服务端响应异常，请稍后重试"
                "http" -> "网络异常，请稍后重试"
                else -> "控制密码验证失败"
            }
        return CommandOutcome.Failed("", code, reason)
    }

    /**
     * 开启空调（指定设定温度）。
     *
     * 协议字段（`/asc/v1/vc/airControl`）：
     * - `airControlType="1"` 开 / `"0"` 关（实测值）
     * - `temperature` 摄氏度字符串
     * - `airType`：**固定发 [AIR_TYPE]**，不再由调用方指定。
     *   2026-12-10 实车确认 QQ3EV 车端不支持设置是否开启 AC，也不区分
     *   制冷 / 制热；界面上的模式选择已随之删除。该字段仍是请求体的一部分
     *   （抓包观测到上游一直在发），因此保留发送、固定成唯一实测过的值，
     *   避免因省略字段触发未验证的服务端行为。
     *
     * - `times` 运行分钟数字符串，可选：传 `null` 表示**常开**（不携带该字段，
     *   由用户手动关闭），这是已验证可用的默认行为；传具体分钟数则写入
     *   `times`，并钳制到 [AirDuration.MIN_MINUTES]–[AirDuration.MAX_MINUTES]。
     *
     * ⚠️ `times` 的单位按旧版客户端与 SDK 的用法取「分钟」，但车端是否在
     * 到点后自动关闭仍以实车验证为准。协议目录里 `times` 是 `required: false`，
     * 省略是合法的；SDK 的 `validateControl` 虽然对 `action="air"` 要求 times
     * 为正整数，但那条校验只在 `submitUnverified` 路径上跑，本方法走
     * `qqControlRaw`，不受其约束。
     *
     * ⚠️ 温度范围协议未定义，这里做本地兜底钳制 [MIN_TEMP, MAX_TEMP]，
     * 避免把明显越界的值发给服务端。2026-12-17 实车回读确认车机面板的
     * LO / HI 对应 15 / 31，因此范围取 15–31。
     *
     * 注意：协议里**没有风量字段**，因此不提供风量设置。
     */
    fun turnOnAir(
        vin: String,
        temperature: Int,
        minutes: Int? = AirDuration.DEFAULT,
        waitMillis: Long = 30_000,
    ): CommandOutcome {
        val t = temperature.coerceIn(MIN_TEMP, MAX_TEMP)
        val params = JSONObject()
            .put("airType", AIR_TYPE)
            .put("airControlType", "1")
            .put("temperature", t.toString())
        if (minutes != null) {
            params.put("times", AirDuration.clamp(minutes).toString())
        }
        DiagLog.info(TAG, "空调开启 temp=$t minutes=${minutes?.let { AirDuration.clamp(it) } ?: "常开"}")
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
        DiagLog.info(TAG, "车控提交 $action ($path)")
        val ticket: CommandTicket = try {
            client.qqControlRaw(vin, action, path, params)
        } catch (e: CheryException) {
            val seq = e.ticket?.seq ?: ""
            val outcome = when (e.kind) {
                "business", "authentication", "http" ->
                    CommandOutcome.Failed(seq, e.code, e.message ?: e.kind)
                else -> CommandOutcome.Uncertain(seq, e.message ?: "网络结果不确定")
            }
            logOutcome(action, outcome)
            return outcome
        }
        return resolve(ticket, waitMillis).also { logOutcome(action, it) }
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
        /**
         * 传给 `waitMillis` 表示「只等云端受理，不等车端最终回执」。
         *
         * 此时提交成功后立即返回 [CommandOutcome.Pending]；需要最终结果时，
         * 调用方可用返回的 seq 在后台调用 [waitReceipt]。
         */
        const val WAIT_ACCEPTED_ONLY = -1L

        /** 温度下限：对应车机面板 LO（实车回读为 15） */
        const val MIN_TEMP = AirTemperature.LO

        /** 温度上限：对应车机面板 HI（实车回读为 31） */
        const val MAX_TEMP = AirTemperature.HI

        /** 开启时长下限（分钟），与 [AirDuration] 保持一致。 */
        const val MIN_MINUTES = AirDuration.MIN_MINUTES

        /** 开启时长上限（分钟），与 [AirDuration] 保持一致。 */
        const val MAX_MINUTES = AirDuration.MAX_MINUTES

        /**
         * 空调请求里 `airType` 的固定值。
         *
         * 这是抓包观测到上游一直在发的那个值（唯一实测值）。QQ3EV 车端
         * 不支持设置是否开启 AC、也不区分制冷/制热，所以界面不再提供选择，
         * 该字段仅作为协议固定参数原样发送。
         */
        const val AIR_TYPE = "0"

        /**
         * 厂商 `/drive/record` 只返回最近 7 天（2026-12-09 实测：12-03 ~ 12-09）。
         *
         * 更早的行程只能靠本地库累积，因此这个值只决定「每次向云端要多少天」，
         * **不是**列表能展示的历史长度上限。
         */
        const val RECENT_TRIP_DAYS = 7

        /**
         * 云端同步节流窗口：5 分钟。
         *
         * 依据是数据本身的变化节奏——一段行程在结束后就不再变，
         * 唯一的变数是「今天刚开完的新行程」。用 5 分钟兜住
         * 「Tab 来回切几次」「进详情页再返回」这类高频重复进入，
         * 又不会让用户觉得数据陈旧。手动刷新会绕过节流。
         */
        const val SYNC_THROTTLE_MS = 5 * 60 * 1000L

        /** 递归转换 org.json 结构为纯 Kotlin 集合，见上方说明。 */
        internal fun toPlain(value: Any?): Any? = when (value) {
            null, JSONObject.NULL -> null
            is JSONObject -> value.keys().asSequence()
                .associateWith { key -> toPlain(value.opt(key)) }
            is JSONArray -> (0 until value.length()).map { i -> toPlain(value.opt(i)) }
            else -> value
        }
    }

    private fun resolve(ticket: CommandTicket, waitMillis: Long): CommandOutcome {
        // 负数表示「只等受理、不等车端回执」：提交成功即返回 Pending，
        // 供手环桥接层先给用户即时反馈，再由调用方在后台查询最终结果。
        if (waitMillis < 0) return CommandOutcome.Pending(ticket.seq)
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

    /**
     * 查询一条已提交指令的最终回执。
     *
     * 配合 [WAIT_ACCEPTED_ONLY] 使用：先提交拿到 seq 并立即给用户「已下发」反馈，
     * 再在后台用本方法等待车端最终结果。语义与 [submit] 一致：不重发，超时返回 Pending。
     */
    fun waitReceipt(
        vin: String,
        seq: String,
        action: String,
        waitMillis: Long = 30_000,
    ): CommandOutcome {
        if (seq.isBlank()) return CommandOutcome.Failed("", "invalid-input", "缺少指令序号")
        return resolve(CommandTicket(vin, seq, action), waitMillis).also { logOutcome(action, it) }
    }

    /** 只记录动作、结果与 seq 尾号；不写 VIN、不写服务端原始响应。 */
    private fun logOutcome(action: String, outcome: CommandOutcome) {
        val detail = when (outcome) {
            is CommandOutcome.Success -> "成功"
            is CommandOutcome.Pending -> "已受理待回执"
            is CommandOutcome.Failed -> "失败 code=${outcome.code.ifBlank { "—" }} ${outcome.reason.take(80)}"
            is CommandOutcome.Uncertain -> "不确定 ${outcome.message.take(80)}"
        }
        val seq = when (outcome) {
            is CommandOutcome.Success -> outcome.seq
            is CommandOutcome.Pending -> outcome.seq
            is CommandOutcome.Failed -> outcome.seq
            is CommandOutcome.Uncertain -> outcome.seq
        }
        DiagLog.info(TAG, "车控 $action -> $detail (seq尾号=${seq.takeLast(8)})")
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
