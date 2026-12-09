package io.github.qq3.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.json.JSONArray
import org.json.JSONObject

/**
 * 轨迹解析回归测试。
 *
 * 回归背景（真机实测）：`/asd/v1/vehicle/drive/record/last/detail` 返回的
 * `points` 是 `org.json.JSONArray`，它**不实现** `java.util.List`。
 * 早期实现把 `JSONObject.opt(...)` 的原始值直接塞进 Map 传给
 * `TripTrack.fromPoints`，于是 `raw as? List<*>` 恒为 null：
 * 页面显示「含轨迹 0 个点」、整块轨迹地图不渲染，且没有任何报错。
 *
 * 修复方式：跨层传递前统一走 `QQ3Repository.toPlain` 递归转换。
 * 这里锁定两个关键点：
 * 1. `JSONArray` 直接判 List 确实失败（防止有人回退成旧写法）；
 * 2. 经过转换后，点数与坐标都能正确解析出来。
 */
class TripTrackParsingTest {

    private fun detailJson(): JSONObject = JSONObject(
        """
        {
          "distance": "52",
          "mileage": "37.9",
          "startTime": "2026-12-09 08:10:00",
          "endTime": "2026-12-09 09:02:00",
          "points": [
            {"lon": 116.918929, "lat": 38.277437},
            {"lon": 117.015, "lat": 38.3201},
            {"lon": 117.315911, "lat": 38.36092}
          ]
        }
        """.trimIndent()
    )

    /** 旧写法的失败机理：JSONArray 不是 List，as? 静默返回 null。 */
    @Test
    fun jsonArrayIsNotAList() {
        val raw = detailJson().opt("points")
        assertTrue(raw is JSONArray, "服务端 points 实际类型应为 JSONArray")
        assertNull(raw as? List<*>, "JSONArray 不应被当成 List——这是轨迹丢失的根因")
    }

    /** 经过 toPlain 转换后，轨迹与详情字段都能正常解析。 */
    @Test
    fun trackParsesAfterPlainConversion() {
        val plain = QQ3Repository.toPlain(detailJson()) as Map<*, *>
        @Suppress("UNCHECKED_CAST")
        val map = plain.entries.associate { (k, v) -> k.toString() to v }

        val track = TripTrack.fromPoints(map["points"])
        assertEquals(3, track.points.size)
        assertTrue(track.isValid)
        assertEquals(116.918929, track.points.first().lon)
        assertEquals(38.36092, track.points.last().lat)

        val detail = TripDetail.fromRaw(map)
        // 该接口的 distance 是时长（分钟），mileage 才是距离（km）
        assertEquals(52, detail.durationMinutes)
        assertEquals(37.9, detail.distanceKm)
        assertEquals(3, detail.trackPointCount)
        assertTrue(detail.hasTrack)
    }

    /** 空 points 不应被当成有轨迹。 */
    @Test
    fun emptyPointsMeansNoTrack() {
        val plain = QQ3Repository.toPlain(JSONObject("""{"points": []}""")) as Map<*, *>
        val track = TripTrack.fromPoints(plain["points"])
        assertTrue(track.points.isEmpty())
        assertTrue(!track.isValid)
    }
}
