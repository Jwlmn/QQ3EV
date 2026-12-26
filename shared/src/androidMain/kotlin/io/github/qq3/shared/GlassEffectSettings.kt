package io.github.qq3.shared

import android.content.Context

/**
 * 「毛玻璃特效」开关的本机设置。
 *
 * 默认关闭。内容卡片默认是纯白 + 发丝描边；只有用户在「我的」里主动开启后，
 * 卡片才改用 Haze 云母材质，透出环境底的冷暖色。
 *
 * 为什么默认关：玻璃卡片每帧都要做离屏模糊与折射合成，首页一屏约 8 张，
 * 真机实测中位帧耗时约 16ms，跟不上 120Hz（每帧 8.3ms），滚动会明显掉帧。
 * 底部导航栏与 Toast 的玻璃不受此开关影响。
 */
class GlassEffectSettings(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("qq3_glass_effect", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(value) {
            prefs.edit().putBoolean("enabled", value).apply()
        }
}
