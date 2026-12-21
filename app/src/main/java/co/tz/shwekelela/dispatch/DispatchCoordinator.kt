package com.example.dispatch

import android.app.Activity
import com.example.data.DharuraRepository
import com.example.domain.MessageFormatter
import com.example.model.AppConfig
import com.example.model.DispatchSession
import com.example.model.EmergencyContact
import com.example.model.GpsAcquisitionStatus
import com.example.model.RecipientDispatchState
import com.example.model.SimCardInfo
import com.example.model.SmsDeliveryStatus
import com.example.model.SmsFailureReason
import com.example.sms.EmergencySmsGateway
import com.example.sms.RealCarrierSmsDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class CachedCoordinate(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val timestampMillis: Long
)

class DispatchCoordinator(
    private val repository: DharuraRepository,
    private val smsGateway: EmergencySmsGateway,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val _activeSession = MutableStateFlow<DispatchSession?>(null)
    val activeSession: StateFlow<DispatchSession?> = _activeSession.asStateFlow()

    // Tracks multipart SMS completion: key = "$sessionId|$phase|$phone" -> set of succeeded part indices
    private val sentPartsTracker = ConcurrentHashMap<String, MutableSet<Int>>()

    // Prevents infinite auto-fallback loops for the same recipient+phase
    private val fallbackAttemptedKeys = ConcurrentHashMap.newKeySet<String>()

    private var cachedSimsForSession: List<SimCardInfo> = emptyList()

    fun startEmergency(
        contacts: List<EmergencyContact>,
        config: AppConfig,
        activeSims: List<SimCardInfo>,
        isDryRun: Boolean,
        recentCachedLocation: CachedCoordinate? = null
    ): DispatchSession {
        cachedSimsForSession = activeSims
        sentPartsTracker.clear()
        fallbackAttemptedKeys.clear()

        val selectedSim = activeSims.firstOrNull { it.subscriptionId == config.primarySimSubId }
            ?: activeSims.firstOrNull()
        val effectiveSubId = selectedSim?.subscriptionId ?: config.primarySimSubId
        val simLabel = selectedSim?.formattedLabel()
            ?: if (isDryRun) "SIM 1 (Dry-Run)" else "Default SIM"

        val now = System.currentTimeMillis()
        val isFreshCache = recentCachedLocation != null &&
            (now - recentCachedLocation.timestampMillis) <= TWO_MINUTES_MS

        val phase1Message = MessageFormatter.buildPhase1Sms(
            baseMessage = config.emergencyMessage,
            language = config.language,
            recentCachedLat = if (isFreshCache) recentCachedLocation?.latitude else null,
            recentCachedLng = if (isFreshCache) recentCachedLocation?.longitude else null,
            recentCachedAccuracy = if (isFreshCache) recentCachedLocation?.accuracyMeters else null
        )

        val sessionId = UUID.randomUUID().toString()
        val recipientStates = contacts.map { contact ->
            RecipientDispatchState(
                contact = contact,
                phase1Status = SmsDeliveryStatus.Sending,
                phase2Status = SmsDeliveryStatus.Pending
            )
        }

        val session = DispatchSession(
            sessionId = sessionId,
            isDryRun = isDryRun,
            startedAtMillis = now,
            activeSubId = effectiveSubId,
            activeSimLabel = simLabel,
            phase1Message = phase1Message,
            phase2Message = null,
            gpsStatus = GpsAcquisitionStatus.Searching(0, config.gpsTimeoutSeconds),
            recipients = recipientStates
        )
        _activeSession.value = session

        scope.launch {
            val historyId = repository.createHistoryRecord(
                timestampMillis = now,
                isDryRun = isDryRun,
                simLabel = simLabel,
                totalRecipients = contacts.size,
                summaryNote = if (isDryRun) "Dry-Run test started" else "Phase 1 emergency alert dispatched"
            )
            _activeSession.update { current ->
                if (current?.sessionId == sessionId) current.copy(historyRecordId = historyId) else current
            }
        }

        // Phase 1: Zero-delay immediate dispatch to every recipient
        contacts.forEachIndexed { idx, contact ->
            dispatchSingleSms(
                sessionId = sessionId,
                phase = 1,
                phone = contact.phone,
                message = phase1Message,
                subscriptionId = effectiveSubId,
                isDryRun = isDryRun,
                dryRunDelayMs = 350L + (idx * 220L)
            )
        }

        return session
    }

    fun onGpsSearching(sessionId: String, elapsedSec: Int, timeoutSec: Int) {
        _activeSession.update { current ->
            if (current?.sessionId != sessionId) return@update current
            current.copy(gpsStatus = GpsAcquisitionStatus.Searching(elapsedSec, timeoutSec))
        }
    }

    fun onGpsDisabled(sessionId: String) {
        _activeSession.update { current ->
            if (current?.sessionId != sessionId) return@update current
            current.copy(gpsStatus = GpsAcquisitionStatus.Disabled)
        }
        syncHistorySummary(sessionId, "Location hardware disabled")
    }

    fun onGpsCancelled(sessionId: String) {
        _activeSession.update { current ->
            if (current?.sessionId != sessionId) return@update current
            current.copy(gpsStatus = GpsAcquisitionStatus.Cancelled)
        }
        syncHistorySummary(sessionId, "GPS search cancelled")
    }

    fun onGpsTimedOut(sessionId: String) {
        _activeSession.update { current ->
            if (current?.sessionId != sessionId) return@update current
            current.copy(gpsStatus = GpsAcquisitionStatus.TimedOut)
        }
        syncHistorySummary(sessionId, "GPS unavailable indoors (timed out)")
    }

    fun onGpsLocked(
        sessionId: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float,
        timestampMillis: Long,
        isCachedFallback: Boolean
    ) {
        val session = _activeSession.value ?: return
        if (session.sessionId != sessionId) return

        val config = repository.getCurrentConfig()
        val phase2Text = MessageFormatter.buildPhase2LocationSms(
            lat = latitude,
            lng = longitude,
            accuracyMeters = accuracyMeters,
            timestampMillis = timestampMillis,
            language = config.language,
            isCachedFallback = isCachedFallback
        )
        val formattedTime = MessageFormatter.formatTime24h(timestampMillis)

        _activeSession.update { current ->
            if (current?.sessionId != sessionId) return@update current
            current.copy(
                phase2Message = phase2Text,
                gpsStatus = GpsAcquisitionStatus.Locked(
                    latitude = latitude,
                    longitude = longitude,
                    accuracyMeters = accuracyMeters,
                    timestampFormatted = formattedTime,
                    isCachedFallback = isCachedFallback
                ),
                recipients = current.recipients.map { it.copy(phase2Status = SmsDeliveryStatus.Sending) }
            )
        }

        val summary = if (isCachedFallback) {
            "Cached GPS sent ($formattedTime)"
        } else {
            "GPS locked (±${accuracyMeters.toInt()}m)"
        }
        syncHistorySummary(sessionId, summary, latitude, longitude, accuracyMeters)

        session.recipients.forEachIndexed { idx, rec ->
            dispatchSingleSms(
                sessionId = sessionId,
                phase = 2,
                phone = rec.contact.phone,
                message = phase2Text,
                subscriptionId = session.activeSubId,
                isDryRun = session.isDryRun,
                dryRunDelayMs = 400L + (idx * 200L)
            )
        }
    }

    fun onCarrierSmsPartResult(
        sessionId: String,
        phase: Int,
        phone: String,
        partIndex: Int,
        totalParts: Int,
        resultCode: Int
    ) {
        val failureReason = RealCarrierSmsDispatcher.mapCarrierResultToFailure(resultCode)
        val partKey = "$sessionId|$phase|$phone"

        if (failureReason != null) {
            sentPartsTracker.remove(partKey)
            handleRecipientFailure(
                sessionId = sessionId,
                phase = phase,
                phone = phone,
                errorCode = resultCode,
                reason = failureReason
            )
            return
        }

        val completedParts = sentPartsTracker.computeIfAbsent(partKey) {
            ConcurrentHashMap.newKeySet()
        }
        completedParts.add(partIndex)

        if (completedParts.size >= totalParts.coerceAtLeast(1)) {
            sentPartsTracker.remove(partKey)
            updateRecipientStatus(sessionId, phase, phone, SmsDeliveryStatus.Sent)
        }
    }

    fun retryFailed(useAlternateSim: Boolean, activeSims: List<SimCardInfo>) {
        val session = _activeSession.value ?: return
        cachedSimsForSession = activeSims

        val targetSim = if (useAlternateSim) {
            activeSims.firstOrNull { it.subscriptionId != session.activeSubId }
                ?: activeSims.firstOrNull()
        } else {
            activeSims.firstOrNull { it.subscriptionId == session.activeSubId }
                ?: activeSims.firstOrNull()
        }

        val targetSubId = targetSim?.subscriptionId ?: session.activeSubId
        val targetSimLabel = targetSim?.formattedLabel()
            ?: if (useAlternateSim) "SIM 2" else session.activeSimLabel

        val failedPhase1 = session.recipients.filter { it.phase1Status is SmsDeliveryStatus.Failed }
        val failedPhase2 = session.recipients.filter {
            it.phase2Status is SmsDeliveryStatus.Failed && session.phase2Message != null
        }

        _activeSession.update { current ->
            if (current?.sessionId != session.sessionId) return@update current
            current.copy(
                activeSubId = targetSubId,
                activeSimLabel = targetSimLabel,
                recipients = current.recipients.map { rec ->
                    rec.copy(
                        phase1Status = if (rec.phase1Status is SmsDeliveryStatus.Failed) {
                            SmsDeliveryStatus.Sending
                        } else {
                            rec.phase1Status
                        },
                        phase2Status = if (rec.phase2Status is SmsDeliveryStatus.Failed && current.phase2Message != null) {
                            SmsDeliveryStatus.Sending
                        } else {
                            rec.phase2Status
                        }
                    )
                }
            )
        }

        failedPhase1.forEachIndexed { idx, rec ->
            dispatchSingleSms(
                sessionId = session.sessionId,
                phase = 1,
                phone = rec.contact.phone,
                message = session.phase1Message,
                subscriptionId = targetSubId,
                isDryRun = session.isDryRun,
                dryRunDelayMs = 350L + (idx * 180L)
            )
        }

        val p2Msg = session.phase2Message
        if (p2Msg != null) {
            failedPhase2.forEachIndexed { idx, rec ->
                dispatchSingleSms(
                    sessionId = session.sessionId,
                    phase = 2,
                    phone = rec.contact.phone,
                    message = p2Msg,
                    subscriptionId = targetSubId,
                    isDryRun = session.isDryRun,
                    dryRunDelayMs = 350L + (idx * 180L)
                )
            }
        }
    }

    fun clearSession() {
        _activeSession.value = null
    }

    private fun dispatchSingleSms(
        sessionId: String,
        phase: Int,
        phone: String,
        message: String,
        subscriptionId: Int,
        isDryRun: Boolean,
        dryRunDelayMs: Long
    ) {
        if (isDryRun) {
            scope.launch {
                delay(dryRunDelayMs)
                onCarrierSmsPartResult(
                    sessionId = sessionId,
                    phase = phase,
                    phone = phone,
                    partIndex = 0,
                    totalParts = 1,
                    resultCode = Activity.RESULT_OK
                )
            }
            return
        }

        smsGateway.sendSms(
            sessionId = sessionId,
            phase = phase,
            phoneNumber = phone,
            message = message,
            subscriptionId = subscriptionId,
            onImmediateFailure = { code, reason ->
                handleRecipientFailure(
                    sessionId = sessionId,
                    phase = phase,
                    phone = phone,
                    errorCode = code,
                    reason = reason
                )
            }
        )
    }

    private fun handleRecipientFailure(
        sessionId: String,
        phase: Int,
        phone: String,
        errorCode: Int,
        reason: SmsFailureReason
    ) {
        val session = _activeSession.value ?: return
        if (session.sessionId != sessionId) return

        val config = repository.getCurrentConfig()
        val fallbackKey = "$sessionId|$phase|$phone"
        val alternateSim = cachedSimsForSession.firstOrNull { it.subscriptionId != session.activeSubId }

        // Automatic secondary SIM fallback if enabled and available
        if (!session.isDryRun &&
            config.autoFallbackSim &&
            reason != SmsFailureReason.PERMISSION_DENIED &&
            alternateSim != null &&
            fallbackAttemptedKeys.add(fallbackKey)
        ) {
            val text = if (phase == 1) session.phase1Message else session.phase2Message
            if (text != null) {
                _activeSession.update { current ->
                    if (current?.sessionId != sessionId) return@update current
                    current.copy(
                        autoFallbackTriggered = true,
                        activeSubId = alternateSim.subscriptionId,
                        activeSimLabel = alternateSim.formattedLabel()
                    )
                }
                dispatchSingleSms(
                    sessionId = sessionId,
                    phase = phase,
                    phone = phone,
                    message = text,
                    subscriptionId = alternateSim.subscriptionId,
                    isDryRun = false,
                    dryRunDelayMs = 0L
                )
                return
            }
        }

        updateRecipientStatus(
            sessionId = sessionId,
            phase = phase,
            phone = phone,
            status = SmsDeliveryStatus.Failed(errorCode = errorCode, reason = reason)
        )
    }

    private fun updateRecipientStatus(
        sessionId: String,
        phase: Int,
        phone: String,
        status: SmsDeliveryStatus
    ) {
        _activeSession.update { current ->
            if (current?.sessionId != sessionId) return@update current
            val updatedRecipients = current.recipients.map { rec ->
                if (rec.contact.phone == phone) {
                    if (phase == 1) rec.copy(phase1Status = status)
                    else rec.copy(phase2Status = status)
                } else {
                    rec
                }
            }
            current.copy(recipients = updatedRecipients)
        }
        syncHistoryCounts(sessionId)
    }

    private fun syncHistoryCounts(sessionId: String) {
        val session = _activeSession.value ?: return
        if (session.sessionId != sessionId) return
        val recordId = session.historyRecordId ?: return
        val gps = session.gpsStatus as? GpsAcquisitionStatus.Locked

        scope.launch {
            val note = when {
                session.isDryRun -> "Dry-Run verified (${session.phase1SentCount}/${session.recipients.size})"
                gps != null -> "Delivered • GPS ±${gps.accuracyMeters.toInt()}m"
                session.hasAnyFailures -> "Partial delivery (${session.phase1SentCount}/${session.recipients.size})"
                else -> "Phase 1 sent (${session.phase1SentCount}/${session.recipients.size})"
            }
            repository.updateHistoryRecord(
                recordId = recordId,
                phase1SentCount = session.phase1SentCount,
                phase2SentCount = session.phase2SentCount,
                latitude = gps?.latitude,
                longitude = gps?.longitude,
                accuracyMeters = gps?.accuracyMeters,
                summaryNote = note
            )
        }
    }

    private fun syncHistorySummary(
        sessionId: String,
        summaryNote: String,
        lat: Double? = null,
        lng: Double? = null,
        accuracy: Float? = null
    ) {
        val session = _activeSession.value ?: return
        if (session.sessionId != sessionId) return
        val recordId = session.historyRecordId ?: return
        scope.launch {
            repository.updateHistoryRecord(
                recordId = recordId,
                phase1SentCount = session.phase1SentCount,
                phase2SentCount = session.phase2SentCount,
                latitude = lat,
                longitude = lng,
                accuracyMeters = accuracy,
                summaryNote = summaryNote
            )
        }
    }

    companion object {
        private const val TWO_MINUTES_MS = 120_000L
    }
}
