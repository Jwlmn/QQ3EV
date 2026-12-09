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
                // ⚠️ 车况的 lon/lat 已经是 GCJ02，**不要**再转。
                // 实测（2026-12-09，车停红星美凯龙）：原值反查 AOI「红星美凯龙 4.27m」；
                // 套一次 wgs2gcj 后落到「西湖公园 19m」——即转换会把车挪到隔壁公园。
                // 注意这与其他接口不同：行程 startPlace/endPlace 才是 WGS84（见 GeoCoord）。
                latitude = valid(dbl("lat")),
                longitude = valid(dbl("lon")),
            )
        }
    }

    /** 车况新鲜度：返回分钟数；无法解析时返回 null。 */
    fun minutesSinceUpdate(nowMillis: Long): Long? {
        val raw = dataTime ?: return null
        // 格式固定为 "yyyy-MM-dd HH:mm:ss"（实测）
        val parts = raw.split(" ", "-", ":")
        if (parts.size < 6) return null
        val nums = parts.mapNotNull { it.toIntOrNull() }
        if (nums.size < 6) return null
        val ts = epochSeconds(nums[0], nums[1], nums[2], nums[3], nums[4], nums[5]) * 1000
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
    fun lastSeenRelative(nowMillis: Long): String? {
        val minutes = minutesSinceUpdate(nowMillis) ?: return null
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
