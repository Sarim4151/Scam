package com.hinnka.mycamera.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/**
 * In-app crash log viewer inspired by PhotonCamera custom builds. Reads the most recent
 * crash or diagnostic log from app storage so users can copy or share stack traces directly.
 */
class CrashDiagnosticsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val extraTrace = intent?.getStringExtra(EXTRA_STACK_TRACE)
        val initialText = extraTrace?.takeIf { it.isNotBlank() } ?: loadLatestCrashLog(this)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0E0E10)) {
                    var logText by remember { mutableStateOf(initialText) }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Crash Diagnostics",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Crash Log", logText))
                                    Toast.makeText(this@CrashDiagnosticsActivity, "Copied crash log", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Copy")
                            }
                            OutlinedButton(
                                onClick = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Scam Crash Diagnostics")
                                        putExtra(Intent.EXTRA_TEXT, logText.take(64_000))
                                    }
                                    runCatching {
                                        startActivity(Intent.createChooser(share, "Share Crash Log"))
                                    }.onFailure {
                                        Toast.makeText(this@CrashDiagnosticsActivity, "No share target available", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Share")
                            }
                            OutlinedButton(
                                onClick = {
                                    clearStoredCrashLogs(this@CrashDiagnosticsActivity)
                                    logText = "No stored crash logs found."
                                },
                            ) {
                                Text("Clear")
                            }
                        }
                        SelectionContainer(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(Color(0xFF18181B))
                                .padding(12.dp)
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            Text(
                                text = logText,
                                color = Color(0xFFE4E4E7),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_STACK_TRACE = "extra_stack_trace"

        fun createIntent(context: Context, stackTrace: String? = null): Intent =
            Intent(context, CrashDiagnosticsActivity::class.java).apply {
                if (!stackTrace.isNullOrBlank()) putExtra(EXTRA_STACK_TRACE, stackTrace.take(64_000))
            }

        private fun crashDirs(context: Context): List<File> = listOfNotNull(
            File(context.filesDir, "crash_logs"),
            File(context.cacheDir, "crash_logs"),
            context.getExternalFilesDir("crash_logs"),
        )

        fun loadLatestCrashLog(context: Context): String {
            val latest = crashDirs(context)
                .flatMap { dir -> dir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty() }
                .maxByOrNull { it.lastModified() }
                ?: return "No stored crash logs found."
            return runCatching {
                "File: ${latest.name}\n\n" + latest.readText(Charsets.UTF_8)
            }.getOrElse { "Failed to read ${latest.name}: ${it.message}" }
        }

        fun clearStoredCrashLogs(context: Context) {
            crashDirs(context).forEach { dir ->
                dir.listFiles()?.forEach { runCatching { it.delete() } }
            }
        }
    }
}
