package io.github.qq3.shared.platform

import android.content.Context
import android.view.MotionEvent
import android.webkit.WebView

/**
 * 地图用 WebView：手指落在 WebView 上时请求父级不要拦截触摸事件。
 *
 * 外层是 HorizontalPager。Compose 的 AndroidView 互操作默认会让 Compose
 * 父级先处理移动事件，导致横向拖动被 Pager 抢去切页、地图无法平移。
 * 这里在 ACTION_DOWN 时沿 View 树向上请求 disallow intercept，AndroidView
 * 的互操作层会据此改为先派发给 WebView；WebView 自身的平移/缩放不受影响。
 */
internal class MapWebView(context: Context) : WebView(context) {
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            requestDisallowInterceptTouchEvent(true)
        }
        return super.onTouchEvent(event)
    }
}
