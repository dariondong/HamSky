package dev.dariondong.hamsky.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.dariondong.hamsky.data.PassWindow
import dev.dariondong.hamsky.data.ReportInfo
import dev.dariondong.hamsky.data.RssItem
import dev.dariondong.hamsky.data.SatelliteActivity
import dev.dariondong.hamsky.data.SatInfo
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
import dev.dariondong.hamsky.ui.theme.QqViolet
import dev.dariondong.hamsky.ui.theme.QqGreen
import dev.dariondong.hamsky.util.clockText
import dev.dariondong.hamsky.util.decodeActivities
import dev.dariondong.hamsky.util.countdownText
import dev.dariondong.hamsky.util.dayLabel
import dev.dariondong.hamsky.util.elevationText
import dev.dariondong.hamsky.util.formatFrequency
import dev.dariondong.hamsky.util.AiSatelliteLookup
import dev.dariondong.hamsky.util.endMs
import dev.dariondong.hamsky.util.isExpired
import dev.dariondong.hamsky.util.localTimeText
import dev.dariondong.hamsky.util.startMs
import dev.dariondong.hamsky.util.remainingText
import dev.dariondong.hamsky.util.relativeText
import java.time.LocalTime

private enum class FeedSection(val label: String) {
    REPORTS("实时听况"),
    ACTIVITY("卫星活动"),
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
    onAskActivities: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenSatellite: (Int) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onRefreshReports: () -> Unit,
    onRefreshNews: (Boolean) -> Unit,
    onTranslateNews: (RssItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var section by remember { mutableStateOf(FeedSection.REPORTS) }
    val now by rememberNow(intervalMs = 30_000L)
    val reportsLoading = section == FeedSection.REPORTS && ui.refreshing
    val newsLoading = section == FeedSection.NEWS && news.loading
    val loading = reportsLoading || newsLoading

    LaunchedEffect(section) {
        if (section == FeedSection.NEWS) onRefreshNews(false)
    }

    Column(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 2.dp),
        ) {
            Text(
                text = "动态",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.Center),
            )
            if (section != FeedSection.ACTIVITY) {
                IconButton(
                    onClick = {
                        if (section == FeedSection.NEWS) onRefreshNews(true) else onRefreshReports()
                    },
                    enabled = !loading,
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(19.dp),
                            strokeWidth = 2.dp,
                            color = QqBlue,
                        )
                    } else {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = "刷新",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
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
                text = FeedSection.ACTIVITY.label,
                selected = section == FeedSection.ACTIVITY,
                onClick = { section = FeedSection.ACTIVITY },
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
                    onToggleFavorite = onToggleFavorite,
                )
                FeedSection.ACTIVITY -> ActivityPage(
                    ui = ui,
                    nowMs = now,
                    onAskActivities = onAskActivities,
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
    onToggleFavorite: (Int) -> Unit,
) {
    var filter by remember { mutableStateOf(FeedFilter.ALL) }
    val reports = remember(ui.reports, filter) {
        if (filter.status == null) ui.reports else ui.reports.filter { it.status == filter.status }
    }
    val satIds = remember(ui.satellites) { ui.satellites.map { it.noradId }.toSet() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "feed-tracking") {
            TrackingPanel(
                ui = ui,
                nowMs = nowMs,
                onAskAi = onAskAi,
                onOpenAiSettings = onOpenAiSettings,
                onOpenSatellite = onOpenSatellite,
                onToggleFavorite = onToggleFavorite,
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
private fun ActivityPage(
    ui: UiState,
    nowMs: Long,
    onAskActivities: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenSatellite: (Int) -> Unit,
) {
    val settings = ui.settings
    val hasKey = settings.aiApiKey.isNotBlank()
    val tickNow by rememberNow(intervalMs = if (ui.aiActivityLoading) 1000L else 60_000L)
    val satelliteLookup = remember(ui.satellites) { AiSatelliteLookup(ui.satellites) }
    var showTrace by remember { mutableStateOf(true) }
    LaunchedEffect(ui.aiActivityLoading) {
        if (ui.aiActivityLoading) showTrace = true
    }
    val cards = remember(settings.aiActivitiesJson, nowMs / 60_000) {
        decodeActivities(settings.aiActivitiesJson).activities
            .filterNot { it.isExpired(nowMs) }
            .sortedBy { it.startMs() ?: Long.MAX_VALUE }
            .take(16)
    }
    val uriHandler = LocalUriHandler.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "activity-title") {
            SectionHeader(
                title = "卫星活动",
                trailing = when {
                    ui.aiActivityLoading -> "更新中…"
                    !hasKey -> "配置 AI"
                    else -> "AI 联网"
                },
                onTrailingClick = when {
                    ui.aiActivityLoading -> null
                    !hasKey -> onOpenAiSettings
                    else -> onAskActivities
                },
            )
        }
        if (ui.aiActivityLoading) {
            item(key = "activity-progress") {
                SoftCard(contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = QqBlue,
                        )
                        val elapsed = if (ui.aiActivityStartedAtMs > 0L) {
                            ((tickNow - ui.aiActivityStartedAtMs).coerceAtLeast(0L) / 1000L)
                        } else {
                            0L
                        }
                        Text(
                            text = "正在联网检索卫星活动，已用时 ${elapsed} 秒…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (ui.aiActivityError != null) {
            item(key = "activity-error") {
                ErrorBanner(
                    message = ui.aiActivityError.orEmpty(),
                    onRetry = if (hasKey) onAskActivities else null,
                )
            }
        }
        if (showTrace && ui.aiActivityTrace.isNotEmpty()) {
            item(key = "activity-trace") {
                SoftCard(contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "AI 本次操作日志",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { showTrace = false },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "关闭 AI 操作日志",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Text(
                            text = ui.aiActivityTrace.joinToString("\n"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (cards.isEmpty() && !ui.aiActivityLoading) {
            item(key = "activity-empty") {
                EmptyState(
                    title = "还没有卫星活动",
                    message = if (hasKey) {
                        "点「AI 联网」检索最近的 SSTV、ARISS、卫星发射和通联活动。"
                    } else {
                        "先在「我的」配置 AI 服务，才能联网生成活动卡片。"
                    },
                    actionLabel = if (hasKey) "AI 联网" else "配置 AI",
                    onAction = if (hasKey) onAskActivities else onOpenAiSettings,
                )
            }
        } else {
            items(cards) { card ->
                SoftCard(contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(card.title, style = MaterialTheme.typography.titleMedium)
                        if (card.summary.isNotBlank()) {
                            Text(
                                text = card.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val timeText = card.localTimeText(nowMs)
                        if (timeText.isNotBlank()) {
                            val hasStructuredTime = card.startMs() != null || card.endMs() != null
                            Text(
                                text = "${if (hasStructuredTime) "本地时间" else "时间"}：$timeText",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val linkedNames = if (card.satelliteNorads.isNotEmpty()) {
                            card.satelliteNorads.mapNotNull { id ->
                                satelliteLookup.findNorad(id)?.name
                            }.ifEmpty { card.satellites }
                        } else {
                            card.satellites
                        }
                        if (linkedNames.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                linkedNames.forEach { name ->
                                    val sat = satelliteLookup.findName(name)
                                    val next = sat?.let { found ->
                                        ui.passes
                                            .filter { it.noradId == found.noradId && it.losMs > nowMs }
                                            .minByOrNull { it.aosMs }
                                    }
                                    if (sat != null) {
                                        TextButton(
                                            onClick = { onOpenSatellite(sat.noradId) },
                                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                                        ) {
                                            Text(
                                                buildString {
                                                    append(sat.name)
                                                    if (next != null) {
                                                        append(" · 下次 ")
                                                        append(next.aosMs.clockText())
                                                        append(" · ")
                                                        append(elevationText(next.maxElevation))
                                                    }
                                                },
                                            )
                                        }
                                    } else {
                                        QqTag(name, QqBlue)
                                    }
                                }
                            }
                        }
                        val source = card.source.trim()
                        if (source.startsWith("http://") || source.startsWith("https://")) {
                            TextButton(
                                onClick = { runCatching { uriHandler.openUri(source) } },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                            ) { Text("查看来源") }
                        } else if (source.isNotBlank()) {
                            Text(
                                text = "来源：$source",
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

private data class TrackPick(
    val sat: SatInfo,
    val nextPass: PassWindow?,
    val aiFlagged: Boolean,
)

private fun buildTrackingPicks(
    satellites: List<SatInfo>,
    passes: List<PassWindow>,
    favorites: Set<Int>,
    aiFlaggedNorads: Set<Int>,
    nowMs: Long,
): List<TrackPick> {
    val nextByNorad = passes
        .filter { !it.isHighOrbit && it.aosMs > nowMs }
        .groupBy { it.noradId }
        .mapValues { (_, list) -> list.minByOrNull { it.aosMs }!! }
    val candidates = satellites
        .filter {
            it.omm.meanMotion >= 11.25 &&
                (it.noradId in favorites || it.recentHeardCount > 0 || it.transmitters.isNotEmpty())
        }
    val mentioned = aiFlaggedNorads
    return candidates
        .filter { it.noradId in favorites || it.recentHeardCount > 0 || it.noradId in mentioned }
        .map { sat ->
            TrackPick(
                sat = sat,
                nextPass = nextByNorad[sat.noradId]
                    ?.takeIf { it.aosMs <= nowMs + 24L * 60L * 60L * 1000L },
                aiFlagged = sat.noradId in mentioned,
            )
        }
        .sortedWith(
            compareByDescending<TrackPick> { it.aiFlagged }
            .thenByDescending { it.sat.recentHeardCount }
            .thenByDescending { it.sat.noradId in favorites }
            .thenBy { it.nextPass?.aosMs ?: Long.MAX_VALUE },
        )
        .take(4)
}

@Composable
private fun TrackingPanel(
    ui: UiState,
    nowMs: Long,
    onAskAi: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenSatellite: (Int) -> Unit,
    onToggleFavorite: (Int) -> Unit,
) {
    val settings = ui.settings
    val hasAiKey = settings.aiApiKey.isNotBlank()
    val picks = remember(
        ui.satellites,
        ui.passes,
        ui.aiFlaggedNorads,
        settings.favorites,
        nowMs,
    ) {
        buildTrackingPicks(
            satellites = ui.satellites,
            passes = ui.passes,
            favorites = settings.favorites,
            aiFlaggedNorads = ui.aiFlaggedNorads,
            nowMs = nowMs,
        )
    }
    var showSummary by remember { mutableStateOf(false) }

    SoftCard(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("推荐跟踪", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "按听况与 AI 联网结果排序",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (ui.aiLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = QqBlue,
                )
            } else if (!hasAiKey) {
                TextButton(onClick = onOpenAiSettings) { Text("配置 AI") }
            } else {
                TextButton(onClick = onAskAi) {
                    Text(if (settings.aiBriefing.isBlank()) "AI 联网" else "刷新")
                }
                TextButton(onClick = onOpenAiSettings) { Text("配置") }
            }
        }

        if (ui.aiError != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = ui.aiError.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(Modifier.height(4.dp))
        if (picks.isEmpty()) {
            Text(
                text = "暂无可推荐的活跃低轨卫星。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            picks.forEachIndexed { index, pick ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                }
                TrackingRow(
                    pick = pick,
                    nowMs = nowMs,
                    isFavorite = pick.sat.noradId in settings.favorites,
                    onClick = { onOpenSatellite(pick.sat.noradId) },
                    onToggleFavorite = { onToggleFavorite(pick.sat.noradId) },
                )
            }
        }

        if (hasAiKey && settings.aiBriefing.isNotBlank()) {
            TextButton(
                onClick = { showSummary = !showSummary },
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
            ) {
                Text(if (showSummary) "收起 AI 摘要" else "AI 联网摘要")
            }
            AnimatedVisibility(visible = showSummary) {
                SelectionContainer {
                    MarkdownText(
                        text = settings.aiBriefing,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackingRow(
    pick: TrackPick,
    nowMs: Long,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val sat = pick.sat
    val pass = pick.nextPass
    val passText = when {
        pass != null -> "下次过境 ${pass.aosMs.dayLabel(nowMs)} ${pass.aosMs.clockText()} · 最高 ${elevationText(pass.maxElevation)}"
        isFavorite -> "24 小时内暂无可见过境"
        else -> "关注后只计算这颗卫星的过境"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = sat.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = passText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val radio = pass?.frequencyLabel?.let { freq ->
                "$freq ${pass?.mode.orEmpty()}".trim()
            } ?: sat.primaryTransmitter?.let { tx ->
                "${formatFrequency(tx.downlinkHz)} ${tx.mode.orEmpty()}".trim()
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (pick.aiFlagged) {
                    QqTag("AI", QqViolet)
                }
                if (sat.recentHeardCount > 0) {
                    QqTag("近期听到 · ${sat.recentHeardCount} 次", QqGreen)
                }
                if (!radio.isNullOrBlank()) {
                    QqTag(radio, QqBlue)
                }
                if (sat.isSstv) {
                    QqTag("SSTV", QqViolet)
                }
            }
        }
        TextButton(onClick = onToggleFavorite) {
            Text(if (isFavorite) "已跟踪" else "跟踪")
        }
    }
}

@Composable
private fun ReportCard(
    report: ReportInfo,
    now: Long,
    onClick: ((Int) -> Unit)?,
) {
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
