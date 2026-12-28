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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import dev.dariondong.hamsky.ai.LocalBriefing
import dev.dariondong.hamsky.data.DataSnapshot
import dev.dariondong.hamsky.data.ReportInfo
import dev.dariondong.hamsky.ui.UiState
import dev.dariondong.hamsky.ui.components.EmptyState
import dev.dariondong.hamsky.ui.components.QqChoiceChip
import dev.dariondong.hamsky.ui.components.QqTag
import dev.dariondong.hamsky.ui.components.ReportStatusChip
import dev.dariondong.hamsky.ui.components.SectionHeader
import dev.dariondong.hamsky.ui.components.SoftCard
import dev.dariondong.hamsky.ui.components.rememberNow
import dev.dariondong.hamsky.ui.theme.QqBlue
import dev.dariondong.hamsky.ui.theme.QqBlueDeep
import dev.dariondong.hamsky.ui.theme.QqGreen
import dev.dariondong.hamsky.ui.theme.QqViolet
import dev.dariondong.hamsky.util.clockText
import dev.dariondong.hamsky.util.relativeText
import kotlin.math.absoluteValue

private enum class FeedFilter(val label: String, val status: String?) {
    ALL("全部", null),
    HEARD("听到", "Heard"),
    CREW("航天员", "Crew Active"),
    TELEMETRY("遥测", "Telemetry Only"),
    NOT_HEARD("未听到", "Not Heard"),
}

@Composable
fun FeedScreen(
    ui: UiState,
    onAskAi: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenSatellite: (Int) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now by rememberNow(intervalMs = 30_000L)
    var filter by remember { androidx.compose.runtime.mutableStateOf(FeedFilter.ALL) }
    val reports = remember(ui.reports, filter) {
        if (filter.status == null) ui.reports else ui.reports.filter { it.status == filter.status }
    }
    val localBriefing = remember(ui.satellites, ui.summaries, ui.passes, ui.settings, now) {
        LocalBriefing.build(
            snapshot = DataSnapshot(
                satellites = ui.satellites,
                reports = ui.reports,
                summaries = ui.summaries,
                orbitalEpochMs = ui.orbitalEpochMs,
                gpFetchedAtMs = ui.gpFetchedAtMs,
                activityFetchedAtMs = ui.activityFetchedAtMs,
                txFetchedAtMs = ui.txFetchedAtMs,
            ),
            passes = ui.passes,
            settings = ui.settings,
            nowMs = now,
        )
    }
    val satIds = remember(ui.satellites) { ui.satellites.map { it.noradId }.toSet() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "feed-header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("电波动态", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "AMSAT 实时听况 · SatNOGS 频率 · CelesTrak 星历",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onRefresh, enabled = !ui.refreshing) {
                    if (ui.refreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(19.dp), strokeWidth = 2.dp, color = QqBlue)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新动态", tint = QqBlue)
                    }
                }
            }
        }

        item(key = "feed-ai") {
            AiCard(
                ui = ui,
                localBriefing = localBriefing,
                onAskAi = onAskAi,
                onOpenAiSettings = onOpenAiSettings,
            )
        }

        item(key = "feed-title") {
            SectionHeader(title = "实时听况", trailing = "${ui.reports.size} 条")
        }

        item(key = "feed-filters") {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FeedFilter.entries.forEach { option ->
                    QqChoiceChip(
                        text = option.label,
                        selected = filter == option,
                        onClick = { filter = option },
                    )
                }
            }
        }

        if (reports.isEmpty()) {
            item(key = "feed-empty") {
                EmptyState(
                    title = "暂无公开听况",
                    message = "AMSAT Satellite Status 过去 24 小时没有符合条件的报告；可以稍后刷新。",
                )
            }
        } else {
            items(reports, key = { "report-${it.id}" }) { report ->
                ReportCard(
                    report = report,
                    now = now,
                    onClick = report.noradId?.takeIf { it in satIds }?.let { onOpenSatellite },
                )
            }
        }

        item(key = "feed-credit") {
            Text(
                text = "公开数据：AMSAT Satellite Status（CC BY 4.0）· SatNOGS DB（CC BY-SA 4.0）· CelesTrak。AI 研判由你配置的模型生成，可能出错。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun AiCard(
    ui: UiState,
    localBriefing: String,
    onAskAi: () -> Unit,
    onOpenAiSettings: () -> Unit,
) {
    val settings = ui.settings
    val hasKey = settings.aiApiKey.isNotBlank()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(QqBlue, QqViolet))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("✦", color = Color.White, style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("AI 联网研判", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "先抓取 CelesTrak / AMSAT / SatNOGS，再交给你的模型",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                    )
                }
                QqTag(
                    text = if (hasKey) "已配置" else "本地速览",
                    color = if (hasKey) QqGreen else QqBlue,
                )
            }

            if (ui.aiLoading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = QqBlue,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "正在读取最新数据并生成研判…",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                val text = settings.aiBriefing.ifBlank { localBriefing }
                SelectionContainer {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                if (settings.aiBriefing.isNotBlank()) {
                    Text(
                        text = "AI 研判 · ${settings.aiBriefingAtMs.clockText()} 本地保存",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.65f),
                    )
                } else {
                    Text(
                        text = "本地速览 · 配置 AI 后可生成更详细的守听建议",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.65f),
                    )
                }
            }

            if (ui.aiError != null) {
                Text(
                    text = ui.aiError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasKey) {
                    Button(
                        onClick = onAskAi,
                        enabled = !ui.aiLoading,
                        shape = CircleShape,
                    ) {
                        Text(if (settings.aiBriefing.isBlank()) "联网研判" else "重新研判")
                    }
                    OutlinedButton(
                        onClick = onOpenAiSettings,
                        shape = CircleShape,
                    ) {
                        Text("配置")
                    }
                } else {
                    Button(
                        onClick = onOpenAiSettings,
                        shape = CircleShape,
                    ) {
                        Text("配置 AI")
                    }
                }
            }

            Text(
                text = if (hasKey) {
                    "点击后会先刷新公开数据，再把位置、关注列表与公开听况发送给你配置的 AI 服务。Key 只保存在本机。"
                } else {
                    "支持 OpenAI 兼容接口（默认 DeepSeek）。Key 只保存在本机应用私有目录，不内置任何密钥。"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
            )
        }
    }
}

@Composable
private fun ReportCard(
    report: ReportInfo,
    now: Long,
    onClick: ((Int) -> Unit)?,
) {
    val avatarColors = remember(report.callsign) {
        val palettes = listOf(listOf(QqBlue, QqBlueDeep), listOf(QqBlueDeep, QqViolet))
        val index = report.callsign.hashCode().absoluteValue % palettes.size
        palettes[index]
    }
    val noradId = report.noradId
    val onCardClick: (() -> Unit)? = if (onClick != null && noradId != null) {
        { onClick(noradId) }
    } else {
        null
    }
    SoftCard(
        onClick = onCardClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(avatarColors)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = report.callsign.take(2).uppercase().ifBlank { "AM" },
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = report.callsign.ifBlank { "未知呼号" },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = report.timeMs.relativeText(now),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = report.satelliteName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ReportStatusChip(report.status)
                    if (report.grid.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "GRID ${report.grid}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
