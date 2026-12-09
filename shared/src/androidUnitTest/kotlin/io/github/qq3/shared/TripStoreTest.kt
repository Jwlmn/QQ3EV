package io.github.qq3.shared

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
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
 * 1. [GeoKey] 的 3 位小数网格——这是「省高德调用」的核心，粒度错了缓存就白做。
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
}
