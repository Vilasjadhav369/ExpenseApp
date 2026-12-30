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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.backup.AesGcmBackupCrypto
import com.example.backup.RecurringReminderWorker
import com.example.backup.ValidatedBackup
import com.example.backup.WeeklyBackupWorker
import com.example.data.repository.AutoBackupRunStatus
import com.example.security.VaultHealthState
import com.example.ui.components.AppleDisclosureChevron
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.AppleLargeTitleHeader
import com.example.ui.components.AppleSectionHeader
import com.example.ui.components.AppleSheetHeader
import com.example.ui.components.CupertinoSegmentedControl
import com.example.ui.components.LedgerCard
import com.example.ui.components.LedgerDateFormatter
import com.example.ui.components.SquircleIconBadge
import com.example.ui.security.SensitiveClipboardHelper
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
    onToggleHideNotificationAmounts: (Boolean) -> Unit = {},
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
    onConfirmPendingBackupImport: () -> Unit = {},
    onCancelPendingBackupImport: () -> Unit = {},
    onRestorePreImportSnapshot: () -> Unit = {},
    onExportCsv: (Uri) -> Unit,
    onExportMoneyReceivedCsv: (Uri) -> Unit,
    onAutoBackupFolderSelected: (Uri, String) -> Unit,
    onToggleWeeklyAutoBackup: (Boolean) -> Unit,
    onRunBackupNow: () -> Unit = {},
    onToggleAutoRolloverBudgets: (Boolean) -> Unit = {},
    onToggleDynamicColor: (Boolean) -> Unit = {},
    onToggleBudgetAlerts: (Boolean) -> Unit = {},
    onToggleMonthEndSummary: (Boolean) -> Unit = {},
    onOpenWallets: () -> Unit = {},
    onOpenDataHealth: () -> Unit = {},
    onReplayOnboarding: () -> Unit = {}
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
        if (uri != null && pendingPassword.length >= AesGcmBackupCrypto.MIN_PASSWORD_LENGTH) {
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

    state.pendingImportPreview?.let { preview ->
        BackupImportPreviewSheet(
            validated = preview,
            onDismiss = onCancelPendingBackupImport,
            onConfirmReplace = onConfirmPendingBackupImport
        )
    }

    state.newlyGeneratedRecoveryCode?.let { newCode ->
        var copied by remember(newCode) { mutableStateOf(false) }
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
                    OutlinedButton(onClick = {
                        SensitiveClipboardHelper.copySensitive(context, "RupeeLedger Recovery Code", newCode)
                        copied = true
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (copied) "Copied (clears in 60s)" else "Copy Code")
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

                if (state.vaultHealth is VaultHealthState.Degraded) {
                    item(key = "vault_warning_banner") {
                        LedgerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_vault_warning_banner"),
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = "Vault warning",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Secure Credential Storage Degraded",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        text = "EncryptedSharedPreferences is unavailable (${state.vaultHealth.reason}). Auto-backup passphrase storage is disabled rather than falling back to plaintext.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.statusMessage != null || state.canRestorePreImportSnapshot) {
                    item(key = "status_banner") {
                        LedgerCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = if (state.isError) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            }
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (state.statusMessage != null) {
                                    Text(
                                        text = state.statusMessage,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (state.isError) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        }
                                    )
                                } else if (state.canRestorePreImportSnapshot) {
                                    Text(
                                        text = "A 7-day pre-import safety snapshot is saved on this device.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                if (state.canRestorePreImportSnapshot) {
                                    OutlinedButton(
                                        onClick = onRestorePreImportSnapshot,
                                        modifier = Modifier.testTag("settings_restore_pre_import_button")
                                    ) {
                                        Text("Restore Previous Data (Undo)")
                                    }
                                }
                            }
                        }
                    }
                }

                // Appearance Section (System Default + Material You Option)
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
                                    items = listOf(AppThemeMode.SYSTEM, AppThemeMode.LIGHT, AppThemeMode.DARK),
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
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                AppleInsetDivider(startIndent = 16.dp)
                                SettingsSwitchRow(
                                    icon = Icons.Rounded.Autorenew,
                                    iconTint = MaterialTheme.colorScheme.primary,
                                    title = "Material You (Dynamic Color)",
                                    subtitle = "Adapt accent palette to your wallpaper (Android 12+)",
                                    checked = state.prefs.dynamicColorEnabled,
                                    enabled = true,
                                    onCheckedChange = onToggleDynamicColor,
                                    testTag = "settings_dynamic_color_switch"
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
                                subtitle = "Casual in-app access gate (salted PBKDF2 hash)",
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
                                subtitle = "Block screenshots and hide preview in Recents (default ON)",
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
                            Text(
                                text = "Privacy note: RupeeLedger has zero internet permission and stores data strictly on this device. PIN/biometric lock guards casual in-app access; the local Room database is not encrypted at rest. Use encrypted .rlbak backups for encrypted exports.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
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
                                title = "Wallets & Transfers",
                                subtitle = "Cash, UPI / Bank, Card balances & internal transfers",
                                onClick = onOpenWallets,
                                testTag = "settings_open_wallets"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsActionRow(
                                icon = Icons.Rounded.Security,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "Data Health & Storage",
                                subtitle = "DB size, record counts, vault health & security summary",
                                onClick = onOpenDataHealth,
                                testTag = "settings_open_data_health"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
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
                                icon = Icons.Rounded.VisibilityOff,
                                iconTint = MaterialTheme.colorScheme.secondary,
                                title = "Hide Amounts in Notifications",
                                subtitle = "Keep rupee amounts and item names private on lock screen",
                                checked = state.prefs.hideNotificationAmounts,
                                enabled = true,
                                onCheckedChange = onToggleHideNotificationAmounts,
                                testTag = "settings_hide_notification_amounts_switch"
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
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsSwitchRow(
                                icon = Icons.Rounded.NotificationsActive,
                                iconTint = MaterialTheme.colorScheme.tertiary,
                                title = "Budget Alerts (80% & 100%)",
                                subtitle = "Local alert when monthly spending crosses thresholds",
                                checked = state.prefs.budgetAlertsEnabled,
                                enabled = true,
                                onCheckedChange = onToggleBudgetAlerts,
                                testTag = "settings_budget_alerts_switch"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsSwitchRow(
                                icon = Icons.Rounded.NotificationsActive,
                                iconTint = MaterialTheme.colorScheme.secondary,
                                title = "Month-End Summary Alert",
                                subtitle = "Gentle reminder to view your monthly report card",
                                checked = state.prefs.monthEndSummaryEnabled,
                                enabled = true,
                                onCheckedChange = onToggleMonthEndSummary,
                                testTag = "settings_month_end_summary_switch"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsActionRow(
                                icon = Icons.Rounded.Autorenew,
                                iconTint = MaterialTheme.colorScheme.secondary,
                                title = "Replay Welcome Guide",
                                subtitle = "Show the 3-step onboarding flow again",
                                onClick = onReplayOnboarding,
                                testTag = "settings_replay_onboarding"
                            )
                        }
                    }
                }

                // Backup & Export Section
                item(key = "backup_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppleSectionHeader("Backup & Recovery")
                        LedgerCard(modifier = Modifier.fillMaxWidth()) {
                            SettingsActionRow(
                                icon = Icons.Rounded.FileUpload,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "Export Second Copy (.rlbak)",
                                subtitle = "Save off-device (Drive/PC) to survive phone loss · min 10-char password",
                                onClick = { passwordDialogPurpose = PasswordDialogPurpose.EXPORT_BACKUP },
                                testTag = "settings_export_backup"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsActionRow(
                                icon = Icons.Rounded.FileDownload,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "Restore Encrypted Backup",
                                subtitle = "Validate, preview counts, and snapshot current data first",
                                onClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                testTag = "settings_import_backup"
                            )
                            AppleInsetDivider(startIndent = 64.dp)
                            SettingsActionRow(
                                icon = Icons.Rounded.TableChart,
                                iconTint = MaterialTheme.colorScheme.secondary,
                                title = "Export Transactions CSV",
                                subtitle = "Formula-safe spreadsheet expenses export",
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
                                subtitle = "Formula-safe spreadsheet inflows export",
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
                                            Text("Auto-Backup & Verification", style = MaterialTheme.typography.titleSmall)
                                            val verifiedTs = state.prefs.lastVerifiedBackupTimestampMillis
                                                .takeIf { it > 0L } ?: state.prefs.lastBackupTimestampMillis
                                            val lastLabel = when {
                                                state.prefs.lastAutoBackupStatus == AutoBackupRunStatus.BACKING_UP ->
                                                    "Backing up & verifying..."
                                                state.prefs.hasPendingBackupChanges && verifiedTs > 0L ->
                                                    "Pending changes · last verified ${LedgerDateFormatter.formatShortDate(verifiedTs)}"
                                                verifiedTs > 0L ->
                                                    "Verified ${LedgerDateFormatter.formatShortDate(verifiedTs)} · keeps latest ${WeeklyBackupWorker.MAX_RETAINED_BACKUPS}"
                                                else ->
                                                    "Not verified yet · saves encrypted .rlbak (keeps latest ${WeeklyBackupWorker.MAX_RETAINED_BACKUPS})"
                                            }
                                            Text(
                                                text = lastLabel,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (state.prefs.hasPendingBackupChanges) {
                                                    MaterialTheme.colorScheme.tertiary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.testTag("settings_backup_status_text")
                                            )
                                            when (state.prefs.lastAutoBackupStatus) {
                                                AutoBackupRunStatus.FAILED -> {
                                                    Text(
                                                        text = "Action needed: ${state.prefs.lastAutoBackupError ?: "Check folder permissions."}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.testTag("settings_autobackup_status_error")
                                                    )
                                                }
                                                AutoBackupRunStatus.RETRYING -> {
                                                    Text(
                                                        text = "Retrying: ${state.prefs.lastAutoBackupError ?: "Backup folder busy."}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.tertiary
                                                    )
                                                }
                                                AutoBackupRunStatus.SUCCESS -> {
                                                    if (state.prefs.lastAutoBackupPrunedCount > 0) {
                                                        Text(
                                                            text = "Pruned ${state.prefs.lastAutoBackupPrunedCount} old verified snapshot(s).",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                AutoBackupRunStatus.BACKING_UP,
                                                AutoBackupRunStatus.NEVER -> Unit
                                            }
                                        }
                                    }
                                    Switch(
                                        checked = state.prefs.weeklyAutoBackupEnabled,
                                        onCheckedChange = onToggleWeeklyAutoBackup,
                                        modifier = Modifier.testTag("settings_weekly_backup_switch")
                                    )
                                }
                                if (state.prefs.autoBackupFolderUri != null && state.hasAutoBackupPassphrase) {
                                    Button(
                                        onClick = onRunBackupNow,
                                        enabled = !state.isBusy && state.vaultHealth is VaultHealthState.Healthy,
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("settings_backup_now_button")
                                    ) {
                                        Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(8.dp))
                                        Text("Back up now & verify")
                                    }
                                }
                                OutlinedButton(
                                    onClick = { autoBackupFolderLauncher.launch(null) },
                                    enabled = state.vaultHealth is VaultHealthState.Healthy,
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
                                Text(
                                    text = "Note: Phone-folder backups protect against accidental uninstall. Save a second copy off this device to protect against phone loss or damage.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
fun BackupImportPreviewSheet(
    validated: ValidatedBackup,
    onDismiss: () -> Unit,
    onConfirmReplace: () -> Unit
) {
    val summary = validated.summary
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
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("backup_import_preview_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppleSheetHeader(
                title = "Confirm Backup Restore",
                subtitle = "Backup validated (schema v${summary.schemaVersion}, exported ${LedgerDateFormatter.formatShortDate(summary.exportedAtMillis)})."
            )

            LedgerCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PreviewStatRow("Categories", summary.categoryCount.toString())
                    PreviewStatRow("Expenses", "${summary.activeTransactionCount} active (${summary.transactionCount} total)")
                    PreviewStatRow("People & IOUs", "${summary.peopleCount} people · ${summary.ledgerEntryCount} entries")
                    PreviewStatRow("Money Received", summary.moneyReceivedCount.toString())
                    PreviewStatRow("Budgets", summary.budgetCount.toString())
                    PreviewStatRow("Recurring Rules", summary.recurringRuleCount.toString())
                    if (summary.earliestActivityMillis != null && summary.latestActivityMillis != null) {
                        PreviewStatRow(
                            "Date Span",
                            "${LedgerDateFormatter.formatShortDate(summary.earliestActivityMillis)} – ${LedgerDateFormatter.formatShortDate(summary.latestActivityMillis)}"
                        )
                    }
                }
            }

            Text(
                text = "Confirming will atomically replace your current local data. A safety snapshot of your current data will be kept so you can undo immediately after restoring.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("backup_import_cancel_button")
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = onConfirmReplace,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("backup_import_confirm_button")
                ) {
                    Text("Replace Data")
                }
            }
        }
    }
}

@Composable
private fun PreviewStatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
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
    val minLength = if (needsConfirm) {
        AesGcmBackupCrypto.MIN_PASSWORD_LENGTH
    } else {
        AesGcmBackupCrypto.LEGACY_MIN_PASSWORD_LENGTH
    }
    val valid = password.length >= minLength && (!needsConfirm || password == confirmPassword)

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
                    "Choose a strong password (at least $minLength characters). You will need it to decrypt and restore your backup."
                } else {
                    "Enter the password used to encrypt this backup file (legacy 6+ char backups supported)."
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
