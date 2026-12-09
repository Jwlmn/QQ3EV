package io.github.qq3.shared.ui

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import io.github.qq3.shared.CaptchaImage
import io.github.qq3.shared.CommandOutcome
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.QQ3Repository
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.Scene
import io.github.qq3.shared.ui.theme.QQ3Theme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 登录步骤：QQ 登录是"取图 → 发短信 → 输码"三步，必须同一实例。 */
private enum class LoginStep { PHONE, IMAGE, SMS_CODE }

/**
 * 把底层异常翻译成用户能看懂的提示。
 *
 * SDK 内部用 `require(...)` 做参数校验，抛出的消息是
 * "Failed requirement." 这类无意义文本，直接展示会让人困惑。
 */
private fun friendlyError(e: Throwable): String {
    val raw = e.message.orEmpty()
    return when {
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
fun App(repo: QQ3Repository) {
    QQ3Theme {
        AppContent(repo)
    }
}

@Composable
private fun AppContent(repo: QQ3Repository) {
    val scope = rememberCoroutineScope()

    var snapshot by remember { mutableStateOf<VehicleSnapshot?>(null) }
    var vehicle by remember { mutableStateOf<Vehicle?>(null) }
    var carImage by remember { mutableStateOf<ByteArray?>(null) }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var loggedIn by remember { mutableStateOf(repo.restore()) }

    // 登录态
    var step by remember { mutableStateOf(LoginStep.PHONE) }
    var phone by remember { mutableStateOf("") }
    var imageData by remember { mutableStateOf<String?>(null) }
    var imageAnswer by remember { mutableStateOf("") }
    var smsCode by remember { mutableStateOf("") }

    /** 取一张新的图片验证码。每次调用服务端都会生成新图，且绑定当前会话 cookie。 */
    fun fetchCaptcha() {
        if (phone.length != 11) {
            message = "请输入 11 位手机号"
            return
        }
        scope.launch {
            loading = true
            message = null
            try {
                val data = withContext(Dispatchers.IO) { repo.fetchImageChallenge(phone) }
                imageData = data
                imageAnswer = ""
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

    fun loadVehicle() {
        scope.launch {
            loading = true
            message = null
            try {
                val cars = withContext(Dispatchers.IO) { repo.discoverVehicles() }
                val car = cars.firstOrNull { it.isDefault } ?: cars.firstOrNull()
                if (car == null) {
                    message = "未发现车辆。授权账号需手工提供 VIN。"
                } else {
                    vehicle = car
                    loadCarImage(car.imageUrl)
                    snapshot = withContext(Dispatchers.IO) { repo.readSnapshot(car.vin) }
                }
            } catch (e: Exception) {
                message = "加载失败：${friendlyError(e)}"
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
                snapshot = withContext(Dispatchers.IO) { repo.readSnapshot(v.vin) }
            } catch (e: Exception) {
                message = "读取车况失败：${friendlyError(e)}"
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
                        is CommandOutcome.Failed -> "${action.label}：失败 — ${outcome.reason}"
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
                                is CommandOutcome.Failed -> outcome.reason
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

    // 首次进入已登录状态时自动加载
    if (loggedIn && vehicle == null && !loading) {
        loadVehicle()
    }

    Scaffold { padding ->
        if (loggedIn && vehicle != null && snapshot != null) {
            // ---------- 主页 ----------
            Column(Modifier.fillMaxSize().padding(padding)) {
                VehicleHome(
                    vehicle = vehicle!!,
                    snapshot = snapshot!!,
                    carImageBytes = carImage,
                    busy = busy,
                    loading = loading,
                    message = message,
                    nowMillis = System.currentTimeMillis(),
                    onRefresh = { refresh() },
                    onLogout = {
                        repo.clearSession()
                        loggedIn = false
                        vehicle = null
                        snapshot = null
                        carImage = null
                        step = LoginStep.PHONE
                        phone = ""
                    },
                    onScene = { runScene(it) },
                    onAction = { runAction(it) },
                )
            }
        } else {
            // ---------- 登录 / 加载中 ----------
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("奇瑞 QQ3 EV", fontSize = 22.sp)
                Spacer(Modifier.height(4.dp))

                if (loggedIn && loading) {
                    Row(
                        Modifier.fillMaxWidth().height(160.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.width(12.dp))
                        Text("读取车况…")
                    }
                } else {
                    LoginSection(
                        step = step,
                        phone = phone,
                        imageData = imageData,
                        imageAnswer = imageAnswer,
                        smsCode = smsCode,
                        loading = loading,
                        onPhoneChange = { phone = it },
                        onImageAnswerChange = { imageAnswer = it },
                        onSmsCodeChange = { smsCode = it },
                        onFetchCaptcha = { fetchCaptcha() },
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
                                    loggedIn = true
                                    loadVehicle()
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

                Text(
                    "非官方客户端 · 仅用于本人车辆 · 控制指令不会自动重发",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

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
) {
    when (step) {
        LoginStep.PHONE -> {
            OutlinedTextField(
                value = phone,
                onValueChange = { onPhoneChange(it.filter { c -> c.isDigit() }.take(11)) },
                label = { Text("手机号") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = onFetchCaptcha,
                enabled = phone.length == 11 && !loading,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("获取图片验证码") }
        }

        LoginStep.IMAGE -> {
            Text("请输入图片中的字符", fontSize = 14.sp)
            CaptchaImageView(dataUrl = imageData)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onFetchCaptcha, enabled = !loading) {
                    Text("换一张", fontSize = 13.sp)
                }
            }
            OutlinedTextField(
                value = imageAnswer,
                onValueChange = { onImageAnswerChange(it.take(8)) },
                label = { Text("图片验证码") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = onSendSms,
                enabled = imageAnswer.isNotBlank() && !loading,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("发送短信") }
        }

        LoginStep.SMS_CODE -> {
            OutlinedTextField(
                value = smsCode,
                onValueChange = { onSmsCodeChange(it.filter { c -> c.isDigit() }.take(8)) },
                label = { Text("短信验证码") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = onLogin,
                enabled = smsCode.length >= 4 && !loading,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("登录") }
        }
    }
}
