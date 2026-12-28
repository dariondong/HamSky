package dev.dariondong.hamsky.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.dariondong.hamsky.data.ActivityLevel
import dev.dariondong.hamsky.data.PassWindow
import dev.dariondong.hamsky.ui.UiState
import dev.dariondong.hamsky.ui.components.EmptyState
import dev.dariondong.hamsky.ui.components.PassCard
import dev.dariondong.hamsky.ui.components.QqChoiceChip
import dev.dariondong.hamsky.ui.components.QqTag
import dev.dariondong.hamsky.ui.components.rememberNow
import dev.dariondong.hamsky.ui.theme.QqBlue
import dev.dariondong.hamsky.util.dateText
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
    onOpenSatellite: (Int) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now by rememberNow(intervalMs = 30_000L)
    var dateFilter by remember { mutableStateOf(DateFilter.ALL) }
    var onlyFollowing by remember { mutableStateOf(false) }
    var onlyActive by remember { mutableStateOf(false) }
    val today = remember(now / 60_000) {
        Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
    }

    val allUpcoming = remember(ui.passes, now) {
        ui.passes.filter { it.losMs > now }.sortedBy { it.aosMs }
    }
    val filtered = remember(allUpcoming, dateFilter, onlyFollowing, onlyActive, ui.settings, today) {
        allUpcoming.filter { pass ->
            val date = Instant.ofEpochMilli(pass.aosMs).atZone(ZoneId.systemDefault()).toLocalDate()
            val dateOk = dateFilter.offset?.let { today.plusDays(it.toLong()) == date } ?: true
            val followOk = !onlyFollowing || pass.noradId in ui.settings.favorites
            val activeOk = !onlyActive || pass.activity == ActivityLevel.HEARD || pass.activity == ActivityLevel.CREW
            dateOk && followOk && activeOk
        }
    }
    val grouped = remember(filtered, now) {
        filtered.groupBy { it.aosMs.dateText() }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "pass-header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("过境雷达", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "未来 48 小时 · ${ui.settings.locationLabel} · ${latLonToMaidenhead(ui.settings.observerLat, ui.settings.observerLon)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onRefresh, enabled = !ui.refreshing) {
                    if (ui.refreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(19.dp), strokeWidth = 2.dp, color = QqBlue)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新过境", tint = QqBlue)
                    }
                }
            }
        }

        item(key = "pass-summary") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                QqTag("${allUpcoming.size} 场过境", QqBlue)
                Spacer(Modifier.width(6.dp))
                QqTag("最低 ${ui.settings.minElevation}°")
                Spacer(Modifier.width(6.dp))
                QqTag(
                    if (ui.settings.favorites.isEmpty()) "尚未关注" else "已关注 ${ui.settings.favorites.size} 颗",
                    if (ui.settings.favorites.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else QqBlue,
                )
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
                        text = "仅关注",
                        selected = onlyFollowing,
                        onClick = { onlyFollowing = !onlyFollowing },
                    )
                    QqChoiceChip(
                        text = "仅活跃",
                        selected = onlyActive,
                        onClick = { onlyActive = !onlyActive },
                    )
                }
            }
        }

        if (ui.fromBundledSeed && !ui.refreshing) {
            item(key = "pass-seed") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = "当前为内置星历；联网刷新后过境时刻会更准确。",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "pass-empty") {
                EmptyState(
                    title = if (!ui.passesReady) "正在计算过境" else "没有符合条件的过境",
                    message = when {
                        !ui.passesReady -> "SGP4 正在为 ${ui.satellites.size} 颗卫星推算未来 48 小时。"
                        dateFilter != DateFilter.ALL -> "换一个日期，或降低最低仰角再试试。"
                        onlyFollowing && ui.settings.favorites.isEmpty() -> "还没有关注卫星，在详情页点星标即可。"
                        else -> "当前筛选条件下暂时没有可见过境。"
                    },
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
                items(passes, key = { "pass-${it.noradId}-${it.aosMs}" }) { pass ->
                    PassCard(
                        pass = pass,
                        nowMs = now,
                        isFavorite = pass.noradId in ui.settings.favorites,
                        onClick = { onOpenSatellite(pass.noradId) },
                        onToggleFavorite = { onToggleFavorite(pass.noradId) },
                    )
                }
            }
        }

        item(key = "pass-footnote") {
            Text(
                text = "过境由本地 SGP4 推算，时刻与仰角为规划值；实际通联请以卫星信标和当地条件为准。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
