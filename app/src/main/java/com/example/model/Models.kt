package com.example.model

enum class AppLanguage(val code: String) {
    EN("en"),
    SW("sw");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN
    }
}

data class EmergencyContact(
    val id: String,
    val name: String,
    val phone: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class AppConfig(
    val emergencyMessage: String = DEFAULT_MESSAGE_EN,
    val primarySimSubId: Int = -1,
    val autoFallbackSim: Boolean = true,
    val gpsTimeoutSeconds: Int = 90,
    val language: AppLanguage = AppLanguage.EN,
    val onboardingCompleted: Boolean = false
) {
    companion object {
        const val MAX_CONTACTS = 5
        const val DEFAULT_MESSAGE_EN =
            "Hey, I am in this location and I have an emergency. Please call or come help me."
        const val DEFAULT_MESSAGE_SW =
            "Habari, nipo mahali hapa na nina dharura. Tafadhali nipigie au uje kunisaidia."

        fun defaultMessageFor(language: AppLanguage): String =
            if (language == AppLanguage.SW) DEFAULT_MESSAGE_SW else DEFAULT_MESSAGE_EN
    }
}

data class SimCardInfo(
    val subscriptionId: Int,
    val slotIndex: Int,
    val displayName: String,
    val carrierName: String
) {
    fun formattedLabel(): String {
        val slotLabel = "SIM ${slotIndex + 1}"
        val carrier = carrierName.ifBlank { displayName }.trim()
        return if (carrier.isNotEmpty() && !carrier.equals(slotLabel, ignoreCase = true)) {
            "$slotLabel • $carrier"
        } else {
            slotLabel
        }
    }
}

enum class SmsFailureReason {
    NO_SERVICE,
    RADIO_OFF,
    CARRIER_OR_BALANCE,
    PERMISSION_DENIED,
    UNKNOWN
}

sealed interface SmsDeliveryStatus {
    data object Pending : SmsDeliveryStatus
    data object Sending : SmsDeliveryStatus
    data object Sent : SmsDeliveryStatus
    data class Failed(
        val errorCode: Int,
        val reason: SmsFailureReason
    ) : SmsDeliveryStatus
}

sealed interface GpsAcquisitionStatus {
    data object Idle : GpsAcquisitionStatus
    data class Searching(
        val elapsedSeconds: Int,
        val timeoutSeconds: Int
    ) : GpsAcquisitionStatus

    data class Locked(
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Float,
        val timestampFormatted: String,
        val isCachedFallback: Boolean = false
    ) : GpsAcquisitionStatus

    data object TimedOut : GpsAcquisitionStatus
    data object Disabled : GpsAcquisitionStatus
    data object Cancelled : GpsAcquisitionStatus
}

data class RecipientDispatchState(
    val contact: EmergencyContact,
    val phase1Status: SmsDeliveryStatus = SmsDeliveryStatus.Pending,
    val phase2Status: SmsDeliveryStatus = SmsDeliveryStatus.Pending
)

data class DispatchSession(
    val sessionId: String,
    val isDryRun: Boolean,
    val startedAtMillis: Long,
    val activeSubId: Int,
    val activeSimLabel: String,
    val phase1Message: String,
    val phase2Message: String? = null,
    val gpsStatus: GpsAcquisitionStatus = GpsAcquisitionStatus.Idle,
    val recipients: List<RecipientDispatchState> = emptyList(),
    val autoFallbackTriggered: Boolean = false,
    val historyRecordId: Long? = null
) {
    val hasAnyFailedPhase1: Boolean
        get() = recipients.any { it.phase1Status is SmsDeliveryStatus.Failed }

    val hasAnyFailedPhase2: Boolean
        get() = recipients.any { it.phase2Status is SmsDeliveryStatus.Failed }

    val hasAnyFailures: Boolean
        get() = hasAnyFailedPhase1 || hasAnyFailedPhase2

    val phase1SentCount: Int
        get() = recipients.count { it.phase1Status is SmsDeliveryStatus.Sent }

    val phase2SentCount: Int
        get() = recipients.count { it.phase2Status is SmsDeliveryStatus.Sent }
}

data class AlertHistoryItem(
    val id: Long,
    val timestampMillis: Long,
    val isDryRun: Boolean,
    val simLabel: String,
    val totalRecipients: Int,
    val phase1SentCount: Int,
    val phase2SentCount: Int,
    val latitude: Double?,
    val longitude: Double?,
    val accuracyMeters: Float?,
    val summaryNote: String
) {
    val mapsUrl: String?
        get() = if (latitude != null && longitude != null) {
            "https://maps.google.com/?q=${"%.6f".format(java.util.Locale.US, latitude)},${"%.6f".format(java.util.Locale.US, longitude)}"
        } else {
            null
        }
}

data class PermissionStatusSnapshot(
    val smsGranted: Boolean = false,
    val locationGranted: Boolean = false,
    val phoneStateGranted: Boolean = false,
    val notificationsGranted: Boolean = true,
    val gpsHardwareEnabled: Boolean = true
) {
    val corePermissionsGranted: Boolean
        get() = smsGranted && locationGranted && phoneStateGranted
}
