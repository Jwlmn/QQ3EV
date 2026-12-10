package io.github.qq3.shared.ui

import androidx.compose.foundation.background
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cheryvehiclesdk.CheryException
import io.github.cheryvehiclesdk.QQLoginException
import io.github.qq3.shared.AirMode
import io.github.qq3.shared.CaptchaImage
import io.github.qq3.shared.CommandOutcome
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.QQ3Repository
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import io.github.qq3.shared.ui.components.HomeSkeleton
import io.github.qq3.shared.ui.nav.NavState
import io.github.qq3.shared.ui.nav.Route
import io.github.qq3.shared.ui.nav.Tab
import io.github.qq3.shared.ui.components.Toast
import io.github.qq3.shared.ui.components.ToastKind
import io.github.qq3.shared.ui.components.inferToastKind
import io.github.qq3.shared.ui.components.BottomNav
import io.github.qq3.shared.ChargeSchedule
import io.github.qq3.shared.AlertDetector
import io.github.qq3.shared.Notifier
import io.github.qq3.shared.ChargeSaveResult
import androidx.activity.compose.BackHandler
import io.github.qq3.shared.ui.pages.BatteryPage
import io.github.qq3.shared.ui.pages.ControlPage
import io.github.qq3.shared.ui.pages.HomePage
import io.github.qq3.shared.ui.pages.ProfilePage
import io.github.qq3.shared.AddressResolver
import io.github.qq3.shared.TripEntry
import io.github.qq3.shared.TripSettings
import io.github.qq3.shared.TripStoreStats
import io.github.qq3.shared.ui.pages.TripDetailPage
import io.github.qq3.shared.ui.pages.TripPage
import io.github.qq3.shared.ui.pages.StatusPage
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Theme
import io.github.qq3.shared.ui.components.PageBackdrop
import io.github.qq3.shared.ui.theme.LocalCardHazeState
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 浮动提示显示时长：成功/信息 2.5 秒，足够读完一行短句 */
private const val TOAST_DURATION_MS = 2500L

/** 登录步骤：QQ 登录是"取图 → 发短信 → 输码"三步，必须同一实例。 */
private enum class LoginStep { PHONE, IMAGE, SMS_CODE }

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
 * 已知车控失败码的中文翻译（来自上游实测记录与社区文档）。
 *
 * 只做「码 → 更友好文案」的替换，不编造未知码的含义——
 * 未知码显示服务端原文或裸码，绝不猜测成"正常"。
 */
private val controlFailureHints: Map<String, String> = mapOf(
    // 车辆上电/启动状态下，锁车/车窗/空调等指令会被车辆本体拒绝
    "95" to "车辆已启动，无法远程执行。请熄火锁车后再试",
    "31" to "车辆已启动，无法远程执行。请熄火锁车后再试",
    // 上游实测：车未上锁时部分指令被拒
    "11" to "车门未上锁，无法执行该操作",
)

/** 把车控失败提示翻译得更友好；非已知码原样保留。 */
internal fun friendlyControlFailure(code: String, reason: String): String {
    val hint = controlFailureHints[code]
    return when {
        // 已知码 + 无服务端内文：用我们的固定译文
        hint != null && reason.isBlank() -> hint
        // 已知码 + 有内文：译文为主，服务端原话附在后面供排查
        hint != null -> "$hint（服务端说明：$reason）"
        // 未知码：不编造含义，有内文给内文，没内文给裸码
        reason.isNotBlank() -> reason
        else -> "执行失败（码 $code）"
    }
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
 * 应用根组合。
 *
 * 二级页顶栏不显示返回按钮：用系统边缘内滑手势返回，显式按钮多余且占空间。
 */
@Composable
fun App(
    repo: QQ3Repository,
    notifier: Notifier? = null,
    amapKey: String = "",
    amapSecurityJsCode: String = "",
    amapRestKey: String = "",
) {
    QQ3Theme {
        AppContent(repo, notifier, amapKey, amapSecurityJsCode, amapRestKey)
    }
}

@Composable
private fun AppContent(
    repo: QQ3Repository,
    notifier: Notifier?,
    amapKey: String,
    amapSecurityJsCode: String,
    amapRestKey: String,
) {
    val scope = rememberCoroutineScope()

    var snapshot by remember { mutableStateOf<VehicleSnapshot?>(null) }
    var vehicle by remember { mutableStateOf<Vehicle?>(null) }
    var carImage by remember { mutableStateOf<ByteArray?>(null) }
    var chargeSchedule by remember { mutableStateOf<ChargeSchedule?>(null) }
    // 行驶记录
    var tripSettings by remember { mutableStateOf<TripSettings?>(null) }
    var trips by remember { mutableStateOf<List<TripEntry>>(emptyList()) }
    /** 行程 id → 地名。key 形如 "1182952456675524608:start" / ":end" */
    var placeNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var tripLoading by remember { mutableStateOf(false) }
    /** 本地缓存统计（我的页展示）；null 表示未启用本地库 */
    var cacheStats by remember { mutableStateOf<TripStoreStats?>(null) }
    /** 反向地理编码器（坐标 → 地名）；key 为空时自动禁用 */
    val addressResolver = remember { AddressResolver(amapRestKey, placeStore = repo.tripStore) }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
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

    // 空调参数提到这里而不是留在 ControlPage 内：
    // 切 Tab 时 ControlPage 会离开组合树，`rememberSaveable` 在该场景下
    // 不保证存活（实测切走再回来会跳回默认值）。放在 App 层可跨 Tab 保持。
    // 默认 24℃ 是舒适区中点；默认制冷，因 airType="0" 是上游实测验证过的值。
    var airTemperature by rememberSaveable { mutableIntStateOf(24) }
    var airModeIndex by rememberSaveable { mutableIntStateOf(0) }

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

    fun loadCarImage(url: String?) {
        val u = url ?: return
        scope.launch {
            // 图片加载失败不影响主流程，静默降级为占位图
            carImage = withContext(Dispatchers.IO) {
                runCatching { repo.fetchImageBytes(u) }.getOrNull()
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
        carImage = null
        chargeSchedule = null
        tripSettings = null
        trips = emptyList()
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
                    loadCarImage(car.imageUrl)
                    snapshot = withContext(Dispatchers.IO) { repo.readSnapshot(car.vin) }
                    chargeSchedule = runCatching {
                        withContext(Dispatchers.IO) { repo.readChargeSchedule(car.vin) }
                    }.getOrNull()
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

    fun refresh() {
        val v = vehicle ?: return
        scope.launch {
            loading = true
            message = null
            try {
                val prev = snapshot
                val next = withContext(Dispatchers.IO) { repo.readSnapshot(v.vin) }
                snapshot = next
                // 检测状态变化并推送通知（首次加载不会产生通知）
                if (notifier != null) {
                    AlertDetector.diff(prev, next).forEach { notifier.notify(it) }
                }
            } catch (e: Exception) {
                if (isAuthFailure(e)) dropSession(authReason(e))
                else message = "读取车况失败：${friendlyError(e)}"
            } finally {
                loading = false
            }
        }
    }

    fun runAction(action: ControlAction, onDone: (String) -> Unit = { message = it }) {
        val v = vehicle ?: return
        scope.launch {
            busy = true
            try {
                val outcome = withContext(Dispatchers.IO) { repo.submit(v.vin, action) }
                onDone(
                    when (outcome) {
                        is CommandOutcome.Success -> "${action.label}：执行成功"
                        is CommandOutcome.Pending -> "${action.label}：已受理，回执超时（结果未知，请勿重复操作）"
                        is CommandOutcome.Failed -> "${action.label}：失败 — ${friendlyControlFailure(outcome.code, outcome.reason)}"
                        is CommandOutcome.Uncertain -> "${action.label}：结果不确定（${outcome.message}），请稍后刷新确认"
                    }
                )
                if (outcome is CommandOutcome.Success) {
                    // 关闭空调后「刚开启」的待确认标记就该失效，
                    // 否则关掉之后还会显示「已下发开启，状态待上报」。
                    if (action == ControlAction.AIR_OFF) airCommandedOn = false
                    snapshot = withContext(Dispatchers.IO) { repo.readSnapshot(v.vin) }
                }
            } catch (e: Exception) {
                onDone("${action.label}：${friendlyError(e)}")
            } finally {
                busy = false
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

    /** 进入行驶记录页时按需加载（数据量较大，不随主刷新一起拉） */
    fun loadTripData() {
        val v = vehicle ?: return
        scope.launch {
            tripLoading = true
            try {
                val s2 = withContext(Dispatchers.IO) { repo.readTripSettings(v.vin) }
                val entries = withContext(Dispatchers.IO) { repo.readRecentTrips(v.vin) }
                tripSettings = s2
                trips = entries
                // 地名异步解析：先让列表出来，解析完再逐个补上
                resolvePlaceNames(entries)
            } catch (e: Exception) {
                message = "读取行程失败：${friendlyError(e)}"
            } finally {
                tripLoading = false
            }
        }
    }
    /** 控制页里电量管理入口的一行摘要：电量 · 续航 · 预约状态 */
    fun batterySummary(): String {
        val pct = snapshot?.batteryPercent?.let { "$it%" } ?: "电量未知"
        val range = snapshot?.rangeKm?.let { "$it km" }
        val plan = chargeSchedule?.let {
            if (!it.masterEnabled) "预约已关闭"
            else {
                val days = if (it.weekdays.size == 7) "每天"
                else it.weekdays.sorted().joinToString("")
                "${it.startTime} → ${it.endTime} · $days"
            }
        } ?: "未设置预约"
        return listOfNotNull(pct, range, plan).joinToString(" · ")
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

    // 系统返回：二级页拦截边缘内滑回 Tab 根页；非二级页交给系统退出应用。
    BackHandler(enabled = nav.isSecondary) { nav = nav.back() }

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
            // 内容卡片通过 CompositionLocal 读取环境底采样源：
            // 避免把 HazeState 一层层塞进 7 个页面的签名。
            CompositionLocalProvider(LocalCardHazeState provides backdropState) {
            Box(Modifier.fillMaxSize().background(QQ3Colors.Canvas)) {
              // 环境底：给玻璃提供可折射的内容
              PageBackdrop(hazeState = backdropState)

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
                    // 进入行程页时按需加载一次。
                    //
                    // 用 tripSettings 是否为空做守卫：Tab 来回切换不会重复拉取
                    // （切走再切回时 tripSettings 已有值）。想强制刷新走页面上的刷新按钮。
                    androidx.compose.runtime.LaunchedEffect(nav.route) {
                        if (nav.route == Route.Trip && tripSettings == null && !tripLoading) {
                            loadTripData()
                        }
                        // 进「我的」页时刷新本地缓存统计（清除后返回能看到最新数字）
                        if (nav.route == Route.Profile) {
                            val v = vehicle
                            if (v != null) {
                                cacheStats = withContext(Dispatchers.IO) {
                                    repo.tripCacheStats(v.vin)
                                }
                            }
                        }
                    }

                    when (val route = nav.route) {
                        Route.Home -> HomePage(
                            vehicle = vehicle!!,
                            snapshot = snapshot!!,
                            carImageBytes = carImage,
                            loading = loading,
                            nowMillis = System.currentTimeMillis(),
                            amapKey = amapKey,
                            amapSecurityJsCode = amapSecurityJsCode,
                            onRefresh = { refresh() },
                        )

                        Route.Control -> ControlPage(
                            snapshot = snapshot!!,
                            busy = busy,
                            onAction = { runAction(it) },
                            onOpenBattery = { nav = nav.push(Route.Battery) },
                            batterySummary = batterySummary(),
                            airMode = AirMode.entries.getOrElse(airModeIndex) { AirMode.COOL },
                            airTemperature = airTemperature,
                            onAirModeChange = { airModeIndex = AirMode.entries.indexOf(it) },
                            onAirTemperatureChange = { airTemperature = it },
                            dataAgeMinutes = snapshot!!.minutesSinceUpdate(System.currentTimeMillis()),
                            justCommandedAirOn = airCommandedOn,
                            onTurnOnAir = { mode, temp ->
                                val v = vehicle ?: return@ControlPage
                                scope.launch {
                                    busy = true
                                    try {
                                        val outcome = withContext(Dispatchers.IO) {
                                            repo.turnOnAir(v.vin, mode, temp)
                                        }
                                        message = when (outcome) {
                                            is CommandOutcome.Success -> "空调已开启：${mode.label} ${temp}℃"
                                            is CommandOutcome.Pending -> "已受理，回执超时（结果未知，请勿重复操作）"
                                            is CommandOutcome.Failed -> "开启失败：${friendlyControlFailure(outcome.code, outcome.reason)}"
                                            is CommandOutcome.Uncertain -> "结果不确定（${outcome.message}），请稍后刷新确认"
                                        }
                                        // 受理即标记：Pending 时结果未知，同样不该断言「已关闭」
                                        if (outcome is CommandOutcome.Success || outcome is CommandOutcome.Pending) {
                                            airCommandedOn = true
                                        }
                                        if (outcome is CommandOutcome.Success) {
                                            snapshot = withContext(Dispatchers.IO) { repo.readSnapshot(v.vin) }
                                        }
                                    } catch (e: Exception) {
                                        message = "开启失败：${friendlyError(e)}"
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                        )

                        Route.Profile -> ProfilePage(
                            vehicle = vehicle,
                            snapshot = snapshot,
                            cacheStats = cacheStats,
                            onClearCache = {
                                val v = vehicle
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        repo.clearTripCache()
                                    }
                                    // 内存态一并清掉，避免界面仍显示已删除的行程
                                    trips = emptyList()
                                    placeNames = emptyMap()
                                    tripSettings = null
                                    cacheStats = withContext(Dispatchers.IO) {
                                        v?.let { repo.tripCacheStats(it.vin) }
                                    }
                                    message = "本地缓存已清除"
                                }
                            },
                            onLogout = {
                                repo.clearSession()
                                clearLocalState()
                            },
                        )

                        Route.Battery -> BatteryPage(
                            snapshot = snapshot!!,
                            current = chargeSchedule,
                            busy = busy,
                            showBack = false,
                            onBack = { nav = nav.back() },
                            onSave = { schedule ->
                                val v = vehicle ?: return@BatteryPage
                                scope.launch {
                                    busy = true
                                    try {
                                        val result = withContext(Dispatchers.IO) {
                                            repo.saveChargeSchedule(v.vin, schedule)
                                        }
                                        message = when (result) {
                                            is ChargeSaveResult.Success ->
                                                "已保存：${schedule.startTime} → ${schedule.endTime}"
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
                                        // 无论成败都重读一次，让界面反映真实状态
                                        chargeSchedule = runCatching {
                                            withContext(Dispatchers.IO) { repo.readChargeSchedule(v.vin) }
                                        }.getOrNull()
                                    } catch (e: Exception) {
                                        message = "保存失败：${friendlyError(e)}"
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                        )

                        Route.Trip -> TripPage(
                            settings = tripSettings,
                            trips = trips,
                            placeNames = placeNames,
                            loading = tripLoading,
                            onRefresh = {
                                val v = vehicle ?: return@TripPage
                                scope.launch {
                                    tripLoading = true
                                    try {
                                        tripSettings = withContext(Dispatchers.IO) {
                                            repo.readTripSettings(v.vin)
                                        }
                                        val entries = withContext(Dispatchers.IO) {
                                            repo.readRecentTrips(v.vin)
                                        }
                                        trips = entries
                                        resolvePlaceNames(entries)
                                    } catch (e: Exception) {
                                        message = "读取行程失败：${friendlyError(e)}"
                                    } finally {
                                        tripLoading = false
                                    }
                                }
                            },
                            onOpenTrip = { entry ->
                                val id = entry.id
                                if (id != null) nav = nav.push(Route.TripTrack(id))
                            },
                        )

                        is Route.TripTrack -> {
                            // 三级页：从已加载的列表里找对应行程，找不到就退回列表
                            val entry = trips.firstOrNull { it.id == route.id }
                            if (entry == null) {
                                LaunchedEffect(route.id) { nav = Route.Trip.let { nav.copy(route = it) } }
                            } else {
                                TripDetailPage(
                                    trip = entry,
                                    startName = placeNames["${entry.id}:start"],
                                    endName = placeNames["${entry.id}:end"],
                                    amapKey = amapKey,
                                    amapSecurityJsCode = amapSecurityJsCode,
                                    showBack = false,
                                    onBack = { nav = nav.back() },
                                )
                            }
                        }

                        Route.Status -> StatusPage(
                            vehicle = vehicle!!,
                            snapshot = snapshot!!,
                        )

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
                        current = nav.tab,
                        onSelect = { nav = nav.selectTab(it) },
                        hazeState = backdropState,
                    )
                }
              }

              // 浮动提示：叠加在内容上方，不占据布局空间
              Toast(
                  text = message,
                  kind = message?.let { inferToastKind(it) } ?: ToastKind.Info,
                  hazeState = contentState,
                  modifier = Modifier
                      .align(Alignment.TopCenter)
                      .padding(top = QQ3Spacing.md),
              )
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
                Text("奇瑞 QQ3 EV", fontSize = 22.sp, color = QQ3Colors.Ink)
                Spacer(Modifier.height(4.dp))

                // 被顶下线/登录过期的原因常驻在这里，直到用户重新发起登录
                loginNotice?.let {
                    Text(it, fontSize = 13.sp, color = QQ3Colors.Danger)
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
                    Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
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
    }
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
                keyboardType = KeyboardType.NumberPassword,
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
                    fontSize = 14.sp,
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
                fontSize = 12.sp,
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
                        Text(if (loading && imageData != null) "取图中…" else "换一张", fontSize = 13.sp, color = QQ3Colors.Accent)
                    }
                }
                QQ3TextField(
                    value = imageAnswer,
                    onValueChange = { onAnswerChange(it.take(8)) },
                    label = "图片中的字符",
                )
                error?.let {
                    Text(it, fontSize = 13.sp, color = QQ3Colors.Danger)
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
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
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
        modifier = modifier.fillMaxWidth(),
    )
}

/** 统一风格的主按钮。 */
@Composable
private fun QQ3PrimaryButton(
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
        Text(text, fontSize = 15.sp)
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
                fontSize = 18.sp,
                color = QQ3Colors.Ink,
            )
            Text(
                reason,
                fontSize = 13.sp,
                color = QQ3Colors.InkSecondary,
            )
            Spacer(Modifier.height(QQ3Spacing.sm))
            if (preferRelogin) {
                QQ3PrimaryButton(text = "重新登录", enabled = true, onClick = onLogout)
                TextButton(onClick = onRetry) {
                    Text("重试", fontSize = 13.sp, color = QQ3Colors.Accent)
                }
            } else {
                QQ3PrimaryButton(text = "重试", enabled = true, onClick = onRetry)
                TextButton(onClick = onLogout) {
                    Text("重新登录", fontSize = 13.sp, color = QQ3Colors.Accent)
                }
            }
        }
    }
}
