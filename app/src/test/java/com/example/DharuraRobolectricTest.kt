package com.example

import android.app.Activity
import android.content.Context
import android.telephony.SmsManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AddContactResult
import com.example.data.DharuraRepository
import com.example.data.local.ConfigPrefs
import com.example.data.local.DharuraDatabase
import com.example.dispatch.DispatchCoordinator
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.model.GpsAcquisitionStatus
import com.example.model.SimCardInfo
import com.example.model.SmsDeliveryStatus
import com.example.model.SmsFailureReason
import com.example.sms.EmergencySmsGateway
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DharuraRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: DharuraDatabase
    private lateinit var prefs: ConfigPrefs
    private lateinit var repository: DharuraRepository

    private data class RecordedSms(
        val sessionId: String,
        val phase: Int,
        val phone: String,
        val message: String,
        val subId: Int
    )

    private class FakeSmsGateway : EmergencySmsGateway {
        val sentCalls = mutableListOf<RecordedSms>()

        override fun sendSms(
            sessionId: String,
            phase: Int,
            phoneNumber: String,
            message: String,
            subscriptionId: Int,
            onImmediateFailure: (errorCode: Int, reason: SmsFailureReason) -> Unit
        ) {
            sentCalls.add(RecordedSms(sessionId, phase, phoneNumber, message, subscriptionId))
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("dharura_config_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, DharuraDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        prefs = ConfigPrefs(context)
        repository = DharuraRepository(
            contactDao = db.contactDao(),
            historyDao = db.alertHistoryDao(),
            configPrefs = prefs
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app name resource matches DHARURA`() {
        assertEquals("DHARURA", context.getString(R.string.app_name))
    }

    @Test
    fun `repository enforces 5-contact cap, blocks duplicates, and mirrors contacts for widget`() = runTest {
        for (i in 1..5) {
            val res = repository.addContact("Contact $i", "+25571200000$i")
            assertTrue(res is AddContactResult.Success)
        }

        // Duplicate rejected
        val dup = repository.addContact("William", "+255 712-000-001")
        assertTrue(dup is AddContactResult.MaxLimitReached)

        // Remove 1, then verify duplicate detection works under limit
        val saved = repository.getContactsOnce()
        assertEquals(5, saved.size)
        assertEquals(5, repository.getContactsMirrorSync().size)

        repository.removeContact(saved.last().id)
        val duplicateUnderLimit = repository.addContact("Dup", "+255 712 000 001")
        assertTrue(duplicateUnderLimit is AddContactResult.DuplicateNumber)
    }

    @Test
    fun `alert history retains only the last 20 records`() = runTest {
        for (i in 1..25) {
            repository.createHistoryRecord(
                timestampMillis = 1_000L * i,
                isDryRun = i % 2 == 0,
                simLabel = "SIM 1",
                totalRecipients = 2,
                summaryNote = "Event $i"
            )
        }
        val stored = repository.historyFlow.first()
        assertEquals(20, stored.size)
        assertEquals("Event 25", stored.first().summaryNote)
        assertEquals("Event 6", stored.last().summaryNote)
    }

    @Test
    fun `two-phase dispatch sends Phase 1 immediately, auto-fallbacks SIM on error, and sends Phase 2 on GPS lock`() = runTest {
        val gateway = FakeSmsGateway()
        val coordinator = DispatchCoordinator(
            repository = repository,
            smsGateway = gateway,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        repository.addContact("William", "+255712000001")
        repository.addContact("Dad", "+255712000002")
        repository.updatePrimarySim(10)
        repository.updateAutoFallbackSim(true)

        val sims = listOf(
            SimCardInfo(10, 0, "SIM 1", "Vodacom"),
            SimCardInfo(20, 1, "SIM 2", "Airtel")
        )
        val contacts = repository.getContactsOnce()
        val session = coordinator.startEmergency(
            contacts = contacts,
            config = repository.getCurrentConfig(),
            activeSims = sims,
            isDryRun = false
        )

        // Phase 1 fired immediately to both contacts on SIM 1 (subId 10)
        assertEquals(2, gateway.sentCalls.size)
        assertTrue(gateway.sentCalls.all { it.phase == 1 && it.subId == 10 })

        // First recipient succeeds
        coordinator.onCarrierSmsPartResult(session.sessionId, 1, "+255712000001", 0, 1, Activity.RESULT_OK)
        // Second recipient fails with NO_SERVICE -> triggers auto-fallback to SIM 2 (subId 20)
        coordinator.onCarrierSmsPartResult(session.sessionId, 1, "+255712000002", 0, 1, SmsManager.RESULT_ERROR_NO_SERVICE)

        assertEquals(3, gateway.sentCalls.size)
        assertEquals(20, gateway.sentCalls.last().subId)
        assertTrue(coordinator.activeSession.value!!.autoFallbackTriggered)

        // Retry on SIM 2 succeeds
        coordinator.onCarrierSmsPartResult(session.sessionId, 1, "+255712000002", 0, 1, Activity.RESULT_OK)
        assertEquals(2, coordinator.activeSession.value!!.phase1SentCount)

        // Satellite GPS locks -> triggers Phase 2 location SMS to both recipients
        coordinator.onGpsLocked(
            sessionId = session.sessionId,
            latitude = -6.7924,
            longitude = 39.2083,
            accuracyMeters = 11.5f,
            timestampMillis = System.currentTimeMillis(),
            isCachedFallback = false
        )

        val phase2Calls = gateway.sentCalls.filter { it.phase == 2 }
        assertEquals(2, phase2Calls.size)
        assertTrue(phase2Calls.first().message.contains("https://maps.google.com/?q=-6.792400,39.208300"))
        assertTrue(coordinator.activeSession.value!!.gpsStatus is GpsAcquisitionStatus.Locked)
        testScheduler.advanceUntilIdle()
    }

    @Test
    fun `dry-run mode never invokes real carrier SMS gateway`() = runTest {
        val gateway = FakeSmsGateway()
        val coordinator = DispatchCoordinator(
            repository = repository,
            smsGateway = gateway,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        repository.addContact("William", "+255712000001")
        val contacts = repository.getContactsOnce()
        val session = coordinator.startEmergency(
            contacts = contacts,
            config = AppConfig(language = AppLanguage.SW),
            activeSims = emptyList(),
            isDryRun = true
        )

        testScheduler.advanceUntilIdle()

        assertNotNull(session)
        assertTrue(session.isDryRun)
        assertEquals(0, gateway.sentCalls.size)
        assertEquals(
            SmsDeliveryStatus.Sent,
            coordinator.activeSession.value!!.recipients.first().phase1Status
        )
    }
}
