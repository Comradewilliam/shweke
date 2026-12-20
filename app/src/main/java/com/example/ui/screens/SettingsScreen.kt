package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsApplications
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.model.EmergencyContact
import com.example.model.PermissionStatusSnapshot
import com.example.model.SimCardInfo
import com.example.ui.i18n.DharuraStrings
import com.example.ui.theme.LocalDharuraColors

@Composable
fun SettingsScreen(
    config: AppConfig,
    contacts: List<EmergencyContact>,
    activeSims: List<SimCardInfo>,
    permissions: PermissionStatusSnapshot,
    strings: DharuraStrings,
    onLanguageSelected: (AppLanguage) -> Unit,
    onAddContact: (String, String) -> Unit,
    onRemoveContact: (String) -> Unit,
    onMessageChanged: (String) -> Unit,
    onResetDefaultMessage: () -> Unit,
    onSelectSim: (Int) -> Unit,
    onToggleAutoFallback: (Boolean) -> Unit,
    onRefreshPermissions: () -> Unit,
    onLaunchDryRunNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalDharuraColors.current
    var showManualDialog by remember { mutableStateOf(false) }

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

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshPermissions()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ext.canvasRadial, ext.canvasDeep)
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = strings.settingsTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            // 1. Language Switcher
            SettingsSectionCard(title = strings.languageSectionTitle) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (config.language == AppLanguage.SW) "Kiswahili" else "English",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LanguageTogglePill(
                        current = config.language,
                        onSelect = onLanguageSelected
                    )
                }
            }

            // 2. Emergency Contacts (1–5)
            SettingsSectionCard(
                title = "${strings.contactsSectionTitle} (${contacts.size}/${AppConfig.MAX_CONTACTS})"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { contactPickerLauncher.launch(buildPhonePickerIntent()) },
                        enabled = contacts.size < AppConfig.MAX_CONTACTS,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_pick_contact_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Filled.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.pickFromContactsBtn)
                    }
                    OutlinedButton(
                        onClick = { showManualDialog = true },
                        enabled = contacts.size < AppConfig.MAX_CONTACTS,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_add_manual_contact_button"),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.addManuallyBtn)
                    }
                }

                if (contacts.isEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = strings.emptyContactsHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.warning
                    )
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        contacts.forEach { contact ->
                            ContactRowCard(
                                contact = contact,
                                onDelete = { onRemoveContact(contact.id) }
                            )
                        }
                    }
                }
            }

            // 3. Emergency Message Editor
            SettingsSectionCard(title = strings.messageSectionTitle) {
                MessageEditorSection(
                    message = config.emergencyMessage,
                    strings = strings,
                    onMessageChanged = onMessageChanged,
                    onResetDefault = onResetDefaultMessage
                )
            }

            // 4. Dual SIM Configuration
            SettingsSectionCard(title = strings.simSectionTitle) {
                SimSelectorSection(
                    activeSims = activeSims,
                    selectedSubId = config.primarySimSubId,
                    autoFallback = config.autoFallbackSim,
                    strings = strings,
                    onSelectSim = onSelectSim,
                    onToggleAutoFallback = onToggleAutoFallback
                )
            }

            // 5. Safe Dry-Run Test Mode
            SettingsSectionCard(title = strings.testingSectionTitle) {
                Text(
                    text = strings.dryRunCardDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onLaunchDryRunNow,
                    enabled = contacts.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("settings_run_dry_run_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.warning,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    Icon(Icons.Filled.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.dryRunStartBtn, fontWeight = FontWeight.Bold)
                }
            }

            // 6. Permissions, Restricted Settings & Home Widget Checklist
            SettingsSectionCard(title = strings.readinessSectionTitle) {
                Text(
                    text = strings.readinessChecklistBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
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
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_request_permissions_button"),
                        border = BorderStroke(
                            1.dp,
                            if (permissions.corePermissionsGranted) ext.success else MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.grantPermissionsBtn)
                    }
                    OutlinedButton(
                        onClick = { openAppInfoSettings(context) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_open_app_info_button"),
                        border = BorderStroke(1.dp, ext.subtleBorder)
                    ) {
                        Icon(Icons.Filled.SettingsApplications, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.openAppInfoBtn)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Widgets,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = strings.widgetTipTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = strings.widgetTipBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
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
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    val ext = LocalDharuraColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.subtleBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}
