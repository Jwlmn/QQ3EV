package io.github.qq3.shared.platform

/**
 * 高德轨迹地图 HTML 模板。
 *
 * 结构：
 * 1. `window._AMapSecurityConfig` 必须在 loader.js 之前声明（2021-12 后 key 必配安全密钥）。
 * 2. `AMapLoader.load` 加载 JS API 2.0，建图后等待 `window.renderTrack(points)` 注入。
 * 3. renderTrack：清旧覆盖物 → Polyline 画轨迹 → 起点绿/终点红 Marker → map.setFitView 自动缩放。
 * 4. 全程无额外网络依赖（只加载高德官方资源）。
 *
 * 两个实测踩坑（改动前请先读）：
 * - **容器高度**：本页面里 `height:100%` / `100vh` 会被 WebView 解析成 0px
 *   （Android 17 + WebView 158 实测），高德 canvas 高度随之变 0、瓦片不加载、
 *   整块纯白。必须用 `position:fixed;inset:0`，并用 innerHeight 兜底 + map.resize()。
 * - **坐标系**：本页收到的坐标一律是 GCJ02（Kotlin 侧数据边界已转换），
 *   这里**不要**再做 wgs2gcj，否则二次纠偏、整体偏移约 500 米。
 */
internal val TRIP_MAP_HTML_HEAD = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no"/>
<!--
  ⚠️ base 标签必不可少。页面用 loadDataWithBaseURL(null, ...) 加载，
  baseURI 因此是 "about:blank"；而高德内部大量使用协议相对地址
  （如 //webapi.amap.com/theme/v1.3/markers/b/mark_bs.png）。
  在 about:blank 下这些地址解析失败、图标全部不加载（实测 Marker
  naturalWidth=0，地图上有坐标却看不到图钉）。指定 https base 后恢复正常。
-->
<base href="https://webapi.amap.com/"/>
<style>
  /* 容器必须用 position:fixed 撑满视口。
     实测（Android 17 / WebView 158）：本页面里 html/body/#container 的
     height:100% 与 100vh 全部解析为 0px——即使 innerHeight 正确（=Compose
     给 WebView 的高度）。结果是高德 canvas 高度 0、瓦片不加载，整块纯白。
     只有 position:fixed + inset:0 能稳定拿到真实视口高度。 */
  html,body { margin:0; padding:0; width:100%; height:100%; }
  #container { position:fixed; top:0; right:0; bottom:0; left:0; margin:0; padding:0; }
  #loading { position:absolute; top:50%; left:50%; transform:translate(-50%,-50%);
             font:14px -apple-system,sans-serif; color:#666; }
</style>
</head>
<body>
<div id="container"></div>
<div id="loading">地图加载中…</div>
<script>
  window._AMapSecurityConfig = { securityJsCode: "%SECURITY_JS_CODE%" };
</script>
<script src="https://webapi.amap.com/loader.js"></script>
<script>
  var map = null;
  var overlays = [];
  var POINT_ZOOM = 16; // 单点模式（首页爱车位置）缩放级别

  // 容器高度兜底：即使 CSS 的 100%/vh 被 WebView 解析成 0，
  // 也用 window.innerHeight 直接写死像素高度，保证地图有绘制区域。
  function fitContainer() {
    var c = document.getElementById("container");
    if (!c) return;
    var h = window.innerHeight || document.documentElement.clientHeight || 0;
    var w = window.innerWidth || document.documentElement.clientWidth || 0;
    if (c.clientHeight <= 0 && h > 0) c.style.height = h + "px";
    if (c.clientWidth <= 0 && w > 0) c.style.width = w + "px";
  }

  function inView(lngLat) {
    var size = map.getSize();
    var px = map.lngLatToContainer(lngLat);
    return px.getX() >= 0 && px.getX() <= size.getWidth() &&
           px.getY() >= 0 && px.getY() <= size.getHeight();
  }

  function resizeMap() {
    fitContainer();
    if (!map || !map.resize) return;
    map.resize();
    // resize 会改变可视区域；若轨迹整体已经跑到视口外（本机实测会发生），
    // 重新适配一次。只在"看不见"时纠正，避免覆盖用户手动拖动/缩放。
    var line = overlays[0];
    if (line && line.getPath) {
      var path = line.getPath();
      var visible = false;
      for (var i = 0; i < path.length; i += 8) {
        if (inView(path[i])) { visible = true; break; }
      }
      if (!visible) map.setFitView(overlays, true, [40, 40, 40, 40]);
      return;
    }
    // 单点模式：同理，车位被挤出视口才拉回来（瞬跳，不播放动画）
    if (carMarker && !inView(carMarker.getPosition())) {
      map.setZoomAndCenter(map.getZoom(), carMarker.getPosition(), true);
    }
  }

  AMapLoader.load({ key: "%AMAP_KEY%", version: "2.0" }).then(function(AMap) {
    fitContainer();
    // 首帧中心：若调用方已经把单点坐标注入过（首页爱车位置），建图时直接给
    // center/zoom。不这么做的话 AMap.Map 会先按"用户当前城市"初始化，
    // 再靠 renderPoint 的 setZoomAndCenter 纠正——用户看到的就是一段漂移。
    // 轨迹模式没有 pendingPoint，仍走默认中心，随后由 setFitView 适配。
    var opts = { zoom: 13, resizeEnable: true };
    var p = window.__pendingPoint;
    if (p && p.lon != null && p.lat != null) {
      opts.zoom = POINT_ZOOM;
      opts.center = [p.lon, p.lat];
    }
    map = new AMap.Map("container", opts);
    document.getElementById("loading").style.display = "none";
    if (window.__pendingTrack) window.renderTrack(window.__pendingTrack);
    if (window.__pendingPoint) window.renderPoint(window.__pendingPoint);
    // 横竖屏切换 / 软键盘收起后视口尺寸会变，地图要跟着重算
    window.addEventListener("resize", resizeMap);
  }).catch(function(e) {
    document.getElementById("loading").innerText = "地图加载失败：" + (e && e.message || e);
  });

  window.renderTrack = function(points) {
    if (!map || !points || points.length < 2) return;
    // 等待地图创建完成：先存 pending，load 回调里补画
    overlays.forEach(function(o) { map.remove(o); });
    overlays = [];
    // 坐标已是 GCJ02（Kotlin 侧统一转换过），这里直接用，不要再纠偏
    var path = points.map(function(p) { return [p.lon, p.lat]; });
    var line = new AMap.Polyline({
      path: path,
      strokeColor: "#3366FF",
      strokeWeight: 5,
      strokeOpacity: 0.9,
      lineJoin: "round",
      lineCap: "round",
    });
    var start = new AMap.CircleMarker({
      center: path[0], radius: 6,
      fillColor: "#34C759", fillOpacity: 1, strokeColor: "#fff", strokeWeight: 2,
    });
    var end = new AMap.CircleMarker({
      center: path[path.length - 1], radius: 6,
      fillColor: "#FF3B30", fillOpacity: 1, strokeColor: "#fff", strokeWeight: 2,
    });
    overlays = [line, start, end];
    map.add(overlays);
    // ⚠️ 第二个参数必须是 true（立即适配，不要动画）。
    // 实测：传 false 走动画，在这台 WebView 上动画会被后续 resize 打断，
    // 停在一个错误的中心（实测 30 秒后中心从 117.118,38.319 漂到
    // 117.032,38.068，整条轨迹被顶到可视区外，看起来"没有轨迹"）。
    map.setFitView(overlays, true, [40, 40, 40, 40]);
  };

  // 单点模式（首页爱车位置）：Marker + zoom 16 居中
  var carMarker = null;
  window.renderPoint = function(p) {
    if (!map || !p || p.lon == null || p.lat == null) return;
    // 坐标已是 GCJ02（VehicleSnapshot.fromRaw 转过），直接用
    var pos = [p.lon, p.lat];
    if (carMarker) { carMarker.setPosition(pos); return; }
    carMarker = new AMap.Marker({
      position: pos,
      title: "爱车位置",
    });
    map.add(carMarker);
    // ⚠️ 第三个参数 immediately 必须传 true。
    // setZoomAndCenter 默认开启过渡动画（官方文档：immediately=false 时按
    // duration 平滑过渡），点模式没有 setFitView 那种会被 resize 打断的问题，
    // 但动画本身就是漂移——首帧必须落在车位上。Marker 已存在时只 setPosition，
    // 不重复改中心，避免把用户正在看的视角拉走。
    map.setZoomAndCenter(POINT_ZOOM, pos, true);
  };

  // 本页收到的坐标一律是 GCJ02：Kotlin 侧在数据边界（VehicleSnapshot.fromRaw /
  // TripEntry.fromRaw）已把服务端的 WGS84 转换好。这里**不做任何坐标变换**，
  // 否则会二次纠偏、整体偏移约 500 米（实测踩过）。
  // 转换算法见 shared/src/commonMain/.../GeoCoord.kt，那里有坐标系实测证据。
  // load 完成前的注入先暂存
  var _origRender = window.renderTrack;
  window.renderTrack = function(points) {
    if (!map) { window.__pendingTrack = points; return; }
    _origRender(points);
  };
  var _origRenderPoint = window.renderPoint;
  window.renderPoint = function(p) {
    if (!map) { window.__pendingPoint = p; return; }
    _origRenderPoint(p);
  };
</script>
</body>
</html>
""".trimIndent()

/** 填充 key 与安全密钥，产出最终 HTML。 */
internal fun buildTripMapHtmlOf(amapKey: String, securityJsCode: String): String =
    TRIP_MAP_HTML_HEAD
        .replace("%AMAP_KEY%", amapKey)
        .replace("%SECURITY_JS_CODE%", securityJsCode)
