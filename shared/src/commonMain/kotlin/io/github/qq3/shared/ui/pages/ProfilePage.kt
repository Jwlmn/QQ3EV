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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.qq3.shared.RecentCommand
import io.github.qq3.shared.TripStoreStats
import io.github.qq3.shared.Vehicle
import io.github.qq3.shared.VehicleSnapshot
import io.github.qq3.shared.WearNotificationCopy
import io.github.qq3.shared.ui.components.BodyStatusRows
import io.github.qq3.shared.ui.components.IconKind
import io.github.qq3.shared.ui.components.QQ3Icon
import io.github.qq3.shared.ui.components.GlassIconButton
import io.github.qq3.shared.ui.components.HeroGradient
import io.github.qq3.shared.ui.components.QQ3PullRefresh
import io.github.qq3.shared.ui.components.RecentCommandsCard
import io.github.qq3.shared.ui.components.SectionCard
import io.github.qq3.shared.ui.components.ControlPasswordDialog
import io.github.qq3.shared.ui.theme.QQ3Colors
import io.github.qq3.shared.ui.theme.QQ3Shapes
import io.github.qq3.shared.ui.theme.QQ3Spacing
import io.github.qq3.shared.ui.theme.QQ3Type

/** 我的：账号与车辆信息、车身状态、近期指令、本机设置与本地缓存管理。 */
@Composable
fun ProfilePage(
    vehicle: Vehicle?,
    snapshot: VehicleSnapshot?,
    /** 下拉刷新车况进行中 */
    refreshing: Boolean,
    onRefresh: () -> Unit,
    /** 近期指令记录（本地持久化） */
    recentCommands: List<RecentCommand>,
    /** 本地保存的指令总数（卡片只展示最近几条） */
    recentCommandsCount: Int = recentCommands.size,
    nowMillis: Long,
    onClearHistory: () -> Unit,
    /** 点击「近期指令」卡片进入完整列表 */
    onOpenHistory: () -> Unit = {},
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
    /** 毛玻璃特效（内容卡片云母材质）是否开启 */
    glassEnabled: Boolean = false,
    onGlassEnabledChange: (Boolean) -> Unit = {},
    /** 自定义保活通知标题；空表示使用默认文案 */
    wearNotificationTitle: String = "",
    /** 自定义保活通知正文；空表示使用默认文案 */
    wearNotificationText: String = "",
    /** 保存保活通知文案；两项都留空即恢复默认 */
    onWearNotificationCopySave: (title: String, text: String) -> Unit = { _, _ -> },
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
    /** 是否为 debug 构建；用于版本号旁标注 debug / 正式版 */
    isDebugBuild: Boolean = false,
    /** 正在检查 GitHub 更新 */
    updateChecking: Boolean = false,
    onCheckUpdate: () -> Unit = {},
    /** 诊断日志摘要（大小 / 最近写入时间） */
    logSummary: String = "暂无日志",
    /** 导出诊断日志（通过系统分享） */
    onExportLog: () -> Unit = {},
    /** 清除本机诊断日志 */
    onClearLog: () -> Unit = {},
) {
    var confirmLogout by remember { mutableStateOf(false) }
    var confirmClearCache by remember { mutableStateOf(false) }
    var showWearPasswordDialog by remember { mutableStateOf(false) }
    var showWearNotificationDialog by remember { mutableStateOf(false) }
    var showMapKeyDialog by remember { mutableStateOf(false) }
    var confirmClearMapKeys by remember { mutableStateOf(false) }
    var confirmClearLog by remember { mutableStateOf(false) }
    val mapKeysConfigured = tiandituWebKey.isNotBlank() && tiandituAndroidKey.isNotBlank()

    LaunchedEffect(tiandituKeySaveVersion) {
        if (tiandituKeySaveVersion > 0) showMapKeyDialog = false
    }

    QQ3PullRefresh(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .background(QQ3Colors.Canvas),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            HeroGradient {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = QQ3Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Spacer(Modifier.height(QQ3Spacing.sm))
                        Text(
                            "我的",
                            fontSize = QQ3Type.PageTitle,
                            fontWeight = FontWeight.Bold,
                            color = QQ3Colors.Ink,
                        )
                        Text(
                            "账号、车辆与本机设置",
                            fontSize = QQ3Type.Meta,
                            color = QQ3Colors.InkSecondary,
                        )
                    }
                    GlassIconButton(
                        icon = IconKind.Logout,
                        contentDescription = "退出登录",
                        onClick = { confirmLogout = true },
                        tint = QQ3Colors.Danger,
                    )
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = QQ3Spacing.md),
                verticalArrangement = Arrangement.spacedBy(QQ3Spacing.md),
            ) {

        // 原「安全」页的车身状态与近期指令已迁入本页；其余设置分组保持不变。
        SectionCard(title = "当前车辆") {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                // 名称 + 车型合并为两行主/副文字，在线状态放在同一行右侧。
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            vehicle?.name ?: "—",
                            fontSize = QQ3Type.Value,
                            fontWeight = FontWeight.Medium,
                            color = if (vehicle?.name == null) QQ3Colors.InkSecondary else QQ3Colors.Ink,
                        )
                        Text(
                            vehicle?.model ?: "—",
                            fontSize = QQ3Type.Meta,
                            color = QQ3Colors.InkSecondary,
                        )
                    }
                    Text(
                        when (snapshot?.online) {
                            true -> "在线"
                            false -> "离线"
                            null -> "—"
                        },
                        fontSize = QQ3Type.Meta,
                        color = QQ3Colors.InkSecondary,
                    )
                }
                InfoRow("VIN", vehicle?.maskedVin)
                // 累计里程来自车况快照（2026-12-12 从首页顶栏移到这里）。
                InfoRow("累计里程", snapshot?.odometerKm?.let { "${it.toInt()} km" })
            }
        }

        SectionCard(title = "车身状态") {
            if (snapshot == null) {
                Text(
                    "暂未读取到车况",
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.InkSecondary,
                )
            } else {
                BodyStatusRows(snapshot)
            }
        }

        RecentCommandsCard(
            commands = recentCommands,
            totalCount = recentCommandsCount,
            nowMillis = nowMillis,
            onClear = onClearHistory,
            onOpenAll = onOpenHistory,
        )

        SectionCard(title = "安全与互联") {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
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
                                "已开启：打开或返回时需验证"
                            } else {
                                "使用指纹、面容或锁屏密码解锁 App"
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

                Hairline()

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
                            "手环 / 手表远控",
                            fontSize = QQ3Type.Value,
                            fontWeight = FontWeight.Medium,
                            color = QQ3Colors.Ink,
                        )
                        Text(
                            "保持连接，在设备上查看电量并控制车辆",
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

                ActionRow(
                    icon = IconKind.Info,
                    title = "通知文案",
                    subtitle = "自定义常驻通知的标题和正文",
                    onClick = { showWearNotificationDialog = true },
                )

                Hairline()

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
                                "已加密保存在手机，仅用于寻车"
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
                    "开启应用锁后，手环 / 手表发来的请求需先在手机上解锁。",
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.InkSecondary,
                )
            }
        }

        // 显示效果只有这一个开关，单独成卡，方便日后加入其它外观项。
        SectionCard(title = "显示") {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QQ3Icon(IconKind.Settings, QQ3Colors.Accent, size = 20.dp)
                Spacer(Modifier.size(QQ3Spacing.sm))
                Column(Modifier.weight(1f)) {
                    Text(
                        "毛玻璃特效",
                        fontSize = QQ3Type.Value,
                        fontWeight = FontWeight.Medium,
                        color = QQ3Colors.Ink,
                    )
                    Text(
                        if (glassEnabled) {
                            "已开启：卡片为云母材质，会略增耗电"
                        } else {
                            "卡片透出背景冷暖色；会增加渲染负担，滚动可能变卡"
                        },
                        fontSize = QQ3Type.Meta,
                        color = QQ3Colors.InkSecondary,
                    )
                }
                Switch(
                    checked = glassEnabled,
                    onCheckedChange = onGlassEnabledChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = QQ3Colors.Accent,
                    ),
                )
            }
        }

        // 地图与缓存都是「本机设置 / 数据」：把只读状态压成副标题或一行摘要，
        // 只保留真正可点的入口，避免每项各占一张卡。
        SectionCard(title = "地图与本地缓存") {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                ActionRow(
                    icon = IconKind.Location,
                    title = if (mapKeysConfigured) "修改地图密钥" else "配置地图密钥",
                    subtitle = "浏览器端：${if (tiandituWebKey.isNotBlank()) "已配置" else "未配置"}" +
                        " · Android 平台：${if (tiandituAndroidKey.isNotBlank()) "已配置" else "未配置"}",
                    onClick = {
                        onTiandituKeyErrorClear()
                        showMapKeyDialog = true
                    },
                )
                if (mapKeysConfigured) {
                    ActionRow(
                        icon = IconKind.Refresh,
                        title = "清除地图密钥",
                        onClick = { confirmClearMapKeys = true },
                        danger = true,
                    )
                }

                Hairline()

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = QQ3Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QQ3Icon(IconKind.Info, QQ3Colors.Accent, size = 20.dp)
                    Spacer(Modifier.size(QQ3Spacing.sm))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "本地缓存",
                            fontSize = QQ3Type.Value,
                            fontWeight = FontWeight.Medium,
                            color = QQ3Colors.Ink,
                        )
                        Text(
                            cacheSummary(cacheStats),
                            fontSize = QQ3Type.Meta,
                            color = QQ3Colors.InkSecondary,
                        )
                    }
                }

                ActionRow(
                    icon = IconKind.Refresh,
                    title = "清除缓存",
                    subtitle = "删除本机行程与地点记录，不影响账号",
                    onClick = { confirmClearCache = true },
                    danger = true,
                )
            }
        }

        SectionCard(title = "诊断日志") {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = QQ3Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QQ3Icon(IconKind.Info, QQ3Colors.Accent, size = 20.dp)
                    Spacer(Modifier.size(QQ3Spacing.sm))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "本机诊断日志",
                            fontSize = QQ3Type.Value,
                            fontWeight = FontWeight.Medium,
                            color = QQ3Colors.Ink,
                        )
                        Text(
                            logSummary,
                            fontSize = QQ3Type.Meta,
                            color = QQ3Colors.InkSecondary,
                        )
                    }
                }

                Text(
                    "排查问题时：先清除日志 → 复现问题 → 导出日志。" +
                        "日志仅保存在本机，不包含 token、VIN、密码等敏感信息。",
                    fontSize = QQ3Type.Meta,
                    color = QQ3Colors.InkSecondary,
                )

                ActionRow(
                    icon = IconKind.Info,
                    title = "导出日志",
                    subtitle = "通过系统分享发送日志文件",
                    onClick = onExportLog,
                )

                ActionRow(
                    icon = IconKind.Refresh,
                    title = "清除日志",
                    subtitle = "删除本机保存的全部诊断日志",
                    onClick = { confirmClearLog = true },
                    danger = true,
                )
            }
        }

        SectionCard(title = "关于") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = QQ3Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "奇瑞QQ3",
                        fontSize = QQ3Type.Value,
                        fontWeight = FontWeight.Medium,
                        color = QQ3Colors.Ink,
                    )
                    Text(
                        "版本 ${appVersion ?: "—"} · ${if (isDebugBuild) "debug" else "正式版"}",
                        fontSize = QQ3Type.Meta,
                        color = QQ3Colors.InkSecondary,
                    )
                }
                TextButton(onClick = { if (!updateChecking) onCheckUpdate() }) {
                    Text(if (updateChecking) "检查更新中…" else "检查更新")
                }
            }
        }

        Spacer(Modifier.height(QQ3Spacing.lg))
        }
        }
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

    if (showWearNotificationDialog) {
        WearNotificationDialog(
            initialTitle = wearNotificationTitle,
            initialText = wearNotificationText,
            onSave = { title, text ->
                showWearNotificationDialog = false
                onWearNotificationCopySave(title, text)
            },
            onDismiss = { showWearNotificationDialog = false },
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

    if (confirmClearLog) {
        AlertDialog(
            onDismissRequest = { confirmClearLog = false },
            title = { Text("清除诊断日志？") },
            text = { Text("将删除本机保存的全部诊断日志。建议先复现问题再导出，清除后无法找回。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearLog = false
                    onClearLog()
                }) { Text("清除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearLog = false }) { Text("取消") }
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

/**
 * 保活通知文案编辑弹窗：输入框直接填入当前生效的文案（未自定义时为默认文案），
 * 清空后保存即恢复默认。与默认相同的内容由保存方归一为「未自定义」。
 */
@Composable
private fun WearNotificationDialog(
    initialTitle: String,
    initialText: String,
    onSave: (title: String, text: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle.ifBlank { WearNotificationCopy.DEFAULT_TITLE }) }
    var text by remember { mutableStateOf(initialText.ifBlank { WearNotificationCopy.DEFAULT_TEXT }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义通知文案") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(QQ3Spacing.sm)) {
                Text(
                    "显示在手环 / 手表远控的常驻通知里；清空后保存即恢复默认文案。",
                    fontSize = QQ3Type.Label,
                    color = QQ3Colors.InkSecondary,
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(WearNotificationCopy.MAX_TITLE_LENGTH) },
                    label = {
                        Text(
                            "标题 · ${title.length}/${WearNotificationCopy.MAX_TITLE_LENGTH}",
                            fontSize = QQ3Type.Label,
                        )
                    },
                    singleLine = true,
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
                    value = text,
                    onValueChange = { text = it.take(WearNotificationCopy.MAX_TEXT_LENGTH) },
                    label = {
                        Text(
                            "正文 · ${text.length}/${WearNotificationCopy.MAX_TEXT_LENGTH}",
                            fontSize = QQ3Type.Label,
                        )
                    },
                    maxLines = 2,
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
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title.trim(), text.trim()) }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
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

/** 卡内分组发丝线：只表达「换了性质」，不额外增加上下留白（由 Column 间距负责）。 */
@Composable
private fun Hairline() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(QQ3Colors.SurfaceMuted),
    )
}

/** 缓存统计压成一行摘要，替代原来的三行只读明细。 */
private fun cacheSummary(stats: TripStoreStats?): String {
    if (stats == null) return "—"
    val range = stats.earliestDay?.let { from ->
        stats.latestDay?.let { to -> "$from ~ $to" }
    } ?: "暂无数据"
    return "${stats.tripCount} 条行程 · ${stats.placeCount} 个地点 · $range"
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
