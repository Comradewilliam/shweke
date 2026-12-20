package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.MessageFormatter
import com.example.model.DispatchSession
import com.example.model.GpsAcquisitionStatus
import com.example.model.RecipientDispatchState
import com.example.model.SimCardInfo
import com.example.model.SmsDeliveryStatus
import com.example.ui.i18n.DharuraStrings
import com.example.ui.theme.LocalDharuraColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DispatchStatusScreen(
    session: DispatchSession?,
    activeSims: List<SimCardInfo>,
    strings: DharuraStrings,
    onRetryFailed: () -> Unit,
    onSwitchSimRetry: () -> Unit,
    onRetryGps: () -> Unit,
    onCancelGps: () -> Unit,
    onReturnHome: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalDharuraColors.current

    BackHandler(onBack = onReturnHome)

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
        if (session == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = strings.dispatchLiveTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onReturnHome, modifier = Modifier.height(48.dp)) {
                    Text(strings.returnHomeBtn)
                }
            }
            return@Box
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onReturnHome,
                    modifier = Modifier.testTag("dispatch_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.returnHomeBtn,
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.dispatchLiveTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${MessageFormatter.formatTime24h(session.startedAtMillis)} • ${session.activeSimLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Dry-Run Prominent Warning Banner
                if (session.isDryRun) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dry_run_mode_banner"),
                        shape = MaterialTheme.shapes.medium,
                        color = ext.warningContainer,
                        border = BorderStroke(1.5.dp, ext.warning)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Science,
                                contentDescription = null,
                                tint = ext.warning,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = strings.dispatchDryRunBanner,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ext.warning,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = strings.dispatchDryRunSub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Auto-Fallback Notice
                if (session.autoFallbackTriggered) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SimCard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.autoFallbackNotice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // GPS Acquisition Banner Card
                GpsStatusCard(
                    gpsStatus = session.gpsStatus,
                    strings = strings,
                    onCancelGps = onCancelGps,
                    onRetryGps = onRetryGps,
                    onOpenLocationSettings = { openLocationSettingsScreen(context) },
                    onCopyMapsUrl = { url ->
                        copyTextToClipboard(context, url)
                        Toast.makeText(context, strings.copiedToast, Toast.LENGTH_SHORT).show()
                    }
                )

                // Per-Recipient Status List
                Text(
                    text = strings.recipientsHeader,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )

                session.recipients.forEach { recipient ->
                    RecipientStatusCard(
                        recipient = recipient,
                        strings = strings
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }

            // Recovery Action Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (session.hasAnyFailures) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onRetryFailed,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("retry_failed_button"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.retryFailedBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        if (activeSims.size >= 2 || session.isDryRun) {
                            OutlinedButton(
                                onClick = onSwitchSimRetry,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("switch_sim_retry_button"),
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, ext.warning)
                            ) {
                                Icon(
                                    Icons.Filled.SwapHoriz,
                                    contentDescription = null,
                                    tint = ext.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    strings.switchSimRetryBtn,
                                    color = ext.warning,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onReturnHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("dispatch_done_button"),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, ext.subtleBorder)
                ) {
                    Text(strings.returnHomeBtn, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun GpsStatusCard(
    gpsStatus: GpsAcquisitionStatus,
    strings: DharuraStrings,
    onCancelGps: () -> Unit,
    onRetryGps: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onCopyMapsUrl: (String) -> Unit
) {
    val ext = LocalDharuraColors.current

    val (borderColor, bgColor) = when (gpsStatus) {
        is GpsAcquisitionStatus.Locked -> ext.success.copy(alpha = 0.6f) to ext.successContainer
        is GpsAcquisitionStatus.Searching -> ext.warning.copy(alpha = 0.6f) to MaterialTheme.colorScheme.surface
        is GpsAcquisitionStatus.Disabled, is GpsAcquisitionStatus.TimedOut -> ext.danger.copy(alpha = 0.6f) to ext.dangerContainer
        else -> ext.subtleBorder to MaterialTheme.colorScheme.surface
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gps_status_card"),
        shape = MaterialTheme.shapes.large,
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            when (gpsStatus) {
                is GpsAcquisitionStatus.Searching -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = ext.warning
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.gpsSearchingTitle(gpsStatus.elapsedSeconds, gpsStatus.timeoutSeconds),
                                style = MaterialTheme.typography.titleSmall,
                                color = ext.warning
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = strings.gpsSearchingSub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onCancelGps,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("cancel_gps_button"),
                        border = BorderStroke(1.dp, ext.subtleBorder)
                    ) {
                        Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.cancelGpsBtn)
                    }
                }

                is GpsAcquisitionStatus.Locked -> {
                    val url = MessageFormatter.buildMapsUrl(gpsStatus.latitude, gpsStatus.longitude)
                    val coords = "${"%.6f".format(Locale.US, gpsStatus.latitude)}, ${"%.6f".format(Locale.US, gpsStatus.longitude)}"
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.GpsFixed,
                            contentDescription = null,
                            tint = ext.success,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (gpsStatus.isCachedFallback) {
                                strings.gpsCachedLockedTitle(gpsStatus.timestampFormatted)
                            } else {
                                strings.gpsLockedTitle(gpsStatus.accuracyMeters.roundToInt().coerceAtLeast(1))
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = ext.success
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "$coords • ${gpsStatus.timestampFormatted}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { onCopyMapsUrl(url) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("copy_maps_link_button"),
                            border = BorderStroke(1.dp, ext.success)
                        ) {
                            Icon(
                                Icons.Filled.ContentCopy,
                                contentDescription = null,
                                tint = ext.success,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.copyMapsLinkBtn, color = ext.success)
                        }
                        OutlinedButton(
                            onClick = onRetryGps,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("update_resend_gps_button"),
                            border = BorderStroke(1.dp, ext.subtleBorder)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.retryGpsBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                is GpsAcquisitionStatus.TimedOut -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.GpsNotFixed,
                            contentDescription = null,
                            tint = ext.danger,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = strings.gpsTimedOutTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = ext.danger
                            )
                            Text(
                                text = strings.gpsTimedOutSub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onRetryGps,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("retry_gps_timeout_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.retryGpsBtn)
                    }
                }

                is GpsAcquisitionStatus.Disabled -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.GpsOff,
                            contentDescription = null,
                            tint = ext.danger,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = strings.gpsDisabledTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = ext.danger
                            )
                            Text(
                                text = strings.gpsDisabledSub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onOpenLocationSettings,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("dispatch_enable_gps_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text(strings.openLocationSettings)
                        }
                        OutlinedButton(
                            onClick = onRetryGps,
                            modifier = Modifier.height(48.dp),
                            border = BorderStroke(1.dp, ext.subtleBorder)
                        ) {
                            Text(strings.retryGpsBtn)
                        }
                    }
                }

                is GpsAcquisitionStatus.Cancelled, is GpsAcquisitionStatus.Idle -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.gpsCancelledTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onRetryGps,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(strings.retryGpsBtn)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecipientStatusCard(
    recipient: RecipientDispatchState,
    strings: DharuraStrings
) {
    val ext = LocalDharuraColors.current
    val failureReason = (recipient.phase1Status as? SmsDeliveryStatus.Failed)?.reason
        ?: (recipient.phase2Status as? SmsDeliveryStatus.Failed)?.reason

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recipient_status_${recipient.contact.phone}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (failureReason != null) ext.danger.copy(alpha = 0.55f) else ext.subtleBorder
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = recipient.contact.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = recipient.contact.phone,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PhaseStatusBadge(
                    phaseName = strings.phase1Label,
                    status = recipient.phase1Status,
                    strings = strings,
                    modifier = Modifier.weight(1f)
                )
                PhaseStatusBadge(
                    phaseName = strings.phase2Label,
                    status = recipient.phase2Status,
                    strings = strings,
                    modifier = Modifier.weight(1f)
                )
            }

            if (failureReason != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Error,
                        contentDescription = null,
                        tint = ext.danger,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.failureReasonText(failureReason),
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.danger
                    )
                }
            }
        }
    }
}

@Composable
private fun PhaseStatusBadge(
    phaseName: String,
    status: SmsDeliveryStatus,
    strings: DharuraStrings,
    modifier: Modifier = Modifier
) {
    val ext = LocalDharuraColors.current
    val (bg, fg, label) = when (status) {
        SmsDeliveryStatus.Pending -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            strings.statusPending
        )
        SmsDeliveryStatus.Sending -> Triple(
            ext.warningContainer,
            ext.warning,
            strings.statusSending
        )
        SmsDeliveryStatus.Sent -> Triple(
            ext.successContainer,
            ext.success,
            strings.statusSent
        )
        is SmsDeliveryStatus.Failed -> Triple(
            ext.dangerContainer,
            ext.danger,
            strings.statusFailed
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = phaseName,
                style = MaterialTheme.typography.labelSmall,
                color = fg.copy(alpha = 0.85f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (status is SmsDeliveryStatus.Sent) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

fun copyTextToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("DHARURA Maps Link", text))
}
