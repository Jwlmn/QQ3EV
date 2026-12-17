package io.github.qq3.shared.platform

/**
 * 天地图轨迹地图 HTML 模板（JavaScript API 4.0）。
 *
 * 结构：
 * 1. 通过 `https://api.tianditu.gov.cn/api?v=4.0&tk=...` 加载 JS API。
 * 2. `new T.Map` 建图，`centerAndZoom` 初始化；`renderTrack` / `renderPoint`
 *    由 Kotlin 侧通过 evaluateJavascript 注入数据。
 * 3. 轨迹：Polyline 画线 + 起终点圆点 + 按缩放级别抽稀的轨迹点。
 *
 * 两个实测踩坑（改动前请先读）：
 * - **容器高度**：本页面里 `height:100%` / `100vh` 会被 WebView 解析成 0px
 *   （Android 17 + WebView 158 实测），必须用 `position:fixed;inset:0`，
 *   并用 innerHeight 兜底 + map.checkResize()。
 * - **坐标系**：本页收到的坐标一律是 WGS84（Kotlin 侧在展示边界已从 GCJ02 转换），
 *   这里**不要**再做 gcj2wgs，否则二次偏移。
 */
internal val TRIP_MAP_HTML_HEAD = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no"/>
<base href="https://api.tianditu.gov.cn/"/>
<style>
  html,body { margin:0; padding:0; width:100%; height:100%; }
  #container { position:fixed; top:0; right:0; bottom:0; left:0; margin:0; padding:0; }
  #loading { position:absolute; top:50%; left:50%; transform:translate(-50%,-50%);
             font:14px -apple-system,sans-serif; color:#666; }
  /* 车辆 / 手机标记不在视野内时显示的返回按钮（右下角竖排） */
  #return-btns { position:fixed; right:8px; bottom:8px; display:flex; flex-direction:column;
                 align-items:flex-end; gap:8px; z-index:1000; pointer-events:none; }
  .return-btn { display:none; width:36px; height:36px; padding:0; margin:0;
                border-radius:8px; background:#FFFFFF; border:1px solid #E4E7EC;
                box-shadow:0 1px 3px rgba(16,24,40,0.12);
                align-items:center; justify-content:center; pointer-events:auto;
                -webkit-tap-highlight-color:transparent; cursor:pointer; }
  .return-btn.show { display:flex; }
  .return-btn:active { background:#F2F4F7; }
  .return-btn svg { display:block; }
  /* 普通地图 / 卫星混合地图切换按钮（左上角） */
  #btn-maptype { position:fixed; left:8px; top:8px; width:36px; height:36px; padding:0; margin:0;
                 border-radius:8px; background:#FFFFFF; border:1px solid #E4E7EC;
                 box-shadow:0 1px 3px rgba(16,24,40,0.12);
                 display:flex; align-items:center; justify-content:center; z-index:1000;
                 -webkit-tap-highlight-color:transparent; cursor:pointer; }
  #btn-maptype:active { background:#F2F4F7; }
  #btn-maptype svg { display:block; }
</style>
</head>
<body>
<div id="container"></div>
<button id="btn-maptype" type="button" title="切换到卫星地图" aria-label="切换到卫星地图">
  <svg id="icon-sat" xmlns="http://www.w3.org/2000/svg" width="22" height="22" viewBox="0 0 24 24">
    <g transform="rotate(-45 12 12)">
      <rect x="9" y="7.5" width="6" height="9" rx="1.6" fill="#2563EB"/>
      <rect x="2.5" y="9" width="5" height="6" rx="1" fill="#2563EB"/>
      <rect x="16.5" y="9" width="5" height="6" rx="1" fill="#2563EB"/>
      <rect x="7.5" y="11" width="1.5" height="2" fill="#2563EB"/>
      <rect x="15" y="11" width="1.5" height="2" fill="#2563EB"/>
    </g>
    <path d="M16 4.5c1.9.8 3.5 2.4 4.3 4.3" fill="none" stroke="#2563EB"
          stroke-width="1.8" stroke-linecap="round"/>
  </svg>
  <svg id="icon-map" xmlns="http://www.w3.org/2000/svg" width="22" height="22" viewBox="0 0 24 24"
       style="display:none">
    <path d="M3 6.5L8.5 4.5L15.5 7L21 5V17.5L15.5 19.5L8.5 17L3 19V6.5Z"
          fill="none" stroke="#2563EB" stroke-width="1.8" stroke-linejoin="round"/>
    <path d="M8.5 4.5V17M15.5 7V19.5" stroke="#2563EB" stroke-width="1.8" stroke-linecap="round"/>
  </svg>
</button>
<div id="return-btns">
  <button id="btn-track" class="return-btn" type="button" title="回到整条轨迹" aria-label="回到整条轨迹">
    <svg xmlns="http://www.w3.org/2000/svg" width="22" height="22" viewBox="0 0 24 24">
      <path d="M4 17L9 10L14 14L20 6" fill="none" stroke="#2563EB" stroke-width="2.4"
            stroke-linecap="round" stroke-linejoin="round"/>
      <circle cx="4" cy="17" r="2.2" fill="#34C759"/>
      <circle cx="20" cy="6" r="2.2" fill="#FF3B30"/>
    </svg>
  </button>
  <button id="btn-start" class="return-btn" type="button" title="回到起点" aria-label="回到起点">
    <svg xmlns="http://www.w3.org/2000/svg" width="20" height="20" viewBox="0 0 24 24">
      <path d="M6 21V3" stroke="#34C759" stroke-width="2.4" stroke-linecap="round"/>
      <path d="M7.5 4.2H19L16.4 8.4L19 12.6H7.5Z" fill="#34C759"/>
    </svg>
  </button>
  <button id="btn-end" class="return-btn" type="button" title="回到终点" aria-label="回到终点">
    <svg xmlns="http://www.w3.org/2000/svg" width="20" height="20" viewBox="0 0 24 24">
      <path d="M6 21V3" stroke="#FF3B30" stroke-width="2.4" stroke-linecap="round"/>
      <path d="M7.5 4.2H19L16.4 8.4L19 12.6H7.5Z" fill="#FF3B30"/>
    </svg>
  </button>
  <button id="btn-car" class="return-btn" type="button" title="回到车辆位置" aria-label="回到车辆位置">
    <svg xmlns="http://www.w3.org/2000/svg" width="22" height="22" viewBox="0 0 32 32">
      <rect x="2" y="15" width="28" height="9" rx="3" fill="#2563EB"/>
      <path d="M8 15L11 8.5C11.4 7.6 12.2 7 13.2 7H19.5C20.5 7 21.3 7.6 21.7 8.5L24.5 15Z" fill="#2563EB"/>
      <path d="M12.3 9.4H15.7V14H10.5L12.3 9.4Z" fill="#FFFFFF"/>
      <path d="M16.9 9.4H18.8C19.2 9.4 19.6 9.6 19.8 10L21.3 14H16.9V9.4Z" fill="#FFFFFF"/>
      <circle cx="9" cy="24" r="3" fill="#2563EB"/>
      <circle cx="9" cy="24" r="1.2" fill="#FFFFFF"/>
      <circle cx="23" cy="24" r="3" fill="#2563EB"/>
      <circle cx="23" cy="24" r="1.2" fill="#FFFFFF"/>
    </svg>
  </button>
  <button id="btn-my" class="return-btn" type="button" title="回到我的位置" aria-label="回到我的位置">
    <svg xmlns="http://www.w3.org/2000/svg" width="20" height="20" viewBox="0 0 30 30">
      <rect x="10.2" y="6.5" width="9.6" height="17" rx="2.2" fill="#12B76A"/>
      <rect x="11.7" y="8.6" width="6.6" height="11" rx="0.8" fill="#FFFFFF"/>
      <circle cx="15" cy="21.4" r="0.9" fill="#FFFFFF"/>
    </svg>
  </button>
</div>
<div id="loading">地图加载中…</div>
<script src="https://api.tianditu.gov.cn/api?v=4.0&tk=%TIANDITU_KEY%"></script>
<script>
  var map = null;
  var overlays = [];
  var POINT_ZOOM = 16; // 单点模式（首页爱车位置）缩放级别
  var trackPath = null;
  var dots = [];
  var lastDotZoom = null;
  var carMarker = null;
  var carIcon = null;
  var myMarker = null;
  var myIcon = null;
  var btnCar = null;
  var btnMy = null;
  var btnStart = null;
  var btnEnd = null;
  var btnTrack = null;
  var btnMapType = null;
  var returnBtnsBound = false;
  var trackBounds = null;
  var mapType = "normal"; // normal：普通矢量；hybrid：卫星混合（带路网地名）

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

  function inView(lnglat) {
    if (!map) return false;
    var size = map.getSize();
    var px = map.lngLatToContainerPoint(lnglat);
    return px.x >= 0 && px.x <= size.x && px.y >= 0 && px.y <= size.y;
  }

  function resizeMap() {
    fitContainer();
    if (!map) return;
    map.checkResize();
    updateReturnButtons();
    var line = overlays[0];
    if (line && line.getLngLats) {
      var path = line.getLngLats();
      var visible = false;
      for (var i = 0; i < path.length; i += 8) {
        if (inView(path[i])) { visible = true; break; }
      }
      if (!visible) map.setViewport(path);
      return;
    }
    if (carMarker && !inView(carMarker.getLngLat())) {
      map.centerAndZoom(carMarker.getLngLat(), map.getZoom());
    }
  }

  // 对应标记不在当前视野内时显示返回按钮；标记已在视野内或不存在时隐藏。
  function updateReturnButtons() {
    if (!btnCar || !btnMy || !btnStart || !btnEnd || !btnTrack) return;
    var showCar = !!(map && carMarker && !inView(carMarker.getLngLat()));
    var showMy = !!(map && myMarker && !inView(myMarker.getLngLat()));
    var showStart = false;
    var showEnd = false;
    var showTrack = false;
    if (map && trackPath && trackPath.length >= 2) {
      var last = trackPath.length - 1;
      showStart = !inView(new T.LngLat(trackPath[0][0], trackPath[0][1]));
      showEnd = !inView(new T.LngLat(trackPath[last][0], trackPath[last][1]));
      if (trackBounds) {
        var b = map.getBounds();
        var sw = b.getSouthWest();
        var ne = b.getNorthEast();
        showTrack = !(trackBounds.minLng >= sw.lng && trackBounds.maxLng <= ne.lng &&
                      trackBounds.minLat >= sw.lat && trackBounds.maxLat <= ne.lat);
      }
    }
    btnCar.className = "return-btn" + (showCar ? " show" : "");
    btnMy.className = "return-btn" + (showMy ? " show" : "");
    btnStart.className = "return-btn" + (showStart ? " show" : "");
    btnEnd.className = "return-btn" + (showEnd ? " show" : "");
    btnTrack.className = "return-btn" + (showTrack ? " show" : "");
  }

  // 平滑平移到目标标记；目标在视野外时用 Tw:true 强制走动画，避免瞬移。
  function panToMarker(lnglat) {
    if (!map || !lnglat) return;
    var zoom = map.getZoom();
    var size = map.getSize();
    var cp = map.lngLatToContainerPoint(lnglat);
    var dx = cp.x - size.x / 2;
    var dy = cp.y - size.y / 2;
    var dist = Math.sqrt(dx * dx + dy * dy);
    var duration = Math.min(0.8, Math.max(0.35, dist / 1200));
    map.panTo(lnglat, zoom, { duration: duration, Tw: true });
  }

  // 回到整条轨迹：优先用天地图内置飞行动画（平移 + 缩放），失败则直接适配视野。
  function flyToTrack() {
    if (!map || !trackPath || trackPath.length < 2) return;
    var lnglats = trackPath.map(function(p) { return new T.LngLat(p[0], p[1]); });
    if (typeof map.wO === "function") {
      // 内置飞行动画 duration 单位为 10ms，60 ≈ 600ms
      map.wO(lnglats, { duration: 60 });
    } else {
      map.setViewport(lnglats);
    }
  }

  function updateMapTypeButton() {
    var hybrid = mapType === "hybrid";
    var satIcon = document.getElementById("icon-sat");
    var mapIcon = document.getElementById("icon-map");
    if (satIcon) satIcon.style.display = hybrid ? "none" : "block";
    if (mapIcon) mapIcon.style.display = hybrid ? "block" : "none";
    if (btnMapType) {
      var label = hybrid ? "切换到普通地图" : "切换到卫星地图";
      btnMapType.title = label;
      btnMapType.setAttribute("aria-label", label);
    }
  }

  function toggleMapType() {
    if (!map) return;
    var hybrid = mapType !== "hybrid";
    var type = hybrid ? window.TMAP_HYBRID_MAP : window.TMAP_NORMAL_MAP;
    if (!type || typeof map.setMapType !== "function") return;
    mapType = hybrid ? "hybrid" : "normal";
    map.setMapType(type);
    updateMapTypeButton();
  }

  function bindReturnButtons() {
    if (returnBtnsBound) return;
    btnCar = document.getElementById("btn-car");
    btnMy = document.getElementById("btn-my");
    btnStart = document.getElementById("btn-start");
    btnEnd = document.getElementById("btn-end");
    btnTrack = document.getElementById("btn-track");
    btnMapType = document.getElementById("btn-maptype");
    if (!btnCar || !btnMy || !btnStart || !btnEnd || !btnTrack) return;
    returnBtnsBound = true;
    btnCar.addEventListener("click", function(e) {
      if (e && e.stopPropagation) e.stopPropagation();
      if (carMarker) panToMarker(carMarker.getLngLat());
    });
    btnMy.addEventListener("click", function(e) {
      if (e && e.stopPropagation) e.stopPropagation();
      if (myMarker) panToMarker(myMarker.getLngLat());
    });
    btnStart.addEventListener("click", function(e) {
      if (e && e.stopPropagation) e.stopPropagation();
      if (trackPath && trackPath.length >= 2) {
        panToMarker(new T.LngLat(trackPath[0][0], trackPath[0][1]));
      }
    });
    btnEnd.addEventListener("click", function(e) {
      if (e && e.stopPropagation) e.stopPropagation();
      if (trackPath && trackPath.length >= 2) {
        var p = trackPath[trackPath.length - 1];
        panToMarker(new T.LngLat(p[0], p[1]));
      }
    });
    btnTrack.addEventListener("click", function(e) {
      if (e && e.stopPropagation) e.stopPropagation();
      flyToTrack();
    });
    if (btnMapType) {
      btnMapType.addEventListener("click", function(e) {
        if (e && e.stopPropagation) e.stopPropagation();
        toggleMapType();
      });
    }
  }

  // 当前缩放级别下 1 像素约等于多少米。
  function metersPerPixel(lat, zoom) {
    return 156543.03392 * Math.cos(lat * Math.PI / 180) / Math.pow(2, zoom);
  }

  // 以像素为半径的圆（天地图 T.Circle 的半径单位是米）。
  function pixelCircle(lon, lat, px, opts) {
    var lnglat = new T.LngLat(lon, lat);
    var radius = px * metersPerPixel(lat, map.getZoom());
    return new T.Circle(lnglat, radius, opts);
  }

  // 统一的白色气泡外框：圆角气泡 + 底部小尖角（尖角尖端在 (18,42)）。
  function bubbleSvg(inner) {
    var svg = '<svg xmlns="http://www.w3.org/2000/svg" width="36" height="42" viewBox="0 0 36 42">' +
      '<defs><filter id="bs" x="-30%" y="-20%" width="160%" height="170%">' +
      '<feDropShadow dx="0" dy="1.2" stdDeviation="1.4" flood-color="#101828" flood-opacity="0.22"/>' +
      '</filter></defs>' +
      '<path d="M9 1H27C31.42 1 35 4.58 35 9V25C35 29.42 31.42 33 27 33H22.5L18 42L13.5 33H9C4.58 33 1 29.42 1 25V9C1 4.58 4.58 1 9 1Z" ' +
      'fill="#FFFFFF" stroke="#D0D5DD" stroke-width="1.2" stroke-linejoin="round" filter="url(#bs)"/>' +
      inner + '</svg>';
    return svg;
  }

  function makeCarIcon() {
    // 白气泡 + 蓝色车辆侧面剪影（车顶/车窗/车轮都自己画）。
    var car = '<g transform="translate(7.12 5.44) scale(0.68)">' +
      '<rect x="2" y="15" width="28" height="9" rx="3" fill="#2563EB"/>' +
      '<path d="M8 15L11 8.5C11.4 7.6 12.2 7 13.2 7H19.5C20.5 7 21.3 7.6 21.7 8.5L24.5 15Z" fill="#2563EB"/>' +
      '<path d="M12.3 9.4H15.7V14H10.5L12.3 9.4Z" fill="#FFFFFF"/>' +
      '<path d="M16.9 9.4H18.8C19.2 9.4 19.6 9.6 19.8 10L21.3 14H16.9V9.4Z" fill="#FFFFFF"/>' +
      '<circle cx="9" cy="24" r="3" fill="#2563EB"/>' +
      '<circle cx="9" cy="24" r="1.2" fill="#FFFFFF"/>' +
      '<circle cx="23" cy="24" r="3" fill="#2563EB"/>' +
      '<circle cx="23" cy="24" r="1.2" fill="#FFFFFF"/>' +
      '</g>';
    var svg = bubbleSvg(car);
    return new T.Icon({
      iconUrl: "data:image/svg+xml;charset=UTF-8," + encodeURIComponent(svg),
      iconSize: new T.Point(36, 42),
      iconAnchor: new T.Point(18, 42)
    });
  }

  function makeMyLocationIcon() {
    // 白气泡 + 绿色手机剪影（与车辆气泡区分）。
    var phone = '<g transform="translate(0.75 -0.25) scale(1.15)">' +
      '<rect x="10.2" y="6.5" width="9.6" height="17" rx="2.2" fill="#12B76A"/>' +
      '<rect x="11.7" y="8.6" width="6.6" height="11" rx="0.8" fill="#FFFFFF"/>' +
      '<circle cx="15" cy="21.4" r="0.9" fill="#FFFFFF"/>' +
      '</g>';
    var svg = bubbleSvg(phone);
    return new T.Icon({
      iconUrl: "data:image/svg+xml;charset=UTF-8," + encodeURIComponent(svg),
      iconSize: new T.Point(36, 42),
      iconAnchor: new T.Point(18, 42)
    });
  }

  function initMap() {
    fitContainer();
    map = new T.Map("container");
    var p = window.__pendingPoint;
    if (p && p.lon != null && p.lat != null) {
      map.centerAndZoom(new T.LngLat(p.lon, p.lat), POINT_ZOOM);
    } else {
      map.centerAndZoom(new T.LngLat(116.397, 39.909), 13);
    }
    document.getElementById("loading").style.display = "none";
    bindReturnButtons();
    updateMapTypeButton();
    map.addEventListener("zoomend", function() {
      if (trackPath) {
        var z = map.getZoom();
        if (z !== lastDotZoom) {
          lastDotZoom = z;
          refreshDots();
        }
      }
      updateReturnButtons();
    });
    map.addEventListener("move", updateReturnButtons);
    map.addEventListener("moveend", updateReturnButtons);
    window.addEventListener("resize", resizeMap);
    if (window.__pendingTrack) window.renderTrack(window.__pendingTrack);
    if (window.__pendingMy) window.renderMyLocation(window.__pendingMy);
    if (window.__pendingPoint) window.renderPoint(window.__pendingPoint);
  }

  // ---- 轨迹点标注（按缩放级别自适应） ----
  //
  // 实测轨迹密度：259 点 / 38.0 km，相邻点间距中位 159 m（最小 15 m）。
  // 低缩放时全量画点会连成一条粗线；固定按序号跳着取（每 N 个点取一个）
  // 又会跳过拐弯点，导致弯道处的点看起来"缺了一截"。
  //
  // 现在改为几何抽样：
  // 1. 起点、终点始终保留（由起终点圆点单独绘制）；
  // 2. 航向变化明显的拐弯点优先保留（累计转角达到阈值即保留）；
  // 3. 普通点按"屏幕上至少隔开 ~16 px"控制密度——缩放越大，
  //    每像素对应的米数越小，自然露出更多点，直到全部显示。
  var DOT_GAP_PX = 16;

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
    if (!map || !dots.length) { dots = []; return; }
    for (var i = 0; i < dots.length; i++) map.removeOverLay(dots[i]);
    dots = [];
  }

  function refreshDots() {
    if (!map || !trackPath) return;
    clearDots();
    var n = trackPath.length;
    var indices = dotIndicesForZoom(map.getZoom());
    for (var k = 0; k < indices.length; k++) {
      var idx = indices[k];
      // 起终点由单独的圆点绘制，避免被抽稀点盖住。
      if (idx === 0 || idx === n - 1) continue;
      var p = trackPath[idx];
      var dot = pixelCircle(p[0], p[1], 3, {
        color: "#3366FF",
        weight: 2,
        opacity: 1,
        fillColor: "#FFFFFF",
        fillOpacity: 1
      });
      map.addOverLay(dot);
      dots.push(dot);
    }
    lastDotZoom = map.getZoom();
  }

  window.renderTrack = function(points) {
    if (!map || !points || points.length < 2) return;
    // 等待地图创建完成：先存 pending，load 回调里补画
    clearDots();
    map.clearOverLays();
    overlays = [];
    carMarker = null;
    // 坐标已是 WGS84（Kotlin 侧从 GCJ02 转好），这里直接用，不要再纠偏
    var path = points.map(function(p) { return [p.lon, p.lat]; });
    trackPath = path;
    var minLng = Infinity, maxLng = -Infinity, minLat = Infinity, maxLat = -Infinity;
    for (var ti = 0; ti < path.length; ti++) {
      if (path[ti][0] < minLng) minLng = path[ti][0];
      if (path[ti][0] > maxLng) maxLng = path[ti][0];
      if (path[ti][1] < minLat) minLat = path[ti][1];
      if (path[ti][1] > maxLat) maxLat = path[ti][1];
    }
    trackBounds = { minLng: minLng, maxLng: maxLng, minLat: minLat, maxLat: maxLat };
    var lnglats = path.map(function(p) { return new T.LngLat(p[0], p[1]); });

    var line = new T.Polyline(lnglats, {
      color: "#3366FF",
      weight: 5,
      opacity: 0.9
    });
    map.addOverLay(line);

    var start = pixelCircle(path[0][0], path[0][1], 6, {
      color: "#FFFFFF",
      weight: 2,
      opacity: 1,
      fillColor: "#34C759",
      fillOpacity: 1
    });
    var end = pixelCircle(path[path.length - 1][0], path[path.length - 1][1], 6, {
      color: "#FFFFFF",
      weight: 2,
      opacity: 1,
      fillColor: "#FF3B30",
      fillOpacity: 1
    });
    map.addOverLay(start);
    map.addOverLay(end);
    overlays = [line, start, end];

    refreshDots();
    updateReturnButtons();
    fitViewWhenReady(lnglats);
  };

  /** 等地图容器有非零尺寸后再 setViewport；最多重试 ~2 秒，避免死循环。 */
  function fitViewWhenReady(target, tries) {
    tries = tries || 0;
    if (!map) return;
    var size = map.getSize();
    var ok = size && size.x > 0 && size.y > 0;
    if (ok) {
      map.setViewport(target);
      refreshDots();
      updateReturnButtons();
      return;
    }
    if (tries > 40) return;
    setTimeout(function() {
      map.checkResize();
      fitViewWhenReady(target, tries + 1);
    }, 50);
  }

  // 单点模式（首页爱车位置）：Marker + zoom 16 居中
  window.renderPoint = function(p) {
    if (!map || !p || p.lon == null || p.lat == null) return;
    // 坐标已是 WGS84（Kotlin 侧从 GCJ02 转好），直接用
    var pos = new T.LngLat(p.lon, p.lat);
    if (carMarker) {
      carMarker.setLngLat(pos);
      updateReturnButtons();
      return;
    }
    if (!carIcon) carIcon = makeCarIcon();
    carMarker = new T.Marker(pos, {
      title: "爱车位置",
      icon: carIcon
    });
    map.addOverLay(carMarker);
    map.centerAndZoom(pos, POINT_ZOOM);
    updateReturnButtons();
  };

  // 手机当前位置（首页）：绿色手机图标 Marker，与车辆图钉同时显示。
  window.renderMyLocation = function(p) {
    if (!map) return;
    if (!p || p.lon == null || p.lat == null) {
      if (myMarker) {
        map.removeOverLay(myMarker);
        myMarker = null;
        updateReturnButtons();
      }
      return;
    }
    // 手机定位来自系统 Location，本身就是 WGS84，直接用
    var pos = new T.LngLat(p.lon, p.lat);
    if (myMarker) {
      myMarker.setLngLat(pos);
      updateReturnButtons();
      return;
    }
    if (!myIcon) myIcon = makeMyLocationIcon();
    myMarker = new T.Marker(pos, {
      title: "我的位置",
      icon: myIcon
    });
    map.addOverLay(myMarker);
    updateReturnButtons();
  };

  // 本页收到的坐标一律是 WGS84：Kotlin 侧在展示边界已把 GCJ02 转回。
  // 这里**不做任何坐标变换**，否则会二次偏移。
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
  var _origRenderMy = window.renderMyLocation;
  window.renderMyLocation = function(p) {
    if (!map) { window.__pendingMy = p; return; }
    _origRenderMy(p);
  };

  try {
    initMap();
  } catch (e) {
    document.getElementById("loading").innerText = "地图加载失败：" + (e && e.message || e);
  }
</script>
</body>
</html>
""".trimIndent()

/** 填充天地图 Key，产出最终 HTML。 */
internal fun buildTripMapHtmlOf(tiandituKey: String): String =
    TRIP_MAP_HTML_HEAD.replace("%TIANDITU_KEY%", tiandituKey)
