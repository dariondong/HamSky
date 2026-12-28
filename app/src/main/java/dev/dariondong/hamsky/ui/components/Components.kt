package dev.dariondong.hamsky.ui.components

import android.graphics.BitmapFactory
import android.graphics.Paint
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dariondong.hamsky.R
import dev.dariondong.hamsky.data.ActivityLevel
import dev.dariondong.hamsky.data.PassWindow
import dev.dariondong.hamsky.data.SatInfo
import dev.dariondong.hamsky.ui.AppTab
import dev.dariondong.hamsky.ui.theme.QqAmber
import dev.dariondong.hamsky.ui.theme.QqBlue
import dev.dariondong.hamsky.ui.theme.QqGreen
import dev.dariondong.hamsky.ui.theme.QqViolet
import dev.dariondong.hamsky.util.activityShortLabel
import dev.dariondong.hamsky.util.clockText
import dev.dariondong.hamsky.util.countdownText
import dev.dariondong.hamsky.util.dayLabel
import dev.dariondong.hamsky.util.durationText
import dev.dariondong.hamsky.util.elevationText
import dev.dariondong.hamsky.util.formatFrequency
import dev.dariondong.hamsky.util.passQualityLabel
import dev.dariondong.hamsky.util.reportStatusLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun rememberNow(intervalMs: Long = 1_000L): State<Long> =
    produceState(initialValue = System.currentTimeMillis(), key1 = intervalMs) {
        while (true) {
            value = System.currentTimeMillis()
            delay(intervalMs)
        }
    }

private val QqAvatarPalette = listOf(
    QqBlue,
    QqGreen,
    QqAmber,
    QqViolet,
    Color(0xFFFF5C8A),
    Color(0xFF00B8D9),
)

internal fun avatarColor(seed: Int): Color =
    QqAvatarPalette[(seed and 0x7FFFFFFF) % QqAvatarPalette.size]

internal fun avatarColor(seed: String): Color = avatarColor(seed.hashCode())

@Composable
fun QqTag(
    text: String,
    color: Color = QqBlue,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
) {
    val dark = isSystemInDarkTheme()
    val background = when {
        filled -> color
        dark -> color.copy(alpha = 0.2f)
        else -> color.copy(alpha = 0.11f)
    }
    Box(
        modifier
            .clip(CircleShape)
            .background(background)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = if (filled) Color.White else color,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
        )
    }
}

@Composable
fun ActivityChip(level: ActivityLevel, modifier: Modifier = Modifier) {
    QqTag(text = activityShortLabel(level), color = activityColor(level), modifier = modifier)
}

@Composable
fun activityColor(level: ActivityLevel): Color = when (level) {
    ActivityLevel.CREW -> QqViolet
    ActivityLevel.HEARD -> QqGreen
    ActivityLevel.TELEMETRY -> QqBlue
    ActivityLevel.QUIET -> MaterialTheme.colorScheme.onSurfaceVariant
    ActivityLevel.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun reportStatusColor(status: String): Color = when (status) {
    "Heard" -> QqGreen
    "Crew Active" -> QqViolet
    "Telemetry Only" -> QqBlue
    "Not Heard" -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun ReportStatusChip(status: String, modifier: Modifier = Modifier) {
    QqTag(reportStatusLabel(status), reportStatusColor(status), modifier)
}

@Composable
fun QqChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = CircleShape
    val background by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        animationSpec = tween(180),
        label = "chipBackground",
    )
    val foreground by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "chipForeground",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = tween(180),
        label = "chipBorder",
    )
    Surface(
        modifier = modifier
            .clip(shape)
            .clickable { onClick() },
        shape = shape,
        color = background,
        contentColor = foreground,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
        )
    }
}

@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "cardPressScale",
    )
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClick = onClick,
        )
    } else {
        Modifier
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .then(clickModifier),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = border,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun SectionHeader(
    title: String,
    trailing: String? = null,
    onTrailingClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null && onTrailingClick != null) {
            TextButton(
                onClick = onTrailingClick,
                contentPadding = PaddingValues(horizontal = 6.dp),
            ) {
                Text(trailing, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun SatelliteBadge(
    noradId: Int,
    name: String,
    size: Dp = 46.dp,
    modifier: Modifier = Modifier,
) {
    val initials = remember(name) {
        name.filter { it.isLetterOrDigit() }.take(2).uppercase().ifBlank { "SAT" }
    }
    val fontSize = with(LocalDensity.current) { (size.value * 0.31f).sp }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(avatarColor(noradId)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
            ),
        )
    }
}

@Composable
fun ProfileAvatar(
    avatarPath: String,
    callsign: String,
    size: Dp,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val image by produceState<ImageBitmap?>(initialValue = null, key1 = avatarPath) {
        value = if (avatarPath.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(avatarPath)?.asImageBitmap() }.getOrNull()
            }
        }
    }
    val initial = callsign.take(2).uppercase().ifBlank { "AM" }
    val fallbackColor = remember(callsign) { avatarColor(callsign) }
    val fontSize = with(LocalDensity.current) { (size.value * 0.34f).sp }
    val clickModifier = if (onClick != null) Modifier.clickable { onClick() } else Modifier
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .then(clickModifier),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = image, animationSpec = tween(240), label = "profileAvatar") { bitmap ->
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "头像",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(fallbackColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = initial,
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = fontSize),
                    )
                }
            }
        }
    }
}

@Composable
fun QqStarButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
    contentDescription: String? = null,
) {
    val scale by animateFloatAsState(
        targetValue = if (isFavorite) 1.14f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "starScale",
    )
    val tint by animateColorAsState(
        targetValue = if (isFavorite) QqBlue else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
        animationSpec = tween(180),
        label = "starTint",
    )
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            imageVector = Icons.Default.Star,
            contentDescription = contentDescription ?: if (isFavorite) "取消关注" else "关注",
            tint = tint,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        )
    }
}

@Composable
fun EmptyState(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_satellite),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(36.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun ErrorBanner(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            if (onRetry != null) {
                TextButton(onClick = onRetry, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("重试", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun QqBottomBar(selected: AppTab, onSelect: (AppTab) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppTab.entries.forEach { tab ->
                    val isSelected = selected == tab
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(180),
                        label = "tabColor",
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (isSelected) 1.06f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        label = "tabScale",
                    )
                    val icon = when (tab) {
                        AppTab.HOME -> if (isSelected) Icons.Default.Home else Icons.Outlined.Home
                        AppTab.PASS -> if (isSelected) Icons.Default.DateRange else Icons.Outlined.DateRange
                        AppTab.FEED -> if (isSelected) Icons.Default.Notifications else Icons.Outlined.Notifications
                        AppTab.ME -> if (isSelected) Icons.Default.Person else Icons.Outlined.Person
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .selectable(
                                selected = isSelected,
                                onClick = { onSelect(tab) },
                                role = Role.Tab,
                            )
                            .padding(vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = tab.label,
                            tint = contentColor,
                            modifier = Modifier
                                .size(23.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                },
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = contentColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ElevationArc(
    maxElevation: Double,
    modifier: Modifier = Modifier,
) {
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val color = when {
        maxElevation >= 35 -> QqGreen
        maxElevation >= 15 -> QqBlue
        else -> QqAmber
    }
    Box(modifier = modifier, contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 4.dp.toPx()
            val radius = min(size.width / 2f, size.height) - stroke
            val center = Offset(size.width / 2f, size.height - stroke / 2f)
            if (radius <= 0f) return@Canvas
            val rect = Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
            drawArc(
                color = trackColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = rect.topLeft,
                size = rect.size,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            val fraction = (maxElevation / 90.0).coerceIn(0.02, 1.0)
            drawArc(
                color = color,
                startAngle = 180f,
                sweepAngle = (180f * fraction).toFloat(),
                useCenter = false,
                topLeft = rect.topLeft,
                size = rect.size,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        Text(
            text = maxElevation.toInt().coerceIn(0, 90).toString() + "°",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 2.dp),
        )
    }
}

@Composable
fun PolarPlot(
    azimuthDeg: Double,
    elevationDeg: Double,
    modifier: Modifier = Modifier,
) {
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val density = LocalDensity.current
    val labelSize = with(density) { 11.sp.toPx() }
    val blue = QqBlue
    val belowColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    val visible = elevationDeg >= 0.0
    val content = buildString {
        append("天空图，方位 ")
        append(azimuthDeg.toInt())
        append(" 度，仰角 ")
        append(elevationDeg.toInt())
        append(" 度")
    }

    Canvas(
        modifier = modifier.semantics { contentDescription = content },
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = min(size.width, size.height) / 2f - 20.dp.toPx()
        if (radius <= 0f) return@Canvas
        drawCircle(gridColor, radius, center, style = Stroke(1.2.dp.toPx()))
        drawCircle(gridColor.copy(alpha = 0.7f), radius * 2 / 3, center, style = Stroke(1.dp.toPx()))
        drawCircle(gridColor.copy(alpha = 0.7f), radius / 3, center, style = Stroke(1.dp.toPx()))
        drawLine(gridColor, Offset(center.x - radius, center.y), Offset(center.x + radius, center.y), 1.dp.toPx())
        drawLine(gridColor, Offset(center.x, center.y - radius), Offset(center.x, center.y + radius), 1.dp.toPx())

        val paint = Paint().apply {
            isAntiAlias = true
            color = labelColor.toArgb()
            textSize = labelSize
            textAlign = Paint.Align.CENTER
        }
        val native = drawContext.canvas.nativeCanvas
        val offset = 8.dp.toPx()
        native.drawText("N", center.x, center.y - radius - offset, paint)
        native.drawText("S", center.x, center.y + radius + offset + labelSize, paint)
        native.drawText("E", center.x + radius + offset + 4.dp.toPx(), center.y + labelSize / 3, paint)
        native.drawText("W", center.x - radius - offset - 4.dp.toPx(), center.y + labelSize / 3, paint)

        val safeElevation = elevationDeg.coerceIn(-90.0, 90.0)
        val r = if (safeElevation >= 0) radius * ((90.0 - safeElevation) / 90.0).toFloat() else radius
        val azRad = Math.toRadians((azimuthDeg % 360 + 360) % 360)
        val position = Offset(
            center.x + r * sin(azRad).toFloat(),
            center.y - r * cos(azRad).toFloat(),
        )
        drawLine(
            color = (if (visible) blue else belowColor).copy(alpha = 0.25f),
            start = center,
            end = position,
            strokeWidth = 1.dp.toPx(),
        )
        val markerColor = if (visible) blue else belowColor
        drawCircle(markerColor.copy(alpha = 0.2f), 12.dp.toPx(), position)
        drawCircle(markerColor, 6.5.dp.toPx(), position)
        drawCircle(Color.White, 2.5.dp.toPx(), position)
        drawCircle(Color.White.copy(alpha = 0.9f), 1.8.dp.toPx(), center)
        drawCircle(gridColor, 2.2.dp.toPx(), center, style = Stroke(1.dp.toPx()))
    }
}

@Composable
fun SatelliteRow(
    sat: SatInfo,
    nextPass: PassWindow?,
    nowMs: Long,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SoftCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            SatelliteBadge(sat.noradId, sat.name, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = sat.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "#${sat.noradId} · ${sat.fullName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    QqStarButton(
                        isFavorite = isFavorite,
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(32.dp),
                        iconSize = 20.dp,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (sat.recentHeardCount > 0) {
                        QqTag("近期听到 · ${sat.recentHeardCount} 次", QqGreen)
                    } else {
                        ActivityChip(sat.activity)
                    }
                    if (sat.transmitters.isNotEmpty()) {
                        QqTag("${sat.transmitters.size} 个频率", QqBlue)
                    }
                    sat.primaryTransmitter?.mode?.takeIf { it.isNotBlank() }?.let { mode ->
                        QqTag(mode, QqBlue)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        nextPass == null -> "暂无可用过境"
                        nowMs in nextPass.aosMs..nextPass.losMs -> "正在过境 · 最高 ${elevationText(nextPass.maxElevation)}"
                        else -> "下次过境 ${nextPass.aosMs.dayLabel(nowMs)} ${nextPass.aosMs.clockText()} · 最高 ${elevationText(nextPass.maxElevation)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (nextPass != null && nowMs in nextPass.aosMs..nextPass.losMs) {
                        QqBlue
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun PassCard(
    pass: PassWindow,
    nowMs: Long,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    showDay: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val inProgress = nowMs in pass.aosMs..pass.losMs
    SoftCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.width(50.dp)) {
                Text(
                    text = pass.aosMs.clockText(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (inProgress) QqBlue else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = pass.losMs.clockText(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (showDay) pass.aosMs.dayLabel(nowMs) else durationText(pass.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = pass.satelliteName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (inProgress) {
                        Spacer(Modifier.width(4.dp))
                        QqTag("进行中", QqBlue)
                    }
                }
                Text(
                    text = "最高 ${elevationText(pass.maxElevation)} · ${passQualityLabel(pass.maxElevation)} · ${durationText(pass.durationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val freq = pass.frequencyLabel
                    if (freq != null) {
                        QqTag("$freq ${pass.mode.orEmpty()}".trim(), QqBlue)
                    } else {
                        QqTag("频率未知", MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(6.dp))
                    if (!inProgress) {
                        Text(
                            text = countdownText(pass.aosMs, nowMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                QqStarButton(
                    isFavorite = isFavorite,
                    onClick = onToggleFavorite,
                    modifier = Modifier.size(30.dp),
                    iconSize = 18.dp,
                )
                ElevationArc(
                    maxElevation = pass.maxElevation,
                    modifier = Modifier.size(width = 44.dp, height = 30.dp),
                )
            }
        }
    }
}
