package io.github.qq3.android

import android.app.Application
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import io.github.qq3.shared.SessionStore
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android 凭据存储：AES-GCM 加密后写入 SharedPreferences，
 * 密钥由 Android Keystore 托管（不可导出）。
 *
 * 绝不存明文会话——会话里含 accessToken 与 sdk_token。
 */
class KeystoreSessionStore(context: Context) : SessionStore {

    private val prefs = context.getSharedPreferences("qq3_session", Context.MODE_PRIVATE)
    private val alias = "qq3_session_key"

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
                .build()
        )
        return gen.generateKey()
    }

    override fun load(): String? {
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

    override fun save(json: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val body = cipher.doFinal(json.toByteArray(Charsets.UTF_8))
        val combined = cipher.iv + body
        prefs.edit().putString("blob", Base64.encodeToString(combined, Base64.NO_WRAP)).apply()
    }

    override fun clear() {
        prefs.edit().remove("blob").apply()
    }
}

class QQ3App : Application() {
    override fun onCreate() {
        super.onCreate()
        // 手环桥接的安全闸门：进程由前台服务单独拉起时按「应用锁已锁定」处理；
        // App 解锁后由组合层放开。
        io.github.qq3.shared.WearBridgeGate.init(this)
        // 本机诊断日志（「我的 → 诊断日志」清理 / 导出）
        io.github.qq3.shared.DiagLog.init(this)
    }

    /** 行程本地库（SQLite）：历史行程与地名缓存落盘，避免厂商过期后丢失。 */
    val tripStore by lazy { io.github.qq3.shared.platform.AndroidTripStore(this) }

    val repo by lazy {
        io.github.qq3.shared.QQ3Repository(
            store = KeystoreSessionStore(this),
            tripStore = tripStore,
        )
    }
}
