package io.github.qq3.shared.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.qq3.shared.TripStoreStats
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.PageTopBar
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.PageTitle
import io.github.qq3.shared.ui.components.SectionCard
import io.github.qq3.shared.ui.components.ControlPasswordDialog
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/** 我的：账号与车辆信息、本地缓存管理、标题栏退出按钮。 */
@Composable
fun ProfilePage(
    vehicle: Vehicle?,
    snapshot: VehicleSnapshot?,
    /** 行程本地缓存统计；null 表示未启用本地库 */
    cacheStats: TripStoreStats?,
    onClearCache: () -> Unit,
    onLogout: () -> Unit,
    /** 应用锁（指纹/面容/锁屏密码）是否已开启 */
    appLockEnabled: Boolean = false,
    /** 正在等待系统验证（开启/关闭过程中禁用开关，避免重复弹窗） */
    appLockBusy: Boolean = false,
    onAppLockChange: (Boolean) -> Unit = {},
    /** 手环 / 手表远控桥接是否开启 */
    wearRemoteEnabled: Boolean = false,
    /** 手机端是否已加密保存手环 / 手表寻车用的控制密码 */
    wearPasswordSaved: Boolean = false,
    onWearRemoteChange: (Boolean) -> Unit = {},
    onWearPasswordSave: (String) -> Unit = {},
    onWearPasswordClear: () -> Unit = {},
    /** 天地图浏览器端 Key（WebView 地图）；空表示未配置 */
    tiandituWebKey: String = "",
    /** 天地图 Android 平台 Key（逆地理编码）；空表示未配置 */
    tiandituAndroidKey: String = "",
    onTiandituKeysSave: (webKey: String, androidKey: String) -> Unit = { _, _ -> },
    onTiandituKeysClear: () -> Unit = {},
    /** 正在请求天地图接口验证 Key */
    tiandituKeyValidating: Boolean = false,
    /** 天地图 Key 验证失败原因；null 表示无错误 */
    tiandituKeyError: String? = null,
    /** 验证并保存成功的递增序号，用于关闭弹窗 */
    tiandituKeySaveVersion: Int = 0,
    onTiandituKeyErrorClear: () -> Unit = {},
    /** 当前安装包版本号；null 表示读取失败 */
    appVersion: String? = null,
    /** 正在检查 GitHub 更新 */
    updateChecking: Boolean = false,
    onCheckUpdate: () -> Unit = {},
) {
    var confirmLogout by remember { mutableStateOf(false) }
    var confirmClearCache by remember { mutableStateOf(false) }
    var showWearPasswordDialog by remember { mutableStateOf(false) }
    var showMapKeyDialog by remember { mutableStateOf(false) }
    var confirmClearMapKeys by remember { mutableStateOf(false) }
    val mapKeysConfigured = tiandituWebKey.isNotBlank() && tiandituAndroidKey.isNotBlank()

    LaunchedEffect(tiandituKeySaveVersion) {
        if (tiandituKeySaveVersion > 0) showMapKeyDialog = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(QQ3Colors.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = QQ3Spacing.md),
        verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
    ) {
        // 退出登录收进标题右侧：原来的「账号」卡片占一整张卡高度，
        // 页面内容已超出一屏，压缩为标题右侧一个图标按钮。
        // 用 Box 叠加而不是并排 Row：PageTitle 自带 16dp 上留白，
        // 并排会让标题比控制页下移，两页切换时标题不齐。
        Box(Modifier.fillMaxWidth()) {
            // PageTitle 自带 16dp 上留白，这里不再另加 Spacer——
            // 否则本页标题会比控制页低 16dp，两页并排切看会明显不齐。
            PageTitle("我的")
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    // 48dp 触控区与 20sp 标题文字垂直居中（文字高约 24dp）
                    .padding(top = QQ3Spacing.xs)
                    .size(48.dp)
                    .clip(RoundedCornerShape(QQ3Shapes.Small))
                    .clickable(role = Role.Button, onClickLabel = "退出登录") {
                        confirmLogout = true
                    }
                    .semantics { contentDescription = "退出登录" },
                contentAlignment = Alignment.Center,
            ) {
                QQ3Icon(IconKind.Logout, QQ3Colors.Danger, size = 22.dp)
            }
        }

        SectionCard(title = "当前车辆") {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                InfoRow("名称", vehicle?.name)
                InfoRow("车型", vehicle?.model)
                InfoRow("VIN", vehicle?.maskedVin)
                // 累计里程来自车况快照（2026-12-12 从首页顶栏移到这里）。
                // 本页不主动拉车况，这里是最后一次读到的值，可能不是最新的。
                InfoRow("累计里程", snapshot?.odometerKm?.let { "${it.toInt()} km" })
                InfoRow(
                    "在线状态",
                    when (snapshot?.online) {
                        true -> "在线"
                        false -> "离线"
                        null -> null
                    },
                )
            }
        }

        SectionCard(title = "安全") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = QQ3Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QQ3Icon(IconKind.Lock, QQ3Colors.Accent, size = 20.dp)
                Spacer(Modifier.size(QQ3Spacing.sm))
                Column(Modifier.weight(1f)) {
                    Text(
                        "应用锁",
                        fontSize = QQ3Type.Value,
                        fontWeight = FontWeight.Medium,
                        color = QQ3Colors.Ink,
                    )
                    Text(
                        if (appLockEnabled) {
                            "已开启：每次打开或从后台返回都需验证"
                        } else {
                            "开启后使用指纹、面容或锁屏密码解锁 App"
                        },
                        fontSize = QQ3Type.Meta,
                        color = QQ3Colors.InkSecondary,
                    )
                }
                Switch(
                    checked = appLockEnabled,
                    onCheckedChange = onAppLockChange,
                    enabled = !appLockBusy,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = QQ3Colors.Accent,
                    ),
                )
            }
        }

        SectionCard(title = "手环 / 手表远控") {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = QQ3Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QQ3Icon(IconKind.Car, QQ3Colors.Accent, size = 20.dp)
                    Spacer(Modifier.size(QQ3Spacing.sm))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "手环 / 手表",
                            fontSize = QQ3Type.Value,
                            fontWeight = FontWeight.Medium,
                            color = QQ3Colors.Ink,
                        )
                        Text(
                            "开启后保持连接，可在手环 / 手表上查看电量/续航并控制车辆",
                            fontSize = QQ3Type.Meta,
                            color = QQ3Colors.InkSecondary,
                        )
                    }
                    Switch(
                        checked = wearRemoteEnabled,
                        onCheckedChange = onWearRemoteChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = QQ3Colors.Accent,
                        ),
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QQ3Icon(IconKind.Lock, QQ3Colors.Accent, size = 20.dp)
                    Spacer(Modifier.size(QQ3Spacing.sm))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "控制密码",
                            fontSize = QQ3Type.Value,
                            fontWeight = FontWeight.Medium,
                            color = QQ3Colors.Ink,
                        )
                        Text(
                            if (wearPasswordSaved) {
                                "已加密保存在手机，仅用于手环 / 手表寻车"
                            } else {
                                "未保存，手环 / 手表寻车会失败"
                            },
                            fontSize = QQ3Type.Meta,
                            color = QQ3Colors.InkSecondary,
                        )
                    }
                    TextButton(onClick = { showWearPasswordDialog = true }) {
                        Text(if (wearPasswordSaved) "修改" else "设置")
                    }
                    if (wearPasswordSaved) {
                        TextButton(onClick = onWearPasswordClear) { Text("清除") }
                    }
                }

                Text(
                    "开启应用锁时，手环 / 手表发来的请求需先在手机上解锁；" +
                        "设备端不会拿到控制密码或车云会话。",
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.InkSecondary,
                )
            }
        }

        SectionCard(title = "地图") {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                InfoRow("浏览器端 Key", if (tiandituWebKey.isNotBlank()) "已配置" else "未配置")
                InfoRow("Android 平台 Key", if (tiandituAndroidKey.isNotBlank()) "已配置" else "未配置")
                ActionRow(
                    icon = IconKind.Location,
                    title = if (mapKeysConfigured) "修改地图密钥" else "配置地图密钥",
                    subtitle = "用于地图显示与起终点地名反查",
                    onClick = {
                        onTiandituKeyErrorClear()
                        showMapKeyDialog = true
                    },
                )
                if (mapKeysConfigured) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(QQ3Colors.SurfaceMuted),
                    )
                    ActionRow(
                        icon = IconKind.Refresh,
                        title = "清除地图密钥",
                        subtitle = "清除后地图与地名反查不可用",
                        onClick = { confirmClearMapKeys = true },
                        danger = true,
                    )
                }
                Text(
                    "在天地图控制台分别申请「浏览器端」和「Android 平台」类型的 Key，" +
                        "两者不能互换；密钥只保存在本机。",
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.InkSecondary,
                )
            }
        }

        // 「缓存统计」与「清除缓存」合成一张卡：两者是同一件事的两面
        // （先看占了多少，再决定清不清），拆成两张卡时标题「本地缓存」
        // 悬在中间，归属含糊。
        SectionCard(title = "本地缓存") {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                InfoRow("行程记录", cacheStats?.let { "${it.tripCount} 条" })
                InfoRow("地点缓存", cacheStats?.let { "${it.placeCount} 个" })
                InfoRow(
                    "时间范围",
                    cacheStats?.let { stats ->
                        val from = stats.earliestDay
                        val to = stats.latestDay
                        if (from != null && to != null) "$from ~ $to" else "暂无数据"
                    },
                )
                // 分隔线：上面是只读统计，下面是可点操作，
                // 一条发丝线比多一层内边距更能表达「换了性质」。
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = QQ3Spacing.xs)
                        .height(1.dp)
                        .background(QQ3Colors.SurfaceMuted),
                )
                ActionRow(
                    icon = IconKind.Refresh,
                    title = "清除缓存",
                    subtitle = "删除本机保存的行程与地点记录，不影响账号",
                    onClick = { confirmClearCache = true },
                    danger = true,
                )
            }
        }

        SectionCard(title = "关于") {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                InfoRow("应用名称", "奇瑞QQ3")
                InfoRow("版本", appVersion)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = QQ3Spacing.xs)
                        .height(1.dp)
                        .background(QQ3Colors.SurfaceMuted),
                )
                ActionRow(
                    icon = IconKind.Refresh,
                    title = if (updateChecking) "检查更新中…" else "检查更新",
                    onClick = { if (!updateChecking) onCheckUpdate() },
                )
            }
        }

        // 尾部不留白，理由同 ControlPage。
    }

    if (confirmClearCache) {
        AlertDialog(
            onDismissRequest = { confirmClearCache = false },
            title = { Text("清除本地缓存？") },
            text = {
                Text(
                    "将删除本机保存的全部行程轨迹与地点记录。" +
                        "厂商只保留最近 7 天，清除后更早的历史将无法找回。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearCache = false
                    onClearCache()
                }) { Text("清除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCache = false }) { Text("取消") }
            },
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("确认退出登录？") },
            text = { Text("本地会话将被清除，下次需要重新走短信验证码登录。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    onLogout()
                }) { Text("退出") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("取消") }
            },
        )
    }

    if (showWearPasswordDialog) {
        ControlPasswordDialog(
            title = "设置手环 / 手表控制密码",
            warning = "控制密码会用 Android Keystore 加密保存在手机，仅用于手环 / 手表发起寻车；设备端不会拿到密码明文。",
            busy = false,
            onSubmit = { password ->
                showWearPasswordDialog = false
                onWearPasswordSave(password)
            },
            onDismiss = { showWearPasswordDialog = false },
        )
    }

    if (showMapKeyDialog) {
        TiandituKeyDialog(
            initialWebKey = tiandituWebKey,
            initialAndroidKey = tiandituAndroidKey,
            busy = tiandituKeyValidating,
            error = tiandituKeyError,
            onSave = { webKey, androidKey ->
                onTiandituKeysSave(webKey, androidKey)
            },
            onDismiss = {
                if (!tiandituKeyValidating) {
                    showMapKeyDialog = false
                    onTiandituKeyErrorClear()
                }
            },
        )
    }

    if (confirmClearMapKeys) {
        AlertDialog(
            onDismissRequest = { confirmClearMapKeys = false },
            title = { Text("清除地图密钥？") },
            text = { Text("清除后地图与起终点地名反查将不可用，直到重新填写。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearMapKeys = false
                    onTiandituKeysClear()
                }) { Text("清除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearMapKeys = false }) { Text("取消") }
            },
        )
    }
}

/** 天地图双 Key 输入弹窗：掩码显示，两个都填写后才允许保存。 */
@Composable
private fun TiandituKeyDialog(
    initialWebKey: String,
    initialAndroidKey: String,
    busy: Boolean,
    error: String?,
    onSave: (webKey: String, androidKey: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var webKey by remember { mutableStateOf(initialWebKey) }
    var androidKey by remember { mutableStateOf(initialAndroidKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("配置天地图密钥") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                Text(
                    "浏览器端 Key 用于地图显示，Android 平台 Key 用于起终点地名反查。",
                    fontSize = QQ3Type.Label,
                    color = QQ3Colors.InkSecondary,
                )
                OutlinedTextField(
                    value = webKey,
                    onValueChange = { webKey = it.take(64) },
                    label = { Text("浏览器端 Key", fontSize = QQ3Type.Label) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(QQ3Shapes.Button),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = QQ3Colors.Accent,
                        unfocusedBorderColor = QQ3Colors.Neutral.copy(alpha = 0.4f),
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        cursorColor = QQ3Colors.Accent,
                        focusedLabelColor = QQ3Colors.Accent,
                        unfocusedLabelColor = QQ3Colors.InkSecondary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = androidKey,
                    onValueChange = { androidKey = it.take(64) },
                    label = { Text("Android 平台 Key", fontSize = QQ3Type.Label) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(QQ3Shapes.Button),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = QQ3Colors.Accent,
                        unfocusedBorderColor = QQ3Colors.Neutral.copy(alpha = 0.4f),
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        cursorColor = QQ3Colors.Accent,
                        focusedLabelColor = QQ3Colors.Accent,
                        unfocusedLabelColor = QQ3Colors.InkSecondary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Text(it, fontSize = QQ3Type.Value, color = QQ3Colors.Danger)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(webKey.trim(), androidKey.trim()) },
                enabled = webKey.isNotBlank() && androidKey.isNotBlank() && !busy,
            ) { Text(if (busy) "验证中…" else "验证并保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") }
        },
    )
}

@Composable
private fun InfoRow(label: String, value: String?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = QQ3Type.Label, color = QQ3Colors.InkSecondary)
        Spacer(Modifier.weight(1f))
        Text(
            value ?: "—",
            fontSize = QQ3Type.Value,
            fontWeight = FontWeight.Medium,
            color = if (value == null) QQ3Colors.InkSecondary else QQ3Colors.Ink,
        )
    }
}

/**
 * 卡内的操作行：图标 + 标题 + 副标题 + 右箭头，整行可点。
 *
 * 为什么不带卡片容器：它现在总是嵌在 [SectionCard] 里（标题在卡内顶部），
 * 自己再画一层卡片会变成卡套卡。原来独立的 `ActionCard` 承担了「容器 + 内容」
 * 两件事，标题进卡后这两件事必须拆开。
 *
 * 点击区域覆盖整行（含 [QQ3Spacing.md] 内边距），高度约 56dp，
 * 高于 48dp 的无障碍下限；不用整张卡可点是因为卡里还有不可点的数据行。
 */
@Composable
private fun ActionRow(
    icon: IconKind,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(QQ3Shapes.Small))
            .clickable(onClick = onClick)
            .padding(vertical = QQ3Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QQ3Icon(
            icon,
            if (danger) QQ3Colors.Danger else QQ3Colors.Accent,
            size = 20.dp,
        )
        Spacer(Modifier.size(QQ3Spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = QQ3Type.Value,
                fontWeight = FontWeight.Medium,
                color = if (danger) QQ3Colors.Danger else QQ3Colors.Ink,
            )
            subtitle?.let {
                Text(it, fontSize = QQ3Type.Meta, color = QQ3Colors.InkSecondary)
            }
        }
        QQ3Icon(IconKind.ChevronRight, QQ3Colors.Neutral, size = 18.dp)
    }
}
