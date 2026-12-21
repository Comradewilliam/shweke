package com.example.domain

import com.example.model.AppLanguage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object MessageFormatter {

    fun formatTime24h(timeMillis: Long): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        return fmt.format(Date(timeMillis))
    }

    fun formatDateTime24h(timeMillis: Long): String {
        val fmt = SimpleDateFormat("dd MMM • HH:mm", Locale.US)
        return fmt.format(Date(timeMillis))
    }

    fun buildMapsUrl(lat: Double, lng: Double): String {
        val latStr = "%.6f".format(Locale.US, lat)
        val lngStr = "%.6f".format(Locale.US, lng)
        return "https://maps.google.com/?q=$latStr,$lngStr"
    }

    fun buildPhase1Sms(
        baseMessage: String,
        language: AppLanguage,
        recentCachedLat: Double? = null,
        recentCachedLng: Double? = null,
        recentCachedAccuracy: Float? = null
    ): String {
        val cleanBase = baseMessage.trim().ifEmpty {
            com.example.model.AppConfig.defaultMessageFor(language)
        }
        return if (recentCachedLat != null && recentCachedLng != null) {
            val latStr = "%.5f".format(Locale.US, recentCachedLat)
            val lngStr = "%.5f".format(Locale.US, recentCachedLng)
            val url = buildMapsUrl(recentCachedLat, recentCachedLng)
            val accSuffix = recentCachedAccuracy?.let { " (~${it.roundToInt()}m)" } ?: ""
            if (language == AppLanguage.SW) {
                "$cleanBase\nEneo: $latStr, $lngStr $url$accSuffix"
            } else {
                "$cleanBase\nLocation: $latStr, $lngStr $url$accSuffix"
            }
        } else {
            if (language == AppLanguage.SW) {
                "$cleanBase (Inatafuta GPS - eneo litafuata punde)"
            } else {
                "$cleanBase (Locating GPS - coordinates will follow shortly)"
            }
        }
    }

    fun buildPhase2LocationSms(
        lat: Double,
        lng: Double,
        accuracyMeters: Float,
        timestampMillis: Long,
        language: AppLanguage,
        isCachedFallback: Boolean = false
    ): String {
        val timeStr = formatTime24h(timestampMillis)
        val latStr = "%.6f".format(Locale.US, lat)
        val lngStr = "%.6f".format(Locale.US, lng)
        val url = buildMapsUrl(lat, lng)
        val acc = accuracyMeters.roundToInt().coerceAtLeast(1)

        return if (language == AppLanguage.SW) {
            val prefix = if (isCachedFallback) {
                "Eneo la Mwisho la Dharura ($timeStr)"
            } else {
                "Sasisho la Eneo la Dharura ($timeStr)"
            }
            "$prefix: Lat $latStr, Lng $lngStr $url (Usahihi: ~${acc}m)"
        } else {
            val prefix = if (isCachedFallback) {
                "Last Known Emergency Location ($timeStr)"
            } else {
                "Emergency Location Update ($timeStr)"
            }
            "$prefix: Lat $latStr, Lng $lngStr $url (Accuracy: ~${acc}m)"
        }
    }
}
