package com.hinnka.mycamera

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Minimal plain-Android crash viewer (zero Compose, zero GL, zero Camera2).
 * Launched in a separate `:crash` process so we always capture the real stack trace.
 */
class CrashReportActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val stackTrace = intent.getStringExtra(EXTRA_STACK_TRACE)
            ?: "No crash trace available."
        val autoSavedPath = intent.getStringExtra(EXTRA_SAVED_PATH)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(32, 48, 32, 32)
        }

        val title = TextView(this).apply {
            text = "Scam Crash Report"
            setTextColor(Color.rgb(255, 77, 54))
            textSize = 20f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(0, 0, 0, 16)
        }
        root.addView(title)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
            setPadding(0, 0, 0, 16)
        }
        val copyBtn = Button(this).apply {
            text = "Copy Trace"
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Scam Crash Trace", stackTrace))
                Toast.makeText(this@CrashReportActivity, "Copied crash trace", Toast.LENGTH_SHORT).show()
            }
        }
        val saveBtn = Button(this).apply {
            text = "Save Log"
            setOnClickListener {
                val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
                val path = com.hinnka.mycamera.utils.PublicExportHelper.saveTextToDownloads(
                    context = this@CrashReportActivity,
                    subDir = com.hinnka.mycamera.utils.PublicExportHelper.LOGS_SUBDIR,
                    fileName = "scam_crash_$stamp.txt",
                    content = stackTrace,
                )
                Toast.makeText(
                    this@CrashReportActivity,
                    if (path != null) "Saved to $path" else "Save failed",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
        val closeBtn = Button(this).apply {
            text = "Close"
            setOnClickListener { finishAffinity() }
        }
        btnRow.addView(copyBtn)
        btnRow.addView(saveBtn)
        btnRow.addView(closeBtn)
        root.addView(btnRow)
        if (!autoSavedPath.isNullOrBlank()) {
            val savedNote = TextView(this).apply {
                text = "Auto-saved to: $autoSavedPath"
                setTextColor(Color.rgb(123, 228, 149))
                textSize = 11f
                setPadding(0, 0, 0, 12)
            }
            root.addView(savedNote)
        }

        val scroll = ScrollView(this)
        val body = TextView(this).apply {
            text = stackTrace
            setTextColor(Color.rgb(240, 240, 240))
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f,
        ))

        setContentView(root)
    }

    companion object {
        const val EXTRA_STACK_TRACE = "extra_stack_trace"
        const val EXTRA_SAVED_PATH = "extra_saved_path"
    }
}
