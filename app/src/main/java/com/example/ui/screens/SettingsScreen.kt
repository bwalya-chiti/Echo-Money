package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.AtmosphericGlassBackground
import com.example.ui.components.GlassBox
import com.example.ui.components.ScreenHeader
import com.example.ui.dialogs.customTextFieldColors
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricIndigo
import com.example.ui.theme.ElectricIndigoLight
import com.example.ui.theme.GlassBorderDefault
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianDialogSurface
import com.example.ui.theme.ObsidianDivider
import com.example.ui.theme.ObsidianGlassChip
import com.example.ui.theme.RestrainedGreen
import com.example.ui.theme.RestrainedRed
import com.example.ui.theme.SoftWhite
import com.example.ui.theme.SubtleGrey
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    state: UiState,
    onRequestSmsPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit = {},
    onToggleSoundNotifications: (Boolean) -> Unit = {},
    onTestNotificationSound: () -> Unit = {},
    onToggleHandsFreeProcessing: (Boolean) -> Unit = {},
    onScanInboxSms: () -> Unit = {},
    onOpenSetPin: () -> Unit,
    onDisablePin: () -> Unit,
    onToggleBiometrics: (Boolean) -> Unit,
    onOpenBackupVault: () -> Unit,
    onExportCsv: suspend () -> String,
    onExportJson: suspend () -> String,
    onImportJson: suspend (String) -> Boolean,
    onClearAllData: () -> Unit,
    onToggleDashboardGated: (Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") onRefreshDiagnostics: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showClearConfirm by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }
    var showAuditLogs by remember { mutableStateOf(false) }

    val biometricStatus = remember { com.example.security.BiometricHelper.checkBiometricStatus(context) }
    val sdf = remember { SimpleDateFormat("dd MMM, HH:mm:ss", Locale.ENGLISH) }

    AtmosphericGlassBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("settings_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                ScreenHeader(
                    titleLeading = "APP",
                    titleAccent = "SETTINGS",
                    subtitle = "App lock, SMS reading, backups & data"
                )
            }

            // Security Glass Card
            item {
                SettingsGlassCard(title = "App Lock & Privacy", icon = Icons.Default.Security) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("App PIN Lock", color = SoftWhite, style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (state.isPinConfigured) "PIN protection is active" else "Require 4-digit PIN on app launch",
                                color = SubtleGrey,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = state.isPinConfigured,
                            onCheckedChange = { checked ->
                                if (checked) onOpenSetPin() else onDisablePin()
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = SoftWhite, checkedTrackColor = ElectricIndigo),
                            modifier = Modifier.testTag("switch_pin_lock")
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = ObsidianDivider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Biometric Unlock", color = SoftWhite, style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (!state.isPinConfigured) "Set PIN first to enable"
                                else when (biometricStatus) {
                                    com.example.security.BiometricStatus.AVAILABLE -> "Fingerprint & Face Recognition"
                                    com.example.security.BiometricStatus.NOT_ENROLLED -> "No fingerprints enrolled on device"
                                    com.example.security.BiometricStatus.NO_HARDWARE -> "Biometric hardware not available"
                                    com.example.security.BiometricStatus.UNAVAILABLE -> "Biometric sensor unavailable"
                                },
                                color = if (!state.isPinConfigured) RestrainedRed.copy(alpha = 0.85f) else SubtleGrey,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = state.isBiometricConfigured,
                            enabled = state.isPinConfigured && biometricStatus == com.example.security.BiometricStatus.AVAILABLE,
                            onCheckedChange = { onToggleBiometrics(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = SoftWhite, checkedTrackColor = ElectricIndigo),
                            modifier = Modifier.testTag("switch_biometric_unlock")
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = ObsidianDivider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Lock Balances & Charts", color = SoftWhite, style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Ask for PIN or fingerprint before showing balances and charts",
                                color = SubtleGrey,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = state.isDashboardGated,
                            onCheckedChange = { onToggleDashboardGated(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = SoftWhite, checkedTrackColor = ElectricIndigo),
                            modifier = Modifier.testTag("switch_dashboard_gate")
                        )
                    }

                    if (state.isPinConfigured) {
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = onOpenSetPin,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricIndigoLight),
                            border = BorderStroke(1.dp, GlassBorderDefault),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Change PIN", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // SMS Reading & Automation Card
            item {
                SettingsGlassCard(title = "Automatic SMS & Sound Alerts", icon = Icons.Default.Sms) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = if (state.isSmsPermissionGranted) "SMS Reading On" else "Allow SMS Access",
                                color = if (state.isSmsPermissionGranted) RestrainedGreen else RestrainedRed,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "Automatically saves incoming Airtel Money & MTN MoMo SMS and syncs inbox on open.",
                                color = SubtleGrey,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        if (!state.isSmsPermissionGranted) {
                            Button(
                                onClick = onRequestSmsPermission,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("grant_sms_permission_button")
                            ) {
                                Text("Allow", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Active", tint = RestrainedGreen)
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = ObsidianDivider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Hands-Free Processing", color = SoftWhite, style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Auto-post & categorize clear mobile money SMS with minimal confirmation prompts",
                                color = SubtleGrey,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = state.isHandsFreeProcessingEnabled,
                            onCheckedChange = onToggleHandsFreeProcessing,
                            colors = SwitchDefaults.colors(checkedThumbColor = SoftWhite, checkedTrackColor = ElectricIndigo),
                            modifier = Modifier.testTag("switch_hands_free_processing")
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = ObsidianDivider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Transaction Sound Alerts", color = SoftWhite, style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (!state.isNotificationPermissionGranted) {
                                    "Allow Notifications permission so Echo Money can play transaction sound alerts"
                                } else if (state.isSoundNotificationsEnabled) {
                                    "Plays your notification sound immediately when a transaction SMS arrives"
                                } else {
                                    "Transaction alerts arrive silently without sound"
                                },
                                color = if (!state.isNotificationPermissionGranted) RestrainedRed.copy(alpha = 0.85f) else SubtleGrey,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = state.isSoundNotificationsEnabled,
                            onCheckedChange = onToggleSoundNotifications,
                            colors = SwitchDefaults.colors(checkedThumbColor = SoftWhite, checkedTrackColor = ElectricIndigo),
                            modifier = Modifier.testTag("switch_sound_notifications")
                        )
                    }

                    if (!state.isNotificationPermissionGranted) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onRequestNotificationPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("grant_notification_permission_button")
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Enable Sound & Alert Permission", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else if (state.isSoundNotificationsEnabled) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onTestNotificationSound,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("test_sound_alert_button"),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricIndigoLight),
                            border = BorderStroke(1.dp, GlassBorderDefault),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Test Alert Sound", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "• Reads Airtel Money & MTN MoMo SMS messages and post-transaction balances privately on your phone.\n• Keep battery optimization set to Unrestricted for instant alerts.",
                        color = MutedSilver.copy(alpha = 0.78f),
                        fontSize = 11.sp,
                        lineHeight = 17.sp
                    )
                    if (state.isSmsPermissionGranted) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onScanInboxSms,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("scan_inbox_sms_button"),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricIndigoLight),
                            border = BorderStroke(1.dp, ElectricIndigo.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Scan Existing SMS Inbox", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Recent SMS History
            item {
                SettingsGlassCard(title = "Recent SMS History (${state.smsLogs.size})", icon = Icons.Default.Sms) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.smsLogs.isEmpty()) "No mobile money SMS messages scanned yet." else "See recently scanned mobile money messages",
                            color = SubtleGrey,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        if (state.smsLogs.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { showAuditLogs = !showAuditLogs },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricIndigoLight),
                                border = BorderStroke(1.dp, GlassBorderDefault),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 42.dp)
                            ) {
                                Text(if (showAuditLogs) "Hide" else "Show (${state.smsLogs.size})", fontSize = 11.sp)
                            }
                        }
                    }

                    if (showAuditLogs) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.smsLogs.take(10).forEach { log ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ObsidianGlassChip)
                                        .border(1.dp, GlassBorderDefault, RoundedCornerShape(12.dp))
                                        .padding(12.dp)
                                ) {
                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${log.provider} • ${log.processingStatus}",
                                                color = if (log.processingStatus == "POSTED" || log.processingStatus == "SUCCESS") RestrainedGreen else RestrainedRed,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = sdf.format(Date(log.receivedAt)),
                                                color = SubtleGrey,
                                                fontFamily = MonoFontFamily,
                                                fontSize = 10.sp
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = log.rawBody,
                                            color = MutedSilver,
                                            fontSize = 10.sp,
                                            fontFamily = MonoFontFamily,
                                            maxLines = 2
                                        )
                                        if (log.errorMessage != null) {
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(log.errorMessage, color = RestrainedRed, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Backup & Restore
            item {
                SettingsGlassCard(title = "Backup & Restore", icon = Icons.Default.Security) {
                    Text(
                        text = "Save password-protected backups of your transactions and settings.",
                        color = SubtleGrey,
                        style = MaterialTheme.typography.bodySmall
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianGlassChip)
                                .border(1.dp, GlassBorderDefault, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "${state.localBackups.size}",
                                    color = SoftWhite,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("Saved Backups", color = SubtleGrey, fontSize = 10.sp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianGlassChip)
                                .border(1.dp, GlassBorderDefault, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    state.autoBackupSchedule,
                                    color = ElectricIndigoLight,
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("Auto Backup", color = SubtleGrey, fontSize = 10.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = onOpenBackupVault,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("open_backup_vault_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Backup & Restore", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (state.transactions.isEmpty()) {
                                    Toast.makeText(context, "No transactions to export yet", Toast.LENGTH_SHORT).show()
                                    return@OutlinedButton
                                }
                                scope.launch {
                                    try {
                                        val csv = onExportCsv()
                                        val sendIntent = Intent().apply {
                                            action = Intent.ACTION_SEND
                                            putExtra(Intent.EXTRA_TEXT, csv)
                                            type = "text/csv"
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Export Echo Money CSV"))
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Unable to open share menu", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftWhite),
                            border = BorderStroke(1.dp, GlassBorderDefault),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Export CSV", fontSize = 11.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                if (state.transactions.isEmpty()) {
                                    Toast.makeText(context, "No transactions to export yet", Toast.LENGTH_SHORT).show()
                                    return@OutlinedButton
                                }
                                scope.launch {
                                    try {
                                        val json = onExportJson()
                                        val sendIntent = Intent().apply {
                                            action = Intent.ACTION_SEND
                                            putExtra(Intent.EXTRA_TEXT, json)
                                            type = "application/json"
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Export Echo Money Backup"))
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Unable to open share menu", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftWhite),
                            border = BorderStroke(1.dp, GlassBorderDefault),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Export File", fontSize = 11.sp)
                        }

                        OutlinedButton(
                            onClick = { showImportDialog = true },
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricIndigoLight),
                            border = BorderStroke(1.dp, GlassBorderDefault),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Restore Text", fontSize = 11.sp)
                        }
                    }
                }
            }

            // Danger Zone
            item {
                SettingsGlassCard(title = "Reset App Data", icon = Icons.Default.DeleteSweep) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Clear All Data", color = RestrainedRed, style = MaterialTheme.typography.titleSmall)
                            Text("Delete all transactions, SMS history & reset balances", color = SubtleGrey, fontSize = 11.sp)
                        }
                        Button(
                            onClick = { showClearConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = RestrainedRed.copy(alpha = 0.16f)),
                            border = BorderStroke(1.dp, RestrainedRed.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Clear", color = RestrainedRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Footer
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "ECHO MONEY v1.0",
                        color = SoftWhite,
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Airtel Money & MTN MoMo Zambia • Works offline", color = MutedSilver, fontSize = 11.sp)
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Delete All Data?", color = SoftWhite) },
            text = { Text("This will permanently delete all transactions, SMS history, and wallet balances on this phone.", color = MutedSilver) },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllData()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RestrainedRed)
                ) {
                    Text("Yes, Delete All")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel", color = MutedSilver)
                }
            },
            containerColor = ObsidianDialogSurface
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Restore from Backup Text", color = SoftWhite) },
            text = {
                Column {
                    Text("Paste your exported Echo Money backup text below:", color = MutedSilver, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = importJsonText,
                        onValueChange = { importJsonText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        colors = customTextFieldColors(),
                        placeholder = { Text("{ \"transactions\": [ ... ] }", color = SubtleGrey) }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (importJsonText.isBlank()) {
                            Toast.makeText(context, "Please paste your backup text first", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        scope.launch {
                            val success = onImportJson(importJsonText)
                            if (success) {
                                importJsonText = ""
                                showImportDialog = false
                                Toast.makeText(context, "Data restored successfully", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Could not read backup text. Check format and try again.", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo)
                ) {
                    Text("Restore")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showImportDialog = false }) {
                    Text("Cancel", color = MutedSilver)
                }
            },
            containerColor = ObsidianDialogSurface
        )
    }
}

@Composable
private fun SettingsGlassCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    GlassBox(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, GlassBorderDefault))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = ElectricIndigoLight, modifier = Modifier.size(19.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(title, color = SoftWhite, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}
