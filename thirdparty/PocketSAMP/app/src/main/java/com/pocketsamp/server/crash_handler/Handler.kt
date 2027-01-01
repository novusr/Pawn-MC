package com.pocketsamp.server.crash_handler

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import com.pocketsamp.server.Locales
import android.content.Intent
import android.os.Build
import android.os.Process
import android.util.Log
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.*

class Handler private constructor(private val application: Application) : Thread.UncaughtExceptionHandler {

    companion object {
        private const val TAG = "PocketSAMPHandler"
        const val EXTRA_CRASH_ID = "com.pocketsamp.server.EXTRA_CRASH_ID"

        @Volatile
        private var isInstalled = false

        fun install(application: Application) {
            if (isInstalled) return
            synchronized(this) {
                if (!isInstalled) {
                    val handler = Handler(application)
                    Thread.setDefaultUncaughtExceptionHandler(handler)
                    isInstalled = true
                    Log.i(TAG, "Global Handler successfully initialized.")
                    // Warm up the crash-report localisation so clipboard dumps and
                    // device-info blocks are already translated when a crash fires.
                    CrashReportLocales.load(application)
                    CrashReportLocales.setLang(Locales.current)
                }
            }
        }

        /**
         * Reports a handled (caught) failure as a non-fatal row, without aborting.
         *
         * Uses the same [Report] shape as a fatal crash and writes it to the app-crash
         * sink/database with `handled = true`, so the Crash Info page shows recovered
         * faults beside fatal crashes. Wrapped so reporting never becomes a new crash.
         */
        fun reportNonFatal(thread: Thread?, throwable: Throwable, context: Context) {
            runCatching {
                val timestamp = System.currentTimeMillis()
                val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val report = Report(
                    id = UUID.randomUUID().toString().substring(0, 8),
                    timestamp = timestamp,
                    formattedDate = dateFormat.format(Date(timestamp)),
                    exceptionClass = throwable.javaClass.name,
                    message = throwable.message,
                    threadName = thread?.name ?: Thread.currentThread().name,
                    deviceInfo = getDeviceInfo(context),
                    stackTrace = sw.toString(),
                    handled = true
                )
                Manager.appCrashSink?.invoke(report)
            }
        }

        fun getDeviceInfo(context: Context): String {
            val packageInfo = try {
                context.packageManager.getPackageInfo(context.packageName, 0)
            } catch (e: Exception) {
                null
            }

            val versionName = packageInfo?.versionName ?: "1.0.0"
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo?.longVersionCode ?: 1L
            } else {
                @Suppress("DEPRECATION")
                packageInfo?.versionCode?.toLong() ?: 1L
            }

            val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            actManager?.getMemoryInfo(memInfo)
            val totalRamMb = memInfo.totalMem / (1024 * 1024)
            val availRamMb = memInfo.availMem / (1024 * 1024)

            val l = CrashReportLocales
            return buildString {
                appendLine("${l.text("crashreport.device.app_version")}      : $versionName (Build $versionCode)")
                appendLine("${l.text("crashreport.device.device_model")} : ${Build.MANUFACTURER} ${Build.MODEL} (${Build.PRODUCT})")
                appendLine("${l.text("crashreport.device.android_os")}       : Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                appendLine("${l.text("crashreport.device.build_id")}         : ${Build.DISPLAY}")
                appendLine("${l.text("crashreport.device.supported_abis")}   : ${Build.SUPPORTED_ABIS.joinToString(", ")}")
                appendLine("${l.text("crashreport.device.system_memory")}    : ${availRamMb}MB free of ${totalRamMb}MB")
            }
        }
    }

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        try {
            Log.e(TAG, "Uncaught exception intercepted in thread [${thread.name}]", throwable)

            val timestamp = System.currentTimeMillis()
            val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val formattedDate = dateFormat.format(Date(timestamp))

            val sw = StringWriter()
            val pw = PrintWriter(sw)
            throwable.printStackTrace(pw)
            val stackTrace = sw.toString()

            val crashId = UUID.randomUUID().toString().substring(0, 8)
            val exceptionClass = throwable.javaClass.name
            val message = throwable.message

            val deviceInfo = getDeviceInfo(application)

            val report = Report(
                id = crashId,
                timestamp = timestamp,
                formattedDate = formattedDate,
                exceptionClass = exceptionClass,
                message = message,
                threadName = thread.name,
                deviceInfo = deviceInfo,
                stackTrace = stackTrace
            )

            /*
             * Save crash report persistently to disk
             */
            Manager.saveCrash(application, report)
            // Mirror the same crash into PawnMC's shared app-crash store
            // (`Documents/PawnMC/logs/_data_crash.db`), so the Crash Info
            // page can load it from the public logs folder even after the
            // PocketSAMP-side .txt history has been cleared.
            try {
                Manager.appCrashSink?.invoke(report)
            } catch (e: Throwable) {
                Log.e(TAG, "App-crash mirror failed", e)
            }

            /*
             * Launch dedicated CrashDialog in a clean isolated task
             */
            val intent = Intent(application, CrashDialog::class.java).apply {
                putExtra(EXTRA_CRASH_ID, crashId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            application.startActivity(intent)

        } catch (e: Throwable) {
            // Throwable, not Exception: an OutOfMemoryError is one of the crashes this
            // handler exists for, and it used to slip past a catch(Exception) here.
            Log.e(TAG, "Fatal failure inside Handler", e)
        } finally {
            /*
             * Terminate the crashing process cleanly to prevent OS "App has stopped" dialog
             */
            Process.killProcess(Process.myPid())
            System.exit(10)
        }
    }
}
