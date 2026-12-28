package dev.dariondong.hamsky.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.dariondong.hamsky.data.ActivityLevel
import dev.dariondong.hamsky.data.PassWindow
import dev.dariondong.hamsky.data.SatInfo
import dev.dariondong.hamsky.ui.UiState
import dev.dariondong.hamsky.ui.components.ActivityChip
import dev.dariondong.hamsky.ui.components.EmptyState
import dev.dariondong.hamsky.ui.components.PassCard
import dev.dariondong.hamsky.ui.components.QqChoiceChip
import dev.dariondong.hamsky.ui.components.SatelliteRow
import dev.dariondong.hamsky.ui.components.SectionHeader
import dev.dariondong.hamsky.ui.components.rememberNow
import dev.dariondong.hamsky.ui.theme.QqBlue
import dev.dariondong.hamsky.ui.theme.QqBlueDeep
import dev.dariondong.hamsky.ui.theme.QqSky
import dev.dariondong.hamsky.util.PermissionSnapshot
import dev.dariondong.hamsky.util.clockText
import dev.dariondong.hamsky.util.countdownText
import dev.dariondong.hamsky.util.dayLabel
import dev.dariondong.hamsky.util.durationText
import dev.dariondong.hamsky.util.elevationText
import dev.dariondong.hamsky.util.latLonToMaidenhead
import dev.dariondong.hamsky.util.remainingText
import java.time.LocalTime

private enum class HomeFilter(val label: String) {
    ACTIVE("活跃"),
    ALL("全部"),
    FOLLOWING("关注"),
}

@Composable
fun HomeScreen(
    ui: UiState,
    permissions: PermissionSnapshot,
    onOpenCatalog: () -> Unit,
    onOpenSatellite: (Int) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onFollowPopular: () -> Unit,
    onRefresh: () -> Unit,
    onOpenPassTab: () -> Unit,
    onOpenMe: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now by rememberNow(intervalMs = 30_000L)
    var filter by remember { mutableStateOf(HomeFilter.ACTIVE) }
    val settings = ui.settings

    val nextPassByNorad = remember(ui.passes, now) {
        ui.passes
            .filter { it.losMs > now }
            .groupBy { it.noradId }
            .mapValues { (_, list) -> list.minByOrNull { it.aosMs } }
    }
    val upcoming = remember(ui.passes, now) {
        ui.passes.filter { it.aosMs > now && it.aosMs <= now + 24 * 60 * 60 * 1000L }
    }
    val filtered = remember(ui.satellites, settings.favorites, filter) {
        when (filter) {
            HomeFilter.ACTIVE -> ui.satellites.filter { it.isActive }
            HomeFilter.ALL -> ui.satellites
            HomeFilter.FOLLOWING -> ui.satellites.filter { it.noradId in settings.favorites }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            HomeHeader(
                ui = ui,
                now = now,
                onOpenCatalog = onOpenCatalog,
                onRefresh = onRefresh,
                onOpenMe = onOpenMe,
            )
        }

        item(key = "location") {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onOpenMe() }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = QqBlue,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = "${settings.locationLabel} · ${latLonToMaidenhead(settings.observerLat, settings.observerLon)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "  ›",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "hero") {
            HeroCard(
                passes = ui.passes,
                favorites = settings.favorites,
                passesReady = ui.passesReady,
                minElevation = settings.minElevation,
                onOpenSatellite = onOpenSatellite,
            )
        }

        item(key = "setup") {
            SetupCallout(
                settings = settings,
                permissions = permissions,
                onFollowPopular = onFollowPopular,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onOpenExactAlarmSettings = onOpenExactAlarmSettings,
            )
        }

        if (ui.fromBundledSeed && !ui.refreshing) {
            item(key = "seed-note") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = "当前使用内置星历，联网刷新后过境预测会更准确。",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "next-title") {
            SectionHeader(
                title = "接下来",
                trailing = "全部过境",
                onTrailingClick = onOpenPassTab,
            )
        }

        if (upcoming.isEmpty()) {
            item(key = "next-empty") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Text(
                        text = if (ui.passesReady) {
                            "未来 24 小时没有高于 ${settings.minElevation}° 的过境。"
                        } else {
                            "正在计算未来 24 小时的过境…"
                        },
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(upcoming.take(3), key = { "pass-${it.noradId}-${it.aosMs}" }) { pass ->
                PassCard(
                    pass = pass,
                    nowMs = now,
                    isFavorite = pass.noradId in settings.favorites,
                    onClick = { onOpenSatellite(pass.noradId) },
                    onToggleFavorite = { onToggleFavorite(pass.noradId) },
                    showDay = true,
                )
            }
        }

        item(key = "sat-title") {
            SectionHeader(
                title = "卫星",
                trailing = "全部卫星",
                onTrailingClick = onOpenCatalog,
            )
        }

        item(key = "filters") {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HomeFilter.entries.forEach { option ->
                    QqChoiceChip(
                        text = option.label,
                        selected = filter == option,
                        onClick = { filter = option },
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "sat-empty") {
                EmptyState(
                    title = when (filter) {
                        HomeFilter.FOLLOWING -> "还没有关注卫星"
                        HomeFilter.ACTIVE -> "暂时没有活跃卫星"
                        HomeFilter.ALL -> "没有卫星数据"
                    },
                    message = when (filter) {
                        HomeFilter.FOLLOWING -> "在卫星详情页点星标，或关注活跃卫星，过境前会收到系统通知。"
                        HomeFilter.ACTIVE -> "最近 24 小时没有公开听到报告，可看看「全部」。"
                        HomeFilter.ALL -> "下拉刷新或检查网络；内置星历也未能载入。"
                    },
                    actionLabel = when (filter) {
                        HomeFilter.FOLLOWING -> "去挑选卫星"
                        else -> null
                    },
                    onAction = if (filter == HomeFilter.FOLLOWING) onOpenCatalog else null,
                )
            }
        } else {
            items(filtered.take(6), key = { "sat-${it.noradId}" }) { sat ->
                SatelliteRow(
                    sat = sat,
                    nextPass = nextPassByNorad[sat.noradId],
                    nowMs = now,
                    isFavorite = sat.noradId in settings.favorites,
                    onClick = { onOpenSatellite(sat.noradId) },
                    onToggleFavorite = { onToggleFavorite(sat.noradId) },
                )
            }
            if (filtered.size > 6) {
                item(key = "more-sats") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        TextButton(onClick = onOpenCatalog) {
                            Text("查看全部 ${filtered.size} 颗卫星")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    ui: UiState,
    now: Long,
    onOpenCatalog: () -> Unit,
    onRefresh: () -> Unit,
    onOpenMe: () -> Unit,
) {
    val hour = LocalTime.now().hour
    val greeting = when (hour) {
        in 5..11 -> "早上好"
        in 12..17 -> "下午好"
        else -> "晚上好"
    }
    val callsign = ui.settings.callsign.ifBlank { "火腿" }
    val initial = callsign.firstOrNull()?.toString()?.uppercase() ?: "H"
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(QqBlue, QqBlueDeep)))
                    .clickable { onOpenMe() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initial,
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = callsign,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onRefresh, enabled = !ui.refreshing) {
                if (ui.refreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(19.dp),
                        strokeWidth = 2.dp,
                        color = QqBlue,
                    )
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = "刷新数据", tint = QqBlue)
                }
            }
            IconButton(onClick = onOpenCatalog) {
                Icon(Icons.Default.Search, contentDescription = "搜索卫星", tint = MaterialTheme.colorScheme.onSurface)
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .clickable { onOpenCatalog() },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "搜索卫星、频率、NORAD",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "发现",
                    style = MaterialTheme.typography.labelSmall,
                    color = QqBlue,
                )
            }
        }
    }
}

@Composable
private fun HeroCard(
    passes: List<PassWindow>,
    favorites: Set<Int>,
    passesReady: Boolean,
    minElevation: Int,
    onOpenSatellite: (Int) -> Unit,
) {
    val now by rememberNow(intervalMs = 1_000L)
    val current = remember(passes, favorites, now) {
        passes
            .filter { now in it.aosMs..it.losMs }
            .sortedWith(
                compareByDescending<PassWindow> { it.noradId in favorites }
                    .thenByDescending { it.maxElevation },
            )
            .firstOrNull()
    }
    val next = remember(passes, now) {
        passes.filter { it.aosMs > now }.minByOrNull { it.aosMs }
    }
    val pass = current ?: next
    val activeNow = current != null
    val shape = RoundedCornerShape(28.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(QqBlueDeep, QqBlue, QqSky)))
            .clickable(enabled = pass != null) { pass?.let { onOpenSatellite(it.noradId) } },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 42.dp, y = (-55).dp)
                .size(170.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f)),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-38).dp, y = 52.dp)
                .size(120.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f)),
        )
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = when {
                        !passesReady -> "正在计算星空"
                        activeNow -> "正在过境"
                        pass != null -> "下一场过境"
                        else -> "静候下一颗卫星"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.86f),
                )
                Spacer(Modifier.weight(1f))
                if (activeNow) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "LIVE",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (pass == null) {
                Text(
                    text = if (passesReady) "没有过境" else "请稍候…",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = if (passesReady) {
                        "未来 48 小时没有高于 ${minElevation}° 的过境，试试降低最低仰角。"
                    } else {
                        "正在用本地 SGP4 推算未来 48 小时的过境。"
                    },
                    color = Color.White.copy(alpha = 0.86f),
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                Text(
                    text = pass.satelliteName,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(pass.aosMs.dayLabel(now)).append(' ').append(pass.aosMs.clockText())
                        append("–").append(pass.losMs.clockText())
                        append(" · 最高 ").append(elevationText(pass.maxElevation))
                    },
                    color = Color.White.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val radio = listOfNotNull(pass.frequencyLabel, pass.mode).joinToString(" ")
                if (radio.isNotBlank()) {
                    Text(
                        text = radio,
                        color = Color.White.copy(alpha = 0.9f),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }

                Spacer(Modifier.height(4.dp))
                if (activeNow) {
                    val fraction = ((now - pass.aosMs).toFloat() / pass.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.24f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "还剩 ${remainingText(now, pass.losMs)}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "查看卫星  ›",
                            color = Color.White.copy(alpha = 0.92f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                } else {
                    Text(
                        text = "${countdownText(pass.aosMs, now)}开始",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "查看卫星  ›",
                        color = Color.White.copy(alpha = 0.92f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupCallout(
    settings: dev.dariondong.hamsky.data.UserSettings,
    permissions: PermissionSnapshot,
    onFollowPopular: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
) {
    val title: String
    val message: String
    val action: String
    val onClick: () -> Unit
    when {
        settings.favorites.isEmpty() -> {
            title = "让卫星来叫你"
            message = "关注常听的卫星，过境前和开始时都会收到系统通知。"
            action = "关注 3 颗活跃卫星"
            onClick = onFollowPopular
        }
        !permissions.notificationsEnabled -> {
            title = "通知权限还没开"
            message = "已关注 ${settings.favorites.size} 颗卫星，但系统会拦截过境通知。"
            action = "开启通知"
            onClick = onRequestNotificationPermission
        }
        !permissions.exactAlarmsAllowed -> {
            title = "提醒可能迟到"
            message = "没有精确闹钟权限时，系统可能把过境提醒延后。"
            action = "去设置"
            onClick = onOpenExactAlarmSettings
        }
        else -> return
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onClick) {
                Text(action, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
