package io.github.qq3.shared.ui.nav

import io.github.qq3.shared.ui.components.IconKind

/**
 * 底部导航的 Tab。
 *
 * 「爱车」是概览与入口，「控制」是操作，「行程」是行程记录，「我的」是账号与设置。
 *
 * 没有独立的「状态」Tab（2026-12-12 删除）：开关状态、驻车与累计里程已并入
 * 爱车页，单独一页只是重复同一份快照。
 */
enum class Tab(
    val label: String,
    val icon: IconKind,
) {
    /** 纯展示：车图 + 四轮胎压 + 三指标 + 当前位置 */
    HOME("爱车", IconKind.Car),

    /** 6 个控制动作 + 空调 + 电量与预约充电（全部内联） */
    CONTROL("控制", IconKind.Lock),

    /** 行程记录：行程列表 + 单次轨迹（三级页） */
    TRIP("行程", IconKind.Location),

    PROFILE("我的", IconKind.User),
}

/**
 * 二级页面。
 *
 * 用密封类而非字符串路由：类型安全，且新增页面时编译器会提示补全 when。
 */
sealed interface Route {
    data object Home : Route
    data object Control : Route
    data object Profile : Route

    /** 行程记录列表（Tab 根页面，见 [Tab.TRIP]） */
    data object Trip : Route

    /**
     * 单次行程轨迹（三级页，从行程记录列表点击进入）。
     *
     * [id] 是服务端行程 id；用它定位要展示的那一段。
     * 返回时回到 [Trip] 列表页（见 NavState.back 的两级回退）。
     */
    data class TripTrack(val id: String) : Route
}

/**
 * 每个 Tab 的根页面。
 *
 * 滑动切换 Tab 或点击底部导航时，都回到目标 Tab 的根页面。
 * 二级页不在这里，它们通过 [ownerTab] 归属到某个 Tab。
 */
val Tab.rootRoute: Route
    get() = when (this) {
        Tab.HOME -> Route.Home
        Tab.CONTROL -> Route.Control
        Tab.TRIP -> Route.Trip
        Tab.PROFILE -> Route.Profile
    }

/**
 * 页面所属的 Tab。
 *
 * 二级页（如行程轨迹）仍属于进入它的那个 Tab。Pager 用它决定
 * 「当前页是否应该展示二级页」——滑动到别的 Tab 时，目标页只展示根页，
 * 滑回原 Tab 时也回到根页（与点击底部导航一致）。
 */
val Route.ownerTab: Tab
    get() = when (this) {
        Route.Home -> Tab.HOME
        Route.Control -> Tab.CONTROL
        Route.Trip, is Route.TripTrack -> Tab.TRIP
        Route.Profile -> Tab.PROFILE
    }

/**
 * 导航状态。
 *
 * 设计取舍：不做完整路由栈（无需返回多级），
 * 只维护「当前 Tab」+「当前二级页」。
 * 进入二级页时记录来源 Tab，返回时回到该 Tab。
 */
data class NavState(
    val tab: Tab = Tab.HOME,
    val route: Route = Route.Home,
) {
    /**
     * 是否处于二级页（需要拦截系统返回、回到上级页面）。
     *
     * ⚠️ 这个属性**只**管返回语义，不要用它决定底部导航显隐——见 [showsBottomNav]。
     */
    val isSecondary: Boolean
        get() = route !in TAB_ROOTS

    /**
     * 是否显示底部导航。
     *
     * 与 [isSecondary] 分开，是因为两者在「行程轨迹」页上诉求相反：
     * - 导航要显示（用户希望从轨迹页也能切 Tab）
     * - 返回仍要回列表（不能把三级页当根页，否则系统返回会退出应用）
     *
     * 若直接把它加进 [TAB_ROOTS]，`isSecondary` 会连带变 false，
     * 返回手势就失效了——这是拆成两个属性的唯一原因。
     */
    val showsBottomNav: Boolean
        get() = !isSecondary || route is Route.TripTrack

    /** 点击底部 Tab：切 Tab 并回到该 Tab 的根页面 */
    fun selectTab(target: Tab): NavState = NavState(
        tab = target,
        route = target.rootRoute,
    )

    /**
     * 进入二级页。
     *
     * 同时把 tab 对齐到页面所属 Tab，避免出现「tab 还是旧页、route 已属于
     * 另一个 Tab」的非法状态；Pager 的页内容按 [Route.ownerTab] 归属渲染。
     */
    fun push(target: Route): NavState = copy(
        tab = target.ownerTab,
        route = target,
    )

    /**
     * 返回。
     *
     * 只有「行程详情」有真正的上级页面（行程记录列表），单独处理；
     * 其余二级页一律回当前 Tab 的根页面。
     */
    fun back(): NavState = copy(
        route = when (route) {
            is Route.TripTrack -> Route.Trip
            else -> tab.rootRoute
        },
    )

    private companion object {
        /** 各 Tab 的根页面。判断「是否二级页」与「返回去哪」都以它为准。 */
        val TAB_ROOTS: Set<Route> = Tab.entries.mapTo(mutableSetOf()) { it.rootRoute }
    }
}
