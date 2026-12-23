package com.rvdjv.pawnmc.apps_data.data_logging

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Builds the enriched compile log and manages device-safe clipboard copies.
 *
 * A downloaded (or copied) log starts with a header block — timestamp, compiler
 * version, app version, device info, compile info — and then the raw compiler
 * output follows. The on-screen log in the main interface is untouched: only
 * exports see the header.
 */
object _log_export {



    data class HeaderInfo(
        val compilerVersion: String?,
        val appVersion: String?,
        val sourcePath: String?,
        val exitCode: Int?,
        val durationLabel: String?,
        val lineCount: Int? = null,
        val status: String? = null
    )

    /** Formats the header block shown at the very top of a `.log` export. */
    fun buildHeader(info: HeaderInfo, timestamp: Long = System.currentTimeMillis()): String = buildString {
        val stamp = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date(timestamp))
        appendLine("[LOGGING $stamp]")
        appendLine("Compiler Version: ${info.compilerVersion ?: "unknown"}")
        appendLine("App Version: ${info.appVersion ?: "unknown"}")
        appendLine("Device Info:")
        appendLine("    Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
        appendLine("    Android: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
        appendLine("    ABIs: ${android.os.Build.SUPPORTED_ABIS.joinToString(", ")}")
        appendLine("File Compilation Info:")
        info.status?.let { appendLine("    Status: $it") }
        appendLine("    Source: ${info.sourcePath?.substringAfterLast('/') ?: "unknown"}")
        appendLine("    Exit code: ${info.exitCode?.toString() ?: "unknown"}")
        appendLine("    Compilation time: ${info.durationLabel ?: "unknown"}")
        appendLine("File Log Info:")
        appendLine("    Lines: ${info.lineCount ?: "-"}")
        appendLine("    Exported: $stamp")
        appendLine("    Format: .log (PawnMC compile log)")
        appendLine()
    }

    /** Loads the most recent compile row so its metadata can feed the header. */
    fun latestEntry(context: Context): _compiler_store.Entry? =
        _compiler_store.recentEntries(context, 1).firstOrNull()

    /**
     * Copies [text] to the clipboard as one plain-text item.
     *
     * The content used to be split into several `ClipData.Item` windows, which is why
     * the copied log came back empty or truncated on many devices: most paste targets
     * read only the first item, and an empty first item made the whole paste look empty.
     * A single item carries the complete text and pastes cleanly everywhere.
     */
    fun copyChunked(context: Context, text: String, label: String = "PawnMC Compilation Result") {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    /** Writes the enriched `.log` file into the app's logs folder; returns the file. */
    fun writeLogFile(
        context: Context,
        outputText: String,
        info: HeaderInfo
    ): File? {
        val latest = latestEntry(context)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val base = info.sourcePath?.substringAfterLast('/')?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() } ?: "pawnmc"
        val file = File(AppStorage.logsRoot(context), "${base}_$stamp.log")
        return runCatching {
            file.parentFile?.mkdirs()
            val header = latest?.let {
                buildHeader(
                    HeaderInfo(
                        compilerVersion = info.compilerVersion ?: it.compilerVersion,
                        appVersion = info.appVersion,
                        sourcePath = info.sourcePath ?: it.sourcePath,
                        exitCode = info.exitCode ?: it.exitCode,
                        durationLabel = info.durationLabel ?: it.durationLabel(),
                        lineCount = info.lineCount ?: outputText.lines().size
                    ),
                    timestamp = it.timestamp
                )
            } ?: buildHeader(info.copy(lineCount = info.lineCount ?: outputText.lines().size))
            file.writeText(header + outputText)
            file
        }.getOrNull()
    }
}

private fun _compiler_store.Entry.durationLabel(): String = when {
    durationMs >= 1000 -> String.format(Locale.getDefault(), "%.2f seconds", durationMs / 1000.0)
    else -> "$durationMs ms"
}
