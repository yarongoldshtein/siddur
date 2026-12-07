package com.yarongoldshtein.siddur

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToLong

/** A result of the online search. */
data class FoundPlace(val name: String, val detail: String, val latitude: Double, val longitude: Double, val inIsrael: Boolean)

/**
 * Whether the phone has a geocoding service. The search goes through it (on most phones, Google's),
 * not through the app, which has no internet permission.
 */
fun onlineSearchAvailable(): Boolean = Geocoder.isPresent()

/** Searches for [query] with the phone's geocoding service; null if it failed. */
suspend fun searchOnline(context: Context, query: String): List<FoundPlace>? {
    val geocoder = Geocoder(context, Locale.forLanguageTag("he"))
    val addresses: List<Address>? = if (Build.VERSION.SDK_INT >= 33) {
        withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine { cont ->
                geocoder.getFromLocationName(query, 10, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (cont.isActive) cont.resume(addresses)
                    }

                    override fun onError(errorMessage: String?) {
                        if (cont.isActive) cont.resume(null)
                    }
                })
            }
        }
    } else {
        withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            runCatching { geocoder.getFromLocationName(query, 10) }.getOrNull()
        }
    }
    return addresses?.filter { it.hasLatitude() && it.hasLongitude() }?.map { a ->
        FoundPlace(
            name = a.locality ?: a.featureName ?: query,
            detail = listOfNotNull(a.adminArea, a.countryName).distinct().joinToString(", "),
            latitude = round4(a.latitude),
            longitude = round4(a.longitude),
            inIsrael = a.countryCode in setOf("IL", "PS"),
        )
    }?.distinctBy { Triple(it.name, it.latitude, it.longitude) }
}

private fun round4(v: Double) = (v * 10_000).roundToLong() / 10_000.0
