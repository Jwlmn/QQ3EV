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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cheryvehiclesdk.CheryException
import io.github.cheryvehiclesdk.QQLoginException
import io.github.qq3.shared.CaptchaImage
import io.github.qq3.shared.CommandOutcome
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.QQ3Repository
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.Scene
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
import io.github.qq3.shared.ui.pages.AirPage
import io.github.qq3.shared.ui.pages.ChargePage
import io.github.qq3.shared.ui.pages.ControlPage
import io.github.qq3.shared.ui.pages.HomePage
import io.github.qq3.shared.ui.pages.ProfilePage
import io.github.qq3.shared.TripDetail
import io.github.qq3.shared.TripSettings
import io.github.qq3.shared.TripSummary
import io.github.qq3.shared.ui.pages.TripPage
import io.github.qq3.shared.ui.pages.StatusPage
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Theme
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

@Composable
fun App(repo: QQ3Repository, notifier: Notifier? = null) {
    QQ3Theme {
        AppContent(repo, notifier)
    }
}

@Composable
private fun AppContent(repo: QQ3Repository, notifier: Notifier?) {
    val scope = rememberCoroutineScope()

    var snapshot by remember { mutableStateOf<VehicleSnapshot?>(null) }
    var vehicle by remember { mutableStateOf<Vehicle?>(null) }
    var carImage by remember { mutableStateOf<ByteArray?>(null) }
    var chargeSchedule by remember { mutableStateOf<ChargeSchedule?>(null) }
    // 行驶记录
    var tripSettings by remember { mutableStateOf<TripSettings?>(null) }
    var lastTrip by remember { mutableStateOf<TripSummary?>(null) }
    var lastTripDetail by remember { mutableStateOf<TripDetail?>(null) }
    var tripDates by remember { mutableStateOf<List<String>>(emptyList()) }
    var tripLoading by remember { mutableStateOf(false) }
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

    // 登录态
    var step by remember { mutableStateOf(LoginStep.PHONE) }
    var phone by remember { mutableStateOf("") }
    var imageData by remember { mutableStateOf<String?>(null) }
    var imageAnswer by remember { mutableStateOf("") }
    var smsCode by remember { mutableStateOf("") }
    // 已取图的手机号：图片验证码与这个号绑定
    var phoneOfImage by remember { mutableStateOf<String?>(null) }

    /** 重新开始：解锁手机号并作废图/答案/短信码。 */
    fun restartLogin() {
        step = LoginStep.PHONE
        imageData = null
        imageAnswer = ""
        smsCode = ""
        phoneOfImage = null
        message = null
    }

    /** 取一张新的图片验证码。每次调用服务端都会生成新图，且绑定当前会话 cookie。 */
    fun fetchCaptcha() {
        if (phone.length != 11) {
            message = "请输入 11 位手机号"
            return
        }
        scope.launch {
            loading = true
            message = null
            loginNotice = null
            try {
                val data = withContext(Dispatchers.IO) { repo.fetchImageChallenge(phone) }
                imageData = data
                imageAnswer = ""
                phoneOfImage = phone
                step = LoginStep.IMAGE
            } catch (e: Exception) {
                message = "获取验证码失败：${friendlyError(e)}"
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
        lastTrip = null
        lastTripDetail = null
        tripDates = emptyList()
        loadError = null
        loadErrorNeedsLogin = false
        // 主动退出登录时不该留下「登录已失效」的提示；
        // dropSession() 在调用本方法之后才写入提示，顺序不能颠倒。
        loginNotice = null
        step = LoginStep.PHONE
        phoneOfImage = null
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
                    snapshot = withContext(Dispatchers.IO) { repo.readSnapshot(v.vin) }
                }
            } catch (e: Exception) {
                onDone("${action.label}：${friendlyError(e)}")
            } finally {
                busy = false
            }
        }
    }

    /** 场景 = 顺序执行多个动作，任一失败即中止并提示。 */
    fun runScene(scene: Scene) {
        val v = vehicle ?: return
        scope.launch {
            busy = true
            var failed: String? = null
            for (action in scene.actions) {
                try {
                    val outcome = withContext(Dispatchers.IO) { repo.submit(v.vin, action) }
                    if (outcome !is CommandOutcome.Success) {
                        failed = "${scene.title}：${action.label} 未成功（${
                            when (outcome) {
                                is CommandOutcome.Failed -> friendlyControlFailure(outcome.code, outcome.reason)
                                is CommandOutcome.Pending -> "回执超时"
                                is CommandOutcome.Uncertain -> "结果不确定"
                                else -> "未知"
                            }
                        }）"
                        break
                    }
                } catch (e: Exception) {
                    failed = "${scene.title}：${friendlyError(e)}"
                    break
                }
            }
            message = failed ?: "${scene.title}：全部完成"
            // 无论成败都刷新一次，让界面反映真实状态
            runCatching {
                snapshot = withContext(Dispatchers.IO) { repo.readSnapshot(v.vin) }
            }
            busy = false
        }
    }

    /** 进入行驶记录页时按需加载（数据量较大，不随主刷新一起拉） */
    fun loadTripData() {
        val v = vehicle ?: return
        scope.launch {
            tripLoading = true
            try {
                val s2 = withContext(Dispatchers.IO) { repo.readTripSettings(v.vin) }
                val l = withContext(Dispatchers.IO) { repo.readLastTrip(v.vin) }
                val d = withContext(Dispatchers.IO) { repo.readLastTripDetail(v.vin) }
                val dates = withContext(Dispatchers.IO) { repo.readTripDates(v.vin) }
                tripSettings = s2
                lastTrip = l
                lastTripDetail = d
                tripDates = dates
            } catch (e: Exception) {
                message = "读取行程失败：${friendlyError(e)}"
            } finally {
                tripLoading = false
            }
        }
    }

    /** 控制页里充电入口的一行摘要 */
    fun chargeSummary(): String {
        val c = chargeSchedule ?: return "未设置预约"
        if (!c.masterEnabled) return "预约已关闭"
        val days = if (c.weekdays.size == 7) "每天"
        else c.weekdays.sorted().joinToString("")
        return "${c.startTime} → ${c.endTime} · $days"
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

    Scaffold { padding ->
        if (loggedIn && vehicle != null && snapshot != null) {
            // ---------- 已登录：Tab + 二级页 ----------
            Box(Modifier.fillMaxSize().padding(padding).background(QQ3Colors.Cream)) {
              Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    // 进入行驶记录页时按需加载
                    androidx.compose.runtime.LaunchedEffect(nav.route) {
                        if (nav.route == Route.Trip && tripSettings == null) loadTripData()
                    }

                    when (nav.route) {
                        Route.Home -> HomePage(
                            vehicle = vehicle!!,
                            snapshot = snapshot!!,
                            carImageBytes = carImage,
                            loading = loading,
                            nowMillis = System.currentTimeMillis(),
                            onRefresh = { refresh() },
                        )

                        Route.Control -> ControlPage(
                            snapshot = snapshot!!,
                            busy = busy,
                            onBack = { nav = nav.selectTab(Tab.HOME) },
                            onAction = { runAction(it) },
                            onScene = { runScene(it) },
                            onOpenCharge = { nav = nav.push(Route.Charge) },
                            chargeSummary = chargeSummary(),
                            onOpenAir = { nav = nav.push(Route.Air) },
                        )

                        Route.Profile -> ProfilePage(
                            vehicle = vehicle,
                            snapshot = snapshot,
                            onLogout = {
                                repo.clearSession()
                                clearLocalState()
                            },
                        )

                        Route.Charge -> ChargePage(
                            current = chargeSchedule,
                            busy = busy,
                            onBack = { nav = nav.back() },
                            onSave = { schedule ->
                                val v = vehicle ?: return@ChargePage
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

                        Route.Air -> AirPage(
                            airOn = snapshot!!.airOn == true,
                            busy = busy,
                            onBack = { nav = nav.back() },
                            onTurnOn = { temp, mins ->
                                val v = vehicle ?: return@AirPage
                                scope.launch {
                                    busy = true
                                    try {
                                        val outcome = withContext(Dispatchers.IO) {
                                            repo.turnOnAir(v.vin, temp, mins)
                                        }
                                        message = when (outcome) {
                                            is CommandOutcome.Success -> "空调已开启：${temp}℃ · ${mins} 分钟"
                                            is CommandOutcome.Pending -> "已受理，回执超时（结果未知，请勿重复操作）"
                                            is CommandOutcome.Failed -> "开启失败：${friendlyControlFailure(outcome.code, outcome.reason)}"
                                            is CommandOutcome.Uncertain -> "结果不确定（${outcome.message}），请稍后刷新确认"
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
                            onTurnOff = { runAction(ControlAction.AIR_OFF) },
                        )

                        Route.Trip -> TripPage(
                            settings = tripSettings,
                            last = lastTrip,
                            detail = lastTripDetail,
                            dates = tripDates,
                            loading = tripLoading,
                            onBack = { nav = nav.back() },
                            onRefresh = {
                                val v = vehicle ?: return@TripPage
                                scope.launch {
                                    tripLoading = true
                                    try {
                                        val data = withContext(Dispatchers.IO) {
                                            Triple(
                                                repo.readTripSettings(v.vin),
                                                repo.readLastTrip(v.vin),
                                                repo.readLastTripDetail(v.vin),
                                            )
                                        }
                                        tripSettings = data.first
                                        lastTrip = data.second
                                        lastTripDetail = data.third
                                        tripDates = withContext(Dispatchers.IO) { repo.readTripDates(v.vin) }
                                    } catch (e: Exception) {
                                        message = "读取行程失败：${friendlyError(e)}"
                                    } finally {
                                        tripLoading = false
                                    }
                                }
                            },
                        )

                        Route.Status -> StatusPage(
                            vehicle = vehicle!!,
                            snapshot = snapshot!!,
                            nowMillis = System.currentTimeMillis(),
                            onBack = { nav = nav.back() },
                            onOpenTrip = { nav = nav.push(Route.Trip) },
                        )

                    }
                }

                // 底部导航：二级页隐藏，避免误触与层级混乱
                if (!nav.isSecondary) {
                    BottomNav(
                        current = nav.tab,
                        onSelect = { nav = nav.selectTab(it) },
                    )
                }
              }

              // 浮动提示：叠加在内容上方，不占据布局空间
              Toast(
                  text = message,
                  kind = message?.let { inferToastKind(it) } ?: ToastKind.Info,
                  modifier = Modifier
                      .align(Alignment.TopCenter)
                      .padding(top = QQ3Spacing.md),
              )
            }
        } else if (loggedIn && loading) {
            // ---------- 骨架屏：与真实布局同构，减少加载完成时的跳动 ----------
            Box(Modifier.fillMaxSize().padding(padding).background(QQ3Colors.Cream)) {
                HomeSkeleton()
            }
        } else if (loggedIn && loadError != null) {
            // ---------- 已登录但加载失败：静态错误页，等用户决定 ----------
            // 这里绝不能自动重试：被顶下线或服务端持续报错时会变成请求风暴。
            LoadErrorView(
                reason = loadError!!,
                preferRelogin = loadErrorNeedsLogin,
                modifier = Modifier.fillMaxSize().padding(padding),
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
                    .padding(padding)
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

                run {
                    LoginSection(
                        step = step,
                        phone = phone,
                        imageData = imageData,
                        imageAnswer = imageAnswer,
                        smsCode = smsCode,
                        loading = loading,
                        onPhoneChange = { newValue ->
                            phone = newValue
                            // 防御：手机号一旦与已取图的号不一致，整条链路作废。
                            // 正常路径手机号已锁定走不到这里；这是兜底。
                            if (phoneOfImage != null && newValue != phoneOfImage) {
                                restartLogin()
                                phone = newValue
                            }
                        },
                        onImageAnswerChange = { imageAnswer = it },
                        onSmsCodeChange = { smsCode = it },
                        onFetchCaptcha = { fetchCaptcha() },
                        onRestart = { restartLogin() },
                        onSendSms = {
                            scope.launch {
                                loading = true
                                message = null
                                try {
                                    withContext(Dispatchers.IO) { repo.sendSms(phone, imageAnswer) }
                                    step = LoginStep.SMS_CODE
                                    message = "短信已发送"
                                } catch (e: Exception) {
                                    message = "发送失败：${friendlyError(e)}"
                                } finally {
                                    loading = false
                                }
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
                }

                message?.let {
                    Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                }

            }
        }
    }
}

/**
 * 单页登录：手机号 / 图片验证码 / 短信码三个输入都在同一页渐进出现。
 *
 * 协议决定了不能压成「一个按钮」：图片验证码绑定手机号（必须先有号才能取图）、
 * 一次一图、短信只发一次不重试（图错一次就浪费一条短信）。因此最小动作序列是
 * 三次点击：取图 → 发短信 → 登录，但全程**不切换页面**——
 * 已完成的输入保留在原位，新输入在其下方展开，主按钮只换文案不换位置。
 *
 * 取图后手机号锁定（[locked]）：图与号绑定，改号必须重新取图；
 * 要换号就点「重新开始」解锁重填。
 */
@Composable
private fun LoginSection(
    step: LoginStep,
    phone: String,
    imageData: String?,
    imageAnswer: String,
    smsCode: String,
    loading: Boolean,
    onPhoneChange: (String) -> Unit,
    onImageAnswerChange: (String) -> Unit,
    onSmsCodeChange: (String) -> Unit,
    onFetchCaptcha: () -> Unit,
    onSendSms: () -> Unit,
    onLogin: () -> Unit,
    onRestart: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
        // ---- 手机号：始终可见；取图后锁定 ----
        val phoneLocked = step != LoginStep.PHONE
        QQ3TextField(
            value = phone,
            onValueChange = { onPhoneChange(it.filter { c -> c.isDigit() }.take(11)) },
            label = if (phoneLocked) "手机号（已锁定，重新开始可修改）" else "手机号",
            keyboardType = KeyboardType.Phone,
            locked = phoneLocked,
        )

        // ---- 图片验证码：始终占位，让用户一眼看到完整流程 ----
        // 初始显示预告文案；取图后变成真图；填了手机号但还没取图时占位也显示
        Text(
            "请输入图片中的字符",
            fontSize = 14.sp,
            color = if (step == LoginStep.PHONE) QQ3Colors.InkSecondary else QQ3Colors.Ink,
        )
        CaptchaImageView(
            dataUrl = imageData,
            placeholderHint = when {
                step == LoginStep.PHONE && phone.length != 11 ->
                    "填好手机号后点下方按钮获取图片验证码"
                step == LoginStep.PHONE ->
                    "手机号已填好，点下方按钮获取图片验证码"
                loading && imageData == null ->
                    "正在获取图片验证码…"
                else -> null
            },
        )
        if (step != LoginStep.PHONE) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onFetchCaptcha, enabled = !loading) {
                    Text(if (loading) "取图中…" else "换一张", fontSize = 13.sp, color = QQ3Colors.QQBlue)
                }
            }
            QQ3TextField(
                value = imageAnswer,
                onValueChange = { onImageAnswerChange(it.take(8)) },
                label = "图片验证码",
                // 短信已发出后图片答案已完成使命，锁定避免误改造成困惑
                locked = step == LoginStep.SMS_CODE,
            )
        }

        // ---- 短信验证码：发出短信才出现 ----
        if (step == LoginStep.SMS_CODE) {
            QQ3TextField(
                value = smsCode,
                onValueChange = { onSmsCodeChange(it.filter { c -> c.isDigit() }.take(8)) },
                label = "短信验证码",
                keyboardType = KeyboardType.NumberPassword,
            )
        }

        // ---- 主按钮：位置固定，只换文案与启用条件 ----
        when (step) {
            LoginStep.PHONE -> QQ3PrimaryButton(
                text = if (loading) "获取中…" else "获取图片验证码",
                enabled = phone.length == 11 && !loading,
                onClick = onFetchCaptcha,
            )
            LoginStep.IMAGE -> QQ3PrimaryButton(
                text = if (loading) "发送中…" else "发送短信",
                enabled = imageAnswer.isNotBlank() && !loading,
                onClick = onSendSms,
            )
            LoginStep.SMS_CODE -> QQ3PrimaryButton(
                text = if (loading) "登录中…" else "登录",
                enabled = smsCode.length >= 4 && !loading,
                onClick = onLogin,
            )
        }

        // ---- 重新开始：一旦取图就提供退路（换号/整套重来）----
        if (step != LoginStep.PHONE) {
            TextButton(
                onClick = onRestart,
                enabled = !loading,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text("重新开始", fontSize = 13.sp, color = QQ3Colors.InkSecondary)
            }
        }
    }
}

/** 统一风格的输入框：奶油白底 + 20dp 圆角 + 无边框。 */
@Composable
private fun QQ3TextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    /** 取图后锁定手机号：图片验证码与手机号绑定，改号必须重新取图 */
    locked: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        singleLine = true,
        enabled = !locked,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(QQ3Shapes.Button),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = QQ3Colors.QQBlue,
            unfocusedBorderColor = QQ3Colors.Neutral.copy(alpha = 0.4f),
            focusedContainerColor = QQ3Colors.Card,
            unfocusedContainerColor = QQ3Colors.Card,
            // 锁定态：底色与文字同时变淡，明确传达「这里不能再改了」
            disabledContainerColor = QQ3Colors.CreamSoft,
            disabledBorderColor = QQ3Colors.Neutral.copy(alpha = 0.2f),
            disabledTextColor = QQ3Colors.InkSecondary,
            disabledLabelColor = QQ3Colors.InkSecondary.copy(alpha = 0.6f),
            cursorColor = QQ3Colors.QQBlue,
            focusedLabelColor = QQ3Colors.QQBlue,
            unfocusedLabelColor = QQ3Colors.InkSecondary,
        ),
        modifier = Modifier.fillMaxWidth(),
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
            containerColor = QQ3Colors.QQBlue,
            contentColor = androidx.compose.ui.graphics.Color.White,
            disabledContainerColor = QQ3Colors.CreamSoft,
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
            .background(QQ3Colors.Cream)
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
                    Text("重试", fontSize = 13.sp, color = QQ3Colors.QQBlue)
                }
            } else {
                QQ3PrimaryButton(text = "重试", enabled = true, onClick = onRetry)
                TextButton(onClick = onLogout) {
                    Text("重新登录", fontSize = 13.sp, color = QQ3Colors.QQBlue)
                }
            }
        }
    }
}
