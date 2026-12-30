package com.example.ui.security

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle

/**
 * Copies secrets (such as PIN recovery codes) with the OS sensitive-content flag
 * and automatically clears the clipboard after 60 seconds if it still holds that value.
 */
object SensitiveClipboardHelper {

    private const val AUTO_CLEAR_DELAY_MS = 60_000L
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingClearRunnable: Runnable? = null

    fun copySensitive(context: Context, label: String, secret: String) {
        val appContext = context.applicationContext
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return

        val clip = ClipData.newPlainText(label, secret).apply {
            description.extras = PersistableBundle().apply {
                val sensitiveKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ClipDescription.EXTRA_IS_SENSITIVE
                } else {
                    "android.content.extra.IS_SENSITIVE"
                }
                putBoolean(sensitiveKey, true)
            }
        }
        clipboard.setPrimaryClip(clip)

        pendingClearRunnable?.let { mainHandler.removeCallbacks(it) }
        val clearTask = Runnable {
            runCatching {
                val current = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
                if (current == secret) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        clipboard.clearPrimaryClip()
                    } else {
                        clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                    }
                }
            }
            pendingClearRunnable = null
        }
        pendingClearRunnable = clearTask
        mainHandler.postDelayed(clearTask, AUTO_CLEAR_DELAY_MS)
    }
}
