package com.example.backup

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.RupeeLedgerApp
import com.example.domain.MoneyFormatter
import com.example.domain.RecurringRuleType
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Play-compliant daily WorkManager check that notifies the user when recurring expenses
 * or expected monthly allowances are due, without exact-alarm or foreground-service overhead.
 * Hides rupee amounts and sensitive titles by default and marks notifications VISIBILITY_PRIVATE.
 */
class RecurringReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? RupeeLedgerApp ?: return Result.success()
        val container = app.container

        val prefs = container.preferencesRepository.preferencesFlow.first()
        if (!prefs.recurringRemindersEnabled) return Result.success()

        if (!hasNotificationPermission(applicationContext)) return Result.success()

        val dueRules = container.ledgerRepository.getDueRecurringRulesSync(System.currentTimeMillis())
        if (dueRules.isEmpty()) return Result.success()

        ensureNotificationChannel(applicationContext)

        val hideDetails = prefs.hideNotificationAmounts
        val publicTitle = if (dueRules.size == 1) "1 recurring reminder due" else "${dueRules.size} recurring reminders due"
        val publicBody = "Open RupeeLedger to review and log."

        val title = if (hideDetails) {
            publicTitle
        } else if (dueRules.size == 1) {
            val rule = dueRules.first()
            val prefix = if (RecurringRuleType.fromStorage(rule.ruleType) == RecurringRuleType.MONEY_RECEIVED) {
                "Allowance due"
            } else {
                "Expense due"
            }
            "$prefix: ${rule.title}"
        } else {
            "${dueRules.size} recurring items due"
        }

        val body = if (hideDetails) {
            publicBody
        } else if (dueRules.size == 1) {
            val rule = dueRules.first()
            "Tap RupeeLedger to log ${MoneyFormatter.formatPaise(rule.amountPaise, trimZeroPaise = true)} or skip."
        } else {
            val names = dueRules.take(2).joinToString(", ") { it.title }
            val extra = if (dueRules.size > 2) " +${dueRules.size - 2} more" else ""
            "$names$extra ready to log in RupeeLedger."
        }

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getActivity(applicationContext, 0, openIntent, pendingFlags)

        val publicVersion = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(publicTitle)
            .setContentText(publicBody)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.notify(NOTIFICATION_ID, notification)

        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "rupeeledger_daily_recurring_reminders"
        private const val CHANNEL_ID = "rupeeledger_recurring_reminders"
        private const val NOTIFICATION_ID = 4201

        fun hasNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Recurring & Allowance Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Daily reminders for due recurring bills and expected monthly allowances."
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
                }
                manager.createNotificationChannel(channel)
            }
        }

        fun scheduleDaily(context: Context) {
            ensureNotificationChannel(context)
            val request = PeriodicWorkRequestBuilder<RecurringReminderWorker>(
                24, TimeUnit.HOURS
            ).build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancelDaily(context: Context) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
