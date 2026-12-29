package com.rvdjv.pawnmc.user_interface.editor.syntax

import android.content.Context
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import java.io.File

/**
 * On/off state for the editor's syntax highlighting, sourced from a marker file.
 *
 * Marker: `Documents/PawnMC/_noSyntaxH`
 *  - present  -> the syntax highlighter is disabled (plain default text colour);
 *  - absent   -> the syntax highlighter runs as before.
 *
 * The state is read from the marker every time the editor is opened (and at
 * process start), never kept only as transient UI state. A cached value exists
 * so the code analyzer can consult it cheaply on a background thread.
 */
object SyntaxHighlightState {

    /** Marker filename inside `Documents/PawnMC`. */
    const val MARKER_NAME = "_noSyntaxH"

    @Volatile
    private var cachedDisabled: Boolean = false

    /** Marker file inside `Documents/PawnMC`, or null when the root is unavailable. */
    fun markerFile(context: Context): File? =
        AppStorage.documentsRoot(context)?.let { root -> File(root, MARKER_NAME) }

    /** True when the marker exists (syntax highlighting disabled). */
    fun isDisabled(context: Context): Boolean =
        markerFile(context)?.isFile == true

    /** Fast, context-free reading used by the analyzer (see [refresh]). */
    fun isCachedDisabled(): Boolean = cachedDisabled

    /**
     * True when Explainer checks that rely on syntax colours (e.g. consecutive
     * syntax-colour runs) should run. When the highlighter is off the analyzer
     * emits no syntax-colour spans, so those checks are skipped instead of
     * treating the default editor text colour as damaged/missing syntax colour.
     */
    fun shouldRunColorIntegrityChecks(context: Context): Boolean = !isDisabled(context)

    /** Context-free variant of [shouldRunColorIntegrityChecks] for the analyzer path. */
    fun shouldRunColorIntegrityChecks(): Boolean = !cachedDisabled

    /** Re-reads the marker and updates the cached state used by the analyzer. */
    fun refresh(context: Context): Boolean {
        val disabled = isDisabled(context)
        cachedDisabled = disabled
        return disabled
    }

    /**
     * Toggles the marker: creates it when absent (disables highlighting) and
     * removes it when present (enables highlighting). Returns the new disabled state.
     */
    fun toggle(context: Context): Boolean {
        val file = markerFile(context)
        if (file == null) {
            cachedDisabled = false
            return false
        }
        if (file.exists()) {
            // Marker exists: turn highlighting back ON by removing the marker.
            runCatching { if (file.isFile) file.delete() }
        } else {
            // Marker absent: turn highlighting OFF by creating the marker.
            runCatching {
                file.parentFile?.mkdirs()
                if (!file.exists()) file.createNewFile()
            }
        }
        cachedDisabled = file.isFile
        return cachedDisabled
    }
}