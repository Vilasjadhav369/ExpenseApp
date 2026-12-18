package com.example.ui.settings

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.backup.RecurringReminderWorker
import com.example.ui.components.AppleDisclosureChevron
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.AppleLargeTitleHeader
import com.example.ui.components.AppleSectionHeader
import com.example.ui.components.AppleSheetHeader
import com.example.ui.components.CupertinoSegmentedControl
import com.example.ui.components.LedgerCard
import com.example.ui.components.LedgerDateFormatter
import com.example.ui.components.SquircleIconBadge
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.MoneyTitleStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class PasswordDialogPurpose {
    NONE, EXPORT_BACKUP, IMPORT_BACKUP, WEEKLY_AUTO_BACKUP
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    biometricAvailable: Boolean,
    onBack: () -> Unit,
    onOpenRecurringRules: () -> Unit,
    onOpenMoneyReceived: () -> Unit,
    onToggleRecurringReminders: (Boolean) -> Unit,
    onChangePin: () -> Unit,
    onLockNow: () -> Unit,
    onRegenerateRecovery: () -> Unit,
    onDismissRecoveryDialog: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleScreenPrivacy: (Boolean) -> Unit,
    onSelectAutoLockDelay: (Int) -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onExportEncryptedBackup: (Uri, String) -> Unit,
    onImportEncryptedBackup: (Uri, String) -> Unit,
    onExportCsv: (Uri) -> Unit,
    onExportMoneyReceivedCsv: (Uri) -> Unit,
    onAutoBackupFolderSelected: (Uri, String) -> Unit,
    onToggleWeeklyAutoBackup: (Boolean) -> Unit,
    onToggleAutoRolloverBudgets: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    var passwordDialogPurpose by remember { mutableStateOf(PasswordDialogPurpose.NONE) }
    var pendingPassword by remember { mutableStateOf("") }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var pendingFolderUri by remember { mutableStateOf<Uri?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleRecurringReminders(granted)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null && pendingPassword.length >= 6) {
            onExportEncryptedBackup(uri, pendingPassword)
        }
        pendingPassword = ""
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
            passwordDialogPurpose = PasswordDialogPurpose.IMPORT_BACKUP
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            onExportCsv(uri)
        }
    }

    val exportMoneyReceivedCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            onExportMoneyReceivedCsv(uri)
        }
    }

    val autoBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            pendingFolderUri = uri
            passwordDialogPurpose = PasswordDialogPurpose.WEEKLY_AUTO_BACKUP
        }
    }

    if (passwordDialogPurpose != PasswordDialogPurpose.NONE) {
        BackupPasswordSheet(
            purpose = passwordDialogPurpose,
            onDismiss = {
                passwordDialogPurpose = PasswordDialogPurpose.NONE
                pendingImportUri = null
                pendingFolderUri = null
            },
            onConfirm = { password ->
                val currentPurpose = passwordDialogPurpose
                passwordDialogPurpose = PasswordDialogPurpose.NONE
                when (currentPurpose) {
                    PasswordDialogPurpose.EXPORT_BACKUP -> {
                        pendingPassword = password
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        exportBackupLauncher.launch("rupeeledger_backup_$stamp.rlbak")
                    }
                    PasswordDialogPurpose.IMPORT_BACKUP -> {
                        pendingImportUri?.let { onImportEncryptedBackup(it, password) }
                        pendingImportUri = null
                    }
                    PasswordDialogPurpose.WEEKLY_AUTO_BACKUP -> {
                        pendingFolderUri?.let { onAutoBackupFolderSelected(it, password) }
                        pendingFolderUri = null
                    }
                    PasswordDialogPurpose.NONE -> Unit
                }
            }
        )
    }

    state.newlyGeneratedRecoveryCode?.let { newCode ->
        val clipboard = LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = onDismissRecoveryDialog,
            title = { Text("New Recovery Code") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Store this code securely. Your previous recovery code is now invalid.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = newCode,
                        style = MoneyTitleStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedButton(onClick = { clipboard.setText(AnnotatedString(newCode)) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Copy Code")
                    }
                }
            },
            confirmButton = {
                Button(onClick = onDismissRecoveryDialog) { Text("I Saved It") }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AppleLargeTitleHeader(
                title = "Settings",
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                if (state.isBusy) {
                    item(key = "busy_bar") {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }

                if (state.statusMessage != null) {
                    item(key = "status_banner") {
                        LedgerCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = if (state.isError) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            }
                        ) {
                            Text(
                                text = state.statusMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (state.isError) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                // Appearance Section (Prominent Light-First Theme Switcher)
                item(key = "appearance_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppleSectionHeader("Appearance")
                        LedgerCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Theme", style = MaterialTheme.typography.titleSmall)
                                CupertinoSegmentedControl(
                                    items = listOf(AppThemeMode.LIGHT, AppThemeMode.SYSTEM, AppThemeMode.DARK),
                                    selectedItem = state.prefs.themeMode,
                                    onSelect = onSelectThemeMode,
                                    labelProvider = { mode ->
                                        when (mode) {
                                            AppThemeMode.LIGHT -> "Light"
                                            AppThemeMode.SYSTEM -> "System"
                                            AppThemeMode.DARK -> "Dark"
                                        }
                                    },
                                    testTagProvider = { mode -> "settings_theme_${mode.name.lowercase()}" }
                                )
                            }
                        }
                    }
                }

                // Security Section
                item(key = "security_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppleSectionHeader("Security & App Lock")
                        LedgerCard(modifier = Modifier.fillMaxWidth()) {
                            SettingsActionRow(
                                icon = Icons.Rounded.LockReset,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "Change PIN",
                                subtitle = "Update your 4–6 digit PBKDF2-protected PIN",
                                onClick = onChangePin,
                                testTag = "settings_change_pin"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsActionRow(
                                icon = Icons.Rounded.Key,
                                iconTint = MaterialTheme.colorScheme.tertiary,
                                title = "Regenerate Recovery Code",
                                subtitle = "Create a new one-time PIN reset code",
                                onClick = onRegenerateRecovery,
                                testTag = "settings_regenerate_recovery"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsSwitchRow(
                                icon = Icons.Rounded.Fingerprint,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "Biometric Unlock",
                                subtitle = if (biometricAvailable) "Unlock with fingerprint or face" else "Not enrolled on this device",
                                checked = state.prefs.biometricEnabled && biometricAvailable,
                                enabled = biometricAvailable,
                                onCheckedChange = onToggleBiometric,
                                testTag = "settings_biometric_switch"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsSwitchRow(
                                icon = Icons.Rounded.Security,
                                iconTint = MaterialTheme.colorScheme.secondary,
                                title = "Screen Privacy (FLAG_SECURE)",
                                subtitle = "Block screenshots and hide preview in Recents",
                                checked = state.prefs.screenPrivacyEnabled,
                                enabled = true,
                                onCheckedChange = onToggleScreenPrivacy,
                                testTag = "settings_screen_privacy_switch"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Auto-Lock Delay", style = MaterialTheme.typography.titleSmall)
                                CupertinoSegmentedControl(
                                    items = listOf(0, 30, 60, 300),
                                    selectedItem = state.prefs.autoLockDelaySeconds,
                                    onSelect = onSelectAutoLockDelay,
                                    labelProvider = { sec ->
                                        when (sec) {
                                            0 -> "Now"
                                            30 -> "30s"
                                            60 -> "1m"
                                            else -> "5m"
                                        }
                                    }
                                )
                            }
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsActionRow(
                                icon = Icons.Rounded.Lock,
                                iconTint = MaterialTheme.colorScheme.error,
                                title = "Lock App Now",
                                subtitle = "Immediately return to PIN lock screen",
                                onClick = onLockNow,
                                testTag = "settings_lock_now"
                            )
                        }
                    }
                }

                // Cash Flow & Reminders Section
                item(key = "reminders_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppleSectionHeader("Money Received & Reminders")
                        LedgerCard(modifier = Modifier.fillMaxWidth()) {
                            SettingsActionRow(
                                icon = Icons.Rounded.AccountBalanceWallet,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "Money Received History",
                                subtitle = "Transfers from parents, stipends, gifts & refunds",
                                onClick = onOpenMoneyReceived,
                                testTag = "settings_open_money_received"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsActionRow(
                                icon = Icons.Rounded.Repeat,
                                iconTint = MaterialTheme.colorScheme.tertiary,
                                title = "Recurring Bills & Allowance Reminders",
                                subtitle = "Monthly/weekly bills and expected allowances",
                                onClick = onOpenRecurringRules,
                                testTag = "settings_open_recurring"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsSwitchRow(
                                icon = Icons.Rounded.NotificationsActive,
                                iconTint = MaterialTheme.colorScheme.tertiary,
                                title = "Daily Reminder Notifications",
                                subtitle = "Notify once daily when scheduled items are due",
                                checked = state.prefs.recurringRemindersEnabled,
                                enabled = true,
                                onCheckedChange = { enable ->
                                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !RecurringReminderWorker.hasNotificationPermission(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onToggleRecurringReminders(enable)
                                    }
                                },
                                testTag = "settings_recurring_notifications_switch"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsSwitchRow(
                                icon = Icons.Rounded.Autorenew,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "Auto-Rollover Budgets",
                                subtitle = "Copy prior month limits automatically when a new month starts",
                                checked = state.prefs.autoRolloverBudgetsEnabled,
                                enabled = true,
                                onCheckedChange = onToggleAutoRolloverBudgets,
                                testTag = "settings_auto_rollover_budgets_switch"
                            )
                        }
                    }
                }

                // Backup & Export Section
                item(key = "backup_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppleSectionHeader("Encrypted Backup & Export")
                        LedgerCard(modifier = Modifier.fillMaxWidth()) {
                            SettingsActionRow(
                                icon = Icons.Rounded.FileUpload,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "Export Encrypted Backup",
                                subtitle = "AES-256-GCM password-protected JSON snapshot",
                                onClick = { passwordDialogPurpose = PasswordDialogPurpose.EXPORT_BACKUP },
                                testTag = "settings_export_backup"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsActionRow(
                                icon = Icons.Rounded.FileDownload,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "Restore Encrypted Backup",
                                subtitle = "Verify password and replace local data atomically",
                                onClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                testTag = "settings_import_backup"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsActionRow(
                                icon = Icons.Rounded.TableChart,
                                iconTint = MaterialTheme.colorScheme.secondary,
                                title = "Export Transactions CSV",
                                subtitle = "Spreadsheet-ready expenses export",
                                onClick = {
                                    val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                                    exportCsvLauncher.launch("rupeeledger_expenses_$stamp.csv")
                                },
                                testTag = "settings_export_csv"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsActionRow(
                                icon = Icons.Rounded.TableChart,
                                iconTint = MaterialTheme.colorScheme.secondary,
                                title = "Export Money Received CSV",
                                subtitle = "Spreadsheet-ready inflows export",
                                onClick = {
                                    val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                                    exportMoneyReceivedCsvLauncher.launch("rupeeledger_received_$stamp.csv")
                                },
                                testTag = "settings_export_received_csv"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        SquircleIconBadge(
                                            icon = Icons.Rounded.Backup,
                                            tint = MaterialTheme.colorScheme.primary,
                                            contentDescription = null,
                                            size = 36.dp,
                                            cornerRadius = 10.dp,
                                            iconSize = 19.dp
                                        )
                                        Column {
                                            Text("Weekly Auto-Backup", style = MaterialTheme.typography.titleSmall)
                                            val lastLabel = if (state.prefs.lastBackupTimestampMillis > 0L) {
                                                "Last backup: ${LedgerDateFormatter.formatShortDate(state.prefs.lastBackupTimestampMillis)}"
                                            } else {
                                                "Saves encrypted .rlbak weekly via WorkManager"
                                            }
                                            Text(
                                                text = lastLabel,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = state.prefs.weeklyAutoBackupEnabled,
                                        onCheckedChange = onToggleWeeklyAutoBackup,
                                        modifier = Modifier.testTag("settings_weekly_backup_switch")
                                    )
                                }
                                OutlinedButton(
                                    onClick = { autoBackupFolderLauncher.launch(null) },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(8.dp))
                                    Text(
                                        if (state.prefs.autoBackupFolderUri != null) {
                                            "Change Auto-Backup Folder & Passphrase"
                                        } else {
                                            "Choose Backup Folder (SAF)"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 13.dp, bottom = 13.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SquircleIconBadge(
            icon = icon,
            tint = iconTint,
            contentDescription = null,
            size = 36.dp,
            cornerRadius = 10.dp,
            iconSize = 19.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AppleDisclosureChevron()
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            SquircleIconBadge(
                icon = icon,
                tint = iconTint,
                contentDescription = null,
                size = 36.dp,
                cornerRadius = 10.dp,
                iconSize = 19.dp
            )
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupPasswordSheet(
    purpose: PasswordDialogPurpose,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val needsConfirm = purpose != PasswordDialogPurpose.IMPORT_BACKUP
    val valid = password.length >= 6 && (!needsConfirm || password == confirmPassword)

    val title = when (purpose) {
        PasswordDialogPurpose.EXPORT_BACKUP -> "Set Backup Password"
        PasswordDialogPurpose.IMPORT_BACKUP -> "Enter Backup Password"
        PasswordDialogPurpose.WEEKLY_AUTO_BACKUP -> "Set Auto-Backup Passphrase"
        PasswordDialogPurpose.NONE -> ""
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppleSheetHeader(
                title = title,
                subtitle = if (needsConfirm) {
                    "Choose a strong password (at least 6 characters). You will need it to decrypt and restore your backup."
                } else {
                    "Enter the password used to encrypt this backup file."
                }
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (needsConfirm) {
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirm Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    isError = confirmPassword.isNotEmpty() && confirmPassword != password,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    enabled = valid,
                    onClick = { onConfirm(password) },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Continue")
                }
            }
        }
    }
}
