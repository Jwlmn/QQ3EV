package io.github.qq3.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import io.github.qq3.shared.Notifier
import io.github.qq3.shared.VehicleAlert

/**
 * Android 通知实现。
 *
 * 用 NotificationCompat 风格的手写通知（避免引入 androidx.core 依赖，
 * 项目已有 activity-compose，足够用）。
 *
 * Android 13+ 需要 POST_NOTIFICATIONS 运行时权限，
 * 未授权时静默失败——不弹错误打扰用户。
 */
class AndroidNotifier(private val context: Context) : Notifier {

    private val manager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        createChannel()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "车辆状态提醒",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "充电、胎压、电量、在线状态变化提醒"
        }
        manager.createNotificationChannel(channel)
    }

    private fun hasPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    override fun notify(alert: VehicleAlert) {
        if (!hasPermission()) return

        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
            .setContentTitle("奇瑞 QQ3 · ${alert.kind.title}")
            .setContentText(alert.detail)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setAutoCancel(true)
            .build()

        runCatching {
            manager.notify(alert.kind.ordinal, notification)
        }
    }

    private companion object {
        const val CHANNEL_ID = "qq3_vehicle_alerts"
    }
}
