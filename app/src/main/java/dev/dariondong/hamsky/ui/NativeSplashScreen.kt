package dev.dariondong.hamsky.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import dev.dariondong.hamsky.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val SPLASH_VB_W = 1080f
private const val SPLASH_VB_H = 1920f
private const val SPLASH_DURATION_MS = 2750
private const val EX = 0.5446390350f
private const val EY = 0.8386705679f
private const val NX = -EY
private const val NY = EX
private const val NOZ_X = 511.5f + EX * 102f
private const val NOZ_Y = 511.5f + EY * 102f

private data class SplashStar(
    val x: Float,
    val y: Float,
    val k: Float,
    val alpha: Float,
    val width: Float,
)

private data class SplashSpark(
    val phase: Float,
    val dx: Float,
    val speed: Float,
    val r: Float,
)

private data class SplashData(
    val stars: List<SplashStar>,
    val sparks: List<SplashSpark>,
    val scroll: FloatArray,
) {
    companion object {
        fun create(): SplashData {
            var state = 41L
            fun rnd(): Float {
                state = (state * 1664525L + 1013904223L) and 0xFFFFFFFFL
                return (state / 4294967296.0).toFloat()
            }
            val stars = List(64) {
                val width = 1.2f + rnd() * 1.8f
                SplashStar(
                    x = 40f + rnd() * 1000f,
                    y = rnd() * 2100f,
                    k = 0.72f + rnd() * 0.56f,
                    alpha = 0.22f + rnd() * 0.55f,
                    width = width,
                )
            }
            val sparks = List(34) {
                SplashSpark(
                    phase = rnd(),
                    dx = (rnd() - 0.5f) * 120f,
                    speed = 900f + rnd() * 800f,
                    r = 1.6f + rnd() * 2.8f,
                )
            }
            val table = FloatArray(601)
            var acc = 0f
            for (i in 1..600) {
                acc += splashVelocityAt((i - 0.5f) * 0.01f) * 3300f * 0.01f
                table[i] = acc
            }
            return SplashData(stars, sparks, table)
        }
    }
}

@Composable
fun NativeSplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val logo = remember { loadSplashLogo(context) }
    val data = remember { SplashData.create() }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(SPLASH_DURATION_MS, easing = LinearEasing))
        onFinished()
    }
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B2237)),
    ) {
        drawSplash(progress.value * 2.75f, data, logo)
    }
}

private fun loadSplashLogo(context: Context): ImageBitmap? {
    val drawable = ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground) ?: return null
    val bitmap = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    drawable.setBounds(0, 0, 1024, 1024)
    drawable.draw(canvas)
    return bitmap.asImageBitmap()
}

private fun DrawScope.drawSplash(
    rawT: Float,
    data: SplashData,
    logo: ImageBitmap?,
) {
    val t = (((rawT - 0.12f) * 1.65f).coerceIn(0f, 4.2f))
    val progressSafe = { start: Float, duration: Float -> splashProg(t, start, duration) }

    val ignite = splashSmooth(splashProg(t, 0.12f, 0.30f))
    val fullBurn = splashSmooth(splashProg(t, 0.30f, 0.42f))
    val cutoff = 1f - splashSmooth(splashProg(t, 1.34f, 0.22f))
    val thrust = ignite * (0.35f + 0.65f * fullBurn) * cutoff
    val flicker = 0.9f + 0.07f * sin(t * 97f) + 0.05f * sin(t * 151f + 1.3f)
    val outerLen = (115f + 680f * fullBurn) * ignite * cutoff * flicker
    val coreLen = (66f + 390f * fullBurn) * ignite * cutoff * (0.94f + 0.08f * sin(t * 123f))
    val outerW = (22f + 44f * fullBurn) * (0.6f + 0.4f * ignite)
    val coreW = (11f + 20f * fullBurn) * (0.6f + 0.4f * ignite)

    val climb = splashOutQuart(splashProg(t, 0.34f, 1.08f))
    val settleP = splashSpring(t, 1.32f, 1.55f, 0.62f)
    val cx = 540f + (1f - settleP) * (-34f * sin(PI.toFloat() * splashProg(t, 0.35f, 1.1f)))
    val yClimb = 1160f - 350f * climb
    val settleY = 810f + (900f - 810f) * settleP
    val ySmooth = yClimb * (1f - splashSmooth(splashProg(t, 1.24f, 0.18f))) +
        settleY * splashSmooth(splashProg(t, 1.24f, 0.18f))
    val turnP = splashSpring(t, 1.26f, 1.5f, 0.56f)
    val rotation = 33f * (1f - turnP)
    val entryScale = 0.68f + 0.06f * splashSmooth(splashProg(t, 0f, 0.4f))
    val finalScale = 1.06f
    val scale = if (t < 1.32f) {
        entryScale + (0.96f - entryScale) * splashOutCubic(splashProg(t, 0.34f, 1.08f))
    } else {
        0.96f + (finalScale - 0.96f) * settleP
    }
    val shakeEnv = splashSmooth(splashProg(t, 0.16f, 0.18f)) *
        (1f - splashSmooth(splashProg(t, 1.15f, 0.45f))) *
        (0.4f + 0.6f * fullBurn)
    val shX = sin(t * 107f) * 3.6f * shakeEnv
    val shY = sin(t * 137f + 0.7f) * 4.8f * shakeEnv
    val appear = splashSmooth(splashProg(t, 0.10f, 0.18f))

    val skyAlpha = splashSmooth(splashProg(t, 0.08f, 0.52f))
    val ambientAlpha = splashSmooth(splashProg(t, 0.08f, 0.5f)) * (0.45f + 0.55f * thrust)
    val earthRise = splashOutCubic(splashProg(t, 1.48f, 1.05f))
    val earthY = 560f * (1f - earthRise)
    val earthAlpha = splashSmooth(splashProg(t, 1.48f, 0.55f)) *
        (1f - splashSmooth(splashProg(t, 2.85f, 0.80f)))
    val pureBg = splashSmooth(splashProg(t, 2.90f, 0.85f))

    val viewScale = max(size.width / SPLASH_VB_W, size.height / SPLASH_VB_H)
    val offsetX = (size.width - SPLASH_VB_W * viewScale) / 2f
    val offsetY = (size.height - SPLASH_VB_H * viewScale) / 2f

    withTransform({
        translate(offsetX, offsetY)
        scale(viewScale, viewScale, pivot = Offset.Zero)
    }) {
        drawRect(Color(0xFF0B2237), size = Size(SPLASH_VB_W, SPLASH_VB_H))
        if (skyAlpha > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF061528), Color(0xFF0A2542), Color(0xFF0E3154)),
                    startY = 0f,
                    endY = SPLASH_VB_H,
                ),
                size = Size(SPLASH_VB_W, SPLASH_VB_H),
                alpha = skyAlpha,
            )
        }
        if (ambientAlpha > 0f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1FB6FF).copy(alpha = 0.34f),
                        Color(0xFF1287D8).copy(alpha = 0.13f),
                        Color(0xFF0B2237).copy(alpha = 0f),
                    ),
                    center = Offset(540f, 1120f),
                    radius = 780f,
                ),
                radius = 780f,
                center = Offset(540f, 1120f),
                alpha = ambientAlpha,
            )
        }

        withTransform({ translate(shX, shY) }) {
            // Stars: moving upward with the virtual camera.
            val scroll = splashScrollAt(t, data.scroll)
            val vel = splashVelocityAt(t)
            val starEnv = splashSmooth(splashProg(t, 0.22f, 0.35f)) *
                (1f - splashSmooth(splashProg(t, 1.65f, 0.95f)))
            data.stars.forEach { star ->
                val yy = (((star.y + scroll * star.k) % 2200f) + 2200f) % 2200f - 140f
                val len = 2f + vel * 76f * star.k
                drawLine(
                    color = Color(0xFFBFE8FF),
                    start = Offset(star.x, yy),
                    end = Offset(star.x, yy - len),
                    strokeWidth = star.width,
                    cap = StrokeCap.Round,
                    alpha = starEnv * star.alpha,
                )
            }

            // Earth arc rising into view behind the satellite.
            if (earthAlpha > 0f) {
                translate(0f, earthY) {
                    val center = Offset(540f, 3840f)
                    drawCircle(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF12436E), Color(0xFF0B2846), Color(0xFF071A2E)),
                            startY = 1460f,
                            endY = 2100f,
                        ),
                        radius = 2500f,
                        center = center,
                        alpha = earthAlpha,
                    )
                    drawCircle(
                        color = Color(0xFF2EC2FF),
                        radius = 2500f,
                        center = center,
                        style = Stroke(width = 48f),
                        alpha = earthAlpha * 0.32f,
                    )
                    drawCircle(
                        color = Color(0xFF6CE0FF),
                        radius = 2500f,
                        center = center,
                        style = Stroke(width = 9f),
                        alpha = earthAlpha * 0.72f,
                    )
                    drawCircle(
                        color = Color(0xFFD2F6FF),
                        radius = 2500f,
                        center = center,
                        style = Stroke(width = 2.5f),
                        alpha = earthAlpha * 0.95f,
                    )
                }
            }
        }

        if (pureBg > 0f) {
            drawRect(Color(0xFF0B2237), size = Size(SPLASH_VB_W, SPLASH_VB_H), alpha = pureBg)
        }

        withTransform({
            translate(cx, ySmooth)
            rotate(rotation, pivot = Offset.Zero)
            scale(scale, scale, pivot = Offset.Zero)
            translate(-512f, -512f)
        }) {
            if (thrust > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFDFFBFF).copy(alpha = 0.85f),
                            Color(0xFF38CDFF).copy(alpha = 0.45f),
                            Color(0xFF12B7F5).copy(alpha = 0f),
                        ),
                        center = Offset(584f, 623f),
                        radius = 210f,
                    ),
                    radius = 210f,
                    center = Offset(584f, 623f),
                    alpha = thrust * 0.85f,
                )
            }

            val emitTime = min(t, 1.42f)
            val sparkLife = 0.46f
            data.sparks.forEachIndexed { index, spark ->
                val age = (emitTime * (0.85f + (index % 5) * 0.06f) + spark.phase * sparkLife) % sparkLife
                val birthT = t - age
                val bornStrength = splashSmooth(splashProg(birthT, 0.16f, 0.20f)) *
                    (1f - splashSmooth(splashProg(birthT, 1.38f, 0.18f)))
                if (t <= 1.85f && bornStrength >= 0.01f) {
                    val dist = 20f + spark.speed * age * (0.65f + 0.5f * fullBurn) + 600f * age * age
                    val lat = spark.dx * (0.35f + age * 2.2f)
                    val px = NOZ_X + EX * dist + NX * lat
                    val py = NOZ_Y + EY * dist + NY * lat
                    drawCircle(
                        color = Color(0xFF9BEAFF),
                        radius = spark.r * (1f - age / sparkLife),
                        center = Offset(px, py),
                        alpha = bornStrength * (1f - age / sparkLife).pow(1.6f) * 0.85f,
                    )
                }
            }

            if (outerLen > 2f && thrust > 0.01f) {
                val outer = splashPlumePath(t, outerLen, outerW, 7f + 10f * fullBurn)
                val core = splashPlumePath(t, coreLen, coreW, 3f)
                drawPath(
                    path = outer,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF4FD8FF).copy(alpha = 0.85f),
                            Color(0xFF159FE8).copy(alpha = 0.58f),
                            Color(0xFF0D6AD1).copy(alpha = 0.22f),
                            Color(0xFF0B5CC4).copy(alpha = 0f),
                        ),
                        start = Offset(NOZ_X, NOZ_Y),
                        end = Offset(NOZ_X + EX * outerLen, NOZ_Y + EY * outerLen),
                    ),
                    alpha = min(1f, thrust * 1.1f),
                )
                drawPath(
                    path = outer,
                    color = Color(0xFF1FBFFF),
                    alpha = thrust * 0.34f,
                )
                drawPath(
                    path = core,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFFFFFFF),
                            Color(0xFFD9F9FF),
                            Color(0xFF6BE6FF).copy(alpha = 0.75f),
                            Color(0xFF12B7F5).copy(alpha = 0f),
                        ),
                        start = Offset(NOZ_X, NOZ_Y),
                        end = Offset(NOZ_X + EX * coreLen, NOZ_Y + EY * coreLen),
                    ),
                    alpha = min(1f, thrust * 1.2f),
                )
            }

            if (logo != null && appear > 0f) {
                withTransform({ translate(0f, 0f) }) {
                    drawImage(
                        image = logo,
                        topLeft = Offset(0f, 0f),
                        size = Size(1024f, 1024f),
                        alpha = appear,
                    )
                }
                val preGlow = exp(-((t - 0.24f) / 0.24f).pow(2f)) * 0.55f
                val orbitPulse = exp(-((t - 1.62f) / 0.34f).pow(2f)) * 0.42f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF45D6FF).copy(alpha = 0.60f),
                            Color(0xFF12B7F5).copy(alpha = 0.22f),
                            Color(0xFF12B7F5).copy(alpha = 0f),
                        ),
                        center = Offset(511.5f, 511.5f),
                        radius = 150f,
                    ),
                    radius = 150f,
                    center = Offset(511.5f, 511.5f),
                    alpha = max(preGlow, orbitPulse) * splashSmooth(splashProg(t, 0.10f, 0.10f)),
                )
                drawCircle(
                    color = Color(0xFF12B7F5),
                    radius = 41.6f,
                    center = Offset(511.5f, 511.5f),
                    alpha = appear,
                )
            }
        }
    }
}

private fun splashPlumePath(t: Float, length: Float, width0: Float, wobbleAmp: Float): Path {
    val n = 24
    val left = ArrayList<Offset>(n + 1)
    val right = ArrayList<Offset>(n + 1)
    for (i in 0..n) {
        val u = i / n.toFloat()
        val taper = (1f - u).pow(1.12f)
        val ripple = 1f + 0.12f * sin(t * 82f - u * 15f) + 0.07f * sin(t * 131f - u * 23f)
        val w = width0 * taper * ripple * (if (u < 0.04f) 0.92f + u * 2f else 1f)
        val sway = sin(t * 48f - u * 5.5f) * wobbleAmp * u +
            sin(t * 93f - u * 11f) * wobbleAmp * 0.35f * u
        val cx = NOZ_X + EX * (u * length) + NX * sway
        val cy = NOZ_Y + EY * (u * length) + NY * sway
        left += Offset(cx + NX * w, cy + NY * w)
        right += Offset(cx - NX * w, cy - NY * w)
    }
    return Path().apply {
        moveTo(left.first().x, left.first().y)
        for (i in 1..n) lineTo(left[i].x, left[i].y)
        for (i in n downTo 0) lineTo(right[i].x, right[i].y)
        close()
    }
}

private fun splashProg(t: Float, start: Float, duration: Float): Float =
    ((t - start) / duration).coerceIn(0f, 1f)

private fun splashSmooth(x: Float): Float {
    val v = x.coerceIn(0f, 1f)
    return v * v * (3f - 2f * v)
}

private fun splashOutCubic(x: Float): Float {
    val v = x.coerceIn(0f, 1f)
    return 1f - (1f - v).pow(3f)
}

private fun splashOutQuart(x: Float): Float {
    val v = x.coerceIn(0f, 1f)
    return 1f - (1f - v).pow(4f)
}

private fun splashSpring(t: Float, start: Float, freq: Float = 1.7f, zeta: Float = 0.52f): Float {
    val tau = t - start
    if (tau <= 0f) return 0f
    val wn = 2f * PI.toFloat() * freq
    val wd = wn * sqrt(1f - zeta * zeta)
    return (1f - exp(-zeta * wn * tau) *
        (cos(wd * tau) + (zeta * wn / wd) * sin(wd * tau))).toFloat()
}

private fun splashVelocityAt(t: Float): Float {
    val up = splashSmooth(splashProg(t, 0.34f, 0.95f))
    val down = 1f - splashSmooth(splashProg(t, 1.48f, 1.02f))
    return up * down
}

private fun splashScrollAt(t: Float, table: FloatArray): Float {
    val f = (t / 0.01f).coerceIn(0f, 599f)
    val i = f.toInt()
    val r = f - i
    return table[i] * (1f - r) + table[i + 1] * r
}
