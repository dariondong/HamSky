package dev.dariondong.hamsky.ui.screens

import android.Manifest
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.dariondong.hamsky.BuildConfig
import dev.dariondong.hamsky.data.NotifyScope
import dev.dariondong.hamsky.data.SettingsStore
import dev.dariondong.hamsky.DeskClockActivity
import dev.dariondong.hamsky.data.UserSettings
import dev.dariondong.hamsky.ui.UiState
import dev.dariondong.hamsky.ui.components.ProfileAvatar
import dev.dariondong.hamsky.ui.components.QqTag
import dev.dariondong.hamsky.ui.components.SectionHeader
import dev.dariondong.hamsky.ui.components.SoftCard
import dev.dariondong.hamsky.ui.theme.QqAmber
import dev.dariondong.hamsky.ui.theme.QqBlue
import dev.dariondong.hamsky.ui.theme.QqGreen
import dev.dariondong.hamsky.ui.theme.QqRed
import dev.dariondong.hamsky.util.AvatarStore
import dev.dariondong.hamsky.util.PermissionSnapshot
import dev.dariondong.hamsky.util.dateTimeText
import dev.dariondong.hamsky.util.fetchCurrentLocation
import dev.dariondong.hamsky.util.hasLocationPermission
import dev.dariondong.hamsky.util.latLonToMaidenhead
import dev.dariondong.hamsky.util.maidenheadToLatLon
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun MeScreen(
    ui: UiState,
    permissions: PermissionSnapshot,
    onRefresh: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onSetNotifyEnabled: (Boolean) -> Unit,
    onSetNotifyAtStart: (Boolean) -> Unit,
    onSetNotifyActivity: (Boolean) -> Unit,
    onSetLiveActivity: (Boolean) -> Unit,
    onPreviewLiveNotification: () -> Unit,
    onOpenAbout: () -> Unit,
    onSetSpaceTrack: (String, String) -> Unit,
    onSetCustomTleUrl: (String) -> Unit,
    onTestNotification: () -> Unit,
    onSetLeadMinutes: (Int) -> Unit,
    onSetMinElevation: (Int) -> Unit,
    onSetNotifyScope: (NotifyScope) -> Unit,
    onUpdateCallsign: (String) -> Unit,
    onUpdateLocation: (String, Double, Double, Double, String) -> Unit,
    onUpdateAvatar: (String) -> Unit,
    onClearAvatar: () -> Unit,
    onSetAiConfig: (String, String, String) -> Unit,
    onClearAiBriefing: () -> Unit,
    requestOpenAiDialog: Boolean,
    onAiDialogRequestConsumed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = ui.settings
    var showLocation by remember { mutableStateOf(false) }
    var showCallsign by remember { mutableStateOf(false) }
    var showAvatarMenu by remember { mutableStateOf(false) }
    var showAi by remember { mutableStateOf(false) }
    var showAiLog by remember { mutableStateOf(false) }
    var showSpaceTrack by remember { mutableStateOf(false) }
    var showCustomTle by remember { mutableStateOf(false) }
    var showLead by remember { mutableStateOf(false) }
    var showElevation by remember { mutableStateOf(false) }
    var showScope by remember { mutableStateOf(false) }
    LaunchedEffect(requestOpenAiDialog) {
        if (requestOpenAiDialog) {
            showAi = true
            onAiDialogRequestConsumed()
        }
    }
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val path = withContext(Dispatchers.IO) { AvatarStore.saveFromUri(context, uri) }
                if (path != null) {
                    onUpdateAvatar(path)
                } else {
                    Toast.makeText(context, "头像读取失败，请换一张图片", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val pickAvatar: () -> Unit = {
        avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val grid = if (settings.locationSource == "unset") {
        ""
    } else {
        latLonToMaidenhead(settings.observerLat, settings.observerLon)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "me-header") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "我的",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        item(key = "me-profile") {
            ProfileCard(
                settings = settings,
                grid = grid,
                favoriteCount = settings.favorites.size,
                onAvatarClick = { showAvatarMenu = true },
            )
        }

        item(key = "me-reminder-title") {
            SectionHeader(title = "实时提醒")
        }

        item(key = "me-reminders") {
            SoftCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
                ToggleRow(
                    title = "过境提醒",
                    subtitle = "关注卫星过境前和开始时发系统通知",
                    checked = settings.notifyEnabled,
                    onCheckedChange = onSetNotifyEnabled,
                )
                CardDivider()
                SettingRow(
                    title = "提醒范围",
                    subtitle = "哪些卫星会触发提醒",
                    value = scopeLabel(settings.notifyScope),
                    onClick = { showScope = true },
                )
                CardDivider()
                SettingRow(
                    title = "提前提醒",
                    subtitle = "到达地平线之前多久",
                    value = if (settings.leadMinutes == 0) "仅开始时" else "${settings.leadMinutes} 分钟",
                    onClick = { showLead = true },
                )
                CardDivider()
                ToggleRow(
                    title = "开始时再提醒",
                    subtitle = "AOS 时再发一条「正在过境」",
                    checked = settings.notifyAtStart,
                    onCheckedChange = onSetNotifyAtStart,
                )
                CardDivider()
                ToggleRow(
                    title = "实时通知",
                    subtitle = "关注卫星正在过境时显示进度/倒计时实时活动通知",
                    checked = settings.liveActivityEnabled,
                    onCheckedChange = onSetLiveActivity,
                )
                CardDivider()
                SettingRow(
                    title = "最低仰角",
                    subtitle = "低于此仰角的过境不显示也不提醒",
                    value = "${settings.minElevation}°",
                    onClick = { showElevation = true },
                )
                CardDivider()
                ToggleRow(
                    title = "听况通知",
                    subtitle = "关注的卫星出现新的听到报告时提醒",
                    checked = settings.notifyActivity,
                    onCheckedChange = onSetNotifyActivity,
                )
                CardDivider()
                SettingRow(
                    title = "通知权限",
                    subtitle = "Android 系统级通知开关",
                    value = if (permissions.notificationsEnabled) "已允许" else "未允许",
                    valueColor = if (permissions.notificationsEnabled) QqGreen else QqRed,
                    onClick = onOpenNotificationSettings,
                )
                CardDivider()
                SettingRow(
                    title = "精确闹钟",
                    subtitle = "未允许时提醒可能被系统延后",
                    value = if (permissions.exactAlarmsAllowed) "已允许" else "可能延迟",
                    valueColor = if (permissions.exactAlarmsAllowed) QqGreen else QqAmber,
                    onClick = onOpenExactAlarmSettings,
                )
                CardDivider()
                SettingRow(
                    title = "发送测试通知",
                    value = "发送",
                    valueColor = QqBlue,
                    onClick = onTestNotification,
                )
                CardDivider()
                SettingRow(
                    title = "预览实时通知",
                    subtitle = "发送一条 90 秒的实时活动通知示例",
                    value = "发送",
                    valueColor = QqBlue,
                    onClick = onPreviewLiveNotification,
                )
            }
        }

        item(key = "me-station-title") {
            SectionHeader(title = "台站与位置")
        }

        item(key = "me-station") {
            SoftCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
                SettingRow(
                    title = "位置",
                    subtitle = "${settings.locationLabel} · ${grid} · ${String.format(Locale.US, "%.4f, %.4f", settings.observerLat, settings.observerLon)}",
                    value = "修改",
                    onClick = { showLocation = true },
                )
                CardDivider()
                SettingRow(
                    title = "呼号",
                    subtitle = "显示在首页和 AI 研判中",
                    value = settings.callsign.ifBlank { "未设置" },
                    onClick = { showCallsign = true },
                )
                CardDivider()
                SettingRow(
                    title = "海拔",
                    subtitle = "用于过境仰角计算",
                    value = "${settings.observerAltM.roundToInt()} m",
                )
            }
        }

        item(key = "me-ai-title") {
            SectionHeader(title = "AI 服务")
        }

        item(key = "me-ai") {
            SoftCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
                SettingRow(
                    title = "AI 接口",
                    subtitle = if (settings.aiApiKey.isBlank()) {
                        "OpenAI 兼容接口"
                    } else {
                        settings.aiBaseUrl.removePrefix("https://").removePrefix("http://").trimEnd('/')
                    },
                    value = if (settings.aiApiKey.isBlank()) "未配置" else settings.aiModel,
                    valueColor = if (settings.aiApiKey.isBlank()) QqAmber else QqBlue,
                    onClick = { showAi = true },
                )
                CardDivider()
                SettingRow(
                    title = "AI 操作日志",
                    subtitle = "最近一次卫星活动检索的工具调用和 AI 返回",
                    value = if (settings.aiActivityTrace.isBlank()) "暂无" else "查看",
                    valueColor = if (settings.aiActivityTrace.isBlank()) null else QqBlue,
                    onClick = { showAiLog = true },
                )
                if (settings.aiBriefing.isNotBlank()) {
                    CardDivider()
                    SettingRow(
                        title = "AI 摘要",
                        subtitle = "${settings.aiBriefingAtMs.dateTimeText()} 生成",
                        value = "清除",
                        valueColor = QqRed,
                        onClick = onClearAiBriefing,
                    )
                }
            }
        }

        item(key = "me-data-title") {
            SectionHeader(title = "数据与刷新")
        }

        item(key = "me-data") {
            SoftCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
                SettingRow(
                    title = "刷新公开数据",
                    subtitle = if (ui.fromBundledSeed) "尚未联网更新" else null,
                    value = if (ui.refreshing) "刷新中…" else "立即刷新",
                    valueColor = QqBlue,
                    onClick = onRefresh,
                )
                CardDivider()
                SettingRow(
                    title = "桌面时钟模式",
                    subtitle = "横屏大字时钟 + 3D 地球；过境时聚焦卫星",
                    value = "打开",
                    valueColor = QqBlue,
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(context, DeskClockActivity::class.java))
                        }
                    },
                )
                CardDivider()
                SettingRow(
                    title = "Space-Track 账号",
                    subtitle = "可选；有更新 GP 时按最新历元合并（需要 Space-Track 账号）",
                    value = if (settings.spaceTrackUser.isBlank()) "未配置" else "已配置",
                    valueColor = if (settings.spaceTrackUser.isBlank()) QqAmber else QqGreen,
                    onClick = { showSpaceTrack = true },
                )
                CardDivider()
                SettingRow(
                    title = "自定义 TLE 源",
                    subtitle = "可填 TLE/OMM 的 HTTPS 地址；对比所有源取最新历元，同历元优先自定义",
                    value = if (settings.customTleUrl.isBlank()) "未配置" else "已配置",
                    valueColor = if (settings.customTleUrl.isBlank()) QqAmber else QqGreen,
                    onClick = { showCustomTle = true },
                )
                CardDivider()
                SettingRow(
                    title = "轨道数据",
                    value = fetchTime(ui.gpFetchedAtMs),
                )
                CardDivider()
                SettingRow(
                    title = "活动数据",
                    value = fetchTime(ui.activityFetchedAtMs),
                )
                CardDivider()
                SettingRow(
                    title = "频率数据",
                    value = fetchTime(ui.txFetchedAtMs),
                )
                CardDivider()
                SettingRow(
                    title = "星历时间",
                    value = if (ui.orbitalEpochMs > 0) ui.orbitalEpochMs.dateTimeText() else "—",
                )
            }
        }

        item(key = "me-about-title") {
            SectionHeader(title = "关于")
        }

        item(key = "me-about") {
            SoftCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
                SettingRow(
                    title = "关于 HamSky",
                    subtitle = "隐私、数据来源、开源与许可",
                    value = "v${BuildConfig.VERSION_NAME}",
                    onClick = onOpenAbout,
                )
            }
        }
    }

    if (showAvatarMenu) {
        MeDialog(title = "头像", onDismiss = { showAvatarMenu = false }) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TextButton(
                    onClick = {
                        showAvatarMenu = false
                        pickAvatar()
                    },
                ) { Text("更换头像") }
                if (settings.avatarPath.isNotBlank()) {
                    TextButton(
                        onClick = {
                            showAvatarMenu = false
                            onClearAvatar()
                        },
                    ) { Text("恢复默认头像") }
                }
                TextButton(onClick = { showAvatarMenu = false }) { Text("取消") }
            }
        }
    }

    if (showLocation) {
        LocationDialog(
            settings = settings,
            onDismiss = { showLocation = false },
            onSave = { label, lat, lon, alt, source ->
                onUpdateLocation(label, lat, lon, alt, source)
                showLocation = false
            },
        )
    }
    if (showCallsign) {
        CallsignDialog(
            current = settings.callsign,
            onDismiss = { showCallsign = false },
            onSave = {
                onUpdateCallsign(it)
                showCallsign = false
            },
        )
    }
    if (showAi) {
        AiDialog(
            settings = settings,
            onDismiss = { showAi = false },
            onSave = { base, model, key ->
                onSetAiConfig(base, model, key)
                showAi = false
            },
        )
    }
    if (showSpaceTrack) {
        SpaceTrackDialog(
            settings = settings,
            onDismiss = { showSpaceTrack = false },
            onSave = { user, password ->
                onSetSpaceTrack(user, password)
                showSpaceTrack = false
            },
        )
    }
    if (showCustomTle) {
        CustomTleDialog(
            settings = settings,
            onDismiss = { showCustomTle = false },
            onSave = { url ->
                onSetCustomTleUrl(url)
                showCustomTle = false
            },
        )
    }
    if (showAiLog) {
        MeDialog(title = "AI 操作日志", onDismiss = { showAiLog = false }) {
            Text(
                text = "最近一次卫星活动检索",
                style = MaterialTheme.typography.titleSmall,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = settings.aiActivityTrace.ifBlank {
                    "暂无 AI 操作日志。到动态页的「卫星活动」点「AI 联网」后，这里会记录搜索卫星、创建活动和 AI 返回的过程。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (showLead) {
        SingleChoiceDialog(
            title = "提前多久提醒",
            onDismiss = { showLead = false },
            options = listOf(
                ChoiceOption("仅开始时", "不提前提醒，AOS 时再通知", settings.leadMinutes == 0) {
                    onSetLeadMinutes(0); showLead = false
                },
                ChoiceOption("提前 5 分钟", null, settings.leadMinutes == 5) {
                    onSetLeadMinutes(5); showLead = false
                },
                ChoiceOption("提前 10 分钟", "推荐", settings.leadMinutes == 10) {
                    onSetLeadMinutes(10); showLead = false
                },
                ChoiceOption("提前 15 分钟", null, settings.leadMinutes == 15) {
                    onSetLeadMinutes(15); showLead = false
                },
                ChoiceOption("提前 30 分钟", null, settings.leadMinutes == 30) {
                    onSetLeadMinutes(30); showLead = false
                },
            ),
        )
    }
    if (showElevation) {
        SingleChoiceDialog(
            title = "最低仰角",
            onDismiss = { showElevation = false },
            options = listOf(5, 10, 15, 20, 30).map { degree ->
                ChoiceOption("$degree°", if (degree == 10) "默认" else null, settings.minElevation == degree) {
                    onSetMinElevation(degree); showElevation = false
                }
            },
        )
    }
    if (showScope) {
        SingleChoiceDialog(
            title = "提醒范围",
            onDismiss = { showScope = false },
            options = listOf(
                ChoiceOption(
                    "仅我的关注",
                    "只提醒已加星标的卫星",
                    settings.notifyScope == NotifyScope.FOLLOWED,
                ) {
                    onSetNotifyScope(NotifyScope.FOLLOWED); showScope = false
                },
                ChoiceOption(
                    "关注 + 活跃卫星",
                    "额外提醒近 24 小时有公开听到报告的卫星",
                    settings.notifyScope == NotifyScope.ACTIVE,
                ) {
                    onSetNotifyScope(NotifyScope.ACTIVE); showScope = false
                },
            ),
        )
    }
}

@Composable
private fun ProfileCard(
    settings: UserSettings,
    grid: String,
    favoriteCount: Int,
    onAvatarClick: () -> Unit,
) {
    SoftCard(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatar(
                avatarPath = settings.avatarPath,
                callsign = settings.callsign,
                size = 58.dp,
                modifier = Modifier.clickable { onAvatarClick() },
            )
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = settings.callsign.ifBlank { "未设置呼号" },
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (grid.isBlank()) settings.locationLabel else "${settings.locationLabel} · $grid",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    QqTag(grid, QqBlue)
                    QqTag("关注 $favoriteCount", QqGreen)
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = QqBlue,
            ),
        )
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String? = null,
    value: String? = null,
    valueColor: Color? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onClick != null) {
            Text(
                text = "  ›",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            )
        }
    }
}

@Composable
private fun InlineHint(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier.padding(vertical = 12.dp),
    )
}

@Composable
private fun CardDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

private fun scopeLabel(scope: NotifyScope): String = when (scope) {
    NotifyScope.FOLLOWED -> "仅我的关注"
    NotifyScope.ACTIVE -> "关注 + 活跃"
}

private fun fetchTime(ms: Long): String = if (ms > 0) ms.dateTimeText() else "—"

@Composable
private fun MeDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.84f
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .heightIn(max = maxHeight)
                .imePadding(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "关闭",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                content()
            }
        }
    }
}

private data class ChoiceOption(
    val label: String,
    val description: String?,
    val selected: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun SingleChoiceDialog(
    title: String,
    options: List<ChoiceOption>,
    onDismiss: () -> Unit,
) {
    MeDialog(title = title, onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            options.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { option.onClick() }
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = option.selected, onClick = option.onClick)
                    Column(Modifier.weight(1f)) {
                        Text(option.label, style = MaterialTheme.typography.titleSmall)
                        if (!option.description.isNullOrBlank()) {
                            Text(
                                option.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CallsignDialog(
    current: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var value by remember { mutableStateOf(current) }
    MeDialog(title = "编辑呼号", onDismiss = onDismiss) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it.uppercase(Locale.US).take(12) },
            label = { Text("呼号") },
            placeholder = { Text("例如 N0CALL") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "呼号会显示在首页和 AI 研判中。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text("取消") }
            Spacer(Modifier.width(6.dp))
            Button(onClick = { onSave(value.trim()) }) { Text("保存") }
        }
    }
}

@Composable
private fun AiDialog(
    settings: UserSettings,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
) {
    var baseUrl by remember { mutableStateOf(settings.aiBaseUrl) }
    var model by remember { mutableStateOf(settings.aiModel) }
    var apiKey by remember { mutableStateOf(settings.aiApiKey) }
    var error by remember { mutableStateOf<String?>(null) }

    MeDialog(title = "AI 服务", onDismiss = onDismiss) {
        Text(
            "兼容 OpenAI Chat Completions 的接口。默认 DeepSeek；也可填写 OpenAI、通义、Kimi 等兼容地址。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            label = { Text("Base URL") },
            placeholder = { Text("https://api.deepseek.com") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = model,
            onValueChange = { model = it },
            label = { Text("模型") },
            placeholder = { Text("deepseek-flash") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text("API Key") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Key 仅保存在本机。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (apiKey.isNotBlank()) {
                TextButton(onClick = { apiKey = "" }) {
                    Text("清除 Key", color = QqRed)
                }
            }
        }
        if (error != null) {
            Text(error!!, style = MaterialTheme.typography.labelSmall, color = QqRed)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text("取消") }
            Spacer(Modifier.width(6.dp))
            Button(onClick = {
                val base = baseUrl.trim().ifBlank { SettingsStore.DEFAULT_AI_BASE_URL }
                val selectedModel = model.trim().ifBlank { SettingsStore.DEFAULT_AI_MODEL }
                val key = apiKey.trim()
                when {
                    !base.startsWith("https://") -> error = "Base URL 必须使用 HTTPS"
                    key.isBlank() -> error = "请填写 API Key"
                    else -> onSave(base, selectedModel, key)
                }
            }) { Text("保存") }
        }
    }
}

@Composable
private fun SpaceTrackDialog(
    settings: UserSettings,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var user by remember { mutableStateOf(settings.spaceTrackUser) }
    var password by remember { mutableStateOf(settings.spaceTrackPassword) }
    var error by remember { mutableStateOf<String?>(null) }

    MeDialog(title = "Space-Track", onDismiss = onDismiss) {
        Text(
            "启用后，HamSky 会登录 Space-Track，只查询 AMSAT 无线电卫星的 GP 数据，并与 CelesTrak、AMSAT、SatNOGS 按最新历元合并。账号和密码只保存在本机，不会写入日志或 AI 请求。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = user,
            onValueChange = { user = it },
            label = { Text("Space-Track 邮箱") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("密码") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "留空保存可关闭 Space-Track 源。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (error != null) {
            Spacer(Modifier.height(4.dp))
            Text(error!!, style = MaterialTheme.typography.labelSmall, color = QqRed)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text("取消") }
            Spacer(Modifier.width(6.dp))
            Button(onClick = {
                val cleanUser = user.trim()
                val cleanPassword = password.trim()
                when {
                    cleanUser.isBlank() && cleanPassword.isBlank() -> onSave("", "")
                    cleanUser.isBlank() || cleanPassword.isBlank() -> error = "邮箱和密码需要同时填写，或者同时清空关闭"
                    else -> onSave(cleanUser, cleanPassword)
                }
            }) { Text("保存并刷新") }
        }
    }
}

@Composable
private fun CustomTleDialog(
    settings: UserSettings,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var url by remember { mutableStateOf(settings.customTleUrl) }
    var error by remember { mutableStateOf<String?>(null) }
    MeDialog(title = "自定义 TLE 源", onDismiss = onDismiss) {
        Text(
            "填写可直接访问的 HTTPS 地址，内容可以是 TLE 文本、OMM JSON，或 SatNOGS TLE JSON。HamSky 会与 CelesTrak、AMSAT、SatNOGS、Space-Track 按最新历元比较；同一历元优先使用自定义源。留空保存可关闭。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("TLE URL") },
            placeholder = { Text("https://example.com/tle.txt") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
            Spacer(Modifier.height(4.dp))
            Text(error!!, style = MaterialTheme.typography.labelSmall, color = QqRed)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text("取消") }
            Spacer(Modifier.width(6.dp))
            Button(onClick = {
                val clean = url.trim()
                when {
                    clean.isNotBlank() && !clean.startsWith("https://") ->
                        error = "请使用 HTTPS 地址"
                    else -> onSave(clean)
                }
            }) { Text("保存并刷新") }
        }
    }
}

@Composable
private fun LocationDialog(
    settings: UserSettings,
    onDismiss: () -> Unit,
    onSave: (String, Double, Double, Double, String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var label by remember { mutableStateOf(settings.locationLabel) }
    var latText by remember { mutableStateOf(String.format(Locale.US, "%.5f", settings.observerLat)) }
    var lonText by remember { mutableStateOf(String.format(Locale.US, "%.5f", settings.observerLon)) }
    var altText by remember { mutableStateOf(settings.observerAltM.roundToInt().toString()) }
    var gridInput by remember {
        mutableStateOf(latLonToMaidenhead(settings.observerLat, settings.observerLon))
    }
    var source by remember { mutableStateOf(settings.locationSource) }
    var locating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val locate: () -> Unit = {
        if (!locating) {
            locating = true
            error = null
            scope.launch {
                val location = fetchCurrentLocation(context)
                locating = false
                if (location != null) {
                    label = "GPS 定位"
                    latText = String.format(Locale.US, "%.5f", location.latitude)
                    lonText = String.format(Locale.US, "%.5f", location.longitude)
                    if (location.hasAltitude()) altText = location.altitude.roundToInt().toString()
                    gridInput = latLonToMaidenhead(location.latitude, location.longitude)
                    source = "gps"
                } else {
                    error = "定位失败：请打开系统定位服务，或手动输入经纬度 / 网格。"
                }
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.any { it }) {
            locate()
        } else {
            error = "没有定位权限，可手动输入经纬度或 Maidenhead 网格。"
        }
    }

    MeDialog(title = "台站位置", onDismiss = onDismiss) {
        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            label = { Text("位置名称") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = latText,
                onValueChange = { latText = it; source = "manual" },
                label = { Text("纬度") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = lonText,
                onValueChange = { lonText = it; source = "manual" },
                label = { Text("经度") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = altText,
            onValueChange = { altText = it; source = "manual" },
            label = { Text("海拔（米）") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = gridInput,
                onValueChange = { gridInput = it.uppercase(Locale.US).take(6) },
                label = { Text("Maidenhead 网格") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = {
                val center = maidenheadToLatLon(gridInput)
                if (center == null) {
                    error = "网格格式示例：FN31 或 FN31aa"
                } else {
                    latText = String.format(Locale.US, "%.5f", center.first)
                    lonText = String.format(Locale.US, "%.5f", center.second)
                    source = "manual"
                    error = null
                }
            }) { Text("填入") }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    if (hasLocationPermission(context)) {
                        locate()
                    } else {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    }
                },
                enabled = !locating,
            ) {
                if (locating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("定位中…")
                } else {
                    Text("使用 GPS 定位")
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "只在前台获取一次位置，不申请后台定位。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
        if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(error!!, style = MaterialTheme.typography.labelSmall, color = QqRed)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text("取消") }
            Spacer(Modifier.width(6.dp))
            Button(onClick = {
                val lat = latText.toDoubleOrNull()
                val lon = lonText.toDoubleOrNull()
                val alt = altText.toDoubleOrNull() ?: 0.0
                error = when {
                    lat == null || lat !in -90.0..90.0 -> "纬度需要在 -90 到 90 之间"
                    lon == null || lon !in -180.0..180.0 -> "经度需要在 -180 到 180 之间"
                    alt !in 0.0..9000.0 -> "海拔需要在 0 到 9000 米之间"
                    else -> null
                }
                if (error == null) {
                    onSave(
                        label.trim().ifBlank { "自定义位置" },
                        lat!!,
                        lon!!,
                        alt,
                        source,
                    )
                }
            }) { Text("保存位置") }
        }
    }
}
