package dev.dariondong.hamsky.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.dariondong.hamsky.data.ActivityLevel
import dev.dariondong.hamsky.data.PassWindow
import dev.dariondong.hamsky.ui.UiState
import dev.dariondong.hamsky.ui.components.EmptyState
import dev.dariondong.hamsky.ui.components.PassCard
import dev.dariondong.hamsky.ui.components.QqChoiceChip
import dev.dariondong.hamsky.ui.components.QqTag
import dev.dariondong.hamsky.ui.components.rememberNow
import dev.dariondong.hamsky.ui.theme.QqAmber
import dev.dariondong.hamsky.ui.theme.QqBlue
import dev.dariondong.hamsky.util.dateText
import dev.dariondong.hamsky.util.addPassToCalendar
import dev.dariondong.hamsky.util.dayLabel
import dev.dariondong.hamsky.util.latLonToMaidenhead
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private enum class DateFilter(val label: String, val offset: Int?) {
    ALL("全部", null),
    TODAY("今天", 0),
    TOMORROW("明天", 1),
    DAY_AFTER("后天", 2),
}

@Composable
fun PassScreen(
    ui: UiState,
    onOpenCatalog: () -> Unit,
    onOpenSatellite: (Int) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onRefresh: () -> Unit,
    onTogglePassMuted: (PassWindow) -> Unit,
    modifier: Modifier = Modifier,
) {
    val now by rememberNow(intervalMs = 30_000L)
    val context = LocalContext.current
    var dateFilter by remember { mutableStateOf(DateFilter.ALL) }
    var onlyActive by remember { mutableStateOf(false) }
    val today = remember(now / 60_000) {
        Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
    }

    // The pass tab is a view of satellites selected in the library. It never
    // lists the whole global catalog.
    val favoritePasses = remember(ui.passes, ui.settings.favorites, now) {
        ui.passes.filter { it.noradId in ui.settings.favorites && it.losMs > now }
    }
    val currentPasses = remember(favoritePasses, now, onlyActive) {
        favoritePasses
            .filter { !it.isHighOrbit && now in it.aosMs..it.losMs }
            .filter { !onlyActive || it.activity == ActivityLevel.HEARD || it.activity == ActivityLevel.CREW }
            .sortedWith(compareByDescending<PassWindow> { it.maxElevation }.thenBy { it.aosMs })
    }
    val futurePasses = remember(favoritePasses, now) {
        favoritePasses.filter { !it.isHighOrbit && it.aosMs > now }.sortedBy { it.aosMs }
    }
    val highOrbitPasses = remember(favoritePasses, now) {
        favoritePasses
            .filter { it.isHighOrbit }
            .groupBy { it.noradId }
            .mapNotNull { (_, passes) -> passes.minByOrNull { it.aosMs } }
            .sortedBy { it.aosMs }
    }
    val filtered = remember(futurePasses, dateFilter, onlyActive, today) {
        futurePasses.filter { pass ->
            val date = Instant.ofEpochMilli(pass.aosMs).atZone(ZoneId.systemDefault()).toLocalDate()
            val dateOk = dateFilter.offset?.let { today.plusDays(it.toLong()) == date } ?: true
            val activeOk = !onlyActive || pass.activity == ActivityLevel.HEARD || pass.activity == ActivityLevel.CREW
            dateOk && activeOk
        }
    }
    val grouped = remember(filtered, now) {
        filtered.groupBy { it.aosMs.dateText() }
    }
    val showCurrent = currentPasses.isNotEmpty() && (dateFilter.offset == null || dateFilter.offset == 0)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "pass-header") {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth()) {
                    TextButton(
                        onClick = onOpenCatalog,
                        modifier = Modifier.align(Alignment.CenterStart),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    ) {
                        Text("添加卫星", color = QqBlue)
                    }
                    Text(
                        text = "过境",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    IconButton(
                        onClick = onRefresh,
                        enabled = !ui.refreshing,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    ) {
                        if (ui.refreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(19.dp), strokeWidth = 2.dp, color = QqBlue)
                        } else {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = "刷新过境",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Text(
                    text = if (ui.settings.locationSource == "unset") {
                        "未来 48 小时 · 只看已关注卫星 · 未设置位置（在「我的」设置）"
                    } else {
                        "未来 48 小时 · 只看已关注卫星 · ${ui.settings.locationLabel} · ${latLonToMaidenhead(ui.settings.observerLat, ui.settings.observerLon)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        item(key = "pass-summary") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                QqTag("${favoritePasses.size} 场过境", QqBlue)
                Spacer(Modifier.width(6.dp))
                QqTag("最低 ${ui.settings.minElevation}°")
                Spacer(Modifier.width(6.dp))
                QqTag(
                    if (ui.settings.favorites.isEmpty()) "尚未关注" else "已关注 ${ui.settings.favorites.size} 颗",
                    if (ui.settings.favorites.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else QqBlue,
                )
                if (highOrbitPasses.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    QqTag("高轨 ${highOrbitPasses.size}", QqBlue)
                }
            }
        }

        item(key = "pass-filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DateFilter.entries.forEach { option ->
                        QqChoiceChip(
                            text = option.label,
                            selected = dateFilter == option,
                            onClick = { dateFilter = option },
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QqChoiceChip(
                        text = "仅活跃",
                        selected = onlyActive,
                        onClick = { onlyActive = !onlyActive },
                    )
                }
            }
        }

        if (highOrbitPasses.isNotEmpty()) {
            item(key = "pass-high-header") {
                Row(
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("高轨卫星", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(6.dp))
                    QqTag("已关注", QqBlue)
                }
            }
            items(highOrbitPasses, key = { "pass-high-${it.noradId}-${it.aosMs}" }) { pass ->
                SwipeablePassCard(
                    pass = pass,
                    nowMs = now,
                    isFavorite = true,
                    muted = pass.isMuted(ui.settings.mutedPassKeys),
                    onClick = { onOpenSatellite(pass.noradId) },
                    onToggleFavorite = { onToggleFavorite(pass.noradId) },
                    onToggleMuted = { onTogglePassMuted(pass) },
                    aiFlagged = pass.noradId in ui.aiFlaggedNorads,
                    modifier = Modifier.animateItem(),
                )
            }
        }

        if (showCurrent) {
            item(key = "pass-current-header") {
                Row(
                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("正在过境", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(6.dp))
                    QqTag("${currentPasses.size} 颗", QqBlue)
                }
            }
            items(currentPasses, key = { "pass-current-${it.noradId}-${it.aosMs}" }) { pass ->
                SwipeablePassCard(
                    pass = pass,
                    nowMs = now,
                    isFavorite = true,
                    muted = pass.isMuted(ui.settings.mutedPassKeys),
                    onClick = { onOpenSatellite(pass.noradId) },
                    onToggleFavorite = { onToggleFavorite(pass.noradId) },
                    onToggleMuted = { onTogglePassMuted(pass) },
                    aiFlagged = pass.noradId in ui.aiFlaggedNorads,
                    modifier = Modifier.animateItem(),
                )
            }
        }

        if (filtered.isEmpty() && !showCurrent && highOrbitPasses.isEmpty()) {
            item(key = "pass-empty") {
                EmptyState(
                    title = when {
                        !ui.passesReady -> "正在计算过境"
                        ui.settings.locationSource == "unset" -> "还没有设置位置"
                        ui.settings.favorites.isEmpty() -> "还没有关注卫星"
                        else -> "没有符合条件的过境"
                    },
                    message = when {
                        !ui.passesReady -> "正在计算未来 48 小时的过境。"
                        ui.settings.locationSource == "unset" -> "在「我的」设置网格、经纬度或 GPS 后才会计算过境。"
                        ui.settings.favorites.isEmpty() -> "从卫星库选择卫星并关注，过境列表只显示这些卫星。"
                        dateFilter != DateFilter.ALL -> "换一个日期，或降低最低仰角再试试。"
                        onlyActive -> "当前没有活跃的低轨过境。"
                        else -> "当前筛选条件下暂时没有可见过境。"
                    },
                    actionLabel = if (ui.passesReady) "添加卫星" else null,
                    onAction = onOpenCatalog,
                )
            }
        } else {
            grouped.forEach { (dateKey, passes) ->
                item(key = "date-$dateKey") {
                    val first = passes.first()
                    val label = first.aosMs.dayLabel(now)
                    val date = first.aosMs.dateText()
                    Row(
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = date,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(8.dp))
                        QqTag("${passes.size} 场")
                    }
                }
                items(passes, key = { "pass-${it.noradId}-${it.aosMs / 300_000L}" }) { pass ->
                    SwipeablePassCard(
                        pass = pass,
                        nowMs = now,
                        isFavorite = pass.noradId in ui.settings.favorites,
                        muted = pass.isMuted(ui.settings.mutedPassKeys),
                        onClick = { onOpenSatellite(pass.noradId) },
                        onToggleFavorite = { onToggleFavorite(pass.noradId) },
                        onToggleMuted = { onTogglePassMuted(pass) },
                        aiFlagged = pass.noradId in ui.aiFlaggedNorads,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }

    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeablePassCard(
    pass: PassWindow,
    nowMs: Long,
    isFavorite: Boolean,
    muted: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleMuted: () -> Unit,
    aiFlagged: Boolean,
    modifier: Modifier = Modifier,
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onToggleMuted()
            }
            false
        },
    )
    SwipeToDismissBox(
        modifier = modifier,
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.large,
                    )
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = if (muted) "取消置灰" else "置灰",
                    color = if (muted) QqBlue else QqAmber,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        },
    ) {
        Box(modifier = Modifier.alpha(if (muted) 0.42f else 1f)) {
            PassCard(
                pass = pass,
                nowMs = nowMs,
                isFavorite = isFavorite,
                onClick = onClick,
                onToggleFavorite = onToggleFavorite,
                aiFlagged = aiFlagged,
            )
        }
    }
}
