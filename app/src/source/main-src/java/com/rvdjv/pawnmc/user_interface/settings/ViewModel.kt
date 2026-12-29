package com.rvdjv.pawnmc.user_interface.settings
import com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rvdjv.pawnmc.apps_data.data_compiler.Compiler
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val CUSTOM_FLAGS_PERSIST_DELAY_MS = 600L

class SettingsViewModel(private val config: ContentConfig) : ViewModel() {

    /** Last custom-flags text not yet written to prefs/mirror, or null when in sync. */
    private var pendingCustomFlags: String? = null
    private var customFlagsJob: Job? = null

    override fun onCleared() {
        flushCustomFlags()
        super.onCleared()
    }

    var n_compiler_version by mutableStateOf(config.n_compiler_version)
        private set

    var n_debug_level by mutableStateOf(config.n_debug_level)
        private set

    var n_optimization_level by mutableStateOf(config.n_optimization_level)
        private set

    var n_ignore_case by mutableStateOf(config.n_ignore_case)
        private set

    var n_explain_output by mutableStateOf(config.n_explain_output)
        private set

    var n_star_minigame_enabled by mutableStateOf(config.n_star_minigame_enabled)
        private set

    var n_mandatory_semicolons by mutableStateOf(config.n_mandatory_semicolons)
        private set

    var n_mandatory_parentheses by mutableStateOf(config.n_mandatory_parentheses)
        private set

    var n_custom_flags by mutableStateOf(config.n_custom_flags)
        private set

    var n_forced_compiler_mode by mutableStateOf(config.n_forced_compiler_mode)
        private set

    var n_forced_include_path_auto by mutableStateOf(config.n_forced_include_path_auto)
        private set

    var n_app_theme by mutableStateOf(config.n_app_theme)
        private set

    var n_app_language by mutableStateOf(config.n_app_language)
        private set

    var n_editor_background_color by mutableStateOf(config.n_editor_background_color)
        private set

    var n_editor_auto_close by mutableStateOf(config.n_editor_auto_close)
        private set

    var n_editor_quote_close by mutableStateOf(config.n_editor_quote_close)
        private set

    /**
     * Last update-check message, kept as a localisation key plus its arguments so the
     * screen re-renders it in the active language instead of freezing whatever text was
     * current when the check ran.
     */
    var n_update_status_key by mutableStateOf("settings.updates.checking")
        private set

    var n_update_status_args by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    fun setUpdateStatus(key: String, args: Map<String, String> = emptyMap()) {
        n_update_status_key = key
        n_update_status_args = args
    }

    val n_include_paths = mutableStateListOf<String>().apply {
        addAll(ContentConfig.pruneMissingIncludePaths(config.n_include_paths))
    }

    /**
     * Set when the user typed an include path that ended with a script extension
     * (`.pawn`, `.pwn`, `.p`, `.inc`). The extension was removed automatically, and the
     * stored text is kept here so Settings can show the plain centred notice.
     */
    var includePathExtensionNotice by mutableStateOf<String?>(null)
        private set

    fun clearIncludePathExtensionNotice() {
        includePathExtensionNotice = null
    }

    private fun noteStrippedExtension(original: String, normalized: String) {
        if (original.trim() == normalized.trim()) {
            includePathExtensionNotice = null
            return
        }
        includePathExtensionNotice = normalized
    }

    fun updateCompilerVersion(version: ContentConfig.CompilerVersion) {
        n_compiler_version = version
        config.n_compiler_version = version
    }

    fun updateDebugLevel(level: ContentConfig.DebugLevel) {
        n_debug_level = level
        config.n_debug_level = level
    }

    fun updateOptimizationLevel(level: ContentConfig.OptimizationLevel) {
        n_optimization_level = level
        config.n_optimization_level = level
    }

    fun updateIgnoreCase(enabled: Boolean) {
        n_ignore_case = enabled
        config.n_ignore_case = enabled
    }

    fun updateExplainOutput(enabled: Boolean) {
        n_explain_output = enabled
        config.n_explain_output = enabled
    }

    fun updateStarMinigame(enabled: Boolean) {
        n_star_minigame_enabled = enabled
        config.n_star_minigame_enabled = enabled
    }

    fun updateMandatorySemicolons(enabled: Boolean) {
        n_mandatory_semicolons = enabled
        config.n_mandatory_semicolons = enabled
    }

    fun updateMandatoryParentheses(enabled: Boolean) {
        n_mandatory_parentheses = enabled
        config.n_mandatory_parentheses = enabled
    }

    /**
     * Updates the custom-flags text field.
     *
     * The Compose state is updated on every keystroke so typing stays responsive, but
     * the preference write and the JSON mirror rewrite (both happen inside
     * `ContentConfig.n_custom_flags`) are debounced: every keystroke used to rewrite the
     * whole settings mirror to disk. [flushCustomFlags] commits any pending value, and
     * the screen calls it when it leaves composition or the app goes to the background.
     */
    fun updateCustomFlags(flags: String) {
        n_custom_flags = flags
        pendingCustomFlags = flags
        customFlagsJob?.cancel()
        customFlagsJob = viewModelScope.launch {
            delay(CUSTOM_FLAGS_PERSIST_DELAY_MS)
            flushCustomFlags()
        }
    }

    /** Persists the pending custom-flags value immediately when it differs from the stored one. */
    fun flushCustomFlags() {
        customFlagsJob?.cancel()
        customFlagsJob = null
        val pending = pendingCustomFlags ?: return
        pendingCustomFlags = null
        if (config.n_custom_flags != pending) {
            config.n_custom_flags = pending
        }
    }

    fun updateForcedCompilerMode(enabled: Boolean) {
        n_forced_compiler_mode = enabled
        config.n_forced_compiler_mode = enabled
    }

    fun updateForcedIncludePathAuto(enabled: Boolean) {
        n_forced_include_path_auto = enabled
        config.n_forced_include_path_auto = enabled
    }

    fun updateAppTheme(theme: ContentConfig.AppTheme) {
        n_app_theme = theme
        config.n_app_theme = theme
    }

    fun updateAppLanguage(language: ContentConfig.AppLanguage) {
        config.n_app_language = language
        // Marks the language as user-chosen so the first-launch device-locale
        // detection can never overwrite this choice - the marker travels with the
        // language through the JSON mirror and survives a reinstall.
        config.markAppLanguageSet()
        n_app_language = language
    }

    fun updateEditorAutoClose(mode: ContentConfig.EditorAutoClose) {
        n_editor_auto_close = mode
        config.n_editor_auto_close = mode
    }

    /** Toggles whether the quotes (" and ') also follow the auto-close rule. */
    fun updateEditorQuoteClose(enabled: Boolean) {
        n_editor_quote_close = enabled
        config.n_editor_quote_close = enabled
    }

    /**
     * Stores a custom editor canvas colour, or clears it (pass `null`)
     * so the editor falls back to the app theme surface ramp.
     */
    fun updateEditorBackgroundColor(hex: String?) {
        val normalized = config.normalizeEditorBackgroundColor(hex)
        if (hex != null && normalized == null) return
        n_editor_background_color = normalized
        config.n_editor_background_color = normalized
    }
    /**
     * Adds an include path selected from the system folder picker.
     *
     * Returns false when the folder is already registered or is not a real directory, so
     * the caller can skip the write entirely instead of re-filtering the whole list.
     */
    fun addIncludePath(path: String): Boolean {
        val normalizedPath = ContentConfig.normalizeIncludePathInput(path)
        if (normalizedPath.isBlank()) return false

        if (ContentConfig.containsIncludePath(n_include_paths, normalizedPath)) return false

        val file = java.io.File(normalizedPath)
        if (!runCatching { file.isDirectory }.getOrDefault(false)) return false

        n_include_paths.add(normalizedPath)
        config.n_include_paths = n_include_paths.toList()
        noteStrippedExtension(path, normalizedPath)
        return true
    }

    /**
     * Replaces the entry at [index]. Blank input removes the entry, and a value that
     * collides with another row (or is not a real folder) is rejected.
     */
    fun updateIncludePathAt(index: Int, newPath: String): Boolean {
        if (index !in n_include_paths.indices) return false
        val normalized = ContentConfig.normalizeIncludePathInput(newPath)
        if (normalized.isBlank()) {
            removeIncludePathAt(index)
            return false
        }

        val others = n_include_paths.filterIndexed { i, _ -> i != index }
        if (ContentConfig.containsIncludePath(others, normalized)) return false

        val file = java.io.File(normalized)
        if (!runCatching { file.isDirectory }.getOrDefault(false)) return false

        n_include_paths[index] = normalized
        config.n_include_paths = n_include_paths.toList()
        noteStrippedExtension(newPath, normalized)
        return true
    }

    fun removeIncludePathAt(index: Int) {
        if (index in n_include_paths.indices) {
            n_include_paths.removeAt(index)
            config.n_include_paths = n_include_paths.toList()
        }
    }

    /**
     * Drops stored paths whose folder disappeared (removed SD card, deleted folder) and
     * mirrors the result into the visible list.
     *
     * @return how many entries were removed
     */
    fun pruneMissingIncludePaths(): Int {
        val before = n_include_paths.toList()
        val survivors = ContentConfig.pruneMissingIncludePaths(before)
        if (survivors.size == before.size) return 0

        n_include_paths.clear()
        n_include_paths.addAll(survivors)
        config.n_include_paths = survivors
        return before.size - survivors.size
    }

    fun isRestartRequired(requestedVersion: ContentConfig.CompilerVersion): Boolean {
        return Compiler.isRestartRequired(requestedVersion)
    }

    fun getLoadedVersion(): ContentConfig.CompilerVersion? {
        return Compiler.getLoadedVersion()
    }
}

class SettingsViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
            val config = ContentConfig.getInstanceOrNull() ?: ContentConfig.getInstance(context)
            // `Class.cast` checks the type instead of an unchecked `as T`, so a wrong
            // model class fails at the factory rather than at the first use.
            return modelClass.cast(SettingsViewModel(config))
                ?: throw PawnMcFault("Unknown ViewModel class")
        }
        throw PawnMcFault("Unknown ViewModel class")
    }
}
