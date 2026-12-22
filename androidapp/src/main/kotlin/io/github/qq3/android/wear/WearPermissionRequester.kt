package io.github.qq3.android.wear

import android.content.Context
import android.util.Log
import com.xiaomi.xms.wearable.Wearable
import com.xiaomi.xms.wearable.auth.Permission

/**
 * 在 Activity 前台时申请小米穿戴 DEVICE_MANAGER 权限。
 *
 * SDK 文档示例在 Activity 里调用 requestPermission；后台服务里也尝试过，
 * 但部分系统/MIUI 版本可能要求前台 Activity。这里做一次带节流的兜底。
 */
object WearPermissionRequester {
    private const val TAG = "QQ3Wear"
    private const val RETRY_MS = 60_000L

    @Volatile
    private var lastAttemptAt: Long = 0L

    fun requestIfNeeded(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastAttemptAt < RETRY_MS) return
        lastAttemptAt = now

        val nodeApi = Wearable.getNodeApi(context)
        val authApi = Wearable.getAuthApi(context)
        nodeApi.connectedNodes
            .addOnSuccessListener { nodes ->
                val node = nodes.firstOrNull() ?: return@addOnSuccessListener
                authApi.checkPermissions(
                    node.id,
                    arrayOf(Permission.DEVICE_MANAGER, Permission.NOTIFY),
                )
                    .addOnSuccessListener { granted ->
                        if (granted.getOrNull(0) == true) return@addOnSuccessListener
                        authApi.requestPermission(
                            node.id,
                            Permission.DEVICE_MANAGER,
                            Permission.NOTIFY,
                        )
                            .addOnSuccessListener {
                                Log.d(TAG, "activity permission request succeeded")
                            }
                            .addOnFailureListener {
                                Log.w(TAG, "activity permission request failed", it)
                            }
                    }
                    .addOnFailureListener {
                        Log.w(TAG, "activity checkPermissions failed", it)
                    }
            }
            .addOnFailureListener { Log.w(TAG, "activity connectedNodes failed", it) }
    }
}
