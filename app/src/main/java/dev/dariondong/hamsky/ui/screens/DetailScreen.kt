package dev.dariondong.hamsky.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.parodison.orbit.core.satellite.ObserverCoordinates
import com.parodison.orbit.core.satellite.model.toSatellite
import dev.dariondong.hamsky.data.PassWindow
import dev.dariondong.hamsky.data.ReportInfo
import dev.dariondong.hamsky.data.SatInfo
import dev.dariondong.hamsky.ui.UiState
import dev.dariondong.hamsky.ui.components.ActivityChip
import dev.dariondong.hamsky.ui.components.EmptyState
import dev.dariondong.hamsky.ui.components.PassCard
import dev.dariondong.hamsky.ui.components.PolarPlot
import dev.dariondong.hamsky.ui.components.QqChoiceChip
import dev.dariondong.hamsky.ui.components.QqTag
import dev.dariondong.hamsky.ui.components.ReportStatusChip
import dev.dariondong.hamsky.ui.components.QqStarButton
import dev.dariondong.hamsky.ui.components.SatelliteMapView
import dev.dariondong.hamsky.ui.components.SatelliteVisual
import dev.dariondong.hamsky.ui.components.SectionHeader
import dev.dariondong.hamsky.ui.components.SoftCard
import dev.dariondong.hamsky.ui.components.rememberNow
import dev.dariondong.hamsky.ui.theme.QqBlue
import dev.dariondong.hamsky.ui.theme.QqGreen
import dev.dariondong.hamsky.ui.theme.QqViolet
import dev.dariondong.hamsky.util.azimuthCompass
import dev.dariondong.hamsky.util.addPassToCalendar
import dev.dariondong.hamsky.util.clockText
import dev.dariondong.hamsky.util.clockSecondsText
import dev.dariondong.hamsky.util.dayLabel
import dev.dariondong.hamsky.util.dopplerShiftHz
import dev.dariondong.hamsky.util.elevationText
import dev.dariondong.hamsky.util.formatFrequency
import dev.dariondong.hamsky.util.formatFrequencyNarrow
import dev.dariondong.hamsky.util.latLonToMaidenhead
import dev.dariondong.hamsky.util.remainingSecondsText
import dev.dariondong.hamsky.util.reportStatusLabel
import dev.dariondong.hamsky.util.relativeText
import kotlin.time.Instant
import kotlin.math.abs

@Composable
fun DetailScreen(
    ui: UiState,
    onBack: () -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onOpenMap: () -> Unit,
    onSubmitReport: (
        apiName: String,
        report: String,
        callsign: String,
        grid: String,
        onResult: (Boolean, String?) -> Unit,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sat = ui.selectedSatellite
    val settings = ui.settings
    val context = LocalContext.current
    var showReport by remember { mutableStateOf(false) }
    var showPassPicker by remember { mutableStateOf(false) }
    val now by rememberNow(intervalMs = 30_000L)
    val passesForSat = remember(ui.passes, sat?.noradId, now) {
        sat?.let { current ->
            ui.passes.filter { it.noradId == current.noradId && it.losMs > now }.sortedBy { it.aosMs }
        }.orEmpty()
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
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = "卫星详情",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            if (sat != null) {
                val isFavorite = sat.noradId in settings.favorites
                QqStarButton(
                    isFavorite = isFavorite,
                    onClick = { onToggleFavorite(sat.noradId) },
                    iconSize = 24.dp,
                )
            }
        }

        if (sat == null) {
            EmptyState(
                title = "没有找到这颗卫星",
                message = "它可能已经从当前业余卫星星历中移除，返回列表重新选择。",
                actionLabel = "返回",
                onAction = onBack,
                modifier = Modifier.weight(1f),
            )
            return@Column
        }

        val satelliteReports = remember(ui.reports, sat.noradId) {
            ui.reports.filter { it.noradId == sat.noradId }
        }
        val recentReports = remember(satelliteReports) { satelliteReports.take(6) }
        val favorite = sat.noradId in settings.favorites

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "detail-hero") {
                DetailHero(sat = sat, aiFlagged = sat.noradId in ui.aiFlaggedNorads)
            }

            item(key = "detail-report") {
                SoftCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("收听报告", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (sat.reportModes.isEmpty()) {
                                    "这颗卫星暂无 AMSAT 报告模式"
                                } else {
                                    "听到、未听到或遥测结果可直接提交"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = { showReport = true },
                            enabled = sat.reportModes.isNotEmpty(),
                        ) {
                            Text("提交")
                        }
                    }
                }
            }

            item(key = "detail-sky") {
                LiveSkyCard(
                    sat = sat,
                    passes = passesForSat,
                    settings = settings,
                )
            }

            item(key = "detail-map-title") {
                SectionHeader("地面轨迹", trailing = "展开地图", onTrailingClick = onOpenMap)
            }

            item(key = "detail-map") {
                MapPreviewCard(
                    sat = sat,
                    reports = satelliteReports,
                    settings = settings,
                    onOpenMap = onOpenMap,
                )
            }

            item(key = "detail-pass-title") {
                SectionHeader(
                    title = "过境预报",
                    trailing = if (passesForSat.isNotEmpty()) "加入日程" else null,
                    onTrailingClick = { showPassPicker = true },
                )
            }

            if (passesForSat.isEmpty()) {
                item(key = "detail-pass-empty") {
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
                        Text(
                            text = if (!ui.passesReady) {
                                "正在计算这颗卫星的过境…"
                            } else {
                                "未来 48 小时没有高于 ${settings.minElevation}° 的过境。可以在「我的」降低最低仰角。"
                            },
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(
                    passesForSat.take(8),
                    key = { "detail-pass-${it.aosMs / 300_000L}" },
                ) { pass ->
                    PassCard(
                        pass = pass,
                        nowMs = now,
                        isFavorite = favorite,
                        onClick = { },
                        onToggleFavorite = { onToggleFavorite(sat.noradId) },
                        aiFlagged = pass.noradId in ui.aiFlaggedNorads,
                        showDay = true,
                        showSeconds = true,
                    )
                }
            }

            item(key = "detail-tx-title") {
                SectionHeader("发射机与频率", trailing = if (sat.transmitters.isEmpty()) null else "${sat.transmitters.size} 个")
            }

            item(key = "detail-tx") {
                TransmitterCard(sat = sat)
            }

            item(key = "detail-activity-title") {
                SectionHeader("公开听况", trailing = "最近 24 小时")
            }

            item(key = "detail-activity") {
                ActivityCard(sat = sat, reports = recentReports, now = now)
            }
        }
    }

    if (showPassPicker) {
        PassPickerDialog(
            passes = passesForSat,
            nowMs = now,
            onSelect = { pass ->
                showPassPicker = false
                addPassToCalendar(context, pass)
            },
            onDismiss = { showPassPicker = false },
        )
    }

    if (showReport && sat != null) {
        ReportDialog(
            sat = sat,
            callsign = settings.callsign,
            grid = latLonToMaidenhead(settings.observerLat, settings.observerLon),
            onSubmit = onSubmitReport,
            onDismiss = { showReport = false },
        )
    }
}

@Composable
private fun PassPickerDialog(
    passes: List<PassWindow>,
    nowMs: Long,
    onSelect: (PassWindow) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择要加入日程的过境") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                passes.forEach { pass ->
                    TextButton(
                        onClick = { onSelect(pass) },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(
                                text = "${pass.aosMs.dayLabel(nowMs)} ${pass.aosMs.clockSecondsText()}–${pass.losMs.clockSecondsText()}",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "最高 ${elevationText(pass.maxElevation)}" +
                                    (pass.frequencyLabel?.let { " · $it ${pass.mode.orEmpty()}".trimEnd() } ?: ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun ReportDialog(
    sat: SatInfo,
    callsign: String,
    grid: String,
    onSubmit: (
        apiName: String,
        report: String,
        callsign: String,
        grid: String,
        onResult: (Boolean, String?) -> Unit,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedMode by remember(sat.noradId) {
        mutableStateOf(sat.reportModes.firstOrNull()?.apiName.orEmpty())
    }
    var report by remember { mutableStateOf("Heard") }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var success by remember { mutableStateOf<String?>(null) }
    val reportOptions = buildList {
        add("Heard" to "听到")
        add("Not Heard" to "未听到")
        add("Telemetry Only" to "遥测")
        if (sat.reportModes.any { it.apiName.contains("Crew", ignoreCase = true) }) {
            add("Crew Active" to "航天员操作")
        }
    }

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = { Text("提交收听报告") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = sat.name,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "呼号 ${callsign.ifBlank { "未设置" }} · 网格 ${grid.ifBlank { "未设置" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("模式", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    sat.reportModes.forEach { mode ->
                        QqChoiceChip(
                            text = mode.displayName,
                            selected = selectedMode == mode.apiName,
                            onClick = { selectedMode = mode.apiName },
                        )
                    }
                }
                Text("结果", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    reportOptions.forEach { (value, label) ->
                        QqChoiceChip(
                            text = label,
                            selected = report == value,
                            onClick = { report = value },
                        )
                    }
                }
                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (success != null) {
                    Text(
                        text = success.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = QqGreen,
                    )
                }
            }
        },
        confirmButton = {
            if (success != null) {
                Button(onClick = onDismiss) { Text("关闭") }
            } else {
                Button(
                    onClick = {
                        if (selectedMode.isBlank()) {
                            error = "请选择报告模式"
                            return@Button
                        }
                        if (callsign.isBlank() || grid.isBlank()) {
                            error = "请先在「我的」设置呼号和位置"
                            return@Button
                        }
                        submitting = true
                        error = null
                        onSubmit(selectedMode, report, callsign, grid) { ok, message ->
                            submitting = false
                            if (ok) {
                                success = message ?: "已提交"
                            } else {
                                error = message ?: "提交失败"
                            }
                        }
                    },
                    enabled = !submitting,
                ) {
                    if (submitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text("提交")
                    }
                }
            }
        },
        dismissButton = {
            if (success == null) {
                TextButton(onClick = onDismiss, enabled = !submitting) { Text("取消") }
            }
        },
    )
}

@Composable
private fun DetailHero(sat: SatInfo, aiFlagged: Boolean = false) {
    val uriHandler = LocalUriHandler.current
    SoftCard(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = sat.name,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = sat.fullName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                ActivityChip(sat.activity)
            }
            Spacer(Modifier.width(10.dp))
            SatelliteVisual(sat = sat, size = 110.dp)
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            QqTag("NORAD ${sat.noradId}")
            if (sat.objectId.isNotBlank()) QqTag(sat.objectId)
            if (aiFlagged) QqTag("AI", QqViolet)
            if (sat.isSstv) QqTag("SSTV", QqViolet)
            sat.primaryTransmitter?.let { tx ->
                QqTag("${formatFrequency(tx.downlinkHz)} ${tx.mode}", QqBlue)
            }
        }
        if (sat.amsatNames.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = sat.amsatNames.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!sat.website.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = { runCatching { uriHandler.openUri(sat.website!!) } },
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
            ) {
                Text("更多卫星资料  ›", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun LiveSkyCard(
    sat: SatInfo,
    passes: List<PassWindow>,
    settings: dev.dariondong.hamsky.data.UserSettings,
) {
    val now by rememberNow(intervalMs = 1_000L)
    val satellite = remember(sat.omm) { runCatching { sat.omm.toSatellite() }.getOrNull() }
    val observer = remember(settings.observerLat, settings.observerLon, settings.observerAltM) {
        ObserverCoordinates(
            latitudeDeg = settings.observerLat,
            longitudeDeg = settings.observerLon,
            altitudeKm = settings.observerAltM / 1000.0,
        )
    }
    val angles = remember(satellite, observer, now) {
        satellite?.let {
            runCatching { it.lookAnglesFrom(observer, Instant.fromEpochMilliseconds(now)) }.getOrNull()
        }
    }
    val currentPass = passes.firstOrNull { now in it.aosMs..it.losMs }
    val nextPass = passes.firstOrNull { it.aosMs > now }
    val primary = sat.primaryTransmitter

    SoftCard(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("实时位置", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            when {
                currentPass != null -> QqTag("正在过境", QqGreen)
                angles != null && angles.elevationDeg >= 0 -> QqTag("地平线上", QqBlue)
                else -> QqTag("地平线下", MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (angles == null) {
            Text(
                text = "无法用当前星历计算这颗卫星的位置。请刷新轨道数据。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SoftCard
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            PolarPlot(
                azimuthDeg = angles.azimuthDeg,
                elevationDeg = angles.elevationDeg,
                modifier = Modifier.size(146.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricRow("仰角", "${angles.elevationDeg.toInt().coerceAtLeast(0)}°", if (angles.elevationDeg >= 0) null else "在地平线下")
                MetricRow("方位", "${angles.azimuthDeg.toInt()}° ${azimuthCompass(angles.azimuthDeg)}")
                MetricRow("距离", if (angles.rangeKm >= 1000) "${(angles.rangeKm / 1000).toInt()}k km" else "${angles.rangeKm.toInt()} km")
                if (primary?.downlinkHz != null) {
                    val shift = dopplerShiftHz(primary.downlinkHz!!, angles.rangeRateKmPerSec)
                    val corrected = primary.downlinkHz!! + shift
                    MetricRow(
                        label = "多普勒",
                        value = formatFrequencyNarrow(corrected),
                        detail = "${if (shift >= 0) "+" else "−"}${abs(shift) / 1000.0}.${abs(shift) % 1000 / 100} kHz",
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        val line = when {
            currentPass != null -> "正在过境 · 还剩 ${remainingSecondsText(now, currentPass.losMs)} · 最高 ${currentPass.maxElevation.toInt()}°"
            nextPass != null -> "下一场 ${nextPass.aosMs.dayLabel(now)} ${nextPass.aosMs.clockSecondsText()} · 还有 ${remainingSecondsText(now, nextPass.aosMs)} · 最高 ${nextPass.maxElevation.toInt()}°"
            else -> "未来 48 小时暂无可见过境"
        }
        Text(
            text = line,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MetricRow(
    label: String,
    value: String,
    detail: String? = null,
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        if (detail != null) {
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MapPreviewCard(
    sat: SatInfo,
    reports: List<ReportInfo>,
    settings: dev.dariondong.hamsky.data.UserSettings,
    onOpenMap: () -> Unit,
) {
    val observerGrid = latLonToMaidenhead(settings.observerLat, settings.observerLon)
    SoftCard(contentPadding = PaddingValues(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f)
                .clip(RoundedCornerShape(16.dp))
                .clickable { onOpenMap() },
        ) {
            SatelliteMapView(
                sat = sat,
                observerLat = settings.observerLat,
                observerLon = settings.observerLon,
                observerGrid = observerGrid,
                reports = reports,
                modifier = Modifier.fillMaxSize(),
                interactive = false,
                fillViewport = false,
                showLabels = false,
            )
        }
    }
}

@Composable
private fun TransmitterCard(sat: SatInfo) {
    val uriHandler = LocalUriHandler.current
    val shown = sat.transmitters.take(8)
    SoftCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        if (shown.isEmpty()) {
            Text(
                text = "暂无这颗卫星的发射机频率数据。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        } else {
            shown.forEachIndexed { index, tx ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QqTag(tx.mode, QqBlue)
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "↓ ${formatFrequency(tx.downlinkHz)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            tx.uplinkHz?.let {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "↑ ${formatFrequency(it)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (tx.description.isNotBlank() && tx.description != "—") {
                            Text(
                                text = tx.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    QqTag(dev.dariondong.hamsky.util.bandName(tx.downlinkHz), MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (sat.transmitters.size > shown.size) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Text(
                    text = "另有 ${sat.transmitters.size - shown.size} 个发射机。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
            }
        }
        if (!sat.website.isNullOrBlank()) {
            TextButton(
                onClick = { runCatching { uriHandler.openUri(sat.website!!) } },
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
            ) {
                Text("查看卫星资料与频率  ›", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun ActivityCard(
    sat: SatInfo,
    reports: List<ReportInfo>,
    now: Long,
) {
    SoftCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        Row(
            modifier = Modifier.padding(vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActivityChip(sat.activity)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = sat.latestStatus?.let { reportStatusLabel(it) } ?: "暂无状态报告",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = buildString {
                        sat.latestCallsign?.let { append("$it · ") }
                        sat.latestGrid?.let { append("$it · ") }
                        sat.latestReportMs?.let { append("${it.relativeText(now)}") }
                    }.ifBlank { "暂无公开听况" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (sat.reportCount > 0) {
                QqTag("历史 ${sat.reportCount} 条")
            }
        }
        if (reports.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            reports.forEachIndexed { index, report ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
                Row(
                    modifier = Modifier.padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReportStatusChip(report.status)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = report.callsign.ifBlank { "未知呼号" },
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (report.grid.isNotBlank()) {
                        Text(
                            text = report.grid,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = report.timeMs.relativeText(now),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
