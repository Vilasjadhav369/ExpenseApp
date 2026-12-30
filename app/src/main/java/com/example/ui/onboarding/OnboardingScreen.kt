package com.example.ui.onboarding

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.backup.AesGcmBackupCrypto
import com.example.backup.BackupService
import com.example.backup.ValidatedBackup
import com.example.backup.VerifiedBackupOutcome
import com.example.backup.WeeklyBackupWorker
import com.example.data.db.AccountTypes
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PreferencesRepository
import com.example.domain.MoneyFormatter
import com.example.domain.YearMonthKey
import com.example.security.PinManager
import com.example.ui.components.LedgerDateFormatter
import com.example.ui.settings.BackupImportPreviewSheet
import com.example.ui.theme.LocalLedgerColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 3-step calm onboarding flow with first-screen recovery protection:
 * 1. Welcome: Protect my ledger (SAF + verified Snapshot #1), Restore my ledger (.rlbak), or Start fresh
 * 2. First monthly budget & wallet opening balances
 * 3. Optional PIN setup or Load Sample Data (all skippable)
 */
@Composable
fun OnboardingScreen(
    repository: LedgerRepository,
    preferencesRepository: PreferencesRepository,
    backupService: BackupService? = null,
    pinManager: PinManager? = null,
    onRequestPinSetup: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ledgerColors = LocalLedgerColors.current

    var step by remember { mutableIntStateOf(0) }
    var nameText by remember { mutableStateOf("") }
    var budgetText by remember { mutableStateOf("") }
    var upiOpeningText by remember { mutableStateOf("") }
    var cashOpeningText by remember { mutableStateOf("") }
    var isWorking by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var protectVerified by remember { mutableStateOf(false) }

    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var pendingProtectFolderUri by remember { mutableStateOf<Uri?>(null) }
    var showRestorePasswordDialog by remember { mutableStateOf(false) }
    var showProtectPasswordDialog by remember { mutableStateOf(false) }
    var pendingRestorePreview by remember { mutableStateOf<ValidatedBackup?>(null) }

    val restoreFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
            showRestorePasswordDialog = true
        }
    }

    val protectFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            pendingProtectFolderUri = uri
            showProtectPasswordDialog = true
        }
    }

    if (showRestorePasswordDialog && pendingRestoreUri != null) {
        OnboardingPassphraseDialog(
            title = "Unlock Backup (.rlbak)",
            subtitle = "Enter the backup password to validate and preview your ledger before restoring.",
            confirmLabel = "Preview",
            minLength = 1,
            onDismiss = {
                showRestorePasswordDialog = false
                pendingRestoreUri = null
            },
            onConfirm = { password ->
                val uri = pendingRestoreUri ?: return@OnboardingPassphraseDialog
                showRestorePasswordDialog = false
                pendingRestoreUri = null
                if (backupService == null) {
                    statusMessage = "Restore service is unavailable."
                    statusIsError = true
                    return@OnboardingPassphraseDialog
                }
                scope.launch {
                    isWorking = true
                    statusMessage = null
                    runCatching {
                        val raw = withContext(Dispatchers.IO) {
                            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                                ?.use { it.readText() }
                                ?: error("Could not read selected backup file.")
                        }
                        withContext(Dispatchers.Default) {
                            backupService.decryptAndValidate(raw, password)
                        }
                    }.onSuccess { validated ->
                        isWorking = false
                        pendingRestorePreview = validated
                    }.onFailure { err ->
                        isWorking = false
                        statusMessage = err.message ?: "Could not decrypt or validate that backup."
                        statusIsError = true
                    }
                }
            }
        )
    }

    if (showProtectPasswordDialog && pendingProtectFolderUri != null) {
        OnboardingPassphraseDialog(
            title = "Protect Your Ledger",
            subtitle = "Choose a ${AesGcmBackupCrypto.MIN_PASSWORD_LENGTH}+ character passphrase. You'll need it to restore after uninstall or on a new phone.",
            confirmLabel = "Save & Verify",
            minLength = AesGcmBackupCrypto.MIN_PASSWORD_LENGTH,
            onDismiss = {
                showProtectPasswordDialog = false
                pendingProtectFolderUri = null
            },
            onConfirm = { passphrase ->
                val uri = pendingProtectFolderUri ?: return@OnboardingPassphraseDialog
                showProtectPasswordDialog = false
                pendingProtectFolderUri = null
                if (backupService == null || pinManager == null || !pinManager.isVaultHealthy) {
                    statusMessage = "Secure credential storage is unavailable on this device."
                    statusIsError = true
                    return@OnboardingPassphraseDialog
                }
                scope.launch {
                    isWorking = true
                    statusMessage = null
                    repository.ensureSeeded()
                    runCatching {
                        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        context.contentResolver.takePersistableUriPermission(uri, flags)
                    }
                    pinManager.saveAutoBackupPassphrase(passphrase)
                    preferencesRepository.setWeeklyAutoBackup(enabled = true, folderUri = uri.toString())
                    WeeklyBackupWorker.scheduleWeekly(context)
                    val outcome = withContext(Dispatchers.IO) {
                        WeeklyBackupWorker.runVerifiedBackup(
                            context = context,
                            backupService = backupService,
                            preferencesRepository = preferencesRepository,
                            folderUriString = uri.toString(),
                            passphrase = passphrase,
                            vaultHealthy = pinManager.isVaultHealthy
                        )
                    }
                    isWorking = false
                    when (outcome) {
                        is VerifiedBackupOutcome.Success -> {
                            protectVerified = true
                            statusMessage = "Backup folder protected & Snapshot #1 verified."
                            statusIsError = false
                        }
                        is VerifiedBackupOutcome.RetryableFailure -> {
                            statusMessage = "Folder saved, verification needs retry: ${outcome.reason}"
                            statusIsError = true
                        }
                        is VerifiedBackupOutcome.ActionNeeded -> {
                            statusMessage = outcome.reason
                            statusIsError = true
                        }
                    }
                }
            }
        )
    }

    pendingRestorePreview?.let { preview ->
        BackupImportPreviewSheet(
            validated = preview,
            onDismiss = { pendingRestorePreview = null },
            onConfirmReplace = {
                val chosen = pendingRestorePreview ?: return@BackupImportPreviewSheet
                pendingRestorePreview = null
                if (backupService == null) return@BackupImportPreviewSheet
                scope.launch {
                    isWorking = true
                    statusMessage = null
                    runCatching {
                        withContext(Dispatchers.Default) {
                            backupService.applyValidatedBackupWithSnapshot(chosen.payload)
                        }
                        preferencesRepository.setOnboardingCompleted(true)
                    }.onSuccess {
                        isWorking = false
                        statusMessage = "Restored ${chosen.summary.transactionCount} expenses (${LedgerDateFormatter.formatShortDate(chosen.summary.exportedAtMillis)})."
                        statusIsError = false
                        onFinish()
                    }.onFailure { err ->
                        isWorking = false
                        statusMessage = err.message ?: "Restore failed. No data was replaced."
                        statusIsError = true
                    }
                }
            }
        )
    }

    suspend fun persistOnboardingData(loadSample: Boolean) {
        repository.ensureSeeded()
        val cleanName = nameText.trim()
        if (cleanName.isNotEmpty()) {
            preferencesRepository.setDisplayName(cleanName)
        }
        if (loadSample) {
            repository.loadSampleData()
        } else {
            val budgetPaise = MoneyFormatter.parseRupeeInputToPaise(budgetText) ?: 0L
            if (budgetPaise > 0L) {
                repository.saveBudget(
                    yearMonth = YearMonthKey.now().toStorageString(),
                    categoryId = null,
                    limitPaise = budgetPaise
                )
            }
            val accounts = repository.observeAllAccounts().first()
            val upiOpening = MoneyFormatter.parseRupeeInputToPaise(upiOpeningText) ?: 0L
            val cashOpening = MoneyFormatter.parseRupeeInputToPaise(cashOpeningText) ?: 0L
            if (upiOpening > 0L) {
                accounts.firstOrNull { it.type == AccountTypes.UPI_BANK }?.let { acc ->
                    repository.updateAccount(acc.copy(openingBalancePaise = upiOpening))
                }
            }
            if (cashOpening > 0L) {
                accounts.firstOrNull { it.type == AccountTypes.CASH }?.let { acc ->
                    repository.updateAccount(acc.copy(openingBalancePaise = cashOpening))
                }
            }
        }
        preferencesRepository.setOnboardingCompleted(true)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { idx ->
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (idx == step) 24.dp else 8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (idx == step) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                        )
                    }
                }
                TextButton(
                    onClick = {
                        scope.launch {
                            isWorking = true
                            preferencesRepository.setOnboardingCompleted(true)
                            isWorking = false
                            onFinish()
                        }
                    },
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
                    Text("Skip")
                }
            }

            Spacer(Modifier.height(16.dp))

            AnimatedContent(
                targetState = step,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
                label = "onboarding_step"
            ) { currentStep ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (statusMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (statusIsError) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (statusIsError) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    when (currentStep) {
                        0 -> {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(76.dp)
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.rupeeledger_monogram_fg),
                                    contentDescription = "RupeeLedger logo",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Text(
                                text = "Calm, offline money tracking",
                                style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "100% private on your phone. Zero ads, zero internet permission, exact Indian Rupee (₹) math.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )

                            if (backupService != null) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, ledgerColors.hairlineBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (protectVerified) Icons.Rounded.VerifiedUser else Icons.Rounded.FolderOpen,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (protectVerified) "Ledger protected" else "Protect my ledger",
                                                    style = MaterialTheme.typography.titleSmall
                                                )
                                                Text(
                                                    text = if (protectVerified) {
                                                        "Verified Snapshot #1 saved. Changes auto-back up safely."
                                                    } else {
                                                        "Pick a folder & passphrase to survive accidental uninstall."
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        FilledTonalButton(
                                            onClick = { protectFolderLauncher.launch(null) },
                                            enabled = !isWorking && pinManager?.isVaultHealthy != false,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("onboarding_protect_ledger_button")
                                        ) {
                                            Text(if (protectVerified) "Change backup folder" else "Protect my ledger")
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = { restoreFileLauncher.launch(arrayOf("application/json", "*/*")) },
                                    enabled = !isWorking,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("onboarding_restore_ledger_button")
                                ) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Restore my ledger (.rlbak)")
                                }
                            }

                            OutlinedTextField(
                                value = nameText,
                                onValueChange = { nameText = it },
                                label = { Text("What should we call you? (Optional)") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_name_input")
                            )
                        }

                        1 -> {
                            Text(
                                text = "Set your starting point",
                                style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Optional — you can always adjust budgets and wallet balances later.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            OutlinedTextField(
                                value = budgetText,
                                onValueChange = { budgetText = it },
                                label = { Text("Monthly budget (₹)") },
                                placeholder = { Text("e.g. 12000") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_budget_input")
                            )
                            OutlinedTextField(
                                value = upiOpeningText,
                                onValueChange = { upiOpeningText = it },
                                label = { Text("UPI / Bank opening balance (₹)") },
                                placeholder = { Text("e.g. 8500") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = cashOpeningText,
                                onValueChange = { cashOpeningText = it },
                                label = { Text("Cash in hand (₹)") },
                                placeholder = { Text("e.g. 1200") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        else -> {
                            Text(
                                text = "Ready when you are",
                                style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Start fresh, preview with sample INR entries, or protect casual access with a PIN lock.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, ledgerColors.hairlineBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Try with sample data", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "Adds realistic INR expenses, a split dinner, ATM transfer, and a savings goal.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            scope.launch {
                                                isWorking = true
                                                persistOnboardingData(loadSample = true)
                                                isWorking = false
                                                onFinish()
                                            }
                                        },
                                        enabled = !isWorking,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("onboarding_load_sample_button")
                                    ) {
                                        Text("Load Sample Data")
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        isWorking = true
                                        persistOnboardingData(loadSample = false)
                                        isWorking = false
                                        onRequestPinSetup()
                                    }
                                },
                                enabled = !isWorking,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("onboarding_setup_pin_button")
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Set up App PIN Lock")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step-- },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text("Back")
                    }
                }
                Button(
                    onClick = {
                        if (step < 2) {
                            step++
                        } else {
                            scope.launch {
                                isWorking = true
                                persistOnboardingData(loadSample = false)
                                isWorking = false
                                onFinish()
                            }
                        }
                    },
                    enabled = !isWorking,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("onboarding_next_button")
                ) {
                    if (step == 2) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Start Fresh", fontWeight = FontWeight.SemiBold)
                    } else {
                        Text(if (step == 0) "Start Fresh" else "Continue", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingPassphraseDialog(
    title: String,
    subtitle: String,
    confirmLabel: String,
    minLength: Int,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_passphrase_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = passphrase.length >= minLength,
                onClick = { onConfirm(passphrase) },
                modifier = Modifier.testTag("onboarding_passphrase_confirm")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
