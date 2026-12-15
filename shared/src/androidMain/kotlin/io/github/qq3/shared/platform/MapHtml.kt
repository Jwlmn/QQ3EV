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
    // 缩放完成后按新级别重算抽稀（只在 zoom 真正变化时重建覆盖物，避免
    // 拖动地图触发 zoomend 时无谓地重建几百个 Marker）。
    map.on("zoomend", function() {
      if (!trackPath) return;
      var z = map.getZoom();
      if (z === lastDotZoom) return;
      lastDotZoom = z;
      refreshDots();
    });
    // 横竖屏切换 / 软键盘收起后视口尺寸会变，地图要跟着重算
    window.addEventListener("resize", resizeMap);
  }).catch(function(e) {
    document.getElementById("loading").innerText = "地图加载失败：" + (e && e.message || e);
  });

  // ---- 轨迹点标注（按缩放级别自适应） ----
  //
  // 实测轨迹密度：259 点 / 38.0 km，相邻点间距中位 159 m（最小 15 m）。
  // 低缩放时全量画点会连成一条粗线；固定按序号跳着取（每 N 个点取一个）
  // 又会跳过拐弯点，导致弯道处的点看起来"缺了一截"。
  //
  // 现在改为几何抽样：
  // 1. 起点、终点始终保留；
  // 2. 航向变化明显的拐弯点优先保留（累计转角达到阈值即保留）；
  // 3. 普通点按"屏幕上至少隔开 ~16 px"控制密度——缩放越大，
  //    每像素对应的米数越小，自然露出更多点，直到全部显示。
  // 阈值见 DOT_GAP_PX / turnThresholdForZoom。
  var trackPath = null;
  var dots = [];
  var lastDotZoom = null;

  // 屏幕上相邻普通点至少间隔的像素数（与缩放级别无关；
  // 换成米后随 zoom 变化，因此低缩放点少、高缩放点多）。
  var DOT_GAP_PX = 16;

  // 保留拐弯点的累计转角阈值：低缩放更严格，放大后逐步放宽。
  function turnThresholdForZoom(zoom) {
    if (zoom >= 16) return 15;
    if (zoom >= 13) return 25;
    return 35;
  }

  // 两点间近似距离（米）。轨迹范围小，等距圆柱投影足够。
  function distanceMeters(a, b) {
    var lat = (a[1] + b[1]) * 0.5 * Math.PI / 180;
    var dx = (b[0] - a[0]) * Math.cos(lat) * 111320;
    var dy = (b[1] - a[1]) * 110540;
    return Math.sqrt(dx * dx + dy * dy);
  }

  // 在 b 点处的转角（度）：向量 a->b 与 b->c 的夹角。
  function turnAngleDeg(a, b, c) {
    var cosLat = Math.cos(b[1] * Math.PI / 180);
    var v1x = (b[0] - a[0]) * cosLat;
    var v1y = b[1] - a[1];
    var v2x = (c[0] - b[0]) * cosLat;
    var v2y = c[1] - b[1];
    var n1 = Math.sqrt(v1x * v1x + v1y * v1y);
    var n2 = Math.sqrt(v2x * v2x + v2y * v2y);
    if (n1 === 0 || n2 === 0) return 0;
    var dot = (v1x * v2x + v1y * v2y) / (n1 * n2);
    dot = Math.max(-1, Math.min(1, dot));
    return Math.acos(dot) * 180 / Math.PI;
  }

  // 按当前缩放级别挑选要显示的轨迹点下标。
  function dotIndicesForZoom(zoom) {
    var n = trackPath.length;
    if (n <= 2) return n === 2 ? [0, 1] : [0];
    // 放大到能逐点分辨后直接全量显示。
    if (zoom >= 17) {
      var all = [];
      for (var j = 0; j < n; j++) all.push(j);
      return all;
    }
    var midLat = trackPath[Math.floor(n / 2)][1];
    // 256px 瓦片下 zoom 级每像素对应的米数。
    var metersPerPx = 156543.03392 * Math.cos(midLat * Math.PI / 180) / Math.pow(2, zoom);
    var minGap = DOT_GAP_PX * metersPerPx;
    var turnDeg = turnThresholdForZoom(zoom);
    var indices = [0];
    var lastKept = 0;
    for (var i = 1; i < n - 1; i++) {
      var keep = distanceMeters(trackPath[lastKept], trackPath[i]) >= minGap;
      // 拐弯点：即使离上一个已选点较近也保留，避免弯道被"拉直"。
      if (!keep && turnAngleDeg(trackPath[i - 1], trackPath[i], trackPath[i + 1]) >= turnDeg) {
        keep = true;
      }
      if (keep) {
        indices.push(i);
        lastKept = i;
      }
    }
    var last = n - 1;
    if (indices[indices.length - 1] !== last) indices.push(last);
    return indices;
  }

  function clearDots() {
    if (dots.length) map.remove(dots);
    dots = [];
  }

  function refreshDots() {
    if (!map || !trackPath) return;
    clearDots();
    var indices = dotIndicesForZoom(map.getZoom());
    var list = [];
    for (var k = 0; k < indices.length; k++) {
      list.push(new AMap.CircleMarker({
        center: trackPath[indices[k]],
        radius: 3,
        fillColor: "#FFFFFF",
        fillOpacity: 1,
        strokeColor: "#3366FF",
        strokeWeight: 2,
        bubble: true,
        zIndex: 120,
      }));
    }
    dots = list;
    if (dots.length) map.add(dots);
    lastDotZoom = map.getZoom();
  }

  window.renderTrack = function(points) {
    if (!map || !points || points.length < 2) return;
    // 等待地图创建完成：先存 pending，load 回调里补画
    overlays.forEach(function(o) { map.remove(o); });
    overlays = [];
    clearDots();
    // 坐标已是 GCJ02（Kotlin 侧统一转换过），这里直接用，不要再纠偏
    var path = points.map(function(p) { return [p.lon, p.lat]; });
    trackPath = path;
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
      zIndex: 130,
    });
    var end = new AMap.CircleMarker({
      center: path[path.length - 1], radius: 6,
      fillColor: "#FF3B30", fillOpacity: 1, strokeColor: "#fff", strokeWeight: 2,
      zIndex: 130,
    });
    overlays = [line, start, end];
    map.add(overlays);
    // ⚠️ 第二个参数必须是 true（立即适配，不要动画）。
    // 实测：传 false 走动画，在这台 WebView 上动画会被后续 resize 打断，
    // 停在一个错误的中心（实测 30 秒后中心从 117.118,38.319 漂到
    // 117.032,38.068，整条轨迹被顶到可视区外，看起来"没有轨迹"）。
    //
    // ⚠️ 但必须等容器有真实尺寸再 fit。详情页的地图现在靠 weight(1f)
    // 撑满剩余高度，不是固定的 320dp；renderTrack 往往在地图容器 measure
    // 之前就被调用，此时 getSize() 是 0，setFitView 会按 0 尺寸算出
    // 一个极高的 zoom，表现为"只看到轨迹的一小段"。
    // 因此这里只在尺寸就绪时立即适配，否则留待下一帧/下次 resize 补齐。
    fitViewWhenReady(overlays);
    // setFitView 只适配轨迹线/起终点，不含抽稀点（点在线上，没必要参与计算）
    refreshDots();
  };

  /** 等地图容器有非零尺寸后再 setFitView；最多重试 ~2 秒，避免死循环。 */
  function fitViewWhenReady(target, tries) {
    tries = tries || 0;
    if (!map) return;
    var size = map.getSize();
    var ok = size && size.getWidth() > 0 && size.getHeight() > 0;
    if (ok) {
      map.setFitView(target, true, [40, 40, 40, 40]);
      refreshDots();
      return;
    }
    if (tries > 40) return;
    setTimeout(function() {
      map.resize();
      fitViewWhenReady(target, tries + 1);
    }, 50);
  }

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
