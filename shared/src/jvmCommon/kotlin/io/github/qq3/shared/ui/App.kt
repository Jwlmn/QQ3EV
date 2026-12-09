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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.CommandOutcome
import io.github.qq3.shared.ControlAction
import io.github.qq3.shared.QQ3Repository
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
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
    val scope = rememberCoroutineScope()

    var snapshot by remember { mutableStateOf<VehicleSnapshot?>(null) }
    var vehicle by remember { mutableStateOf<Vehicle?>(null) }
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

    /**
     * 取一张新的图片验证码。
     *
     * 注意：服务端每次调用都会生成**新图**，且绑定当前 client 的 WAF cookie，
     * 所以「换一张」必须复用同一个 repo 实例，不能新建。
     */
    fun fetchCaptcha() {
        // 前置校验：手机号必须是 11 位数字。
        // 之前缺这层保护，空号码会直连服务端并抛 IllegalArgumentException。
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

    fun refresh() {
        val v = vehicle ?: return
        scope.launch {
            loading = true
            message = null
            try {
                val s = withContext(Dispatchers.IO) { repo.readSnapshot(v.vin) }
                snapshot = s
            } catch (e: Exception) {
                message = "读取车况失败：${e.message ?: e::class.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    fun loadVehicle() {
        scope.launch {
            loading = true
            try {
                val cars = withContext(Dispatchers.IO) { repo.discoverVehicles() }
                val car = cars.firstOrNull { it.isDefault } ?: cars.firstOrNull()
                if (car == null) {
                    message = "未发现车辆。授权账号需手工提供 VIN。"
                } else {
                    vehicle = car
                    val s = withContext(Dispatchers.IO) { repo.readSnapshot(car.vin) }
                    snapshot = s
                }
            } catch (e: Exception) {
                message = "加载失败：${e.message ?: e::class.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    // 首次进入已登录状态时自动加载
    if (loggedIn && vehicle == null && !loading) {
        loadVehicle()
    }

    fun doAction(action: ControlAction) {
        val v = vehicle ?: return
        scope.launch {
            busy = true
            message = null
            try {
                val outcome = withContext(Dispatchers.IO) { repo.submit(v.vin, action) }
                message = when (outcome) {
                    is CommandOutcome.Success -> "${action.label}：执行成功"
                    is CommandOutcome.Pending -> "${action.label}：已受理，回执超时（结果未知，请勿重复操作）"
                    is CommandOutcome.Failed -> "${action.label}：失败 — ${outcome.reason}"
                    is CommandOutcome.Uncertain -> "${action.label}：结果不确定（${outcome.message}），请稍后刷新车况确认"
                }
                // 只有明确成功才刷新；不确定时刷新反而误导
                if (outcome is CommandOutcome.Success) {
                    val s = withContext(Dispatchers.IO) { repo.readSnapshot(v.vin) }
                    snapshot = s
                }
            } catch (e: Exception) {
                message = "${action.label}：${e.message ?: e::class.simpleName}"
            } finally {
                busy = false
            }
        }
    }

    Scaffold { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("奇瑞 QQ3 EV", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    vehicle?.let {
                        Text(
                            "${it.model ?: it.name ?: "QQ3"}  ${it.maskedVin}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (loggedIn) {
                    TextButton(onClick = { refresh() }, enabled = !loading) { Text("刷新") }
                    TextButton(onClick = {
                        repo.clearSession()
                        loggedIn = false
                        vehicle = null
                        snapshot = null
                        step = LoginStep.PHONE
                        phone = ""
                    }) { Text("退出") }
                }
            }

            if (!loggedIn) {
                // ---------- 登录 ----------
                when (step) {
                    LoginStep.PHONE -> {
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it.filter { c -> c.isDigit() }.take(11) },
                            label = { Text("手机号") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = { fetchCaptcha() },
                            enabled = phone.length == 11 && !loading,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("获取图片验证码") }
                    }

                    LoginStep.IMAGE -> {
                        Text("请输入图片中的字符", fontSize = 14.sp)

                        // 验证码图片本体
                        CaptchaImageView(dataUrl = imageData)

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                onClick = { fetchCaptcha() },
                                enabled = !loading,
                            ) { Text("换一张", fontSize = 13.sp) }
                        }

                        OutlinedTextField(
                            value = imageAnswer,
                            onValueChange = { imageAnswer = it.take(8) },
                            label = { Text("图片验证码") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    loading = true
                                    message = null
                                    try {
                                        withContext(Dispatchers.IO) {
                                            repo.sendSms(phone, imageAnswer)
                                        }
                                        step = LoginStep.SMS_CODE
                                        message = "短信已发送"
                                    } catch (e: Exception) {
                                        message = "发送失败：${e.message ?: e::class.simpleName}"
                                    } finally {
                                        loading = false
                                    }
                                }
                            },
                            enabled = imageAnswer.isNotBlank() && !loading,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("发送短信") }
                    }

                    LoginStep.SMS_CODE -> {
                        OutlinedTextField(
                            value = smsCode,
                            onValueChange = { smsCode = it.filter { c -> c.isDigit() }.take(8) },
                            label = { Text("短信验证码") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    loading = true
                                    message = null
                                    try {
                                        withContext(Dispatchers.IO) { repo.loginWithSms(phone, smsCode) }
                                        loggedIn = true
                                        loadVehicle()
                                    } catch (e: Exception) {
                                        message = "登录失败：${e.message ?: e::class.simpleName}"
                                    } finally {
                                        loading = false
                                    }
                                }
                            },
                            enabled = smsCode.length >= 4 && !loading,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("登录") }
                    }
                }
            } else {
                // ---------- 已登录 ----------
                if (loading && snapshot == null) {
                    Row(
                        Modifier.fillMaxWidth().height(120.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.width(12.dp))
                        Text("读取车况…")
                    }
                }

                snapshot?.let {
                    BatteryCard(it)
                    StatusCard(it)
                    ControlPanel(
                        enabled = vehicle != null,
                        busy = busy,
                        online = it.online,
                        onAction = { action -> doAction(action) },
                    )
                }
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
