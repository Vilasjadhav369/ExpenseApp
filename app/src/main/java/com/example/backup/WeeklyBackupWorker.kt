package com.example.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.RupeeLedgerApp
import com.example.data.repository.AutoBackupRunStatus
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class WeeklyBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? RupeeLedgerApp ?: return Result.failure()
        val container = app.container
        val now = System.currentTimeMillis()

        val prefs = container.preferencesRepository.preferencesFlow.first()
        if (!prefs.weeklyAutoBackupEnabled) return Result.success()

        val folderUriStr = prefs.autoBackupFolderUri
        if (folderUriStr.isNullOrBlank()) {
            container.preferencesRepository.recordAutoBackupResult(
                timestampMillis = now,
                status = AutoBackupRunStatus.FAILED,
                errorMessage = "No backup folder selected."
            )
            return Result.failure()
        }

        if (!container.pinManager.isVaultHealthy) {
            container.preferencesRepository.recordAutoBackupResult(
                timestampMillis = now,
                status = AutoBackupRunStatus.FAILED,
                errorMessage = "Secure credential vault is unavailable."
            )
            return Result.failure()
        }

        val passphrase = container.pinManager.getAutoBackupPassphrase()
        if (passphrase.isNullOrBlank() || passphrase.length < AesGcmBackupCrypto.MIN_PASSWORD_LENGTH) {
            container.preferencesRepository.recordAutoBackupResult(
                timestampMillis = now,
                status = AutoBackupRunStatus.FAILED,
                errorMessage = "Auto-backup passphrase is missing or under ${AesGcmBackupCrypto.MIN_PASSWORD_LENGTH} characters. Re-select your backup folder."
            )
            return Result.failure()
        }

        return try {
            val treeUri = Uri.parse(folderUriStr)
            val folder = DocumentFile.fromTreeUri(applicationContext, treeUri)
            if (folder == null) {
                container.preferencesRepository.recordAutoBackupResult(
                    timestampMillis = now,
                    status = AutoBackupRunStatus.RETRYING,
                    errorMessage = "Backup folder temporarily unreachable."
                )
                return Result.retry()
            }
            if (!folder.canWrite()) {
                container.preferencesRepository.recordAutoBackupResult(
                    timestampMillis = now,
                    status = AutoBackupRunStatus.FAILED,
                    errorMessage = "Write permission to backup folder was revoked. Re-select folder."
                )
                return Result.failure()
            }

            val encryptedJson = container.backupService.exportEncryptedJson(passphrase)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(now))
            val fileName = "$BACKUP_FILE_PREFIX$stamp$BACKUP_FILE_SUFFIX"
            val doc = folder.createFile("application/json", fileName)
            if (doc == null) {
                container.preferencesRepository.recordAutoBackupResult(
                    timestampMillis = now,
                    status = AutoBackupRunStatus.RETRYING,
                    errorMessage = "Could not create backup file in selected folder."
                )
                return Result.retry()
            }

            val outStream = applicationContext.contentResolver.openOutputStream(doc.uri)
            if (outStream == null) {
                container.preferencesRepository.recordAutoBackupResult(
                    timestampMillis = now,
                    status = AutoBackupRunStatus.RETRYING,
                    errorMessage = "Could not open output stream for backup file."
                )
                return Result.retry()
            }
            outStream.use { out ->
                out.write(encryptedJson.toByteArray(Charsets.UTF_8))
                out.flush()
            }

            val prunedCount = pruneOldBackups(folder, MAX_RETAINED_BACKUPS)
            container.preferencesRepository.recordAutoBackupResult(
                timestampMillis = now,
                status = AutoBackupRunStatus.SUCCESS,
                errorMessage = null,
                prunedCount = prunedCount
            )
            Result.success()
        } catch (e: Exception) {
            container.preferencesRepository.recordAutoBackupResult(
                timestampMillis = now,
                status = AutoBackupRunStatus.RETRYING,
                errorMessage = e.message ?: "Unexpected error during weekly backup."
            )
            Result.retry()
        }
    }

    private fun pruneOldBackups(folder: DocumentFile, keepLatest: Int): Int {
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
            if (runCatching { stale.delete() }.getOrDefault(false)) {
                deleted++
            }
        }
        return deleted
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "rupeeledger_weekly_saf_backup"
        const val BACKUP_FILE_PREFIX = "rupeeledger_autobackup_"
        const val BACKUP_FILE_SUFFIX = ".rlbak"
        const val MAX_RETAINED_BACKUPS = 8

        fun scheduleWeekly(context: Context) {
            val request = PeriodicWorkRequestBuilder<WeeklyBackupWorker>(
                7, TimeUnit.DAYS
            ).build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancelWeekly(context: Context) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
