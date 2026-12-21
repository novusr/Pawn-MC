package com.pocketsamp.server.crash_handler

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object Manager {

    private const val TAG = "Manager"
    private const val DIR_NAME = "crash_reports"
    private const val DELIMITER = "===POCKETSAMP_CRASH_FIELD==="

    /*
     * Sink into PawnMC's own app-crash store (`Documents/PawnMC/logs/
     * app_crash_logging.db`). The host registers it through ServerApp.install,
     * so every intercepted crash is *also* written to PawnMC's shared SQLite
     * database and shows up on the Crash Info page even after the PocketSAMP
     * side's own .txt reports are cleared.
     */
    @Volatile
    var appCrashSink: ((report: Report) -> Unit)? = null

    private val _crashesFlow = MutableStateFlow<List<Report>>(emptyList())
    val crashesFlow: StateFlow<List<Report>> = _crashesFlow.asStateFlow()

    private fun getCrashDir(context: Context): File {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun saveCrash(context: Context, report: Report): File {
        return try {
            val dir = getCrashDir(context)
            val fileName = "crash_${report.timestamp}_${report.id}.txt"
            val file = File(dir, fileName)

            val payload = buildString {
                append(report.id).append("\n").append(DELIMITER).append("\n")
                append(report.timestamp).append("\n").append(DELIMITER).append("\n")
                append(report.formattedDate).append("\n").append(DELIMITER).append("\n")
                append(report.exceptionClass).append("\n").append(DELIMITER).append("\n")
                append(report.message ?: "No message provided").append("\n").append(DELIMITER).append("\n")
                append(report.threadName).append("\n").append(DELIMITER).append("\n")
                append(report.deviceInfo).append("\n").append(DELIMITER).append("\n")
                append(report.stackTrace)
            }

            file.writeText(payload)
            refreshCrashes(context)
            file
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save crash report to disk", e)
            File(context.cacheDir, "crash_fallback.txt")
        }
    }

    fun getAllCrashes(context: Context): List<Report> {
        val dir = getCrashDir(context)
        val files = dir.listFiles { f -> f.isFile && f.name.startsWith("crash_") } ?: return emptyList()

        val reports = files.mapNotNull { file ->
            try {
                val content = file.readText()
                val parts = content.split("\n$DELIMITER\n")
                if (parts.size >= 8) {
                    Report(
                        id = parts[0].trim(),
                        timestamp = parts[1].trim().toLongOrNull() ?: file.lastModified(),
                        formattedDate = parts[2].trim(),
                        exceptionClass = parts[3].trim(),
                        message = parts[4].trim().takeIf { it != "No message provided" },
                        threadName = parts[5].trim(),
                        deviceInfo = parts[6].trim(),
                        // Everything after the seventh delimiter is the stack trace.
                        // Only `parts[7]` kept the top frame and dropped the rest
                        // whenever the trace itself contained the delimiter text.
                        stackTrace = parts.drop(7).joinToString("\n$DELIMITER\n").trim()
                    )
                } else null
            } catch (e: Exception) {
                Log.w(TAG, "Corrupt crash file: ${file.name}", e)
                null
            }
        }

        return reports.sortedByDescending { it.timestamp }
    }

    fun refreshCrashes(context: Context) {
        _crashesFlow.value = getAllCrashes(context)
    }

    fun deleteCrash(context: Context, id: String): Boolean {
        // The id is the short random prefix of the file name. A plain `contains`
        // also matched files whose *timestamp* happened to contain the same digits
        // ("1234" hits "crash_1712345678901_..."), deleting unrelated reports.
        if (id.isBlank()) return false
        val dir = getCrashDir(context)
        val files = dir.listFiles { f -> f.isFile && f.name.startsWith("crash_") && f.name.endsWith("_$id.txt") }
            ?: return false
        var deleted = false
        files.forEach {
            if (it.delete()) deleted = true
        }
        refreshCrashes(context)
        return deleted
    }

    fun clearAllCrashes(context: Context) {
        val dir = getCrashDir(context)
        dir.listFiles()?.forEach { it.delete() }
        _crashesFlow.value = emptyList()
    }

    fun formatForClipboard(report: Report): String {
        val l = CrashReportLocales
        return buildString {
            appendLine(l.text("crashreport.clipboard.header"))
            appendLine(" ${l.text("crashreport.clipboard.title")} ")
            appendLine(l.text("crashreport.clipboard.header"))
            appendLine("${l.text("crashreport.clipboard.report_id")}    : ${report.id}")
            appendLine("${l.text("crashreport.clipboard.date_time")}  : ${report.formattedDate}")
            appendLine("${l.text("crashreport.clipboard.thread")}       : ${report.threadName}")
            appendLine("${l.text("crashreport.clipboard.exception")}    : ${report.exceptionClass}")
            appendLine("${l.text("crashreport.clipboard.message")}      : ${report.message ?: l.text("crashreport.clipboard.message")}")
            appendLine("-----------------------------------------")
            appendLine(l.text("crashreport.clipboard.device_info"))
            appendLine(report.deviceInfo)
            appendLine("-----------------------------------------")
            appendLine(l.text("crashreport.clipboard.stack_trace"))
            appendLine(report.stackTrace)
            appendLine(l.text("crashreport.clipboard.footer"))
        }
    }
}
