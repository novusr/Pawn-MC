package com.pocketsamp.server

import android.content.Context
import androidx.annotation.Keep
import com.rvdjv.pawnmc.apps_data.data_runtime.PocketSampGateway

/** Marker keeping the PocketSAMP compile-time API confined to the modern flavor. */
internal object PocketSampRuntimeMarker

/**
 * Modern-flavor implementation of [PocketSampGateway.PocketSampHook].
 *
 * This file is the only place in PawnMC that names PocketSAMP's own types (`ServerApp`,
 * `Locales`, `RuntimeService`). It lives in `src/source/newer-src`, so it is compiled only for
 * the flavor that links `:pocketsamp`; `main` sees the hook interface instead, which is
 * what lets both flavors compile the same call sites.
 *
 * The gateway invokes the top-level registration function on its first lookup.
 */
internal object NewerPocketSampHook : PocketSampGateway.PocketSampHook {

    override fun install(context: Context, onConsoleLine: ((String) -> Unit)?) {
        ServerApp.install(context)
        if (onConsoleLine != null) {
            com.pocketsamp.server.service_handler.RuntimeService.setConsoleLogSink(onConsoleLine)
        }
        // A server that actually stopped is a finished task: chime + a notification in
        // the shade so the user notices the runtime ended (clean stop or crash).
        com.pocketsamp.server.service_handler.RuntimeService.setServerStoppedSink {
            runCatching {
                com.rvdjv.pawnmc.apps_data.data_config.TaskDoneSound.play(success = false)
                com.rvdjv.pawnmc.apps_data.data_config.SystemNotification.serverStopped(
                    com.rvdjv.pawnmc.apps_data.data_config.SystemNotification.contextOrNull() ?: context
                )
            }
        }
        // Every crash PocketSAMP intercepts is mirrored into PawnMC's shared
        // app-crash database (`Documents/PawnMC/logs/_data_crash.db`), so
        // the Crash Info page reads one public store instead of private files.
        com.pocketsamp.server.crash_handler.Manager.appCrashSink = { report ->
            com.rvdjv.pawnmc.apps_data.data_logging._app_crash_store.record(
                context,
                com.rvdjv.pawnmc.apps_data.data_logging._app_crash_store.Entry(
                    timestamp = report.timestamp,
                    exceptionClass = report.exceptionClass,
                    message = report.message ?: "No message provided",
                    threadName = report.threadName,
                    deviceInfo = report.deviceInfo,
                    stackTrace = report.stackTrace,
                    handled = report.handled
                )
            )
        }
    }

    override fun launch(context: Context, language: String, theme: String) {
        Locales.setLanguage(
            when (language) {
                "id" -> Locales.Lang.ID
                "es" -> Locales.Lang.ES
                "ru" -> Locales.Lang.RU
                "tl" -> Locales.Lang.TL
                else -> Locales.Lang.EN
            }
        )
        Locales.setTheme(
            when (theme) {
                "light" -> Locales.Theme.LIGHT
                "dark" -> Locales.Theme.DARK
                else -> Locales.Theme.SYSTEM
            }
        )
        ServerApp.launch(context)
    }
}

/** Registration entry point resolved by name from the shared gateway. */
@Keep
internal fun registerNewerPocketSampHook() {
    PocketSampGateway.install(NewerPocketSampHook)
}

/**
 * Called from PocketSAMP's own button-info dialog: creates the
 * `Documents/PawnMC/._DISABLE_BUTTON_INFO` marker using the host app's storage rules.
 */
fun createDisnotifyMarker(context: Context): Boolean {
    return runCatching {
        com.rvdjv.pawnmc.apps_data.data_config.AppStorage.toggleButtonHelpNotifications(context)
    }.getOrDefault(false)
}
