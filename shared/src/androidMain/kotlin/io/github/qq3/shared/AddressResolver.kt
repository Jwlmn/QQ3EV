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
 * - 需要「Android 平台」类型的 Key（在 App「我的 → 地图」填写）。
 *
 * 取名策略：
 * 1. 先用天地图周边搜索找「有意义的地点」（小区/商场/学校/医院/公司等，
 *    500m 内，按 typeName 白名单过滤），取最近的一个；
 * 2. 找不到才退回逆地理编码返回的最近 POI（500m 内）；
 * 3. 再退回最近道路（300m 内）；
 * 4. 最后 formatted_address。
 *
 * ⚠️ 为什么不能只看逆地理编码的 poi：
 * 天地图逆地理只返回**单个最近 POI**。真机实测（2026-12-23）在家（狮城新悦府）
 * 返回的是 65m 外的「沧州经济开发区群众工作中心」，在红星美凯龙返回的是 77m 外的
 * 「黄骅市公安局巡警特警大队二中队财培驻警点」；真正的小区/商场在 140m/110m 处。
 * 旧高德实现有 AOI 包含判断，迁移到天地图后丢掉了这层，起终点地名就错成了附近机构。
 * 天地图不返回 AOI，只能用周边搜索 + 类型白名单近似旧策略。
 *
 * 失败一律返回 null，由 UI 显示「—」，绝不编造地名。
 */
class AddressResolver(
    private val tiandituKey: String,
    private val timeoutMs: Int = 8_000,
    /**
     * 两次请求之间的最小间隔（毫秒）。
     *
     * 保持串行 + 节流，避免突发调用触发天地图配额/QPS 限制。
     * 每个新坐标要发 1 次逆地理 + 若干次周边搜索，所以节流比单请求时更重要；
     * 实测 150ms（约 6.7 QPS）会触发「该tk已限流」（HTTP 429），
     * 因此回到与旧实现一致的 320ms（约 3 QPS），并在 429 时冷却重试。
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

    /** 收到 429 后的全局冷却截止时刻（毫秒），冷却期内不再发请求。 */
    private var cooldownUntil = 0L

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

    /**
     * 只解析天地图逆地理编码的 `formatted_address`（完整地址），用于车辆当前位置卡片。
     *
     * 与 [resolve] 的区别：不跑周边搜索、不挑 POI 名称，只发 1 次逆地理请求，
     * 返回类似「河北省沧州市黄骅市滕庄子镇……」的完整地址。缓存 key 加 `addr:`
     * 前缀，避免与行程地名的缓存互相覆盖。失败返回 null，由 UI 回退显示坐标。
     */
    fun resolveFormattedAddress(point: TrackPoint?): String? {
        if (point == null || !enabled) return null
        val key = "addr:" + GeoKey.of(point.lon, point.lat)

        synchronized(cache) { cache[key]?.let { return it } }
        placeStore?.let { store ->
            runCatching { store.findPlaceName(key) }.getOrNull()?.let { name ->
                synchronized(cache) { cache[key] = name }
                return name
            }
        }

        val wgs = GeoCoord.gcj02ToWgs84(point.lon, point.lat)
        val name = runCatching {
            reverseGeocode(wgs)?.formattedAddress
        }.getOrNull() ?: return null
        synchronized(cache) { cache[key] = name }
        runCatching { placeStore?.savePlaceName(key, name) }
        return name
    }

    private fun fetch(point: TrackPoint): String? {
        // 领域模型是 GCJ02；天地图使用 WGS84/CGCS2000，在调用边界转回。
        val wgs = GeoCoord.gcj02ToWgs84(point.lon, point.lat)
        val reverse = reverseGeocode(wgs) ?: return null
        val nearby = nearbyPlaces(wgs) ?: return null
        return pickPlaceName(reverse, nearby)
    }

    /** 逆地理编码：返回最近 POI / 道路 / 格式化地址，作为周边搜索失败时的兜底。 */
    private fun reverseGeocode(wgs: TrackPoint): ReversePlace? {
        val postStr = """{"lon":${wgs.lon},"lat":${wgs.lat},"ver":1}"""
        val url = "https://api.tianditu.gov.cn/geocoder" +
            "?postStr=${enc(postStr)}" +
            "&type=geocode" +
            "&tk=${enc(tiandituKey)}"

        val body = (fetchWithRetry(url) as? HttpResult.Ok)?.body ?: return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        // 天地图成功时 status 为 "0"（高德是 "1"）
        if (json.optString("status") != "0") return null
        val result = json.optJSONObject("result") ?: return null
        val component = result.optJSONObject("addressComponent")
        return ReversePlace(
            poi = component?.optString("poi")?.takeIf { it.isNotBlank() },
            poiDistance = component?.opt("poi_distance")?.toString()?.toDoubleOrNull(),
            road = component?.optString("road")?.takeIf { it.isNotBlank() },
            roadDistance = component?.opt("road_distance")?.toString()?.toDoubleOrNull(),
            formattedAddress = result.optString("formatted_address").takeIf { it.isNotBlank() },
        )
    }

    /**
     * 天地图地名搜索 V2.0 周边搜索：按类别关键词找候选地点。
     *
     * 每个关键词一次请求（queryType=3，半径 500m，按距离排序）。
     * - 4xx（除 429）视为该 Key 无搜索权限：跳过该关键词，继续用其它类别（最终可退回逆地理）；
     * - 429 / 5xx / 网络异常重试后仍失败：返回 null，整次解析作废（不缓存），
     *   避免拿残缺候选选错地名。
     */
    private fun nearbyPlaces(wgs: TrackPoint): List<PlaceCandidate>? {
        val out = LinkedHashMap<String, PlaceCandidate>()
        for (keyword in NEARBY_KEYWORDS) {
            val postStr = JSONObject()
                .put("keyWord", keyword)
                .put("queryType", 3)
                .put("queryRadius", NEARBY_SEARCH_RADIUS_M)
                .put("pointLonlat", "${wgs.lon},${wgs.lat}")
                .put("start", 0)
                .put("count", 20)
                .put("show", 2)
                .toString()
            val url = "https://api.tianditu.gov.cn/v2/search" +
                "?postStr=${enc(postStr)}" +
                "&type=query" +
                "&tk=${enc(tiandituKey)}"
            val result = fetchWithRetry(url)
            val body = when (result) {
                is HttpResult.Ok -> result.body
                is HttpResult.Error -> {
                    // 4xx（除 429）通常是该 Key 无搜索权限：跳过该关键词，仍可退回逆地理结果。
                    // 可重试错误重试后仍失败：整次解析作废（不缓存、不展示），避免拿残缺候选选错地名。
                    if (result.retryable) return null
                    continue
                }
            }
            val json = runCatching { JSONObject(body) }.getOrNull() ?: continue
            val pois = json.optJSONArray("pois") ?: continue
            for (i in 0 until pois.length()) {
                val poi = pois.optJSONObject(i) ?: continue
                val name = poi.optString("name").takeIf { it.isNotBlank() } ?: continue
                val lonlat = poi.optString("lonlat").split(',')
                if (lonlat.size != 2) continue
                val lon = lonlat[0].trim().toDoubleOrNull() ?: continue
                val lat = lonlat[1].trim().toDoubleOrNull() ?: continue
                val distance = GeoCoord.distanceMeters(wgs.lon, wgs.lat, lon, lat)
                out.putIfAbsent(
                    name,
                    PlaceCandidate(
                        name = name,
                        typeName = poi.optString("typeName"),
                        distanceMeters = distance,
                    ),
                )
            }
        }
        return out.values.toList()
    }

    /**
     * 发起 GET，并区分可重试错误（429 / 5xx / 网络异常）与永久错误（其它 4xx）。
     */
    private fun httpGetResult(url: String): HttpResult {
        // 节流 + 429 冷却：保证请求间隔，冷却期内等待，避免继续撞限流
        synchronized(this) {
            val now = System.currentTimeMillis()
            val wait = maxOf(lastRequestAt + minIntervalMs, cooldownUntil) - now
            if (wait > 0) runCatching { Thread.sleep(wait) }
            lastRequestAt = System.currentTimeMillis()
        }

        val conn = URI(url).toURL().openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = false
            val code = conn.responseCode
            if (code != 200) {
                if (code == 429) {
                    // 天地图限流：冷却 1.5s 后再重试（与常见客户端一致）
                    synchronized(this) { cooldownUntil = System.currentTimeMillis() + 1_500L }
                }
                return HttpResult.Error(
                    code = code,
                    retryable = code == 429 || code in 500..599,
                )
            }
            HttpResult.Ok(conn.inputStream.use { it.readBytes().decodeToString() })
        } catch (_: Exception) {
            HttpResult.Error(code = -1, retryable = true)
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    /** 可重试错误最多尝试 [maxAttempts] 次；429 由 [httpGetResult] 的冷却控制间隔。 */
    private fun fetchWithRetry(url: String, maxAttempts: Int = 3): HttpResult {
        var last: HttpResult = HttpResult.Error(code = -1, retryable = true)
        repeat(maxAttempts) { attempt ->
            last = httpGetResult(url)
            if (last is HttpResult.Ok) return last
            val err = last as HttpResult.Error
            if (!err.retryable) return last
            // 网络类错误没有服务端冷却，自己退避；429 已由 cooldownUntil 等待
            if (err.code != 429 && attempt < maxAttempts - 1) {
                runCatching { Thread.sleep(400L * (attempt + 1)) }
            }
        }
        return last
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}

private sealed interface HttpResult {
    data class Ok(val body: String) : HttpResult
    data class Error(val code: Int, val retryable: Boolean) : HttpResult
}

/** 逆地理编码返回的最近地点信息。 */
internal data class ReversePlace(
    val poi: String?,
    val poiDistance: Double?,
    val road: String?,
    val roadDistance: Double?,
    val formattedAddress: String?,
)

/** 周边搜索返回的候选地点（坐标为 WGS84，距离由调用方按经纬度算出）。 */
internal data class PlaceCandidate(
    val name: String,
    val typeName: String,
    val distanceMeters: Double,
)

private const val NEARBY_SEARCH_RADIUS_M = 500
private const val MEANINGFUL_POI_RADIUS_M = 500.0
private const val NEAREST_POI_RADIUS_M = 500.0
private const val ROAD_RADIUS_M = 300.0

/**
 * 周边搜索关键词：每个词对应一类用户会当作「地点」的 POI。
 *
 * 天地图 v2/search 的关键字会同时匹配名称和类型名（如「小区」能搜到小区类 POI），
 * 所以用类别词而不是具体地名。关键词多了会多发请求，这里只保留行程起终点最常见的类别。
 */
private val NEARBY_KEYWORDS = listOf(
    "小区", "商场", "超市", "学校", "医院", "站", "大厦", "公司",
)

/** typeName 白名单（来自天地图 v2/search 真机实测返回）。 */
private val MEANINGFUL_TYPES = setOf(
    "小区", "居民住宿", "别墅", "宿舍",
    "商场", "购物中心", "百货商店", "超级市场", "超市", "家具", "家居用品",
    "学校", "小学", "中学", "高等院校", "教育", "幼儿园/托儿所",
    "综合医院", "专科医院", "医院", "社区卫生",
    "火车站", "客运汽车站", "公交站", "地铁站", "机场",
    "公园", "广场", "风景名胜",
    "宾馆酒店", "招待所", "星级宾馆",
    "大厦", "商务写字楼",
    "公司", "工厂", "产业园区",
)

/**
 * 地名选择：有意义的地点 > 最近 POI > 道路 > formatted_address。
 *
 * 抽成纯函数，便于用真机坐标做回归测试。
 */
internal fun pickPlaceName(reverse: ReversePlace, nearby: List<PlaceCandidate>): String? {
    nearby
        .asSequence()
        .filter { it.distanceMeters <= MEANINGFUL_POI_RADIUS_M }
        .filter { isMeaningfulPlace(it.typeName, it.name) }
        .minByOrNull { it.distanceMeters }
        ?.let { return it.name }

    reverse.poi?.takeIf { it.isNotBlank() }?.let { poi ->
        val d = reverse.poiDistance
        if (d == null || d <= NEAREST_POI_RADIUS_M) return poi
    }
    reverse.road?.takeIf { it.isNotBlank() }?.let { road ->
        val d = reverse.roadDistance
        if (d == null || d <= ROAD_RADIUS_M) return road
    }
    return reverse.formattedAddress?.takeIf { it.isNotBlank() }
}

/**
 * typeName 是否属于「用户会当作地点」的类别。
 *
 * 注意排除：
 * - 「住宅楼」：具体到某栋楼（如「华西家园19号楼」），不如小区名有辨识度；
 * - 「敬老院」「加油站」「中餐馆」等：关键词搜索带出的误匹配。
 * 少数结果没有 typeName（如公交站），按名称兜底识别。
 */
internal fun isMeaningfulPlace(typeName: String, name: String): Boolean {
    if (typeName in MEANINGFUL_TYPES) return true
    if (typeName.isBlank() && name.contains("公交站")) return true
    return false
}
