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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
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
import io.github.qq3.shared.normalizedForEditing
import io.github.qq3.shared.sameEditableFieldsAs
import io.github.qq3.shared.AlertDetector
import io.github.qq3.shared.Notifier
import io.github.qq3.shared.ChargeSaveResult
import androidx.activity.compose.BackHandler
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 浮动提示显示时长：成功/信息 2.5 秒，足够读完一行短句 */
private const val TOAST_DURATION_MS = 2500L

/**
 * 空调参数下发防抖窗口。
 *
 * 连点加减时只在停手这么久之后发一次「最后那个值」。
 * 取 600ms：短于它的连续点击视为同一个调整动作，
 * 又不会让单次点击感觉被延迟（人的点击间隔通常在 150–300ms）。
 */
private const val AIR_DEBOUNCE_MS = 600L

/**
 * 空调双向同步的轮询间隔。
 *
 * 只在控制页可见且空调开启时生效。15 秒意味着车机改温度后，
 * 手机最坏等一个周期就能跟上；每分钟 4 次车况查询，开销可接受。
 *
 * ⚠️ 这是**候选间隔**之一，实际节奏由 [pollIntervalMs] 在几个候选里取最短。
 */
private const val AIR_SYNC_INTERVAL_MS = 15_000L

/**
 * 充电中的车况同步间隔。
 *
 * 充电时电量、功率、剩余时间都在变，用户盯着看的概率最高，
 * 因此取 30 秒：比空调的 15 秒慢，但足以看清功率曲线与电量爬升。
 *
 * 代价是每小时最多 120 次 `/asd/v1/rt/data`。这个量级是否触发服务端限流
 * **未验证**——若发现请求被拒，优先放大这个值。
 */
private const val CHARGING_SYNC_INTERVAL_MS = 30_000L

/**
 * 平常的车况同步间隔。
 *
 * 没充电、没开空调时车辆状态变化很慢（门锁、车窗、里程），
 * 5 分钟一次足够，且对服务端几乎无感。
 */
private const val IDLE_SYNC_INTERVAL_MS = 5 * 60_000L

/**
 * 车辆离线时的同步间隔。
 *
 * 离线意味着车辆不上报，云端快照不会变——继续按原节奏请求纯属浪费，
 * 且离线时用户多半也不在看。放大到 15 分钟，只为「车重新上线」能及时发现。
 */
private const val OFFLINE_SYNC_INTERVAL_MS = 15 * 60_000L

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

/**
 * 车况自动同步的下一个间隔。
 *
 * 为什么做成纯函数：几个候选间隔的取舍是这段逻辑里最容易写错、
 * 又最该被测试钉住的部分（比如「离线时忘了退避」「空调忘了优先」）。
 * 抽出来就能在不碰 Compose 的情况下验证。
 *
 * 取值优先级（从快到慢）：
 * 1. **控制页可见且空调开着** → 15 秒。车机改温度后手机要尽快跟上，
 *    这是唯一有「双向同步」诉求的场景。
 * 2. **充电中** → 30 秒。电量/功率/剩余时间都在变，用户会盯着看。
 * 3. **车辆离线** → 15 分钟。离线时云端快照根本不会变，按原节奏请求是纯浪费。
 * 4. 其余 → 5 分钟。
 *
 * 注意「离线」排在「充电中」之后：车辆离线时不可能还在充电中，
 * 但若出现「离线 + chargingFlag 仍为充电中」的旧快照，宁可慢一点，
 * 因为那份数据已经不可信了。实际上离线判断在前、充电判断在后更安全——
 * 这里把离线放在充电前面，正是为了让不可信的旧快照不再高频刷新。
 */
internal fun pollIntervalMs(
    controlPageVisible: Boolean,
    airOn: Boolean,
    charging: Boolean,
    offline: Boolean,
): Long = when {
    offline -> OFFLINE_SYNC_INTERVAL_MS
    controlPageVisible && airOn -> AIR_SYNC_INTERVAL_MS
    charging -> CHARGING_SYNC_INTERVAL_MS
    else -> IDLE_SYNC_INTERVAL_MS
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
    /**
     * 预约充电的编辑草稿。
     *
     * 不能放在 ControlPage 内部：切 Tab 时 ControlPage 会离开组合树，
     * `rememberSaveable` 在那种场景下不保证存活（airMode 踩过同一个坑），
     * 用户改完时段切走再回来，草稿会跳回服务端旧值。
     *
     * 初值来自服务端计划；读到 null 时保持 null——此时不渲染表单，
     * 避免用户照着捏造的默认值保存、把车端设置覆盖掉。
     */
    var chargeDraft by remember { mutableStateOf<ChargeSchedule?>(null) }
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
    // 默认 24℃ 是舒适区中点；模式默认制冷（airType="0" 是上游实测验证过的值），
    // 但界面不会把它标成「已选中」——车况读不到模式，见 airModeChosen。
    var airTemperature by rememberSaveable { mutableIntStateOf(24) }
    var airModeIndex by rememberSaveable { mutableIntStateOf(0) }

    /**
     * 用户是否主动选过模式。
     *
     * 车况 62 个字段里没有任何制冷/制热标志（2026-12-10 全量核查），
     * 所以「高亮某一项」只能表达「我选了要下发的」，不能表达「车在用这个」。
     * 用户没选过就都不高亮——否则会出现车在制热、界面高亮制冷的假信息。
     */
    var airModeChosen by rememberSaveable { mutableStateOf(false) }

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
     * 最近一次「用户改了参数」的请求序号。
     *
     * 为什么不用 airPendingMode 直接当触发器：模式改完要清掉标记，
     * 而清标记本身又会重新触发下发 Effect，导致同一条指令发两次。
     * 用一个只增不减的序号当 key，清标记就不会再触发。
     */
    var airRequestSeq by remember { mutableIntStateOf(0) }
    var airPendingMode by remember { mutableStateOf<AirMode?>(null) }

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
        chargeDraft = null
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
     */
    suspend fun silentRefresh() {
        val v = vehicle ?: return
        // 拿不到锁说明已有一次读取在飞：本轮直接跳过即可，
        // 反正下一轮还会再来，没必要排队堆积。
        if (!snapshotMutex.tryLock()) return
        try {
            val prev = snapshot
            val next = withContext(Dispatchers.IO) { repo.readSnapshot(v.vin) }
            snapshot = next
            if (notifier != null) {
                AlertDetector.diff(prev, next).forEach { notifier.notify(it) }
            }
        } catch (e: CancellationException) {
            // ⚠️ 必须原样抛出。CancellationException 也是 Exception，
            // 若被下面的分支吞掉，`repeatOnLifecycle` 取消协程时这个协程
            // 会「看起来正常结束」，结构化的取消语义就断了——
            // 表现为退到后台后循环仍在跑，正是本功能最想避免的事。
            throw e
        } catch (e: Exception) {
            // 静默失败：网络抖动不该弹提示打断用户，但登录失效要处理
            if (isAuthFailure(e)) dropSession(authReason(e))
        } finally {
            snapshotMutex.unlock()
        }
    }

    fun refresh() {
        val v = vehicle ?: return
        scope.launch {
            // 手动刷新排队等前一次读完：用户点了就该有结果，
            // 不能像自动同步那样直接丢弃。
            snapshotMutex.withLock {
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
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (isAuthFailure(e)) dropSession(authReason(e))
                    else message = "读取车况失败：${friendlyError(e)}"
                } finally {
                    loading = false
                }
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
                    reloadSnapshotQuietly()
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
        scope.launch {
            busy = true
            try {
                val result = withContext(Dispatchers.IO) {
                    repo.saveChargeSchedule(v.vin, draft)
                }
                message = when (result) {
                    is ChargeSaveResult.Success ->
                        "已保存：${draft.startTime} → ${draft.endTime}"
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
                message = "保存失败：${friendlyError(e)}"
            } finally {
                busy = false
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

    // 车端回报的温度追上本地值后，「用户改过」的标记就该复位，
    // 重新回到「显示跟车端」。否则本地值会一直压着车端，
    // 用户之后在车机上改温度时 App 不再跟随。
    // 车端回报出与本地意图一致的值 → 写入已落地，撤掉本地覆盖，
    // 重新回到「显示跟车端」。这样用户在车机上再改温度时 App 会跟随。
    LaunchedEffect(snapshot?.airTemperature) {
        val reported = snapshot?.airTemperature
        if (reported != null && reported == airPendingTemperature) {
            airPendingTemperature = null
        }
    }


    // ---- 车况自动同步（电量/充电/空调等统一入口） ----
    //
    // 间隔由 [pollIntervalMs] 决定（15s / 30s / 5min / 15min）。
    //
    // ⚠️ 必须包在 repeatOnLifecycle(STARTED) 里。
    // LaunchedEffect 在 Activity 进入后台后**不会**被取消——composition 还活着，
    // 只写 while(true) 会熄屏后继续打服务端。用户明确要求「后台不用刷」，
    // 因此用生命周期门控：退到后台即挂起循环，回到前台立刻重新同步一次。
    //
    // ⚠️ key 里放的是**状态值**而不是 snapshot 对象本身。
    // 每轮刷新都会换掉 snapshot 对象，若把 snapshot 直接当 key，
    // effect 会被取消重启、delay 永远走不完——表现为「设置了间隔却完全不轮询」。
    // 而 `snapshot?.airOn` 是 Boolean，比较的是值：只有真正发生
    // 「插枪/拔枪、上下线、空调开关」这类**状态跳变**时才重启。
    // 这种重启是想要的——状态刚变，正该立刻拉一次最新数据。
    //
    // nav.route 必须在 key 里：否则用户在爱车页待着（5 分钟节奏）切到控制页
    // 看空调，要等满一个 5 分钟周期才会变成 15 秒同步，体验上像「坏了」。
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(
        lifecycleOwner,
        loggedIn,
        vehicle?.vin,
        nav.route,
        snapshot?.airOn,
        snapshot?.charging,
        snapshot?.online,
    ) {
        if (!loggedIn || vehicle == null) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // 进入/回到前台/状态跳变后先补一次：数据可能已经过期很久
            silentRefresh()
            while (true) {
                val interval = pollIntervalMs(
                    controlPageVisible = nav.route == Route.Control,
                    airOn = snapshot?.airOn == true,
                    charging = snapshot?.charging == true,
                    offline = snapshot?.online == false,
                )
                delay(interval)
                silentRefresh()
            }
        }
    }

    // ---- 空调双向同步：手机 → 车端 ----
    //
    // 防抖：连续点加减只在停手 600ms 后发**最后那个值**。
    // 不防抖的话连点 5 下会向车端排队下发 5 条指令，既慢又可能触发限流。
    //
    // 只在下发时发送当前模式+温度这一整组参数：协议里 airControlType="1"
    // 就是「开」，参数是整组替换语义，单独发温度也需要带上 airType。
    LaunchedEffect(airRequestSeq) {
        // 0 是初始值，代表用户还没改过任何参数
        if (airRequestSeq == 0) return@LaunchedEffect
        val pendingTemp = airPendingTemperature ?: return@LaunchedEffect
        val v = vehicle ?: return@LaunchedEffect
        // 关机状态下不发：空调关着时改参数没有意义，等用户点开启
        if (snapshot?.airOn != true) return@LaunchedEffect
        kotlinx.coroutines.delay(AIR_DEBOUNCE_MS)
        val mode = airPendingMode ?: AirMode.entries.getOrElse(airModeIndex) { AirMode.COOL }
        busy = true
        try {
            val outcome = withContext(Dispatchers.IO) {
                repo.turnOnAir(v.vin, mode, pendingTemp)
            }
            when (outcome) {
                is CommandOutcome.Success -> {
                    // 成功即刷新一次，让车端值尽快跟上；失败分支不动本地值，
                    // 由用户看到错误提示后自行决定是否重试
                    reloadSnapshotQuietly()
                }
                is CommandOutcome.Failed ->
                    message = "调整失败：${friendlyControlFailure(outcome.code, outcome.reason)}"
                is CommandOutcome.Pending ->
                    message = "已受理，回执超时（结果未知，请勿重复操作）"
                is CommandOutcome.Uncertain ->
                    message = "结果不确定（${outcome.message}），请稍后刷新确认"
            }
        } catch (e: Exception) {
            message = "调整失败：${friendlyError(e)}"
        } finally {
            // 模式无法从车端确认（车况无此字段），下发结束即视为完成，
            // 否则「已下发」标签会永久停留。温度不在此清：
            // 它要等车端回报出同样的值才清，避免闪回旧值。
            airPendingMode = null
            busy = false
        }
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
                            airMode = AirMode.entries.getOrElse(airModeIndex) { AirMode.COOL },
                            airTemperature = airTemperature,
                            onAirModeChange = {
                                airModeIndex = AirMode.entries.indexOf(it)
                                airModeChosen = true
                                // 模式切换同样要下发：协议 airType 与温度是同一次
                                // 请求里的两个参数，只改本地不会让车端换模式。
                                airPendingMode = it
                                // 模式与温度是同一次请求里的两个参数，必须凑齐：
                                // 温度取「待确认值 → 车端值 → 本地值」第一个可用的，
                                // 否则 LaunchedEffect 因温度为空直接返回，模式发不出去
                                airPendingTemperature = airPendingTemperature
                                    ?: snapshot?.airTemperature
                                    ?: airTemperature
                                airRequestSeq++
                            },
                            onAirTemperatureChange = {
                                airTemperature = it
                                // 记下意图值并递增序号 → 触发防抖下发
                                airPendingTemperature = it
                                airRequestSeq++
                            },
                            chargeDraft = chargeDraft,
                            // 「改过没」由草稿与车端计划比出来，不额外存一个 flag：
                            // 多一个状态就要在每个改动点维护，容易忘记复位。
                            //
                            // 比较对象取**归一后的**服务端计划（normalizedForEditing）：
                            // 老计划可能只选了部分星期，草稿会被归一成每天，
                            // 若直接比原始值会让用户一进页面就看见「保存计划」，
                            // 却完全不知道自己改了什么。
                            chargeDraftDirty = chargeDraft != null &&
                                !chargeDraft!!.sameEditableFieldsAs(
                                    chargeSchedule?.normalizedForEditing()
                                ),
                            onChargeDraftChange = { chargeDraft = it },
                            onSaveChargeSchedule = { saveChargeSchedule() },
                            dataAgeMinutes = snapshot!!.minutesSinceUpdate(System.currentTimeMillis()),
                            justCommandedAirOn = airCommandedOn,
                            airModeChosen = airModeChosen,
                            airPendingTemperature = airPendingTemperature,
                            airPendingMode = airPendingMode,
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
                                            reloadSnapshotQuietly()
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
