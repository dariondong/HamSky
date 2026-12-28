package dev.dariondong.hamsky.notify

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.dariondong.hamsky.MainActivity
import dev.dariondong.hamsky.R
import dev.dariondong.hamsky.ui.theme.QqBlue
import dev.dariondong.hamsky.util.relativeText
import dev.dariondong.hamsky.util.reportStatusLabel

data class ActivityAlertItem(
    val noradId: Int,
    val satelliteName: String,
    val status: String,
    val timeMs: Long,
)

object RealtimeNotifications {
    private const val ACTIVITY_NOTIFICATION_BASE = 1_500_000_000
    private const val TEST_NOTIFICATION_ID = 1_999_999_999

    fun showActivityAlerts(context: Context, items: List<ActivityAlertItem>): Boolean {
        if (items.isEmpty() || !notificationsAllowed(context)) return false
        val now = System.currentTimeMillis()
        val sorted = items.sortedByDescending { it.timeMs }
        val shown = sorted.take(4)
        val remaining = sorted.size - shown.size
        val title = if (sorted.size == 1) {
            "${sorted.first().satelliteName} 有新听况"
        } else {
            "关注卫星有新听况"
        }
        val summary = shown.joinToString("、") { it.satelliteName } +
            if (remaining > 0) " 等 ${sorted.size} 颗" else ""
        val lines = buildString {
            append(summary)
            shown.forEach { item ->
                append('\n')
                append(item.satelliteName).append(" · ")
                append(reportStatusLabel(item.status)).append(" · ")
                append(item.timeMs.relativeText(now))
            }
            if (remaining > 0) {
                append('\n').append("另有 ").append(remaining).append(" 颗卫星")
            }
        }

        val notification = NotificationCompat.Builder(context, NotificationContract.CHANNEL_ACTIVITY)
            .setSmallIcon(R.drawable.ic_stat_satellite)
            .setColor(androidx.core.content.ContextCompat.getColor(context, R.color.qq_blue))
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(feedContentIntent(context, null))
            .setWhen(sorted.first().timeMs)
            .setShowWhen(true)
            .setNumber(sorted.size)
            .build()

        val id = ACTIVITY_NOTIFICATION_BASE + (now / 1000 % 100_000).toInt()
        NotificationManagerCompat.from(context).notify(id, notification)
        return true
    }

    fun showTestNotification(context: Context): Boolean {
        if (!notificationsAllowed(context)) return false
        val notification = NotificationCompat.Builder(context, NotificationContract.CHANNEL_ACTIVITY)
            .setSmallIcon(R.drawable.ic_stat_satellite)
            .setColor(androidx.core.content.ContextCompat.getColor(context, R.color.qq_blue))
            .setContentTitle("通知测试")
            .setContentText("HamSky 系统通知工作正常。")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setAutoCancel(true)
            .setContentIntent(feedContentIntent(context, null))
            .build()
        NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notification)
        return true
    }

    private fun notificationsAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun feedContentIntent(context: Context, noradId: Int?): android.app.PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (noradId != null && noradId > 0) {
                putExtra(NotificationContract.EXTRA_OPEN_NORAD, noradId)
            } else {
                putExtra(NotificationContract.EXTRA_OPEN_TAB, NotificationContract.TAB_FEED)
            }
        }
        return android.app.PendingIntent.getActivity(
            context,
            if (noradId != null) 2_000_000 + (noradId % 100_000) else 2_999_999,
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
