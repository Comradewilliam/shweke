package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sos
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.service.EmergencyForegroundService
import com.example.ui.ContactFeedbackType
import com.example.ui.DharuraViewModel
import com.example.ui.i18n.DharuraStringsProvider
import com.example.ui.screens.DispatchStatusScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeSosScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.DharuraTheme
import kotlinx.coroutines.flow.MutableStateFlow

const val ROUTE_ONBOARDING = "onboarding"
const val ROUTE_HOME = "home"
const val ROUTE_HISTORY = "history"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_DISPATCH = "dispatch"

class MainActivity : ComponentActivity() {

    private val openDispatchSignal = MutableStateFlow(false)

    private val viewModel: DharuraViewModel by viewModels {
        val app = application as DharuraApplication
        DharuraViewModel.factory(
            repository = app.repository,
            dualSimHelper = app.dualSimHelper,
            dispatchCoordinator = app.dispatchCoordinator
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent?.getBooleanExtra(EXTRA_OPEN_DISPATCH, false) == true) {
            openDispatchSignal.value = true
        }

        setContent {
            DharuraTheme {
                val shouldOpenDispatch by openDispatchSignal.collectAsStateWithLifecycle()
                DharuraAppRoot(
                    viewModel = viewModel,
                    openDispatchRequested = shouldOpenDispatch,
                    onConsumeOpenDispatch = { openDispatchSignal.value = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_DISPATCH, false)) {
            openDispatchSignal.value = true
        }
    }

    companion object {
        const val EXTRA_OPEN_DISPATCH = "extra_open_dispatch"
    }
}

private data class NavDestinationItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

@Composable
fun DharuraAppRoot(
    viewModel: DharuraViewModel,
    openDispatchRequested: Boolean,
    onConsumeOpenDispatch: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val config by viewModel.config.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val activeSims by viewModel.activeSims.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val armingState by viewModel.armingState.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()

    val strings = remember(config.language) {
        DharuraStringsProvider.forLanguage(config.language)
    }

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val startDestination = remember {
        if (config.onboardingCompleted || contacts.isNotEmpty()) ROUTE_HOME else ROUTE_ONBOARDING
    }

    // Refresh Dual SIM & GPS status whenever the user returns from system settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Navigate directly to Live Dispatch Status when launched from Widget or Notification
    LaunchedEffect(openDispatchRequested) {
        if (openDispatchRequested) {
            navController.navigate(ROUTE_DISPATCH) {
                launchSingleTop = true
            }
            onConsumeOpenDispatch()
        }
    }

    // Surface localized feedback snackbars
    LaunchedEffect(feedback) {
        val event = feedback ?: return@LaunchedEffect
        val text = when (event.type) {
            ContactFeedbackType.ADDED -> strings.contactAddedMsg
            ContactFeedbackType.MAX_LIMIT -> strings.errMaxContacts
            ContactFeedbackType.INVALID_PHONE -> strings.errInvalidPhone
            ContactFeedbackType.DUPLICATE_PHONE -> strings.errDuplicatePhone
            ContactFeedbackType.NO_CONTACTS_FOR_SOS -> strings.errAddContactFirst
        }
        snackbarHostState.showSnackbar(text)
        viewModel.clearFeedback()
    }

    val navItems = remember(strings) {
        listOf(
            NavDestinationItem(ROUTE_HOME, strings.navSos, Icons.Filled.Sos, Icons.Outlined.Sos, "nav_sos"),
            NavDestinationItem(ROUTE_HISTORY, strings.navHistory, Icons.Filled.History, Icons.Outlined.History, "nav_history"),
            NavDestinationItem(ROUTE_SETTINGS, strings.navSettings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    val showChrome = currentRoute in setOf(ROUTE_HOME, ROUTE_HISTORY, ROUTE_SETTINGS)

    val triggerDispatch: (Boolean) -> Unit = { isDryRun ->
        EmergencyForegroundService.startEmergency(context, isDryRun = isDryRun)
        navController.navigate(ROUTE_DISPATCH) {
            launchSingleTop = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (showChrome && useNavRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    navItems.forEach { item ->
                        val selected = currentRoute == item.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label
                                )
                            },
                            label = { Text(item.label) },
                            modifier = Modifier.testTag(item.tag),
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (showChrome && !useNavRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            navItems.forEach { item ->
                                val selected = currentRoute == item.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(item.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label) },
                                    modifier = Modifier.testTag(item.tag),
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primary,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable(ROUTE_ONBOARDING) {
                        OnboardingScreen(
                            config = config,
                            contacts = contacts,
                            activeSims = activeSims,
                            permissions = permissions,
                            strings = strings,
                            onLanguageSelected = viewModel::setLanguage,
                            onRefreshPermissions = viewModel::refreshSystemState,
                            onAddContact = viewModel::addContact,
                            onRemoveContact = viewModel::removeContact,
                            onMessageChanged = viewModel::updateEmergencyMessage,
                            onResetDefaultMessage = viewModel::resetDefaultMessage,
                            onSelectSim = viewModel::selectPrimarySim,
                            onToggleAutoFallback = viewModel::setAutoFallbackSim,
                            onFinishOnboarding = {
                                viewModel.completeOnboarding()
                                navController.navigate(ROUTE_HOME) {
                                    popUpTo(ROUTE_ONBOARDING) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable(ROUTE_HOME) {
                        HomeSosScreen(
                            config = config,
                            contacts = contacts,
                            activeSims = activeSims,
                            permissions = permissions,
                            armingState = armingState,
                            activeSession = activeSession,
                            strings = strings,
                            onLanguageSelected = viewModel::setLanguage,
                            onLiveSosTap = {
                                viewModel.handleSosTap(isDryRun = false, onConfirmed = triggerDispatch)
                            },
                            onDryRunTap = {
                                viewModel.handleSosTap(isDryRun = true, onConfirmed = triggerDispatch)
                            },
                            onOpenSettings = {
                                navController.navigate(ROUTE_SETTINGS) {
                                    launchSingleTop = true
                                }
                            },
                            onOpenActiveDispatch = {
                                navController.navigate(ROUTE_DISPATCH) {
                                    launchSingleTop = true
                                }
                            },
                            modifier = Modifier.padding(innerPadding)
                        )
                    }

                    composable(ROUTE_HISTORY) {
                        HistoryScreen(
                            history = history,
                            strings = strings,
                            onClearHistory = viewModel::clearHistory,
                            modifier = Modifier.padding(innerPadding)
                        )
                    }

                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(
                            config = config,
                            contacts = contacts,
                            activeSims = activeSims,
                            permissions = permissions,
                            strings = strings,
                            onLanguageSelected = viewModel::setLanguage,
                            onAddContact = viewModel::addContact,
                            onRemoveContact = viewModel::removeContact,
                            onMessageChanged = viewModel::updateEmergencyMessage,
                            onResetDefaultMessage = viewModel::resetDefaultMessage,
                            onSelectSim = viewModel::selectPrimarySim,
                            onToggleAutoFallback = viewModel::setAutoFallbackSim,
                            onRefreshPermissions = viewModel::refreshSystemState,
                            onLaunchDryRunNow = {
                                if (contacts.isNotEmpty()) {
                                    triggerDispatch(true)
                                }
                            },
                            modifier = Modifier.padding(innerPadding)
                        )
                    }

                    composable(ROUTE_DISPATCH) {
                        DispatchStatusScreen(
                            session = activeSession,
                            activeSims = activeSims,
                            strings = strings,
                            onRetryFailed = { viewModel.retryFailedRecipients(switchSim = false) },
                            onSwitchSimRetry = { viewModel.retryFailedRecipients(switchSim = true) },
                            onRetryGps = { EmergencyForegroundService.retryGps(context) },
                            onCancelGps = { EmergencyForegroundService.cancelGps(context) },
                            onReturnHome = {
                                navController.navigate(ROUTE_HOME) {
                                    popUpTo(ROUTE_HOME) { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
