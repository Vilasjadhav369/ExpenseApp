package com.example.ui.settings

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.RupeeLedgerDatabase
import com.example.data.repository.DataHealthStats
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PreferencesRepository
import com.example.security.PinManager
import com.example.security.VaultHealthState
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.AppleSectionHeader
import com.example.ui.components.LedgerCard
import com.example.ui.components.LedgerDateFormatter
import kotlinx.coroutines.flow.first

/**
 * Transparent offline storage & security health view.
 * Clearly discloses that the local Room DB is unencrypted and the PIN is a casual in-app gate.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataHealthScreen(
    repository: LedgerRepository,
    preferencesRepository: PreferencesRepository,
    pinManager: PinManager,
    onBack: () -> Unit,
    onOpenSettingsBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var stats by remember { mutableStateOf(DataHealthStats()) }
    var dbSizeBytes by remember { mutableLongStateOf(0L) }
    var lastBackupAt by remember { mutableStateOf<Long?>(null) }
    var lastBackupStatus by remember { mutableStateOf("Never backed up") }
    val vaultHealth = remember { pinManager.vaultHealth }

    LaunchedEffect(Unit) {
        stats = repository.getDataHealthStats()
        val dbFile = context.getDatabasePath(RupeeLedgerDatabase.DB_NAME)
        val walFile = context.getDatabasePath("${RupeeLedgerDatabase.DB_NAME}-wal")
        dbSizeBytes = (dbFile?.length() ?: 0L) + (walFile?.length() ?: 0L)
        val prefs = preferencesRepository.preferencesFlow.first()
        lastBackupAt = prefs.lastVerifiedBackupTimestampMillis.takeIf { it > 0L }
            ?: prefs.lastBackupTimestampMillis.takeIf { it > 0L }
        lastBackupStatus = when {
            prefs.lastAutoBackupStatus == com.example.data.repository.AutoBackupRunStatus.BACKING_UP ->
                "Backing up & verifying..."
            prefs.lastAutoBackupStatus == com.example.data.repository.AutoBackupRunStatus.FAILED ->
                prefs.lastAutoBackupError?.takeIf { it.isNotBlank() } ?: "Action needed"
            prefs.lastAutoBackupStatus == com.example.data.repository.AutoBackupRunStatus.RETRYING ->
                "Auto-backup retrying"
            prefs.hasPendingBackupChanges && lastBackupAt != null ->
                "Pending changes since last verified backup"
            prefs.lastAutoBackupStatus == com.example.data.repository.AutoBackupRunStatus.SUCCESS ->
                "Last auto-backup verified"
            else ->
                "Encrypted export available in Settings"
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Data Health") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("data_health_back")) {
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
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "storage_disclosure") {
                    LedgerCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Honest Local Security Summary", style = MaterialTheme.typography.titleSmall)
                            }
                            Text(
                                text = "RupeeLedger has zero internet permission and stores your records only on this device. " +
                                    "The local Room database is unencrypted at rest; the App PIN provides casual in-app access protection. " +
                                    "Android's Keep app data prompt (hasFragileUserData) is enabled as an extra safeguard, but is not guaranteed on all OEMs or device loss — keep verified AES-256-GCM .rlbak backups in a user-chosen folder and save a second copy off this phone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item(key = "vault_backup_status") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppleSectionHeader("Protection & Backup")
                        LedgerCard(modifier = Modifier.fillMaxWidth()) {
                            HealthRow(
                                icon = if (vaultHealth is VaultHealthState.Healthy) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                                label = "Keystore Vault",
                                value = if (vaultHealth is VaultHealthState.Healthy) "Healthy" else "Degraded",
                                tint = if (vaultHealth is VaultHealthState.Healthy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                            AppleInsetDivider(startIndent = 52.dp)
                            HealthRow(
                                icon = Icons.Rounded.Backup,
                                label = "Last Auto-Backup",
                                value = lastBackupAt?.let { LedgerDateFormatter.formatDateTime12h(it) } ?: "Not run yet",
                                subtitle = lastBackupStatus
                            )
                            AppleInsetDivider(startIndent = 52.dp)
                            HealthRow(
                                icon = Icons.Rounded.Storage,
                                label = "Local Database Size",
                                value = Formatter.formatShortFileSize(context, dbSizeBytes)
                            )
                        }
                    }
                }

                item(key = "table_counts") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppleSectionHeader("Stored Records")
                        LedgerCard(modifier = Modifier.fillMaxWidth()) {
                            CountRow("Active Expenses", stats.transactionCount)
                            AppleInsetDivider()
                            CountRow("Money Received", stats.moneyReceivedCount)
                            AppleInsetDivider()
                            CountRow("Wallets & Accounts", stats.accountCount)
                            AppleInsetDivider()
                            CountRow("Internal Transfers", stats.transferCount)
                            AppleInsetDivider()
                            CountRow("People & Splits", stats.peopleCount)
                            AppleInsetDivider()
                            CountRow("Ledger Entries", stats.ledgerEntryCount)
                            AppleInsetDivider()
                            CountRow("Budgets", stats.budgetCount)
                            AppleInsetDivider()
                            CountRow("Savings Goals", stats.savingsGoalCount)
                            AppleInsetDivider()
                            CountRow("Recurring Rules", stats.recurringRuleCount)
                        }
                    }
                }

                item(key = "backup_action") {
                    Button(
                        onClick = onOpenSettingsBackup,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("data_health_backup_button")
                    ) {
                        Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open Encrypted Backup Settings")
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    subtitle: String? = null,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CountRow(label: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(count.toString(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    }
}
