package io.github.qq3.shared

/**
 * 需要通知用户的车辆状态变化。
 *
 * 设计原则：只对**有意义的变化**通知，避免骚扰。
 * 例如「车门从关到开」不算事件（用户自己开的），
 * 但「充电完成」「胎压告警」「电量过低」值得提醒。
 */
enum class AlertKind(val title: String) {
    CHARGE_STARTED("开始充电"),
    CHARGE_COMPLETED("充电完成"),
    CHARGE_GUN_PLUGGED("充电枪已连接"),
    CHARGE_GUN_REMOVED("充电枪已拔出"),
    TYRE_WARNING("胎压告警"),
    TYRE_RECOVERED("胎压恢复正常"),
    LOW_BATTERY("电量过低"),
    DOOR_UNLOCKED("车辆已解锁"),
    WINDOW_OPENED("车窗已打开"),
    OFFLINE("车辆离线"),
    ONLINE("车辆已上线"),
}

/** 一条待展示的通知。 */
data class VehicleAlert(
    val kind: AlertKind,
    val detail: String,
)

/**
 * 状态变化检测器。
 *
 * 用法：持有上一次的快照，每次刷新后调用 [diff] 得到变化列表。
 * 这是纯函数式设计——不依赖时间、不依赖平台，便于单测。
 */
object AlertDetector {

    /** 电量低于该阈值时提醒（%） */
    const val LOW_BATTERY_THRESHOLD = 20

    /**
     * 对比两次快照，返回需要通知的变化。
     *
     * [previous] 为 null 时（首次加载）不产生任何通知——
     * 否则一打开 App 就会收到一堆「充电枪已连接」之类的历史状态。
     */
    fun diff(previous: VehicleSnapshot?, current: VehicleSnapshot): List<VehicleAlert> {
        if (previous == null) return emptyList()
        val alerts = mutableListOf<VehicleAlert>()

        // 充电状态
        // 要求 previous 与 current 都已知（非 null）才算一次真实变化，
        // 否则「已知 → 未知」会被误报成「停止充电」。
        val prevCharging = previous.charging
        val curCharging = current.charging
        if (prevCharging != null && curCharging != null && prevCharging != curCharging) {
            if (curCharging) {
                alerts += VehicleAlert(
                    AlertKind.CHARGE_STARTED,
                    "车辆已开始充电，当前电量 ${current.batteryPercent ?: "?"}%",
                )
            } else {
                alerts += VehicleAlert(
                    AlertKind.CHARGE_COMPLETED,
                    "车辆已停止充电，当前电量 ${current.batteryPercent ?: "?"}%",
                )
            }
        }

        // 充电枪：同样要求两端已知
        val prevGun = previous.chargeGunPlugged
        val curGun = current.chargeGunPlugged
        if (prevGun != null && curGun != null && prevGun != curGun) {
            alerts += if (curGun) {
                VehicleAlert(AlertKind.CHARGE_GUN_PLUGGED, "检测到充电枪已插入")
            } else {
                VehicleAlert(AlertKind.CHARGE_GUN_REMOVED, "充电枪已拔出")
            }
        }

        // 胎压：只有从正常变为告警才提醒，避免重复
        if (previous.tyreWarning == false && current.tyreWarning == true) {
            val bad = current.tyreAlarms.withIndex()
                .filter { it.value == true }
                .joinToString("、") { wheelLabel(it.index) }
            alerts += VehicleAlert(
                AlertKind.TYRE_WARNING,
                if (bad.isNotEmpty()) "$bad 轮胎压异常" else "检测到胎压异常",
            )
        }
        if (previous.tyreWarning == true && current.tyreWarning == false) {
            alerts += VehicleAlert(AlertKind.TYRE_RECOVERED, "四轮胎压均已恢复正常")
        }

        // 车锁：只报「已锁 → 已解锁」这一个方向。
        //
        // 为什么单向：解锁是需要提醒的安全事件（钥匙在口袋里被误触、车辆停在
        // 路边被解锁）。反向的「上锁」是用户期望的结果，专门推一条只是噪音。
        //
        // 为什么要求两端已知：与上面其它分支保持一致——「已知 → 未知」不能算解锁。
        // 这条的实用场景是：App 开着时用物理钥匙解锁，此前界面既不刷新、
        // 也不会有任何提示；现在轮询 15 秒跟上后会同时推一条通知。
        val prevLocked = previous.doorLocked
        val curLocked = current.doorLocked
        if (prevLocked != null && curLocked != null && prevLocked && !curLocked) {
            alerts += VehicleAlert(AlertKind.DOOR_UNLOCKED, "车辆已解锁，请确认是否为本人操作")
        }

        // 车窗：只报「全关 → 未全关」。
        //
        // windowsClosed 是三态：全关 / 未全关 / 未知，四门原始码未逐值核实，
        // 因此这里只描述「不再全部关闭」，不断言具体哪扇窗开了——那是猜的。
        val prevWindows = previous.windowsClosed
        val curWindows = current.windowsClosed
        if (prevWindows != null && curWindows != null && prevWindows && !curWindows) {
            alerts += VehicleAlert(AlertKind.WINDOW_OPENED, "检测到车窗未完全关闭")
        }

        // 电量跌破阈值（只在跨过阈值那一次提醒）
        val prevPct = previous.batteryPercent
        val curPct = current.batteryPercent
        if (prevPct != null && curPct != null &&
            prevPct > LOW_BATTERY_THRESHOLD && curPct <= LOW_BATTERY_THRESHOLD
        ) {
            alerts += VehicleAlert(AlertKind.LOW_BATTERY, "电量已降至 $curPct%，建议尽快充电")
        }

        // 在线状态（两端都已知才比较，与上面保持一致）
        val prevOnline = previous.online
        val curOnline = current.online
        if (prevOnline != null && curOnline != null && prevOnline != curOnline) {
            alerts += if (curOnline) {
                VehicleAlert(AlertKind.ONLINE, "车辆已重新上线")
            } else {
                VehicleAlert(AlertKind.OFFLINE, "车辆已离线，远程控制可能不可用")
            }
        }

        return alerts
    }

    private fun wheelLabel(index: Int): String = when (index) {
        0 -> "左前"
        1 -> "右前"
        2 -> "左后"
        3 -> "右后"
        else -> "第${index + 1}轮"
    }
}

/**
 * 平台通知发送器。
 *
 * Android 用 NotificationManager。
 * 实现放在各平台源集，共享层只依赖这个接口。
 */
interface Notifier {
    fun notify(alert: VehicleAlert)
}
