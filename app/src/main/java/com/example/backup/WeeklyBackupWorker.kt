package com.example.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.RupeeLedgerApp
import com.example.data.repository.AutoBackupRunStatus
import com.example.data.repository.PreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class VerifiedBackupOutcome {
    data class Success(
        val timestampMillis: Long,
        val fileName: String,
        val summary: BackupImportSummary,
        val prunedCount: Int
    ) : VerifiedBackupOutcome()

    data class RetryableFailure(val reason: String) : VerifiedBackupOutcome()
    data class ActionNeeded(val reason: String) : VerifiedBackupOutcome()
}

class WeeklyBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? RupeeLedgerApp ?: return Result.failure()
        val container = app.container
        val prefs = container.preferencesRepository.preferencesFlow.first()
        if (!prefs.weeklyAutoBackupEnabled) return Result.success()

        val outcome = runVerifiedBackup(
            context = applicationContext,
            backupService = container.backupService,
            preferencesRepository = container.preferencesRepository,
            folderUriString = prefs.autoBackupFolderUri,
            passphrase = if (container.pinManager.isVaultHealthy) {
                container.pinManager.getAutoBackupPassphrase()
            } else {
                null
            },
            vaultHealthy = container.pinManager.isVaultHealthy
        )

        return when (outcome) {
            is VerifiedBackupOutcome.Success -> Result.success()
            is VerifiedBackupOutcome.RetryableFailure -> Result.retry()
            is VerifiedBackupOutcome.ActionNeeded -> Result.failure()
        }
    }

    companion object {
        private const val UNIQUE_WEEKLY_WORK_NAME = "rupeeledger_weekly_saf_backup"
        private const val UNIQUE_DEBOUNCED_WORK_NAME = "rupeeledger_debounced_saf_backup"
        private const val DEBOUNCE_SECONDS = 30L
        const val BACKUP_FILE_PREFIX = "rupeeledger_autobackup_"
        const val BACKUP_FILE_SUFFIX = ".rlbak"
        const val MAX_RETAINED_BACKUPS = 8

        private val backupMutex = Mutex()

        /**
         * Serialized write -> re-open -> decrypt -> validate -> prune pipeline.
         * Never marks SUCCESS or prunes older valid snapshots unless the newly written
         * backup file can be read back from disk, decrypted, and semantically validated.
         */
        suspend fun runVerifiedBackup(
            context: Context,
            backupService: BackupService,
            preferencesRepository: PreferencesRepository,
            folderUriString: String?,
            passphrase: String?,
            vaultHealthy: Boolean,
            nowMillis: Long = System.currentTimeMillis()
        ): VerifiedBackupOutcome = backupMutex.withLock {
            if (folderUriString.isNullOrBlank()) {
                val msg = "No backup folder selected."
                preferencesRepository.recordAutoBackupResult(nowMillis, AutoBackupRunStatus.FAILED, msg)
                return VerifiedBackupOutcome.ActionNeeded(msg)
            }
            if (!vaultHealthy) {
                val msg = "Secure credential vault is unavailable."
                preferencesRepository.recordAutoBackupResult(nowMillis, AutoBackupRunStatus.FAILED, msg)
                return VerifiedBackupOutcome.ActionNeeded(msg)
            }
            if (passphrase.isNullOrBlank() || passphrase.length < AesGcmBackupCrypto.MIN_PASSWORD_LENGTH) {
                val msg = "Auto-backup passphrase is missing or under ${AesGcmBackupCrypto.MIN_PASSWORD_LENGTH} characters. Re-select your backup folder."
                preferencesRepository.recordAutoBackupResult(nowMillis, AutoBackupRunStatus.FAILED, msg)
                return VerifiedBackupOutcome.ActionNeeded(msg)
            }

            preferencesRepository.recordAutoBackupResult(nowMillis, AutoBackupRunStatus.BACKING_UP)

            var createdDoc: DocumentFile? = null
            try {
                val treeUri = Uri.parse(folderUriString)
                val folder = DocumentFile.fromTreeUri(context, treeUri)
                if (folder == null || !folder.exists()) {
                    val msg = "Backup folder was moved or is temporarily unreachable."
                    preferencesRepository.recordAutoBackupResult(nowMillis, AutoBackupRunStatus.RETRYING, msg)
                    return VerifiedBackupOutcome.RetryableFailure(msg)
                }
                if (!folder.canWrite()) {
                    val msg = "Write permission to backup folder was revoked. Re-select folder."
                    preferencesRepository.recordAutoBackupResult(nowMillis, AutoBackupRunStatus.FAILED, msg)
                    return VerifiedBackupOutcome.ActionNeeded(msg)
                }

                val encryptedJson = backupService.exportEncryptedJson(passphrase)
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(nowMillis))
                val fileName = "$BACKUP_FILE_PREFIX$stamp$BACKUP_FILE_SUFFIX"
                val doc = folder.createFile("application/json", fileName)
                if (doc == null) {
                    val msg = "Could not create backup file in selected folder (check free storage)."
                    preferencesRepository.recordAutoBackupResult(nowMillis, AutoBackupRunStatus.RETRYING, msg)
                    return VerifiedBackupOutcome.RetryableFailure(msg)
                }
                createdDoc = doc

                val outStream = context.contentResolver.openOutputStream(doc.uri)
                if (outStream == null) {
                    runCatching { doc.delete() }
                    val msg = "Could not open output stream for backup file."
                    preferencesRepository.recordAutoBackupResult(nowMillis, AutoBackupRunStatus.RETRYING, msg)
                    return VerifiedBackupOutcome.RetryableFailure(msg)
                }
                outStream.use { out ->
                    out.write(encryptedJson.toByteArray(Charsets.UTF_8))
                    out.flush()
                }

                // Mandatory read-back verification before marking SUCCESS or pruning older backups.
                val readBack = context.contentResolver.openInputStream(doc.uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    ?: error("Backup verification failed: could not re-open written file.")

                val validated = backupService.decryptAndValidate(readBack, passphrase)

                val prunedCount = pruneOldBackups(folder, MAX_RETAINED_BACKUPS, protectedFileName = fileName)
                preferencesRepository.recordAutoBackupResult(
                    timestampMillis = nowMillis,
                    status = AutoBackupRunStatus.SUCCESS,
                    errorMessage = null,
                    prunedCount = prunedCount,
                    verified = true
                )
                return VerifiedBackupOutcome.Success(
                    timestampMillis = nowMillis,
                    fileName = fileName,
                    summary = validated.summary,
                    prunedCount = prunedCount
                )
            } catch (e: Exception) {
                // Remove partial/corrupted file so it never replaces valid retained copies.
                createdDoc?.let { runCatching { it.delete() } }
                val msg = e.message ?: "Backup write or verification failed."
                preferencesRepository.recordAutoBackupResult(nowMillis, AutoBackupRunStatus.RETRYING, msg)
                return VerifiedBackupOutcome.RetryableFailure(msg)
            }
        }

        internal fun pruneOldBackups(
            folder: DocumentFile,
            keepLatest: Int,
            protectedFileName: String? = null
        ): Int {
            val autoBackups = runCatching {
                folder.listFiles()
                    .filter { doc ->
                        val name = doc.name ?: return@filter false
                        doc.isFile && name.startsWith(BACKUP_FILE_PREFIX) && name.endsWith(BACKUP_FILE_SUFFIX)
                    }
                    .sortedWith(
                        compareByDescending<DocumentFile> { it.name.orEmpty() }
                            .thenByDescending { it.lastModified() }
                    )
            }.getOrDefault(emptyList())

            if (autoBackups.size <= keepLatest) return 0
            var deleted = 0
            autoBackups.drop(keepLatest).forEach { stale ->
                if (protectedFileName != null && stale.name == protectedFileName) return@forEach
                if (runCatching { stale.delete() }.getOrDefault(false)) {
                    deleted++
                }
            }
            return deleted
        }

        fun scheduleWeekly(context: Context) {
            val request = PeriodicWorkRequestBuilder<WeeklyBackupWorker>(
                7, TimeUnit.DAYS
            ).build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WEEKLY_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun enqueueDebounced(context: Context) {
            val request = OneTimeWorkRequestBuilder<WeeklyBackupWorker>()
                .setInitialDelay(DEBOUNCE_SECONDS, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_DEBOUNCED_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancelWeekly(context: Context) {
            val wm = WorkManager.getInstance(context.applicationContext)
            wm.cancelUniqueWork(UNIQUE_WEEKLY_WORK_NAME)
            wm.cancelUniqueWork(UNIQUE_DEBOUNCED_WORK_NAME)
        }
    }
}
