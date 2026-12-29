package com.rvdjv.pawnmc.apps_data.data_config
import com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.util.Locale

/**
 * compiler configuration options.
 */
class ContentConfig private constructor(context: Context) {

    private val appContext: Context = context.applicationContext

    /** Application context for data-layer helpers that need one at call time. */
    fun applicationContextHolder(): Context = appContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    internal fun registerExternalConfigListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        if (!suppressMirrorOnCurrentThread()) refreshPropertiesFromPreferences()
    }

    /**
     * Guards every preference write plus its JSON mirror.
     *
     * A setter does two steps (write prefs, rewrite the JSON mirror) and the mirror
     * reads *all* prefs back; if two setters (UI thread and the IO reload) interleave,
     * one can rewrite the mirror from a half-applied state. Holding this lock across
     * both steps keeps the two stores in sync. It is re-entrant because
     * [mirrorToFile] and the restore helpers take it as well.
     */
    private val configLock = Any()

    /**
     * Marker that the current thread is refreshing UI state from prefs, so its own
     * preference writes must not rewrite the JSON mirror back.
     *
     * This used to be a single shared boolean (`suppressMirror`) checked and set
     * around the refresh. That is a check-then-act race: while thread A had the flag
     * raised, a setter on thread B skipped `mirrorToFile` and left prefs and the JSON
     * out of sync. A per-thread flag only suppresses the refresh that owns it.
     */
    private val suppressMirror = ThreadLocal.withInitial { false }

    private fun suppressMirrorOnCurrentThread(): Boolean = suppressMirror.get()

    init {
        restoreFromFile()
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        if (!ContentConfigFile.exists(appContext)) {
            mirrorToFile()
        }
    }

    /** Repopulates the prefs from the JSON mirror after a reinstall. */
    fun restoreFromFile() {
        synchronized(configLock) {
            if (!ContentConfigFile.restore(appContext, prefs)) return

            suppressMirror.set(true)
            try {
                n_debug_level = n_debug_level
                n_optimization_level = n_optimization_level
                n_ignore_case = n_ignore_case
                n_explain_output = n_explain_output
                n_star_minigame_enabled = n_star_minigame_enabled
                n_mandatory_semicolons = n_mandatory_semicolons
                n_mandatory_parentheses = n_mandatory_parentheses
                n_editor_auto_close = n_editor_auto_close
                n_editor_quote_close = n_editor_quote_close
                n_custom_flags = n_custom_flags
                n_include_paths = n_include_paths
                n_compiler_version = n_compiler_version
                n_app_theme = n_app_theme
                n_app_language = n_app_language
                n_editor_background_color = n_editor_background_color
                n_workspace_folders = n_workspace_folders
                n_last_selected_file_path = n_last_selected_file_path
                n_last_selected_file_uri = n_last_selected_file_uri
                n_last_opened_dir_path = n_last_opened_dir_path
            } finally {
                suppressMirror.set(false)
            }
            mirrorToFile()
        }
    }

    /** Refreshes Compose state holders after a JSON reload without writing them back. */
    private fun refreshPropertiesFromPreferences() {
        synchronized(configLock) {
            suppressMirror.set(true)
            try {
                refreshPropertiesFromPreferencesInternal()
            } finally {
                suppressMirror.set(false)
            }
        }
    }

    private fun refreshPropertiesFromPreferencesInternal() {
        n_debug_level = n_debug_level
        n_optimization_level = n_optimization_level
        n_ignore_case = n_ignore_case
        n_explain_output = n_explain_output
        n_star_minigame_enabled = n_star_minigame_enabled
        n_mandatory_semicolons = n_mandatory_semicolons
        n_mandatory_parentheses = n_mandatory_parentheses
        n_editor_auto_close = n_editor_auto_close
        n_editor_quote_close = n_editor_quote_close
        n_custom_flags = n_custom_flags
        n_include_paths = n_include_paths
        n_compiler_version = n_compiler_version
        n_app_theme = n_app_theme
        n_app_language = n_app_language
        n_editor_background_color = n_editor_background_color
        n_last_selected_file_path = n_last_selected_file_path
        n_last_selected_file_uri = n_last_selected_file_uri
        n_last_opened_dir_path = n_last_opened_dir_path
    }

    /** Rewrites the JSON file from the current prefs. */
    fun mirrorToFile() {
        synchronized(configLock) {
            if (suppressMirrorOnCurrentThread()) return
            ContentConfigFile.mirror(appContext, prefs)
        }
    }

    /**
     * Runs a preference write and its JSON mirror as one locked step.
     *
     * Every setter that keeps a mirror goes through here so a concurrent mirror from
     * another thread cannot observe the prefs mid-update. The lock is re-entrant, so a
     * nested [mirrorToFile] or a prefs-change callback that refreshes state is fine.
     */
    private inline fun persisting(crossinline write: () -> Unit) {
        synchronized(configLock) {
            write()
            mirrorToFile()
        }
    }

    //
    // [debug]
    //
    var n_debug_level: DebugLevel
        get() = DebugLevel.fromValue(prefs.getInt(KEY_DEBUG, DebugLevel.D0.value))
        set(value) {
            persisting { prefs.edit { putInt(KEY_DEBUG, value.value) } }
        }

    var n_optimization_level: OptimizationLevel
        get() = OptimizationLevel.fromValue(prefs.getInt(KEY_OPTIMIZATION, OptimizationLevel.O0.value))
        set(value) {
            persisting { prefs.edit { putInt(KEY_OPTIMIZATION, value.value) } }
        }

    var n_ignore_case: Boolean
        get() = prefs.getBoolean(KEY_IGNORE_CASE, false)
        set(value) {
            persisting { prefs.edit { putBoolean(KEY_IGNORE_CASE, value) } }
        }

    var n_explain_output: Boolean
        get() = prefs.getBoolean(KEY_EXPLAIN_OUTPUT, true)
        set(value) {
            persisting { prefs.edit { putBoolean(KEY_EXPLAIN_OUTPUT, value) } }
        }

    /**
     * Whether the Star compile minigame appears after a compilation starts.
     *
     * Off by default: the panel only shows when the user turns this on in Settings
     * (or when the legacy `Documents/PawnMC/._nostar` marker is absent, which the
     * settings switch mirrors: switching it off writes the marker, switching it on
     * removes it).
     */
    var n_star_minigame_enabled: Boolean
        get() = prefs.getBoolean(KEY_STAR_MINIGAME_ENABLED, false)
        set(value) {
            persisting { prefs.edit { putBoolean(KEY_STAR_MINIGAME_ENABLED, value) } }
        }

    //
    // [code style]
    //
    var n_mandatory_semicolons: Boolean
        get() = prefs.getBoolean(KEY_SEMICOLONS, true)
        set(value) {
            persisting { prefs.edit { putBoolean(KEY_SEMICOLONS, value) } }
        }
    var n_mandatory_parentheses: Boolean
        get() = prefs.getBoolean(KEY_PARENTHESES, true)
        set(value) {
            persisting { prefs.edit { putBoolean(KEY_PARENTHESES, value) } }
        }

    /**
     * Auto-close rule for brackets in the editor.
     *
     * `SMART` (default) inserts nothing: when the user types `(`, `}` or `]` the
     * editor never adds the matching closer by itself, so a fast `()` or `{}`
     * never ends up with doubled closers. The other two modes restore the
     * classic behaviour with the condition the user described:
     *
     *  - `PAIR_IF_FOLLOWING`: a closer is only auto-inserted when the next typed
     *    character is not a closing one; typing `()` quickly leaves just `()`.
     *  - `PAIR_ALWAYS`: the closer is always inserted (legacy behaviour).
     */
    var n_editor_auto_close: EditorAutoClose
        get() = EditorAutoClose.fromValue(prefs.getString(KEY_EDITOR_AUTO_CLOSE, EditorAutoClose.SMART.value))
        set(value) {
            persisting { prefs.edit { putString(KEY_EDITOR_AUTO_CLOSE, value.value) } }
        }

    /**
     * Whether the quotes (" and ') also take part in the auto-close rule above.
     * Brackets always follow [n_editor_auto_close]; the quotes only pair when
     * this switch is on as well, so an apostrophe written by hand never grows
     * a second one for anyone who leaves the pairing off.
     */
    var n_editor_quote_close: Boolean
        get() = prefs.getBoolean(KEY_EDITOR_QUOTE_CLOSE, false)
        set(value) {
            persisting { prefs.edit { putBoolean(KEY_EDITOR_QUOTE_CLOSE, value) } }
        }

    //
    // [custom]
    //
    var n_custom_flags: String
        get() = prefs.getString(KEY_CUSTOM_FLAGS, "") ?: ""
        set(value) {
            persisting { prefs.edit { putString(KEY_CUSTOM_FLAGS, value) } }
        }

    //
    // [include paths]
    //
    var n_include_paths: List<String>
        get() {
            val stored = prefs.getString(KEY_INCLUDE_PATHS, "") ?: ""
            if (stored.isEmpty()) return emptyList()
            return dedupePaths(stored.split(";"))
        }
        set(value) {
            persisting {
                prefs.edit {
                    putString(KEY_INCLUDE_PATHS, dedupePaths(value).joinToString(";"))
                }
            }
        }
    //
    // [compiler version]
    //
    var n_compiler_version: CompilerVersion
        get() = CompilerVersion.fromValue(
            prefs.getString(KEY_COMPILER_VERSION, CompilerVersion.V3107.value) ?: CompilerVersion.V3107.value
        )
        set(value) {
            persisting { prefs.edit { putString(KEY_COMPILER_VERSION, value.value) } }
        }

    var n_last_selected_file_path: String?
        get() = prefs.getString(KEY_LAST_FILE, null)
        set(value) {
            persisting { prefs.edit { putString(KEY_LAST_FILE, value) } }
        }

    var n_last_selected_file_uri: String?
        get() = prefs.getString(KEY_LAST_FILE_URI, null)
        set(value) {
            persisting { prefs.edit { putString(KEY_LAST_FILE_URI, value) } }
        }

    /**
     * Name to show for [n_last_selected_file_path] when it is a cache copy of a document
     * opened from outside (see `MainViewModel.EXTERNAL_STAGING_PREFIX`).
     */
    var n_last_selected_file_display_name: String?
        get() = prefs.getString(KEY_LAST_FILE_DISPLAY_NAME, null)
        set(value) {
            persisting {
                prefs.edit {
                    if (value.isNullOrBlank()) remove(KEY_LAST_FILE_DISPLAY_NAME)
                    else putString(KEY_LAST_FILE_DISPLAY_NAME, value)
                }
            }
        }

    /**
     * Folder that already went through the ignore-case conversion.
     *
     * The conversion leaves a `<folder>.backup` copy next to the working folder,
     * so the backup folder is the marker that tells the app the conversion for
     * this folder is already done and must not run again.
     */
    var n_case_insensitive_backup_dir: String?
        get() = prefs.getString(KEY_CASE_BACKUP_DIR, null)
        set(value) = prefs.edit { putString(KEY_CASE_BACKUP_DIR, value) }

    /** Forgets the stored backup folder, e.g. when it was deleted manually. */
    fun clearCaseInsensitiveBackupDir() {
        prefs.edit { remove(KEY_CASE_BACKUP_DIR) }
    }

    /**
     * Open documents of each remembered workspace, stored as
     * `folderAbsolute|tab1|tab2` groups joined by `;`.
     */
    var n_workspace_open_tabs: List<List<String>>
        get() = (prefs.getString(KEY_WORKSPACE_TABS, "") ?: "")
            .split(';')
            .map { group -> group.split('|').map { it.trim() }.filter { it.isNotEmpty() } }
            .filter { it.isNotEmpty() }
        set(value) {
            persisting {
                prefs.edit {
                    putString(
                        KEY_WORKSPACE_TABS,
                        value.joinToString(";") { group -> group.joinToString("|") }
                    )
                }
            }
        }

    /** Active document of each remembered workspace, stored as `folder|path` groups. */
    var n_workspace_active_tabs: List<List<String>>
        get() = (prefs.getString(KEY_WORKSPACE_ACTIVE, "") ?: "")
            .split(';')
            .map { group -> group.split('|').map { it.trim() } }
            .filter { it.size == 2 && it.all { part -> part.isNotEmpty() } }
        set(value) {
            persisting {
                prefs.edit {
                    putString(
                        KEY_WORKSPACE_ACTIVE,
                        value.joinToString(";") { group -> group.joinToString("|") }
                    )
                }
            }
        }

    /**
     * Files opened in the editor, regardless of whether their workspace folder is
     * remembered: a restart re-opens them so an "Open a file" document survives
     * instead of being replaced by the starter templates.
     */
    var n_editor_open_files: List<String>
        get() = (prefs.getString(KEY_EDITOR_OPEN_FILES, "") ?: "")
            .split('|')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        set(value) {
            persisting {
                prefs.edit {
                    putString(KEY_EDITOR_OPEN_FILES, value.joinToString("|"))
                }
            }
        }

    /** Active editor file across workspaces, so a restart reopens the file the user was on. */
    var n_editor_active_file: String?
        get() = prefs.getString(KEY_EDITOR_ACTIVE_FILE, null)?.takeIf { it.isNotBlank() }
        set(value) {
            persisting {
                prefs.edit {
                    if (value.isNullOrBlank()) remove(KEY_EDITOR_ACTIVE_FILE)
                    else putString(KEY_EDITOR_ACTIVE_FILE, value)
                }
            }
        }

    /**
     * Marks "Explain output" as having been switched on by the automatic
     * consecutive-failure detection instead of by the user.
     *
     * The flag travels with [n_explain_output]: the compile that runs after the
     * automatic switch-on consumes it and drops both the flag and the switch, so
     * a user-set "Explain output" stays untouched while an automatic one behaves
     * like a one-shot instruction. It is deliberately not mirrored to the JSON
     * file - it only has to outlive a single failed compile.
     */
    var n_explain_auto: Boolean
        get() = prefs.getBoolean(KEY_EXPLAIN_AUTO, false)
        set(value) = prefs.edit { putBoolean(KEY_EXPLAIN_AUTO, value) }

    var lastSelectedFilePath: String?
        get() = n_last_selected_file_path
        set(value) { n_last_selected_file_path = value }

    var n_last_opened_dir_path: String?
        get() = prefs.getString(KEY_LAST_DIR, null)
        set(value) {
            persisting { prefs.edit { putString(KEY_LAST_DIR, value) } }
        }

    var lastOpenedDirPath: String?
        get() = n_last_opened_dir_path
        set(value) { n_last_opened_dir_path = value }

    var n_detected_compiler_product_version: String?
        get() = prefs.getString(KEY_DETECTED_PRODUCT_VERSION, null)
        set(value) = prefs.edit { putString(KEY_DETECTED_PRODUCT_VERSION, value) }

    var n_detected_compiler_size_bytes: Long
        get() = prefs.getLong(KEY_DETECTED_SIZE_BYTES, 0L)
        set(value) = prefs.edit { putLong(KEY_DETECTED_SIZE_BYTES, value) }

    var n_detected_compiler_md5: String?
        get() = prefs.getString(KEY_DETECTED_MD5, null)
        set(value) = prefs.edit { putString(KEY_DETECTED_MD5, value) }

    var n_forced_compiler_mode: Boolean
        get() = prefs.getBoolean(KEY_FORCED_MODE, false)
        set(value) {
            persisting { prefs.edit { putBoolean(KEY_FORCED_MODE, value) } }
        }

    var n_forced_include_path_auto: Boolean
        get() = prefs.getBoolean(KEY_FORCED_INCLUDE_PATH_AUTO, false)
        set(value) {
            persisting { prefs.edit { putBoolean(KEY_FORCED_INCLUDE_PATH_AUTO, value) } }
        }

    /**
     * Settles the compiler version for [sourcePath] before a compile.
     *
     * Forced mode keeps the selected version; otherwise a recognised nearby
     * compiler wins over the bundled default.
     */
    fun repinCompilerModeFor(
        sourcePath: String?,
        detectedVersion: ContentConfig.CompilerVersion? = null
    ): CompilerVersion {
        if (n_forced_compiler_mode) return n_compiler_version
        if (sourcePath.isNullOrBlank()) return n_compiler_version

        // Auto mode only adopts a version when a nearby compiler really matched.
        // A `null` detection keeps the stored selection; treating it as a reason to
        // move back to the default version is what pinned Auto runs to 3.10.7.
        val n_resolved = detectedVersion ?: return n_compiler_version
        if (n_resolved != n_compiler_version) {
            n_compiler_version = n_resolved
        }
        return n_resolved
    }

    var n_app_theme: AppTheme
        get() = AppTheme.fromValue(prefs.getString(KEY_APP_THEME, AppTheme.SYSTEM.value) ?: AppTheme.SYSTEM.value)
        set(value) {
            persisting { prefs.edit { putString(KEY_APP_THEME, value.value) } }
        }

    var n_app_language: AppLanguage
        get() = AppLanguage.fromValue(prefs.getString(KEY_APP_LANGUAGE, AppLanguage.EN.value) ?: AppLanguage.EN.value)
        set(value) {
            persisting { prefs.edit(commit = true) { putString(KEY_APP_LANGUAGE, value.value) } }
        }

    /** Sets the app language from the device locale once, on a fresh install. */
    fun assignDeviceLocaleOnFirstLaunch(context: Context) {
        if (prefs.getBoolean(KEY_APP_LANGUAGE_SET, false)) return
        val deviceLocale = try {
            context.resources.configuration.locales[0]
        } catch (_: Exception) {
            Locale.getDefault()
        }
        val detected = when (deviceLocale?.language?.lowercase()) {
            "id", "in" -> AppLanguage.ID
            "es" -> AppLanguage.ES
            "ru" -> AppLanguage.RU
            "tl", "fil" -> AppLanguage.TL
            else -> AppLanguage.EN
        }
        persisting {
            prefs.edit(commit = true) {
                putString(KEY_APP_LANGUAGE, detected.value)
                putBoolean(KEY_APP_LANGUAGE_SET, true)
            }
        }
    }

    /** Records that the language is user-chosen, so detection never runs again. */
    fun markAppLanguageSet() {
        persisting { prefs.edit { putBoolean(KEY_APP_LANGUAGE_SET, true) } }
    }

    //
    // [workspace]
    //

    /** Workspace folders kept open between runs, in open order. */
    var n_workspace_folders: List<String>
        get() = (prefs.getString(KEY_WORKSPACE_FOLDERS, "") ?: "")
            .split(';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        set(value) {
            persisting {
                prefs.edit {
                    putString(KEY_WORKSPACE_FOLDERS, value.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(";"))
                }
            }
        }

    /** Forgets the remembered workspace folders, e.g. when the user closes every workspace. */
    fun clearWorkspaceFolders() {
        persisting {
            prefs.edit { remove(KEY_WORKSPACE_FOLDERS) }
            // The JSON mirror is what survives an uninstall; leaving it behind made the
            // folders come back after closing every workspace and reopening the app.
            runCatching {
                PathStore.clearPaths(appContext, "workspace")
            }
        }
    }

    //
    // [editor appearance]
    //

    /** Custom editor canvas colour as `#RRGGBB`, or `null` to follow the theme. */
    var n_editor_background_color: String?
        get() = prefs.getString(KEY_EDITOR_BG_COLOR, null)?.let(::normalizeEditorBackgroundColor)
        set(value) {
            persisting {
                prefs.edit {
                    val normalized = normalizeEditorBackgroundColor(value)
                    if (normalized == null) remove(KEY_EDITOR_BG_COLOR) else putString(KEY_EDITOR_BG_COLOR, normalized)
                }
            }
        }

    /** Normalises a background colour to uppercase `#RRGGBB`, or null when invalid. */
    fun normalizeEditorBackgroundColor(raw: String?): String? {
        if (raw == null) return null
        val digits = raw.trim().removePrefix("#")
        if (digits.isEmpty()) return null
        if (digits.length != 6 || digits.any { !it.isDigit() && it.lowercaseChar() !in 'a'..'f' }) {
            return null
        }
        return "#" + digits.uppercase()
    }

    /**
     * Removes stored include paths that no longer point at an existing folder and
     * rewrites the stored value when something was dropped.
     *
     * Called once on app start (see `MainActivity.onCreate`).
     *
     * @return the cleaned list
     */
    fun pruneMissingIncludePaths(): List<String> {
        val stored = n_include_paths
        val survivors = pruneMissingIncludePaths(stored, appContext)
        if (survivors != stored) {
            n_include_paths = survivors
        }
        return survivors
    }

    /**
     * [pruneMissingIncludePaths] that also drops paths inside the app's own cache.
     *
     * Those are project copies made for a document that had no local path. A copy is
     * only useful while it is open; keeping its `include/` in the search order after the
     * copy was wiped (or after the user moved back to a real project) hands the compiler
     * an empty folder that outranks the real one. The folder name check stays, because a
     * folder the user actually owns may legitimately be called `include`.
     */
    fun pruneMissingIncludePaths(existing: Iterable<String>, context: Context): List<String> =
        pruneMissingIncludePaths(existing).filterNot { path -> PathStore.isAppCachePath(context, path) }

    /**
     * Build compiler options list from current configuration.
     */
    fun buildOptions(compilerVersion: CompilerVersion = n_compiler_version): List<String> {
        return buildOptionsFor(
            debugLevel = n_debug_level,
            optimizationLevel = n_optimization_level,
            mandatorySemicolons = n_mandatory_semicolons,
            mandatoryParentheses = n_mandatory_parentheses,
            includePaths = n_include_paths,
            customFlags = n_custom_flags,
            compilerVersion = compilerVersion
        )
    }

    enum class DebugLevel(val value: Int, val label: String, val description: String) {
        D0(0, "Disabled (-d0)", "No debug symbols and no runtime validation. (Default)"),
        D1(1, "Runtime Validation (-d1)", "Enables array bounds checking without debug symbols."),
        D2(2, "Full Debugging (-d2)", "Complete debug information and runtime checks."),
        D3(3, "Maximum Debug (-d3)", "Most detailed debug data, disables optimization.");

        companion object {
            fun fromValue(value: Int) = entries.find { it.value == value } ?: D0
        }
    }

    enum class EditorAutoClose(val value: String, val label: String, val description: String) {
        /**
         * Default: the editor never inserts a closing bracket by itself, so
         * `(`, `(`, `(` stay a single pair however fast they are typed.
         */
        SMART("smart", "Off (no auto-close)", "The editor never adds the closing bracket. Typing ( or { inserts only that character."),
        /** Closer appears unless the very next character typed is a closer itself. */
        PAIR_IF_FOLLOWING("pair_if_following", "Smart pair", "Typing ( inserts (, but a quickly typed ) replaces the added one instead of doubling it."),
        /** Always insert the closer; legacy behaviour. */
        PAIR_ALWAYS("pair_always", "Always pair", "Typing ( always inserts the matching ) immediately.");

        companion object {
            fun fromValue(value: String?) = entries.find { it.value == value } ?: SMART
        }
    }

    enum class OptimizationLevel(val value: Int, val label: String, val description: String) {
        O0(0, "Disabled (-O0)", "No optimization; safest but largest output. (Default)"),
        O1(1, "Balanced (-O1)", "Default optimization pass for stable behavior."),
        O2(2, "Aggressive (-O2)", "Maximum optimization for speed and size.");

        companion object {
            fun fromValue(value: Int) = entries.find { it.value == value } ?: O0
        }
    }

    enum class AppTheme(val value: String, val label: String, val description: String) {
        SYSTEM("system", "System Default", "Follow the Android system theme."),
        LIGHT("light", "Light", "Always use the light theme."),
        DARK("dark", "Dark", "Always use the dark theme.");

        companion object {
            fun fromValue(value: String?) = entries.find { it.value == value } ?: SYSTEM
        }
    }

    enum class AppLanguage(val value: String, val label: String, val description: String) {
        ID("id", "Indonesia", "Bahasa Indonesia"),
        EN("en", "English (EN/US)", "English language"),
        ES("es", "Espanol (AR)", "Espanol rioplatense (Argentina)"),
        RU("ru", "Russkiy (RU)", "Russkiy yazyk"),
        TL("tl", "Tagalog (PH)", "Wikang Tagalog / Filipino");

        /** BCP-47 tag used when the Android context has to be localised. */
        fun localeTag(): String = when (this) {
            ID -> "id"
            ES -> "es-AR"
            RU -> "ru"
            TL -> "fil"
            EN -> "en"
        }

        companion object {
            fun fromValue(value: String?): AppLanguage = when {
                value.equals("in", ignoreCase = true) -> ID
                value.equals("es-ar", ignoreCase = true) || value.equals("es_ar", ignoreCase = true) -> ES
                value.equals("ru-ru", ignoreCase = true) || value.equals("ru_ru", ignoreCase = true) -> RU
                // Filipino is the national standard; Tagalog is the everyday name. Both
                // spellings map to one entry so a config written by either resolves.
                value.equals("fil", ignoreCase = true) ||
                    value.equals("fil-ph", ignoreCase = true) ||
                    value.equals("fil_ph", ignoreCase = true) ||
                    value.equals("tagalog", ignoreCase = true) -> TL
                else -> entries.find { it.value.equals(value, ignoreCase = true) } ?: ID
            }
        }
    }

    enum class CompilerVersion(
        val value: String,
        val libraryName: String,
        val label: String,
        val description: String,
        val expectedMd5: String? = null,
        val sizeToleranceBytes: Long = 4_096L,
        val alternativeEquivalent: CompilerVersion? = null
    ) {
        V3107(STR_V3107, STR_PAWN_3107, STR_VERSION_3107, "Stable", "a48e04d28e8cb77e0361ecb4dced2501", 4_096L, null),
        V31011(STR_V31011, STR_PAWN_31011, STR_VERSION_31011, "Newer", "9044b9ef65658c79851b4e2e249e5c75", 4_096L, null);

        fun other(): CompilerVersion = if (this == V3107) V31011 else V3107

        fun matchesDetected(
            productVersion: String?,
            sizeBytes: Long?,
            md5: String?
        ): Boolean {
            val normalizedProduct = productVersion?.trim()?.removeSuffix("\u0000")
            val productMatches = normalizedProduct != null && normalizedProduct.equals(value, ignoreCase = true)
            val sizeMatches = sizeBytes == null || sizeMatchesExpected(sizeBytes)
            val md5Matches = !md5.isNullOrBlank() && md5.equals(expectedMd5, ignoreCase = true)

            if (productMatches && sizeMatches) return true
            if (md5Matches) return true
            if (productMatches) return true

            return false
        }

        fun nearestSupportedEquivalent(productVersion: String?, sizeBytes: Long?, md5: String?): CompilerVersion? {
            if (productVersion != null) {
                val versionText = productVersion.trim()
                when {
                    versionText.startsWith("3.10.10", ignoreCase = true) || versionText.startsWith("3.10.9", ignoreCase = true) -> return V31011
                    versionText.startsWith("3.10.8", ignoreCase = true) -> return V3107
                }
            }

            if (md5 != null) {
                when {
                    md5.equals("ce6bd3ae0fb9fba27bb8189adf0c0fab", ignoreCase = true) -> return V31011
                    md5.equals("f2d87592200cbfb3346a949ca5d1a2bd", ignoreCase = true) -> return V31011
                    md5.equals("f28ab0d8b1ccbcc448b26e3255f4abb8", ignoreCase = true) -> return V3107
                }
            }

            if (sizeBytes != null) {
                val size = sizeBytes.toDouble()
                if (size <= 20_000L) return V31011
                if (size >= 28_000L) return V3107
            }

            return null
        }

        private fun sizeMatchesExpected(sizeBytes: Long): Boolean {
            val expected = when (this) {
                V3107 -> 28_672L
                V31011 -> 18_944L
            }
            return kotlin.math.abs(expected - sizeBytes) <= sizeToleranceBytes ||
                kotlin.math.abs(expected - sizeBytes) <= expected * 0.20
        }

        companion object {
            /**
             * Maps a stored `compiler_version` string to an entry.
             *
             * Trims accidental whitespace and accepts the "3.10.x" prefix so a value
             * written by another tool never collapses to the default V3107 silently.
             */
            fun fromValue(value: String?): CompilerVersion {
                val trimmed = value?.trim().orEmpty()
                if (trimmed.isEmpty()) return V3107
                entries.find { it.value.equals(trimmed, ignoreCase = true) }?.let { return it }
                return when {
                    trimmed.startsWith("3.10.11") || trimmed.startsWith("3.10.10") || trimmed.startsWith("3.10.9") -> V31011
                    else -> V3107
                }
            }
        }
    }

    companion object {
        /** Version strings for the two bundled Pawn compilers. */
        const val STR_V3107 = "3.10.7"
        const val STR_V31011 = "3.10.11"

        /** Human readable labels shown in Settings. */
        const val STR_VERSION_3107 = "Pawn 3.10.7"
        const val STR_VERSION_31011 = "Pawn 3.10.11"

        /** Names of the native libraries built from the compiler submodules. */
        const val STR_PAWN_3107 = "pawnc3107"
        const val STR_PAWN_31011 = "pawnc31011"

        /**
         * Compiler version environment identifier injected behind the scenes:
         * `PAWN_MOBILE_COMPILER=154` identifies PawnMC 1.5.4 (1.5.4 ? 154).
         */
        internal const val MOBILE_COMPILER_DEFINE = "PAWN_MOBILE_COMPILER=154"

        //
        // Preference keys
        //
        internal const val KEY_DEBUG            = "debug_level"
        internal const val KEY_OPTIMIZATION      = "optimization_level"
        internal const val KEY_IGNORE_CASE       = "ignore_case"
        internal const val KEY_EXPLAIN_OUTPUT    = "explain_output"
        internal const val KEY_STAR_MINIGAME_ENABLED = "star_minigame_enabled"
        private const val PREFS_NAME           = "content_config"
        internal const val KEY_LAST_DIR         = "last_open_dir"
        internal const val KEY_LAST_FILE        = "last_sel_file"
        internal const val KEY_LAST_FILE_URI    = "last_sel_file_uri"
        internal const val KEY_LAST_FILE_DISPLAY_NAME = "last_sel_file_display"
        private const val KEY_CASE_BACKUP_DIR  = "case_insensitive_backup_dir"

        private const val KEY_EXPLAIN_AUTO = "explain_output_auto"
        internal const val KEY_SEMICOLONS       = "semicolons"
        internal const val KEY_PARENTHESES      = "parentheses"
        internal const val KEY_EDITOR_AUTO_CLOSE = "editor_auto_close"
        internal const val KEY_EDITOR_QUOTE_CLOSE = "editor_quote_close"
        internal const val KEY_CUSTOM_FLAGS     = "custom_flags"
        internal const val KEY_INCLUDE_PATHS    = "include_paths"
        internal const val KEY_COMPILER_VERSION = "compiler_version"
        internal const val KEY_DETECTED_PRODUCT_VERSION = "detected_compiler_product_version"
        private const val KEY_DETECTED_SIZE_BYTES = "detected_compiler_size_bytes"
        private const val KEY_DETECTED_MD5 = "detected_compiler_md5"

        /** Compiler version handling, mirrored like the other preferences. */
        internal const val KEY_FORCED_MODE = "forced_compiler_mode"
        internal const val KEY_FORCED_INCLUDE_PATH_AUTO = "forced_include_path_auto"
        internal const val KEY_APP_THEME = "app_theme"
        internal const val KEY_APP_LANGUAGE = "app_language"
        // internal: the JSON mirror has to carry this marker across a reinstall, or
        // `assignDeviceLocaleOnFirstLaunch` would overwrite the restored language with
        // the device locale as if the install were brand new.
        internal const val KEY_APP_LANGUAGE_SET = "app_language_set"
        internal const val KEY_WORKSPACE_FOLDERS = "workspace_folders"
        internal const val KEY_EDITOR_BG_COLOR = "editor_background_color"
        /** Open documents per remembered workspace, `folder|tab1|tab2|...` groups. */
        internal const val KEY_WORKSPACE_TABS = "workspace_open_tabs"
        /** Active document per remembered workspace, `folder|path` groups. */
        internal const val KEY_WORKSPACE_ACTIVE = "workspace_active_tab"
        /** Files opened in the editor across workspaces, `|`-joined paths. */
        internal const val KEY_EDITOR_OPEN_FILES = "editor_open_files"
        /** Active editor file across workspaces. */
        internal const val KEY_EDITOR_ACTIVE_FILE = "editor_active_file"

        fun buildOptionsFor(
            debugLevel: DebugLevel = DebugLevel.D0,
            optimizationLevel: OptimizationLevel = OptimizationLevel.O0,
            mandatorySemicolons: Boolean = true,
            mandatoryParentheses: Boolean = true,
            includePaths: List<String> = emptyList(),
            customFlags: String = "",
            compilerVersion: CompilerVersion = CompilerVersion.V3107
        ): List<String> {
            val options = mutableListOf<String>()
            options.add("-d=${debugLevel.value}")
            val effectiveOptimization = effectiveOptimizationLevel(compilerVersion, optimizationLevel)
            options.add("-O=${effectiveOptimization.value}")

            if (mandatorySemicolons) { options.add("-;+") }
            if (mandatoryParentheses) { options.add("-(+") }

            for (path in dedupePaths(includePaths)) {
                val normalized = normalPath(path)
                if (normalized.isNotBlank()) { options.add("-i=$normalized") }
            }

            // Behind the scenes the compiled options are written to the native layer
            // with `-C+` (compact bytecode encoding) and `-O1` (balanced optimization) and
            // warning 217 (loose indentation) silenced. The `PAWN_MOBILE_COMPILER=154`
            // define (no leading dash, version identifier of PawnMC 1.5.4) is also
            // injected so includes can detect the mobile compiler. A user-supplied custom flag
            // that explicitly names the same option wins: the behind-the-scenes
            // default is dropped and the user's spelling is kept verbatim.
            val custom = customFlags.trim()
            val customOptions = if (custom.isNotEmpty()) {
                custom.split("\\s+".toRegex()).filter { it.isNotBlank() }
            } else {
                emptyList()
            }
            if (customOptions.none { isCompactEncodingFlag(it) }) { options.add("-C+") }
            if (customOptions.none { isOptimizationFlag(it) }) { options.add("-O1") }
            if (customOptions.none { isWarning217Flag(it) }) { options.add("-w217") }
            if (customOptions.none { isMobileCompilerDefine(it) }) { options.add(MOBILE_COMPILER_DEFINE) }
            if (customOptions.none { isWarning200Flag(it) }) { options.add("-w200") }
            if (customOptions.isNotEmpty()) {
                options.addAll(
                    if (compilerVersion == CompilerVersion.V3107) {
                        customOptions.filterNot { isO2OptimizationFlag(it) }
                    } else {
                        customOptions
                    }
                )
            }
            return options
        }

        /**
         * Matches the `PAWN_MOBILE_COMPILER=<version>` define (no leading dash) in any
         * spelling, e.g. `PAWN_MOBILE_COMPILER=154` for PawnMC 1.5.4. Any value counts as
         * the user naming the define themselves, so the built-in value is never duplicated.
         */
        internal fun isMobileCompilerDefine(option: String): Boolean =
            option.matches(Regex("(?i)^PAWN_MOBILE_COMPILER=\\d+$"))

        /** Matches `-C+` / `-C-` (compact encoding toggle) in any spelling. */
        internal fun isCompactEncodingFlag(option: String): Boolean =
            option.matches(Regex("(?i)^-C[+-]$"))

        /** Matches `-v0`, `-v=0`, `-v 0`-style verbosity flags with any level. */
        internal fun isVerbosityFlag(option: String): Boolean =
            option.matches(Regex("(?i)^-v(=\\d+|\\d+)$"))

        /**
         * Matches the loose-indentation warning silencer in all its variants
         * (`-w217` / `-w=217`) and every other `-w<num>` warning switch, so a
         * user warning list is never double-declared by the built-in `-w217`.
         */
        internal fun isWarning217Flag(option: String): Boolean =
            option.matches(Regex("(?i)^-w=?217$"))

        /**
         * Matches the symbol is truncated to 31 characters warning silencer in all its variants
         * (`-w200` / `-w=200`) and every other `-w<num>` warning switch, so a
         * user warning list is never double-declared by the built-in `-w200`.
         */
        internal fun isWarning200Flag(option: String): Boolean =
            option.matches(Regex("(?i)^-w=?200$"))

        fun optimizationLevelsFor(compilerVersion: CompilerVersion): List<OptimizationLevel> =
            if (compilerVersion == CompilerVersion.V3107) {
                OptimizationLevel.entries.filterNot { it == OptimizationLevel.O2 }
            } else {
                OptimizationLevel.entries
            }

        fun effectiveOptimizationLevel(
            compilerVersion: CompilerVersion,
            requestedLevel: OptimizationLevel
        ): OptimizationLevel =
            if (compilerVersion == CompilerVersion.V3107 && requestedLevel == OptimizationLevel.O2) {
                OptimizationLevel.O1
            } else {
                requestedLevel
            }

        internal fun isO2OptimizationFlag(option: String): Boolean =
            option.equals("-O2", ignoreCase = true) || option.equals("-O=2", ignoreCase = true)

        internal fun isOptimizationFlag(option: String): Boolean =
            option.matches(Regex("(?i)^-O=?\\d+$"))

        fun dedupePaths(paths: Iterable<String>): List<String> {
            val unique = linkedSetOf<String>()
            val result = mutableListOf<String>()

            for (path in paths) {
                val normalized = normalizeIncludePathInput(path)
                if (normalized.isBlank()) continue

                val key = includePathKey(normalized)
                if (key in unique) continue

                val canonicalKey = runCatching {
                    val file = java.io.File(normalized)
                    if (file.exists()) includePathKey(file.canonicalPath) else null
                }.getOrNull()

                if (canonicalKey != null && canonicalKey in unique) continue

                unique += key
                if (canonicalKey != null) {
                    unique += canonicalKey
                }
                result += normalized
            }

            return result
        }

        fun normalizeIncludePath(path: String): String = normalPath(path)

        /** Source extensions PawnMC accepts. */
        private val SCRIPT_EXTENSIONS = listOf(".pawn", ".pwn", ".p", ".inc")

        /** True when [path] ends with one of [SCRIPT_EXTENSIONS]. */
        fun hasScriptExtension(path: String): Boolean {
            val lowered = path.trim().replace('\\', '/').trimEnd('/').lowercase()
            if (lowered.isEmpty()) return false
            return SCRIPT_EXTENSIONS.any { lowered.endsWith(it) && lowered.length > it.length }
        }

        /** Removes a trailing script extension from [path]. */
        fun stripScriptExtension(path: String): String {
            val original = path.trim()
            val withoutTrailingSlash = original.replace('\\', '/').trimEnd('/')
            if (!hasScriptExtension(withoutTrailingSlash)) return original

            val lowered = withoutTrailingSlash.lowercase()
            val extension = SCRIPT_EXTENSIONS.firstOrNull { lowered.endsWith(it) } ?: return original
            return withoutTrailingSlash.dropLast(extension.length)
        }

        /** Normalises an include path and strips a trailing script extension. */
        fun normalizeIncludePathInput(path: String): String = normalPath(stripScriptExtension(path))

        /** Resolves the file handed to the compiler, keeping an existing file as-is. */
        fun resolveCompilePath(path: String): String {
            val trimmed = path.trim()
            if (trimmed.isEmpty()) return trimmed
            if (!hasScriptExtension(trimmed)) return trimmed
            val exists = runCatching { java.io.File(trimmed).exists() }.getOrDefault(false)
            if (exists) return trimmed
            return stripScriptExtension(trimmed)
        }

        /** Case-insensitive key used to compare two include paths. */
        fun includePathKey(path: String): String = normalPath(normalizePathSegments(path)).lowercase()

        private fun normalizePathSegments(path: String): String {
            val normalized = path.trim().replace('\\', '/')
            val prefix = when {
                normalized.startsWith("/") -> "/"
                normalized.length >= 3 && normalized[1] == ':' && normalized[2] == '/' -> normalized.substring(0, 3)
                else -> ""
            }
            val segments = normalized.removePrefix(prefix).split('/')
            val stack = mutableListOf<String>()

            for (segment in segments) {
                when (segment) {
                    "", "." -> Unit
                    ".." -> if (stack.isNotEmpty() && stack.last() != "..") {
                        stack.removeAt(stack.lastIndex)
                    } else if (prefix.isEmpty()) {
                        stack += segment
                    }
                    else -> stack += segment
                }
            }

            return prefix + stack.joinToString("/")
        }

        /** True when [candidate] already resolves to a folder in [existing]. */
        fun containsIncludePath(existing: Iterable<String>, candidate: String): Boolean {
            val key = includePathKey(candidate)
            if (key.isBlank() || key == "/") return false

            for (path in existing) {
                if (includePathKey(path) == key) return true
            }

            val candidateFile = java.io.File(normalPath(candidate))
            if (!candidateFile.exists()) return false

            val canonicalKey = runCatching {
                ContentConfig.includePathKey(candidateFile.canonicalPath)
            }.getOrNull() ?: return false

            for (path in existing) {
                val file = java.io.File(normalPath(path))
                if (!file.exists()) continue
                val otherCanonical = runCatching {
                    ContentConfig.includePathKey(file.canonicalPath)
                }.getOrNull() ?: continue
                if (otherCanonical == canonicalKey) return true
            }
            return false
        }

        /** Drops include paths whose folder no longer exists, then re-dedupes. */
        fun pruneMissingIncludePaths(existing: Iterable<String>): List<String> {
            val survivors = mutableListOf<String>()

            for (path in existing) {
                val normalized = normalizeIncludePathInput(path)
                if (normalized.isBlank() || normalized == "/") continue

                val file = java.io.File(normalized)
                val usable = runCatching { file.isDirectory }.getOrDefault(false)
                val isBackupInclude = file.name.equals("include", ignoreCase = true) &&
                    file.parentFile?.name?.equals("pawno", ignoreCase = true) != true &&
                    file.parentFile?.name?.equals("qawno", ignoreCase = true) != true
                if (!usable && !isBackupInclude) continue

                if (containsIncludePath(survivors, normalized)) continue

                survivors += normalized
            }

            return survivors
        }

        fun normalPath(path: String): String {
            val trimmed = path.trim().replace('\\', '/')
            if (trimmed.isEmpty()) return ""
            val cleanSlashes = trimmed.replace(Regex("/+"), "/")
            val withoutTrailingSlash = cleanSlashes.trimEnd('/')
            return if (withoutTrailingSlash.isEmpty()) "/" else "$withoutTrailingSlash/"
        }

        @Volatile
        private var instance: ContentConfig? = null

        fun getInstance(): ContentConfig = instance
            ?: throw PawnMcFault("ContentConfig is not initialized. Call getInstance(context) first.")

        fun getInstanceOrNull(): ContentConfig? = instance

        @Synchronized
        fun getInstance(context: Context): ContentConfig {
            return instance ?: ContentConfig(context).also { instance = it }
        }

        /**
         * Drops the process-wide instance, so the next [getInstance] rebuilds it.
         *
         * Test-only: the singleton binds the storage roots of whichever context created it
         * first, and a JVM test suite runs many contexts in one process. Calling this from
         * production code would lose the registered preference listener.
         */
        @Synchronized
        internal fun resetInstanceForTest() {
            instance = null
        }

        /** Re-read the user-editable mirror file into the live preferences. */
        fun reloadFromFile(context: Context): Boolean {
            val current = getInstance(context)
            val loaded = ContentConfigFile.restore(context, current.prefs)
            if (loaded) current.refreshPropertiesFromPreferences()
            return loaded
        }
    }
}
