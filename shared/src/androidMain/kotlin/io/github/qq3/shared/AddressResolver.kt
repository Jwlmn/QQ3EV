package io.github.qq3.shared

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

/**
 * 坐标 → 地名（反向地理编码），用于行驶记录的「起始地 → 结束地」。
 *
 * 为什么必须做这一步：车厂服务端只给 `startPlace`/`endPlace` 的 `"lon,lat"`，
 * 六端 SDK 都没有地址字段（见 repo/docs/trip-records.md），地名只能客户端反查。
 *
 * ⚠️ 坐标系：传入的 [TrackPoint] 必须已经是 **GCJ02**。
 * `TripEntry.fromRaw` 已在数据边界把服务端的 WGS84 转好（见 [GeoCoord]）。
 * 高德 REST 接口只接受 GCJ02，传 WGS84 会得到偏移约 500 米的地名——
 * 实测表现是「家」被识别成隔壁 173 米外的建材市场。
 *
 * 为什么用高德 REST 而不是 WebView 里的 JS API：
 * - REST 可在后台线程直接调、结果能进程内缓存，列表滚动不重复请求；
 * - 需要「Web 服务」类型的 key（`amap.web.restKey`）。JS API 的 key 调
 *   restapi.amap.com 会返回 `USERKEY_PLAT_NOMATCH`，两者不可互换。
 *
 * 精度策略（实测调优）：单纯用 `formatted_address` 会退化成「省市区街道」这种
 * 粗粒度（如「河北省沧州市新华区沧州开发区」），对用户没意义。因此按
 * AOI（小区/园区/车站）→ POI（按类型加权）→ 道路 → 行政区 四级降级取名字。
 *
 * 失败一律返回 null，由 UI 显示「—」，绝不编造地名。
 */
class AddressResolver(
    private val restKey: String,
    private val timeoutMs: Int = 8_000,
    /**
     * 两次请求之间的最小间隔（毫秒）。
     *
     * 高德个人开发者 key 的 regeo 配额是 **3 QPS**，连续快速请求会被限流
     * （表现为 status=0 / infocode=10004）。这里串行 + 节流，宁慢勿错；
     * 一次列表约 28 个点，300ms 间隔总计约 9 秒，且地名是逐个出现的，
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
    val enabled: Boolean get() = restKey.isNotBlank()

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
        // 查询用原始精度（高德自己会就近匹配），缓存 key 才用 3 位网格
        val location = "${point.lon},${point.lat}"
        // radius=1000：给 POI 足够的搜索范围，再由优先级挑选，避免"附近没东西"就退化成区县名
        val url = "https://restapi.amap.com/v3/geocode/regeo" +
            "?key=${enc(restKey)}" +
            "&location=${enc(location)}" +
            "&radius=1000&extensions=all"

        val body = httpGet(url) ?: return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (json.optString("status") != "1") return null

        val regeo = json.optJSONObject("regeocode") ?: return null
        return pickName(regeo)
    }

    /**
     * 从 regeocode 结果里挑最像「地点名」的那个。
     *
     * 优先级：
     * 1. AOI 且距离 ≤60m（人就在这个小区/园区/车站里，最准）
     * 2. POI 且属于「有人活动的场所」类型（住宅区、车站、商场、学校、医院…）
     * 3. 其余 POI（≤500m）
     * 4. 最近的道路名（≤300m）
     * 5. 行政区 formatted_address 兜底
     */
    private fun pickName(regeo: JSONObject): String? {
        val aois = regeo.optJSONArray("aois")
        if (aois != null) {
            for (i in 0 until aois.length()) {
                val a = aois.optJSONObject(i) ?: continue
                val name = a.optString("name").takeIf { it.isNotBlank() } ?: continue
                val dist = a.optString("distance").toDoubleOrNull() ?: continue
                if (dist <= 60.0) return name
            }
        }

        data class Cand(val rank: Int, val distance: Double, val name: String)
        val cands = mutableListOf<Cand>()

        val pois = regeo.optJSONArray("pois")
        if (pois != null) {
            for (i in 0 until pois.length()) {
                val p = pois.optJSONObject(i) ?: continue
                val name = p.optString("name").takeIf { it.isNotBlank() } ?: continue
                val dist = p.optString("distance").toDoubleOrNull() ?: continue
                if (dist > 500.0) continue
                val type = p.optString("type")
                cands += Cand(if (isMeaningfulPlace(type)) 0 else 1, dist, name)
            }
        }
        cands.sortWith(compareBy({ it.rank }, { it.distance }))
        cands.firstOrNull()?.let { return it.name }

        val roads = regeo.optJSONArray("roads")
        if (roads != null) {
            for (i in 0 until roads.length()) {
                val r = roads.optJSONObject(i) ?: continue
                val name = r.optString("name").takeIf { it.isNotBlank() } ?: continue
                val dist = r.optString("distance").toDoubleOrNull() ?: continue
                if (dist <= 300.0) return name
            }
        }

        return regeo.optString("formatted_address").takeIf { it.isNotBlank() }
    }

    /** POI 类型是否属于「用户会当作地点名」的类别（而不是「XX五金店」这种）。 */
    private fun isMeaningfulPlace(type: String): Boolean {
        if (type.isBlank()) return false
        return MEANINGFUL_TYPES.any { type.contains(it) }
    }

    private fun httpGet(url: String): String? {
        // 节流：保证与上次请求间隔 ≥ minIntervalMs（避免触发 3 QPS 限流）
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

    private companion object {
        /** 这些类型的地名对用户有辨识度，优先于零散商铺。 */
        val MEANINGFUL_TYPES = listOf(
            "住宅区", "住宅小区", "村庄级地名", "产业园区", "商务写字楼",
            "长途汽车站", "火车站", "机场", "地铁站", "公交车站",
            "购物中心", "商场", "超级市场",
            "学校", "高等院校", "中学", "小学", "幼儿园",
            "医院", "综合医院", "专科医院",
            "宾馆酒店", "公园广场", "风景名胜",
            "公司企业", "工厂",
        )
    }
}
