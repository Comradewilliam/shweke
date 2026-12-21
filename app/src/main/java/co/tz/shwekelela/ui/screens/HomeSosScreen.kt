package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.model.DispatchSession
import com.example.model.EmergencyContact
import com.example.model.PermissionStatusSnapshot
import com.example.model.SimCardInfo
import com.example.ui.SosArmingState
import com.example.ui.i18n.DharuraStrings
import com.example.ui.theme.LocalDharuraColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeSosScreen(
    config: AppConfig,
    contacts: List<EmergencyContact>,
    activeSims: List<SimCardInfo>,
    permissions: PermissionStatusSnapshot,
    armingState: SosArmingState,
    activeSession: DispatchSession?,
    strings: DharuraStrings,
    onLanguageSelected: (AppLanguage) -> Unit,
    onLiveSosTap: () -> Unit,
    onDryRunTap: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenActiveDispatch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalDharuraColors.current
    val haptic = LocalHapticFeedback.current

    val selectedSimLabel = activeSims.firstOrNull { it.subscriptionId == config.primarySimSubId }
        ?.formattedLabel()
        ?: activeSims.firstOrNull()?.formattedLabel()
        ?: "SIM 1"

    val isDryRunArmed = armingState is SosArmingState.Armed && armingState.isDryRun
    val dryRunSec = if (isDryRunArmed) {
        (armingState as SosArmingState.Armed).remainingMillis / 1000f
    } else {
        0f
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
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Brand Header + Bilingual Toggle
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
                            .size(40.dp)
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
                            text = strings.offlineBadge,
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

            // Quick Readiness Status Strip
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReadinessStatusChip(
                    icon = Icons.Filled.Group,
                    label = if (contacts.isNotEmpty()) strings.contactsReadyChip(contacts.size) else strings.noContactsChip,
                    tint = if (contacts.isNotEmpty()) ext.success else ext.warning,
                    container = if (contacts.isNotEmpty()) ext.successContainer else ext.warningContainer,
                    onClick = onOpenSettings,
                    tag = "status_chip_contacts"
                )
                ReadinessStatusChip(
                    icon = Icons.Filled.SimCard,
                    label = selectedSimLabel,
                    tint = MaterialTheme.colorScheme.onSurface,
                    container = MaterialTheme.colorScheme.surfaceVariant,
                    onClick = onOpenSettings,
                    tag = "status_chip_sim"
                )
                ReadinessStatusChip(
                    icon = if (permissions.gpsHardwareEnabled) Icons.Filled.GpsFixed else Icons.Filled.GpsOff,
                    label = if (permissions.gpsHardwareEnabled) strings.gpsOnChip else strings.gpsOffChip,
                    tint = if (permissions.gpsHardwareEnabled) ext.success else ext.danger,
                    container = if (permissions.gpsHardwareEnabled) ext.successContainer else ext.dangerContainer,
                    onClick = {
                        if (!permissions.gpsHardwareEnabled) {
                            openLocationSettingsScreen(context)
                        }
                    },
                    tag = "status_chip_gps"
                )
            }

            // GPS Hardware OFF 1-tap Warning Banner
            if (!permissions.gpsHardwareEnabled) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = ext.dangerContainer,
                    border = BorderStroke(1.dp, ext.danger.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = ext.danger,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = strings.gpsOffWarningBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { openLocationSettingsScreen(context) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("turn_on_gps_button"),
                            border = BorderStroke(1.dp, ext.danger)
                        ) {
                            Text(strings.openLocationSettings, color = ext.danger)
                        }
                    }
                }
            }

            // Active Dispatch Live Banner if a session is currently open
            if (activeSession != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("active_dispatch_banner")
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(onClick = onOpenActiveDispatch),
                    shape = MaterialTheme.shapes.medium,
                    color = if (activeSession.isDryRun) ext.warningContainer else MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(
                        1.dp,
                        if (activeSession.isDryRun) ext.warning else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RadioButtonChecked,
                            contentDescription = null,
                            tint = if (activeSession.isDryRun) ext.warning else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (activeSession.isDryRun) strings.dispatchDryRunBanner else strings.activeDispatchBanner,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = strings.viewStatusBtn,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (activeSession.isDryRun) ext.warning else MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Centered Double-Tap Emergency SOS Beacon
            DoubleTapSosBeacon(
                armingState = armingState,
                strings = strings,
                onTap = onLiveSosTap
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = strings.doubleTapSafeNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Safe Dry-Run Test Mode Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (isDryRunArmed) 1.5.dp else 1.dp,
                    color = if (isDryRunArmed) ext.warning else ext.subtleBorder
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(ext.warningContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Science,
                            contentDescription = null,
                            tint = ext.warning,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.dryRunCardTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = strings.dryRunCardDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDryRunTap()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("dry_run_test_button"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDryRunArmed) ext.warning else ext.warningContainer,
                            contentColor = if (isDryRunArmed) MaterialTheme.colorScheme.onSecondary else ext.warning
                        )
                    ) {
                        Text(
                            text = if (isDryRunArmed) strings.dryRunArmedBtn(dryRunSec) else strings.dryRunStartBtn,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ReadinessStatusChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    container: Color,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        modifier = Modifier
            .testTag(tag)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = container
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tint
            )
        }
    }
}
