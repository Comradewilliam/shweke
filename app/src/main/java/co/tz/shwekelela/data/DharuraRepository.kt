package com.example.data

import com.example.data.local.AlertHistoryDao
import com.example.data.local.AlertHistoryEntity
import com.example.data.local.ConfigPrefs
import com.example.data.local.EmergencyContactDao
import com.example.data.local.EmergencyContactEntity
import com.example.domain.PhoneNumberNormalizer
import com.example.model.AlertHistoryItem
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.model.EmergencyContact
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import java.util.UUID

sealed interface AddContactResult {
    data class Success(val contact: EmergencyContact) : AddContactResult
    data object MaxLimitReached : AddContactResult
    data object InvalidNumber : AddContactResult
    data object DuplicateNumber : AddContactResult
}

class DharuraRepository(
    private val contactDao: EmergencyContactDao,
    private val historyDao: AlertHistoryDao,
    private val configPrefs: ConfigPrefs,
    private val onWidgetSyncRequired: () -> Unit = {}
) {
    val configFlow: StateFlow<AppConfig> = configPrefs.configFlow

    val contactsFlow: Flow<List<EmergencyContact>> =
        contactDao.observeContacts().map { entities -> entities.map { it.toDomain() } }

    val historyFlow: Flow<List<AlertHistoryItem>> =
        historyDao.observeRecentHistory().map { entities -> entities.map { it.toDomain() } }

    fun getCurrentConfig(): AppConfig = configPrefs.readConfig()

    fun getContactsMirrorSync(): List<EmergencyContact> = configPrefs.readContactsMirror()

    suspend fun getContactsOnce(): List<EmergencyContact> {
        val list = contactDao.getContactsOnce().map { it.toDomain() }
        configPrefs.saveContactsMirror(list)
        return list
    }

    suspend fun addContact(nameRaw: String, phoneRaw: String): AddContactResult {
        val current = contactDao.getContactsOnce().map { it.toDomain() }
        if (current.size >= AppConfig.MAX_CONTACTS) {
            return AddContactResult.MaxLimitReached
        }
        val normalized = PhoneNumberNormalizer.normalize(phoneRaw)
        if (!PhoneNumberNormalizer.isValid(normalized)) {
            return AddContactResult.InvalidNumber
        }
        if (PhoneNumberNormalizer.isDuplicate(current, normalized)) {
            return AddContactResult.DuplicateNumber
        }
        val cleanName = nameRaw.trim().ifEmpty { normalized }
        val contact = EmergencyContact(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            phone = normalized,
            createdAtMillis = System.currentTimeMillis()
        )
        contactDao.insertContact(EmergencyContactEntity.fromDomain(contact))
        val updated = current + contact
        configPrefs.saveContactsMirror(updated)
        onWidgetSyncRequired()
        return AddContactResult.Success(contact)
    }

    suspend fun removeContact(id: String) {
        contactDao.deleteContactById(id)
        val updated = contactDao.getContactsOnce().map { it.toDomain() }
        configPrefs.saveContactsMirror(updated)
        onWidgetSyncRequired()
    }

    fun updateEmergencyMessage(message: String) {
        configPrefs.updateConfig { it.copy(emergencyMessage = message) }
    }

    fun updatePrimarySim(subscriptionId: Int) {
        configPrefs.updateConfig { it.copy(primarySimSubId = subscriptionId) }
    }

    fun updateAutoFallbackSim(enabled: Boolean) {
        configPrefs.updateConfig { it.copy(autoFallbackSim = enabled) }
    }

    fun updateLanguage(language: AppLanguage) {
        configPrefs.updateConfig { current ->
            val shouldSwapDefaultMsg =
                current.emergencyMessage.trim() == AppConfig.DEFAULT_MESSAGE_EN ||
                    current.emergencyMessage.trim() == AppConfig.DEFAULT_MESSAGE_SW
            current.copy(
                language = language,
                emergencyMessage = if (shouldSwapDefaultMsg) {
                    AppConfig.defaultMessageFor(language)
                } else {
                    current.emergencyMessage
                }
            )
        }
        onWidgetSyncRequired()
    }

    fun markOnboardingCompleted() {
        configPrefs.updateConfig { it.copy(onboardingCompleted = true) }
        onWidgetSyncRequired()
    }

    suspend fun createHistoryRecord(
        timestampMillis: Long,
        isDryRun: Boolean,
        simLabel: String,
        totalRecipients: Int,
        summaryNote: String
    ): Long {
        val id = historyDao.insertHistory(
            AlertHistoryEntity(
                timestampMillis = timestampMillis,
                isDryRun = isDryRun,
                simLabel = simLabel,
                totalRecipients = totalRecipients,
                phase1SentCount = 0,
                phase2SentCount = 0,
                latitude = null,
                longitude = null,
                accuracyMeters = null,
                summaryNote = summaryNote
            )
        )
        historyDao.pruneToLastTwenty()
        return id
    }

    suspend fun updateHistoryRecord(
        recordId: Long,
        phase1SentCount: Int,
        phase2SentCount: Int,
        latitude: Double?,
        longitude: Double?,
        accuracyMeters: Float?,
        summaryNote: String
    ) {
        val existing = historyDao.getById(recordId) ?: return
        historyDao.updateHistory(
            existing.copy(
                phase1SentCount = phase1SentCount,
                phase2SentCount = phase2SentCount,
                latitude = latitude ?: existing.latitude,
                longitude = longitude ?: existing.longitude,
                accuracyMeters = accuracyMeters ?: existing.accuracyMeters,
                summaryNote = summaryNote
            )
        )
    }

    suspend fun clearHistory() {
        historyDao.clearAll()
    }
}
