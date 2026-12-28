package dev.dariondong.hamsky.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.dariondong.hamsky.data.PassWindow
import dev.dariondong.hamsky.ui.UiState
import dev.dariondong.hamsky.ui.components.EmptyState
import dev.dariondong.hamsky.ui.components.QqChoiceChip
import dev.dariondong.hamsky.ui.components.SatelliteRow
import dev.dariondong.hamsky.ui.components.rememberNow
import dev.dariondong.hamsky.ui.theme.QqBlue

private enum class CatalogFilter(val label: String) {
    ALL("全部"),
    FAVORITES("已关注"),
    WITH_FREQ("有频率库"),
    RECENT_HEARD("近期听到"),
    SSTV("SSTV"),
}

@Composable
fun CatalogScreen(
    ui: UiState,
    onBack: () -> Unit,
    onOpenSatellite: (Int) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val now by rememberNow(intervalMs = 30_000L)
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(CatalogFilter.ALL) }
    val settings = ui.settings

    val filtered = remember(ui.satellites, query, filter, settings.favorites) {
        val search = query.trim().lowercase()
        ui.satellites
            .asSequence()
            .filter { sat ->
                when (filter) {
                    CatalogFilter.ALL -> true
                    CatalogFilter.FAVORITES -> sat.noradId in settings.favorites
                    CatalogFilter.WITH_FREQ -> sat.transmitters.isNotEmpty()
                    CatalogFilter.RECENT_HEARD -> sat.recentHeardCount > 0
                    CatalogFilter.SSTV -> sat.isSstv
                }
            }
            .filter { sat -> search.isEmpty() || sat.searchText.contains(search) }
            .toList()
    }
    val nextPassByNorad = remember(ui.passes, now) {
        ui.passes.filter { it.losMs > now && !it.isHighOrbit }.groupBy { it.noradId }
            .mapValues { (_, list) -> list.minByOrNull { it.aosMs } }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(CircleShape),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(QqBlue),
                    modifier = Modifier.fillMaxSize(),
                    decorationBox = { inner ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.weight(1f)) {
                                if (query.isEmpty()) {
                                    Text(
                                        text = "搜索名称、别名、频率或 NORAD",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                inner()
                            }
                            if (query.isNotEmpty()) {
                                IconButton(
                                    onClick = { query = "" },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "清空搜索",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    },
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("卫星库", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${filtered.size} 颗",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CatalogFilter.entries.forEach { option ->
                    QqChoiceChip(
                        text = if (option == CatalogFilter.ALL) {
                            "全部 (${ui.satellites.size})"
                        } else {
                            option.label
                        },
                        selected = filter == option,
                        onClick = { filter = option },
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (filtered.isEmpty()) {
                item(key = "catalog-empty") {
                    EmptyState(
                        title = when {
                            query.isNotBlank() -> "没有找到匹配的卫星"
                            filter == CatalogFilter.FAVORITES -> "还没有关注卫星"
                            filter == CatalogFilter.WITH_FREQ -> "还没有频率数据"
                            filter == CatalogFilter.RECENT_HEARD -> "暂无近期听到的卫星"
                            filter == CatalogFilter.SSTV -> "暂无 SSTV 卫星"
                            else -> "没有卫星数据"
                        },
                        message = when {
                            query.isNotBlank() -> "试试卫星简称、NORAD 编号或频率，例如 AO-91、435。"
                            filter == CatalogFilter.FAVORITES -> "点卫星行右上角的星标即可关注，过境前会收到提醒。"
                            else -> "稍后刷新，或检查网络。"
                        },
                    )
                }
            } else {
                items(filtered, key = { it.noradId }) { sat ->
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
            }
        }
    }
}
