package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.DharuraRepository
import com.example.data.local.ConfigPrefs
import com.example.data.local.DharuraDatabase
import com.example.dispatch.DispatchCoordinator
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.model.EmergencyContact
import com.example.model.PermissionStatusSnapshot
import com.example.model.SmsFailureReason
import com.example.sms.DualSimHelper
import com.example.sms.EmergencySmsGateway
import com.example.ui.DharuraViewModel
import com.example.ui.SosArmingState
import com.example.ui.i18n.DharuraStringsProvider
import com.example.ui.screens.HomeSosScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.theme.DharuraTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DharuraUiCujTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: DharuraDatabase
    private lateinit var viewModel: DharuraViewModel

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("dharura_config_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, DharuraDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        val repo = DharuraRepository(db.contactDao(), db.alertHistoryDao(), ConfigPrefs(context))
        val noopGateway = object : EmergencySmsGateway {
            override fun sendSms(
                sessionId: String,
                phase: Int,
                phoneNumber: String,
                message: String,
                subscriptionId: Int,
                onImmediateFailure: (Int, SmsFailureReason) -> Unit
            ) = Unit
        }
        viewModel = DharuraViewModel(
            repository = repo,
            dualSimHelper = DualSimHelper(context),
            dispatchCoordinator = DispatchCoordinator(repo, noopGateway)
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `onboarding switches to Swahili and adds manual contact`() {
        var selectedLanguage = AppLanguage.EN
        val addedContacts = mutableListOf<Pair<String, String>>()

        composeTestRule.setContent {
            DharuraTheme {
                OnboardingScreen(
                    config = AppConfig(language = selectedLanguage),
                    contacts = emptyList(),
                    activeSims = emptyList(),
                    permissions = PermissionStatusSnapshot(),
                    strings = DharuraStringsProvider.forLanguage(selectedLanguage),
                    onLanguageSelected = { selectedLanguage = it },
                    onRefreshPermissions = {},
                    onAddContact = { n, p -> addedContacts.add(n to p) },
                    onRemoveContact = {},
                    onMessageChanged = {},
                    onResetDefaultMessage = {},
                    onSelectSim = {},
                    onToggleAutoFallback = {},
                    onFinishOnboarding = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lang_toggle_sw").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AppLanguage.SW, selectedLanguage)

        composeTestRule.onNodeWithTag("onboarding_next_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_manual_contact_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_contact_name_input").performTextInput("William")
        composeTestRule.onNodeWithTag("manual_contact_phone_input").performTextInput("+255712000001")
        composeTestRule.onNodeWithTag("save_manual_contact_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, addedContacts.size)
        assertEquals("William" to "+255712000001", addedContacts.first())
    }

    @Test
    fun `home SOS beacon requires deliberate double tap to confirm`() {
        var tapCount = 0
        var confirmed = false

        composeTestRule.setContent {
            DharuraTheme {
                val state = if (tapCount == 1) {
                    SosArmingState.Armed(remainingMillis = 2500L, totalMillis = 3000L, isDryRun = false)
                } else {
                    SosArmingState.Idle
                }
                HomeSosScreen(
                    config = AppConfig(language = AppLanguage.EN),
                    contacts = listOf(EmergencyContact("1", "William", "+255712000001")),
                    activeSims = emptyList(),
                    permissions = PermissionStatusSnapshot(gpsHardwareEnabled = true),
                    armingState = state,
                    activeSession = null,
                    strings = DharuraStringsProvider.forLanguage(AppLanguage.EN),
                    onLanguageSelected = {},
                    onLiveSosTap = {
                        tapCount += 1
                        if (tapCount == 2) confirmed = true
                    },
                    onDryRunTap = {},
                    onOpenSettings = {},
                    onOpenActiveDispatch = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("EMERGENCY SOS").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sos_beacon_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, tapCount)
        assertTrue(!confirmed)

        composeTestRule.onNodeWithTag("sos_beacon_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(confirmed)
    }
}
