package io.github.qq3.shared

import android.content.Context
import android.os.Build
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * 应用锁设置：只持久化「是否启用」一个布尔值。
 *
 * 不保存任何指纹、面容或锁屏密码数据——生物识别由系统完成，
 * App 只接收成功/失败结果。
 */
class AppLockStore(context: Context) {
    private val prefs =
        context.applicationContext.getSharedPreferences("qq3_app_lock", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        }

    private companion object {
        const val KEY_ENABLED = "enabled"
    }
}

/**
 * 生物识别应用锁。
 *
 * 验证方式：优先指纹/面容，同时允许系统锁屏密码（PIN/图案/密码）兜底。
 * Android 10 及以下不支持 `BIOMETRIC_STRONG | DEVICE_CREDENTIAL` 组合，
 * 因此降级为 `BIOMETRIC_WEAK | DEVICE_CREDENTIAL`。
 */
class AppLock(private val activity: FragmentActivity) {
    private val store = AppLockStore(activity)

    var enabled: Boolean
        get() = store.enabled
        set(value) {
            store.enabled = value
        }

    private fun allowedAuthenticators(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }

    /** 当前设备是否有可用的验证方式（生物识别或系统锁屏密码）。 */
    fun canAuthenticate(): Boolean =
        BiometricManager.from(activity).canAuthenticate(allowedAuthenticators()) ==
            BiometricManager.BIOMETRIC_SUCCESS

    /**
     * 锁定期间打开窗口的 FLAG_SECURE：最近任务预览与截屏都不显示车辆内容。
     * 解锁后清除，正常截图不受影响。
     */
    fun setSecureWindow(secure: Boolean) {
        if (secure) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /**
     * 弹出系统验证。
     *
     * 回调在系统指定的主线程执行；单次生物特征不匹配不会结束验证
     * （系统弹窗会继续等待重试），只有成功或最终取消/出错才回调。
     */
    fun authenticate(
        title: String,
        subtitle: String,
        onResult: (success: Boolean, errorMessage: String?) -> Unit,
    ) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onResult(true, null)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onResult(false, biometricErrorMessage(errorCode, errString))
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            // 允许 DEVICE_CREDENTIAL 时不能设置 negativeButtonText（系统会显示
            // 「使用锁屏密码」入口，取消由系统返回键/弹窗自身处理）。
            .setAllowedAuthenticators(allowedAuthenticators())
            .build()
        prompt.authenticate(info)
    }
}

/** 把系统错误码翻译成简短中文提示，避免把英文系统文案直接甩给用户。 */
internal fun biometricErrorMessage(errorCode: Int, errString: CharSequence): String =
    when (errorCode) {
        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
        BiometricPrompt.ERROR_USER_CANCELED,
        BiometricPrompt.ERROR_CANCELED -> "验证已取消"
        BiometricPrompt.ERROR_LOCKOUT -> "尝试次数过多，请稍后再试或使用锁屏密码"
        BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> "生物识别已被锁定，请使用锁屏密码"
        BiometricPrompt.ERROR_NO_BIOMETRICS -> "未录入指纹或面容，请使用锁屏密码"
        BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL -> "设备未设置锁屏密码"
        BiometricPrompt.ERROR_HW_UNAVAILABLE -> "生物识别暂时不可用，请稍后再试"
        BiometricPrompt.ERROR_HW_NOT_PRESENT -> "设备不支持生物识别"
        BiometricPrompt.ERROR_SECURITY_UPDATE_REQUIRED -> "需要先安装系统安全更新"
        else -> errString.toString().ifBlank { "验证失败，请重试" }
    }
