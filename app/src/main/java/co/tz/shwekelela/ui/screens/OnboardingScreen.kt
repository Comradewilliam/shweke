package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.model.EmergencyContact
import com.example.model.PermissionStatusSnapshot
import com.example.model.SimCardInfo
import com.example.ui.i18n.DharuraStrings
import com.example.ui.theme.LocalDharuraColors

@Composable
fun OnboardingScreen(
    config: AppConfig,
    contacts: List<EmergencyContact>,
    activeSims: List<SimCardInfo>,
    permissions: PermissionStatusSnapshot,
    strings: DharuraStrings,
    onLanguageSelected: (AppLanguage) -> Unit,
    onRefreshPermissions: () -> Unit,
    onAddContact: (String, String) -> Unit,
    onRemoveContact: (String) -> Unit,
    onMessageChanged: (String) -> Unit,
    onResetDefaultMessage: () -> Unit,
    onSelectSim: (Int) -> Unit,
    onToggleAutoFallback: (Boolean) -> Unit,
    onFinishOnboarding: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalDharuraColors.current
    var step by rememberSaveable { mutableIntStateOf(1) }
    var showManualDialog by remember { mutableStateOf(false) }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshPermissions()
    }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                extractContactFromPickerUri(context, uri)?.let { (name, phone) ->
                    onAddContact(name, phone)
                }
            }
        }
    }

    val requestAllPermissions = {
        val list = buildList {
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionsLauncher.launch(list)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ext.canvasRadial, ext.canvasDeep)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // Top bar: brand emblem + language switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.dharura_app_icon),
                        contentDescription = strings.appTitle,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = strings.appTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = strings.stepLabel(step, 4),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                LanguageTogglePill(
                    current = config.language,
                    onSelect = onLanguageSelected
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { step / 4f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(20.dp))

            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f),
                label = "onboarding_step"
            ) { currentStep ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (currentStep) {
                        1 -> OnboardingPermissionsStep(
                            permissions = permissions,
                            strings = strings,
                            onGrantClick = requestAllPermissions,
                            onOpenAppInfo = { openAppInfoSettings(context) }
                        )

                        2 -> OnboardingContactsStep(
                            contacts = contacts,
                            strings = strings,
                            onPickFromContacts = {
                                contactPickerLauncher.launch(buildPhonePickerIntent())
                            },
                            onOpenManualDialog = { showManualDialog = true },
                            onRemoveContact = onRemoveContact
                        )

                        3 -> OnboardingMessageStep(
                            message = config.emergencyMessage,
                            strings = strings,
                            onMessageChanged = onMessageChanged,
                            onResetDefault = onResetDefaultMessage
                        )

                        4 -> OnboardingSimStep(
                            activeSims = activeSims,
                            selectedSubId = config.primarySimSubId,
                            autoFallback = config.autoFallbackSim,
                            strings = strings,
                            onSelectSim = onSelectSim,
                            onToggleAutoFallback = onToggleAutoFallback
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            // Bottom Wizard Navigation
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step > 1) {
                    OutlinedButton(
                        onClick = { step -= 1 },
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("onboarding_back_button"),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, ext.subtleBorder)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.backBtn)
                    }
                }

                val canProceed = step != 2 || contacts.isNotEmpty()
                Button(
                    onClick = {
                        if (step < 4) {
                            onRefreshPermissions()
                            step += 1
                        } else {
                            onFinishOnboarding()
                        }
                    },
                    enabled = canProceed,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag(if (step < 4) "onboarding_next_button" else "onboarding_finish_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(
                        text = if (step < 4) strings.nextBtn else strings.finishSetupBtn,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (step < 4) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showManualDialog) {
        ManualContactDialog(
            strings = strings,
            onDismiss = { showManualDialog = false },
            onConfirm = { name, phone ->
                onAddContact(name, phone)
                showManualDialog = false
            }
        )
    }
}

@Composable
private fun OnboardingPermissionsStep(
    permissions: PermissionStatusSnapshot,
    strings: DharuraStrings,
    onGrantClick: () -> Unit,
    onOpenAppInfo: () -> Unit
) {
    val ext = LocalDharuraColors.current
    Text(
        text = strings.step1Title,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground
    )
    Text(
        text = strings.step1Desc,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    PermissionCard(Icons.Filled.Sms, strings.permSmsTitle, strings.permSmsDesc, permissions.smsGranted, strings)
    PermissionCard(Icons.Filled.LocationOn, strings.permLocationTitle, strings.permLocationDesc, permissions.locationGranted, strings)
    PermissionCard(Icons.Filled.SimCard, strings.permPhoneTitle, strings.permPhoneDesc, permissions.phoneStateGranted, strings)
    PermissionCard(Icons.Filled.Notifications, strings.permNotifTitle, strings.permNotifDesc, permissions.notificationsGranted, strings)

    Button(
        onClick = onGrantClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("grant_permissions_button"),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
    ) {
        Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(strings.grantPermissionsBtn, fontWeight = FontWeight.Bold)
    }

    // Android 13+ Restricted Settings shortcut card
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = ext.warningContainer,
        border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = strings.restrictedSettingsTitle,
                style = MaterialTheme.typography.titleSmall,
                color = ext.warning
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = strings.restrictedSettingsBody,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenAppInfo,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("open_app_info_button"),
                border = BorderStroke(1.dp, ext.warning)
            ) {
                Text(strings.openAppInfoBtn, color = ext.warning)
            }
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    desc: String,
    granted: Boolean,
    strings: DharuraStrings
) {
    val ext = LocalDharuraColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (granted) ext.success.copy(alpha = 0.45f) else ext.subtleBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (granted) ext.successContainer else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) ext.success else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (granted) ext.successContainer else MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (granted) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = ext.success,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = if (granted) strings.granted else strings.required,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (granted) ext.success else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingContactsStep(
    contacts: List<EmergencyContact>,
    strings: DharuraStrings,
    onPickFromContacts: () -> Unit,
    onOpenManualDialog: () -> Unit,
    onRemoveContact: (String) -> Unit
) {
    val ext = LocalDharuraColors.current
    Text(
        text = strings.step2Title,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground
    )
    Text(
        text = strings.step2Desc,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onPickFromContacts,
            enabled = contacts.size < AppConfig.MAX_CONTACTS,
            modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .testTag("pick_contact_button"),
            shape = MaterialTheme.shapes.medium
        ) {
            Icon(Icons.Filled.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(strings.pickFromContactsBtn)
        }
        OutlinedButton(
            onClick = onOpenManualDialog,
            enabled = contacts.size < AppConfig.MAX_CONTACTS,
            modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .testTag("add_manual_contact_button"),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(strings.addManuallyBtn)
        }
    }

    Text(
        text = strings.contactsCountLabel(contacts.size, AppConfig.MAX_CONTACTS),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary
    )

    if (contacts.isEmpty()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.subtleBorder)
        ) {
            Text(
                text = strings.emptyContactsHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(18.dp)
            )
        }
    } else {
        contacts.forEach { contact ->
            ContactRowCard(
                contact = contact,
                onDelete = { onRemoveContact(contact.id) }
            )
        }
    }
}

@Composable
private fun OnboardingMessageStep(
    message: String,
    strings: DharuraStrings,
    onMessageChanged: (String) -> Unit,
    onResetDefault: () -> Unit
) {
    Text(
        text = strings.step3Title,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground
    )
    Text(
        text = strings.step3Desc,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    MessageEditorSection(
        message = message,
        strings = strings,
        onMessageChanged = onMessageChanged,
        onResetDefault = onResetDefault
    )
}

@Composable
private fun OnboardingSimStep(
    activeSims: List<SimCardInfo>,
    selectedSubId: Int,
    autoFallback: Boolean,
    strings: DharuraStrings,
    onSelectSim: (Int) -> Unit,
    onToggleAutoFallback: (Boolean) -> Unit
) {
    Text(
        text = strings.step4Title,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground
    )
    Text(
        text = strings.step4Desc,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    SimSelectorSection(
        activeSims = activeSims,
        selectedSubId = selectedSubId,
        autoFallback = autoFallback,
        strings = strings,
        onSelectSim = onSelectSim,
        onToggleAutoFallback = onToggleAutoFallback
    )
}
