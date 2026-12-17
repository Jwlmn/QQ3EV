package io.github.qq3.shared

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

/**
 * 坐标 → 地名（逆地理编码），用于行程记录的「起始地 → 结束地」。
 *
 * 为什么必须做这一步：车厂服务端只给 `startPlace`/`endPlace` 的 `"lon,lat"`，
 * 六端 SDK 都没有地址字段（见 repo/docs/trip-records.md），地名只能客户端反查。
 *
 * ⚠️ 坐标系：传入的 [TrackPoint] 是 **GCJ02**（领域模型约定）。
 * 天地图使用 CGCS2000（接近 WGS84），调用前必须用 [GeoCoord.gcj02ToWgs84]
 * 转回 WGS84；否则会偏移约 500 米。
 *
 * 为什么用天地图 REST 而不是 WebView 里的 JS API：
 * - REST 可在后台线程直接调、结果能进程内缓存，列表滚动不重复请求；
 * - 需要「Android 平台」类型的 Key（`tianditu.android.key`）。
 *
 * 取名策略：优先天地图返回的就近 POI（500m 内），其次道路（300m 内），
 * 最后退回 formatted_address。天地图不返回高德那样的 aois/pois/roads 数组，
 * 所以不再做类型加权。
 *
 * 失败一律返回 null，由 UI 显示「—」，绝不编造地名。
 */
class AddressResolver(
    private val tiandituKey: String,
    private val timeoutMs: Int = 8_000,
    /**
     * 两次请求之间的最小间隔（毫秒）。
     *
     * 保持串行 + 节流，避免突发调用触发天地图配额/QPS 限制；
     * 一次列表约 28 个点，320ms 间隔总计约 9 秒，且地名是逐个出现的，
     * 用户感知不到等待。
     */
    private val minIntervalMs: Long = 320,
    /**
     * 地名持久化缓存。为 null 时只做进程内缓存。
     *
     * 落库的价值：跨会话复用。用户每天通勤的起终点固定，
     * 进程内缓存每次冷启动都会失效，落库后一年只需查几次。
     */
    private val placeStore: TripStore? = null,
) {
    /** 进程内缓存：同一坐标不重复请求（一次列表滚动可能命中几十次）。只存成功结果。 */
    private val cache = HashMap<String, String?>()

    /** 上次请求结束时刻，用于节流。 */
    private var lastRequestAt = 0L

    /** 是否可用（key 缺失时整体降级，不发请求）。 */
    val enabled: Boolean get() = tiandituKey.isNotBlank()

    /**
     * 解析地名；拿不到就返回 null。
     *
     * 缓存策略：**只缓存成功结果**。网络失败/超时/服务端拒绝都不写缓存——
     * 否则一次偶发失败会让该坐标永久显示「解析中…」（实测踩过：
     * 同一坐标单独 curl 正常，但进程内已把 null 缓存住，重试也拿不回来）。
     *
     * 线程安全：cache 用 synchronized 保护，可从多个 IO 线程并发调用。
     */
    fun resolve(point: TrackPoint?): String? {
        if (point == null || !enabled) return null

        // key 用 3 位小数（约 110m 网格）。GPS 抖动会让同一地点每次坐标都不同，
        // 细粒度 key 会让缓存形同虚设——实测一周 26 个起终点其实只有 3 个地点。
        // 详见 GeoKey 的量化说明。
        val key = GeoKey.of(point.lon, point.lat)

        // 1) 进程内
        synchronized(cache) { cache[key]?.let { return it } }

        // 2) 本地库（跨会话）
        placeStore?.let { store ->
            runCatching { store.findPlaceName(key) }.getOrNull()?.let { name ->
                synchronized(cache) { cache[key] = name }
                return name
            }
        }

        // 3) 网络
        val name = runCatching { fetch(point) }.getOrNull() ?: return null
        synchronized(cache) { cache[key] = name }
        runCatching { placeStore?.savePlaceName(key, name) }
        return name
    }

    private fun fetch(point: TrackPoint): String? {
        // 领域模型是 GCJ02；天地图使用 WGS84/CGCS2000，在调用边界转回。
        val wgs = GeoCoord.gcj02ToWgs84(point.lon, point.lat)
        val postStr = """{"lon":${wgs.lon},"lat":${wgs.lat},"ver":1}"""
        val url = "https://api.tianditu.gov.cn/geocoder" +
            "?postStr=${enc(postStr)}" +
            "&type=geocode" +
            "&tk=${enc(tiandituKey)}"

        val body = httpGet(url) ?: return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        // 天地图成功时 status 为 "0"（高德是 "1"）
        if (json.optString("status") != "0") return null
        val result = json.optJSONObject("result") ?: return null
        return pickName(result)
    }

    /**
     * 从天地图逆地理编码结果里挑最像「地点名」的那个。
     *
     * 优先级：
     * 1. 就近 POI（≤500m）
     * 2. 最近道路（≤300m）
     * 3. formatted_address 兜底
     */
    private fun pickName(result: JSONObject): String? {
        val component = result.optJSONObject("addressComponent")
        if (component != null) {
            val poi = component.optString("poi").takeIf { it.isNotBlank() }
            val poiDistance = component.opt("poi_distance")?.toString()?.toDoubleOrNull()
            if (poi != null && (poiDistance == null || poiDistance <= 500.0)) return poi

            val road = component.optString("road").takeIf { it.isNotBlank() }
            val roadDistance = component.opt("road_distance")?.toString()?.toDoubleOrNull()
            if (road != null && (roadDistance == null || roadDistance <= 300.0)) return road
        }

        return result.optString("formatted_address").takeIf { it.isNotBlank() }
    }

    private fun httpGet(url: String): String? {
        // 节流：保证与上次请求间隔 ≥ minIntervalMs，避免突发请求触发限流
        synchronized(this) {
            val wait = lastRequestAt + minIntervalMs - System.currentTimeMillis()
            if (wait > 0) runCatching { Thread.sleep(wait) }
            lastRequestAt = System.currentTimeMillis()
        }

        val conn = URI(url).toURL().openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = false
            if (conn.responseCode != 200) return null
            conn.inputStream.use { it.readBytes().decodeToString() }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
