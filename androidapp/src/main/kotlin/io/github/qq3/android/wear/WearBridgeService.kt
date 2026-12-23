package io.github.qq3.android.wear

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import io.github.qq3.android.MainActivity
import io.github.qq3.android.QQ3App
import io.github.qq3.shared.WearRemoteService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * 手环 / 手表远控前台服务。
 *
 * 小米穿戴 SDK 的消息回调依附在手机进程上；进程被杀后设备发来的
 * interconnect 消息就没人处理。用户明确接受常驻通知，因此用前台服务
 * 把桥接层保活，并在通知里明确显示「手环 / 手表远控已开启」。
 */
class WearBridgeService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var bridge: WearBridge

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForegroundCompat()
        bridge = WearBridge(
            context = applicationContext,
            repo = (application as QQ3App).repo,
            scope = scope,
        )
        bridge.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == WearRemoteService.ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        bridge.ensureStarted()
        return START_STICKY
    }

    override fun onDestroy() {
        bridge.stop()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "手环 / 手表远控",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "保持手环 / 手表与 QQ3 远控的连接"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("QQ3 手环 / 手表远控已开启")
            .setContentText("保持连接以接收手环 / 手表发来的车况与车控请求")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
    }

    private companion object {
        const val CHANNEL_ID = "qq3_wear_bridge"
        const val NOTIFICATION_ID = 3107
    }
}
