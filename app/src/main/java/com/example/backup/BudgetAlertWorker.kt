package com.example.backup

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.RupeeLedgerApp
import com.example.domain.BudgetCalculator
import com.example.domain.BudgetTargetRecord
import com.example.domain.CategoryInfo
import com.example.domain.ExpenseSpendRecord
import com.example.domain.MoneyFormatter
import com.example.domain.YearMonthKey
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Pure offline local budget threshold (80% / 100%) and month-end summary notifier.
 * Always respects hideNotificationAmounts (default true) and VISIBILITY_PRIVATE.
 */
class BudgetAlertWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? RupeeLedgerApp ?: return Result.success()
        checkAndNotify(applicationContext, app)
        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "rupeeledger_budget_alerts"
        private const val CHANNEL_ID = "rupeeledger_budget_alerts"
        private const val NOTIFICATION_BUDGET_ID = 4301
        private const val NOTIFICATION_MONTH_END_ID = 4302

        fun schedulePeriodic(context: Context) {
            val req = PeriodicWorkRequestBuilder<BudgetAlertWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }

        suspend fun checkAndNotify(context: Context, app: RupeeLedgerApp) {
            if (!RecurringReminderWorker.hasNotificationPermission(context)) return
            val container = app.container
            val prefs = container.preferencesRepository.preferencesFlow.first()

            val now = System.currentTimeMillis()
            val ym = YearMonthKey.fromEpochMillis(now)
            val monthKey = ym.toStorageString()

            if (prefs.budgetAlertsEnabled) {
                val tx = container.ledgerRepository.observeActiveTransactions().first()
                val budgets = container.ledgerRepository.observeAllBudgets().first()
                val cats = container.ledgerRepository.observeAllCategories().first()
                val summary = BudgetCalculator.calculateMonthlySummary(
                    yearMonth = ym,
                    transactions = tx.map {
                        ExpenseSpendRecord(it.id, it.mySharePaise, it.totalAmountPaise, it.categoryId, it.timestampMillis, it.isDeleted)
                    },
                    budgets = budgets.map { BudgetTargetRecord(it.yearMonth, it.categoryId, it.limitPaise) },
                    categories = cats.map { CategoryInfo(it.id, it.name, it.iconKey, it.colorArgb) }
                )
                val overall = summary.overallBudget
                if (overall.limitPaise > 0L) {
                    val threshold = when {
                        overall.percentUsed >= 100 -> 100
                        overall.percentUsed >= 80 -> 80
                        else -> 0
                    }
                    if (threshold > 0) {
                        val alertKey = "${monthKey}_overall_$threshold"
                        if (alertKey !in prefs.alertedBudgetThresholdKeys) {
                            val title = if (prefs.hideNotificationAmounts) {
                                "Monthly budget alert"
                            } else if (threshold >= 100) {
                                "Monthly budget reached (${overall.percentUsed}%)"
                            } else {
                                "Approaching monthly budget (${overall.percentUsed}%)"
                            }
                            val body = if (prefs.hideNotificationAmounts) {
                                "Open RupeeLedger to check your spending limit."
                            } else {
                                "Spent ${MoneyFormatter.formatPaise(overall.spentPaise, trimZeroPaise = true)} of ${MoneyFormatter.formatPaise(overall.limitPaise, trimZeroPaise = true)}."
                            }
                            postPrivateNotification(context, NOTIFICATION_BUDGET_ID, title, body, "Budget update")
                            container.preferencesRepository.markBudgetThresholdAlerted(alertKey)
                        }
                    }
                }
            }

            if (prefs.monthEndSummaryEnabled && prefs.lastMonthSummaryNotified != monthKey) {
                val cal = Calendar.getInstance().apply { timeInMillis = now }
                val day = cal.get(Calendar.DAY_OF_MONTH)
                val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                if (day >= maxDay - 1) {
                    postPrivateNotification(
                        context = context,
                        notificationId = NOTIFICATION_MONTH_END_ID,
                        title = "Your ${ym.displayTitle()} summary is ready",
                        body = "Open RupeeLedger Reports to view or share your monthly card.",
                        publicTitle = "Monthly summary ready"
                    )
                    container.preferencesRepository.markMonthEndSummaryNotified(monthKey)
                }
            }
        }

        private fun postPrivateNotification(
            context: Context,
            notificationId: Int,
            title: String,
            body: String,
            publicTitle: String
        ) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Budget & Summary Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                manager.createNotificationChannel(channel)
            }
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(publicTitle)
                .setContentText("Open RupeeLedger to view details.")
                .build()
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            manager.notify(notificationId, notification)
        }
    }
}
