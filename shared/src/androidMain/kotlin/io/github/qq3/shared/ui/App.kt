package io.github.qq3.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.autofill.contentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.app.Activity
import android.Manifest
import android.content.pm.PackageManager
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.text.Html
import android.util.Xml
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.qq3.shared.api.CheryException
import io.github.qq3.shared.api.QQLoginException
import io.github.qq3.shared.CaptchaImage
import io.github.qq3.shared.CommandOutcome
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.friendlyControlFailure
import io.github.qq3.shared.AirDuration
import io.github.qq3.shared.AirTemperature
import io.github.qq3.shared.AppLock
import io.github.qq3.shared.GlassEffectSettings
import io.github.qq3.shared.WearBridgeGate
import io.github.qq3.shared.WearNotificationCopy
import io.github.qq3.shared.WearControlPasswordStore
import io.github.qq3.shared.WearRemoteService
import io.github.qq3.shared.WearRemoteSettings
import io.github.qq3.shared.QQ3Repository
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.TrackPoint
import io.github.qq3.shared.WindowMode
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import io.github.qq3.shared.ui.components.ControlPasswordDialog
import io.github.qq3.shared.ui.components.ControlConfirmDialog
import io.github.qq3.shared.ui.components.HomeSkeleton
import io.github.qq3.shared.ui.nav.NavState
import io.github.qq3.shared.ui.nav.Route
import io.github.qq3.shared.ui.nav.Tab
import io.github.qq3.shared.ui.nav.ownerTab
import io.github.qq3.shared.ui.nav.rootRoute
import io.github.qq3.shared.ui.nav.stateKey
import io.github.qq3.shared.ui.components.Toast
import io.github.qq3.shared.ui.components.ToastKind
import io.github.qq3.shared.ui.components.inferToastKind
import io.github.qq3.shared.ui.components.BottomNav
import io.github.qq3.shared.ChargeSchedule
import io.github.qq3.shared.weekdaysLabel
import io.github.qq3.shared.normalizedForEditing
import io.github.qq3.shared.sameEditableFieldsAs
import io.github.qq3.shared.AlertDetector
import io.github.qq3.shared.Notifier
import io.github.qq3.shared.ChargeSaveResult
import androidx.activity.compose.BackHandler
import io.github.qq3.shared.ui.pages.ChargingPage
import io.github.qq3.shared.ui.pages.ClimatePage
import io.github.qq3.shared.ui.pages.HomePage
import io.github.qq3.shared.ui.pages.LocationPage
import io.github.qq3.shared.ui.pages.ProfilePage
import io.github.qq3.shared.ui.pages.CommandHistoryPage
import io.github.qq3.shared.AddressResolver
import io.github.qq3.shared.TiandituKeySettings
import io.github.qq3.shared.TripEntry
import io.github.qq3.shared.LOAD_MORE_PAGE_DAYS
import io.github.qq3.shared.TripSettings
import io.github.qq3.shared.TripStoreStats
import io.github.qq3.shared.ui.pages.TripDetailPage
import io.github.qq3.shared.ui.pages.TripPage
import io.github.qq3.shared.ui.pages.TripDisabledPage
import io.github.qq3.shared.CommandHistoryStore
import io.github.qq3.shared.CommandRecordOutcome
import io.github.qq3.shared.recordReason
import io.github.qq3.shared.CommandSource
import io.github.qq3.shared.DiagLog
import io.github.qq3.shared.RecentCommand
import io.github.qq3.shared.recordOutcome
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Theme
import io.github.qq3.shared.ui.components.PageBackdrop
import io.github.qq3.shared.ui.theme.LocalCardHazeState
import io.github.qq3.shared.ui.theme.QQ3Type
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay

import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 浮动提示显示时长：成功/信息 2.5 秒，足够读完一行短句 */
private const val TOAST_DURATION_MS = 2500L

/**
 * 「再按一次返回退出」的判定窗口。
 *
 * 一级页面按返回不跳转页面，只弹提示；在这个窗口内再次返回才退出应用。
 * 取 2 秒：足够看清提示并再按一次，又不至于隔了很久的误触被算成「第二次」。
 * 提示条本身显示 2.5 秒（[TOAST_DURATION_MS]），略长于窗口，避免提示先消失、
 * 用户照着按却已经不算数。
 */
private const val BACK_TO_EXIT_WINDOW_MS = 2000L

/** 一级页面按返回时的提示文案 */
private const val BACK_TO_EXIT_HINT = "再返回一次，就要和爱车说再见啦"

/**
 * 空调参数下发防抖窗口。
 *
 * 连点加减时只在停手这么久之后发一次「最后那个值」。
 * 取 600ms：短于它的连续点击视为同一个调整动作，
 * 又不会让单次点击感觉被延迟（人的点击间隔通常在 150–300ms）。
 */
private const val AIR_DEBOUNCE_MS = 600L

/**
 * 运行中修改空调时长的编辑起点。
 *
 * 用包装类型而不是裸 `Int?`：时长语义里 `null` 表示「常开」，
 * 需要另一个状态表示「本轮没有时长编辑」。
 */
private data class AirDurationBaseline(val minutes: Int?)

/**
 * 「加载更多」加载态的最短展示时长。
 *
 * 本地 SQLite 分页一般 10ms 内返回，而 400ms 是人对「有事情在发生」的
 * 最低感知阈值（低于这个时长动画只会闪一下，看起来像卡了一帧）。
 * 取 500ms 让转圈稳定可见，又不会让人等得不耐烦。
 */
private const val LOAD_MORE_MIN_MS = 500L

/**
 * 所有页面下拉刷新指示器的最短展示时长。
 *
 * 部分刷新（本地 SQLite 查询、缓存命中）几毫秒就返回；没有最短时长时
 * 刷新指示器一闪而过，用户会以为刷新没有生效。取 600ms 让指示器在
 * 每个页面都完整停留一次再收回，体验保持一致。
 */
private const val PULL_REFRESH_MIN_MS = 600L

/**
 * 行程记录的展示顺序：日期倒序，同一天内开始时刻倒序。
 *
 * 与 [TripStore.loadTripsPage] 的 SQL 排序（`day DESC, start_time DESC`）一致。
 * 两处必须同序，否则「云端合并后重排」与「分页取回」会得到不同顺序，
 * 列表会在用户滚动时莫名跳动。
 *
 * `startTime` 可能为 null（厂商偶发缺字段），null 排在同一天末尾而不是抛异常。
 */
private val TRIP_ORDER: Comparator<TripEntry> =
    compareByDescending<TripEntry> { it.day }
        .thenByDescending { it.startTime ?: "" }

/**
 * 车况自动同步的间隔档位。
 *
 * ## 为什么不是「每功能一个接口」
 *
 * 车锁、车窗、电量、续航、充电、空调、胎压、在线状态**全部来自同一次
 * `/asd/v1/rt/data` 请求的同一份快照**（见 [QQ3Repository.readSnapshot]）。
 * 所以「给每个功能单独定间隔」不能实现成「车锁 5 秒拉一次、电量 5 分钟拉一次」——
 * 那是 8 个并发请求打同一个接口，请求量翻 8 倍，只有限流风险没有收益。
 *
 * 可行的形态是：**全局只有一个循环，间隔取「当前最需要新鲜度的那个场景」**。
 * 下面的常量就是这个判定表的每一格。
 *
 * ## 各档的依据
 *
 * - [POLL_AFTER_ACTION_MS] 5 秒：用户刚下发车控/空调/手动刷新，正盯着屏幕等回执。
 *   只在操作后 [POLL_FAST_WINDOW_MS] 窗口内生效，不是常态。
 * - [POLL_CONTROL_PAGE_MS] 10 秒：空调页需要更快跟上车端温度/开关变化，
 *   用户可能刚在车机上改过温度。
 * - [POLL_CHARGING_MS] 20 秒：充电中电量与功率都在变，但变化速率是
 *   慢充 ~0.2%/分、快充 ~2%/分，20 秒足够看出趋势，再密是纯浪费。
 * - [POLL_OFFLINE_MS] 45 秒：**只在概览页退避**。离线时快照基本不变，
 *   但「重新上线」本身就是要抓的事件，所以不能退太远（旧版 15 分钟是错的）。
 *   空调页不受此限——用户正盯着看，就该保持快节奏。
 * - [POLL_HOME_MS] 30 秒：爱车页是概览，方向对就行。
 * - 行程页 / 轨迹页：[pollIntervalMs] 返回 null，**完全不轮询**，
 *   这两页根本不显示车况。
 *
 * ## 代价
 *
 * 常驻最大 45s→30s 档，空调页 10s（= 360 次/小时），刚操作时 90 秒窗口内 5s。
 * 服务端限流阈值**仍未实测**，若发现请求被拒，优先放大 [POLL_CONTROL_PAGE_MS]。
 */
internal const val POLL_AFTER_ACTION_MS = 5_000L

/** 空调页可见：温度/开关需要更快跟上车端。 */
internal const val POLL_CONTROL_PAGE_MS = 10_000L

/** 充电中（或空调运行中）：电量与功率在变，但不需要秒级。 */
internal const val POLL_CHARGING_MS = 20_000L

/** 车辆离线且停在概览页：轻度退避，但仍要能及时发现重新上线。 */
internal const val POLL_OFFLINE_MS = 45_000L

/** 爱车页（及任何非行程/我的的兜底页）：概览节奏。 */
internal const val POLL_HOME_MS = 30_000L

/**
 * 用户操作后维持「高频观察」的窗口。
 *
 * 90 秒的依据：车控回执通常在数十秒内落地，再往后用户已经不会盯着看了。
 * 窗口越长，5 秒档持续越久、请求越密，所以刻意收得短。
 */
internal const val POLL_FAST_WINDOW_MS = 90_000L

/**
 * 「车窗已下发、待车端上报」标记的最长存活时间。
 *
 * 60 秒的依据：实测车况上报间隔约 10 秒，加上车端执行时间，正常几轮内就能
 * 反映出新档位。超过 60 秒还没变，更可能是车辆离线或指令丢了——此时必须
 * 撤掉意图值回到真实状态，否则按钮会一直亮着一个车端并不在的档位，
 * 比不亮更误导。
 */
internal const val WINDOW_PENDING_TIMEOUT_MS = 60_000L

/**
 * 连续失败时的退避上限。
 *
 * 5 分钟：与旧的「离线退避」同量级，但只在这台手机真的读不到数据时才触发，
 * 而不是因为车辆离线（离线是业务状态，不是故障）。
 */
internal const val POLL_BACKOFF_MAX_MS = 300_000L

/**
 * 当前页面不显示车况时，隔多久再看一眼「页面是否换成需要车况的页」。
 *
 * 为什么不直接用长间隔：切页不会重启 effect（见自动同步处的说明），
 * 若这里等 5 分钟才复查，用户从行程页切回空调页要等 5 分钟才开始快节奏。
 * 1 秒的代价只是一次状态读取，不发请求。
 */
internal const val PAGE_IDLE_RECHECK_MS = 1_000L

/**
 * 手机没网时的重试间隔。
 *
 * 只在 `ConnectivityManager` 报告无网时生效，此时根本不发请求。
 * 15 秒够短，网络一恢复就能立刻接上。
 */
internal const val NETWORK_RETRY_MS = 15_000L

/** 登录步骤：QQ 登录是"取图 → 发短信 → 输码"三步，必须同一实例。 */
private enum class LoginStep { PHONE, IMAGE, SMS_CODE }

/** 从 Compose 的 LocalContext 逐层解包出宿主 Activity；找不到时返回 null。 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 「凭据已确定不可用」——只有这一类才允许清本地会话。
 *
 * 判据刻意收得很紧：只认 HTTP 401 / 本地根本没有会话（SDK 报 authentication）。
 * QQ 通道被顶下线时返回的是 HTTP 200 + 业务码 `code != 0`，与「服务端偶发业务
 * 错误」在协议上无法区分；凭据一旦被清，用户就要重走图片验证码 + 短信全流程。
 * 因此业务码失败一律**不清凭据**，只把原因摆到错误页上，由用户点「重新登录」。
 */
internal fun isAuthFailure(e: Throwable): Boolean = when (e) {
    is CheryException -> e.kind == "authentication"
    else -> false
}

/**
 * 这个页面是否需要车况轮询。
 *
 * 行程页、轨迹页根本不显示车况，在那上面打接口是纯浪费。
 * 「我的」页现在展示车身状态，因此也需要轮询。
 * 这是唯一一处「按功能决定要不要轮询」的地方。
 */
internal fun Route.needsVehiclePolling(): Boolean = when (this) {
    Route.Home, Route.Climate, Route.Profile,
    Route.Charging, Route.Location -> true
    Route.Trip, is Route.TripTrack, Route.CommandHistory -> false
}

/**
 * 当前应该用多长的间隔读一次车况；返回 null 表示这个页面根本不需要读。
 *
 * 判定顺序即优先级，**从上往下第一个命中的决定结果**：
 *
 * 1. 页面不需要车况 → null（行程/轨迹）
 * 2. 用户刚操作过 → [POLL_AFTER_ACTION_MS]（正等回执，不计代价）
 * 3. 空调页 → [POLL_CONTROL_PAGE_MS]（温度/开关需要更快跟上车端）
 * 4. 充电中或空调运行中 → [POLL_CHARGING_MS]（数字在变）
 * 5. 车辆离线 → [POLL_OFFLINE_MS]（快照不变，但要抓重新上线）
 * 6. 其余 → [POLL_HOME_MS]（概览）
 *
 * 最后统一叠加失败退避：连续失败每多一次翻一倍，封顶 [POLL_BACKOFF_MAX_MS]。
 * 退避用 `max` 而非 `min`——已经确定的档位不该因为失败反被缩短。
 */
internal fun pollIntervalMs(
    route: Route,
    recentlyActed: Boolean,
    airOn: Boolean,
    charging: Boolean,
    offline: Boolean,
    consecutiveFailures: Int = 0,
): Long? {
    if (!route.needsVehiclePolling()) return null
    val base = when {
        recentlyActed -> POLL_AFTER_ACTION_MS
        route == Route.Climate -> POLL_CONTROL_PAGE_MS
        charging || airOn -> POLL_CHARGING_MS
        offline -> POLL_OFFLINE_MS
        else -> POLL_HOME_MS
    }
    if (consecutiveFailures <= 0) return base
    // 移位前先夹住，避免失败次数很大时溢出
    val factor = 1L shl consecutiveFailures.coerceIn(0, 8)
    return (base * factor).coerceAtMost(POLL_BACKOFF_MAX_MS).coerceAtLeast(base)
}

/** 鉴权失败的补充说明：优先用服务端原话，避免只剩一句笼统的「登录已失效」。 */
internal fun authReason(e: Throwable): String? = when (e) {
    is QQLoginException -> e.serverMessage.takeIf { it.isNotBlank() }
    else -> null
}

/**
 * 是否像是「登录态被服务端拒绝」。
 *
 * 只用于决定错误页把哪个按钮当主操作（重新登录 vs 重试），
 * **不**用于清凭据——见 [isAuthFailure] 的说明。
 */
internal fun looksLikeSessionRejected(e: Throwable): Boolean = e is QQLoginException

/**
 * 需要控制密码的动作，在密码框里展示的**后果说明**。
 *
 * 密码框同时就是二次确认，所以这段文字必须说清「这条指令会让车做什么」，
 * 而不是泛泛的「确定要继续吗」。
 */
internal fun credentialWarning(action: ControlAction): String = when (action) {
    ControlAction.FIND_CAR ->
        "输入控制密码后，车辆会立即鸣笛并闪灯。" +
            "请确认车辆所在位置适合鸣笛，且你要操作的就是这辆车。"
    else -> "输入控制密码后，指令将下发到车辆。"
}

/**
 * 把底层异常翻译成用户能看懂的提示。
 *
 * SDK 内部用 `require(...)` 做参数校验，抛出的消息是
 * "Failed requirement." 这类无意义文本，直接展示会让人困惑。
 * QQ 通道的异常默认文案是英文 "QQ login business error"，
 * 必须改读 `serverMessage`，否则界面上会出现英文报错。
 */
internal fun friendlyError(e: Throwable): String {
    val raw = e.message.orEmpty()
    return when {
        e is QQLoginException ->
            e.serverMessage.takeIf { it.isNotBlank() } ?: "账号请求被拒绝（${e.code}）"
        raw.contains("Failed requirement", ignoreCase = true) ->
            "输入格式不正确，请检查手机号"
        raw.contains("authentication", ignoreCase = true) ->
            "登录已失效，请重新登录"
        raw.contains("timeout", ignoreCase = true) || e is java.net.SocketTimeoutException ->
            "网络超时，请检查网络后重试"
        raw.contains("UnknownHost", ignoreCase = true) || raw.contains("Connect", ignoreCase = true) ->
            "无法连接服务器，请检查网络"
        raw.isBlank() -> e::class.simpleName ?: "未知错误"
        else -> raw
    }
}

/**
 * 手机当前是否有可用网络（Wi-Fi / 蜂窝 / 以太网都算）。
 *
 * 存在理由：车辆离线时轮询本来就在跑，但如果**手机自己**没网，
 * 每轮请求必然失败——既浪费电又在 UI 上留下假的「读取失败」痕迹。
 * 交给系统直接判断，没网就不发请求。
 *
 * 权限 `ACCESS_NETWORK_STATE` 早已在 Manifest 里声明（此前一直没用上）。
 *
 * 用 `remember { mutableStateOf(...) }` + `DisposableEffect` 注册回调：
 * 不能用 `produceState`，因为它需要 suspend 才能注册监听，而
 * `registerDefaultNetworkCallback` 是同步的，回调线程也不是主线程——
 * 这里统一 `postValue` 语义（Compose 状态赋值本身是线程安全的快照写入）。
 */
@Composable
private fun rememberNetworkAvailable(): Boolean {
    val context = LocalContext.current
    val available = remember { mutableStateOf(isNetworkAvailable(context)) }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager
        if (manager == null) {
            onDispose { }
        } else {
            val callback = object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    available.value = true
                }
                override fun onLost(network: android.net.Network) {
                    // onLost 只说明「这张网没了」，可能还有别的网（Wi-Fi 断、蜂窝在）
                    available.value = isNetworkAvailable(context)
                }
            }
            runCatching { manager.registerDefaultNetworkCallback(callback) }
            onDispose { runCatching { manager.unregisterNetworkCallback(callback) } }
        }
    }
    return available.value
}

/** 系统侧的即时判断；回调用它兜底，避免「一张网掉了但另一张可用」被误判成离线。 */
private fun isNetworkAvailable(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
        as? android.net.ConnectivityManager ?: return true
    val active = manager.activeNetwork ?: return false
    val caps = manager.getNetworkCapabilities(active) ?: return false
    return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/**
 * 调起系统地图选择器导航到车。
 *
 * 坐标是车况自带的 **GCJ02**（见 [io.github.qq3.shared.GeoCoord]），
 * 国内地图 App 的 `geo:` 均按 GCJ02 解析，不需要再转换。
 *
 * 用 `geo:纬度,经度?q=纬度,经度`：`q` 让地图以该点作为目的地搜索/标注，
 * 不带 `q` 时部分地图只把坐标当作地图中心而不进入导航。
 * 直接 `startActivity` + 捕获 [ActivityNotFoundException]，不做
 * `resolveActivity` 预判：Android 11+ 包可见性下预判需要额外的 `<queries>`，
 * 而隐式启动本身不需要。
 */
private fun openMapChooser(context: Context, lat: Double, lon: Double): Boolean {
    if (!lat.isFinite() || !lon.isFinite()) return false
    val coords = "$lat,$lon"
    val geo = Uri.parse("geo:$coords?q=$coords")
    val chooser = Intent.createChooser(Intent(Intent.ACTION_VIEW, geo), "选择地图")
    return try {
        context.startActivity(chooser)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

/** Android 13+ 开启前台服务前请求通知权限；拒绝时服务仍可运行，但通知不可见。 */
private fun requestNotificationPermission(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    ) {
        return
    }
    (context as? Activity)?.requestPermissions(
        arrayOf(Manifest.permission.POST_NOTIFICATIONS),
        NOTIFICATION_PERMISSION_REQUEST,
    )
}

private const val NOTIFICATION_PERMISSION_REQUEST = 1002

/**
 * 应用根组合。
 *
 * 二级页顶栏不显示返回按钮：用系统边缘内滑手势返回，显式按钮多余且占空间。
 */
@Composable
fun App(
    repo: QQ3Repository,
    notifier: Notifier? = null,
    appLock: AppLock? = null,
) {
    QQ3Theme {
        AppContent(repo, notifier, appLock)
    }
}

@Composable
private fun AppContent(
    repo: QQ3Repository,
    notifier: Notifier?,
    appLock: AppLock?,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val appVersion = remember { appVersionName(context) }
    val isDebugBuild = remember { appIsDebugBuild(context) }
    var diagLogSummary by remember { mutableStateOf(DiagLog.summary()) }
    var updateChecking by remember { mutableStateOf(false) }
    var updateDialog by remember { mutableStateOf<UpdateDialogState?>(null) }

    // ---- 天地图密钥（「我的 → 地图」填写，保存在本机）----
    // 两个 Key 类型不同：Web Key 给 WebView JS API 地图，Android Key 给逆地理编码。
    // 启动时读一次，保存/清除后直接更新状态，地图与地名反查立即使用新值。
    val tiandituKeySettings = remember { TiandituKeySettings(context) }
    var tiandituWebKey by remember { mutableStateOf(tiandituKeySettings.webKey) }
    var tiandituAndroidKey by remember { mutableStateOf(tiandituKeySettings.androidKey) }
    var mapKeyValidating by remember { mutableStateOf(false) }
    var mapKeyError by remember { mutableStateOf<String?>(null) }
    var mapKeySaveVersion by remember { mutableIntStateOf(0) }
    val tripEnabled = tiandituWebKey.isNotBlank() && tiandituAndroidKey.isNotBlank()

    var snapshot by remember { mutableStateOf<VehicleSnapshot?>(null) }
    /** 车辆位置的天地图完整地址；null 时由卡片回退显示坐标。 */
    var vehicleAddress by remember { mutableStateOf<String?>(null) }
    var vehicleAddressLoading by remember { mutableStateOf(false) }
    var vehicle by remember { mutableStateOf<Vehicle?>(null) }
    var chargeSchedule by remember { mutableStateOf<ChargeSchedule?>(null) }
    /**
     * 预约充电的编辑草稿。
     *
     * 不能放在页面内部：切 Tab 时页面会离开组合树，
     * `rememberSaveable` 在那种场景下不保证存活（空调温度踩过同一个坑），
     * 用户改完时段切走再回来，草稿会跳回服务端旧值。
     *
     * 初值来自服务端计划；读到 null 时保持 null——此时不渲染表单，
     * 避免用户照着捏造的默认值保存、把车端设置覆盖掉。
     */
    var chargeDraft by remember { mutableStateOf<ChargeSchedule?>(null) }
    // 行程记录
    var tripSettings by remember { mutableStateOf<TripSettings?>(null) }
    var trips by remember { mutableStateOf<List<TripEntry>>(emptyList()) }
    /** 行程 id → 地名。key 形如 "1182952456675524608:start" / ":end" */
    var placeNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    /**
     * 首屏加载态。
     *
     * 语义收窄为「本地还没有任何数据可显示」：本地库命中时页面直接出内容，
     * 这个值保持 false，避免用户对着转圈等云端同步。
     */
    var tripLoading by remember { mutableStateOf(false) }

    /**
     * 分页取数游标：已加载到哪一天（不含）。null 表示还没开始加载。
     *
     * 与 [trips] 分开存，因为游标要用**最后加载的那一页**的末尾 day，
     * 而不是 [trips] 末条的 day——本地分页与云端合并可能让顺序交错，
     * 用列表末条反推会在合并后重复/漏页。
     */
    var tripCursor by remember { mutableStateOf<String?>(null) }

    /** 本地库里是否还有更早的行程（决定是否继续触底加载）。 */
    var tripHasMore by remember { mutableStateOf(false) }

    /** 正在加载下一页（触底加载的转圈由它驱动，与首屏 [tripLoading] 区分）。 */
    var tripLoadingMore by remember { mutableStateOf(false) }

    /** 云端同步进行中（顶部细进度提示用；不阻塞列表渲染）。 */
    var tripSyncing by remember { mutableStateOf(false) }

    /** 行程列表下拉刷新进行中（只由用户下拉触发，驱动刷新指示器）。 */
    var tripRefreshing by remember { mutableStateOf(false) }

    /** 本地缓存统计（我的页展示）；null 表示未启用本地库 */
    var cacheStats by remember { mutableStateOf<TripStoreStats?>(null) }
    /** 反向地理编码器（坐标 → 地名）；key 为空时自动禁用 */
    val addressResolver = remember(tiandituAndroidKey) {
        AddressResolver(tiandituAndroidKey, placeStore = repo.tripStore)
    }

    // 车辆位置地址：只在坐标或天地图 Android Key 变化时解析一次。
    // 用 formatted_address（完整地址）而不是行程地名的 POI 名称；失败时
    // vehicleAddress 保持 null，由 UI 回退显示坐标，不编造地址。
    LaunchedEffect(snapshot?.latitude, snapshot?.longitude, tiandituAndroidKey) {
        val lat = snapshot?.latitude
        val lon = snapshot?.longitude
        if (lat == null || lon == null || tiandituAndroidKey.isBlank()) {
            vehicleAddress = null
            vehicleAddressLoading = false
            return@LaunchedEffect
        }
        vehicleAddress = null
        vehicleAddressLoading = true
        vehicleAddress = withContext(Dispatchers.IO) {
            addressResolver.resolveFormattedAddress(TrackPoint(lon, lat))
        }
        vehicleAddressLoading = false
    }
    var loading by remember { mutableStateOf(false) }
    /**
     * 车况下拉刷新进行中。
     *
     * 与 [loading] 分开：loading 还被登录/首次加载使用，
     * 而下拉指示器只应该由用户主动触发的刷新驱动。
     */
    var snapshotRefreshing by remember { mutableStateOf(false) }
    /**
     * 车况读取的串行锁。
     *
     * 手动 [refresh] 与自动 [silentRefresh] 共用：
     * 用户点「刷新」的瞬间定时器恰好到点，两个请求会同时打同一个接口，
     * 既浪费也会让后到的响应覆盖先到的（可能把新数据盖成旧的）。
     *
     * 用 Mutex 而不是布尔标志：布尔标志下「撞上时直接丢弃」会让用户
     * 点了刷新却毫无反应；Mutex 则让手动刷新排队等前一次读完再执行，
     * 行为可预期。
     */
    val snapshotMutex = remember { Mutex() }
    var busy by remember { mutableStateOf(false) }

    // ---- 近期指令（本地持久化）----
    //
    // 只记录动作名、结果、时间、来源与失败原因文案；不存 VIN、密码、坐标或服务端原始回执。
    // 退出登录 / 会话失效时一并清空，避免下一个账号看到上一个账号的操作记录。
    // 完整历史存在本地 SQLite（CommandHistoryStore），卡片只展示最近 3 条。
    val commandHistoryStore = remember { CommandHistoryStore(context) }
    var commandHistory by remember { mutableStateOf<List<RecentCommand>>(emptyList()) }
    var commandHistoryCount by remember { mutableStateOf(0) }
    // 指令记录二级页（分页）
    var historyItems by remember { mutableStateOf<List<RecentCommand>>(emptyList()) }
    var historyHasMore by remember { mutableStateOf(false) }
    var historyLoading by remember { mutableStateOf(false) }
    var historyLoadingMore by remember { mutableStateOf(false) }
    var historyRefreshing by remember { mutableStateOf(false) }
    var historyCursor by remember { mutableStateOf<RecentCommand?>(null) }

    suspend fun reloadCommandHistory() {
        val (recent, count) = withContext(Dispatchers.IO) {
            commandHistoryStore.loadRecent() to commandHistoryStore.count()
        }
        commandHistory = recent
        commandHistoryCount = count
    }

    /**
     * 记录一条手机端发起的指令。
     *
     * 穿戴端发起的指令由 WearBridge 直接写入同一个存储（来源标记为 WEAR），
     * 两者都会通过 CommandHistoryStore.changes 通知界面刷新。
     */
    suspend fun recordCommand(label: String, outcome: CommandRecordOutcome, reason: String = "") {
        withContext(Dispatchers.IO) {
            commandHistoryStore.append(label, outcome, CommandSource.PHONE, reason = reason)
        }
        reloadCommandHistory()
    }

    /**
     * 加载指令记录二级页。
     *
     * [reset] 为 true 时从最新一条重新加载；否则按当前游标追加下一页。
     */
    suspend fun loadHistoryPage(reset: Boolean) {
        if (reset) {
            historyLoading = true
            try {
                val page = withContext(Dispatchers.IO) {
                    commandHistoryStore.loadPage(before = null)
                }
                historyItems = page.items
                historyHasMore = page.hasMore
                historyCursor = page.items.lastOrNull()
            } finally {
                historyLoading = false
            }
        } else {
            if (historyLoadingMore || !historyHasMore) return
            historyLoadingMore = true
            try {
                // 与行程列表一致：加载动画至少展示 [LOAD_MORE_MIN_MS]，
                // 避免本地查询太快导致转圈一闪而过。
                val startedAt = System.currentTimeMillis()
                val page = withContext(Dispatchers.IO) {
                    commandHistoryStore.loadPage(before = historyCursor)
                }
                val elapsed = System.currentTimeMillis() - startedAt
                if (elapsed < LOAD_MORE_MIN_MS) delay(LOAD_MORE_MIN_MS - elapsed)
                if (page.items.isNotEmpty()) {
                    val seen = historyItems.mapTo(HashSet()) { it.id }
                    historyItems = historyItems + page.items.filter { it.id !in seen }
                    historyCursor = page.items.last()
                }
                historyHasMore = page.hasMore
            } finally {
                historyLoadingMore = false
            }
        }
    }

    /**
     * 等待用户确认的车身动作（车锁/车窗）。
     *
     * 以前确认弹窗写在旧控制卡内部；现在爱车首页也可能发起
     * 同一动作，所以收口到 App 层，避免每个页面各弹一份、语义走样。
     */
    var pendingConfirmAction by remember { mutableStateOf<ControlAction?>(null) }

    /**
     * 预约计划保存中。
     *
     * 为什么与 [busy] 分开：保存要走「下发 → 等回执（最长 30 秒）→ 读回校验」，
     * 这条链路比其它车控长得多。若沿用 [busy]，这 30 秒里预约卡的时间加减
     * 全部禁用，用户想接着调时段会发现「点不动了」——实际上草稿只是本地状态，
     * 锁它没有任何道理。
     *
     * 因此保存只锁「保存」这一个动作，时间与开关保持可改。
     */
    var chargeSaving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    /** 已登录但首次加载失败的原因；非空即展示错误页，等用户手动重试 */
    var loadError by remember { mutableStateOf<String?>(null) }
    /**
     * 该失败是否更像「登录态被服务端拒绝」。
     *
     * 只影响错误页把「重新登录」还是「重试」当主操作，
     * 不影响是否清凭据——凭据只在 HTTP 401 时才清。
     */
    var loadErrorNeedsLogin by remember { mutableStateOf(false) }
    /**
     * 登录页的常驻提示（如「登录已失效」）。
     *
     * 与 [message] 的浮动提示不同，它不会自动消失——用户是被动踢出来的，
     * 必须能一直看到原因，直到开始下一次登录。
     */
    var loginNotice by remember { mutableStateOf<String?>(null) }
    // 浮动提示的自动消失：每次 message 变化都重置计时器
    LaunchedEffect(message) {
        if (message != null) {
            kotlinx.coroutines.delay(TOAST_DURATION_MS)
            message = null
        }
    }
    var loggedIn by remember { mutableStateOf(repo.restore()) }
    // 导航状态：当前 Tab + 当前二级页
    var nav by remember { mutableStateOf(NavState()) }
    // 进入「我的」页时刷新诊断日志摘要（日志在其他页面也会写入）
    LaunchedEffect(nav.route) {
        if (nav.route == Route.Profile) diagLogSummary = DiagLog.summary()
    }
    LaunchedEffect(Unit) {
        DiagLog.info(
            "App",
            "启动 version=${appVersion ?: "—"} ${if (isDebugBuild) "debug" else "正式版"}",
        )
    }

    // ---- 应用锁（生物识别 + 锁屏密码兜底）----
    //
    // 是否启用持久化在 SharedPreferences（只存一个布尔值）；锁状态只在内存里，
    // 进程重建后按「已启用」重新上锁。冷启动时若已启用，直接进锁屏。
    var lockEnabled by remember { mutableStateOf(appLock?.enabled ?: false) }
    var locked by remember { mutableStateOf(lockEnabled) }
    var lockAuthenticating by remember { mutableStateOf(false) }
    var lockError by remember { mutableStateOf<String?>(null) }
    var lockUnavailable by remember { mutableStateOf(false) }

    // ---- 手环 / 手表远控 ----
    //
    // 开关与密码都只存在手机端；设备只通过 interconnect 发白名单请求。
    // 开启后由前台服务保持与小米穿戴 SDK 的连接（用户已明确接受常驻通知）。
    val wearSettings = remember { WearRemoteSettings(context) }
    val wearPasswordStore = remember { WearControlPasswordStore(context) }
    var wearRemoteEnabled by remember { mutableStateOf(wearSettings.enabled) }

    // 毛玻璃特效：默认关闭，由「我的」里的开关控制，只影响内容卡片的材质。
    val glassSettings = remember { GlassEffectSettings(context) }
    var glassEnabled by remember { mutableStateOf(glassSettings.enabled) }

    var wearPasswordSaved by remember { mutableStateOf(wearPasswordStore.hasPassword()) }
    // 常驻通知文案：空字符串表示使用默认文案
    var wearNotificationTitle by remember { mutableStateOf(wearSettings.notificationTitle) }
    var wearNotificationText by remember { mutableStateOf(wearSettings.notificationText) }

    // 启动时读一次本地历史；此后手机端与穿戴端任一侧写入都会通知刷新。
    LaunchedEffect(Unit) {
        reloadCommandHistory()
        CommandHistoryStore.changes.collect {
            reloadCommandHistory()
            if (nav.route == Route.CommandHistory) loadHistoryPage(reset = true)
        }
    }

    /** 锁屏层请求解锁：系统验证成功后才会撤掉锁屏。 */
    fun requestUnlock() {
        val lock = appLock ?: return
        if (lockAuthenticating) return
        if (!lock.canAuthenticate()) {
            lockUnavailable = true
            lockError = "设备未设置可用的指纹、面容或锁屏密码"
            return
        }
        lockUnavailable = false
        lockError = null
        lockAuthenticating = true
        lock.authenticate(
            title = "解锁应用",
            subtitle = "验证指纹、面容或锁屏密码",
        ) { ok, err ->
            lockAuthenticating = false
            if (ok) {
                locked = false
                lockError = null
            } else {
                lockError = err
            }
        }
    }

    /** 「我的」页切换应用锁：开启前先验证一次，确认本人且设备可用。 */
    fun setAppLockEnabled(enabled: Boolean) {
        val lock = appLock ?: return
        if (!enabled) {
            lock.enabled = false
            lockEnabled = false
            locked = false
            lockError = null
            lockUnavailable = false
            message = "已关闭应用锁"
            return
        }
        if (lockAuthenticating) return
        if (!lock.canAuthenticate()) {
            message = "设备未设置指纹、面容或锁屏密码，无法开启"
            return
        }
        lockAuthenticating = true
        lock.authenticate(
            title = "开启应用锁",
            subtitle = "先验证一次以确认身份",
        ) { ok, err ->
            lockAuthenticating = false
            if (ok) {
                lock.enabled = true
                lockEnabled = true
                locked = false
                message = "已开启应用锁"
            } else {
                message = "未开启应用锁：${err ?: "验证已取消"}"
            }
        }
    }

    /** 「我的」页切换手环 / 手表远控：开启时启动前台桥接服务。 */
    fun setWearRemoteEnabled(enabled: Boolean) {
        wearSettings.enabled = enabled
        wearRemoteEnabled = enabled
        if (enabled) {
            WearRemoteService.start(context)
            requestNotificationPermission(context)
            message = "手环 / 手表远控已开启，请保持小米运动健康与设备连接"
        } else {
            WearRemoteService.stop(context)
            message = "手环 / 手表远控已关闭"
        }
    }

    fun saveWearPassword(password: String) {
        if (password.isBlank()) {
            message = "控制密码不能为空"
            return
        }
        runCatching { wearPasswordStore.save(password) }
            .onSuccess {
                wearPasswordSaved = true
                message = "手环 / 手表控制密码已加密保存"
            }
            .onFailure { message = "保存控制密码失败" }
    }

    fun clearWearPassword() {
        wearPasswordStore.clear()
        wearPasswordSaved = false
        message = "已清除手环 / 手表控制密码"
    }

    /**
     * 「我的」页保存保活通知文案。留空、或与默认文案完全相同，都按「未自定义」
     * 保存（存空值），这样未自定义的用户仍会跟随默认文案的变化。
     * 远控开启时立即刷新常驻通知。
     */
    fun saveWearNotificationCopy(title: String, text: String) {
        fun normalize(value: String, default: String) =
            value.trim().let { if (it == default) "" else it }
        val savedTitle = normalize(title, WearNotificationCopy.DEFAULT_TITLE)
        val savedText = normalize(text, WearNotificationCopy.DEFAULT_TEXT)
        wearSettings.notificationTitle = savedTitle
        wearSettings.notificationText = savedText
        wearNotificationTitle = wearSettings.notificationTitle
        wearNotificationText = wearSettings.notificationText
        if (wearRemoteEnabled) {
            runCatching { WearRemoteService.refresh(context) }
        }
        message = if (wearNotificationTitle.isBlank() && wearNotificationText.isBlank()) {
            "通知文案已恢复默认"
        } else {
            "通知文案已保存"
        }
    }

    /** 退出登录时一并关闭手环 / 手表远控并清掉加密缓存，避免旧会话被设备继续使用。 */
    fun disableWearRemoteOnLogout() {
        wearSettings.enabled = false
        wearRemoteEnabled = false
        WearRemoteService.stop(context)
        wearPasswordStore.clear()
        wearPasswordSaved = false
    }

    // 应用锁状态同步给手环桥接层：锁定期间桥接拒绝请求。
    LaunchedEffect(lockEnabled, locked) {
        WearBridgeGate.appLockEnabled = lockEnabled
        WearBridgeGate.appLocked = lockEnabled && locked
    }

    // 已开启时，App 回到前台确保桥接服务仍在运行（系统可能回收过进程）。
    LaunchedEffect(wearRemoteEnabled) {
        if (wearRemoteEnabled) {
            runCatching { WearRemoteService.start(context) }
        }
    }

    // 锁定期间给窗口加 FLAG_SECURE：最近任务预览与截屏都不显示车辆内容。
    // 解锁后清除，正常截图不受影响。
    LaunchedEffect(lockEnabled, locked) {
        appLock?.setSecureWindow(lockEnabled && locked)
    }

    /**
     * 用户最近一次主动操作的时间戳（车控、空调下发、手动刷新）。
     *
     * 用途只有一个：操作后 [POLL_FAST_WINDOW_MS] 窗口内把轮询提到 5 秒档，
     * 让「我按了锁车，界面什么时候跟上车」这段等待尽量短。
     *
     * 用 `mutableLongStateOf` 而不是普通变量：它是 Compose 状态，
     * 但循环体每轮都会读一次，不需要靠它触发重组——放这里纯粹是因为
     * 多个操作入口（runAction / 空调下发 / refresh）都要写同一个值。
     */
    var lastUserActionAt by remember { mutableLongStateOf(0L) }

    /**
     * 轮询循环的唤醒信号（CONFLATED：只保留最后一次）。
     *
     * 循环在 `delay` 里等下一轮，这个通道能让它提前醒来重新判定档位。
     * 切页、用户操作、网络恢复都会往这里丢一次。
     */
    val pollWakeUp = remember { Channel<Unit>(Channel.CONFLATED) }

    /** 标记一次用户主动操作，开启高频观察窗口。 */
    fun markUserAction() {
        lastUserActionAt = System.currentTimeMillis()
        // 同时唤醒循环：立刻按"刚操作过 → 5 秒档"重算，不必等旧周期走完
        pollWakeUp.trySend(Unit)
    }

    /** 是否处于「刚操作过」的高频窗口内。 */
    fun isRecentlyActed(): Boolean {
        val at = lastUserActionAt
        if (at == 0L) return false
        val elapsed = System.currentTimeMillis() - at
        // 负数说明系统时间被改回去了，当作「刚操作过」处理，窗口很快自然过期
        return elapsed >= 0 && elapsed < POLL_FAST_WINDOW_MS
    }

    /**
     * 连续轮询失败次数，驱动 [pollIntervalMs] 的退避。
     *
     * 只在 [silentRefresh] 真的读失败时累加，成功一次立刻归零。
     * ⚠️ 必须 remember：直接写 `var x = 0` 会在每次重组时被重置回 0，
     * 退避就永远不生效（这个 Composable 会因很多状态变化而重组）。
     */
    var consecutivePollFailures by remember { mutableIntStateOf(0) }

    // 空调温度提到这里而不是留在页面内：
    // 切 Tab 时页面会离开组合树，`rememberSaveable` 在该场景下
    // 不保证存活（实测切走再回来会跳回默认值）。放在 App 层可跨 Tab 保持。
    //
    // 语义是「最后已知的设定温度」：既存用户在这里点 ± 的输入，也存车端上报值
    // （回写见下方 LaunchedEffect）。**不是**「用户上次在 App 里选的」——
    // 那个语义会导致关空调后跳回初值、关掉再开时把车端设定改掉。
    // 初值 24℃ 只在「车端还没上报过、用户也还没调过」时出现。
    var airTemperature by rememberSaveable { mutableIntStateOf(AirTemperature.DEFAULT) }

    /**
     * 手机侧刚下发、但车端还没回报确认的空调参数。
     *
     * 为什么需要：双向同步里「手机 → 车端」不是瞬时的——下发后要等车辆
     * 执行、再等下一次车况上报，中间有数秒到数十秒的空档。这段空档里如果
     * 直接显示车端旧值，用户会看到「按了 + 又弹回原值」，像是操作失败。
     *
     * 因此本地留一份「意图值」压在上面；等车端回报出同样的值就清掉，
     * 之后重新回到「跟车端」。null 表示没有待确认的写入。
     */
    var airPendingTemperature by remember { mutableStateOf<Int?>(null) }

    /**
     * 上一轮已处理过的车端设定温度，即 [AirTemperature.shouldAdoptReported]
     * 的比对基准。
     *
     * 用途：区分「车端提供了新信息」与「车端还停在旧值」。前者要跟随，
     * 后者要保住用户本地刚调的值（关机态预调温度时尤其关键）。
     *
     * 不进 rememberSaveable：进程重建后从 null 开始，第一次上报必然采纳，
     * 这正是想要的（重建后没有任何本地意图需要保护）。
     */
    var airLastReportedTemperature by remember { mutableStateOf<Int?>(null) }
    /**
     * 最近一次「用户改了温度」的请求序号，用来触发防抖下发。
     *
     * 为什么不用 airPendingTemperature 直接当触发器：下发完要清掉这个标记，
     * 而清标记本身又会重新触发下发 Effect，导致同一条指令发两次。
     * 用一个只增不减的序号当 key，清标记就不会再触发。
     */
    var airRequestSeq by remember { mutableIntStateOf(0) }

    /**
     * 本轮温度编辑的**起点值**：用户开始点 ± 之前，界面显示的是什么。
     *
     * 用途只有一个：下发被车端明确拒绝时（车已启动 → 码 95/31 等），把
     * 「最后已知温度」退回这里，不再停在那个一厢情愿的新值上。
     *
     * 为什么单独记而不是拿 `snapshot.airTemperature` 兜底：车况快照可能是
     * 几十秒前的旧数据，且用户在关机态预调过温度时二者本来就不同——
     * 能退回到「用户按下 + 之前的那个显示值」，才符合他看到的东西。
     *
     * 只在「起点还没有记录」时写入（`?:` 形式），因此连点 26→27→28 记录的
     * 起点始终是 26，中途失败退回 26 而不是 27。
     *
     * 成功后清空：一次编辑结束，下次点 + 重新取起点。
     */
    var airEditBaseline by remember { mutableStateOf<Int?>(null) }

    /**
     * 空调开启时长（分钟）；`null` 表示常开（请求不携带 `times`）。
     *
     * 与温度一样提到 App 层：切 Tab 时页面会离开组合树，放在页面内会丢。
     * 默认常开，保持此前「不传 times、由用户手动关闭」的行为。
     */
    var airDurationMinutes by rememberSaveable { mutableStateOf<Int?>(AirDuration.DEFAULT) }

    /**
     * 运行中修改时长的编辑起点；`null` 表示本轮没有时长编辑。
     * 下发被明确拒绝时用它把选择退回改动前的值。
     */
    var airDurationBaseline by remember { mutableStateOf<AirDurationBaseline?>(null) }

    /**
     * 本次会话是否刚成功下发过「开启空调」。
     *
     * 为什么要单独记：空调状态只能靠车辆上报刷新，而车辆离线/刚下电时
     * 快照会停在指令之前。实测（2026-12-10）用户开了空调、车端确实在吹暖风，
     * App 却因为读的是 36 分钟前的快照而显示「已关闭」。
     * 这个标记让界面能说「已下发，状态待车辆上报」，而不是断言「已关闭」。
     *
     * 只要车况反映出开启就清掉；关闭空调时也清掉。
     */
    var airCommandedOn by remember { mutableStateOf(false) }

    /**
     * 车窗：已下发但车端尚未回报的目标档位。
     *
     * 为什么需要：车窗档位只能靠车辆上报刷新，而实测上报间隔约 10 秒，
     * 加上车端执行时间，点完「留缝」到界面点亮要十几秒。这段空档里若只用
     * 快照，用户看到的就是「点了没反应」——正是用户反馈的那个 bug。
     *
     * 因此本地留一份意图值压在上面，让按钮**立刻**有反馈。注意它的语义是
     * 「已下发，待车辆上报」，不是「车已到位」：界面上会同时显示这行提示，
     * 不与真实状态混为一谈（`vehicle-state-fields-zh.md` 禁止用控制请求值
     * 反推状态，这里只是把「意图」如实标注出来）。
     *
     * 清除条件（任一）：
     * 1. 车端回报出一个**具体**档位（Closed / Vent / Open）——交还给真实状态；
     * 2. 超过 [WINDOW_PENDING_TIMEOUT_MS]——车辆离线或指令丢失时不能长期挂着；
     * 3. 下发失败——由调用方在 Failed 分支清掉。
     *
     * 车端报 [WindowMode.Transition] 时**不清**：那是动作进行中，正需要意图值
     * 撑住界面，等上报统一后再交给真实状态。
     */
    var pendingWindowMode by remember { mutableStateOf<WindowMode?>(null) }
    /** [pendingWindowMode] 的起始时刻，用于超时回落。 */
    var pendingWindowSince by remember { mutableStateOf(0L) }
    /**
     * 下发那一刻车端上报的档位（基准值）。
     *
     * ⚠️ 这个字段是修一个会让整个功能失效的 bug 才加的：`runAction` 在受理后
     * 立刻 `reloadSnapshotQuietly()`，而车端执行 + 上报有延迟，所以那一刻快照
     * 仍然是**旧档位**。若只用「快照档位 ≠ 意图档位」来判断「车端改主意了」，
     * 意图值会在毫秒内被清掉——按钮又变成点了没反应。
     *
     * 有了基准值就能区分两件事：
     * - 快照仍等于基准值 → 车端还没反应，继续等（不清）
     * - 快照变成某个**不同于基准、也不同于意图**的具体档位 → 车端确实到了别处
     *   （例如同时在车机上操作过），以车端为准，清掉意图值
     */
    var pendingWindowBaseMode by remember { mutableStateOf<WindowMode?>(null) }

    /**
     * 车锁版 [pendingWindowMode]：已下发、车端尚未回报的上锁意图。
     *
     * `true` = 已下发上锁、`false` = 已下发解锁、`null` = 没有挂起的意图。
     *
     * 受理后立刻让按钮显示目标状态（否则要等 10 秒一轮的上报，用户看到的就是
     * 「点了没反应」）。清除条件与车窗一致：
     * 1. 车端回报值与意图一致 → 交还给真实状态；
     * 2. 超过 [WINDOW_PENDING_TIMEOUT_MS] → 车辆离线或指令丢失时不能长期挂着；
     * 3. 下发明确失败 → 由 [runAction] 的 Failed 分支清掉。
     *
     * 与车窗不同之处：车锁没有「四门不一致」的中间态，`doorLocked` 只有
     * true / false / null 三种，所以不需要基准值——车端回报等于意图即算到位，
     * 回报仍等于下发时的旧值就继续等，超时兜底。
     */
    var pendingDoorLocked by remember { mutableStateOf<Boolean?>(null) }
    /** [pendingDoorLocked] 的起始时刻，用于超时回落。 */
    var pendingDoorSince by remember { mutableStateOf(0L) }

    // 登录态
    // step 只区分「还没发短信」和「短信已发可登录」两态；图片验证码
    // 全程活在弹窗里，弹窗关闭即作废，不需要进状态机。
    var step by remember { mutableStateOf(LoginStep.PHONE) }
    var phone by remember { mutableStateOf("") }
    var smsCode by remember { mutableStateOf("") }
    // 图片验证码弹窗：显示中 = 用户正在填图；数据只在弹窗生命周期内有效
    var showCaptchaDialog by remember { mutableStateOf(false) }
    var imageData by remember { mutableStateOf<String?>(null) }
    var imageAnswer by remember { mutableStateOf("") }
    /** 弹窗内的错误提示（图错/过期等），与主页浮动提示分开 */
    var captchaDialogError by remember { mutableStateOf<String?>(null) }

    /** 关闭弹窗并作废图片状态。图一次一图，作废无损失。 */
    fun closeCaptchaDialog() {
        showCaptchaDialog = false
        imageData = null
        imageAnswer = ""
        captchaDialogError = null
    }

    /**
     * 取一张新的图片验证码（弹窗打开时调用，含「换一张」）。
     * 每次调用服务端都会生成新图，且绑定当前会话 cookie。
     */
    fun fetchCaptcha() {
        if (phone.length != 11) {
            captchaDialogError = "请输入 11 位手机号"
            return
        }
        scope.launch {
            loading = true
            captchaDialogError = null
            loginNotice = null
            try {
                imageData = withContext(Dispatchers.IO) { repo.fetchImageChallenge(phone) }
                imageAnswer = ""
            } catch (e: Exception) {
                captchaDialogError = "获取验证码失败：${friendlyError(e)}"
            } finally {
                loading = false
            }
        }
    }

    /**
     * 清空所有与「已登录」相关的界面状态，回到手机号登录页。
     *
     * 退出登录与被顶下线共用同一套清理，避免两处状态漏清。
     */
    fun clearLocalState() {
        loggedIn = false
        vehicle = null
        snapshot = null
        vehicleAddress = null
        vehicleAddressLoading = false
        chargeSchedule = null
        chargeDraft = null
        tripSettings = null
        trips = emptyList()
        tripCursor = null
        tripHasMore = false
        tripLoadingMore = false
        tripSyncing = false
        tripRefreshing = false
        snapshotRefreshing = false
        placeNames = emptyMap()
        loadError = null
        loadErrorNeedsLogin = false
        // 主动退出登录时不该留下「登录已失效」的提示；
        // dropSession() 在调用本方法之后才写入提示，顺序不能颠倒。
        loginNotice = null
        step = LoginStep.PHONE
        showCaptchaDialog = false
        captchaDialogError = null
        phone = ""
        imageData = null
        imageAnswer = ""
        smsCode = ""
        nav = NavState()
        pendingConfirmAction = null
        commandHistory = emptyList()
        commandHistoryCount = 0
        historyItems = emptyList()
        historyHasMore = false
        historyRefreshing = false
        historyCursor = null
        commandHistoryStore.clear()
    }

    /**
     * 鉴权失效的统一收尾：清本地会话、回登录页。
     *
     * 被顶下线后服务端不会再恢复这个 token，留在原页面只会继续报错，
     * 所以这里直接把用户送回登录页，而不是让他自己猜。
     * [reason] 用服务端原话（如「账号已在其他设备登录」），比笼统的
     * 「登录已失效」更能解释为什么被踢出来。
     */
    fun dropSession(reason: String? = null) {
        repo.clearSession()
        clearLocalState()
        // 常驻在登录页，不随浮动提示一起消失
        loginNotice = "登录已失效，请重新登录" + (reason?.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: "")
    }

    fun loadVehicle() {
        scope.launch {
            loading = true
            message = null
            loadError = null
            loadErrorNeedsLogin = false
            try {
                val cars = withContext(Dispatchers.IO) { repo.discoverVehicles() }
                val car = cars.firstOrNull { it.isDefault } ?: cars.firstOrNull()
                if (car == null) {
                    loadError = "未发现车辆。授权账号需手工提供 VIN。"
                } else {
                    vehicle = car
                    // 车图已改为内置资源（HomePage 内 imageResource），
                    // 不再拉取 car.imageUrl。
                    // 走锁：设置 vehicle 会立刻触发自动同步的 LaunchedEffect，
                    // 不串行的话这里和循环的首次刷新会并发打同一个接口。
                    snapshotMutex.withLock {
                        snapshot = withContext(Dispatchers.IO) { repo.readSnapshot(car.vin) }
                    }
                    chargeSchedule = runCatching {
                        withContext(Dispatchers.IO) { repo.readChargeSchedule(car.vin) }
                    }.getOrNull()
                    chargeDraft = chargeSchedule?.normalizedForEditing()
                }
            } catch (e: Exception) {
                // 只有 HTTP 401 这种「凭据确定不可用」才清会话回登录页；
                // 其余（含 QQ 业务码失败）一律停在错误页，凭据保留，用户可重试。
                if (isAuthFailure(e)) {
                    dropSession(authReason(e))
                } else {
                    loadError = friendlyError(e)
                    loadErrorNeedsLogin = looksLikeSessionRejected(e)
                }
            } finally {
                loading = false
            }
        }
    }

    /**
     * 静默刷新：只更新快照与通知，不动 [loading]、不弹提示。
     *
     * 供自动同步循环使用。与手动 [refresh] 共用 [snapshotMutex]。
     *
     * @return 是否真的读成功。自动同步用它累计 [consecutivePollFailures]：
     *   「跳过本轮（锁被占用）」也算成功，否则手动刷新撞上循环时会被误判成故障，
     *   把间隔一路退到 5 分钟。
     */
    suspend fun silentRefresh(): Boolean {
        val v = vehicle ?: return false
        // 拿不到锁说明已有一次读取在飞：本轮直接跳过即可，
        // 反正下一轮还会再来，没必要排队堆积。
        if (!snapshotMutex.tryLock()) return true
        try {
            val prev = snapshot
            val next = withContext(Dispatchers.IO) { repo.readSnapshot(v.vin) }
            snapshot = next
            if (notifier != null) {
                AlertDetector.diff(prev, next).forEach { notifier.notify(it) }
            }
            return true
        } catch (e: CancellationException) {
            // ⚠️ 必须原样抛出。CancellationException 也是 Exception，
            // 若被下面的分支吞掉，`repeatOnLifecycle` 取消协程时这个协程
            // 会「看起来正常结束」，结构化的取消语义就断了——
            // 表现为退到后台后循环仍在跑，正是本功能最想避免的事。
            throw e
        } catch (e: Exception) {
            // 静默失败：网络抖动不该弹提示打断用户，但登录失效要处理
            if (isAuthFailure(e)) dropSession(authReason(e))
            return false
        } finally {
            snapshotMutex.unlock()
        }
    }

    /**
     * 手动刷新车况（下拉刷新）。
     *
     * @param withChargeSchedule 充电管理页需要同时刷新预约充电计划。
     *   若用户正在编辑且草稿与车端计划不同，只更新车端计划，保留用户草稿。
     */
    fun refresh(withChargeSchedule: Boolean = false) {
        val v = vehicle ?: return
        // 已有刷新在飞时忽略重复触发（下拉手势可能连续回调）
        if (snapshotRefreshing) return
        // 手动刷新也开高频窗口：用户点刷新就是想看数字变
        markUserAction()
        scope.launch {
            snapshotRefreshing = true
            val startedAt = System.currentTimeMillis()
            message = null
            // 手动刷新排队等前一次读完：用户点了就该有结果，
            // 不能像自动同步那样直接丢弃。
            try {
                snapshotMutex.withLock {
                    val prev = snapshot
                    val next = withContext(Dispatchers.IO) { repo.readSnapshot(v.vin) }
                    snapshot = next
                    consecutivePollFailures = 0
                    // 检测状态变化并推送通知（首次加载不会产生通知）
                    if (notifier != null) {
                        AlertDetector.diff(prev, next).forEach { notifier.notify(it) }
                    }
                }
                if (withChargeSchedule) {
                    val scheduleResult = runCatching {
                        withContext(Dispatchers.IO) { repo.readChargeSchedule(v.vin) }
                    }
                    scheduleResult.getOrNull()?.let { schedule ->
                        // 草稿与旧车端计划不同 = 用户有未保存修改，不能被刷新覆盖。
                        val dirty = chargeDraft != null &&
                            !chargeDraft!!.sameEditableFieldsAs(
                                chargeSchedule?.normalizedForEditing()
                            )
                        chargeSchedule = schedule
                        if (!dirty) chargeDraft = schedule.normalizedForEditing()
                    }
                    scheduleResult.exceptionOrNull()?.let { e ->
                        if (isAuthFailure(e)) dropSession(authReason(e))
                        else if (message == null) {
                            message = "读取预约计划失败：${friendlyError(e)}"
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isAuthFailure(e)) dropSession(authReason(e))
                else message = "读取车况失败：${friendlyError(e)}"
            } finally {
                // 刷新很快完成时也保留一段可见的过渡，
                // 不让指示器一闪而过。
                val elapsed = System.currentTimeMillis() - startedAt
                if (elapsed < PULL_REFRESH_MIN_MS) {
                    delay(PULL_REFRESH_MIN_MS - elapsed)
                }
                snapshotRefreshing = false
            }
        }
    }

    /**
     * 在锁内重新读取车况并写回，失败时保持原快照。
     *
     * 车控指令成功后调用（「执行成功了，把最新状态拉回来」）。
     * 走同一把 [snapshotMutex]，避免和自动同步循环并发打接口；
     * 不跑 AlertDetector——这是用户自己刚触发的动作，不该再推一条通知。
     */
    suspend fun reloadSnapshotQuietly() {
        val v = vehicle ?: return
        try {
            snapshotMutex.withLock {
                snapshot = withContext(Dispatchers.IO) { repo.readSnapshot(v.vin) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 读失败不影响指令本身的结果提示，保持原快照即可
        }
    }

    fun runAction(action: ControlAction, onDone: (String) -> Unit = { message = it }) {
        val v = vehicle ?: return
        // 车控是「用户正盯着等结果」的典型场景：立刻进 5 秒档
        markUserAction()
        scope.launch {
            busy = true
            try {
                val outcome = withContext(Dispatchers.IO) { repo.submit(v.vin, action) }
                recordCommand(action.label, outcome.recordOutcome(), outcome.recordReason())
                onDone(
                    when (outcome) {
                        is CommandOutcome.Success -> "${action.label}：执行成功"
                        is CommandOutcome.Pending -> "${action.label}：已受理，回执超时（结果未知，请勿重复操作）"
                        is CommandOutcome.Failed -> "${action.label}：失败 — ${friendlyControlFailure(outcome.code, outcome.reason)}"
                        is CommandOutcome.Uncertain -> "${action.label}：结果不确定（${outcome.message}），请稍后刷新确认"
                    }
                )
                // 车窗：受理即点亮目标档位，等车端上报后交还真实状态。
                // Failed 时清掉——指令明确没被接受，不该让按钮亮着。
                action.windowTargetMode?.let { target ->
                    when (outcome) {
                        // 受理即记录意图，并**同时记下当时的车端档位作基准**。
                        // 基准值用来区分「车端还没反应」与「车端到了别处」，
                        // 见 pendingWindowBaseMode 的说明。
                        is CommandOutcome.Success, is CommandOutcome.Pending -> {
                            pendingWindowBaseMode = snapshot?.windowMode
                            pendingWindowMode = target
                            pendingWindowSince = System.currentTimeMillis()
                        }
                        is CommandOutcome.Failed -> {
                            pendingWindowMode = null
                            pendingWindowBaseMode = null
                            pendingWindowSince = 0L
                        }
                        // Uncertain：结果未知，和 Pending 一样保留意图值。
                        // 撤回会导致「可能已经动了，界面却说没动」。
                        is CommandOutcome.Uncertain -> {
                            pendingWindowBaseMode = snapshot?.windowMode
                            pendingWindowMode = target
                            pendingWindowSince = System.currentTimeMillis()
                        }
                    }
                }
                if (outcome is CommandOutcome.Success) {
                    // 关闭空调后「刚开启」的待确认标记就该失效，
                    // 否则关掉之后还会显示「已下发开启，状态待上报」。
                    if (action == ControlAction.AIR_OFF) {
                        airCommandedOn = false
                        // 关机后不可能再有温度下发落地（防抖 Effect 见 airOn 为 false
                        // 会直接返回），挂着的 pending 永远等不到车端确认来清除，
                        // 会长期压住车端值。这里一并撤掉。
                        airPendingTemperature = null
                        airDurationBaseline = null
                    }
                    reloadSnapshotQuietly()
                }
                // 车锁：受理即显示目标状态，等车端上报后交还真实状态。
                // 与车窗同一套规则：Failed 清掉（指令明确没被接受），
                // Pending / Uncertain 保留（结果未知时不能断言「没动」）。
                action.doorLockTarget?.let { target ->
                    when (outcome) {
                        is CommandOutcome.Success, is CommandOutcome.Pending, is CommandOutcome.Uncertain -> {
                            pendingDoorLocked = target
                            pendingDoorSince = System.currentTimeMillis()
                        }
                        is CommandOutcome.Failed -> {
                            pendingDoorLocked = null
                            pendingDoorSince = 0L
                        }
                    }
                }
            } catch (e: Exception) {
                recordCommand(action.label, CommandRecordOutcome.Uncertain, friendlyError(e))
                onDone("${action.label}：${friendlyError(e)}")
            } finally {
                busy = false
            }
        }
    }

    /**
     * 发起一个车控动作的统一入口：
     * - 需要二次确认的（车锁/车窗）先弹全局确认框；
     * - 其余动作直接走 [runAction]。
     *
     * 寻车需要控制密码，不走这里，由 [pendingCredentialAction] 接管。
     */
    fun requestAction(action: ControlAction) {
        if (action.requiresConfirm) {
            pendingConfirmAction = action
        } else {
            runAction(action)
        }
    }

    /** 调起系统地图选择器导航到车；坐标缺失或没有地图应用时给一次提示。 */
    fun openCarNavigation() {
        val lon = snapshot?.longitude
        val lat = snapshot?.latitude
        if (lon != null && lat != null) {
            if (!openMapChooser(context, lat, lon)) {
                message = "无法打开地图应用"
            }
        }
    }

    /**
     * 反查起终点地名。
     *
     * 逐条串行解析并即时写入状态：地名一个个出现，比"等全部解析完再一起显示"
     * 感知更快。AddressResolver 内部有坐标级缓存，重复点不会二次请求。
     *
     * 解析失败的点不写进 placeNames，UI 会显示「解析中…」并允许下次刷新重试
     * （resolver 只缓存成功结果，所以重试是真的重试，不是读缓存）。
     */
    suspend fun resolvePlaceNames(entries: List<TripEntry>) {
        if (!addressResolver.enabled) return
        for (entry in entries) {
            val id = entry.id ?: continue
            val startKey = "$id:start"
            val endKey = "$id:end"
            if (!placeNames.containsKey(startKey)) {
                val name = withContext(Dispatchers.IO) { addressResolver.resolve(entry.startPoint) }
                if (name != null) placeNames = placeNames + (startKey to name)
            }
            if (!placeNames.containsKey(endKey)) {
                val name = withContext(Dispatchers.IO) { addressResolver.resolve(entry.endPoint) }
                if (name != null) placeNames = placeNames + (endKey to name)
            }
        }
    }

    /**
     * 云端同步完成后，把本地最新的行程合并进已展示列表。
     *
     * ## 为什么只重取第一页，而不是按已加载范围整段重读
     *
     * 云端窗口只有 7 天（[QQ3Repository.RECENT_TRIP_DAYS]），而首屏固定加载
     * 7 天（[INITIAL_PAGE_DAYS]），两者范围一致，所以**第一页足够覆盖
     * 所有可能变化的记录**。
     *
     * 反过来「按已加载天数重读整段」是错的：如果同步新增了今天这一天的行程，
     * 重读「最新 N 天」就会把列表末尾最老的那一天挤出去——用户已经看到过的
     * 历史凭空消失，而游标还停在旧位置，那次丢失的记录再也不会被翻出来。
     *
     * ## 合并而非替换
     *
     * 按 trip id 覆盖：厂商可能修正里程/时长，同一条要换成新值；
     * 本地独有的旧记录原样保留。合并后整体重排，保证「按天倒序」不被破坏。
     *
     * ⚠️ 局部函数在 Kotlin 里只能引用**声明在它之前**的函数，
     * 因此本函数必须写在 [loadTripData] 上方。
     */
    suspend fun mergeFreshTrips() {
        val v = vehicle ?: return
        val fresh = withContext(Dispatchers.IO) {
            repo.loadLocalTripsPage(v.vin, beforeDay = null)
        }

        // 首装 / 刚清过缓存：本地原先是空的，同步后才有了数据。
        // 这条分支必须单独处理——否则「合并」无从谈起，用户会停在
        // 「暂无行程记录」上，得下拉刷新才能看到刚同步下来的行程。
        if (trips.isEmpty()) {
            if (fresh.items.isEmpty()) return
            trips = fresh.items
            tripCursor = fresh.nextCursor
            tripHasMore = fresh.hasMore
            resolvePlaceNames(fresh.items)
            return
        }

        if (fresh.items.isEmpty()) return

        val freshById: Map<String, TripEntry> = fresh.items
            .mapNotNull { t -> t.id?.let { id -> id to t } }
            .toMap()
        if (freshById.isEmpty()) return

        // 1) 已展示的条目用新值覆盖
        val merged: List<TripEntry> = trips.map { t -> t.id?.let { freshById[it] } ?: t }
        // 2) 新增的天（同步带进来的今天）补进列表
        val known = HashSet<String>()
        merged.forEach { t -> t.id?.let { known += it } }
        val added = fresh.items.filter { t -> t.id != null && t.id !in known }

        trips = (merged + added).sortedWith(TRIP_ORDER)
        // 游标不动：合并只影响最新的这段，更早的页序没变
        resolvePlaceNames(added.ifEmpty { fresh.items })
    }

    /**
     * 进入行程记录页时的首屏加载。
     *
     * ## 为什么改成两段式
     *
     * 旧实现是「读设置（网络）→ 读全部行程（本地 + 云端 8 个请求）→ 一次性赋值」，
     * 用户每次进页都要等云端 7 天全部拉完才看到内容，本地 SQLite 完全没起到
     * 秒开作用（表现就是「每次都像从云端拉近 7 日」）。
     *
     * 现在：
     * 1. **先出本地第一页**（纯 SQLite，毫秒级），有数据就直接渲染，不显示转圈；
     * 2. 云端同步与设置读取并行跑，完成后把新数据合并进已加载范围，列表原地更新。
     *
     * 本地一条都没有（首装 / 刚清过缓存）时才退化成「等云端」。
     */
    fun loadTripData() {
        if (!tripEnabled) return
        val v = vehicle ?: return
        scope.launch {
            // ---- 第一段：本地优先 ----
            val localPage = withContext(Dispatchers.IO) {
                repo.loadLocalTripsPage(v.vin, beforeDay = null)
            }
            trips = localPage.items
            tripCursor = localPage.nextCursor
            tripHasMore = localPage.hasMore
            // 本地为空才显示首屏转圈；否则页面已经有内容了
            tripLoading = localPage.items.isEmpty()

            // 地名解析只针对本地这批，不阻塞首屏
            if (localPage.items.isNotEmpty()) resolvePlaceNames(localPage.items)

            // ---- 第二段：云端同步（不阻塞列表） ----
            tripSyncing = true
            try {
                val settings = withContext(Dispatchers.IO) {
                    runCatching { repo.readTripSettings(v.vin) }.getOrNull()
                }
                if (settings != null) tripSettings = settings

                val remote = withContext(Dispatchers.IO) {
                    runCatching { repo.syncRecentTrips(v.vin, force = false) }.getOrNull()
                }
                // null = 被节流跳过；空列表 = 同步失败或无新数据，都不需要重排列表
                if (!remote.isNullOrEmpty()) {
                    mergeFreshTrips()
                }
            } finally {
                tripSyncing = false
                tripLoading = false
            }
        }
    }

    /**
     * 触底加载更多：按游标取下一页。
     *
     * 幂等保护：正在加载或已无更多时直接返回。触底会连续触发多次
     * （LazyColumn 一帧内可能多次调用），没有这层保护会重复追加同一页。
     */
    fun loadMoreTrips() {
        val v = vehicle ?: return
        if (tripLoadingMore || !tripHasMore) return
        val cursor = tripCursor ?: return
        scope.launch {
            tripLoadingMore = true
            try {
                // 加载动画至少展示 [LOAD_MORE_MIN_MS]：
                // 本地 SQLite 分页通常 10ms 内返回，不留最短时长的话
                // 转圈会一闪而过，用户以为「什么都没发生」。
                // 与查询并行计时，不额外增加等待——真实耗时超过下限时不做多余延迟。
                val startedAt = System.currentTimeMillis()

                val page = withContext(Dispatchers.IO) {
                    // 累加固定用 5 天：比首屏小，追加时列表插入幅度更小
                    repo.loadLocalTripsPage(
                        v.vin,
                        beforeDay = cursor,
                        limit = LOAD_MORE_PAGE_DAYS,
                    )
                }

                val elapsed = System.currentTimeMillis() - startedAt
                if (elapsed < LOAD_MORE_MIN_MS) {
                    kotlinx.coroutines.delay(LOAD_MORE_MIN_MS - elapsed)
                }

                if (page.items.isNotEmpty()) {
                    // 去重：云端同步可能已把更早的记录写进本地，
                    // 与已展示的部分理论上不相交，但按 id 兜底更稳。
                    val seen = trips.mapNotNullTo(HashSet()) { it.id }
                    trips = trips + page.items.filter { it.id == null || it.id !in seen }
                    tripCursor = page.nextCursor
                    resolvePlaceNames(page.items)
                }
                tripHasMore = page.hasMore
            } finally {
                tripLoadingMore = false
            }
        }
    }

    /**
     * 保存预约充电计划。
     *
     * 语义提醒：服务端是**整条替换**，不是增量修改，所以这里必须传完整草稿。
     * 无论成败都重读一次：成功要以服务端读回值为准（它是唯一事实来源），
     * 失败也要让界面回到真实状态，而不是停在用户那份未生效的草稿上。
     */
    fun saveChargeSchedule() {
        val v = vehicle ?: return
        val draft = chargeDraft ?: return
        // 已在保存中就忽略重复点击：确认弹窗连点两下会下发两次整条替换
        if (chargeSaving) return
        scope.launch {
            chargeSaving = true
            try {
                val result = withContext(Dispatchers.IO) {
                    repo.saveChargeSchedule(v.vin, draft)
                }
                when (result) {
                    is ChargeSaveResult.Success -> recordCommand("预约充电", CommandRecordOutcome.Success)
                    is ChargeSaveResult.Pending -> recordCommand("预约充电", CommandRecordOutcome.Pending)
                    is ChargeSaveResult.Failed -> recordCommand("预约充电", CommandRecordOutcome.Failed, result.reason)
                    is ChargeSaveResult.Uncertain -> recordCommand("预约充电", CommandRecordOutcome.Uncertain, result.message)
                    is ChargeSaveResult.Mismatch -> recordCommand(
                        "预约充电",
                        CommandRecordOutcome.Uncertain,
                        "保存后读回不一致（预期 ${result.expected}，实际 ${result.actual}）",
                    )
                    // 本地校验未通过，没有发请求，不记入「近期指令」
                    is ChargeSaveResult.Rejected -> Unit
                }
                message = when (result) {
                    is ChargeSaveResult.Success ->
                        "已保存：${weekdaysLabel(draft.weekdays)} ${draft.startTime} → ${draft.endTime}"
                    is ChargeSaveResult.Pending ->
                        "已受理但回执超时，请稍后刷新确认"
                    is ChargeSaveResult.Failed ->
                        "保存失败：${result.reason}"
                    is ChargeSaveResult.Uncertain ->
                        "结果不确定（${result.message}），请刷新确认"
                    is ChargeSaveResult.Rejected ->
                        result.reason
                    is ChargeSaveResult.Mismatch ->
                        "保存后读回不一致（预期 ${result.expected}，实际 ${result.actual}）"
                }
                chargeSchedule = runCatching {
                    withContext(Dispatchers.IO) { repo.readChargeSchedule(v.vin) }
                }.getOrNull()
                // 读回成功就用服务端值重建草稿；读回失败则保留用户草稿，
                // 否则会凭空清空他刚填好的时段。
                chargeDraft = chargeSchedule?.normalizedForEditing() ?: chargeDraft
            } catch (e: Exception) {
                recordCommand("预约充电", CommandRecordOutcome.Uncertain, friendlyError(e))
                message = "保存失败：${friendlyError(e)}"
            } finally {
                chargeSaving = false
            }
        }
    }

    // ---- 需要控制密码的车控（寻车）----
    //
    // 这类动作点击后先弹密码框，而不是直接下发：服务端要用控制密码换一个
    // 会过期的远程控制 token。每次都重新输入——不缓存 token、不保存密码。
    //
    // [pendingCredentialAction] 非空表示「密码框正开着，等用户为这个动作输密码」。
    // 密码本身只存在于密码框内部，这里拿不到、也不该拿到。
    var pendingCredentialAction by remember { mutableStateOf<ControlAction?>(null) }
    var credentialBusy by remember { mutableStateOf(false) }

    /**
     * 密码框里点了「确认」：换 token 并下发那一条指令。
     *
     * [password] 用完即不可达（不存进任何状态），仓库层同样只把它用于换 token。
     * 失败不自动重试：密码错误的反复尝试可能触发服务端频率限制。
     */
    fun submitWithCredential(password: String) {
        val v = vehicle ?: return
        val action = pendingCredentialAction ?: return
        if (credentialBusy) return
        credentialBusy = true
        // 先关掉密码框：无论成败都不该让密码框带着「验证中」停在那里
        pendingCredentialAction = null
        scope.launch {
            try {
                val outcome = withContext(Dispatchers.IO) {
                    repo.submit(v.vin, action, password)
                }
                recordCommand(action.label, outcome.recordOutcome(), outcome.recordReason())
                message = when (outcome) {
                    is CommandOutcome.Success -> "${action.label}：执行成功"
                    is CommandOutcome.Pending -> "${action.label}：已受理，回执超时（结果未知，请勿重复操作）"
                    is CommandOutcome.Failed -> "${action.label}：失败 — ${friendlyControlFailure(outcome.code, outcome.reason)}"
                    is CommandOutcome.Uncertain -> "${action.label}：结果不确定（${outcome.message}），请稍后刷新确认"
                }
                if (outcome is CommandOutcome.Success) reloadSnapshotQuietly()
            } catch (e: Exception) {
                recordCommand(action.label, CommandRecordOutcome.Uncertain, friendlyError(e))
                message = "${action.label}：${friendlyError(e)}"
            } finally {
                credentialBusy = false
            }
        }
    }

    // 首次进入已登录状态时自动加载。
    //
    // ⚠️ 必须放在 LaunchedEffect 里：直接写在组合体内会在失败后（loading 复位、
    // vehicle 仍为 null）立刻再次触发，形成「请求→失败→再请求」的死循环，
    // 表现为登录页与骨架屏高频交替闪烁，且持续打服务端。
    // 现在每个会话只自动尝试一次，失败由错误页交给用户决定是否重试。
    LaunchedEffect(loggedIn) {
        if (loggedIn && vehicle == null && snapshot == null) loadVehicle()
    }

    // 车况一旦反映出空调已开，「待确认」标记就完成使命，清掉避免长期挂在那。
    // 依赖 snapshot 而非轮询：刷新链路本来就会更新 snapshot。
    LaunchedEffect(snapshot?.airOn) {
        if (snapshot?.airOn == true) airCommandedOn = false
    }

    // 车窗：车端回报出「具体档位」时，把已下发的意图值交还给真实状态。
    //
    // 为什么 Transition 不清：实测动作进行中会出现四窗不一致的中间态
    // （留缝那一轮 backLeft 先报 3、其余还是 1），那正是最需要意图值撑住
    // 界面的时刻——此时若清掉，按钮会先灭再亮，闪一下。
    // 为什么要 timeout：车辆离线或指令丢失时快照永远停在旧值，意图值必须
    // 自己过期，否则按钮会一直亮着车端并不在的档位（比不亮更误导）。
    LaunchedEffect(snapshot?.windowMode, pendingWindowMode) {
        val pending = pendingWindowMode ?: return@LaunchedEffect
        val reported = snapshot?.windowMode
        val base = pendingWindowBaseMode
        when {
            // 车端已到位：意图完成使命
            reported == pending -> {
                pendingWindowMode = null
                pendingWindowBaseMode = null
                pendingWindowSince = 0L
            }
            // 仍是下发时的旧档位：车端还没执行完/还没上报，继续等。
            // 这一支必须存在，否则受理后立刻刷新的那一轮快照就会把意图值清掉。
            reported == base -> Unit
            // 车端报出另一个具体档位（如同时在车机上被改了）：以车端为准
            reported != null &&
                reported != WindowMode.Transition &&
                reported != WindowMode.Unknown -> {
                pendingWindowMode = null
                pendingWindowBaseMode = null
                pendingWindowSince = 0L
            }
            // Transition / Unknown：动作进行中或数据不全，继续等，由超时兜底
        }
    }

    // 意图值超时回落。单独一个 Effect，按 1 秒粒度检查，不依赖快照变化——
    // 车辆离线时快照根本不会变，不能指望它来触发清理。
    LaunchedEffect(pendingWindowMode, pendingWindowSince) {
        if (pendingWindowMode == null) return@LaunchedEffect
        val started = pendingWindowSince
        while (true) {
            delay(PAGE_IDLE_RECHECK_MS)
           if (System.currentTimeMillis() - started >= WINDOW_PENDING_TIMEOUT_MS) {
                pendingWindowMode = null
                pendingWindowBaseMode = null
                pendingWindowSince = 0L
                return@LaunchedEffect
            }
        }
    }

    // 车锁意图值：车端回报与意图一致时交还给真实状态。
    // 回报仍等于旧值（与意图相反）说明车还没执行完，继续等；null（离线/字段缺失）
    // 同样继续等，由下方超时兜底。
    LaunchedEffect(snapshot?.doorLocked, pendingDoorLocked) {
        val pending = pendingDoorLocked ?: return@LaunchedEffect
        if (snapshot?.doorLocked == pending) {
            pendingDoorLocked = null
            pendingDoorSince = 0L
        }
    }

    // 车锁意图值超时回落，理由同车窗。
    LaunchedEffect(pendingDoorLocked, pendingDoorSince) {
        if (pendingDoorLocked == null) return@LaunchedEffect
        val started = pendingDoorSince
        while (true) {
            delay(PAGE_IDLE_RECHECK_MS)
            if (System.currentTimeMillis() - started >= WINDOW_PENDING_TIMEOUT_MS) {
                pendingDoorLocked = null
                pendingDoorSince = 0L
                return@LaunchedEffect
            }
        }
    }

    // 车端上报值 → 本地「最后已知温度」。
    //
    // 为什么必须有这一步：`airTemperature` 过去只在用户点 ± 时被写，车端值
    // 从不回写。于是关空调后界面只能退回到那个从没更新过的初值 24℃
    // （用户实测：车端 30℃ → 关空调 → 显示 24℃），关掉再开时下发的也是 24℃，
    // 反而把车端的 30℃ 改掉。回写之后这两处都自然正确。
    //
    // ⚠️ 不按 airOn 分叉：关机后 lAreaTemp 停在上次的设定值，那正是要留存的
    // 内容。按 airOn 分叉正是原 bug 的成因。
    // ⚠️ 车端值没变就不回写：否则「关机态下用户预调温度」会被下一轮轮询冲掉
    // （用户调到 29、车端仍报 30 → 立刻被冲回 30，操作像没反应）。
    // 完整规则见 [AirTemperature.shouldAdoptReported]。
    // ⚠️ key 里必须同时放 pending：开机时压上的意图值可能与车端当前值相同
    // （车端本来就 26、用户设 26 再开机），此时 snapshot 不变、effect 不会
    // 重跑，pending 就永远清不掉，之后车机上改温度 App 也不再跟随。
    // 把 pending 放进 key 后，这种「压上即已确认」的情况会立刻被清掉。
    LaunchedEffect(snapshot?.airTemperature, airPendingTemperature) {
        val reported = snapshot?.airTemperature
        // 车端回报出与本地意图一致的值 → 写入已落地，撤掉本地覆盖，
        // 重新回到「显示跟车端」。这样用户在车机上再改温度时 App 会跟随。
        if (reported != null && reported == airPendingTemperature) {
            airPendingTemperature = null
        }
        if (AirTemperature.shouldAdoptReported(reported, airPendingTemperature, airLastReportedTemperature)) {
            airTemperature = reported!!
        }
        // 记下「这次看到的车端值」作为下一轮的比对基准。
        // ⚠️ 只在有效值时更新：离线/哨兵造成的 null 不该清掉基准，
        // 否则车辆短暂失联后重新报回同一个值，会被当成「车端变了」而覆盖
        // 用户在离线期间预调的温度。
        if (reported != null) airLastReportedTemperature = reported
    }


    // ---- 车况自动同步（车锁/车窗/电量/充电/空调等统一入口） ----
    //
    // 间隔由 [pollIntervalMs] 按「当前最需要新鲜度的场景」决定，见文件头的档位说明。
    //
    // ⚠️ 必须包在 repeatOnLifecycle(STARTED) 里。
    // LaunchedEffect 在 Activity 进入后台后**不会**被取消——composition 还活着，
    // 只写 while(true) 会熄屏后继续打服务端。用户明确要求「后台不用刷」，
    // 因此用生命周期门控：退到后台即挂起循环，回到前台立刻重新同步一次。
    //
    // ⚠️⚠️ 这是本文件最容易踩的坑：**key 里只放身份类量**（生命周期、登录态、VIN）。
    //
    // 档位切换（空调页 → 快档、充电 → 中档）**不通过重启 effect 实现**，
    // 而是每轮在循环体里重新算一次间隔。原因：
    // 把 nav.route / airOn / charging / online 放进 key，每次跳变都会取消并重启
    // effect，本轮 `delay` 整段作废、重新计时；而 airOn / online 恰恰是车端会
    // 频繁跳变的量，用户在车内反复操作时 delay 永远走不完——表现为
    // 「设了间隔却完全不轮询」。这个坑在 63e6dd4 里踩过一次。
    //
    // 现在循环体每轮读一次最新状态，档位变化最迟在「本轮 delay 走完」时生效，
    // 不需要也不允许靠 key 重启来切换。
    val lifecycleOwner = LocalLifecycleOwner.current
    // 应用锁：切到后台立即上锁。用 ON_STOP 而不是 ON_PAUSE——系统生物识别弹窗、
    // 权限弹窗也会触发 onPause，ON_STOP 才代表 App 真正离开前台。
    // 验证进行中（例如从「我的」页开启应用锁时弹系统验证）不锁，避免自己锁自己。
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (lockEnabled && !lockAuthenticating) {
                        locked = true
                        lockError = null
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (lockEnabled && locked) {
                        lockUnavailable = appLock?.canAuthenticate() == false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // ⚠️ 必须 rememberUpdatedState：effect 的 key 不含网络状态（否则每次开关网
    // 都会重启循环、重置 delay）。直接捕获 Boolean 会让循环永远读到启动那一刻的旧值，
    // 表现为「网断了还在打接口 / 网好了却一直不发」。
    val networkAvailableState = rememberUpdatedState(rememberNetworkAvailable())

    // Android 平台 Key 变化后，已加载行程里还没解析出地名的点重新反查。
    // resolvePlaceNames 会跳过已有结果，只补缺失的起终点，不会重复请求。
    LaunchedEffect(tiandituAndroidKey) {
        if (tiandituAndroidKey.isNotBlank() && trips.isNotEmpty()) {
            resolvePlaceNames(trips)
        }
    }

    /**
     * 唤醒信号：让循环不必等满当前档位的 delay 就能重新判定。
     *
     * 为什么需要：档位切换不靠重启 effect（那会让 delay 饿死，见上文），
     * 但用户从爱车页（30s 档）切到空调页（10s 档）时，如果正卡在一个
     * 45 秒的离线档 delay 里，他要在空调页干等 45 秒才见到快节奏。
     *
     * 唤醒后**不立刻发请求**，只是重新算一次「按已过时间还差多久」——
     * 见循环里的 [lastPollAt]，这样快速切 Tab 不会变成刷接口。
     */
    LaunchedEffect(lifecycleOwner, loggedIn, vehicle?.vin) {
        if (!loggedIn || vehicle == null) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // 进入/回到前台后先补一次：数据可能已经过期很久
            if (silentRefresh()) consecutivePollFailures = 0
            var lastPollAt = System.currentTimeMillis()
            while (true) {
                val interval = pollIntervalMs(
                    route = nav.route,
                    recentlyActed = isRecentlyActed(),
                    airOn = snapshot?.airOn == true,
                    charging = snapshot?.charging == true,
                    offline = snapshot?.online == false,
                    consecutiveFailures = consecutivePollFailures,
                )
                // 这一页不需要车况：等一小段再回来看。
                // 用固定短周期而不是长周期，是为了让「切回空调页」尽快生效
                // （切页不改 effect 的 key，只能靠复查）。
                if (interval == null) {
                    withTimeoutOrNull(PAGE_IDLE_RECHECK_MS) { pollWakeUp.receive() }
                    continue
                }
                // 手机没网：不白打接口，短暂等待后重试。
                // 用 rememberUpdatedState 读最新值——网络恢复了不需要重建循环。
                if (!networkAvailableState.value) {
                    withTimeoutOrNull(NETWORK_RETRY_MS) { pollWakeUp.receive() }
                    continue
                }
                // 按「距离上次真正请求已经过了多久」算剩余等待，
                // 而不是无条件 delay(interval)：切页/操作后唤醒时，
                // 新档位可能已经等够了（如从 45s 档切到 10s 档且已过 20s），
                // 那就该立刻读，而不是再等一轮。
                val elapsed = System.currentTimeMillis() - lastPollAt
                val remaining = interval - elapsed
                if (remaining > 0) {
                    // 被唤醒（切页 / 用户操作）就重新判定档位，不在这里发请求
                    if (withTimeoutOrNull(remaining) { pollWakeUp.receive() } != null) continue
                }
                val ok = silentRefresh()
                lastPollAt = System.currentTimeMillis()
                consecutivePollFailures = if (ok) 0 else consecutivePollFailures + 1
            }
        }
    }

    // 切页后立刻唤醒循环重算档位；不改上面 effect 的 key，所以不会重启 delay。
    LaunchedEffect(nav.route) {
        pollWakeUp.trySend(Unit)
    }


    // ---- 空调双向同步：手机 → 车端 ----
    //
    // 防抖：连续点加减或切时长只在停手 600ms 后发**最后那组参数**。
    // 不防抖的话连点 5 下会向车端排队下发 5 条指令，既慢又可能触发限流。
    //
    // 只在下发时发送当前温度+时长这一整组参数：协议里 airControlType="1"
    // 就是「开」，参数是整组替换语义，单独发温度或时长也需要带上 airType。
    LaunchedEffect(airRequestSeq) {
        // 0 是初始值，代表用户还没改过任何参数
        if (airRequestSeq == 0) return@LaunchedEffect
        val v = vehicle ?: return@LaunchedEffect
        // 关机状态下不发：空调关着时改参数没有意义，等用户点开启
        if (snapshot?.airOn != true) return@LaunchedEffect
        // 温度可能没变（只改了时长）：此时以当前显示温度为准。
        val pendingTemp = airPendingTemperature
        val sendTemp = pendingTemp ?: airTemperature
        val sendMinutes = airDurationMinutes
        kotlinx.coroutines.delay(AIR_DEBOUNCE_MS)
        // 用户刚调了参数：进 5 秒档，等车端把新值回报上来
        markUserAction()
        busy = true
        try {
            val outcome = withContext(Dispatchers.IO) {
                repo.turnOnAir(v.vin, sendTemp, sendMinutes)
            }
            when (outcome) {
                is CommandOutcome.Success -> {
                    // 成功即刷新一次，让车端值尽快跟上。
                    // 这次编辑到此结束：清掉起点，下次点 ± 重新取。
                    airEditBaseline = null
                    airDurationBaseline = null
                    reloadSnapshotQuietly()
                }
                is CommandOutcome.Failed -> {
                    message = "调整失败：${friendlyControlFailure(outcome.code, outcome.reason)}"
                    // 车端**明确拒绝**了（最常见：车辆已启动 → 码 95/31）。
                    // 此时点 ± 时立刻写上的新值纯属一厢情愿：车端还是旧温度，
                    // 而挂着的 pending 会让 shouldAdoptReported 的第 2 条永远
                    // 不成立，之后在车机上改温度 App 也不再跟随。
                    // 所以两件事一起做：温度退回编辑起点、撤掉 pending。
                    //
                    // ⚠️ 只有「失败的就是当前唯一意图」才回滚。用户可能在请求
                    // 飞行途中又点了 +，那时新值对应的请求还在飞，回滚会把
                    // 它一起冲掉、界面自己往回跳。判定见
                    // [AirTemperature.shouldRollbackFailedEdit]。
                    if (pendingTemp != null && AirTemperature.shouldRollbackFailedEdit(
                            failedValue = pendingTemp,
                            currentIntent = airPendingTemperature,
                            baseline = airEditBaseline,
                        )
                    ) {
                        airEditBaseline?.let { airTemperature = it }
                        airPendingTemperature = null
                    }
                    // 时长同理：只有失败的仍是当前选择才退回起点，避免冲掉
                    // 飞行途中刚改的新值（新值会由下一轮 Effect 下发）。
                    if (airDurationBaseline != null && sendMinutes == airDurationMinutes) {
                        airDurationMinutes = airDurationBaseline?.minutes
                    }
                    airEditBaseline = null
                    airDurationBaseline = null
                }
                is CommandOutcome.Pending ->
                    // 结果未知：**不回滚**。车端可能已经执行了，退回旧值等于
                    // 谎称「没生效」，反而把真执行了的结果藏起来。
                    message = "已受理，回执超时（结果未知，请勿重复操作）"
                is CommandOutcome.Uncertain ->
                    // 同上：网络结果不确定，不做任何本地回退。
                    message = "结果不确定（${outcome.message}），请稍后刷新确认"
            }
        } catch (e: CancellationException) {
            // ⚠️ 必须原样抛出：这个 Effect 被取消的唯一原因是用户又点了一次
            // ± 或切了时长（airRequestSeq 变了），新值会由下一轮 Effect 下发。
            // 若在这里吞掉并当失败处理，会同时弹一条假的「调整失败」、
            // 清掉新值的 pending，甚至把温度回滚到起点——界面自己往回跳。
            throw e
        } catch (e: Exception) {
            message = "调整失败：${friendlyError(e)}"
            // 抛异常（断网/超时）意味着**不确定**车端有没有收到：请求可能
            // 已经到达、只是回执没回来。所以不回滚温度（同 Uncertain 的口径），
            // 只撤掉 pending，避免它长期压住车端值——撤掉后下一轮轮询就会
            // 把车端真实值同步回来，车端没执行时看到的自然还是旧温度。
            airPendingTemperature = null
            airEditBaseline = null
            airDurationBaseline = null
        } finally {
            // 待确认温度不在此清：它要等车端回报出同样的值才清，
            // 否则下发完立刻回到车端旧值，看起来像「按了又弹回去」。
            busy = false
        }
    }

    // 系统返回：二级页回上级；任意一级页面（爱车 / 空调 / 我的）不跳转，
    // 第一次返回弹提示，BACK_TO_EXIT_WINDOW_MS 内再次返回才退出应用。
    //
    // 回调常驻注册（enabled 恒为 true）：Android 16+ 默认启用预测性返回，
    // 系统在返回手势开始时就要知道应用是否处理返回。若按 isSecondary 动态
    // 启用/禁用回调，刚进入二级页立刻返回时可能还没完成注册，系统会直接
    // 把这次返回当成未处理并退出应用。
    val hostActivity = remember(context) { context.findActivity() }
    // 上一次在一级页面按返回的时刻（elapsedRealtime：单调时钟，不受改系统时间影响）。
    // 0 表示没有待确认的退出。
    var lastBackAt by remember { mutableLongStateOf(0L) }
    // 页面一变就作废「待确认」：在空调页按了返回，随即切到爱车页再按，
    // 不应被算作「第二次」而直接退出。
    LaunchedEffect(nav) { lastBackAt = 0L }
    BackHandler(enabled = true) {
        val next = nav.systemBack()
        if (next != null) {
            nav = next
        } else if (lastBackAt != 0L &&
            SystemClock.elapsedRealtime() - lastBackAt < BACK_TO_EXIT_WINDOW_MS
        ) {
            hostActivity?.finish()
        } else {
            lastBackAt = SystemClock.elapsedRealtime()
            message = BACK_TO_EXIT_HINT
        }
    }

    // 边到边（edge-to-edge）模式：不用 Scaffold。
    //
    // Scaffold 会自动把状态栏/导航栏高度加到 content padding 上，那会让
    // 底部玻璃被顶到手势条上方、铺不满屏幕。这里改为自己做 insets 分发：
    // - 状态栏：只给内容加顶部留白（见下方 statusBarsPadding）
    // - 导航栏：背景铺满到最下沿，图标与文字由 BottomNav 自己让出高度
    Box(Modifier.fillMaxSize()) {
        if (loggedIn && vehicle != null && snapshot != null) {
            // ---------- 已登录：Tab + 二级页 ----------
            //
            // 玻璃需要两个**互相独立**的采样源，不能共用一个：
            // - backdropState：只捕获最底层的环境渐变（PageBackdrop），供内容卡片折射
            // - contentState ：捕获整个内容区（含卡片），供底部导航与 Toast 折射
            //
            // 若卡片直接采样 contentState，卡片自己也在被捕获的图层里，
            // 会形成「采样自己」的递归，表现为边缘闪烁与伪影。
            val backdropState = rememberHazeState()
            val contentState = rememberHazeState()

            // 三个 Tab 用同一个横向 Pager 承载。nav 仍是导航语义的唯一来源：
            // - 手指滑动：停稳后才把 nav 切到目标 Tab 的根页（见下方 settledPage）；
            // - 底部导航：点击时只驱动 Pager 动画，同样等停稳后再更新 nav，
            //   这样滑出中的二级页不会在半路突然变成根页。
            val pagerState = rememberPagerState(
                initialPage = nav.tab.ordinal,
                pageCount = { Tab.entries.size },
            )
            val pagerTargetTab = Tab.entries.getOrElse(pagerState.targetPage) { nav.tab }

            // 外部（如未来代码直接 selectTab）改变 nav.tab 时，让 Pager 跟过去。
            LaunchedEffect(nav.tab) {
                val targetPage = nav.tab.ordinal
                if (pagerState.settledPage != targetPage) {
                    pagerState.animateScrollToPage(targetPage)
                }
            }

            // 手指滑动或 Pager 动画停稳后，才把 nav 更新为目标 Tab 的根页。
            // 不在拖动过程中更新：否则滑出中的二级页会在半路突然变成根页。
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.settledPage }.collect { page ->
                    val target = Tab.entries.getOrNull(page) ?: return@collect
                    if (nav.tab != target) {
                        nav = nav.selectTab(target)
                    }
                }
            }

            // 进入行程二级页 / 我的 Tab 时按需加载。
            // 行程已不再是底部 Tab，改为按 route 触发；仍在进入瞬间开始取数，
            // 避免先闪一帧「暂无行程记录」。
            LaunchedEffect(nav.route, pagerTargetTab, tripEnabled) {
                if (nav.route == Route.CommandHistory) {
                    loadHistoryPage(reset = true)
                }
                if (tripEnabled &&
                    (nav.route == Route.Trip || nav.route is Route.TripTrack) &&
                    tripSettings == null &&
                    !tripLoading
                ) {
                    loadTripData()
                }
                if (pagerTargetTab == Tab.PROFILE) {
                    val v = vehicle
                    if (v != null) {
                        cacheStats = withContext(Dispatchers.IO) {
                            repo.tripCacheStats(v.vin)
                        }
                    }
                }
            }

            // 内容卡片通过 CompositionLocal 读取环境底采样源：
            // 避免把 HazeState 一层层塞进 7 个页面的签名。
            // 毛玻璃特效关闭时传 null，卡片自动退回纯白 + 描边。
            CompositionLocalProvider(
                LocalCardHazeState provides if (glassEnabled) backdropState else null,
            ) {
            Box(Modifier.fillMaxSize().background(QQ3Colors.Canvas)) {
              // 环境底：给玻璃提供可折射的内容；毛玻璃开启时加浓，让云母效果看得出来
              PageBackdrop(hazeState = backdropState, vivid = glassEnabled)

              Column(
                  Modifier
                      .fillMaxSize()
                      // 只躲状态栏；底部留给导航栏自己占位（见下方 BottomNav）
                      .statusBarsPadding(),
              ) {
                // 内容区：weight(1f) 把剩余高度全吃掉，**止于导航栏上方**。
                //
                // 这里刻意不用「内容铺满 + 导航栏覆盖」的做法：
                // 那种做法虽然能让滚动内容从玻璃下方穿过（折射更好看），
                // 但代价是最后一行内容会被导航栏盖住、或者透过玻璃若隐若现，
                // 读数时干扰很大。车况数字的可读性优先于玻璃观感。
                Box(
                    Modifier
                        .weight(1f)
                        // 内容区仍挂 hazeSource：Toast 浮在内容上方，需要采样它。
                        .hazeSource(contentState),
                ) {
                    // 页面状态容器：记住每个页面离开时的滚动位置等可保存状态。
                    //
                    // 页面用 `when (route)` 直接切换，进二级页时根页会整体离开组合树，
                    // 没有它的话 rememberScrollState / rememberLazyListState 会随之销毁，
                    // 返回时页面又从顶部开始。
                    //
                    // ⚠️ 必须创建在 HorizontalPager **外面**：Pager 滑出屏幕的页会被销毁，
                    // 若 holder 建在页内会跟着一起没了；建在这里它和 Pager 同生命周期。
                    val pageStateHolder = rememberSaveableStateHolder()

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        key = { Tab.entries[it].name },
                    ) { page ->
                        val pageTab = Tab.entries[page]
                        // 只有二级页所属的 Tab 才渲染二级页；其它页永远渲染根页。
                        // 这样滑动过程中滑出中的二级页保持原样，目标页是根页。
                        val route = if (pageTab == nav.route.ownerTab) nav.route else pageTab.rootRoute

                        // 按路由存取状态：离开的页面在这里留下滚动位置，回来时原样恢复。
                        pageStateHolder.SaveableStateProvider(key = route.stateKey) {
                        when (route) {
                        Route.Home -> HomePage(
                            vehicle = vehicle!!,
                            snapshot = snapshot!!,
                            refreshing = snapshotRefreshing,
                            busy = busy,
                            address = vehicleAddress,
                            addressLoading = vehicleAddressLoading,
                            airTemperature = AirTemperature.display(
                                pending = airPendingTemperature,
                                lastKnown = airTemperature,
                            ),
                            airOn = snapshot!!.airOn,
                            justCommandedAirOn = airCommandedOn,
                            pendingDoorLocked = pendingDoorLocked,
                            pendingWindowMode = pendingWindowMode,
                            onRefresh = { refresh() },
                            onRequestAction = { requestAction(it) },
                            onFindCar = { pendingCredentialAction = ControlAction.FIND_CAR },
                            onOpenClimate = { nav = nav.selectTab(Tab.CLIMATE) },
                            onOpenCharging = { nav = nav.push(Route.Charging) },
                            onOpenLocation = { nav = nav.push(Route.Location) },
                            onOpenTrip = { nav = nav.push(Route.Trip) },
                        )

                        Route.Climate -> ClimatePage(
                            snapshot = snapshot!!,
                            airOn = snapshot!!.airOn,
                            temperature = airTemperature,
                            temperatureRange = AirTemperature.LO..AirTemperature.HI,
                            durationMinutes = airDurationMinutes,
                            busy = busy,
                            refreshing = snapshotRefreshing,
                            dataAgeMinutes = snapshot!!.minutesSinceUpdate(System.currentTimeMillis()),
                            justCommandedOn = airCommandedOn,
                            pendingTemperature = airPendingTemperature,
                            onRefresh = { refresh() },
                            onTemperatureChange = {
                                // 记下本轮编辑的起点（只在还没有起点时写）：
                                // 下发被拒时要退回这个值，而不是停在那个
                                // 车端根本没接受的新温度上。
                                if (airEditBaseline == null) airEditBaseline = airTemperature
                                airTemperature = it
                                // 只有空调开着才产生「待确认下发」：关机时改温度只是
                                // 预调，不会立刻下发（见下方的防抖 Effect）。
                                if (snapshot?.airOn == true) {
                                    airPendingTemperature = it
                                    airRequestSeq++
                                }
                            },
                            onDurationChange = { next ->
                                if (next != airDurationMinutes) {
                                    val running = snapshot?.airOn == true
                                    // 只有运行中改时长才需要记录起点用于失败回退；
                                    // 关机时只是预选，不会立刻下发。
                                    if (running && airDurationBaseline == null) {
                                        airDurationBaseline =
                                            AirDurationBaseline(airDurationMinutes)
                                    }
                                    airDurationMinutes = next
                                    // 运行中改时长要重新下发（带当前温度，重置倒计时）；
                                    // 关机时等用户点「开启空调」再随整组参数发送。
                                    if (running) airRequestSeq++
                                }
                            },
                            onToggle = {
                                if (snapshot?.airOn == true) {
                                    runAction(ControlAction.AIR_OFF)
                                } else {
                                    val temp = airTemperature
                                    val duration = airDurationMinutes
                                    val v = vehicle ?: return@ClimatePage
                                    // 立刻把「要下发的温度」压到显示层：车端执行完并回报
                                    // 之前，快照里的 lAreaTemp 还是旧值。
                                    airPendingTemperature = temp
                                    scope.launch {
                                        busy = true
                                        try {
                                            val outcome = withContext(Dispatchers.IO) {
                                                repo.turnOnAir(v.vin, temp, duration)
                                            }
                                            recordCommand("空调 $temp℃", outcome.recordOutcome(), outcome.recordReason())
                                            message = when (outcome) {
                                                is CommandOutcome.Success ->
                                                    "空调已开启：$temp℃ · ${AirDuration.label(duration)}"
                                                is CommandOutcome.Pending -> "已受理，回执超时（结果未知，请勿重复操作）"
                                                is CommandOutcome.Failed -> "开启失败：${friendlyControlFailure(outcome.code, outcome.reason)}"
                                                is CommandOutcome.Uncertain -> "结果不确定（${outcome.message}），请稍后刷新确认"
                                            }
                                            // 受理即标记：Pending 时结果未知，同样不该断言「已关闭」
                                            if (outcome is CommandOutcome.Success || outcome is CommandOutcome.Pending) {
                                                airCommandedOn = true
                                            } else {
                                                // 没被受理：撤掉刚压上去的意图值
                                                airPendingTemperature = null
                                            }
                                            if (outcome is CommandOutcome.Success) {
                                                reloadSnapshotQuietly()
                                            }
                                        } catch (e: Exception) {
                                            recordCommand("空调 $temp℃", CommandRecordOutcome.Uncertain, friendlyError(e))
                                            message = "开启失败：${friendlyError(e)}"
                                            // 抛异常同样没被受理，撤掉意图值
                                            airPendingTemperature = null
                                        } finally {
                                            busy = false
                                        }
                                    }
                                }
                            },
                        )

                        Route.Charging -> ChargingPage(
                            snapshot = snapshot!!,
                            refreshing = snapshotRefreshing,
                            onRefresh = { refresh(withChargeSchedule = true) },
                            onBack = { nav = nav.back() },
                            chargeDraft = chargeDraft,
                            // 「改过没」由草稿与车端计划比出来，不额外存 flag；
                            // 比较对象取归一后的服务端计划，避免一进页面就出现「保存」。
                            chargeDraftDirty = chargeDraft != null &&
                                !chargeDraft!!.sameEditableFieldsAs(
                                    chargeSchedule?.normalizedForEditing()
                                ),
                            chargeSaving = chargeSaving,
                            onChargeDraftChange = { chargeDraft = it },
                            onSaveChargeSchedule = { saveChargeSchedule() },
                        )

                        Route.Location -> LocationPage(
                            snapshot = snapshot!!,
                            address = vehicleAddress,
                            addressLoading = vehicleAddressLoading,
                            tiandituWebKey = tiandituWebKey,
                            refreshing = snapshotRefreshing,
                            busy = busy,
                            onRefresh = { refresh() },
                            onBack = { nav = nav.back() },
                            onNavigateToCar = { openCarNavigation() },
                            onFindCar = { pendingCredentialAction = ControlAction.FIND_CAR },
                            onOpenMapSettings = { nav = nav.selectTab(Tab.PROFILE) },
                        )

                        Route.Profile -> ProfilePage(
                            vehicle = vehicle,
                            snapshot = snapshot,
                            refreshing = snapshotRefreshing,
                            onRefresh = { refresh() },
                            recentCommands = commandHistory,
                            recentCommandsCount = commandHistoryCount,
                            nowMillis = System.currentTimeMillis(),
                            onOpenHistory = { nav = nav.push(Route.CommandHistory) },
                            onClearHistory = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { commandHistoryStore.clear() }
                                    commandHistory = emptyList()
                                    commandHistoryCount = 0
                                    historyItems = emptyList()
                                    historyHasMore = false
                                    historyRefreshing = false
                                    historyCursor = null
                                    message = "近期指令已清除"
                                }
                            },
                            cacheStats = cacheStats,
                            appVersion = appVersion,
                            isDebugBuild = isDebugBuild,
                            updateChecking = updateChecking,
                            onCheckUpdate = {
                                if (!updateChecking) {
                                    updateChecking = true
                                    scope.launch {
                                        try {
                                            val release = withContext(Dispatchers.IO) { fetchLatestRelease() }
                                            if (release == null) {
                                                message = "暂无可用的 GitHub Release"
                                            } else if (
                                                compareVersions(release.version, appVersion ?: "0") <= 0
                                            ) {
                                                message = "已是最新版本"
                                            } else if (release.apkUrl == null) {
                                                updateDialog = UpdateDialogState(
                                                    title = "发现新版本 v${release.version}",
                                                    message = "该版本未提供 APK 附件，请前往 GitHub 查看",
                                                    primaryLabel = "打开 GitHub",
                                                    onPrimary = {
                                                        updateDialog = null
                                                        openExternalUrl(context, release.releaseUrl)
                                                    },
                                                    secondaryLabel = "取消",
                                                    onSecondary = { updateDialog = null },
                                                )
                                            } else {
                                                updateDialog = UpdateDialogState(
                                                    title = "发现新版本 v${release.version}",
                                                    message = listOfNotNull(
                                                        release.notes
                                                            .takeIf { it.isNotBlank() }
                                                            ?.take(300),
                                                        "是否下载并安装？",
                                                    ).joinToString("\n\n"),
                                                    primaryLabel = "下载更新",
                                                    onPrimary = {
                                                        updateDialog = UpdateDialogState(
                                                            title = "正在下载 v${release.version}",
                                                            message = "准备下载…",
                                                            dismissible = false,
                                                        )
                                                        scope.launch {
                                                            try {
                                                                val file = withContext(Dispatchers.IO) {
                                                                    downloadUpdateApk(
                                                                        context,
                                                                        release.apkUrl,
                                                                        release.version,
                                                                    ) { percent ->
                                                                        updateDialog = UpdateDialogState(
                                                                            title = "正在下载 v${release.version}",
                                                                            message = if (percent < 0) {
                                                                                "正在下载…"
                                                                            } else {
                                                                                "已下载 $percent%"
                                                                            },
                                                                            dismissible = false,
                                                                        )
                                                                    }
                                                                }
                                                                updateDialog = UpdateDialogState(
                                                                    title = "下载完成",
                                                                    message = "v${release.version} 已下载，是否立即安装？",
                                                                    primaryLabel = "安装",
                                                                    onPrimary = {
                                                                        if (installApk(context, file)) {
                                                                            updateDialog = null
                                                                        } else {
                                                                            message = "请允许安装未知应用后重试"
                                                                        }
                                                                    },
                                                                    secondaryLabel = "取消",
                                                                    onSecondary = { updateDialog = null },
                                                                )
                                                            } catch (e: CancellationException) {
                                                                throw e
                                                            } catch (e: Exception) {
                                                                updateDialog = null
                                                                message = "下载失败：${friendlyError(e)}"
                                                            }
                                                        }
                                                    },
                                                    secondaryLabel = "取消",
                                                    onSecondary = { updateDialog = null },
                                                )
                                            }
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            message = "检查更新失败：${friendlyError(e)}"
                                        } finally {
                                            updateChecking = false
                                        }
                                    }
                                }
                            },
                            tiandituWebKey = tiandituWebKey,
                            tiandituAndroidKey = tiandituAndroidKey,
                            tiandituKeyValidating = mapKeyValidating,
                            tiandituKeyError = mapKeyError,
                            tiandituKeySaveVersion = mapKeySaveVersion,
                            onTiandituKeyErrorClear = { mapKeyError = null },
                            onTiandituKeysSave = { webKey, androidKey ->
                                if (!mapKeyValidating) {
                                    mapKeyValidating = true
                                    mapKeyError = null
                                    scope.launch {
                                        val error = withContext(Dispatchers.IO) {
                                            validateTiandituKeys(webKey, androidKey)
                                        }
                                        mapKeyValidating = false
                                        if (error != null) {
                                            mapKeyError = error
                                        } else {
                                            val savedWeb = webKey.trim()
                                            val savedAndroid = androidKey.trim()
                                            tiandituKeySettings.save(savedWeb, savedAndroid)
                                            tiandituWebKey = savedWeb
                                            tiandituAndroidKey = savedAndroid
                                            mapKeyError = null
                                            mapKeySaveVersion += 1
                                            message = "地图密钥已验证并保存"
                                        }
                                    }
                                }
                            },
                            onTiandituKeysClear = {
                                tiandituKeySettings.clear()
                                tiandituWebKey = ""
                                tiandituAndroidKey = ""
                                message = "地图密钥已清除"
                            },
                            appLockEnabled = lockEnabled,
                            appLockBusy = lockAuthenticating,
                            onAppLockChange = { setAppLockEnabled(it) },
                            wearRemoteEnabled = wearRemoteEnabled,
                            wearPasswordSaved = wearPasswordSaved,
                            onWearRemoteChange = { setWearRemoteEnabled(it) },
                            glassEnabled = glassEnabled,
                            onGlassEnabledChange = {
                                glassSettings.enabled = it
                                glassEnabled = it
                            },
                            onWearPasswordSave = { saveWearPassword(it) },
                            onWearPasswordClear = { clearWearPassword() },
                            wearNotificationTitle = wearNotificationTitle,
                            wearNotificationText = wearNotificationText,
                            onWearNotificationCopySave = { title, text ->
                                saveWearNotificationCopy(title, text)
                            },
                            onClearCache = {
                                val v = vehicle
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        repo.clearTripCache()
                                    }
                                    // 内存态一并清掉，避免界面仍显示已删除的行程
                                    trips = emptyList()
                                    // 游标与 hasMore 必须一起重置：留着旧游标
                                    // 会让下一次触底加载跳到「已删除范围」里去翻
                                    tripCursor = null
                                    tripHasMore = false
                                    placeNames = emptyMap()
                                    tripSettings = null
                                    cacheStats = withContext(Dispatchers.IO) {
                                        v?.let { repo.tripCacheStats(it.vin) }
                                    }
                                    message = "本地缓存已清除"
                                }
                            },
                            logSummary = diagLogSummary,
                            onExportLog = {
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        DiagLog.exportFile(
                                            listOf(
                                                "QQ3 诊断日志",
                                                "导出时间: ${
                                                    SimpleDateFormat(
                                                        "yyyy-MM-dd HH:mm:ss",
                                                        Locale.US,
                                                    ).format(Date())
                                                }",
                                                "应用版本: ${appVersion ?: "—"} " +
                                                    "(${if (isDebugBuild) "debug" else "正式版"})",
                                                "设备: ${Build.MANUFACTURER} ${Build.MODEL}" +
                                                    " · Android ${Build.VERSION.RELEASE}",
                                            ),
                                        )
                                    }
                                    diagLogSummary = DiagLog.summary()
                                    message = when {
                                        file == null -> "暂无日志可导出"
                                        shareLogFile(context, file) -> "请选择日志分享方式"
                                        else -> "导出日志失败"
                                    }
                                }
                            },
                            onClearLog = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { DiagLog.clear() }
                                    diagLogSummary = DiagLog.summary()
                                    message = "诊断日志已清除"
                                }
                            },
                            onLogout = {
                                DiagLog.info("App", "退出登录")
                                repo.clearSession()
                                disableWearRemoteOnLogout()
                                clearLocalState()
                            },
                        )

                        Route.CommandHistory -> CommandHistoryPage(
                            commands = historyItems,
                            totalCount = commandHistoryCount,
                            loading = historyLoading,
                            loadingMore = historyLoadingMore,
                            hasMore = historyHasMore,
                            refreshing = historyRefreshing,
                            nowMillis = System.currentTimeMillis(),
                            onBack = { nav = nav.back() },
                            onRefresh = {
                                if (!historyRefreshing) {
                                    scope.launch {
                                        historyRefreshing = true
                                        val startedAt = System.currentTimeMillis()
                                        try {
                                            loadHistoryPage(reset = true)
                                        } finally {
                                            // 刷新很快完成时也保留一段可见的过渡，
                                            // 不让指示器一闪而过。
                                            val elapsed = System.currentTimeMillis() - startedAt
                                            if (elapsed < PULL_REFRESH_MIN_MS) {
                                                delay(PULL_REFRESH_MIN_MS - elapsed)
                                            }
                                            historyRefreshing = false
                                        }
                                    }
                                }
                            },
                            onLoadMore = {
                                scope.launch { loadHistoryPage(reset = false) }
                            },
                        )

                        Route.Trip -> if (!tripEnabled) {
                            TripDisabledPage(
                                onOpenMapSettings = {
                                    nav = nav.selectTab(Tab.PROFILE)
                                    scope.launch {
                                        pagerState.animateScrollToPage(Tab.PROFILE.ordinal)
                                    }
                                },
                            )
                        } else TripPage(
                            settings = tripSettings,
                            trips = trips,
                            placeNames = placeNames,
                            loading = tripLoading,
                            loadingMore = tripLoadingMore,
                            hasMore = tripHasMore,
                            syncing = tripSyncing,
                            refreshing = tripRefreshing,
                            onRefresh = {
                                val v = vehicle ?: return@TripPage
                                if (tripSyncing) return@TripPage
                                scope.launch {
                                    tripRefreshing = true
                                    val startedAt = System.currentTimeMillis()
                                    tripSyncing = true
                                    try {
                                        tripSettings = runCatching {
                                            withContext(Dispatchers.IO) { repo.readTripSettings(v.vin) }
                                        }.getOrNull() ?: tripSettings
                                        // 手动刷新绕过节流——用户点它就是因为怀疑数据旧了
                                        withContext(Dispatchers.IO) {
                                            runCatching { repo.syncRecentTrips(v.vin, force = true) }
                                        }
                                        // 刷新后回到第一页重新取：手动刷新的语义是「给我最新的」
                                        val page = withContext(Dispatchers.IO) {
                                            repo.loadLocalTripsPage(v.vin, beforeDay = null)
                                        }
                                        trips = page.items
                                        tripCursor = page.nextCursor
                                        tripHasMore = page.hasMore
                                        resolvePlaceNames(page.items)
                                    } catch (e: Exception) {
                                        message = "读取行程失败：${friendlyError(e)}"
                                    } finally {
                                        // 刷新很快完成时也保留一段可见的过渡，
                                        // 不让指示器一闪而过。
                                        val elapsed = System.currentTimeMillis() - startedAt
                                        if (elapsed < PULL_REFRESH_MIN_MS) {
                                            delay(PULL_REFRESH_MIN_MS - elapsed)
                                        }
                                        tripSyncing = false
                                        tripRefreshing = false
                                    }
                                }
                            },
                            onLoadMore = { loadMoreTrips() },
                            onOpenTrip = { entry ->
                                val id = entry.id
                                if (id != null) nav = nav.push(Route.TripTrack(id))
                            },
                        )

                        is Route.TripTrack -> {
                            // 三级页：从已加载的列表里找对应行程，找不到就退回列表
                            val entry = trips.firstOrNull { it.id == route.id }
                            if (!tripEnabled) {
                                TripDisabledPage(
                                    onOpenMapSettings = {
                                        nav = nav.selectTab(Tab.PROFILE)
                                        scope.launch {
                                            pagerState.animateScrollToPage(Tab.PROFILE.ordinal)
                                        }
                                    },
                                )
                            } else if (entry == null) {
                                LaunchedEffect(route.id) { nav = Route.Trip.let { nav.copy(route = it) } }
                            } else {
                                TripDetailPage(
                                    trip = entry,
                                    startName = placeNames["${entry.id}:start"],
                                    endName = placeNames["${entry.id}:end"],
                                    tiandituWebKey = tiandituWebKey,
                                    showBack = false,
                                    onBack = { nav = nav.back() },
                                )
                            }
                        }
                        }

                    }
                    }
                }

                // 底部导航：作为 Column 的**同级子项**排在内容下方，占自己的高度。
                //
                // 这样内容区在它上方就结束了，不存在「盖住内容」或「透出内容」的问题。
                //
                // 显隐用 showsBottomNav 而不是 !isSecondary：行程轨迹页要求
                // 「显示导航」但「返回仍回列表」，两者诉求相反，必须分开判断。
                //
                // 采样源传 backdropState（环境底）而非 contentState：
                // 内容已经止于栏体上方，栏体背后只剩环境渐变，采样内容区会是空的。
                if (nav.showsBottomNav) {
                    BottomNav(
                        // 高亮跟随 Pager 的目标页：点击底部导航时能立刻亮起，
                        // 手指拖动时也会在越过阈值后跟着目标页走。
                        current = pagerTargetTab,
                        onSelect = { target ->
                            // 再点当前 Tab（例如在行程/充电二级页点「爱车」）：
                            // 立即回到根页；其它 Tab 等 Pager 停稳后再由
                            // settledPage 统一更新 nav，避免滑出中的二级页闪变。
                            if (target == nav.tab) {
                                nav = nav.selectTab(target)
                            }
                            scope.launch {
                                pagerState.animateScrollToPage(target.ordinal)
                            }
                        },
                        hazeState = backdropState,
                    )
                }
              }

              // 浮动提示：叠加在内容上方，不占据布局空间
              //
              // ⚠️ 必须带 statusBarsPadding：这个 Box 是 fillMaxSize() 的，
              // 没躲状态栏；Toast 用 TopCenter 对齐就会贴到屏幕顶端，
              // 被状态栏（时间/电量那一行）盖住——2026-12-10 实测：
              // 空调下发失败的提示弹出来但用户看不见，等于没提示。
               Toast(
                   text = message,
                   kind = message?.let { inferToastKind(it) } ?: ToastKind.Info,
                   hazeState = contentState,
                   modifier = Modifier
                       .align(Alignment.TopCenter)
                       .statusBarsPadding()
                       .padding(top = QQ3Spacing.md),
               )
               updateDialog?.let { dialog ->
                   AlertDialog(
                       onDismissRequest = { if (dialog.dismissible) updateDialog = null },
                       title = { Text(dialog.title) },
                       text = { Text(dialog.message) },
                       confirmButton = {
                           dialog.primaryLabel?.let { label ->
                               TextButton(onClick = { dialog.onPrimary?.invoke() }) {
                                   Text(label)
                               }
                           }
                       },
                       dismissButton = {
                           dialog.secondaryLabel?.let { label ->
                               TextButton(onClick = {
                                   dialog.onSecondary?.invoke() ?: run { updateDialog = null }
                               }) {
                                   Text(label)
                               }
                           }
                       },
                   )
                }
                // 车锁/车窗二次确认：爱车首页等入口共用 App 层这一个弹窗。
                pendingConfirmAction?.let { action ->
                    ControlConfirmDialog(
                        action = action,
                        onConfirm = {
                            pendingConfirmAction = null
                            runAction(action)
                        },
                        onDismiss = { pendingConfirmAction = null },
                    )
                }
                // 控制密码框：寻车 / 充电启停被点击后弹出。模态，挂在内容层之上。
                pendingCredentialAction?.let { action ->
                   ControlPasswordDialog(
                       title = action.label,
                       warning = credentialWarning(action),
                       busy = credentialBusy,
                       onSubmit = { submitWithCredential(it) },
                       onDismiss = { if (!credentialBusy) pendingCredentialAction = null },
                   )
               }
            }
            }
        } else if (loggedIn && loading) {
            // ---------- 骨架屏：与真实布局同构，减少加载完成时的跳动 ----------
            Box(Modifier.fillMaxSize().safeDrawingPadding().background(QQ3Colors.Canvas)) {
                HomeSkeleton()
            }
        } else if (loggedIn && loadError != null) {
            // ---------- 已登录但加载失败：静态错误页，等用户决定 ----------
            // 这里绝不能自动重试：被顶下线或服务端持续报错时会变成请求风暴。
            LoadErrorView(
                reason = loadError!!,
                preferRelogin = loadErrorNeedsLogin,
                modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                onRetry = { loadVehicle() },
                onLogout = {
                    repo.clearSession()
                    disableWearRemoteOnLogout()
                    clearLocalState()
                },
            )
        } else {
            // ---------- 登录 ----------
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("奇瑞 QQ3 EV", fontSize = QQ3Type.PageTitle, color = QQ3Colors.Ink)
                Spacer(Modifier.height(4.dp))

                // 被顶下线/登录过期的原因常驻在这里，直到用户重新发起登录
                loginNotice?.let {
                    Text(it, fontSize = QQ3Type.Value, color = QQ3Colors.Danger)
                }

                LoginSection(
                    smsSent = step == LoginStep.SMS_CODE,
                    phone = phone,
                    smsCode = smsCode,
                    loading = loading,
                    onPhoneChange = { phone = it },
                    onSmsCodeChange = { smsCode = it },
                    // 点「获取验证码」：校验手机号后开弹窗并自动取图
                    onRequestCaptcha = {
                        if (phone.length != 11) {
                            message = "请输入 11 位手机号"
                        } else {
                            showCaptchaDialog = true
                            fetchCaptcha()
                        }
                    },
                    onLogin = {
                        scope.launch {
                            loading = true
                            message = null
                            try {
                                withContext(Dispatchers.IO) { repo.loginWithSms(phone, smsCode) }
                                // 不在这里手动 loadVehicle：loggedIn 置 true 后
                                // LaunchedEffect(loggedIn) 会自动触发一次，避免重复请求
                                loginNotice = null
                                loggedIn = true
                            } catch (e: Exception) {
                                message = "登录失败：${friendlyError(e)}"
                            } finally {
                                loading = false
                            }
                        }
                    },
                )

                message?.let {
                    Text(it, fontSize = QQ3Type.Value, color = MaterialTheme.colorScheme.primary)
                }

            }

            // ---------- 图片验证码弹窗 ----------
            // 确认按钮 = 提交图片答案并发短信；发送成功才关弹窗，
            // 失败（图错/过期）留在弹窗里换一张重填，不发短信不重试。
            if (showCaptchaDialog) {
                CaptchaDialog(
                    imageData = imageData,
                    imageAnswer = imageAnswer,
                    loading = loading,
                    error = captchaDialogError,
                    onAnswerChange = { imageAnswer = it },
                    onRefresh = { fetchCaptcha() },
                    onConfirm = {
                        scope.launch {
                            loading = true
                            captchaDialogError = null
                            try {
                                withContext(Dispatchers.IO) { repo.sendSms(phone, imageAnswer) }
                                step = LoginStep.SMS_CODE
                                closeCaptchaDialog()
                                // 不再发浮动提示：主页已有绿色常驻「短信已发送」，
                                // 两条同义提示会重复
                            } catch (e: Exception) {
                                // 图错/过期：留在弹窗内提示，用户换一张重填
                                captchaDialogError = friendlyError(e)
                            } finally {
                                loading = false
                            }
                        }
                    },
                    onDismiss = { closeCaptchaDialog() },
                )
            }
        }

        // 应用锁锁屏层：最后绘制，盖住所有页面、弹窗与提示。
        if (lockEnabled && locked) {
            AppLockScreen(
                busy = lockAuthenticating,
                error = lockError,
                unavailable = lockUnavailable,
                onUnlock = { requestUnlock() },
                onDisable = {
                    // 设备上已没有任何可用验证方式（未设锁屏、指纹被移除等）时的兜底出口，
                    // 否则用户会被永久挡在 App 外。
                    appLock?.enabled = false
                    lockEnabled = false
                    locked = false
                    lockError = null
                    lockUnavailable = false
                },
            )
        }
    }
}

/** 读取当前安装包 versionName；异常时返回 null，界面显示占位符。 */
private fun appVersionName(context: Context): String? = try {
    val manager = context.packageManager
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        manager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        manager.getPackageInfo(context.packageName, 0)
    }
    info.versionName
} catch (e: Exception) {
    null
}

/** 当前安装包是否 debuggable（debug 构建）；用于版本号旁标注 debug / 正式版。 */
private fun appIsDebugBuild(context: Context): Boolean =
    (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

private data class UpdateDialogState(
    val title: String,
    val message: String,
    val primaryLabel: String? = null,
    val onPrimary: (() -> Unit)? = null,
    val secondaryLabel: String? = null,
    val onSecondary: (() -> Unit)? = null,
    val dismissible: Boolean = true,
)

private data class UpdateRelease(
    val version: String,
    val apkUrl: String?,
    val releaseUrl: String,
    val notes: String,
)

/**
 * 查询 GitHub 最新 Release；仓库还没有 Release 时返回 null。
 *
 * 先走 api.github.com（JSON、信息最全），但未认证请求有 60 次/小时/IP 的限额，
 * 达到后返回 403。此时回退到官方 releases.atom（不经过 API 限流），再从
 * releases/expanded_assets 页面解析 APK 链接。两条通道都失败才向上抛错。
 */
private fun fetchLatestRelease(): UpdateRelease? {
    return try {
        fetchLatestReleaseFromApi()
    } catch (apiError: Exception) {
        try {
            fetchLatestReleaseFromAtom()
        } catch (atomError: Exception) {
            // 优先保留 API 的限流提示（如果有），否则用备用通道的错误。
            throw apiError.takeIf {
                it.message?.contains("访问受限") == true || it.message?.contains("限流") == true
            } ?: atomError
        }
    }
}

private fun fetchLatestReleaseFromApi(): UpdateRelease? {
    val conn = URI("https://api.github.com/repos/Jwlmn/QQ3EV/releases/latest")
        .toURL()
        .openConnection() as HttpURLConnection
    conn.connectTimeout = 10_000
    conn.readTimeout = 15_000
    conn.setRequestProperty("Accept", "application/vnd.github+json")
    conn.setRequestProperty("User-Agent", "QQ3EV")
    try {
        val code = conn.responseCode
        if (code == 404) return null
        if (code == 403) throw IllegalStateException("GitHub 访问受限，请稍后重试")
        if (code !in 200..299) throw IllegalStateException("GitHub 返回 HTTP $code")
        val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val json = JSONObject(text)
        val rawTag = json.optString("tag_name").trim()
        if (rawTag.isBlank()) return null
        val version = rawTag.removePrefix("v").removePrefix("V")
        var apkUrl: String? = null
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url")
                        .takeIf { it.isNotBlank() }
                    if (apkUrl != null) break
                }
            }
        }
        return UpdateRelease(
            version = version,
            apkUrl = apkUrl,
            releaseUrl = json.optString("html_url"),
            notes = json.optString("body"),
        )
    } finally {
        conn.disconnect()
    }
}

/** 官方 Release Atom 订阅（静态 XML，不走 api.github.com 的限流）。 */
private fun fetchLatestReleaseFromAtom(): UpdateRelease? {
    val conn = URI("https://github.com/Jwlmn/QQ3EV/releases.atom")
        .toURL()
        .openConnection() as HttpURLConnection
    conn.connectTimeout = 10_000
    conn.readTimeout = 15_000
    conn.setRequestProperty("Accept", "application/atom+xml")
    conn.setRequestProperty("User-Agent", "QQ3EV")
    try {
        val code = conn.responseCode
        if (code == 404) return null
        if (code !in 200..299) throw IllegalStateException("GitHub 备用通道返回 HTTP $code")
        val xml = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parseLatestReleaseFromAtom(xml)
    } finally {
        conn.disconnect()
    }
}

/** 解析 Atom 的第一条 entry（即最新 Release）。 */
private fun parseLatestReleaseFromAtom(xml: String): UpdateRelease? {
    val parser = Xml.newPullParser()
    parser.setInput(StringReader(xml))
    var inEntry = false
    var tagUrl: String? = null
    var contentHtml: String? = null
    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
            XmlPullParser.START_TAG -> when (parser.name) {
                "entry" -> {
                    inEntry = true
                    tagUrl = null
                    contentHtml = null
                }
                "link" -> if (inEntry && parser.getAttributeValue(null, "rel") == "alternate") {
                    val href = parser.getAttributeValue(null, "href")
                    if (!href.isNullOrBlank()) tagUrl = href
                }
                "content" -> if (inEntry) contentHtml = parser.nextText()
            }
            XmlPullParser.END_TAG -> if (parser.name == "entry" && inEntry) {
                val url = tagUrl ?: return null
                val tag = url.trimEnd('/').substringAfterLast('/')
                if (tag.isBlank()) return null
                return UpdateRelease(
                    version = tag.removePrefix("v").removePrefix("V"),
                    apkUrl = resolveApkUrlFromReleaseAssets(tag),
                    releaseUrl = url,
                    notes = htmlToPlainText(contentHtml.orEmpty()),
                )
            }
        }
        event = parser.next()
    }
    return null
}

/**
 * 从 Release 的附件列表片段解析 APK 下载地址。
 *
 * 该片段由 GitHub 服务端渲染（相对链接 `/owner/repo/releases/download/...`），
 * 只取第一个 `.apk` 附件。解析失败返回 null，调用方会退化为「打开 GitHub」。
 */
private fun resolveApkUrlFromReleaseAssets(tag: String): String? {
    val conn = URI("https://github.com/Jwlmn/QQ3EV/releases/expanded_assets/$tag")
        .toURL()
        .openConnection() as HttpURLConnection
    conn.connectTimeout = 10_000
    conn.readTimeout = 15_000
    conn.setRequestProperty("User-Agent", "QQ3EV")
    try {
        val code = conn.responseCode
        if (code !in 200..299) return null
        val html = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val href = Regex("""href="([^"]*\.apk)"""", RegexOption.IGNORE_CASE)
            .find(html)
            ?.groupValues
            ?.get(1)
            ?: return null
        return if (href.startsWith("http")) href else "https://github.com$href"
    } finally {
        conn.disconnect()
    }
}

/** Release 说明从 HTML 转成纯文本，供更新弹窗显示。 */
private fun htmlToPlainText(html: String): String {
    if (html.isBlank()) return ""
    return Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY)
        .toString()
        .replace('\u00A0', ' ')
        .trim()
}

/** 比较版本号（忽略 v 前缀与预发布后缀），a > b 返回正数。 */
private fun compareVersions(a: String, b: String): Int {
    fun parts(v: String): List<Int> = v.trim()
        .removePrefix("v")
        .removePrefix("V")
        .substringBefore('-')
        .substringBefore('+')
        .split('.')
        .map { it.toIntOrNull() ?: 0 }

    val pa = parts(a)
    val pb = parts(b)
    val count = maxOf(pa.size, pb.size)
    for (i in 0 until count) {
        val x = pa.getOrElse(i) { 0 }
        val y = pb.getOrElse(i) { 0 }
        if (x != y) return x.compareTo(y)
    }
    return 0
}

/**
 * 保存前向天地图发最基本请求验证两个 Key：
 * - 浏览器端 Key：请求一张 1 级瓦片，成功返回图片；
 * - Android 平台 Key：请求一次固定坐标的逆地理编码。
 *
 * 返回 null 表示通过，否则返回给用户看的错误原因。
 */
private fun validateTiandituKeys(webKey: String, androidKey: String): String? {
    validateTiandituWebKey(webKey.trim())?.let { return it }
    return validateTiandituAndroidKey(androidKey.trim())
}

private fun validateTiandituWebKey(key: String): String? {
    val tk = URLEncoder.encode(key, "UTF-8")
    val url = "https://t0.tianditu.gov.cn/vec_w/wmts" +
        "?SERVICE=WMTS&REQUEST=GetTile&VERSION=1.0.0&LAYER=vec" +
        "&STYLE=default&TILEMATRIXSET=w&FORMAT=tiles" +
        "&TILEMATRIX=1&TILEROW=0&TILECOL=0&tk=$tk"
    val conn = URI(url).toURL().openConnection() as HttpURLConnection
    conn.connectTimeout = 8_000
    conn.readTimeout = 8_000
    // 与 WebView 的文档来源保持一致，避免浏览器端 Key 的域名校验误判。
    conn.setRequestProperty("Referer", "https://api.tianditu.gov.cn/")
    conn.setRequestProperty("User-Agent", "Mozilla/5.0")
    try {
        val code = conn.responseCode
        if (code == 200) return null
        if (code == 429) return "浏览器端 Key 已被限流，请稍后重试"
        val body = runCatching {
            (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
        }.getOrNull().orEmpty()
        return when {
            body.contains("301001") || body.contains("非法key") ->
                "浏览器端 Key 无效，请检查是否填写正确"
            else -> "浏览器端 Key 验证失败（HTTP $code）"
        }
    } finally {
        conn.disconnect()
    }
}

private fun validateTiandituAndroidKey(key: String): String? {
    val postStr = URLEncoder.encode("""{"lon":116.4,"lat":39.9,"ver":1}""", "UTF-8")
    val tk = URLEncoder.encode(key, "UTF-8")
    val url = "https://api.tianditu.gov.cn/geocoder" +
        "?postStr=$postStr&type=geocode&tk=$tk"
    val conn = URI(url).toURL().openConnection() as HttpURLConnection
    conn.connectTimeout = 8_000
    conn.readTimeout = 8_000
    try {
        val code = conn.responseCode
        if (code == 429) return "Android 平台 Key 已被限流，请稍后重试"
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            .orEmpty()
        val json = runCatching { JSONObject(body) }.getOrNull()
        if (json?.optString("status") == "0") return null
        val msg = json?.optString("msg").orEmpty()
        return when {
            json?.optInt("code") == 301001 || msg.contains("非法") ->
                "Android 平台 Key 无效，请检查是否填写正确"
            code !in 200..299 -> "Android 平台 Key 验证失败（HTTP $code）"
            else -> "Android 平台 Key 验证失败"
        }
    } finally {
        conn.disconnect()
    }
}

/** 下载 GitHub Release 里的 APK 到私有 files/updates 目录。 */
private fun downloadUpdateApk(
    context: Context,
    url: String,
    version: String,
    onProgress: (Int) -> Unit,
): File {
    val dir = File(context.filesDir, "updates").apply { if (!exists()) mkdirs() }
    val target = File(dir, "qq3-$version.apk")
    val temp = File(dir, "qq3-$version.apk.part")
    val conn = URI(url).toURL().openConnection() as HttpURLConnection
    conn.connectTimeout = 15_000
    conn.readTimeout = 30_000
    conn.instanceFollowRedirects = true
    conn.setRequestProperty("User-Agent", "QQ3EV")
    try {
        val code = conn.responseCode
        if (code !in 200..299) throw IllegalStateException("下载失败（HTTP $code）")
        val total = conn.contentLengthLong
        var downloaded = 0L
        var lastPercent = -2
        conn.inputStream.use { input ->
            temp.outputStream().use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    val percent = if (total > 0) ((downloaded * 100) / total).toInt() else -1
                    if (percent != lastPercent) {
                        lastPercent = percent
                        onProgress(percent)
                    }
                }
            }
        }
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) throw IllegalStateException("保存安装包失败")
        return target
    } catch (e: Exception) {
        temp.delete()
        throw e
    } finally {
        conn.disconnect()
    }
}

/**
 * 调起系统安装器；缺少「安装未知应用」权限时跳系统设置并返回 false。
 */
private fun installApk(context: Context, file: File): Boolean {
    if (!context.packageManager.canRequestPackageInstalls()) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        return false
    }
    return try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (e: Exception) {
        false
    }
}

private fun openExternalUrl(context: Context, url: String) {
    if (url.isBlank()) return
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** 把导出的诊断日志交给系统分享面板（微信 / 文件传输 / 邮件等）。 */
private fun shareLogFile(context: Context, file: File): Boolean = try {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "QQ3 诊断日志")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(
        Intent.createChooser(intent, "导出日志").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    true
} catch (e: Exception) {
    false
}

/**
 * 登录页：只留两个表单——手机号 + 短信验证码（右侧嵌「获取验证码」）。
 *
 * 图片验证码收进弹窗：点「获取验证码」→ 弹窗填图 → 确认时发短信并关弹窗
 * → 回主页输短信码 → 登录。协议三次点击的顺序不变，但主页始终只有
 * 两个输入框，视觉负担最小。
 *
 * [smsSent] 为 true 表示短信已发出（验证码框可填、可点登录）。
 */
@Composable
private fun LoginSection(
    smsSent: Boolean,
    phone: String,
    smsCode: String,
    loading: Boolean,
    onPhoneChange: (String) -> Unit,
    onSmsCodeChange: (String) -> Unit,
    onRequestCaptcha: () -> Unit,
    onLogin: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
        // ---- 手机号 ----
        QQ3TextField(
            value = phone,
            onValueChange = { onPhoneChange(it.filter { c -> c.isDigit() }.take(11)) },
            label = "手机号",
            keyboardType = KeyboardType.Phone,
        )

        // ---- 短信验证码 + 右侧「获取验证码」 ----
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            QQ3TextField(
                value = smsCode,
                onValueChange = { onSmsCodeChange(it.filter { c -> c.isDigit() }.take(8)) },
                label = "验证码",
                keyboardType = KeyboardType.Number,
                autoFillContentType = ContentType.SmsOtpCode,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onRequestCaptcha,
                // 已发送后禁用：短信已到手机，再点只会作废一张新图、
                // 诱导用户重填图片验证码，没有任何收益
                enabled = phone.length == 11 && !loading && !smsSent,
                shape = RoundedCornerShape(QQ3Shapes.Button),
                colors = ButtonDefaults.buttonColors(
                    // 未发送：QQ 蓝，可点
                    containerColor = QQ3Colors.Accent,
                    contentColor = androidx.compose.ui.graphics.Color.White,
                    disabledContainerColor = QQ3Colors.SurfaceMuted,
                    disabledContentColor = QQ3Colors.InkSecondary,
                ),
                modifier = Modifier.height(56.dp),
            ) {
                Text(
                    // 三态文案：获取中（取图中）→ 已发送 → 获取验证码
                    when {
                        loading && !smsSent -> "获取中…"
                        smsSent -> "已发送 ✓"
                        else -> "获取验证码"
                    },
                    fontSize = QQ3Type.Value,
                )
            }
        }

        // ---- 登录 ----
        QQ3PrimaryButton(
            text = if (loading && smsSent) "登录中…" else "登录",
            enabled = smsSent && smsCode.length >= 4 && !loading,
            onClick = onLogin,
        )

        if (smsSent) {
            Text(
                "短信已发送，请输入手机收到的验证码",
                fontSize = QQ3Type.Label,
                color = QQ3Colors.Success,
            )
        }
    }
}

/**
 * 图片验证码弹窗。
 *
 * 确认 = 提交图片答案并发短信；发送成功由调用方关闭弹窗，
 * 失败（图错/过期）留在弹窗内提示，「换一张」重取新图重填——
 * 短信只发一次的协议约束在这里天然满足：确认失败根本不发短信。
 */
@Composable
private fun CaptchaDialog(
    imageData: String?,
    imageAnswer: String,
    loading: Boolean,
    error: String?,
    onAnswerChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("输入图片验证码") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                CaptchaImageView(
                    dataUrl = imageData,
                    placeholderHint = if (loading && imageData == null) "正在获取图片验证码…" else null,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onRefresh, enabled = !loading) {
                        Text(if (loading && imageData != null) "取图中…" else "换一张", fontSize = QQ3Type.Value, color = QQ3Colors.Accent)
                    }
                }
                QQ3TextField(
                    value = imageAnswer,
                    onValueChange = { onAnswerChange(it.take(8)) },
                    label = "图片中的字符",
                )
                error?.let {
                    Text(it, fontSize = QQ3Type.Value, color = QQ3Colors.Danger)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = imageAnswer.isNotBlank() && !loading,
            ) { Text("确认并发送短信") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !loading) { Text("取消") }
        },
    )
}

/** 统一风格的输入框：奶油白底 + 20dp 圆角 + 无边框。 */
@Composable
private fun QQ3TextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    autoFillContentType: ContentType? = null,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = QQ3Type.Label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(QQ3Shapes.Button),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = QQ3Colors.Accent,
            unfocusedBorderColor = QQ3Colors.Neutral.copy(alpha = 0.4f),
            focusedContainerColor = QQ3Colors.Surface,
            unfocusedContainerColor = QQ3Colors.Surface,
            cursorColor = QQ3Colors.Accent,
            focusedLabelColor = QQ3Colors.Accent,
            unfocusedLabelColor = QQ3Colors.InkSecondary,
        ),
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (autoFillContentType != null) {
                    Modifier.contentType(autoFillContentType)
                } else {
                    Modifier
                },
            ),
    )
}

/** 统一风格的主按钮。 */
@Composable
internal fun QQ3PrimaryButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(QQ3Shapes.Button),
        colors = ButtonDefaults.buttonColors(
            containerColor = QQ3Colors.Accent,
            contentColor = androidx.compose.ui.graphics.Color.White,
            disabledContainerColor = QQ3Colors.SurfaceMuted,
            disabledContentColor = QQ3Colors.InkSecondary,
        ),
        modifier = Modifier.fillMaxWidth().height(50.dp),
    ) {
        Text(text, fontSize = QQ3Type.Value)
    }
}

/**
 * 已登录但加载失败的静态错误页。
 *
 * 设计取舍：不做自动重试、不做定时轮询——最常见的失败原因是
 * 「账号在别处登录被顶」，任何自动重试都只会放大服务端压力并让界面抖动。
 * 因此只给两个明确出口：手动重试 / 重新登录。
 *
 * [preferRelogin] 为真时把「重新登录」提到主按钮位置：这种情况重试大概率
 * 仍然失败，让用户少点一次无用功。注意它**不代表**已清凭据——凭据还在，
 * 用户仍可选择重试。
 */
@Composable
private fun LoadErrorView(
    reason: String,
    preferRelogin: Boolean,
    onRetry: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .background(QQ3Colors.Canvas)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm),
        ) {
            Text(
                "暂时读不到车辆信息",
                fontSize = QQ3Type.PageTitle,
                color = QQ3Colors.Ink,
            )
            Text(
                reason,
                fontSize = QQ3Type.Value,
                color = QQ3Colors.InkSecondary,
            )
            Spacer(Modifier.height(QQ3Spacing.sm))
            if (preferRelogin) {
                QQ3PrimaryButton(text = "重新登录", enabled = true, onClick = onLogout)
                TextButton(onClick = onRetry) {
                    Text("重试", fontSize = QQ3Type.Value, color = QQ3Colors.Accent)
                }
            } else {
                QQ3PrimaryButton(text = "重试", enabled = true, onClick = onRetry)
                TextButton(onClick = onLogout) {
                    Text("重新登录", fontSize = QQ3Type.Value, color = QQ3Colors.Accent)
                }
            }
        }
    }
}
