package com.pocketsamp.server

import android.content.Context
import android.os.Build
import android.widget.Toast
import com.rvdjv.pawnmc.apps_data.data_runtime.PocketSampGateway

/** Android Nougat entry point of the PocketSAMP integration.
 *
 * This flavor does not link the `:pocketsamp` module (the runtime needs API 26),
 * so it implements [PocketSampGateway.PocketSampHook] with API level awareness.
 * The gateway picks this hook up automatically: `PocketSampGateway` skips its
 * modern-flavor lookup for the `legacy` application id and falls back to this object.
 *
 * Attempts to initialize PocketSAMP if the device API level supports it (26+),
 * otherwise shows a detailed error explaining the requirement.
 */
internal object NougatPocketSampHook : PocketSampGateway.PocketSampHook {

    private val isApiSupported: Boolean
        get() = Build.VERSION.SDK_INT >= 26

    override fun install(context: Context, onConsoleLine: ((String) -> Unit)?) {
        // This flavor does not embed the :pocketsamp runtime module, so there is
        // nothing to initialize. install() is deliberately silent: it is called
        // once at app startup and must not nag the user — the toast belongs to
        // an explicit launch attempt only.
    }

    override fun launch(context: Context, language: String, theme: String) {
        // Even on a Nougat (API 24/25) device this build simply does not ship
        // the runtime, so an honest "not embedded" message is more accurate
        // than an API-level claim.
        if (!isApiSupported) {
            showApiLevelError(context)
            return
        }
        showNotEmbeddedMessage(context)
    }

    private fun showApiLevelError(context: Context) {
        val message = context.getString(
            com.rvdjv.pawnmc.R.string.pocketsamp_api_error,
            "Android 8.0 (API 26)",
            "Android ${Build.VERSION.SDK_INT}"
        )
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    private fun showNotEmbeddedMessage(context: Context) {
        Toast.makeText(
            context,
            context.getString(com.rvdjv.pawnmc.R.string.pocketsamp_not_embedded),
            Toast.LENGTH_LONG
        ).show()
    }
}

/** Registered from `PocketSampGateway` when the modern-flavor lookup is skipped. */
internal fun registerNougatPocketSampHook() {
    PocketSampGateway.install(NougatPocketSampHook)
}
