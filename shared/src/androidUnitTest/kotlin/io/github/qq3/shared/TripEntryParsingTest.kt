package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.json.JSONArray
import org.json.JSONObject

/**
 * 行驶记录列表项解析回归测试。
 *
 * 回归背景（真机实测 2026-12-09）：
 * - `/asd/v1/vehicle/drive/record/day` 的参数名是 **`day`**，传 `date` 会报 A13105。
 * - `dataList` 里同一天的行程最多两段（早晚通勤），每段自带起终点坐标。
 * - `startPlace`/`endPlace` 是 `"lon,lat"` 字符串，**不是地名**。
 * - `distance` 是**分钟**、`mileage` 才是 km（与 last 接口同名的反向陷阱）。
 * - `points` 是 JSONArray，必须先经 toPlain 才能被 TripTrack.fromPoints 识别。
 * - **坐标系不一致**：`startPlace`/`endPlace` 是 WGS84，`points[]` 是 GCJ02。
 *   `TripEntry.fromRaw` 会把起终点转成 GCJ02，转换后应与 `points` 首末点完全相等
 *   ——这条断言是坐标系判断的回归锁。
 */
class TripEntryParsingTest {

    /** 真机抓到的真实响应（截取了字段，坐标保留原值）。 */
    private fun dayJson(): JSONObject = JSONObject(
        """
        {
          "dataList": [
            {
              "startPlace": "116.913185,38.276943",
              "distance": "52",
              "maxSpeed": "10.3",
              "runningTime": "51.666667",
              "fuelConsumption": "0.0",
              "endPlace": "117.309631,38.360179",
              "avgSpeed": "4.4",
              "points": [
                {"lon": "116.9189286910326", "lat": "38.27743694033364"},
                {"lon": "117.31591055964837", "lat": "38.36092016725862"}
              ],
              "curDate": "2026-12-09",
              "vin": "LURJCVS22TA354447",
              "startTime": "2026-12-09 06:53:36",
              "id": 1182952456675524608,
              "endTime": "2026-12-09 07:45:16",
              "mileage": "37.891"
            },
            {
              "startPlace": "117.309768,38.360172",
              "distance": "56",
              "endPlace": "116.913261,38.276973",
              "points": [
                {"lon": "117.309768", "lat": "38.360172"},
                {"lon": "116.913261", "lat": "38.276973"}
              ],
              "startTime": "2026-12-08 17:30:27",
              "id": 1182751443662274560,
              "endTime": "2026-12-08 18:26:47",
              "mileage": "37.702"
            }
          ]
        }
        """.trimIndent()
    )

    /** 一天两段行程都要解析出来，字段含义不能弄反。 */
    @Test
    fun parsesBothTripsOfADay() {
        val plain = QQ3Repository.toPlain(dayJson()) as Map<*, *>
        val list = plain["dataList"] as List<*>
        assertEquals(2, list.size)

        @Suppress("UNCHECKED_CAST")
        fun entryAt(i: Int): TripEntry {
            val map = (list[i] as Map<*, *>).entries
                .associate { (k, v) -> k.toString() to v } as Map<String, Any?>
            return assertNotNull(TripEntry.fromRaw("2026-12-09", map))
        }

        val first = entryAt(0)
        assertEquals("1182952456675524608", first.id)
        assertEquals("2026-12-09 06:53:36", first.startTime)
        assertEquals("06:53 → 07:45", first.timeRange)
        // distance=52 是分钟，mileage=37.891 是 km
        assertEquals(52, first.durationMinutes)
        assertEquals(37.891, first.mileageKm)
        // startPlace 原值 116.913185 是 WGS84，转换后应为 GCJ02；
        // 且必须与 points[0] 完全相等（同一位置的两种表示）
        assertEquals(116.9189286910326, assertNotNull(first.startPoint).lon, 1e-9)
        assertEquals(38.27743694033364, assertNotNull(first.startPoint).lat, 1e-9)
        assertEquals(117.31591055964837, assertNotNull(first.endPoint).lon, 1e-9)
        assertEquals(38.36092016725862, assertNotNull(first.endPoint).lat, 1e-9)
        assertEquals(2, first.track.points.size)
        assertTrue(first.hasTrack)

        val second = entryAt(1)
        assertEquals("17:30 → 18:26", second.timeRange)
        // 返程方向相反：起点经度应大于终点经度（去程是从西往东）
        val s2 = assertNotNull(second.startPoint)
        val e2 = assertNotNull(second.endPoint)
        assertTrue(s2.lon > e2.lon, "返程应为自东向西")
    }

    /** `"lon,lat"` 解析：非法格式一律 null，不猜测。 */
    @Test
    fun parsesPlaceString() {
        assertEquals(116.913185, assertNotNull(TripEntry.parsePlace("116.913185,38.276943")).lon)
        assertNull(TripEntry.parsePlace(null))
        assertNull(TripEntry.parsePlace(""))
        assertNull(TripEntry.parsePlace("116.913185"))
        assertNull(TripEntry.parsePlace("abc,def"))
        // 境外坐标（脏数据/经纬度颠倒）丢弃
        assertNull(TripEntry.parsePlace("38.276943,116.913185"))
    }

    /** 起止时刻取时分；解析不了原样返回，不抛异常。 */
    @Test
    fun formatsTimeRange() {
        assertEquals("06:53", hhmm("2026-12-09 06:53:36"))
        assertEquals("无时间", hhmm("无时间"))
        assertEquals("2026-12-09", hhmm("2026-12-09"))
    }

    /** 完全空的一条记录不应污染列表。 */
    @Test
    fun skipsEmptyEntry() {
        assertNull(TripEntry.fromRaw("2026-12-09", mapOf("vin" to "X", "curDate" to "2026-12-09")))
    }
}
