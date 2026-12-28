package dev.dariondong.hamsky.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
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
import dev.dariondong.hamsky.orbit.PassEngine
import dev.dariondong.hamsky.ui.components.drawSatelliteModel
import dev.dariondong.hamsky.ui.components.rememberNow
import dev.dariondong.hamsky.util.clockText
import dev.dariondong.hamsky.util.countdownText
import dev.dariondong.hamsky.util.dayLabel
import dev.dariondong.hamsky.util.elevationText
import dev.dariondong.hamsky.util.remainingText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.Instant

private const val EARTH_SHADER = """
uniform shader earth;
uniform float2 center;
uniform float radius;
uniform float centerLon;
uniform float centerLat;
uniform float2 texSize;

half4 main(float2 p) {
    float2 q = (p - center) / radius;
    float r2 = dot(q, q);
    if (r2 > 1.0) {
        return half4(0.0);
    }
    float z = sqrt(max(0.0, 1.0 - r2));
    float xv = q.x;
    float yv = -q.y;
    float sinC = sin(centerLat);
    float cosC = cos(centerLat);
    float Z = yv * cosC + z * sinC;
    float x2 = -yv * sinC + z * cosC;
    float X = x2 * cos(centerLon) - xv * sin(centerLon);
    float Y = x2 * sin(centerLon) + xv * cos(centerLon);
    float lat = asin(clamp(Z, -1.0, 1.0));
    float lon = atan(Y, X);
    float u = lon / 6.28318530718 + 0.5;
    float v = 0.5 - lat / 3.14159265359;
    half4 col = earth.eval(float2(u * texSize.x, v * texSize.y));
    return half4(col.rgb, 1.0);
}
"""

private data class DeskVec3(val x: Double, val y: Double, val z: Double) {
    fun view(centerLon: Double, centerLat: Double): DeskVec3 {
        val lon = Math.toRadians(centerLon)
        val lat = Math.toRadians(centerLat)
        val cosLon = cos(lon)
        val sinLon = sin(lon)
        val cosLat = cos(lat)
        val sinLat = sin(lat)
        val x2 = x * cosLon + y * sinLon
        val xv = y * cosLon - x * sinLon
        val yv = z * cosLat - x2 * sinLat
        val zv = z * sinLat + x2 * cosLat
        return DeskVec3(xv, yv, zv)
    }
}

private fun subPointVector(lonDeg: Double, latDeg: Double, altitudeKm: Double): DeskVec3 {
    val r = 1.0 + altitudeKm / 6371.0
    val lat = Math.toRadians(latDeg)
    val lon = Math.toRadians(lonDeg)
    return DeskVec3(
        x = r * cos(lat) * cos(lon),
        y = r * cos(lat) * sin(lon),
        z = r * sin(lat),
    )
}

private fun wrapLon(lon: Double): Double {
    var value = (lon + 180.0) % 360.0
    if (value < 0.0) value += 360.0
    return value - 180.0
}

private fun DeskVec3.project(
    centerLon: Double,
    centerLat: Double,
    radius: Float,
    center: Offset,
): Offset? {
    val view = view(centerLon, centerLat)
    if (view.z <= 0.0) return null
    return Offset(
        center.x + view.x.toFloat() * radius,
        center.y - view.y.toFloat() * radius,
    )
}

@Composable
fun DeskClockScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as HamSkyApp }
    val settings by app.graph.settingsStore.settings.collectAsState()
    val snapshot by app.graph.repository.snapshot.collectAsState()
    val now by rememberNow(intervalMs = 1_000L)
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
        passes = withContext(Dispatchers.Default) {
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
    val nextSatellite = remember(next?.noradId, snapshot.satellites) {
        next?.let { pass -> snapshot.satellites.firstOrNull { it.noradId == pass.noradId } }
    }
    val displaySatellite = currentSatellite ?: nextSatellite
    val orbit by produceState<List<DeskVec3>>(emptyList(), displaySatellite) {
        val satellite = displaySatellite
        value = if (satellite == null) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                val satelliteObject = runCatching { satellite.omm.toSatellite() }.getOrNull()
                if (satelliteObject == null) {
                    emptyList()
                } else {
                    val base = System.currentTimeMillis()
                    (-50..50 step 2).mapNotNull { minute ->
                        runCatching {
                            satelliteObject.subPointAt(
                                Instant.fromEpochMilliseconds(base + minute * 60_000L),
                            )
                        }.getOrNull()?.let { point ->
                            subPointVector(point.longitudeDeg, point.latitudeDeg, point.altitudeKm)
                        }
                    }
                }
            }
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
        settings.locationLabel
    }
    val colors = MaterialTheme.colorScheme

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(22.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(0.335f)
                    .fillMaxHeight()
                    .padding(start = 26.dp, top = 22.dp, end = 8.dp, bottom = 22.dp),
            ) {
                val clockSize = (maxWidth.value / 5.1f).coerceIn(34f, 112f).sp
                Column(modifier = Modifier.fillMaxSize()) {
                        Text(
                            text = callsign,
                            color = colors.primary,
                            fontSize = 30.sp,
                            letterSpacing = 2.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = clock,
                            color = colors.onBackground,
                            fontSize = clockSize,
                            lineHeight = (clockSize.value * 1.05f).sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Light,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = date,
                            color = colors.onBackground.copy(alpha = 0.68f),
                            fontSize = 18.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = locationText,
                            color = colors.onBackground.copy(alpha = 0.52f),
                            fontSize = 13.sp,
                        )
                    }
                }
            Surface(
                modifier = Modifier.weight(0.665f).fillMaxHeight(),
                shape = MaterialTheme.shapes.extraLarge,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant),
            ) {
                Box(Modifier.fillMaxSize()) {
                    DeskEarth(
                        focusSatellite = currentSatellite,
                        displaySatellite = displaySatellite,
                        orbit = orbit,
                        observer = observer,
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
                            .padding(end = 18.dp, bottom = 18.dp)
                            .width(330.dp),
                    )
                }
            }
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "退出桌面时钟",
                tint = colors.onSurfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier.size(22.dp),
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
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        color = colors.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, colors.outlineVariant),
        shadowElevation = 3.dp,
    ) {
        Column(Modifier.padding(horizontal = 17.dp, vertical = 14.dp)) {
            when {
                !passesReady -> {
                    Text("正在计算", color = colors.primary, fontSize = 11.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.height(5.dp))
                    Text("稍候…", color = colors.onSurface, fontSize = 20.sp)
                    Text("正在计算关注卫星的过境", color = colors.onSurfaceVariant, fontSize = 12.sp)
                }
                current != null -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "当前跟踪",
                            color = colors.primary,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                        )
                        Spacer(Modifier.weight(1f))
                        Text("LIVE", color = Color(0xFF22C55E), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = current.satelliteName,
                        color = colors.onSurface,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "正在过境 · 还剩 ${remainingText(now, current.losMs)}",
                        color = colors.onSurface.copy(alpha = 0.86f),
                        fontSize = 14.sp,
                    )
                    val radio = listOfNotNull(current.frequencyLabel, current.mode).joinToString(" ")
                    Text(
                        text = buildString {
                            append("最高 ").append(elevationText(current.maxElevation))
                            if (radio.isNotBlank()) append(" · ").append(radio)
                        },
                        color = colors.onSurfaceVariant,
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
                            .background(colors.surfaceVariant, RoundedCornerShape(2.dp)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .height(4.dp)
                                .background(colors.primary, RoundedCornerShape(2.dp)),
                        )
                    }
                    if (next != null) {
                        Spacer(Modifier.height(9.dp))
                        Text(
                            text = "下一场 ${next.satelliteName} · ${next.aosMs.dayLabel(now)} ${next.aosMs.clockText()}",
                            color = colors.onSurfaceVariant.copy(alpha = 0.82f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                next != null -> {
                    Text("等待过境", color = colors.primary, fontSize = 11.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = next.satelliteName,
                        color = colors.onSurface,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${countdownText(next.aosMs, now)}开始",
                        color = colors.onSurface.copy(alpha = 0.86f),
                        fontSize = 14.sp,
                    )
                    Text(
                        text = "${next.aosMs.dayLabel(now)} ${next.aosMs.clockText()} AOS · 最高 ${elevationText(next.maxElevation)}",
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                else -> {
                    Text("等待过境", color = colors.primary, fontSize = 11.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("暂无过境", color = colors.onSurface, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = when {
                            !hasLocation -> "请先在 HamSky 设置位置"
                            favoriteCount == 0 -> "请先关注想守听的卫星"
                            else -> "未来 72 小时没有高于当前最低仰角的过境"
                        },
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

@SuppressLint("NewApi")
@Composable
private fun DeskEarth(
    focusSatellite: SatInfo?,
    displaySatellite: SatInfo?,
    orbit: List<DeskVec3>,
    observer: GeoPoint?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val earthBitmap = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                context.assets.open("seed/earth_blue_marble.jpg").use {
                    BitmapFactory.decodeStream(it)
                }
            }.getOrNull()
        } else {
            null
        }
    }
    val earthShader = remember(earthBitmap) {
        if (earthBitmap != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                RuntimeShader(EARTH_SHADER).apply {
                    setInputShader(
                        "earth",
                        BitmapShader(earthBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP),
                    )
                }
            }.getOrNull()
        } else {
            null
        }
    }
    var frameMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (isActive) {
            withFrameNanos {
                val current = System.currentTimeMillis()
                if (current - last >= 32L) {
                    last = current
                    frameMs = current
                }
            }
        }
    }
    val focusObject = remember(focusSatellite) {
        focusSatellite?.let { runCatching { it.omm.toSatellite() }.getOrNull() }
    }
    val displayObject = remember(displaySatellite) {
        displaySatellite?.let { runCatching { it.omm.toSatellite() }.getOrNull() }
    }
    val focusPoint = remember(focusObject, frameMs) {
        focusObject?.let { satellite ->
            runCatching {
                satellite.subPointAt(Instant.fromEpochMilliseconds(frameMs))
            }.getOrNull()?.let { GeoPoint(it.longitudeDeg, it.latitudeDeg) }
        }
    }
    val displayVector = remember(displayObject, frameMs) {
        displayObject?.let { satellite ->
            runCatching {
                satellite.subPointAt(Instant.fromEpochMilliseconds(frameMs))
            }.getOrNull()?.let {
                subPointVector(it.longitudeDeg, it.latitudeDeg, it.altitudeKm)
            }
        }
    }
    val manual = remember { mutableStateOf<GeoPoint?>(null) }
    LaunchedEffect(focusSatellite?.noradId) {
        manual.value = null
    }
    val autoLon = ((frameMs / 1000L) % 1440L) * 0.25 - 180.0
    val baseCenter = manual.value
        ?: focusPoint
        ?: GeoPoint(autoLon, 14.0)
    val latestBase = rememberUpdatedState(baseCenter)
    val primary = colors.primary
    val onCard = colors.surface
    val world = remember {
        if (earthShader == null) {
            dev.dariondong.hamsky.data.WorldMapData.load(context)
        } else {
            emptyList()
        }
    }

    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(focusSatellite?.noradId) {
                    var dragLon = 0.0
                    var dragLat = 0.0
                    val radiusPx = max(1f, min(size.width, size.height) * 0.37f)
                    detectDragGestures(
                        onDragStart = { _ ->
                            val center = manual.value ?: latestBase.value
                            dragLon = center.lon
                            dragLat = center.lat
                        },
                        onDrag = { change, drag ->
                            change.consume()
                            val degrees = 90.0 / radiusPx
                            dragLon = wrapLon(dragLon - drag.x * degrees)
                            dragLat = (dragLat + drag.y * degrees).coerceIn(-80.0, 80.0)
                            manual.value = GeoPoint(dragLon, dragLat)
                        },
                    )
                },
        ) {
            val radius = min(size.width, size.height) * 0.37f
            val center = Offset(size.width * 0.50f, size.height * 0.43f)
            val centerLon = baseCenter.lon
            val centerLat = baseCenter.lat
            if (earthShader != null && earthBitmap != null) {
                earthShader.setFloatUniform("center", center.x, center.y)
                earthShader.setFloatUniform("radius", radius)
                earthShader.setFloatUniform("centerLon", Math.toRadians(centerLon).toFloat())
                earthShader.setFloatUniform("centerLat", Math.toRadians(centerLat).toFloat())
                earthShader.setFloatUniform(
                    "texSize",
                    earthBitmap.width.toFloat(),
                    earthBitmap.height.toFloat(),
                )
                drawRect(
                    brush = ShaderBrush(earthShader),
                    topLeft = Offset.Zero,
                    size = size,
                )
                drawCircle(
                    color = Color.White.copy(alpha = if (dark) 0.035f else 0.07f),
                    radius = radius,
                    center = center,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Transparent,
                            Color.Black.copy(alpha = if (dark) 0.32f else 0.16f),
                        ),
                        center = Offset(center.x - radius * 0.30f, center.y - radius * 0.32f),
                        radius = radius * 1.35f,
                    ),
                    radius = radius,
                    center = center,
                )
            } else {
                drawVectorGlobe(
                    world = world,
                    centerLon = centerLon,
                    centerLat = centerLat,
                    center = center,
                    radius = radius,
                    dark = dark,
                )
            }

            drawCircle(
                color = primary.copy(alpha = if (dark) 0.45f else 0.34f),
                radius = radius,
                center = center,
                style = Stroke(width = 2f),
            )

            if (orbit.isNotEmpty()) {
                val path = Path()
                var started = false
                for (vector in orbit) {
                    val point = vector.project(centerLon, centerLat, radius, center)
                    if (point == null) {
                        started = false
                        continue
                    }
                    if (!started) {
                        path.moveTo(point.x, point.y)
                        started = true
                    } else {
                        path.lineTo(point.x, point.y)
                    }
                }
                drawPath(
                    color = primary.copy(alpha = if (dark) 0.62f else 0.46f),
                    path = path,
                    style = Stroke(width = 2.2f),
                )
            }

            if (observer != null) {
                val vector = subPointVector(observer.lon, observer.lat, 0.0)
                val point = vector.project(centerLon, centerLat, radius, center)
                if (point != null) {
                    drawCircle(Color(0xFFFF9F0A), radius = 4.2f, center = point)
                    drawCircle(
                        color = Color(0xFFFF9F0A).copy(alpha = 0.55f),
                        radius = 9f,
                        center = point,
                        style = Stroke(width = 1.4f),
                    )
                }
            }

            displayVector?.let { vector ->
                vector.project(centerLon, centerLat, radius, center)?.let { point ->
                    drawCircle(
                        color = primary.copy(alpha = 0.16f),
                        radius = radius * 0.09f,
                        center = point,
                    )
                    drawSatelliteModel(
                        center = point,
                        scale = radius * 0.082f,
                        yaw = (frameMs / 1000.0 * 0.7).toFloat(),
                    )
                }
            }
        }
        if (manual.value != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(14.dp),
                shape = RoundedCornerShape(50),
                color = onCard,
                border = BorderStroke(1.dp, colors.outlineVariant),
            ) {
                TextButton(
                    onClick = { manual.value = null },
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Text(
                        text = if (focusSatellite != null) "跟随卫星" else "自动旋转",
                        color = primary,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawVectorGlobe(
    world: List<List<GeoPoint>>,
    centerLon: Double,
    centerLat: Double,
    center: Offset,
    radius: Float,
    dark: Boolean,
) {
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
            colors = if (dark) {
                listOf(Color(0xFF1B5C79), Color(0xFF0C2D43), Color(0xFF061621))
            } else {
                listOf(Color(0xFFD7F3FF), Color(0xFF8BCFEB), Color(0xFF4E9FC0))
            },
            center = Offset(center.x - radius * 0.32f, center.y - radius * 0.36f),
            radius = radius * 1.45f,
        ),
        radius = radius,
        center = center,
    )
    for (ring in world) {
        val path = Path()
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
            } else {
                path.lineTo(projected.first, projected.second)
            }
        }
        if (started) {
            path.close()
            drawPath(path, if (dark) Color(0xFF36725B) else Color(0xFF83CAA4))
        }
    }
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
}
