package com.yarongoldshtein.siddur

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.roundToLong

fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** Rounds to 0.01° (about 1 km): enough for zmanim to within a few seconds, and all the app keeps. */
fun roundCoordinate(value: Double): Double = (value * 100).roundToLong() / 100.0

/**
 * The phone's approximate location, or null without permission or a fix. Only used
 * on the phone to calculate zmanim; it's never sent anywhere.
 */
@SuppressLint("MissingPermission")
suspend fun approximateLocation(context: Context): Pair<Double, Double>? {
    if (!hasLocationPermission(context)) return null
    val manager = context.getSystemService(LocationManager::class.java) ?: return null
    val providers = manager.getProviders(true)
    val provider = when {
        LocationManager.NETWORK_PROVIDER in providers -> LocationManager.NETWORK_PROVIDER
        LocationManager.FUSED_PROVIDER in providers && Build.VERSION.SDK_INT >= 31 -> LocationManager.FUSED_PROVIDER
        LocationManager.GPS_PROVIDER in providers -> LocationManager.GPS_PROVIDER
        else -> null
    }
    var location: Location? = null
    if (provider != null && Build.VERSION.SDK_INT >= 30) {
        location = withTimeoutOrNull(10_000) {
            suspendCancellableCoroutine { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                manager.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) { cont.resume(it) }
            }
        }
    }
    if (location == null) {
        location = providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    }
    return location?.let { roundCoordinate(it.latitude) to roundCoordinate(it.longitude) }
}
