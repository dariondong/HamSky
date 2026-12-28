package dev.dariondong.hamsky.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.dariondong.hamsky.data.SatInfo
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private enum class SatelliteVisualKind {
    STARLINK,
    BEIDOU,
    GPS,
    GALILEO,
    GLONASS,
    QZSS,
    NAVIC,
    WEATHER,
    AMATEUR,
    OTHER,
}

private data class V3(val x: Float, val y: Float, val z: Float)

private data class ModelFace(
    val points: List<V3>,
    val color: Color,
)

/**
 * The hero visual shown at the top-right of a satellite detail page.
 * Amateur/unknown satellites get a native rotating 3D model; known
 * constellations get a flat identifier badge (no external logos/assets).
 */
@Composable
fun SatelliteVisual(
    sat: SatInfo,
    modifier: Modifier = Modifier,
    size: Dp = 110.dp,
) {
    val kind = remember(sat.noradId) { satelliteVisualKind(sat) }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0B2237)),
        contentAlignment = Alignment.Center,
    ) {
        if (kind == SatelliteVisualKind.AMATEUR || kind == SatelliteVisualKind.OTHER) {
            ThreeDSatelliteModel(Modifier.fillMaxSize())
            Text(
                text = "3D",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF6FD0FF),
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
            )
        } else {
            ConstellationBadge(kind)
        }
    }
}

private fun satelliteVisualKind(sat: SatInfo): SatelliteVisualKind {
    val text = buildString {
        append(sat.name).append(' ').append(sat.fullName).append(' ')
        sat.amsatNames.forEach { append(it).append(' ') }
    }.uppercase()
    if ("STARLINK" in text) return SatelliteVisualKind.STARLINK
    if ("BEIDOU" in text || "BDS" in text || "北斗" in text) return SatelliteVisualKind.BEIDOU
    if ("NAVSTAR" in text || "GPS " in text || text.startsWith("GPS")) return SatelliteVisualKind.GPS
    if ("GALILEO" in text) return SatelliteVisualKind.GALILEO
    if ("GLONASS" in text) return SatelliteVisualKind.GLONASS
    if ("QZSS" in text || "MICHIBIKI" in text) return SatelliteVisualKind.QZSS
    if ("NAVIC" in text || "IRNSS" in text) return SatelliteVisualKind.NAVIC
    if (
        "NOAA" in text || "METEOR" in text || "FENGYUN" in text || "GOES" in text ||
        "HIMAWARI" in text || "METEOSAT" in text || "ELEKTRO" in text ||
        text.contains("FY-") || "INSAT" in text
    ) return SatelliteVisualKind.WEATHER
    val amateurPattern = Regex("""\b(?:AO|SO|IO|RS|FO|XW|JO|PO|BO|HO|TO|UO|LO|CO|EO|QO|NO|MO|KO|ZO)-\d+""")
    if (
        sat.amsatNames.isNotEmpty() ||
        amateurPattern.containsMatchIn(text) ||
        "ISS" in text || "ZARYA" in text || "TIANHE" in text || "TIANGONG" in text
    ) return SatelliteVisualKind.AMATEUR
    return SatelliteVisualKind.OTHER
}

@Composable
private fun ThreeDSatelliteModel(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "satellite-3d")
    val yaw by transition.animateFloat(
        initialValue = -0.45f,
        targetValue = (2f * PI).toFloat() - 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "satellite-3d-yaw",
    )
    val faces = remember { satelliteFaces() }
    Canvas(modifier) {
        drawCircle(
            color = Color(0xFF102F4D),
            radius = size.minDimension * 0.37f,
            center = center,
        )
        val scale = size.minDimension * 0.29f
        val tilt = 0.34f
        val cosY = cos(yaw)
        val sinY = sin(yaw)
        val cosX = cos(tilt)
        val sinX = sin(tilt)
        val transformed = faces.map { face ->
            val points = face.points.map { v ->
                val x1 = v.x * cosY + v.z * sinY
                val z1 = -v.x * sinY + v.z * cosY
                val y1 = v.y * cosX - z1 * sinX
                val z2 = v.y * sinX + z1 * cosX
                V3(x1, y1, z2)
            }
            val depth = points.sumOf { it.z.toDouble() }.toFloat() / points.size
            Triple(points, face.color, depth)
        }.sortedBy { it.third }
        for ((points, color, _) in transformed) {
            val path = Path()
            points.forEachIndexed { index, p ->
                val x = center.x + p.x * scale
                val y = center.y - p.y * scale
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, color)
        }
    }
}

private fun satelliteFaces(): List<ModelFace> {
    val faces = mutableListOf<ModelFace>()
    fun addBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        front: Color, back: Color, side: Color, top: Color, bottom: Color,
    ) {
        val x0 = cx - sx / 2f
        val x1 = cx + sx / 2f
        val y0 = cy - sy / 2f
        val y1 = cy + sy / 2f
        val z0 = cz - sz / 2f
        val z1 = cz + sz / 2f
        fun p(x: Float, y: Float, z: Float) = V3(x, y, z)
        faces += ModelFace(listOf(p(x0, y0, z1), p(x1, y0, z1), p(x1, y1, z1), p(x0, y1, z1)), front)
        faces += ModelFace(listOf(p(x1, y0, z0), p(x0, y0, z0), p(x0, y1, z0), p(x1, y1, z0)), back)
        faces += ModelFace(listOf(p(x0, y0, z0), p(x0, y0, z1), p(x0, y1, z1), p(x0, y1, z0)), side)
        faces += ModelFace(listOf(p(x1, y0, z1), p(x1, y0, z0), p(x1, y1, z0), p(x1, y1, z1)), side)
        faces += ModelFace(listOf(p(x0, y1, z1), p(x1, y1, z1), p(x1, y1, z0), p(x0, y1, z0)), top)
        faces += ModelFace(listOf(p(x0, y0, z0), p(x1, y0, z0), p(x1, y0, z1), p(x0, y0, z1)), bottom)
    }
    addBox(
        0f, 0f, 0f, 0.56f, 0.56f, 0.7f,
        front = Color(0xFFF7FAFE),
        back = Color(0xFFD2DDEB),
        side = Color(0xFFBDCADB),
        top = Color(0xFFFFFFFF),
        bottom = Color(0xFFAEBCCF),
    )
    addBox(
        -1.02f, 0f, 0f, 1.05f, 0.42f, 0.05f,
        front = Color(0xFF2E7EDB),
        back = Color(0xFF1C4D8F),
        side = Color(0xFF173E74),
        top = Color(0xFF4A98ED),
        bottom = Color(0xFF173E74),
    )
    addBox(
        1.02f, 0f, 0f, 1.05f, 0.42f, 0.05f,
        front = Color(0xFF2E7EDB),
        back = Color(0xFF1C4D8F),
        side = Color(0xFF173E74),
        top = Color(0xFF4A98ED),
        bottom = Color(0xFF173E74),
    )
    addBox(
        -0.43f, 0f, 0f, 0.3f, 0.1f, 0.12f,
        front = Color(0xFFDCE5F0),
        back = Color(0xFFB6C4D5),
        side = Color(0xFFC4D0DF),
        top = Color(0xFFF2F7FD),
        bottom = Color(0xFFAAB9CB),
    )
    addBox(
        0.43f, 0f, 0f, 0.3f, 0.1f, 0.12f,
        front = Color(0xFFDCE5F0),
        back = Color(0xFFB6C4D5),
        side = Color(0xFFC4D0DF),
        top = Color(0xFFF2F7FD),
        bottom = Color(0xFFAAB9CB),
    )
    addBox(
        0f, 0.34f, 0.02f, 0.06f, 0.22f, 0.06f,
        front = Color(0xFFDCE5F0),
        back = Color(0xFFB6C4D5),
        side = Color(0xFFC4D0DF),
        top = Color(0xFFF2F7FD),
        bottom = Color(0xFFAAB9CB),
    )
    return faces
}

@Composable
private fun ConstellationBadge(kind: SatelliteVisualKind) {
    val (title, subtitle) = when (kind) {
        SatelliteVisualKind.STARLINK -> "星链" to "STARLINK"
        SatelliteVisualKind.BEIDOU -> "北斗" to "BDS"
        SatelliteVisualKind.GPS -> "GPS" to "NAVSTAR"
        SatelliteVisualKind.GALILEO -> "伽利略" to "GALILEO"
        SatelliteVisualKind.GLONASS -> "格洛纳斯" to "GLONASS"
        SatelliteVisualKind.QZSS -> "准天顶" to "QZSS"
        SatelliteVisualKind.NAVIC -> "NavIC" to "IRNSS"
        SatelliteVisualKind.WEATHER -> "气象" to "WEATHER"
        else -> "卫星" to "SAT"
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val white = Color(0xFFBFE8FF)
            val blue = Color(0xFF4FC8FF)
            drawOval(
                color = white.copy(alpha = 0.18f),
                topLeft = Offset(size.width * 0.08f, size.height * 0.18f),
                size = Size(size.width * 0.84f, size.height * 0.64f),
                style = Stroke(width = 1.1f),
            )
            rotate(-27f, center) {
                drawOval(
                    color = blue.copy(alpha = 0.48f),
                    topLeft = Offset(size.width * 0.14f, size.height * 0.27f),
                    size = Size(size.width * 0.72f, size.height * 0.46f),
                    style = Stroke(width = 1.3f),
                )
            }
            drawCircle(
                color = blue,
                radius = max(2.2f, size.minDimension * 0.026f),
                center = Offset(size.width * 0.64f, size.height * 0.38f),
            )
            drawCircle(
                color = white.copy(alpha = 0.8f),
                radius = max(1.4f, size.minDimension * 0.016f),
                center = Offset(size.width * 0.34f, size.height * 0.65f),
            )
        }
        Column(
            modifier = Modifier.align(Alignment.Center).padding(top = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF8FD8FF),
            )
        }
    }
}
