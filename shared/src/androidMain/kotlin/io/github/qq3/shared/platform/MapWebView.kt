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

    init {
        // 地图页没有文本输入，WebView 不需要持有 Android View 焦点。
        //
        // 实测（Android 17 / WebView 158）：点击页面里的 <button>（卫星切换）时，
        // Chromium 会因 DOM 元素获得焦点而给 WebView 申请 View 焦点。之后返回时
        // WebView 带着焦点被移除，ViewGroup 会调 rootViewRequestFocus() 把焦点
        // 还给根视图，触发 Compose 在组合变更未应用完时同步重测 Pager，
        // 抛 "LayoutNode should be attached to an owner" 直接崩溃退出。
        // 拖动地图不申请焦点，所以只有点过按钮才会复现。
        isFocusable = false
        isFocusableInTouchMode = false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            requestDisallowInterceptTouchEvent(true)
        }
        return super.onTouchEvent(event)
    }
}
