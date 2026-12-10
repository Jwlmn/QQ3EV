package io.github.qq3.shared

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
    /** 预约充电状态，来源 `appointmentChargingStatus`；枚举含义未核实。 */
    val appointmentCharging: Boolean? = null,
    /** 纬度（**GCJ02**，服务端原生就是，未做转换；可直接画在高德地图上） */
    val latitude: Double? = null,
    /** 经度（**GCJ02**，同上） */
    val longitude: Double? = null,
) {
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

            return VehicleSnapshot(
                dataTime = str("time"),
                online = str("online")?.let { it == "1" },
                batteryPercent = valid(int("electricitySurplus")?.toDouble())?.toInt(),
                rangeKm = valid(int("comprehensiveMileage")?.toDouble())?.toInt(),
                rangeCltcKm = valid(int("comprehensiveMileageCltc")?.toDouble())?.toInt(),
                odometerKm = valid(dbl("odometer")),
                // doorLock: 0=已锁, 1=已解锁
                doorLocked = str("doorLock")?.let { it == "0" },
                // 车门/车窗原始码未在 QQ3 上逐值核实，仅在全部为同一值时给出结论
                doorsClosed = doors.takeIf { l -> l.all { it != null } }
                    ?.let { l -> l.all { it == "0" } },
                windowsClosed = windows.takeIf { l -> l.all { it != null } }
                    ?.let { l -> l.all { it == "2" } },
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
