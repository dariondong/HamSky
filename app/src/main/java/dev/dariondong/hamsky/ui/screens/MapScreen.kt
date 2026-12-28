package dev.dariondong.hamsky.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.parodison.orbit.core.satellite.model.toSatellite
import dev.dariondong.hamsky.data.SatInfo
import dev.dariondong.hamsky.ui.UiState
import dev.dariondong.hamsky.ui.components.EmptyState
import dev.dariondong.hamsky.ui.components.QqTag
import dev.dariondong.hamsky.ui.components.SatelliteMapView
import dev.dariondong.hamsky.ui.components.SectionHeader
import dev.dariondong.hamsky.ui.components.SoftCard
import dev.dariondong.hamsky.ui.components.rememberNow
import dev.dariondong.hamsky.ui.theme.QqAmber
import dev.dariondong.hamsky.ui.theme.QqBlue
import dev.dariondong.hamsky.ui.theme.QqGreen
import dev.dariondong.hamsky.util.elevationText
import dev.dariondong.hamsky.util.latLonToMaidenhead
import dev.dariondong.hamsky.util.maidenheadToLatLon
import dev.dariondong.hamsky.util.clockText
import dev.dariondong.hamsky.util.dayLabel
import kotlin.math.roundToInt
import kotlin.time.Instant

@Composable
fun MapScreen(
    ui: UiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sat = ui.selectedSatellite
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("卫星轨迹", style = MaterialTheme.typography.titleMedium)
                if (sat != null) {
                    Text(
                        sat.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (sat == null) {
            EmptyState(
                title = "没有选中的卫星",
                message = "返回卫星详情后重试。",
                actionLabel = "返回",
                onAction = onBack,
                modifier = Modifier.weight(1f),
            )
            return@Column
        }

        val now by rememberNow(intervalMs = 1_000L)
        val settings = ui.settings
        val satellite = remember(sat.omm) { runCatching { sat.omm.toSatellite() }.getOrNull() }
        val subPoint = remember(satellite, now / 1000) {
            satellite?.let {
                runCatching { it.subPointAt(Instant.fromEpochMilliseconds(now)) }.getOrNull()
            }
        }
        val initialCenterLon = remember(sat.noradId) {
            satellite?.let {
                runCatching {
                    it.subPointAt(Instant.fromEpochMilliseconds(System.currentTimeMillis())).longitudeDeg
                }.getOrNull()
            }
        }
        val reports = remember(ui.reports, sat.noradId) {
            ui.reports.filter { it.noradId == sat.noradId }
        }
        val heardReports = remember(reports) {
            reports.filter { it.status == "Heard" || it.status == "Crew Active" }
        }
        val gridCounts = remember(heardReports) {
            heardReports.mapNotNull { report ->
                report.grid.trim().uppercase().takeIf { it.length >= 4 }?.take(4)
            }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
        }
        val passes = remember(ui.passes, sat.noradId, now) {
            ui.passes.filter { it.noradId == sat.noradId && it.losMs > now }.sortedBy { it.aosMs }
        }
        val observerGrid = latLonToMaidenhead(settings.observerLat, settings.observerLon)
        val currentPass = passes.firstOrNull { now in it.aosMs..it.losMs }
        val nextPass = passes.firstOrNull { it.aosMs > now }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "map") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.35f)
                        .clip(RoundedCornerShape(24.dp)),
                ) {
                    SatelliteMapView(
                        sat = sat,
                        observerLat = settings.observerLat,
                        observerLon = settings.observerLon,
                        observerGrid = observerGrid,
                        reports = reports,
                        modifier = Modifier.fillMaxSize(),
                        interactive = true,
                        fillViewport = true,
                        initialCenterLon = initialCenterLon,
                        showLabels = true,
                    )
                }
            }

            item(key = "legend") {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LegendItem(QqBlue, "卫星与轨迹")
                    LegendItem(QqGreen, "收听网格")
                    LegendItem(QqAmber, "我的网格 $observerGrid")
                }
            }

            item(key = "overview") {
                SoftCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    MapInfoRow(
                        label = "当前星下点",
                        value = subPoint?.let {
                            latLonToMaidenhead(it.latitudeDeg, it.longitudeDeg)
                        } ?: "—",
                        detail = subPoint?.let {
                            "${it.latitudeDeg.toString().take(6)}°, ${it.longitudeDeg.toString().take(7)}° · ${it.altitudeKm.roundToInt()} km"
                        },
                    )
                    MapDivider()
                    MapInfoRow(
                        label = "观察网格",
                        value = observerGrid,
                        detail = "${settings.locationLabel} · 约 ${"%.2f".format(settings.observerLat)}°, ${"%.2f".format(settings.observerLon)}°",
                    )
                    MapDivider()
                    MapInfoRow(
                        label = "下一场过境",
                        value = when {
                            currentPass != null -> "正在过境"
                            nextPass != null -> "${nextPass.aosMs.dayLabel(now)} ${nextPass.aosMs.clockText()}"
                            else -> "—"
                        },
                        detail = (currentPass ?: nextPass)?.let {
                            "最高仰角 ${elevationText(it.maxElevation)} · ${it.frequencyLabel ?: "频率未知"} ${it.mode.orEmpty()}".trim()
                        },
                    )
                }
            }

            item(key = "heard-title") {
                SectionHeader(
                    title = "收听网格",
                    trailing = if (heardReports.isEmpty()) null else "${heardReports.size} 条报告",
                )
            }

            item(key = "heard") {
                SoftCard(contentPadding = PaddingValues(16.dp)) {
                    if (gridCounts.isEmpty()) {
                        Text(
                            text = "这颗卫星暂无可定位的公开听到报告。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = "报告网格",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            gridCounts.take(12).forEach { (grid, count) ->
                                QqTag(
                                    text = if (count > 1) "$grid ×$count" else grid,
                                    color = QqGreen,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        val summary = reports.take(6).joinToString(" · ") { report ->
                            val grid = report.grid.ifBlank { "—" }
                            "${report.callsign.ifBlank { "未知" }} $grid"
                        }
                        if (summary.isNotBlank()) {
                            Text(
                                text = summary,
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
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MapInfoRow(
    label: String,
    value: String,
    detail: String? = null,
) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
        )
        if (!detail.isNullOrBlank()) {
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MapDivider() {
    androidx.compose.material3.HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    )
}
