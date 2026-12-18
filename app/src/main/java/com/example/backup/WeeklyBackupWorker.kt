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

        val prefs = container.preferencesRepository.preferencesFlow.first()
        if (!prefs.weeklyAutoBackupEnabled) return Result.success()

        val folderUriStr = prefs.autoBackupFolderUri ?: return Result.failure()
        val passphrase = container.pinManager.getAutoBackupPassphrase() ?: return Result.failure()

        return try {
            val treeUri = Uri.parse(folderUriStr)
            val folder = DocumentFile.fromTreeUri(applicationContext, treeUri)
                ?: return Result.retry()
            if (!folder.canWrite()) return Result.failure()

            val encryptedJson = container.backupService.exportEncryptedJson(passphrase)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val fileName = "rupeeledger_autobackup_$stamp.rlbak"
            val doc = folder.createFile("application/json", fileName)
                ?: return Result.retry()

            applicationContext.contentResolver.openOutputStream(doc.uri)?.use { out ->
                out.write(encryptedJson.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return Result.retry()

            container.preferencesRepository.recordLastBackupTimestamp(System.currentTimeMillis())
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "rupeeledger_weekly_saf_backup"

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
