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
     * 来源：`totalVoltage × totalCurrent`。**单位假设未实车确认**——
     * 这两个字段在 SDK 文档、六端实现与测试向量里都没有登记单位，
     * 电压按 V、电流按 A 推算，并对结果做合理性区间过滤（0.1–250 kW）。
     * 超出区间视为单位假设不成立，返回 null 而不是显示一个离谱的数字。
     */
    val chargePowerKw: Double? = null,
    /**
     * 预计剩余充满时间（分钟）。
     *
     * 来源：`remainingCharge`。实车样本里该字段常为 `65535`（uint16 无效哨兵），
     * 单位（分钟/秒）未确认，此处按**分钟**解析并过滤不合理值。
     * 充电时才能拿到有效值，未充电通常为哨兵。
     */
    val chargeRemainMinutes: Int? = null,
    /** 快充剩余时间（分钟），来源 `remainingFastCharge`，单位同样未确认。 */
    val fastChargeRemainMinutes: Int? = null,
    /** 是否快充中，来源 `fastChargingState`；枚举含义未逐值核实。 */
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

            // ---- 充电功率：电压 × 电流，单位未实车确认 ----
            // totalVoltage 向量样本 "400"（按 V 解析）；totalCurrent 无任何样本。
            // 若两者单位假设错误（如电流是 0.1A），乘积会落在合理区间外，
            // 下面的 takeIf 会把它过滤成 null——宁可显示「—」也不显示错数。
            val voltage = valid(dbl("totalVoltage"))
            val current = valid(dbl("totalCurrent"))
            val rawPower = if (voltage != null && current != null && voltage > 0 && current > 0) {
                voltage * current / 1000.0 // W → kW
            } else null
            val powerKw = rawPower?.takeIf { it in 0.1..250.0 }

            // ---- 剩余充满时间：单位未确认，按分钟解析 ----
            // remainingCharge 实测常为 65535 哨兵；valid() 已滤掉 65535/255。
            // 再滤掉 0 与超过 24 小时的值：慢充一般不超过 24 小时，
            // 超出说明单位不是分钟（可能是秒），此时不显示而不是瞎换算。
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
                airOn = str("airState")?.let { it == "0" },
                charging = str("chargingFlag")?.let { it != "0" && it != "3" },
                chargeGunPlugged = str("chargingGun")?.let { it != "0" },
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
                // fastChargingState / appointmentChargingStatus 枚举含义未核实，
                // 只按「非 0 即真」处理，与 chargingFlag 的既有约定保持一致。
                fastCharging = str("fastChargingState")?.let { it != "0" },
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
