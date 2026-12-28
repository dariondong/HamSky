package dev.dariondong.hamsky.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.dariondong.hamsky.ai.LocalBriefing
import dev.dariondong.hamsky.data.DataSnapshot
import dev.dariondong.hamsky.data.ReportInfo
import dev.dariondong.hamsky.data.RssItem
import dev.dariondong.hamsky.ui.NewsState
import dev.dariondong.hamsky.ui.UiState
import dev.dariondong.hamsky.ui.components.EmptyState
import dev.dariondong.hamsky.ui.components.ErrorBanner
import dev.dariondong.hamsky.ui.components.MarkdownText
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
import java.time.LocalTime

private enum class FeedSection(val label: String) {
    REPORTS("实时听况"),
    NEWS("RSS 订阅"),
}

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
    news: NewsState,
    onAskAi: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenSatellite: (Int) -> Unit,
    onRefreshReports: () -> Unit,
    onRefreshNews: (Boolean) -> Unit,
    onTranslateNews: (RssItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var section by remember { mutableStateOf(FeedSection.REPORTS) }
    val now by rememberNow(intervalMs = 30_000L)
    val reportsLoading = section == FeedSection.REPORTS && ui.refreshing
    val newsLoading = section == FeedSection.NEWS && news.loading

    LaunchedEffect(section) {
        if (section == FeedSection.NEWS) onRefreshNews(false)
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "电波动态",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    if (section == FeedSection.NEWS) onRefreshNews(true) else onRefreshReports()
                },
                enabled = !reportsLoading && !newsLoading,
            ) {
                if (reportsLoading || newsLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(19.dp),
                        strokeWidth = 2.dp,
                        color = QqBlue,
                    )
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = QqBlue)
                }
            }
        }
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QqChoiceChip(
                text = FeedSection.REPORTS.label,
                selected = section == FeedSection.REPORTS,
                onClick = { section = FeedSection.REPORTS },
            )
            QqChoiceChip(
                text = FeedSection.NEWS.label,
                selected = section == FeedSection.NEWS,
                onClick = { section = FeedSection.NEWS },
            )
        }

        AnimatedContent(
            targetState = section,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                (
                    fadeIn(tween(220)) + slideInHorizontally(tween(240)) { if (forward) it / 7 else -it / 7 }
                    ) togetherWith (
                    fadeOut(tween(150)) + slideOutHorizontally(tween(200)) { if (forward) -it / 7 else it / 7 }
                    )
            },
            label = "feed-section",
        ) { target ->
            when (target) {
                FeedSection.REPORTS -> ReportsPage(
                    ui = ui,
                    nowMs = now,
                    onAskAi = onAskAi,
                    onOpenAiSettings = onOpenAiSettings,
                    onOpenSatellite = onOpenSatellite,
                )
                FeedSection.NEWS -> NewsPage(
                    ui = ui,
                    news = news,
                    nowMs = now,
                    onOpenAiSettings = onOpenAiSettings,
                    onRefreshNews = onRefreshNews,
                    onTranslateNews = onTranslateNews,
                )
            }
        }
    }
}

@Composable
private fun ReportsPage(
    ui: UiState,
    nowMs: Long,
    onAskAi: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenSatellite: (Int) -> Unit,
) {
    var filter by remember { mutableStateOf(FeedFilter.ALL) }
    val reports = remember(ui.reports, filter) {
        if (filter.status == null) ui.reports else ui.reports.filter { it.status == filter.status }
    }
    val localBriefing = remember(ui.satellites, ui.summaries, ui.passes, ui.settings, nowMs) {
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
            nowMs = nowMs,
        )
    }
    val satIds = remember(ui.satellites) { ui.satellites.map { it.noradId }.toSet() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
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
                    message = "过去 24 小时暂无符合条件的报告，稍后刷新试试。",
                )
            }
        } else {
            items(reports, key = { "report-${it.id}" }) { report ->
                ReportCard(
                    report = report,
                    now = nowMs,
                    onClick = report.noradId?.takeIf { it in satIds }?.let { onOpenSatellite },
                )
            }
        }
    }
}

@Composable
private fun NewsPage(
    ui: UiState,
    news: NewsState,
    nowMs: Long,
    onOpenAiSettings: () -> Unit,
    onRefreshNews: (Boolean) -> Unit,
    onTranslateNews: (RssItem) -> Unit,
) {
    var sourceFilter by remember { mutableStateOf<String?>(null) }
    val sources = remember(news.items) {
        news.items.map { it.sourceId to it.sourceName }.distinctBy { it.first }
    }
    val filtered = remember(news.items, sourceFilter) {
        if (sourceFilter == null) news.items else news.items.filter { it.sourceId == sourceFilter }
    }
    LaunchedEffect(sources) {
        if (sourceFilter != null && sources.none { it.first == sourceFilter }) sourceFilter = null
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (sources.isNotEmpty()) {
            item(key = "news-sources") {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QqChoiceChip(
                        text = "全部",
                        selected = sourceFilter == null,
                        onClick = { sourceFilter = null },
                    )
                    sources.forEach { (id, name) ->
                        QqChoiceChip(
                            text = name,
                            selected = sourceFilter == id,
                            onClick = { sourceFilter = id },
                        )
                    }
                }
            }
        }

        if (news.loading && news.items.isEmpty()) {
            item(key = "news-loading") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = QqBlue,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "正在加载订阅…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (!news.error.isNullOrBlank()) {
            item(key = "news-error") {
                ErrorBanner(
                    message = news.error.orEmpty(),
                    onRetry = { onRefreshNews(true) },
                )
            }
        }

        if (!news.loading && news.items.isEmpty() && news.error.isNullOrBlank()) {
            item(key = "news-empty") {
                EmptyState(
                    title = "暂无资讯",
                    message = "订阅源暂时没有返回内容，稍后刷新。",
                )
            }
        }

        if (filtered.isEmpty() && news.items.isNotEmpty()) {
            item(key = "news-filter-empty") {
                EmptyState(
                    title = "该订阅源暂无内容",
                    message = "切换其他来源或刷新后重试。",
                )
            }
        }

        items(filtered, key = { "rss-${it.id}" }) { item ->
            NewsCard(
                item = item,
                nowMs = nowMs,
                translated = news.translations[item.id],
                translating = item.id in news.translatingIds,
                error = news.translationErrors[item.id],
                hasAiKey = ui.settings.aiApiKey.isNotBlank(),
                onOpenAiSettings = onOpenAiSettings,
                onTranslate = { onTranslateNews(item) },
            )
        }
    }
}

@Composable
private fun NewsCard(
    item: RssItem,
    nowMs: Long,
    translated: dev.dariondong.hamsky.data.RssTranslation?,
    translating: Boolean,
    error: String?,
    hasAiKey: Boolean,
    onOpenAiSettings: () -> Unit,
    onTranslate: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    SoftCard(
        modifier = Modifier.animateContentSize(),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            QqTag(item.sourceName, QqBlue)
            Spacer(Modifier.width(8.dp))
            if (item.publishedMs > 0) {
                Text(
                    text = item.publishedMs.relativeText(nowMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = translated?.title ?: item.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        if (translated != null && translated.title != item.title) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val summary = translated?.summary?.ifBlank { item.summary } ?: item.summary
        if (summary.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (error != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (translated != null) {
                QqTag("AI 译文", QqBlue)
            }
            Spacer(Modifier.weight(1f))
            if (item.link.isNotBlank()) {
                TextButton(onClick = { runCatching { uriHandler.openUri(item.link) } }) {
                    Text("原文 ↗", style = MaterialTheme.typography.labelMedium)
                }
            }
            TextButton(
                onClick = { if (hasAiKey) onTranslate() else onOpenAiSettings() },
                enabled = !translating,
            ) {
                if (translating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 2.dp,
                        color = QqBlue,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("翻译中", style = MaterialTheme.typography.labelMedium)
                } else {
                    Text(
                        text = if (translated == null) "AI 翻译" else "重新翻译",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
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
    val hasBriefing = settings.aiBriefing.isNotBlank()
    val title = if (hasBriefing) "AI 研判" else "守听简报"

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(
            modifier = Modifier
                .animateContentSize()
                .padding(16.dp),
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
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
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
                    Text("正在生成…", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                SelectionContainer {
                    MarkdownText(
                        text = settings.aiBriefing.ifBlank { localBriefing },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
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
                        Text(if (hasBriefing) "重新研判" else "联网研判")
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
        val index = (report.callsign.hashCode() and 0x7FFFFFFF) % palettes.size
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
                    style = MaterialTheme.typography.labelMedium,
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
