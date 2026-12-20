package com.example.sms

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.example.model.PermissionStatusSnapshot
import com.example.model.SimCardInfo

class DualSimHelper(private val context: Context) {

    @SuppressLint("MissingPermission")
    fun getActiveSims(): List<SimCardInfo> {
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) return emptyList()

        return runCatching {
            val manager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE)
                as? SubscriptionManager ?: return emptyList()
            val list = manager.activeSubscriptionInfoList ?: return emptyList()
            list.sortedBy { it.simSlotIndex }.map { info ->
                SimCardInfo(
                    subscriptionId = info.subscriptionId,
                    slotIndex = info.simSlotIndex,
                    displayName = info.displayName?.toString().orEmpty(),
                    carrierName = info.carrierName?.toString().orEmpty()
                )
            }
        }.getOrDefault(emptyList())
    }

    fun resolvePrimarySim(activeSims: List<SimCardInfo>, preferredSubId: Int): SimCardInfo? {
        if (activeSims.isEmpty()) return null
        return activeSims.firstOrNull { it.subscriptionId == preferredSubId } ?: activeSims.first()
    }

    fun resolveAlternateSim(activeSims: List<SimCardInfo>, currentSubId: Int): SimCardInfo? {
        if (activeSims.size < 2) return null
        return activeSims.firstOrNull { it.subscriptionId != currentSubId }
    }

    fun checkPermissionsAndHardware(): PermissionStatusSnapshot {
        val sms = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED

        val fineLoc = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val phoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val gpsEnabled = runCatching {
            locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
        }.getOrDefault(false)

        return PermissionStatusSnapshot(
            smsGranted = sms,
            locationGranted = fineLoc,
            phoneStateGranted = phoneState,
            notificationsGranted = notifications,
            gpsHardwareEnabled = gpsEnabled
        )
    }
}
