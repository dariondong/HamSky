package dev.dariondong.hamsky.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class PermissionSnapshot(
    val notificationsEnabled: Boolean,
    val exactAlarmsAllowed: Boolean,
    val locationGranted: Boolean,
)

fun readPermissions(context: Context): PermissionSnapshot {
    val notificationPermission = if (Build.VERSION.SDK_INT >= 33) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    val notificationsEnabled = notificationPermission &&
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    val exactAlarms = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
    } else {
        true
    }
    return PermissionSnapshot(
        notificationsEnabled = notificationsEnabled,
        exactAlarmsAllowed = exactAlarms,
        locationGranted = hasLocationPermission(context),
    )
}

fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

/**
 * Best-effort, one-shot foreground location (no background location permission).
 * Uses a recent last-known fix when available, otherwise waits up to 20 seconds.
 */
@SuppressLint("MissingPermission")
suspend fun fetchCurrentLocation(context: Context): Location? {
    if (!hasLocationPermission(context)) return null
    val manager = context.getSystemService(LocationManager::class.java) ?: return null
    val providers = buildList {
        if (runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
            add(LocationManager.GPS_PROVIDER)
        }
        if (runCatching { manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
            add(LocationManager.NETWORK_PROVIDER)
        }
    }
    if (providers.isEmpty()) return null

    val lastKnown = providers.mapNotNull { provider ->
        runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
    }.maxByOrNull { it.time }
    if (lastKnown != null && System.currentTimeMillis() - lastKnown.time < 15 * 60_000L) {
        return lastKnown
    }

    val provider = providers.firstOrNull { it == LocationManager.GPS_PROVIDER } ?: providers.first()
    val current = withTimeoutOrNull(20_000L) { requestSingleLocation(context, manager, provider) }
    return current ?: lastKnown
}

@SuppressLint("MissingPermission")
private suspend fun requestSingleLocation(
    context: Context,
    manager: LocationManager,
    provider: String,
): Location? = suspendCancellableCoroutine { continuation ->
    if (Build.VERSION.SDK_INT >= 30) {
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { signal.cancel() }
        manager.getCurrentLocation(
            provider,
            signal,
            ContextCompat.getMainExecutor(context),
        ) { location ->
            if (continuation.isActive) continuation.resume(location)
        }
    } else {
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                manager.removeUpdates(this)
                if (continuation.isActive) continuation.resume(location)
            }

            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) {
                if (continuation.isActive) continuation.resume(null)
            }
        }
        manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
        continuation.invokeOnCancellation { manager.removeUpdates(listener) }
    }
}
