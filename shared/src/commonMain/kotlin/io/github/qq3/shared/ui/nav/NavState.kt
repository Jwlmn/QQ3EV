package io.github.qq3.shared.ui.nav

import io.github.qq3.shared.ui.components.IconKind

/**
 * 底部导航的 Tab。
 *
 * 2026-12-25 UI 重构后采用三 Tab：
 * - 「爱车」是概览与快捷入口；
 * - 「空调」专注空调开关与目标温度；
 * - 「我的」是账号与本机设置。
 *
 * 安全页与车辆健康页已移除；行程、充电与续航、当前位置改为二级页，
 * 不再占用底部导航。
 */
enum class Tab(
    val label: String,
    val icon: IconKind,
) {
    /** 概览：车图 Hero + 续航/充电 + 快捷操作 + 座舱/健康/位置/行程入口 */
    HOME("爱车", IconKind.Car),

    /** 空调：开关 + 15–31℃ 温度设定 + 开启时长（保留 App 层防抖与待确认语义） */
    CLIMATE("空调", IconKind.Snowflake),

    PROFILE("我的", IconKind.User),
}

/**
 * 二级页面。
 *
 * 用密封类而非字符串路由：类型安全，且新增页面时编译器会提示补全 when。
 */
sealed interface Route {
    data object Home : Route
    data object Climate : Route
    data object Profile : Route

    /** 行程记录列表（从爱车页进入的二级页） */
    data object Trip : Route

    /**
     * 单次行程轨迹（从行程记录列表点击进入）。
     *
     * [id] 是服务端行程 id；用它定位要展示的那一段。
     * 返回时回到 [Trip] 列表页（见 NavState.back 的两级回退）。
     */
    data class TripTrack(val id: String) : Route

    /** 充电管理（电量明细 + 预约充电，从爱车页进入）。 */
    data object Charging : Route

    /** 当前位置（真实地图 + 导航/寻车/刷新，从爱车页的紧凑卡进入）。 */
    data object Location : Route

    /** 指令记录完整列表（从「我的 → 近期指令」卡片进入）。 */
    data object CommandHistory : Route
}

/**
 * 页面状态的保存键，供 `SaveableStateHolder.SaveableStateProvider` 使用。
 *
 * App 用 `when (route)` 直接切换页面，进入二级页时原页面会离开组合树，
 * 其中的 `rememberScrollState` / `rememberLazyListState` 随之销毁，返回时就回到了顶部。
 * 以此键把页面状态存进 holder，页面重新组合时即可恢复到离开时的滚动位置。
 *
 * [Route.TripTrack] 带上行程 id：不同行程的详情各自保留状态，避免打开另一条行程时
 * 继承上一条的滚动位置。
 */
val Route.stateKey: String
    get() = when (this) {
        Route.Home -> "Home"
        Route.Climate -> "Climate"
        Route.Profile -> "Profile"
        Route.Trip -> "Trip"
        is Route.TripTrack -> "TripTrack/${id}"
        Route.Charging -> "Charging"
        Route.Location -> "Location"
        Route.CommandHistory -> "CommandHistory"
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
        Tab.CLIMATE -> Route.Climate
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
        Route.Climate -> Tab.CLIMATE
        Route.Trip, is Route.TripTrack, Route.Charging,
        Route.Location -> Tab.HOME
        Route.Profile -> Tab.PROFILE
        Route.CommandHistory -> Tab.PROFILE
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
     * 参考图的二级页仍保留底部导航，用户随时可以切到别的 Tab；
     * 返回语义仍由 [isSecondary] 决定（二级页返回上级，而不是退出应用）。
     */
    val showsBottomNav: Boolean
        get() = true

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

    /**
     * 系统返回键/返回手势的统一处理。
     *
     * - 二级页：回所属 Tab 根页（行程轨迹先回行程列表）；
     * - 非「爱车」Tab 根页：切回「爱车」；
     * - 「爱车」根页：返回 null，由调用方退出应用。
     *
     * 这样从「座舱环境」卡片进入空调页后返回会回到爱车，而不是直接退出。
     */
    fun systemBack(): NavState? = when {
        isSecondary -> back()
        tab != Tab.HOME -> selectTab(Tab.HOME)
        else -> null
    }

    private companion object {
        /** 各 Tab 的根页面。判断「是否二级页」与「返回去哪」都以它为准。 */
        val TAB_ROOTS: Set<Route> = Tab.entries.mapTo(mutableSetOf()) { it.rootRoute }
    }
}
