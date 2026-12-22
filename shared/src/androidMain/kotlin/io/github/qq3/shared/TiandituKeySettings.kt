package io.github.qq3.shared

import android.content.Context

/**
 * 天地图密钥设置：只保存在本机 SharedPreferences，由用户在「我的 → 地图」填写。
 *
 * - [webKey]：浏览器端类型，WebView 里的 JS API 4.0 地图
 * - [androidKey]：Android 平台类型，起终点逆地理编码
 *
 * 两种 Key 类型不同、不能互换。密钥仅在本机使用，不写入日志、不上传。
 */
class TiandituKeySettings(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("qq3_tianditu_keys", Context.MODE_PRIVATE)

    val webKey: String get() = prefs.getString(KEY_WEB, null).orEmpty()
    val androidKey: String get() = prefs.getString(KEY_ANDROID, null).orEmpty()

    fun save(webKey: String, androidKey: String) {
        prefs.edit()
            .putString(KEY_WEB, webKey.trim())
            .putString(KEY_ANDROID, androidKey.trim())
            .apply()
    }

    fun clear() {
        prefs.edit()
            .remove(KEY_WEB)
            .remove(KEY_ANDROID)
            .apply()
    }

    private companion object {
        const val KEY_WEB = "web_key"
        const val KEY_ANDROID = "android_key"
    }
}
