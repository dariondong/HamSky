package dev.dariondong.hamsky.util

import dev.dariondong.hamsky.data.ActivityLevel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val clockFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val clockSecondsFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
private val dateFormatter = DateTimeFormatter.ofPattern("M月d日")
private val dateTimeFormatter = DateTimeFormatter.ofPattern("M月d日 HH:mm")
private val fullDateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
private val utcFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'")

private fun zone(): ZoneId = ZoneId.systemDefault()
private fun localDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone()).toLocalDate()
private fun localDateTime(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone())

fun Long.clockText(): String = localDateTime(this).format(clockFormatter)

fun Long.clockSecondsText(): String = localDateTime(this).format(clockSecondsFormatter)

fun Long.dateTimeText(): String = localDateTime(this).format(dateTimeFormatter)

fun Long.fullDateTimeText(): String = localDateTime(this).format(fullDateTimeFormatter)

fun Long.utcDateTimeText(): String =
    Instant.ofEpochMilli(this).atZone(ZoneId.of("UTC")).format(utcFormatter)

fun Long.dateText(): String = localDateTime(this).format(dateFormatter)

/** 今天 / 明天 / 后天 / 昨天 / 月日 */
fun Long.dayLabel(nowMs: Long): String {
    val target = localDate(this)
    val today = localDate(nowMs)
    return when (target) {
        today -> "今天"
        today.plusDays(1) -> "明天"
        today.plusDays(2) -> "后天"
        today.minusDays(1) -> "昨天"
        else -> target.format(dateFormatter)
    }
}

fun Long.relativeText(nowMs: Long): String {
    val delta = (nowMs - this).coerceAtLeast(0L)
    val minutes = delta / 60_000
    return when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "$minutes 分钟前"
        minutes < 1440 -> "${minutes / 60} 小时前"
        else -> "${minutes / 1440} 天前"
    }
}

fun countdownText(targetMs: Long, nowMs: Long): String {
    val delta = targetMs - nowMs
    if (delta <= 0) return "即将开始"
    val seconds = delta / 1000
    return when {
        seconds < 60 -> "${seconds} 秒后"
        delta < 3_600_000 -> "${delta / 60_000} 分钟后"
        delta < 86_400_000 -> "${delta / 3_600_000} 小时 ${(delta % 3_600_000) / 60_000} 分后"
        else -> "${delta / 86_400_000} 天 ${(delta % 86_400_000) / 3_600_000} 小时后"
    }
}

/** Compact monospace timer for a prominent countdown: MM:SS or HH:MM:SS. */
fun clockCountdownText(targetMs: Long, nowMs: Long): String {
    val delta = targetMs - nowMs
    if (delta <= 0) return "00:00"
    val seconds = delta / 1000
    val days = seconds / 86_400
    val hours = (seconds % 86_400) / 3_600
    val minutes = (seconds % 3_600) / 60
    val secs = seconds % 60
    return when {
        days > 0 -> "${days}天 ${hours}时"
        hours > 0 -> String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, secs)
        else -> String.format(Locale.US, "%02d:%02d", minutes, secs)
    }
}

fun remainingClockText(nowMs: Long, endMs: Long): String = clockCountdownText(endMs, nowMs)

fun remainingText(nowMs: Long, endMs: Long): String {
    val delta = endMs - nowMs
    if (delta <= 0) return "即将结束"
    val seconds = delta / 1000
    return when {
        seconds < 60 -> "${seconds} 秒"
        delta < 3_600_000 -> "${delta / 60_000} 分钟"
        else -> "${delta / 3_600_000} 小时 ${(delta % 3_600_000) / 60_000} 分"
    }
}

/** Remaining time with second precision, used for the pass detail and live notification. */
fun remainingSecondsText(nowMs: Long, endMs: Long): String {
    val total = ((endMs - nowMs).coerceAtLeast(0L) + 999L) / 1000L
    if (total <= 0L) return "即将结束"
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val seconds = total % 60L
    return buildString {
        if (hours > 0) append("${hours} 小时 ")
        if (hours > 0 || minutes > 0) append("${minutes} 分 ")
        append("${seconds} 秒")
    }
}

fun durationText(durationMs: Long): String {
    val seconds = (durationMs / 1000).coerceAtLeast(0)
    return when {
        seconds < 60 -> "${seconds} 秒"
        seconds < 3600 -> "${(seconds + 30) / 60} 分钟"
        else -> "${seconds / 3600} 小时 ${(seconds % 3600) / 60} 分"
    }
}

fun parseIsoToMs(raw: String?): Long? {
    if (raw.isNullOrBlank()) return null
    return runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
}

// ---------------------------------------------------------------------------
// Maidenhead locator
// ---------------------------------------------------------------------------

fun latLonToMaidenhead(lat: Double, lon: Double, precision: Int = 4): String {
    val safeLat = lat.coerceIn(-90.0, 90.0 - 1e-9)
    val safeLon = lon.coerceIn(-180.0, 180.0 - 1e-9)
    val lonShifted = safeLon + 180.0
    val latShifted = safeLat + 90.0

    var lonRest = lonShifted
    var latRest = latShifted
    val lonField = (lonRest / 20.0).toInt().coerceIn(0, 17)
    lonRest -= lonField * 20.0
    val latField = (latRest / 10.0).toInt().coerceIn(0, 17)
    latRest -= latField * 10.0
    val lonSquare = (lonRest / 2.0).toInt().coerceIn(0, 9)
    lonRest -= lonSquare * 2.0
    val latSquare = latRest.toInt().coerceIn(0, 9)
    latRest -= latSquare.toDouble()

    val sb = StringBuilder()
    sb.append(('A' + lonField))
    sb.append(('A' + latField))
    sb.append(('0' + lonSquare))
    sb.append(('0' + latSquare))

    if (precision >= 6) {
        val lonSub = (lonRest / (2.0 / 24.0)).toInt().coerceIn(0, 23)
        val latSub = (latRest / (1.0 / 24.0)).toInt().coerceIn(0, 23)
        sb.append(('A' + lonSub))
        sb.append(('A' + latSub))
    }
    return sb.toString()
}

/** Center of a 2/4/6 character Maidenhead square. */
fun maidenheadToLatLon(raw: String): Pair<Double, Double>? {
    val grid = raw.trim().uppercase(Locale.US)
    if (grid.length !in listOf(2, 4, 6)) return null
    if (!Regex("^[A-R]{2}([0-9]{2}([A-X]{2})?)?$").matches(grid)) return null

    val lonField = grid[0] - 'A'
    val latField = grid[1] - 'A'
    var lon = -180.0 + lonField * 20.0
    var lat = -90.0 + latField * 10.0
    if (grid.length >= 4) {
        lon += (grid[2] - '0') * 2.0
        lat += (grid[3] - '0') * 1.0
    }
    if (grid.length >= 6) {
        lon += (grid[4] - 'A') * (2.0 / 24.0) + (0.5 / 12.0)
        lat += (grid[5] - 'A') * (1.0 / 24.0) + (0.5 / 24.0)
    } else if (grid.length == 4) {
        lon += 1.0
        lat += 0.5
    } else {
        lon += 10.0
        lat += 5.0
    }
    return lat to lon
}

// ---------------------------------------------------------------------------
// Radio formatting
// ---------------------------------------------------------------------------

fun formatFrequency(hz: Long?): String {
    if (hz == null || hz <= 0) return "—"
    return when {
        hz >= 1_000_000_000 -> {
            val v = hz / 1_000_000_000.0
            val s = String.format(Locale.US, "%.3f", v).trimEnd('0').trimEnd('.')
            "$s GHz"
        }
        hz >= 1_000_000 -> {
            val v = hz / 1_000_000.0
            val s = String.format(Locale.US, "%.3f", v).trimEnd('0').trimEnd('.')
            "$s MHz"
        }
        else -> {
            val v = hz / 1000.0
            val s = String.format(Locale.US, "%.1f", v).trimEnd('0').trimEnd('.')
            "$s kHz"
        }
    }
}

fun formatFrequencyNarrow(hz: Long?): String {
    if (hz == null || hz <= 0) return "—"
    return when {
        hz >= 1_000_000_000 -> {
            val v = hz / 1_000_000_000.0
            val s = String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')
            "${s}G"
        }
        hz >= 1_000_000 -> {
            val v = hz / 1_000_000.0
            val s = String.format(Locale.US, "%.3f", v).trimEnd('0').trimEnd('.')
            "${s}M"
        }
        else -> "—"
    }
}

fun bandName(hz: Long?): String = when (hz) {
    null -> "—"
    in 1_800_000..30_000_000 -> "HF"
    in 50_000_000..54_000_000 -> "6m"
    in 144_000_000..148_000_000 -> "2m"
    in 430_000_000..440_000_000 -> "70cm"
    in 1_240_000_000..1_300_000_000 -> "23cm"
    in 2_400_000_000..2_450_000_000 -> "13cm"
    in 5_650_000_000..5_925_000_000 -> "5cm"
    else -> "UHF/SHF"
}

fun dopplerShiftHz(downlinkHz: Long, rangeRateKmS: Double): Long =
    (-downlinkHz * (rangeRateKmS * 1000.0) / 299_792_458.0).roundToLong()

fun elevationText(deg: Double): String = "${deg.roundToInt()}°"

fun passQualityLabel(maxElevation: Double): String = when {
    maxElevation >= 60 -> "极佳"
    maxElevation >= 35 -> "很好"
    maxElevation >= 15 -> "可用"
    else -> "低仰角"
}

// ---------------------------------------------------------------------------
// Human labels for crowd-sourced activity
// ---------------------------------------------------------------------------

fun activityLabel(level: ActivityLevel): String = when (level) {
    ActivityLevel.CREW -> "航天员操作"
    ActivityLevel.HEARD -> "近期被听到"
    ActivityLevel.TELEMETRY -> "仅收到遥测"
    ActivityLevel.QUIET -> "近期未听到"
    ActivityLevel.UNKNOWN -> "暂无报告"
}

fun activityShortLabel(level: ActivityLevel): String = when (level) {
    ActivityLevel.CREW -> "航天员"
    ActivityLevel.HEARD -> "活跃"
    ActivityLevel.TELEMETRY -> "遥测"
    ActivityLevel.QUIET -> "安静"
    ActivityLevel.UNKNOWN -> "未知"
}

fun reportStatusLabel(status: String): String = when (status) {
    "Heard" -> "听到"
    "Crew Active" -> "航天员操作"
    "Telemetry Only" -> "仅遥测"
    "Not Heard" -> "未听到"
    else -> status.ifBlank { "未知" }
}

fun activityLevelFromReport(status: String?): ActivityLevel = when (status) {
    "Crew Active" -> ActivityLevel.CREW
    "Heard" -> ActivityLevel.HEARD
    "Telemetry Only" -> ActivityLevel.TELEMETRY
    "Not Heard" -> ActivityLevel.QUIET
    else -> ActivityLevel.UNKNOWN
}

fun azimuthCompass(deg: Double): String {
    val dirs = listOf("北", "东北", "东", "东南", "南", "西南", "西", "西北")
    val normalized = ((deg % 360) + 360) % 360
    return dirs[((normalized + 22.5) / 45.0).toInt() % 8]
}
