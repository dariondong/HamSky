package dev.dariondong.hamsky.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.parodison.orbit.core.satellite.model.toSatellite
import dev.dariondong.hamsky.data.GeoPoint
import dev.dariondong.hamsky.data.ReportInfo
import dev.dariondong.hamsky.data.SatInfo
import dev.dariondong.hamsky.data.WorldMapData
import dev.dariondong.hamsky.ui.theme.QqAmber
import dev.dariondong.hamsky.ui.theme.QqBlue
import dev.dariondong.hamsky.ui.theme.QqGreen
import dev.dariondong.hamsky.util.maidenheadToLatLon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private data class MapProjection(
    val width: Float,
    val height: Float,
    val zoom: Float,
    val pan: Offset,
    val fillViewport: Boolean,
) {
    val baseScale: Float
        get() = if (fillViewport) {
            max(width / 360f, height / 180f)
        } else {
            min(width / 360f, height / 180f)
        }

    val scale: Float get() = baseScale * zoom

    fun point(lon: Double, lat: Double): Offset = Offset(
        x = width / 2f + pan.x + (lon * scale).toFloat(),
        y = height / 2f + pan.y - (lat * scale).toFloat(),
    )
}

private data class TrackData(
    val points: List<GeoPoint>,
    val startMs: Long,
    val stepMs: Long,
)

private data class ReportGridPoint(
    val grid: String,
    val lon: Double,
    val lat: Double,
    val count: Int,
)

private fun baseScale(width: Int, height: Int, fillViewport: Boolean): Float {
    if (width <= 0 || height <= 0) return 1f
    return if (fillViewport) {
        max(width / 360f, height / 180f)
    } else {
        min(width / 360f, height / 180f)
    }
}

private fun clampPan(
    pan: Offset,
    width: Int,
    height: Int,
    zoom: Float,
    fillViewport: Boolean,
): Offset {
    if (width <= 0 || height <= 0) return pan
    val base = baseScale(width, height, fillViewport)
    val maxX = max(0f, 180f * base * zoom - width / 2f)
    val maxY = max(0f, 90f * base * zoom - height / 2f)
    return Offset(
        x = pan.x.coerceIn(-maxX, maxX),
        y = pan.y.coerceIn(-maxY, maxY),
    )
}

@Composable
fun SatelliteMapView(
    sat: SatInfo,
    observerLat: Double,
    observerLon: Double,
    observerGrid: String,
    reports: List<ReportInfo>,
    modifier: Modifier = Modifier,
    interactive: Boolean = false,
    fillViewport: Boolean = false,
    initialCenterLon: Double? = null,
    showLabels: Boolean = interactive,
) {
    val context = LocalContext.current.applicationContext
    val world by produceState<List<List<GeoPoint>>>(initialValue = emptyList(), context) {
        value = withContext(Dispatchers.IO) { WorldMapData.load(context) }
    }
    val now by rememberNow(intervalMs = 1_000L)
    val satellite = remember(sat.omm) { runCatching { sat.omm.toSatellite() }.getOrNull() }
    val trackBucket = now / 30_000L
    val track = remember(satellite, trackBucket) {
        if (satellite == null) {
            null
        } else {
            runCatching {
                val start = now - 90 * 60_000L
                val from = Instant.fromEpochMilliseconds(start)
                val to = Instant.fromEpochMilliseconds(now + 150 * 60_000L)
                TrackData(
                    points = satellite.groundTrack(from, to, 1.minutes)
                        .map { GeoPoint(it.longitudeDeg, it.latitudeDeg) },
                    startMs = start,
                    stepMs = 60_000L,
                )
            }.getOrNull()
        }
    }
    val footprint = remember(satellite, trackBucket) {
        if (satellite == null) {
            null
        } else {
            runCatching {
                satellite.footprintPolygon(
                    at = Instant.fromEpochMilliseconds(now),
                    minElevationDeg = 0.0,
                    points = 72,
                ).map { GeoPoint(it.longitudeDeg, it.latitudeDeg) }
            }.getOrNull()
        }
    }
    val subPoint = remember(satellite, now) {
        satellite?.let {
            runCatching { it.subPointAt(Instant.fromEpochMilliseconds(now)) }.getOrNull()
        }
    }
    val reportGrids = remember(reports) {
        val counts = mutableMapOf<String, Int>()
        reports.forEach { report ->
            if (report.status != "Heard" && report.status != "Crew Active") return@forEach
            val grid = report.grid.trim().uppercase().takeIf { it.length >= 4 }?.take(4) ?: return@forEach
            counts[grid] = (counts[grid] ?: 0) + 1
        }
        counts.mapNotNull { (grid, count) ->
            val center = maidenheadToLatLon(grid) ?: return@mapNotNull null
            ReportGridPoint(grid, center.second, center.first, count)
        }.sortedByDescending { it.count }
    }

    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var initiallyCentered by remember(sat.noradId, fillViewport) { mutableStateOf(false) }

    LaunchedEffect(canvasSize, initialCenterLon, fillViewport, sat.noradId) {
        if (!initiallyCentered && canvasSize.width > 0 && initialCenterLon != null) {
            val target = Offset((-initialCenterLon * baseScale(canvasSize.width, canvasSize.height, fillViewport)).toFloat(), 0f)
            pan = clampPan(target, canvasSize.width, canvasSize.height, 1f, fillViewport)
            initiallyCentered = true
        }
    }

    val dark = isSystemInDarkTheme()
    val ocean = if (dark) Color(0xFF0D2130) else Color(0xFFE3F4FF)
    val land = if (dark) Color(0xFF1C2A35) else Color(0xFFF8FBFF)
    val landStroke = if (dark) Color(0xFF324857) else Color(0xFFC9D8E6)
    val gridColor = if (dark) Color(0xFF32546B) else Color(0xFFA9D6EF)
    val gridLabel = if (dark) Color(0xFF7FB2CD) else Color(0xFF5F8CA8)
    val markerText = if (dark) Color(0xFFE9F4FB) else Color(0xFF183348)
    val chipBackground = if (dark) Color(0xE61A2632) else Color(0xF2FFFFFF)
    val density = LocalDensity.current
    val fieldTextSize = with(density) { 9.sp.toPx() }
    val chipTextSize = with(density) { 10.sp.toPx() }
    val fieldCellThreshold = with(density) { 26.dp.toPx() }
    val fieldLabelThreshold = with(density) { 15.dp.toPx() }

    Box(
        modifier = modifier
            .onSizeChanged { canvasSize = it }
            .semantics { contentDescription = "卫星地面轨迹地图，包含 Maidenhead 收听网格" }
            .then(
                if (interactive) {
                    Modifier.pointerInput(interactive, fillViewport) {
                        detectTransformGestures { centroid, panChange, zoomChange, _ ->
                            if (canvasSize.width > 0 && canvasSize.height > 0) {
                                val w = canvasSize.width.toFloat()
                                val h = canvasSize.height.toFloat()
                                val newZoom = (zoom * zoomChange).coerceIn(1f, 8f)
                                val center = Offset(w / 2f, h / 2f)
                                val focus = centroid - center - pan
                                val newPan = centroid - center - focus * (newZoom / zoom) + panChange
                                pan = clampPan(newPan, canvasSize.width, canvasSize.height, newZoom, fillViewport)
                                zoom = newZoom
                            }
                        }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val projection = MapProjection(size.width, size.height, zoom, pan, fillViewport)
            drawRect(ocean)
            drawLand(world, projection, land, landStroke)
            drawMaidenheadGrid(
                projection = projection,
                gridColor = gridColor,
                labelColor = gridLabel,
                textSize = fieldTextSize,
                showLabels = showLabels && projection.scale * 20f >= fieldCellThreshold &&
                    projection.scale * 10f >= fieldLabelThreshold,
            )
            drawFootprint(footprint, projection, QqBlue.copy(alpha = 0.10f), QqBlue.copy(alpha = 0.32f))
            if (track != null && track.points.isNotEmpty()) {
                val currentIndex = ((now - track.startMs) / track.stepMs)
                    .toInt()
                    .coerceIn(0, track.points.lastIndex)
                drawTrack(track.points, 0, currentIndex, projection, QqBlue.copy(alpha = 0.35f), 1.4.dp.toPx())
                drawTrack(track.points, currentIndex, track.points.lastIndex, projection, QqBlue, 2.dp.toPx())
            }
            drawReportGrids(reportGrids, projection)
            drawObserver(observerLat, observerLon, projection, QqAmber)
            if (subPoint != null) {
                drawSatelliteMarker(projection.point(subPoint.longitudeDeg, subPoint.latitudeDeg))
            }
            if (showLabels) {
                val chipPaint = Paint().apply {
                    isAntiAlias = true
                    color = markerText.toArgb()
                    textSize = chipTextSize
                    textAlign = Paint.Align.CENTER
                }
                drawChipLabel(
                    text = observerGrid,
                    anchor = projection.point(observerLon, observerLat) + Offset(0f, -12f),
                    background = QqAmber,
                    paint = chipPaint,
                    textSize = chipTextSize,
                    textColor = Color.White,
                )
                val label = sat.name.take(16)
                if (subPoint != null) {
                    drawChipLabel(
                        text = label,
                        anchor = projection.point(subPoint.longitudeDeg, subPoint.latitudeDeg) + Offset(0f, -12f),
                        background = QqBlue,
                        paint = chipPaint,
                        textSize = chipTextSize,
                        textColor = Color.White,
                    )
                }
            }
        }

        if (interactive) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .clickable {
                        val lon = subPoint?.longitudeDeg ?: initialCenterLon ?: 0.0
                        zoom = 1f
                        val base = baseScale(canvasSize.width, canvasSize.height, fillViewport)
                        pan = clampPan(
                            Offset((-lon * base).toFloat(), 0f),
                            canvasSize.width,
                            canvasSize.height,
                            1f,
                            fillViewport,
                        )
                    },
                shape = CircleShape,
                color = chipBackground,
                contentColor = markerText,
            ) {
                Text(
                    text = "重置",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

private fun DrawScope.drawLand(
    rings: List<List<GeoPoint>>,
    projection: MapProjection,
    fillColor: Color,
    strokeColor: Color,
) {
    if (rings.isEmpty()) return
    val path = Path()
    rings.forEach { ring ->
        ring.forEachIndexed { index, point ->
            val position = projection.point(point.lon, point.lat)
            if (index == 0) path.moveTo(position.x, position.y) else path.lineTo(position.x, position.y)
        }
        path.close()
    }
    drawPath(path, fillColor)
    drawPath(path, strokeColor, style = Stroke(width = 0.7.dp.toPx(), join = StrokeJoin.Round))
}

private fun DrawScope.drawMaidenheadGrid(
    projection: MapProjection,
    gridColor: Color,
    labelColor: Color,
    textSize: Float,
    showLabels: Boolean,
) {
    val strokeWidth = 0.7.dp.toPx()
    for (i in 0..18) {
        val lon = -180.0 + i * 20.0
        val top = projection.point(lon, 90.0)
        val bottom = projection.point(lon, -90.0)
        drawLine(gridColor, top, bottom, strokeWidth = strokeWidth)
    }
    for (i in 0..18) {
        val lat = -90.0 + i * 10.0
        val left = projection.point(-180.0, lat)
        val right = projection.point(180.0, lat)
        drawLine(gridColor, left, right, strokeWidth = strokeWidth)
    }
    if (projection.scale * 2f >= 13.dp.toPx()) {
        val fine = gridColor.copy(alpha = 0.45f)
        var lon = -180.0
        while (lon <= 180.0) {
            drawLine(fine, projection.point(lon, 90.0), projection.point(lon, -90.0), strokeWidth = 0.5.dp.toPx())
            lon += 2.0
        }
        var lat = -90.0
        while (lat <= 90.0) {
            drawLine(fine, projection.point(-180.0, lat), projection.point(180.0, lat), strokeWidth = 0.5.dp.toPx())
            lat += 1.0
        }
    }
    if (!showLabels) return
    val paint = Paint().apply {
        isAntiAlias = true
        color = labelColor.copy(alpha = 0.7f).toArgb()
        this.textSize = textSize
        textAlign = Paint.Align.CENTER
    }
    val native = drawContext.canvas.nativeCanvas
    for (lonField in 0 until 18) {
        for (latField in 0 until 18) {
            val label = "${'A' + lonField}${'A' + latField}"
            val center = projection.point(
                lon = -180.0 + lonField * 20.0 + 10.0,
                lat = -90.0 + latField * 10.0 + 5.0,
            )
            if (center.x < -30f || center.x > size.width + 30f || center.y < -20f || center.y > size.height + 20f) {
                continue
            }
            native.drawText(label, center.x, center.y + textSize * 0.35f, paint)
        }
    }
}

private fun DrawScope.drawFootprint(
    points: List<GeoPoint>?,
    projection: MapProjection,
    fillColor: Color,
    strokeColor: Color,
) {
    if (points.isNullOrEmpty()) return
    val path = Path()
    var crossesAntimeridian = false
    var previousLon: Double? = null
    points.forEachIndexed { index, point ->
        val position = projection.point(point.lon, point.lat)
        if (index == 0) {
            path.moveTo(position.x, position.y)
        } else {
            if (previousLon != null && abs(point.lon - previousLon) > 180.0) {
                crossesAntimeridian = true
                path.moveTo(position.x, position.y)
            } else {
                path.lineTo(position.x, position.y)
            }
        }
        previousLon = point.lon
    }
    path.close()
    if (!crossesAntimeridian) drawPath(path, fillColor)
    drawPath(path, strokeColor, style = Stroke(width = 1.2.dp.toPx()))
}

private fun DrawScope.drawTrack(
    points: List<GeoPoint>,
    fromIndex: Int,
    toIndex: Int,
    projection: MapProjection,
    color: Color,
    width: Float,
) {
    if (points.isEmpty() || fromIndex >= toIndex || toIndex > points.lastIndex) return
    val path = Path()
    var previousLon: Double? = null
    for (index in fromIndex..toIndex) {
        val point = points[index]
        val position = projection.point(point.lon, point.lat)
        if (index == fromIndex || (previousLon != null && abs(point.lon - previousLon) > 180.0)) {
            path.moveTo(position.x, position.y)
        } else {
            path.lineTo(position.x, position.y)
        }
        previousLon = point.lon
    }
    drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawReportGrids(
    grids: List<ReportGridPoint>,
    projection: MapProjection,
) {
    val cellVisible = projection.scale * 2f >= 16.dp.toPx()
    grids.forEach { grid ->
        val center = projection.point(grid.lon, grid.lat)
        if (cellVisible) {
            val topLeft = projection.point(grid.lon - 1.0, grid.lat + 0.5)
            val bottomRight = projection.point(grid.lon + 1.0, grid.lat - 0.5)
            val left = min(topLeft.x, bottomRight.x)
            val top = min(topLeft.y, bottomRight.y)
            val width = abs(bottomRight.x - topLeft.x)
            val height = abs(bottomRight.y - topLeft.y)
            drawRoundRect(
                color = QqGreen.copy(alpha = 0.12f),
                topLeft = Offset(left, top),
                size = Size(width, height),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
            )
            drawRoundRect(
                color = QqGreen.copy(alpha = 0.55f),
                topLeft = Offset(left, top),
                size = Size(width, height),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                style = Stroke(width = 0.8.dp.toPx()),
            )
        }
        drawCircle(QqGreen.copy(alpha = 0.16f), 8.dp.toPx(), center)
        drawCircle(QqGreen, 2.8.dp.toPx(), center)
    }
}

private fun DrawScope.drawObserver(
    lat: Double,
    lon: Double,
    projection: MapProjection,
    color: Color,
) {
    val position = projection.point(lon, lat)
    drawCircle(color.copy(alpha = 0.18f), 14.dp.toPx(), position)
    drawCircle(color, 13.dp.toPx(), position, style = Stroke(width = 1.2.dp.toPx()))
    drawCircle(color, 3.5.dp.toPx(), position)
}

private fun DrawScope.drawSatelliteMarker(position: Offset) {
    drawCircle(QqBlue.copy(alpha = 0.20f), 13.dp.toPx(), position)
    drawCircle(Color.White, 6.5.dp.toPx(), position)
    drawCircle(QqBlue, 4.5.dp.toPx(), position)
}

private fun DrawScope.drawChipLabel(
    text: String,
    anchor: Offset,
    background: Color,
    paint: Paint,
    textSize: Float,
    textColor: Color,
) {
    paint.color = textColor.toArgb()
    paint.textSize = textSize
    paint.textAlign = Paint.Align.CENTER
    val textWidth = paint.measureText(text)
    val paddingX = 4.dp.toPx()
    val paddingY = 2.dp.toPx()
    val height = textSize + paddingY * 2f
    val left = anchor.x - textWidth / 2f - paddingX
    val top = anchor.y - height
    drawRoundRect(
        color = background.copy(alpha = 0.94f),
        topLeft = Offset(left, top),
        size = Size(textWidth + paddingX * 2f, height),
        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
    )
    drawContext.canvas.nativeCanvas.drawText(
        text,
        anchor.x,
        top + paddingY + textSize * 0.82f,
        paint,
    )
}
