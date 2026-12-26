package io.github.qq3.shared

import kotlin.math.abs

/**
 * QQ3 车况快照。
 *
 * 字段映射依据 2026-12-09 对真实车辆（VIN ****4447）的实测返回，
 * 原始响应 70+ 字段，这里只保留 UI 需要的部分并做类型收敛。
 *
 * 原则：**未知就是未知**，不要把缺失值显示成 0 或"正常"。
 */
data class VehicleSnapshot(
    /** 车辆上报时间（服务端时间，非本机拉取时间） */
    val dataTime: String?,
    val online: Boolean?,
    val batteryPercent: Int?,
    /** 综合续航 km */
    val rangeKm: Int?,
    /** CLTC 续航 km */
    val rangeCltcKm: Int?,
    val odometerKm: Double?,
    val doorLocked: Boolean?,
    val doorsClosed: Boolean?,
    val windowsClosed: Boolean?,
    /**
     * 四门车窗当前档位。见 [WindowMode]。
     *
     * 与 [windowsClosed] 并存而不是取代它：`windowsClosed` 是三态布尔，
     * 被状态页与告警复用；本字段只多一层「未全关时到底是留缝还是全开」，
     * 供控制页点亮对应按钮。两者都由同一批 `*WindowState` 派生，不会打架。
     */
    val windowMode: WindowMode = WindowMode.Unknown,
    val airOn: Boolean?,
    /**
     * 空调设定温度（℃）。来源 `lAreaTemp`（左区）。
     *
     * **2026-12-10 实车确认**：用户在车机上把空调设为制热 28℃，同一时刻
     * 车况上报 `lAreaTemp=28.0`，完全吻合；而 `batteryTemperature` 当时是
     * 11.0℃（户外偏冷），车内不可能真是 28 度环境温度。
     * 因此该字段是**设定值**，不是座舱实测温度。
     *
     * 为什么取左区：QQ3 是单区空调，`rAreaTemp` 实测恒为 65535（无效哨兵）。
     * 若将来双区车型也报右区，这里需要改成取两者中有效的那一个。
     *
     * 注意：**模式（制冷/制热）不在车况里**。同一份 62 字段响应中没有任何
     * airType 或冷热标志，因此无法从上报反推当前是制冷还是制热。
     */
    val airTemperature: Int? = null,
    val charging: Boolean?,
    val chargeGunPlugged: Boolean?,
    val batteryTemperature: Double?,
    val tyreWarning: Boolean?,
    /**
     * 四轮告警状态，顺序：左前 / 右前 / 左后 / 右后。
     *
     * QQ3 只上报 `*TyreLowCall` 告警标志，**没有胎压数值**。
     * 因此这里只有三态：true=告警、false=正常、null=未知。
     */
    val tyreAlarms: List<Boolean?> = List(4) { null },
    val parking: Boolean?,
    /** 前备箱是否关闭（QQ3 有电动前备箱） */
    val hoodClosed: Boolean?,
    val hasSunroof: Boolean,
    /**
     * 充电功率（kW）。
     *
     * 来源：`instRegenPower`。**2026-12-10 直流快充实测**：该字段
     * 23.8 / 24.4 / 24.5 kW，与充电桩端读数一致，单位为 kW、正值表示充入。
     *
     * 为什么不用 `totalVoltage × totalCurrent`：同一时刻实测
     * 306.1 V × (−59.3 A) ≈ **−18.2 kW**——那是电池端净功率且符号为负，
     * 与桩输出功率不是同一个量，按它显示会既偏小又带负号。
     *
     * 只在**充电中**取值：行驶中动能回收时该字段同样可能为正，
     * 那时显示成「充电功率」是错的。
     */
    val chargePowerKw: Double? = null,
    /**
     * 预计剩余充满时间（分钟）。
     *
     * 来源：`remainingCharge`。**2026-12-10 直流快充实测**为 42–44，
     * 与界面「剩余充满 46 分」量级一致，单位即**分钟**。
     * 未插枪时实测为 `65535`（uint16 无效哨兵），此处过滤为 null。
     */
    val chargeRemainMinutes: Int? = null,
    /** 快充剩余时间（分钟），来源 `remainingFastCharge`；实测与 `remainingCharge` 同值。 */
    val fastChargeRemainMinutes: Int? = null,
    /**
     * 是否快充中，来源 `fastChargingState`。
     *
     * 实测：直流快充中为 `3`，未插枪时为 `0`。**其余取值未核实**，
     * 因此只在已知值上给结论（3=快充中、0=无），其他值返回 null 而不是猜。
     */
    val fastCharging: Boolean? = null,
    /**
     * 动力电池总电压（V），来源 `totalVoltage`。
     *
     * 与 [batteryCurrent] 一样是**电池端**读数，不是充电桩的输出电压。
     *
     * **2026-12-12 实测**：停车未上电（`chargingFlag=3`，空调关）为 `0.0`——
     * 高压系统休眠时不上报读数，0 不是「电池没电」。停车开空调时为 `298.6`，
     * 即只要高压系统上电就会上报，与是否充电无关。因此**不按充电状态门控**，
     * 只把 0（及区间外的值）视为无读数。
     */
    val batteryVoltage: Double? = null,
    /**
     * 动力电池总电流（A），来源 `totalCurrent`，保留上报的原始符号。
     *
     * **符号（2026-12-12 两组实测对比）**：停车开空调（电池在输出）为 `+4.5`，
     * 直流快充中为 `−59.3`。即**正=电池放电、负=电池充电**。这里保留原始符号，
     * 不翻转也不取绝对值。
     */
    val batteryCurrent: Double? = null,
    /**
     * 电池功率（kW）= [batteryVoltage] × [batteryCurrent] / 1000，即**电池端净功率**。
     *
     * 符号沿用上报口径：**正=放电、负=充电**；界面显示时翻转为
     * 「耗电为负、充电为正」（见 BatteryCards 的 `formatPower`）。
     *
     * 与 [chargePowerKw]（`instRegenPower`，桩端口径）不是同一个量：快充中
     * 实测本值约 −18.2 kW，桩端约 25 kW。界面上的功率**任何状态都用本值**，
     * 因为高压系统上电后随时可算，而 `instRegenPower` 未充电时恒为 0。
     */
    val batteryPowerKw: Double? = null,
    /** 预约充电状态，来源 `appointmentChargingStatus`；枚举含义未核实。 */
    val appointmentCharging: Boolean? = null,
    /** 纬度（**GCJ02**，服务端原生就是，未做转换；天地图展示前转 WGS84） */
    val latitude: Double? = null,
    /** 经度（**GCJ02**，同上） */
    val longitude: Double? = null,
) {
    /**
     * 当前可信的电池温度（℃）；高压休眠时为 null，界面显示「—」。
     *
     * **2026-12-26 实测**：车辆休眠期间 `/asd/v1/rt/data` 返回的是最后一次上报的
     * 缓存，`batteryTemperature` 停在上次唤醒时的值——当时界面显示 15.0℃，
     * 下发开空调把车唤醒后，同一接口立刻报 11.0℃。读接口本身不会唤醒车辆，
     * 所以休眠时拿不到当前温度。
     *
     * 判断依据是电压：高压系统休眠时 `totalVoltage` 上报 0，[batteryVoltage]
     * 即为 null；车辆醒来后（开空调、充电、行驶）电压有读数，同一份快照里的
     * 温度才是当前的。[batteryTemperature] 保留上报原值不变，展示一律用本属性。
     */
    val currentBatteryTemperature: Double?
        get() = batteryTemperature?.takeIf { batteryVoltage != null }

    companion object {
        /** 从原始 NTSP 车况 JSON 构建；缺失字段一律置 null。 */
        fun fromRaw(raw: Map<String, Any?>): VehicleSnapshot {
            fun str(key: String): String? = raw[key]?.toString()?.takeIf { it.isNotBlank() }
            fun int(key: String): Int? = str(key)?.toDoubleOrNull()?.toInt()
            fun dbl(key: String): Double? = str(key)?.toDoubleOrNull()
            // 协议里 65535 / 255 是"无效值"哨兵，不能当成真实读数
            fun valid(v: Double?): Double? = v?.takeIf { it != 65535.0 && it != 255.0 }

            val doors = listOf("frontLeftDoor", "frontRightDoor", "backLeftDoor", "backRightDoor")
                .map { str(it) }
            val windows = listOf(
                "frontLeftWindowState", "frontRightWindowState",
                "backLeftWindowState", "backRightWindowState"
            ).map { str(it) }
            // 顺序固定为：左前、右前、左后、右后（与车图上的位置对应）
            val tyreAlarms = listOf(
                "lFrontTyreLowCall", "rFrontTyreLowCall",
                "lBackTyreLowCall", "rBackTyreLowCall"
            ).map { key -> str(key)?.let { it != "0" } }

            val sunroof = int("sunroofState")

            // ---- 充电状态：先算出「是否正在充电」，后面多处要用 ----
            // chargingFlag 实测：0=未充电、3=未插枪、1=充电中。
            // 该字段仍只有这三个值被验证过，其余按「非 0/3 即充电中」处理。
            val chargingFlag = str("chargingFlag")
            val charging = chargingFlag?.let { it != "0" && it != "3" }

            // ---- 充电枪：两个字段合起来判 ----
            // 2026-12-10 直流快充实测：chargingGun=0 而 fastChargingGunState=1。
            // 即 chargingGun 表达的是**交流慢充口**，快充枪状态在另一个字段；
            // 只看 chargingGun 会把正在快充的车显示成「未插入」（本次 bug 根因）。
            // 任一为「已插」即已插；两个都缺失才算未知。
            val slowGun = str("chargingGun")?.let { it != "0" }
            val fastGun = str("fastChargingGunState")?.let { it != "0" }
            val gunPlugged = when {
                slowGun == true || fastGun == true -> true
                slowGun == null && fastGun == null -> null
                else -> false
            }

            // ---- 充电功率：instRegenPower（实测 kW，正值=充入） ----
            // 不用 totalVoltage × totalCurrent：同一时刻实测为
            // 306.1 V × (−59.3 A) ≈ −18.2 kW，是电池端净功率且带负号，
            // 与桩输出功率不是同一个量。
            // 只在充电中取值——行驶中动能回收也会让该字段为正，
            // 那时把它当「充电功率」显示是错的。
            val powerKw = valid(dbl("instRegenPower"))
                ?.takeIf { charging == true && it > 0.0 && it <= 250.0 }

            // ---- 剩余充满时间：remainingCharge 单位为分钟（实测 42–44） ----
            // 未插枪时实测 65535 哨兵，valid() 已滤掉；0 与超 24 小时同样不显示。
            val remain = valid(dbl("remainingCharge"))?.takeIf { it > 0 && it <= 24 * 60 }
            val fastRemain = valid(dbl("remainingFastCharge"))?.takeIf { it > 0 && it <= 24 * 60 }

            // ---- 电池电压 / 电流：电池端读数，不参与充电功率计算（见上） ----
            // 不按充电状态门控：实测停车开空调时同样上报（298.6 V / +4.5 A）。
            // 但高压系统休眠时两者都是 0.0，那是无读数，不能显示成「0 V」。
            // 区间外的值同样视为异常，不显示。
            val batteryVoltage = valid(dbl("totalVoltage"))
                ?.takeIf { it > 0.0 && it <= 1000.0 }
            val batteryCurrent = valid(dbl("totalCurrent"))
                ?.takeIf { it != 0.0 && abs(it) <= 1000.0 }

            // ---- 电池功率：电压 × 电流（电池端净功率），电压或电流无读数时同样无读数 ----
            val batteryPowerKw = if (batteryVoltage != null && batteryCurrent != null) {
                batteryVoltage * batteryCurrent / 1000.0
            } else {
                null
            }

            return VehicleSnapshot(
                dataTime = str("time"),
                online = str("online")?.let { it == "1" },
                batteryPercent = valid(int("electricitySurplus")?.toDouble())?.toInt(),
                rangeKm = valid(int("comprehensiveMileage")?.toDouble())?.toInt(),
                rangeCltcKm = valid(int("comprehensiveMileageCltc")?.toDouble())?.toInt(),
                odometerKm = valid(dbl("odometer")),
                // doorLock: 0=已锁, 1=已解锁
                doorLocked = str("doorLock")?.let { it == "0" },
                // 车门原始码未在 QQ3 上逐值核实（车窗已于 2026-12-11 核实，见 WindowMode）
                doorsClosed = doors.takeIf { l -> l.all { it != null } }
                    ?.let { l -> l.all { it == "0" } },
                windowsClosed = windows.takeIf { l -> l.all { it != null } }
                    ?.let { l -> l.all { it == "2" } },
                windowMode = WindowMode.fromCodes(windows),
                // 2026-12-10 双向实测确认：未开空调时 airState=1，
                // 开空调（制热 28℃）后 airState=0 → 0=开 / 1=关。
                airOn = str("airState")?.let { it == "0" },
                // 左区设定温度；65535 哨兵与 0 都视为未知（0℃ 不可能是设定值）
                airTemperature = valid(dbl("lAreaTemp"))
                    ?.takeIf { it > 0 }?.toInt(),
                charging = charging,
                chargeGunPlugged = gunPlugged,
                batteryTemperature = valid(dbl("batteryTemperature")),
                // 任一轮告警即为告警；四轮全未知时汇总也未知
                tyreWarning = tyreAlarms.takeIf { l -> l.all { it != null } }
                    ?.let { l -> l.any { it == true } },
                tyreAlarms = tyreAlarms,
                parking = str("parkingState")?.let { it == "1" },
                hoodClosed = str("hood")?.let { it == "0" },
                // 255 = 该车无天窗（实测值）
                hasSunroof = sunroof != null && sunroof != 255,
                chargePowerKw = powerKw,
                chargeRemainMinutes = remain?.toInt(),
                fastChargeRemainMinutes = fastRemain?.toInt(),
                // 实测：直流快充中=3，未插枪=0。其余取值未核实，不猜。
                fastCharging = str("fastChargingState")?.let {
                    when (it) {
                        "0" -> false
                        "3" -> true
                        else -> null
                    }
                },
                batteryVoltage = batteryVoltage,
                batteryCurrent = batteryCurrent,
                batteryPowerKw = batteryPowerKw,
                appointmentCharging = str("appointmentChargingStatus")?.let { it != "0" },
                // ⚠️ 车况的 lon/lat 已经是 GCJ02，**不要**再转。
                // 实测（2026-12-09，车停红星美凯龙）：原值反查 AOI「红星美凯龙 4.27m」；
                // 套一次 wgs2gcj 后落到「西湖公园 19m」——即转换会把车挪到隔壁公园。
                // 注意这与其他接口不同：行程 startPlace/endPlace 才是 WGS84（见 GeoCoord）。
                latitude = valid(dbl("lat")),
                longitude = valid(dbl("lon")),
            )
        }
    }

    /**
     * 车况新鲜度：返回分钟数；无法解析时返回 null。
     *
     * ⚠️ 时区陷阱（2026-12-10 修复）：`dataTime` 是**服务端本地时间**
     * （实测 "2026-12-10 07:52:54" 与设备本地时钟同一基准），而
     * [epochSeconds] 做的是纯日历算术、结果按 UTC 解释。若直接把两者相减，
     * 在 UTC+8 下 `nowMillis - ts` 会恒为「-8 小时 + 真实间隔」，
     * 绝大多数情况是负数，被下面 clamp 成 0 —— 表现为**时效提示永远显示
     * 「不到 1 分钟前」或干脆不显示**。
     *
     * 修法：把服务端墙上时间也换算成同一个 epoch 基准，即减去本地时区偏移。
     * 偏移量由平台提供（见 [localUtcOffsetSeconds]），commonMain 不假设时区。
     *
     * [utcOffsetSeconds] 显式可传，便于测试在不依赖真实时区的情况下验证算术。
     */
    fun minutesSinceUpdate(
        nowMillis: Long,
        utcOffsetSeconds: Int = localUtcOffsetSeconds(nowMillis),
    ): Long? {
        val raw = dataTime ?: return null
        // 格式固定为 "yyyy-MM-dd HH:mm:ss"（实测）
        val parts = raw.split(" ", "-", ":")
        if (parts.size < 6) return null
        val nums = parts.mapNotNull { it.toIntOrNull() }
        if (nums.size < 6) return null
        // 服务端给的是本地墙上时间，减掉偏移才是真正的 epoch
        val ts = (epochSeconds(nums[0], nums[1], nums[2], nums[3], nums[4], nums[5]) -
            utcOffsetSeconds) * 1000
        val diff = nowMillis - ts
        return if (diff < 0) 0 else diff / 60_000
    }

    /**
     * 车辆最后在线时间的相对描述，如「2 小时前」。
     *
     * 语义说明：`dataTime` 是车辆最后一次向云端上报的时刻。
     * 车辆离线时该值停在最后一次上报时间，因此等价于「最后在线时间」。
     *
     * 返回 null 表示时间未知（字段缺失或格式异常）。
     */
    fun lastSeenRelative(
        nowMillis: Long,
        utcOffsetSeconds: Int = localUtcOffsetSeconds(nowMillis),
    ): String? {
        val minutes = minutesSinceUpdate(nowMillis, utcOffsetSeconds) ?: return null
        return when {
            // 离线场景下「刚刚」会与「离线」语义冲突（车辆刚断网时 dataTime 仍是刚才），
            // 因此 1 分钟内也给出具体分钟数，而不是模糊的「刚刚」。
            minutes < 1 -> "不到 1 分钟前"
            minutes < 60 -> "$minutes 分钟前"
            minutes < 60 * 24 -> "${minutes / 60} 小时前"
            else -> "${minutes / (60 * 24)} 天前"
        }
    }

    /**
     * 最后在线时间的绝对描述，如「12-09 08:46」。
     *
     * 只保留月-日 时:分，年份在当前场景下无意义，秒级精度也超出需要。
     */
    fun lastSeenAbsolute(): String? {
        val raw = dataTime ?: return null
        val parts = raw.split(" ", "-", ":")
        if (parts.size < 6) return null
        val nums = parts.mapNotNull { it.toIntOrNull() }
        if (nums.size < 6) return null
        fun two(v: Int) = v.toString().padStart(2, '0')
        return "${two(nums[1])}-${two(nums[2])} ${two(nums[3])}:${two(nums[4])}"
    }
}

/**
 * 把年月日时分秒转成 Unix 秒（UTC 基准，仅用于计算相对差值）。
 *
 * 这里不做时区换算——只关心"距今多久"，服务端时间与本机时间同区，
 * 直接按日历算术求差即可。
 */
internal fun epochSeconds(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int): Long {
    // Howard Hinnant 的 days_from_civil 算法
    val yy = if (mo <= 2) y - 1 else y
    val era = (if (yy >= 0) yy else yy - 399) / 400
    val yoe = yy - era * 400
    val mp = (mo + 9) % 12
    val doy = (153 * mp + 2) / 5 + d - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    val days = era.toLong() * 146097 + doe - 719468
    return days * 86400 + h * 3600L + mi * 60L + s
}

/**
 * 四门车窗档位。
 *
 * ## 码值来源（2026-12-11 实车逐值核实，VIN ****4447）
 *
 * 在车边用临时只读探针读 `/asd/v1/rt/data`，
 * 依次手动点关窗 / 留缝 / 开窗，四门 `*WindowState` 的实测取值：
 *
 * | 动作 | frontLeft / frontRight / backLeft / backRight |
 * | --- | --- |
 * | 关窗 | `2` `2` `2` `2` |
 * | 留缝 | `1` `1` `1` `1` |
 * | 开窗 | `3` `3` `3` `3` |
 *
 * 这就是「车端能不能拿到留缝状态」的答案：**能**，且留缝与全开是两个不同的码。
 *
 * ## 为什么 `0` 不用
 *
 * 本轮实测从未出现 `0`。`repo/docs/vehicle-state-fields-zh.md` 明确写着
 * 「禁止用控制请求值反推状态」，而控制参数 `controlType` 是另一套编码
 * （`0=关 / 1=开 / 2=留缝`，见 cloud-protocol.md），与车况上报码**不对应**
 * （关窗控制发 `0`，上报回来是 `2`）。因此 `0` 视为未知，不猜。
 *
 * ## 为什么不能照搬 DTSP 的映射
 *
 * DTSP 的 `windowState` 是 `0=关 / 1=留缝 / 2=? / 3=开`
 * （见 repo/android/.../DTSP.kt:23），NTSP 实测是 `2=关 / 1=留缝 / 3=开`。
 * 两套编码不同，抄错会全盘颠倒。本类型只描述 NTSP。
 *
 * ## 为什么要有 [Transition]
 *
 * 实测动作过程中会上报**四窗不一致**的中间态：留缝开始那一轮出现过
 * `frontLeft=1 frontRight=1 backLeft=3 backRight=1`，下一轮才统一为 `1`。
 * 这时任何一个具体档位都是错的——取多数会把「全关」说成「留缝」，
 * 取第一个会让按钮随机闪一下。因此混合值一律判为 [Transition]：
 * 界面不给任何选中态，等上报统一。
 */
enum class WindowMode {
    /** 四窗全关（上报码全 `2`） */
    Closed,

    /** 四窗留缝（上报码全 `1`） */
    Vent,

    /** 四窗全开（上报码全 `3`） */
    Open,

    /** 四窗码值不一致：动作进行中的中间态，或某扇窗被单独操作过 */
    Transition,

    /** 字段缺失、或出现未核实的码值 */
    Unknown,
    ;

    companion object {
        /** 关窗态的上报码（实测） */
        const val CODE_CLOSED = "2"

        /** 留缝态的上报码（实测） */
        const val CODE_VENT = "1"

        /** 全开态的上报码（实测） */
        const val CODE_OPEN = "3"

        /**
         * 由四门车窗原始码派生档位。
         *
         * [codes] 顺序为 左前 / 右前 / 左后 / 右后（与车图位置对应）。
         * 任一为 null（字段缺失）即 [Unknown]；四值相同且在已知集合内才给具体档位；
         * 四值相同但不在已知集合内同样是 [Unknown]（不猜未核实的码）。
         */
        fun fromCodes(codes: List<String?>): WindowMode {
            if (codes.isEmpty() || codes.any { it == null }) return Unknown
            // 不一致 → 动作进行中，或只动了某几扇窗，两种都不该点亮按钮
            if (codes.distinct().size > 1) return Transition
            return when (codes.first()) {
                CODE_CLOSED -> Closed
                CODE_VENT -> Vent
                CODE_OPEN -> Open
                // 未核实的码值（含 0）：宁可显示「未知」，也不猜成某一档
                else -> Unknown
            }
        }
    }
}
