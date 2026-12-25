package io.github.qq3.shared.ui.nav

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NavStateTest {
    @Test
    fun tabRootsAndOwnersAreConsistent() {
        assertEquals(Route.Home, Tab.HOME.rootRoute)
        assertEquals(Route.Climate, Tab.CLIMATE.rootRoute)
        assertEquals(Route.Profile, Tab.PROFILE.rootRoute)

        Tab.entries.forEach { tab ->
            assertEquals(tab, tab.rootRoute.ownerTab)
        }
    }

    @Test
    fun secondaryRoutesBelongToTheirEntryTabs() {
        val detail = Route.TripTrack("trip-1")
        assertEquals(Tab.HOME, detail.ownerTab)
        assertEquals(Tab.HOME, Route.Trip.ownerTab)
        assertEquals(Tab.HOME, Route.Charging.ownerTab)
        assertEquals(Tab.HOME, Route.Location.ownerTab)
        assertEquals(Tab.PROFILE, Route.CommandHistory.ownerTab)

        val nav = NavState().push(detail)
        assertEquals(Tab.HOME, nav.tab)
        assertEquals(detail, nav.route)
        assertTrue(nav.isSecondary)
        assertTrue(nav.showsBottomNav)
    }

    @Test
    fun selectTabResetsSecondaryPageToTargetRoot() {
        val detail = NavState(tab = Tab.HOME, route = Route.TripTrack("trip-1"))

        // 在二级页左右滑动到相邻 Tab：进入目标 Tab 的根页。
        val swipedToProfile = detail.selectTab(Tab.PROFILE)
        assertEquals(Tab.PROFILE, swipedToProfile.tab)
        assertEquals(Route.Profile, swipedToProfile.route)
        assertFalse(swipedToProfile.isSecondary)

        // 再滑回爱车：回到爱车根页，不恢复之前的二级页。
        val swipedBackHome = swipedToProfile.selectTab(Tab.HOME)
        assertEquals(Tab.HOME, swipedBackHome.tab)
        assertEquals(Route.Home, swipedBackHome.route)
        assertFalse(swipedBackHome.isSecondary)
    }

    @Test
    fun backFromTripTrackReturnsToTripList() {
        val detail = NavState(tab = Tab.HOME, route = Route.TripTrack("trip-1"))
        val back = detail.back()

        assertEquals(Tab.HOME, back.tab)
        assertEquals(Route.Trip, back.route)
        // 行程列表本身现在是爱车 Tab 下的二级页，所以返回后仍是二级页。
        assertTrue(back.isSecondary)
    }

    @Test
    fun backFromOtherSecondaryPagesReturnsToOwnerRoot() {
        val charging = NavState().push(Route.Charging)
        assertEquals(Tab.HOME, charging.tab)
        assertEquals(Route.Home, charging.back().route)

        val location = NavState().push(Route.Location)
        assertEquals(Tab.HOME, location.tab)
        assertEquals(Route.Home, location.back().route)

        val history = NavState().push(Route.CommandHistory)
        assertEquals(Tab.PROFILE, history.tab)
        assertEquals(Route.Profile, history.back().route)
    }

    @Test
    fun systemBackFromRootTabsReturnsHomeAndHomeExits() {
        // 爱车根页：返回 null，由调用方退出应用。
        assertNull(NavState(tab = Tab.HOME, route = Route.Home).systemBack())

        // 座舱环境/空调与我的 Tab：返回爱车，而不是退出应用。
        assertEquals(
            NavState(tab = Tab.HOME, route = Route.Home),
            NavState(tab = Tab.CLIMATE, route = Route.Climate).systemBack(),
        )
        assertEquals(
            NavState(tab = Tab.HOME, route = Route.Home),
            NavState(tab = Tab.PROFILE, route = Route.Profile).systemBack(),
        )
    }

    @Test
    fun systemBackFromSecondaryPagesReturnsToOwnerRoot() {
        val charging = NavState().push(Route.Charging).systemBack()
        assertEquals(Tab.HOME, charging?.tab)
        assertEquals(Route.Home, charging?.route)

        val track = NavState().push(Route.TripTrack("trip-1")).systemBack()
        assertEquals(Tab.HOME, track?.tab)
        assertEquals(Route.Trip, track?.route)
    }
}
