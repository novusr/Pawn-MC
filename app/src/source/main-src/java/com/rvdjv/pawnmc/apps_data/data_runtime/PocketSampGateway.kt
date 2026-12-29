package com.rvdjv.pawnmc.apps_data.data_runtime
import com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault

import android.content.Context
import android.util.Log

/**
 * The only place the shared `main` source set talks to the embedded PocketSAMP runtime.
 *
 * `main` is compiled for both flavors, and only the `newer` flavor links the
 * `:pocketsamp` module (its `ServerApp` and `Locales` types do not exist for `nougat`).
 * A source set cannot see a sibling flavor's classes, so the two things that need
 * PocketSAMP types — mapping the language/theme settings onto `Locales`, and hooking the
 * runtime console into the compile log — live behind [PocketSampHook], which each flavor
 * supplies in `src/<flavor>-src`.
 *
 * With no hook installed (unit tests, or a flavor that did not provide one) the calls
 * degrade to no-ops with a log line instead of crashing.
 */
object PocketSampGateway {

    private const val TAG = "PocketSamp"

    /** Flavor-supplied integration, installed once from the app entry point. */
    interface PocketSampHook {
        /** Crash handler and console mirror; idempotent. */
        fun install(context: Context, onConsoleLine: ((String) -> Unit)?)

        /** Opens the runtime UI in [language] (`en`, `id`, …) with [theme] (`dark`, …). */
        fun launch(context: Context, language: String, theme: String)
    }

    @Volatile
    private var hook: PocketSampHook? = null

    /**
     * Resolves the flavor implementation once.
     *
     * The registration function is reflective on purpose: its generated Kotlin file
     * class only exists in the `newer` flavor's source set, so a direct reference here
     * would not compile for `nougat`. The `legacy` suffix marks the Nougat flavor (it
     * ships with `applicationIdSuffix = ".legacy"`), so the lookup is skipped there.
     *
     * The registration function is invoked once; afterwards [hook] answers immediately, so
     * the reflection hop happens at most once per process.
     */
    private fun resolveHook(): PocketSampHook? {
        hook?.let { return it }
        // Check for nougat/legacy flavor; its hook may have API level awareness
        if (com.rvdjv.pawnmc.BuildConfig.APPLICATION_ID.endsWith(".legacy")) {
            // The hook lives in this flavor's own source set and is compiled in;
            // resolve it by its registration entry point like the modern flavor
            // does, so the object's own install/launch code stays the only thing
            // that knows whether PocketSAMP can actually run here.
            return runCatching {
                Class.forName("com.pocketsamp.server.NougatPocketSampHook")
                    .getField("INSTANCE")
                    .get(null) as? PocketSampHook
                    ?: throw PawnMcFault("Nougat hook instance missing")
            }.onFailure { Log.w(TAG, "Nougat hook not available: ${it.message}") }.getOrNull()
        }
        return runCatching {
            Class.forName("com.pocketsamp.server.PocketSampRuntimeMarkerKt")
                .getDeclaredMethod("registerNewerPocketSampHook")
                .invoke(null)
            hook
        }.onFailure { Log.w(TAG, "Modern flavor shipped without a PocketSAMP hook", it) }
            .getOrNull()
    }

    /** Registers a flavor implementation; the reflective lookup above uses this. */
    fun install(hook: PocketSampHook?) {
        this.hook = hook
    }

    /** True when this build actually embeds the runtime. */
    fun isAvailable(): Boolean = resolveHook() != null

    /** Installs the runtime pieces and mirrors its console into [onConsoleLine]. */
    fun prepare(context: Context, onConsoleLine: (String) -> Unit) {
        val n_hook = resolveHook()
        if (n_hook == null) {
            Log.i(TAG, "No PocketSAMP in this build; console mirroring skipped.")
            return
        }
        runCatching { n_hook.install(context.applicationContext, onConsoleLine) }
            .onFailure { Log.e(TAG, "PocketSAMP install failed", it) }
    }

    /** Opens the runtime UI, following the user's language and theme settings. */
    fun launch(context: Context, language: String, theme: String): Boolean {
        val n_hook = resolveHook()
        if (n_hook == null) {
            Log.w(TAG, "PocketSAMP is not embedded in this build.")
            return false
        }
        return runCatching {
            n_hook.launch(context, language, theme)
            true
        }
            .onFailure { Log.e(TAG, "PocketSAMP launch failed", it) }
            .getOrDefault(false)
    }
}
