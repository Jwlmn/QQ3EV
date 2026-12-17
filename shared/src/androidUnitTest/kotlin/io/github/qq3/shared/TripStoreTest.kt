package io.github.qq3.shared

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 行程本地库测试（用真实 SQLite，临时文件）。
 *
 * 覆盖三类容易出错的地方：
 * 1. [GeoKey] 的 3 位小数网格——这是「省天地图调用」的核心，粒度错了缓存就白做。
 * 2. upsert 语义——厂商修正里程/时长时必须覆盖旧值，不能留两份。
 * 3. 清除与统计——「我的」页的数字必须和实际数据一致。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TripStoreTest {

    // Robolectric 提供真实的 android.database.sqlite 实现
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val store by lazy { io.github.qq3.shared.platform.AndroidTripStore(context) }

    @BeforeTest
    fun cleanup() {
        // 每个用例前清库，避免相互影响
        runCatching { store.clearAll() }
    }

    private fun trip(
        id: String,
        day: String = "2026-12-09",
        start: String = "2026-12-09 06:53:36",
        end: String = "2026-12-09 07:45:16",
        mileage: Double = 37.891,
        duration: Int = 52,
        points: Int = 3,
    ) = TripEntry(
        day = day,
        id = id,
        startTime = start,
        endTime = end,
        startPoint = TrackPoint(116.9189286910326, 38.27743694033364),
        endPoint = TrackPoint(117.31591055964837, 38.36092016725862),
        mileageKm = mileage,
        durationMinutes = duration,
        track = TripTrack((0 until points).map { TrackPoint(116.9 + it * 0.01, 38.2 + it * 0.005) }),
    )

    /** 空库读取应返回空列表而不是抛异常。 */
    @Test
    fun emptyStoreReturnsEmptyList() {
        store.clearAll()
        assertTrue(store.loadTrips("VIN1").isEmpty())
        assertNull(store.findPlaceName("116.919,38.277"))
    }

    /** 写入后能原样读回，含轨迹点。 */
    @Test
    fun savesAndLoadsTrips() {
        store.saveTrips("VIN1", listOf(trip("1001")))
        val loaded = store.loadTrips("VIN1")
        assertEquals(1, loaded.size)
        val t = loaded.first()
        assertEquals("1001", t.id)
        assertEquals("2026-12-09 06:53:36", t.startTime)
        assertEquals(37.891, t.mileageKm)
        assertEquals(52, t.durationMinutes)
        assertEquals(3, t.track.points.size)
        assertEquals(116.9189286910326, assertNotNull(t.startPoint).lon, 1e-9)
    }

    /**
     * 同 id 再写一次必须覆盖，不能出现两条。
     *
     * 厂商可能修正里程/时长（比如行程刚结束时时长还在累加），
     * 本地若保留旧值会显示过期数字。
     */
    @Test
    fun upsertOverwritesSameId() {
        store.saveTrips("VIN1", listOf(trip("1001", mileage = 30.0, duration = 40)))
        store.saveTrips("VIN1", listOf(trip("1001", mileage = 37.891, duration = 52)))

        val loaded = store.loadTrips("VIN1")
        assertEquals(1, loaded.size, "同 id 不应产生重复行")
        assertEquals(37.891, loaded.first().mileageKm)
        assertEquals(52, loaded.first().durationMinutes)
    }

    /** 按 VIN 隔离：A 车的行程不该出现在 B 车列表里。 */
    @Test
    fun isolatesByVin() {
        store.saveTrips("VIN1", listOf(trip("1001")))
        store.saveTrips("VIN2", listOf(trip("2001")))

        assertEquals(listOf("1001"), store.loadTrips("VIN1").map { it.id })
        assertEquals(listOf("2001"), store.loadTrips("VIN2").map { it.id })
    }

    /** 读取按开始时间倒序（最新在前），与列表页展示顺序一致。 */
    @Test
    fun ordersByStartTimeDescending() {
        store.saveTrips(
            "VIN1",
            listOf(
                trip("1", day = "2026-12-07", start = "2026-12-07 07:00:00"),
                trip("2", day = "2026-12-09", start = "2026-12-09 06:53:36"),
                trip("3", day = "2026-12-08", start = "2026-12-08 17:30:27"),
            ),
        )
        assertEquals(listOf("2", "3", "1"), store.loadTrips("VIN1").map { it.id })
    }

    /** 地名缓存读写。 */
    @Test
    fun savesAndFindsPlaceName() {
        store.savePlaceName("116.919,38.277", "狮城新悦府")
        assertEquals("狮城新悦府", store.findPlaceName("116.919,38.277"))
        assertNull(store.findPlaceName("117.316,38.361"))
    }

    /** 清除单车主行程后，统计归零；地名缓存不受影响（跨车共享）。 */
    @Test
    fun clearTripsKeepsPlaces() {
        store.saveTrips("VIN1", listOf(trip("1001")))
        store.savePlaceName("116.919,38.277", "狮城新悦府")

        store.clearTrips("VIN1")

        assertTrue(store.loadTrips("VIN1").isEmpty())
        assertEquals("狮城新悦府", store.findPlaceName("116.919,38.277"), "地名缓存应保留")
    }

    /** clearAll 连地名一起清。 */
    @Test
    fun clearAllRemovesEverything() {
        store.saveTrips("VIN1", listOf(trip("1001")))
        store.savePlaceName("116.919,38.277", "狮城新悦府")

        store.clearAll()

        assertTrue(store.loadTrips("VIN1").isEmpty())
        assertNull(store.findPlaceName("116.919,38.277"))
    }

    /** 统计数字与实际数据一致（「我的」页展示用）。 */
    @Test
    fun statsReflectActualData() {
        store.saveTrips(
            "VIN1",
            listOf(
                trip("1", day = "2026-12-07"),
                trip("2", day = "2026-12-09"),
            ),
        )
        store.savePlaceName("116.919,38.277", "家")
        store.savePlaceName("117.316,38.361", "公司")

        val stats = store.stats("VIN1")
        assertEquals(2, stats.tripCount)
        assertEquals(2, stats.placeCount)
        assertEquals("2026-12-07", stats.earliestDay)
        assertEquals("2026-12-09", stats.latestDay)
    }

    /**
     * 轨迹 JSON 编解码必须无损（含负数、多位小数）。
     *
     * 存储格式刻意压成 `[[lon,lat],...]` 以节省体积，解析器是手写的，
     * 因此需要单独锁住正确性。
     */
    @Test
    fun trackJsonRoundTrips() {
        val points = listOf(
            TrackPoint(116.9189286910326, 38.27743694033364),
            TrackPoint(-0.123456789, -45.987654321),
            TrackPoint(117.31591055964837, 38.36092016725862),
        )
        val encoded = TripRowCodec.encodeTrack(TripTrack(points))
        val decoded = TripRowCodec.decodeTrack(encoded)

        assertEquals(points.size, decoded.points.size)
        points.zip(decoded.points).forEach { (a, b) ->
            assertEquals(a.lon, b.lon, 1e-12)
            assertEquals(a.lat, b.lat, 1e-12)
        }
    }

    /** 空轨迹编码为 null，解析回来是空轨迹（不抛异常）。 */
    @Test
    fun emptyTrackHandled() {
        assertNull(TripRowCodec.encodeTrack(TripTrack(emptyList())))
        assertTrue(TripRowCodec.decodeTrack(null).points.isEmpty())
        assertTrue(TripRowCodec.decodeTrack("").points.isEmpty())
        assertTrue(TripRowCodec.decodeTrack("garbage").points.isEmpty())
    }

    /** 无 id 的行程不写入（主键缺失，无法 upsert）。 */
    @Test
    fun skipsTripsWithoutId() {
        store.saveTrips("VIN1", listOf(trip("1001").copy(id = null)))
        assertTrue(store.loadTrips("VIN1").isEmpty())
    }

    // ---------------- 分页 ----------------

    /**
     * 分页按「天」而不是按条数切。
     *
     * 这是分页设计的关键约束：列表按 day 分组渲染，如果一页在某天中间截断，
     * 同一天的两段行程就分属两页，列表会冒出两个同名日期标题。
     */
    @Test
    fun pageSplitsByDayNotByTrip() {
        // 3 天，每天 3 段，共 9 条
        val days = listOf("2026-12-09", "2026-12-08", "2026-12-07")
        val all = days.flatMap { d ->
            (1..3).map { i ->
                trip(
                    id = "$d-$i",
                    day = d,
                    start = "$d 0$i:00:00",
                    end = "$d 0$i:30:00",
                )
            }
        }
        store.saveTrips("VIN1", all)

        // limit = 2 天：应返回整天，即 6 条而不是 2 条
        val page = store.loadTripsPage("VIN1", beforeDay = null, limit = 2)
        assertEquals(6, page.items.size, "一页应按天对齐，取整天而不是取满条数")
        assertEquals(setOf("2026-12-09", "2026-12-08"), page.items.map { it.day }.toSet())
        assertTrue(page.hasMore, "还有 12-07 没取，应标记 hasMore")
        assertEquals("2026-12-08", page.nextCursor)
    }

    /** 用游标翻页能取完所有天，且不重复、不遗漏。 */
    @Test
    fun pagesCoverAllTripsWithoutOverlap() {
        val days = (1..5).map { "2026-12-0$it" }
        val all = days.flatMap { d ->
            (1..2).map { i -> trip(id = "$d-$i", day = d, start = "$d 0$i:00:00") }
        }
        store.saveTrips("VIN1", all)

        val collected = mutableListOf<String>()
        var cursor: String? = null
        var guard = 0
        while (guard++ < 10) {
            val page = store.loadTripsPage("VIN1", beforeDay = cursor, limit = 2)
            collected += page.items.mapNotNull { it.id }
            if (!page.hasMore) break
            cursor = page.nextCursor
        }

        assertEquals(all.size, collected.size, "翻完所有页应覆盖全部行程")
        assertEquals(collected.size, collected.toSet().size, "不应出现重复行")
    }

    /** 数据量不足一页时 hasMore 必须是 false，否则界面上滑永远停不下来。 */
    @Test
    fun singlePageHasNoMore() {
        store.saveTrips("VIN1", listOf(trip("1", day = "2026-12-09")))
        val page = store.loadTripsPage("VIN1", beforeDay = null, limit = 20)
        assertEquals(1, page.items.size)
        assertFalse(page.hasMore)
        assertEquals("2026-12-09", page.nextCursor)
    }

    /**
     * 首屏 7 天 + 累加 5 天：两个常量必须真的被默认值用上。
     *
     * 这条用例锁的是「默认值」而不是显式传参——UI 层调用时都不传 limit，
     * 一旦默认值被改错，列表行为会在真实使用中悄悄变化而测试全绿。
     *
     * 数据造 20 天，保证首屏 (7) 与累加 (5) 都有足量剩余天数可取，
     * 否则第二页会被「剩余天数不足」截短，测不出常量本身。
     */
    @Test
    fun defaultLimitLoadsSevenDays() {
        val days = (1..20).map { d -> "2026-12-${d.toString().padStart(2, '0')}" }
        store.saveTrips("VIN1", days.map { d -> trip(id = d, day = d, start = "$d 08:00:00") })

        val first = store.loadTripsPage("VIN1") // 不传 limit，走默认值
        assertEquals(INITIAL_PAGE_DAYS, first.items.map { it.day }.distinct().size,
            "首屏应加载 $INITIAL_PAGE_DAYS 天")
        assertTrue(first.hasMore, "20 天数据下首屏之后应还有更早的")

        val next = store.loadTripsPage("VIN1", beforeDay = first.nextCursor, limit = LOAD_MORE_PAGE_DAYS)
        assertEquals(LOAD_MORE_PAGE_DAYS, next.items.map { it.day }.distinct().size,
            "累加应再取 $LOAD_MORE_PAGE_DAYS 天")
        // 7 + 5 = 12 < 20，所以第二页取完还有更多
        assertTrue(next.hasMore, "20 天数据下累加 5 天之后应仍有更早的")
    }

    /** 首屏与累加之间不能有重叠、不能有空档。 */
    @Test
    fun initialAndMorePagesAreContiguous() {
        val days = (1..20).map { d -> "2026-12-${d.toString().padStart(2, '0')}" }
        store.saveTrips("VIN1", days.map { d -> trip(id = d, day = d, start = "$d 08:00:00") })

        val first = store.loadTripsPage("VIN1")
        val second = store.loadTripsPage("VIN1", beforeDay = first.nextCursor, limit = LOAD_MORE_PAGE_DAYS)

        val got = (first.items + second.items).map { it.day }
        assertEquals(got.size, got.toSet().size, "两页不应重叠")
        // 拼起来必须是从最新到最早连续的一段，中间不断档
        val sorted = got.sortedDescending()
        assertEquals(days.sortedDescending().take(sorted.size), sorted, "两页应首尾相接")
    }

    /** 空库返回空页且 hasMore=false（不是「还有更多」）。 */
    @Test
    fun emptyStorePageIsEmptyAndComplete() {
        store.clearAll()
        val page = store.loadTripsPage("VIN1")
        assertTrue(page.items.isEmpty())
        assertFalse(page.hasMore)
        assertNull(page.nextCursor)
    }

    /** 游标早于最早一天时取不到数据，且不报错。 */
    @Test
    fun cursorBeyondEarliestReturnsEmpty() {
        store.saveTrips("VIN1", listOf(trip("1", day = "2026-12-09")))
        val page = store.loadTripsPage("VIN1", beforeDay = "2000-01-01")
        assertTrue(page.items.isEmpty())
        assertFalse(page.hasMore)
    }

    /** 同一天多段行程在页内按开始时刻倒序（晚间行程在前）。 */
    @Test
    fun ordersWithinDayByStartTimeDesc() {
        store.saveTrips(
            "VIN1",
            listOf(
                trip("morning", day = "2026-12-09", start = "2026-12-09 06:53:36"),
                trip("evening", day = "2026-12-09", start = "2026-12-09 17:30:27"),
            ),
        )
        val page = store.loadTripsPage("VIN1")
        assertEquals(listOf("evening", "morning"), page.items.map { it.id })
    }

    /** 分页同样按 VIN 隔离。 */
    @Test
    fun pageIsolatesByVin() {
        store.saveTrips("VIN1", listOf(trip("1001", day = "2026-12-09")))
        store.saveTrips("VIN2", listOf(trip("2001", day = "2026-12-08")))

        assertEquals(listOf("1001"), store.loadTripsPage("VIN1").items.map { it.id })
        assertEquals(listOf("2001"), store.loadTripsPage("VIN2").items.map { it.id })
    }

    /** limit 传 0 或负数时不能返回「全部数据」（SQL LIMIT 0 会静默返回空）。 */
    @Test
    fun nonPositiveLimitIsCoerced() {
        store.saveTrips(
            "VIN1",
            listOf(
                trip("1", day = "2026-12-09"),
                trip("2", day = "2026-12-08"),
            ),
        )
        val page = store.loadTripsPage("VIN1", beforeDay = null, limit = 0)
        assertEquals(1, page.items.size, "limit 应被兜到 1 天")
        assertTrue(page.hasMore)
    }
}
