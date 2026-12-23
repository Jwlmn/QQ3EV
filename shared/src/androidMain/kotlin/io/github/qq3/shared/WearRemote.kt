package io.github.qq3.shared

import android.content.Context
import android.content.Intent
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 手环 / 手表远控开关。
 *
 * 只持久化「是否开启」一个布尔值；真正的连接由
 * [io.github.qq3.android.wear.WearBridgeService] 前台服务维护。
 */
class WearRemoteSettings(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("qq3_wear_remote", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(value) {
            prefs.edit().putBoolean("enabled", value).apply()
        }
}

/**
 * 手环 / 手表寻车用的控制密码缓存。
 *
 * 与车云会话一样，使用 Android Keystore 托管的 AES-GCM 密钥加密后
 * 写入 SharedPreferences；明文只在本机内存中短暂存在，不进入日志。
 *
 * 这是用户明确选择的取舍：寻车是唯一需要控制密码的远控动作，设备上
 * 每次输入密码不现实，因此允许手机端加密缓存，由手环二次确认后使用。
 */
class WearControlPasswordStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("qq3_wear_control", Context.MODE_PRIVATE)
    private val alias = "qq3_wear_control_password_key"

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return gen.generateKey()
    }

    fun load(): String? {
        val blob = prefs.getString("blob", null) ?: return null
        return runCatching {
            val bytes = Base64.decode(blob, Base64.NO_WRAP)
            val iv = bytes.copyOfRange(0, 12)
            val body = bytes.copyOfRange(12, bytes.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(body), Charsets.UTF_8)
        }.getOrNull()
    }

    fun hasPassword(): Boolean = load()?.isNotBlank() == true

    fun save(password: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val body = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
        val combined = cipher.iv + body
        prefs.edit().putString("blob", Base64.encodeToString(combined, Base64.NO_WRAP)).apply()
    }

    fun clear() {
        prefs.edit().remove("blob").apply()
    }
}

/**
 * 手环桥接的安全闸门。
 *
 * 同包名同签名只能证明「消息来自同一个应用」，不能证明「拿手环的人
 * 有权控制车辆」。因此手机应用锁开启且当前处于锁定态时，桥接层默认
 * 拒绝车况与车控请求，直到用户在手机上解锁。
 *
 * 进程被服务单独拉起时默认按「已锁定」处理（fail closed）；App 前台
 * 解锁后会通过 [appLocked] 放开。
 */
object WearBridgeGate {
    @Volatile
    var appLockEnabled: Boolean = false

    @Volatile
    var appLocked: Boolean = false

    fun init(context: Context) {
        appLockEnabled = AppLockStore(context).enabled
        appLocked = appLockEnabled
    }

    fun isBlocked(): Boolean = appLockEnabled && appLocked
}

/**
 * 手环桥接前台服务的启动/停止入口。
 *
 * 服务实现在 androidapp 模块；shared 不依赖 app 模块，因此用类名
 * 显式构造 Intent，避免循环依赖。
 */
object WearRemoteService {
    const val CLASS_NAME = "io.github.qq3.android.wear.WearBridgeService"
    const val ACTION_START = "io.github.qq3.android.action.WEAR_BRIDGE_START"
    const val ACTION_STOP = "io.github.qq3.android.action.WEAR_BRIDGE_STOP"

    fun start(context: Context) {
        val intent = Intent()
            .setClassName(context.packageName, CLASS_NAME)
            .setAction(ACTION_START)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun stop(context: Context) {
        context.stopService(
            Intent()
                .setClassName(context.packageName, CLASS_NAME)
                .setAction(ACTION_STOP),
        )
    }
}
