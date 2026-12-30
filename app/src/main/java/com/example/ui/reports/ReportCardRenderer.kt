package com.example.ui.reports

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.example.domain.MoneyFormatter
import java.io.File
import java.io.FileOutputStream

data class ReportCardData(
    val monthTitle: String,
    val totalSpentPaise: Long,
    val totalReceivedPaise: Long,
    val budgetLimitPaise: Long,
    val savingsRatePercent: Int,
    val topCategoryName: String,
    val topCategorySpentPaise: Long,
    val zeroSpendDays: Int,
    val bestStreakDays: Int
)

/**
 * Renders a calm, screenshot-worthy emerald Monthly Report Card PNG offscreen
 * and shares it offline via FileProvider + Android Sharesheet (zero network).
 */
object ReportCardRenderer {

    fun renderBitmap(data: ReportCardData): Bitmap {
        val width = 1080
        val height = 1350
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Emerald background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(0xFF064D36.toInt(), 0xFF0B2E22.toInt(), 0xFF0E1D17.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Soft top-right ambient glow
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x266FF2BE
        }
        canvas.drawCircle(width * 0.88f, height * 0.14f, 340f, glowPaint)

        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFC5DED3.toInt()
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF9EC4B4.toInt()
            textSize = 28f
            letterSpacing = 0.12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val whiteBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 52f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val heroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 112f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6FF2BE.toInt()
            textSize = 64f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x1FFFFFFF
        }
        val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = 0x33FFFFFF
        }

        // Brand Header
        canvas.drawText("RUPEELEDGER", 80f, 128f, labelPaint)
        canvas.drawText(data.monthTitle, 80f, 198f, whiteBold)

        // Saved Rate Hero
        val savedPctText = if (data.totalReceivedPaise > 0L) "${data.savingsRatePercent}%" else "—"
        canvas.drawText("MONTHLY SAVINGS RATE", 80f, 340f, labelPaint)
        canvas.drawText(savedPctText, 80f, 466f, heroPaint)
        val savedLine = when {
            data.totalReceivedPaise <= 0L -> "Total spent: ${MoneyFormatter.formatPaise(data.totalSpentPaise, trimZeroPaise = true)}"
            data.totalReceivedPaise >= data.totalSpentPaise ->
                "Saved ${MoneyFormatter.formatPaise(data.totalReceivedPaise - data.totalSpentPaise, trimZeroPaise = true)} of ${MoneyFormatter.formatPaise(data.totalReceivedPaise, trimZeroPaise = true)}"
            else ->
                "Over inflows by ${MoneyFormatter.formatPaise(data.totalSpentPaise - data.totalReceivedPaise, trimZeroPaise = true)}"
        }
        canvas.drawText(savedLine, 80f, 526f, mutedPaint)

        // Stat Grid (4 translucent tiles)
        fun drawTile(left: Float, top: Float, right: Float, bottom: Float, title: String, value: String, subtitle: String, highlight: Boolean = false) {
            val rect = RectF(left, top, right, bottom)
            canvas.drawRoundRect(rect, 34f, 34f, cardFill)
            canvas.drawRoundRect(rect, 34f, 34f, cardStroke)
            canvas.drawText(title, left + 36f, top + 62f, labelPaint)
            canvas.drawText(value, left + 36f, top + 148f, if (highlight) accentPaint else whiteBold)
            canvas.drawText(subtitle, left + 36f, top + 206f, mutedPaint)
        }

        val colW = (width - 160f - 28f) / 2f
        val row1Top = 610f
        val tileH = 250f
        val x1 = 80f
        val x2 = 80f + colW + 28f
        val row2Top = row1Top + tileH + 28f

        drawTile(
            x1, row1Top, x1 + colW, row1Top + tileH,
            "TOTAL SPENT",
            MoneyFormatter.formatPaise(data.totalSpentPaise, trimZeroPaise = true),
            if (data.budgetLimitPaise > 0L) "of ${MoneyFormatter.formatPaise(data.budgetLimitPaise, trimZeroPaise = true)} budget" else "No budget set"
        )
        drawTile(
            x2, row1Top, x2 + colW, row1Top + tileH,
            "TOP CATEGORY",
            data.topCategoryName.take(12).ifBlank { "—" },
            if (data.topCategorySpentPaise > 0L) MoneyFormatter.formatPaise(data.topCategorySpentPaise, trimZeroPaise = true) else "No spend",
            highlight = false
        )
        drawTile(
            x1, row2Top, x1 + colW, row2Top + tileH,
            "ZERO-SPEND DAYS",
            "${data.zeroSpendDays}",
            "calm days this month",
            highlight = true
        )
        drawTile(
            x2, row2Top, x2 + colW, row2Top + tileH,
            "BEST STREAK",
            "${data.bestStreakDays}d",
            "consecutive ₹0 days"
        )

        // Footer
        canvas.drawText("100% offline · rupeeledger", 80f, height - 96f, mutedPaint)
        return bitmap
    }

    fun saveAndShare(context: Context, data: ReportCardData): Boolean {
        return runCatching {
            val dir = File(context.cacheDir, "report_cards").apply { mkdirs() }
            val safeName = data.monthTitle.lowercase().replace(Regex("[^a-z0-9]+"), "_")
            val file = File(dir, "rupeeledger_${safeName}.png")
            val bitmap = renderBitmap(data)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "My ${data.monthTitle} money snapshot from RupeeLedger")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share Monthly Report Card").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
