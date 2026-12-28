package dev.dariondong.hamsky.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.parodison.orbit.core.satellite.model.toSatellite
import dev.dariondong.hamsky.HamSkyApp
import dev.dariondong.hamsky.data.GeoPoint
import dev.dariondong.hamsky.data.PassWindow
import dev.dariondong.hamsky.data.SatInfo
import dev.dariondong.hamsky.data.WorldMapData
import dev.dariondong.hamsky.orbit.PassEngine
import dev.dariondong.hamsky.ui.components.rememberNow
import dev.dariondong.hamsky.util.clockText
import dev.dariondong.hamsky.util.countdownText
import dev.dariondong.hamsky.util.dayLabel
import dev.dariondong.hamsky.util.elevationText
import dev.dariondong.hamsky.util.remainingText
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlin.time.Instant

private val DeskBackground = Color(0xFF050D16)
private val DeskPanel = Color(0xE6081927)
private val DeskBlue = Color(0xFF4FC8FF)
private val DeskMuted = Color(0xFF8FB3CA)
private val DeskText = Color(0xFFF3F9FF)

@Composable
fun DeskClockScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as HamSkyApp }
    val settings by app.graph.settingsStore.settings.collectAsState()
    val snapshot by app.graph.repository.snapshot.collectAsState()
    val now by rememberNow(intervalMs = 1_000L)
    val world = remember { WorldMapData.load(context) }
    var passes by remember { mutableStateOf<List<PassWindow>>(emptyList()) }
    var passesReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        app.graph.repository.initialize()
        runCatching { app.graph.repository.refreshIfStale() }
    }
    LaunchedEffect(
        settings.favorites,
        settings.observerLat,
        settings.observerLon,
        settings.observerAltM,
        settings.minElevation,
        settings.locationSource,
        snapshot.satellites,
    ) {
        passesReady = false
        passes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            if (settings.locationSource == "unset" || settings.favorites.isEmpty()) {
                emptyList()
            } else {
                val nowAtCompute = System.currentTimeMillis()
                PassEngine.compute(
                    satellites = PassEngine.forFavorites(snapshot.satellites, settings.favorites),
                    observerLat = settings.observerLat,
                    observerLon = settings.observerLon,
                    observerAltKm = settings.observerAltM / 1000.0,
                    fromMs = nowAtCompute - 24 * 60 * 60 * 1000L,
                    windowHours = 72,
                    minElevationDeg = settings.minElevation,
                    stepSeconds = 60,
                )
            }
        }
        passesReady = true
    }

    val current = remember(passes, now) {
        passes
            .filter { now in it.aosMs..it.losMs }
            .maxByOrNull { it.maxElevation }
    }
    val next = remember(passes, now) {
        passes.filter { it.aosMs > now }.minByOrNull { it.aosMs }
    }
    val currentSatellite = remember(current?.noradId, snapshot.satellites) {
        current?.let { pass -> snapshot.satellites.firstOrNull { it.noradId == pass.noradId } }
    }
    val focus by produceState<GeoPoint?>(initialValue = null, currentSatellite, now / 1000L) {
        val satellite = currentSatellite
        value = if (satellite == null) {
            null
        } else {
            runCatching {
                satellite.omm.toSatellite()
                    .subPointAt(Instant.fromEpochMilliseconds(now))
            }.getOrNull()?.let { GeoPoint(it.longitudeDeg, it.latitudeDeg) }
        }
    }
    val observer = remember(settings.observerLat, settings.observerLon, settings.locationSource) {
        if (settings.locationSource == "unset") {
            null
        } else {
            GeoPoint(settings.observerLon, settings.observerLat)
        }
    }
    val zone = remember { ZoneId.systemDefault() }
    val zdt = remember(now, zone) { java.time.Instant.ofEpochMilli(now).atZone(zone) }
    val clock = remember(zdt) { zdt.format(DateTimeFormatter.ofPattern("HH:mm:ss")) }
    val date = remember(zdt) {
        zdt.format(DateTimeFormatter.ofPattern("yyyy年M月d日 EEEE", Locale.CHINA))
    }
    val callsign = settings.callsign.trim().uppercase().ifBlank { "HAMSKY" }
    val locationText = if (settings.locationSource == "unset") {
        "等待设置位置"
    } else {
        "${settings.locationLabel} · 关注 ${settings.favorites.size} 颗"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeskBackground),
    ) {
        Row(Modifier.fillMaxSize()) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(0.38f)
                    .fillMaxHeight()
                    .padding(start = 44.dp, top = 36.dp, bottom = 30.dp, end = 20.dp),
            ) {
                val clockSize = (maxWidth.value / 5.2f).coerceIn(46f, 112f).sp
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                Column {
                    Text(
                        text = "HAMSKY · DESK CLOCK",
                        color = DeskBlue,
                        fontSize = 12.sp,
                        letterSpacing = 2.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = callsign,
                        color = DeskText,
                        fontSize = 34.sp,
                        letterSpacing = 3.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = clock,
                        color = DeskText,
                        fontSize = clockSize,
                        lineHeight = (clockSize.value * 1.05f).sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Light,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = date,
                        color = DeskMuted,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Normal,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = locationText,
                        color = DeskMuted.copy(alpha = 0.78f),
                        fontSize = 13.sp,
                    )
                }
                Column {
                    Text(
                        text = when {
                            !passesReady -> "正在计算星空…"
                            current != null -> "当前跟踪 ${current.satelliteName}"
                            next != null -> "等待 ${next.satelliteName} 过境"
                            else -> "等待下一颗卫星"
                        },
                        color = DeskMuted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "HAMSKY · 业余卫星 3D 跟踪",
                        color = DeskMuted.copy(alpha = 0.5f),
                        fontSize = 10.sp,
                        letterSpacing = 1.2.sp,
                    )
                }
                }
            }
            Box(
                modifier = Modifier
                    .weight(0.62f)
                    .fillMaxHeight()
                    .padding(top = 14.dp, end = 14.dp, bottom = 14.dp),
            ) {
                DeskEarth(
                    world = world,
                    focus = focus,
                    observer = observer,
                    now = now,
                    modifier = Modifier.fillMaxSize(),
                )
                DeskPassCard(
                    current = current,
                    next = next,
                    now = now,
                    passesReady = passesReady,
                    hasLocation = settings.locationSource != "unset",
                    favoriteCount = settings.favorites.size,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 16.dp)
                        .width(370.dp),
                )
            }
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "退出桌面时钟",
                tint = DeskMuted.copy(alpha = 0.75f),
            )
        }
    }
}

@Composable
private fun DeskPassCard(
    current: PassWindow?,
    next: PassWindow?,
    now: Long,
    passesReady: Boolean,
    hasLocation: Boolean,
    favoriteCount: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = DeskPanel,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Color(0x334FC8FF)),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 15.dp)) {
            when {
                !passesReady -> {
                    Text("正在计算星空", color = DeskBlue, fontSize = 11.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("稍候…", color = DeskText, fontSize = 20.sp)
                    Text("正在计算关注卫星的未来过境", color = DeskMuted, fontSize = 12.sp)
                }
                current != null -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "当前跟踪",
                            color = DeskBlue,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                        )
                        Spacer(Modifier.weight(1f))
                        Text("LIVE", color = Color(0xFF65E29C), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = current.satelliteName,
                        color = DeskText,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "正在过境 · 还剩 ${remainingText(now, current.losMs)}",
                        color = DeskText.copy(alpha = 0.88f),
                        fontSize = 14.sp,
                    )
                    val radio = listOfNotNull(current.frequencyLabel, current.mode).joinToString(" ")
                    Text(
                        text = buildString {
                            append("最高 ").append(elevationText(current.maxElevation))
                            if (radio.isNotBlank()) append(" · ").append(radio)
                        },
                        color = DeskMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(10.dp))
                    val fraction = ((now - current.aosMs).toFloat() / current.durationMs.coerceAtLeast(1L))
                        .coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(Color(0xFF17364B), RoundedCornerShape(2.dp)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .height(4.dp)
                                .background(DeskBlue, RoundedCornerShape(2.dp)),
                        )
                    }
                    if (next != null) {
                        Spacer(Modifier.height(9.dp))
                        Text(
                            text = "下一场 ${next.satelliteName} · ${next.aosMs.dayLabel(now)} ${next.aosMs.clockText()}",
                            color = DeskMuted.copy(alpha = 0.82f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                next != null -> {
                    Text("等待过境", color = DeskBlue, fontSize = 11.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = next.satelliteName,
                        color = DeskText,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${countdownText(next.aosMs, now)} 后开始",
                        color = DeskText.copy(alpha = 0.88f),
                        fontSize = 14.sp,
                    )
                    Text(
                        text = "${next.aosMs.dayLabel(now)} ${next.aosMs.clockText()} AOS · 最高 ${elevationText(next.maxElevation)}",
                        color = DeskMuted,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                else -> {
                    Text("等待过境", color = DeskBlue, fontSize = 11.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("暂无过境", color = DeskText, fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = when {
                            !hasLocation -> "请先在 HamSky 设置位置"
                            favoriteCount == 0 -> "请先关注想守听的卫星"
                            else -> "未来 72 小时没有高于当前最低仰角的过境"
                        },
                        color = DeskMuted,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeskEarth(
    world: List<List<GeoPoint>>,
    focus: GeoPoint?,
    observer: GeoPoint?,
    now: Long,
    modifier: Modifier = Modifier,
) {
    val stars = remember {
        val random = Random(7)
        List(95) {
            Triple(random.nextFloat(), random.nextFloat(), random.nextFloat())
        }
    }
    Canvas(modifier) {
        for ((sx, sy, sizeSeed) in stars) {
            drawCircle(
                color = Color(0xFFD9F2FF).copy(alpha = 0.22f + sizeSeed * 0.45f),
                radius = 0.6f + sizeSeed * 1.5f,
                center = Offset(sx * size.width, sy * size.height),
            )
        }
        val radius = min(size.width, size.height) * 0.415f
        val center = Offset(size.width * 0.48f, size.height * 0.44f)
        val centerLon = focus?.longitudeDeg
            ?: (((now / 1000L) % 1440L) * 0.25 - 180.0)
        val centerLat = (focus?.latitudeDeg ?: 14.0).coerceIn(-58.0, 58.0)
        val cLat = Math.toRadians(centerLat)
        val cosC = cos(cLat)
        val sinC = sin(cLat)

        fun project(lon: Double, lat: Double): Triple<Float, Float, Boolean>? {
            val latR = Math.toRadians(lat)
            val dLon = Math.toRadians(lon - centerLon)
            val x = cos(latR) * sin(dLon)
            val y = sin(latR) * cosC - cos(latR) * cos(dLon) * sinC
            val z = sin(latR) * sinC + cos(latR) * cos(dLon) * cosC
            if (z <= 0.0) return null
            return Triple(
                (center.x + x * radius).toFloat(),
                (center.y - y * radius).toFloat(),
                true,
            )
        }

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF1B5C79),
                    Color(0xFF0C2D43),
                    Color(0xFF061621),
                ),
                center = Offset(center.x - radius * 0.32f, center.y - radius * 0.36f),
                radius = radius * 1.45f,
            ),
            radius = radius,
            center = center,
        )

        // Land polygons from the bundled Natural Earth 1:110m asset.
        for (ring in world) {
            val path = Path()
            var hasSegment = false
            var started = false
            for (point in ring) {
                val projected = project(point.lon, point.lat)
                if (projected == null) {
                    started = false
                    continue
                }
                if (!started) {
                    path.moveTo(projected.first, projected.second)
                    started = true
                    hasSegment = true
                } else {
                    path.lineTo(projected.first, projected.second)
                }
            }
            if (hasSegment) {
                path.close()
                drawPath(path, Color(0xFF36725B).copy(alpha = 0.9f))
            }
        }

        // Graticule.
        for (lat in -60..60 step 30) {
            val path = Path()
            var started = false
            for (lon in -180..180 step 5) {
                val projected = project(lon.toDouble(), lat.toDouble())
                if (projected == null) {
                    started = false
                    continue
                }
                if (!started) {
                    path.moveTo(projected.first, projected.second)
                    started = true
                } else {
                    path.lineTo(projected.first, projected.second)
                }
            }
            drawPath(path, Color(0x229BD8F3), style = Stroke(width = 1f))
        }
        for (lon in -180..180 step 30) {
            val path = Path()
            var started = false
            for (lat in -80..80 step 5) {
                val projected = project(lon.toDouble(), lat.toDouble())
                if (projected == null) {
                    started = false
                    continue
                }
                if (!started) {
                    path.moveTo(projected.first, projected.second)
                    started = true
                } else {
                    path.lineTo(projected.first, projected.second)
                }
            }
            drawPath(path, Color(0x229BD8F3), style = Stroke(width = 1f))
        }

        // Observer location.
        if (observer != null) {
            val projected = project(observer.longitudeDeg, observer.latitudeDeg)
            if (projected != null) {
                drawCircle(Color(0xFFFFB347), radius = 4.5f, center = Offset(projected.first, projected.second))
                drawCircle(
                    color = Color(0xFFFFB347).copy(alpha = 0.55f),
                    radius = 10f,
                    center = Offset(projected.first, projected.second),
                    style = Stroke(width = 1.4f),
                )
            }
        }

        // Atmosphere rim.
        drawCircle(
            color = Color(0xFF76D8FF).copy(alpha = 0.42f),
            radius = radius,
            center = center,
            style = Stroke(width = 2f),
        )
        drawCircle(
            color = Color(0xFF76D8FF).copy(alpha = 0.14f),
            radius = radius * 1.025f,
            center = center,
            style = Stroke(width = 5f),
        )

        // Focus mode: the satellite subpoint is at the globe center.
        if (focus != null) {
            drawCircle(
                color = DeskBlue.copy(alpha = 0.12f),
                radius = radius * 0.31f,
                center = center,
            )
            drawCircle(
                color = DeskBlue.copy(alpha = 0.55f),
                radius = radius * 0.31f,
                center = center,
                style = Stroke(width = 1.6f),
            )
            drawCircle(Color.White, radius = 5.5f, center = center)
            drawCircle(
                color = DeskBlue,
                radius = 12f,
                center = center,
                style = Stroke(width = 2.6f),
            )
            drawLine(
                color = DeskBlue.copy(alpha = 0.85f),
                start = Offset(center.x - 21f, center.y),
                end = Offset(center.x - 13f, center.y),
                strokeWidth = 1.6f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = DeskBlue.copy(alpha = 0.85f),
                start = Offset(center.x + 13f, center.y),
                end = Offset(center.x + 21f, center.y),
                strokeWidth = 1.6f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = DeskBlue.copy(alpha = 0.85f),
                start = Offset(center.x, center.y - 21f),
                end = Offset(center.x, center.y - 13f),
                strokeWidth = 1.6f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = DeskBlue.copy(alpha = 0.85f),
                start = Offset(center.x, center.y + 13f),
                end = Offset(center.x, center.y + 21f),
                strokeWidth = 1.6f,
                cap = StrokeCap.Round,
            )
        }
    }
}
