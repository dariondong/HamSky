package dev.dariondong.hamsky.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dariondong.hamsky.data.ActivityLevel
import dev.dariondong.hamsky.data.PassWindow
import dev.dariondong.hamsky.data.SatInfo
import dev.dariondong.hamsky.ui.UiState
import dev.dariondong.hamsky.ui.components.ActivityChip
import dev.dariondong.hamsky.ui.components.EmptyState
import dev.dariondong.hamsky.ui.components.PassCard
import dev.dariondong.hamsky.ui.components.ProfileAvatar
import dev.dariondong.hamsky.ui.components.QqChoiceChip
import dev.dariondong.hamsky.ui.components.QqTag
import dev.dariondong.hamsky.ui.components.SatelliteRow
import dev.dariondong.hamsky.ui.components.SoftCard
import dev.dariondong.hamsky.ui.components.SectionHeader
import dev.dariondong.hamsky.ui.components.rememberNow
import dev.dariondong.hamsky.ui.theme.QqBlue
import dev.dariondong.hamsky.ui.theme.SharpFontFamily
import dev.dariondong.hamsky.ui.theme.QqGreen
import dev.dariondong.hamsky.ui.theme.QqViolet
import dev.dariondong.hamsky.util.PermissionSnapshot
import dev.dariondong.hamsky.util.addPassToCalendar
import dev.dariondong.hamsky.util.clockText
import dev.dariondong.hamsky.util.clockCountdownText
import dev.dariondong.hamsky.util.remainingClockText
import dev.dariondong.hamsky.util.relativeText
import dev.dariondong.hamsky.util.dayLabel
import dev.dariondong.hamsky.util.durationText
import dev.dariondong.hamsky.util.elevationText
import dev.dariondong.hamsky.util.latLonToMaidenhead
import java.time.LocalTime


@Composable
fun HomeScreen(
    ui: UiState,
    permissions: PermissionSnapshot,
    onOpenCatalog: () -> Unit,
    onOpenSatellite: (Int) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onFollowPopular: () -> Unit,
    onOpenPassTab: () -> Unit,
    onOpenMe: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now by rememberNow(intervalMs = 30_000L)
    val settings = ui.settings
    val context = LocalContext.current

    val nextPassByNorad = remember(ui.passes, now) {
        ui.passes
            .filter { it.losMs > now && !it.isHighOrbit }
            .groupBy { it.noradId }
            .mapValues { (_, list) -> list.minByOrNull { it.aosMs } }
    }
    val favoritePasses = remember(ui.passes, settings.favorites, settings.mutedPassKeys) {
        ui.passes.filter { it.noradId in settings.favorites && !it.isMuted(settings.mutedPassKeys) }
    }
    val currentNorads = remember(favoritePasses, now) {
        favoritePasses.filter { now in it.aosMs..it.losMs }.map { it.noradId }.toSet()
    }
    val heroNextKey = remember(favoritePasses, currentNorads, now) {
        if (currentNorads.isNotEmpty()) {
            null
        } else {
            favoritePasses.filter { it.aosMs > now }
                .minByOrNull { it.aosMs }
                ?.let { it.noradId to it.aosMs }
        }
    }
    val upcoming = remember(ui.passes, now, settings.favorites, settings.mutedPassKeys, currentNorads, heroNextKey) {
        ui.passes.filter {
            it.noradId in settings.favorites &&
                !it.isMuted(settings.mutedPassKeys) &&
                !it.isHighOrbit &&
                it.noradId !in currentNorads &&
                (heroNextKey == null || (it.noradId to it.aosMs) != heroNextKey) &&
                it.aosMs > now &&
                it.aosMs <= now + 24 * 60 * 60 * 1000L
        }
    }
    val filtered = remember(ui.satellites, settings.favorites) {
        ui.satellites.filter { it.noradId in settings.favorites }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            HomeHeader(
                ui = ui,
                onOpenCatalog = onOpenCatalog,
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
                Text(
                    text = if (settings.locationSource == "unset") {
                        settings.locationLabel
                    } else {
                        "${settings.locationLabel} · ${latLonToMaidenhead(settings.observerLat, settings.observerLon)}"
                    },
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
                passes = ui.passes.filter { it.noradId in settings.favorites && !it.isMuted(settings.mutedPassKeys) },
                favorites = settings.favorites,
                aiFlaggedNorads = ui.aiFlaggedNorads,
                passesReady = ui.passesReady,
                minElevation = settings.minElevation,
                onOpenSatellite = onOpenSatellite,
            )
        }

        item(key = "setup") {
            val showSetup = settings.favorites.isEmpty() ||
                !permissions.notificationsEnabled ||
                !permissions.exactAlarmsAllowed
            AnimatedVisibility(
                visible = showSetup,
                enter = expandVertically(tween(240)) + fadeIn(tween(240)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(160)),
            ) {
                SetupCallout(
                    settings = settings,
                    permissions = permissions,
                    onFollowPopular = onFollowPopular,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                )
            }
        }

        item(key = "next-title") {
            SectionHeader(
                title = "接下来",
                trailing = "关注过境",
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
                        text = when {
                            settings.favorites.isEmpty() -> "关注卫星后，这里只显示它们的过境。"
                            !ui.passesReady -> "正在计算未来 24 小时的过境…"
                            currentNorads.isNotEmpty() || heroNextKey != null ->
                                "没有更多过境。"
                            else -> "未来 24 小时，关注的卫星没有高于 ${settings.minElevation}° 的过境。"
                        },
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(upcoming.take(3), key = { "pass-${it.noradId}-${it.aosMs / 300_000L}" }) { pass ->
                PassCard(
                    pass = pass,
                    nowMs = now,
                    isFavorite = pass.noradId in settings.favorites,
                    onClick = { onOpenSatellite(pass.noradId) },
                    onToggleFavorite = { onToggleFavorite(pass.noradId) },
                    aiFlagged = pass.noradId in ui.aiFlaggedNorads,
                    showDay = true,
                    modifier = Modifier.animateItem(),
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

        if (filtered.isEmpty()) {
            item(key = "sat-empty") {
                EmptyState(
                    title = "还没有关注卫星",
                    message = "首页只显示关注的卫星。在卫星库中点星标，过境会显示在这里。",
                    actionLabel = "去挑选卫星",
                    onAction = onOpenCatalog,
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
                    aiFlagged = sat.noradId in ui.aiFlaggedNorads,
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
    onOpenCatalog: () -> Unit,
    onOpenMe: () -> Unit,
) {
    val hour = LocalTime.now().hour
    val greeting = when (hour) {
        in 5..11 -> "早上好"
        in 12..17 -> "下午好"
        else -> "晚上好"
    }
    val callsign = ui.settings.callsign.ifBlank { "火腿" }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatar(
                avatarPath = ui.settings.avatarPath,
                callsign = ui.settings.callsign,
                size = 44.dp,
                onClick = onOpenMe,
            )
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
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .clickable { onOpenCatalog() },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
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
            }
        }
    }
}

@Composable
private fun HeroCard(
    passes: List<PassWindow>,
    favorites: Set<Int>,
    aiFlaggedNorads: Set<Int> = emptySet(),
    passesReady: Boolean,
    minElevation: Int,
    onOpenSatellite: (Int) -> Unit,
) {
    val now by rememberNow(intervalMs = 1_000L)
    val currentPasses = remember(passes, favorites, now) {
        passes
            .filter { now in it.aosMs..it.losMs }
            .sortedWith(
                compareByDescending<PassWindow> { it.noradId in favorites }
                    .thenByDescending { it.maxElevation },
            )
    }
    val next = remember(passes, now) {
        passes.filter { it.aosMs > now }.minByOrNull { it.aosMs }
    }
    val pass = currentPasses.firstOrNull() ?: next
    val state = remember(currentPasses, next) { HeroPassState(currentPasses, next) }

    SoftCard(
        onClick = pass?.let { selected -> { onOpenSatellite(selected.noradId) } },
        contentPadding = PaddingValues(16.dp),
    ) {
        AnimatedContent(
            targetState = state,
            transitionSpec = {
                (
                    fadeIn(tween(180, delayMillis = 140)) +
                        slideInVertically(tween(180, delayMillis = 140)) { it / 8 }
                    ) togetherWith
                    (
                        fadeOut(tween(140)) +
                            slideOutVertically(tween(140)) { -it / 8 }
                        ) using SizeTransform(clip = true)
            },
            contentKey = { it.contentKey },
            label = "hero-pass-state",
        ) { snapshot ->
            val activePasses = snapshot.active
            val targetNext = snapshot.next
            val targetPass = activePasses.firstOrNull() ?: targetNext
            val activeNow = activePasses.isNotEmpty()
            val hasFavorites = favorites.isNotEmpty()
            val status = when {
                !passesReady -> "正在计算星空"
                !hasFavorites -> "只显示关注的卫星"
                activeNow -> "正在过境 · ${activePasses.size} 颗"
                targetPass != null -> "下一场过境"
                else -> "静候下一颗卫星"
            }
            Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (activeNow) QqGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!activeNow) {
                        Text(
                            text = when {
                                targetPass != null -> targetPass.satelliteName
                                !hasFavorites -> "还没有关注卫星"
                                passesReady -> "没有过境"
                                else -> "请稍候…"
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!activeNow) {
                    if (targetPass != null && targetPass.noradId in aiFlaggedNorads) {
                        QqTag("AI", QqViolet)
                        Spacer(Modifier.width(6.dp))
                    }
                    if (targetPass?.hasSstv == true) {
                        QqTag("SSTV", QqViolet)
                        Spacer(Modifier.width(6.dp))
                    }
                    targetPass?.latestHeardMs?.let { heard ->
                        if (now - heard <= 24 * 60 * 60 * 1000L) {
                            QqTag("${heard.relativeText(now)}听到", QqGreen)
                            Spacer(Modifier.width(6.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            if (activeNow) {
                activePasses.forEachIndexed { index, currentPass ->
                    ActivePassHeroRow(
                        pass = currentPass,
                        now = now,
                        aiFlagged = currentPass.noradId in aiFlaggedNorads,
                        onOpenSatellite = onOpenSatellite,
                    )
                    if (index != activePasses.lastIndex) {
                        Spacer(Modifier.height(10.dp))
                    }
                }
            } else if (targetPass == null) {
                Text(
                    text = when {
                        !hasFavorites -> "先到卫星库挑几颗要守听的卫星，首页只显示关注的卫星过境。"
                        passesReady -> "未来 48 小时没有高于 ${minElevation}° 的过境，试试降低最低仰角。"
                        else -> "正在计算未来 48 小时的过境。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = buildString {
                        append(targetPass.aosMs.dayLabel(now)).append(' ').append(targetPass.aosMs.clockText())
                        append("–").append(targetPass.losMs.clockText())
                        append(" · 最高 ").append(elevationText(targetPass.maxElevation))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val radio = listOfNotNull(targetPass.frequencyLabel, targetPass.mode).joinToString(" ")
                if (radio.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    QqTag(radio, QqBlue)
                }
                Spacer(Modifier.height(9.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = clockCountdownText(targetPass.aosMs, now),
                        color = QqGreen,
                        fontSize = 34.sp,
                        lineHeight = 36.sp,
                        fontFamily = SharpFontFamily,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "后开始",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "查看卫星  ›",
                        color = QqBlue,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
            }
        }
    }
}

private data class HeroPassState(
    val active: List<PassWindow>,
    val next: PassWindow?,
) {
    /**
     * Ignore millisecond AOS drift when deciding whether to animate. Opening
     * another page can recompute the same passes with a slightly different
     * start time; the countdown should not replay its entrance animation.
     */
    val contentKey: String
        get() {
            val activeKey = active.joinToString("|") {
                "${it.noradId}:${it.aosMs / 300_000L}"
            }
            val nextKey = next?.let { "${it.noradId}:${it.aosMs / 300_000L}" } ?: ""
            return "$activeKey#$nextKey"
        }
}

@Composable
private fun ActivePassHeroRow(
    pass: PassWindow,
    now: Long,
    aiFlagged: Boolean,
    onOpenSatellite: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenSatellite(pass.noradId) }
            .padding(vertical = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = pass.satelliteName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (aiFlagged) {
                Spacer(Modifier.width(6.dp))
                QqTag("AI", QqViolet)
            }
            if (pass.hasSstv) {
                Spacer(Modifier.width(6.dp))
                QqTag("SSTV", QqViolet)
            }
            pass.latestHeardMs?.let { heard ->
                if (now - heard <= 24 * 60 * 60 * 1000L) {
                    Spacer(Modifier.width(6.dp))
                    QqTag("${heard.relativeText(now)}听到", QqGreen)
                }
            }
        }
        Text(
            text = "最高 ${elevationText(pass.maxElevation)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val radio = listOfNotNull(pass.frequencyLabel, pass.mode).joinToString(" ")
        if (radio.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            QqTag(radio, QqBlue)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = remainingClockText(now, pass.losMs),
                color = QqGreen,
                fontSize = 34.sp,
                lineHeight = 36.sp,
                fontFamily = SharpFontFamily,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "后结束",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        val fraction = ((now - pass.aosMs).toFloat() / pass.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
        val progress by animateFloatAsState(
            targetValue = fraction,
            animationSpec = tween(700),
            label = "passProgress",
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(QqBlue),
            )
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
