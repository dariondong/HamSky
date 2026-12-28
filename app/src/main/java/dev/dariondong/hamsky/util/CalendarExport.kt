package dev.dariondong.hamsky.util

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import dev.dariondong.hamsky.data.PassWindow
import java.util.TimeZone

/**
 * Opens the system calendar's insert screen for one concrete pass. No calendar
 * permission is required; the user confirms the event in their calendar app.
 */
fun addPassToCalendar(context: Context, pass: PassWindow) {
    val radio = listOfNotNull(pass.frequencyLabel, pass.mode?.takeIf { it.isNotBlank() })
        .joinToString(" ")
        .ifBlank { "频率未知" }
    val sstv = if (pass.hasSstv) "\n模式：SSTV" else ""
    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, "HamSky · ${pass.satelliteName} 过境")
        putExtra(
            CalendarContract.Events.DESCRIPTION,
            "HamSky 卫星过境\n卫星：${pass.satelliteName}（NORAD ${pass.noradId}）\n" +
                "最高仰角：${elevationText(pass.maxElevation)}\n频率：$radio$sstv",
        )
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, pass.aosMs)
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, pass.losMs)
        putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false)
        putExtra(CalendarContract.Events.EVENT_LOCATION, "最高仰角 ${elevationText(pass.maxElevation)}")
        putExtra(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_FREE)
        putExtra(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
    }
    runCatching { context.startActivity(intent) }
        .onFailure { Toast.makeText(context, "没有可用的日历应用", Toast.LENGTH_SHORT).show() }
}
