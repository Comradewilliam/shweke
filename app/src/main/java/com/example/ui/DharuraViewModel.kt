package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AddContactResult
import com.example.data.DharuraRepository
import com.example.dispatch.DispatchCoordinator
import com.example.model.AlertHistoryItem
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.model.DispatchSession
import com.example.model.EmergencyContact
import com.example.model.PermissionStatusSnapshot
import com.example.model.SimCardInfo
import com.example.sms.DualSimHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SosArmingState {
    data object Idle : SosArmingState
    data class Armed(
        val remainingMillis: Long,
        val totalMillis: Long,
        val isDryRun: Boolean
    ) : SosArmingState
}

enum class ContactFeedbackType {
    ADDED,
    MAX_LIMIT,
    INVALID_PHONE,
    DUPLICATE_PHONE,
    NO_CONTACTS_FOR_SOS
}

data class ContactFeedbackEvent(
    val id: Long = System.nanoTime(),
    val type: ContactFeedbackType
)

class DharuraViewModel(
    private val repository: DharuraRepository,
    private val dualSimHelper: DualSimHelper,
    private val dispatchCoordinator: DispatchCoordinator
) : ViewModel() {

    val config: StateFlow<AppConfig> = repository.configFlow

    val contacts: StateFlow<List<EmergencyContact>> = repository.contactsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = repository.getContactsMirrorSync()
        )

    val history: StateFlow<List<AlertHistoryItem>> = repository.historyFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val activeSession: StateFlow<DispatchSession?> = dispatchCoordinator.activeSession

    private val _activeSims = MutableStateFlow<List<SimCardInfo>>(emptyList())
    val activeSims: StateFlow<List<SimCardInfo>> = _activeSims.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionStatusSnapshot())
    val permissions: StateFlow<PermissionStatusSnapshot> = _permissions.asStateFlow()

    private val _armingState = MutableStateFlow<SosArmingState>(SosArmingState.Idle)
    val armingState: StateFlow<SosArmingState> = _armingState.asStateFlow()

    private val _feedback = MutableStateFlow<ContactFeedbackEvent?>(null)
    val feedback: StateFlow<ContactFeedbackEvent?> = _feedback.asStateFlow()

    private var armCountdownJob: Job? = null

    init {
        refreshSystemState()
    }

    fun refreshSystemState() {
        _permissions.value = dualSimHelper.checkPermissionsAndHardware()
        val sims = dualSimHelper.getActiveSims()
        _activeSims.value = sims
        val currentConfig = repository.getCurrentConfig()
        if (currentConfig.primarySimSubId <= 0 && sims.isNotEmpty()) {
            repository.updatePrimarySim(sims.first().subscriptionId)
        }
    }

    /**
     * Implements the 3-second Double-Tap Safeguard.
     * Tap 1 arms the button with a live countdown; Tap 2 confirms and invokes [onConfirmed].
     */
    fun handleSosTap(isDryRun: Boolean, onConfirmed: (Boolean) -> Unit) {
        if (contacts.value.isEmpty()) {
            _feedback.value = ContactFeedbackEvent(type = ContactFeedbackType.NO_CONTACTS_FOR_SOS)
            return
        }

        val current = _armingState.value
        if (current is SosArmingState.Armed && current.isDryRun == isDryRun) {
            cancelArming()
            onConfirmed(isDryRun)
        } else {
            startArmingCountdown(isDryRun)
        }
    }

    private fun startArmingCountdown(isDryRun: Boolean) {
        armCountdownJob?.cancel()
        val totalMs = ARM_WINDOW_MS
        val stepMs = 50L
        _armingState.value = SosArmingState.Armed(totalMs, totalMs, isDryRun)
        armCountdownJob = viewModelScope.launch {
            var remaining = totalMs
            while (remaining > 0L) {
                delay(stepMs)
                remaining = (remaining - stepMs).coerceAtLeast(0L)
                if (remaining > 0L) {
                    _armingState.value = SosArmingState.Armed(remaining, totalMs, isDryRun)
                }
            }
            _armingState.value = SosArmingState.Idle
        }
    }

    fun cancelArming() {
        armCountdownJob?.cancel()
        armCountdownJob = null
        _armingState.value = SosArmingState.Idle
    }

    fun addContact(name: String, phone: String) {
        viewModelScope.launch {
            val result = repository.addContact(name, phone)
            val feedbackType = when (result) {
                is AddContactResult.Success -> ContactFeedbackType.ADDED
                AddContactResult.MaxLimitReached -> ContactFeedbackType.MAX_LIMIT
                AddContactResult.InvalidNumber -> ContactFeedbackType.INVALID_PHONE
                AddContactResult.DuplicateNumber -> ContactFeedbackType.DUPLICATE_PHONE
            }
            _feedback.value = ContactFeedbackEvent(type = feedbackType)
        }
    }

    fun removeContact(id: String) {
        viewModelScope.launch {
            repository.removeContact(id)
        }
    }

    fun updateEmergencyMessage(message: String) {
        repository.updateEmergencyMessage(message)
    }

    fun resetDefaultMessage() {
        val lang = config.value.language
        repository.updateEmergencyMessage(AppConfig.defaultMessageFor(lang))
    }

    fun selectPrimarySim(subscriptionId: Int) {
        repository.updatePrimarySim(subscriptionId)
    }

    fun setAutoFallbackSim(enabled: Boolean) {
        repository.updateAutoFallbackSim(enabled)
    }

    fun setLanguage(language: AppLanguage) {
        repository.updateLanguage(language)
    }

    fun completeOnboarding() {
        repository.markOnboardingCompleted()
    }

    fun retryFailedRecipients(switchSim: Boolean) {
        refreshSystemState()
        dispatchCoordinator.retryFailed(
            useAlternateSim = switchSim,
            activeSims = _activeSims.value
        )
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun dismissActiveSession() {
        dispatchCoordinator.clearSession()
    }

    companion object {
        const val ARM_WINDOW_MS = 3_000L

        fun factory(
            repository: DharuraRepository,
            dualSimHelper: DualSimHelper,
            dispatchCoordinator: DispatchCoordinator
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DharuraViewModel(repository, dualSimHelper, dispatchCoordinator) as T
            }
        }
    }
}
