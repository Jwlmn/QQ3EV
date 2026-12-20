package io.github.qq3.shared.ui.nav

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavStateTest {
    @Test
    fun tabRootsAndOwnersAreConsistent() {
        assertEquals(Route.Home, Tab.HOME.rootRoute)
        assertEquals(Route.Control, Tab.CONTROL.rootRoute)
        assertEquals(Route.Trip, Tab.TRIP.rootRoute)
        assertEquals(Route.Profile, Tab.PROFILE.rootRoute)

        Tab.entries.forEach { tab ->
            assertEquals(tab, tab.rootRoute.ownerTab)
        }
    }

    @Test
    fun secondaryRouteBelongsToTripTab() {
        val detail = Route.TripTrack("trip-1")
        assertEquals(Tab.TRIP, detail.ownerTab)

        val nav = NavState().push(detail)
        assertEquals(Tab.TRIP, nav.tab)
        assertEquals(detail, nav.route)
        assertTrue(nav.isSecondary)
        assertTrue(nav.showsBottomNav)
    }

    @Test
    fun selectTabResetsSecondaryPageToTargetRoot() {
        val detail = NavState(tab = Tab.TRIP, route = Route.TripTrack("trip-1"))

        // 在二级页左右滑动到相邻 Tab：进入目标 Tab 的根页。
        val swipedToProfile = detail.selectTab(Tab.PROFILE)
        assertEquals(Tab.PROFILE, swipedToProfile.tab)
        assertEquals(Route.Profile, swipedToProfile.route)
        assertFalse(swipedToProfile.isSecondary)

        // 再滑回行程：回到行程根页，不恢复之前的二级页。
        val swipedBackToTrip = swipedToProfile.selectTab(Tab.TRIP)
        assertEquals(Tab.TRIP, swipedBackToTrip.tab)
        assertEquals(Route.Trip, swipedBackToTrip.route)
        assertFalse(swipedBackToTrip.isSecondary)
    }

    @Test
    fun backFromTripTrackReturnsToTripList() {
        val detail = NavState(tab = Tab.TRIP, route = Route.TripTrack("trip-1"))
        val back = detail.back()

        assertEquals(Tab.TRIP, back.tab)
        assertEquals(Route.Trip, back.route)
        assertFalse(back.isSecondary)
    }
}
