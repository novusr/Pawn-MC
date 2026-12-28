package com.rvdjv.pawnmc.apps_data.data_config

import android.content.Context
import android.content.res.Configuration
import kotlin.math.min
import java.io.File
import java.util.Locale

class AppLocalization private constructor(private val entries: Map<String, String>) {

    private val enToIdMap: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        for ((k, v) in entries) {
            if (k.endsWith(".en")) {
                val base = k.removeSuffix(".en")
                val idVal = entries["$base.id"]
                if (idVal != null) {
                    map[v.trim().lowercase()] = idVal
                }
            }
        }
        map
    }

    /** English text -> Spanish (Argentina) text. */
    private val enToEsMap: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        for ((k, v) in entries) {
            if (k.endsWith(".en")) {
                val base = k.removeSuffix(".en")
                val esVal = entries["$base.es"]
                if (esVal != null) {
                    map[v.trim().lowercase()] = esVal
                }
            }
        }
        map
    }

    /** English text -> Russian text. */
    private val enToRuMap: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        for ((k, v) in entries) {
            if (k.endsWith(".en")) {
                val base = k.removeSuffix(".en")
                val ruVal = entries["$base.ru"]
                if (ruVal != null) {
                    map[v.trim().lowercase()] = ruVal
                }
            }
        }
        map
    }

    /** Russian text -> English text. */
    private val ruToEnMap: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        for ((k, v) in entries) {
            if (k.endsWith(".ru")) {
                val base = k.removeSuffix(".ru")
                val enVal = entries["$base.en"]
                if (enVal != null) {
                    map[v.trim().lowercase()] = enVal
                }
            }
        }
        map
    }

    /** Tagalog text -> English text. */
    private val tlToEnMap: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        for ((k, v) in entries) {
            if (k.endsWith(".tl")) {
                val base = k.removeSuffix(".tl")
                val enVal = entries["$base.en"]
                if (enVal != null) {
                    map[v.trim().lowercase()] = enVal
                }
            }
        }
        map
    }

    /** English text -> Tagalog text. */
    private val enToTlMap: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        for ((k, v) in entries) {
            if (k.endsWith(".en")) {
                val base = k.removeSuffix(".en")
                val tlVal = entries["$base.tl"]
                if (tlVal != null) {
                    map[v.trim().lowercase()] = tlVal
                }
            }
        }
        map
    }

    /** Spanish (Argentina) text -> English text. */
    private val esToEnMap: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        for ((k, v) in entries) {
            if (k.endsWith(".es")) {
                val base = k.removeSuffix(".es")
                val enVal = entries["$base.en"]
                if (enVal != null) {
                    map[v.trim().lowercase()] = enVal
                }
            }
        }
        map
    }

    private val idToEnMap: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        for ((k, v) in entries) {
            if (k.endsWith(".id")) {
                val base = k.removeSuffix(".id")
                val enVal = entries["$base.en"]
                if (enVal != null) {
                    map[v.trim().lowercase()] = enVal
                }
            }
        }
        map
    }

    fun get(key: String, language: ContentConfig.AppLanguage, defaultValue: String = key): String {
        val normalizedKey = normalizeKey(key)
        val languageKey = "$normalizedKey.${language.value}"
        val direct = entries[languageKey]
            ?: entries["$normalizedKey.${language.value.lowercase()}"]
            ?: entries[normalizedKey]
        if (direct != null) return direct

        // Value or phrase-based default
        when (language) {
            ContentConfig.AppLanguage.ID -> {
                enToIdMap[normalizedKey.lowercase()]?.let { return it }
                enToIdMap[defaultValue.trim().lowercase()]?.let { return it }
            }
            ContentConfig.AppLanguage.ES -> {
                enToEsMap[normalizedKey.lowercase()]?.let { return it }
                enToEsMap[defaultValue.trim().lowercase()]?.let { return it }
            }
            ContentConfig.AppLanguage.RU -> {
                enToRuMap[normalizedKey.lowercase()]?.let { return it }
                enToRuMap[defaultValue.trim().lowercase()]?.let { return it }
            }
            // Tagalog has no phrase table yet; the .tl entries in the TOML data cover it
            // and the English default below remains the last resort.
            ContentConfig.AppLanguage.TL -> {
                enToTlMap[normalizedKey.lowercase()]?.let { return it }
                enToTlMap[defaultValue.trim().lowercase()]?.let { return it }
            }
            ContentConfig.AppLanguage.EN -> {
                idToEnMap[normalizedKey.lowercase()]?.let { return it }
                esToEnMap[normalizedKey.lowercase()]?.let { return it }
                ruToEnMap[normalizedKey.lowercase()]?.let { return it }
                tlToEnMap[normalizedKey.lowercase()]?.let { return it }
                idToEnMap[defaultValue.trim().lowercase()]?.let { return it }
                esToEnMap[defaultValue.trim().lowercase()]?.let { return it }
                ruToEnMap[defaultValue.trim().lowercase()]?.let { return it }
                tlToEnMap[defaultValue.trim().lowercase()]?.let { return it }
            }
        }

        return defaultValue
    }

    fun translate(baseKey: String, language: ContentConfig.AppLanguage, defaultValue: String): String {
        return get(baseKey, language, defaultValue)
    }

    /**
     * Fills the `{name}` placeholders of a localised template with [args].
     *
     * Used by status and dialog strings that embed a value such as a version
     * number or an error message. Missing placeholders are left untouched so a
     * stale key or a partial map never blanks the text.
     */
    fun format(key: String, language: ContentConfig.AppLanguage, defaultValue: String, args: Map<String, String>): String =
        format(get(key, language, defaultValue), args)

    companion object {
        /**
         * Localisation table shipped as an asset.
         *
         * `_extraction.toml` replaces the old `_data_mc_26_extract.dat`. Every
         * table is named after the setting it belongs to, so a lookup key is the
         * same dotted name the UI already uses, the languages are the leaves, and
         * the old `0x01` / `0x02` markers are gone.
         */
        private const val ASSET_PATH = "_extraction.toml"

        /**
         * Button-info titles shipped as a second asset. The lookup key is
         * `button.info.title.<id>` with the languages as leaves, exactly the shape
         * `parseLocalizationData` already understands, so the toast table merges into
         * the same entry map.
         */
        private const val TITLES_ASSET_PATH = "_titles.toml"

        /** Language codes the localisation tables may use as leaf fields. */
        private val LANGUAGES = setOf("id", "en", "es", "ru", "tl")

        private val DEFAULT_PATHS = listOf(
            "data/_extraction.toml",
            ASSET_PATH
        )

        /**
         * Application context of the first [load] call, or `null` before it.
         *
         * Kept so [cached] can finish the load on whatever thread happens to need the
         * strings first, without the caller having to pass a context around.
         */
        @Volatile
        private var appContext: Context? = null

        @Volatile
        private var cached: AppLocalization? = null

        fun localizedContext(context: Context, language: ContentConfig.AppLanguage): Context {
            val locale = Locale.forLanguageTag(language.localeTag())
            Locale.setDefault(locale)
            val configuration = Configuration(context.resources.configuration).apply {
                setLocale(locale)
                setLayoutDirection(locale)
            }
            return context.createConfigurationContext(configuration)
        }

        /**
         * Reads the localisation table from `data/_extraction.toml` only.
         *
         * The asset is the single source of truth; there is deliberately no bundled copy
         * and no comparison between the asset and anything else, so a string only ever has
         * to be maintained in one place.
         */
        fun load(context: Context): AppLocalization {
            val n_context = context.applicationContext ?: context
            appContext = n_context
            val assetData = runCatching {
                n_context.assets.open(ASSET_PATH).bufferedReader().use { it.readText() }
            }.getOrNull()?.takeIf { it.isNotBlank() }

            val fileData = if (assetData == null) {
                DEFAULT_PATHS.asSequence()
                    // `java.io::File` cannot be used as a callable reference: Kotlin reads
                    // `java.io` as a package and stops there, so the constructor has to be
                    // invoked through a lambda.
                    .map { path -> File(path) }
                    .mapNotNull { file -> runCatching { file.takeIf { it.isFile }?.readText() }.getOrNull() }
                    .firstOrNull { it.isNotBlank() }
            } else null

            val mainTable = parseLocalizationData(assetData ?: fileData.orEmpty())
            // The toast titles ride along: a failed read only means the titles fall
            // back to the caller's label, so a missing asset must not break the load.
            val titleTable = runCatching {
                parseLocalizationData(
                    n_context.assets.open(TITLES_ASSET_PATH).bufferedReader().use { it.readText() }
                )
            }.getOrDefault(emptyMap())
            return AppLocalization(mainTable + titleTable)
        }

        /**
         * The shared localisation table, loaded on demand when it is not ready yet.
         *
         * Each screen calls this from `remember`, so without the cache every screen
         * would re-read and re-parse the whole asset. The main screen only warms the
         * cache up in the background; the first caller that gets there first derives
         * it itself, so no screen can ever observe an empty table.
         */
        fun shared(context: Context): AppLocalization {
            cached?.let { return it }
            synchronized(this) {
                cached?.let { return it }
                return load(context).also { cached = it }
            }
        }

        /**
         * Flattens the TOML tables into the `dotted.key.<lang> -> value` map the rest
         * of the class works with.
         *
         * `[settings.general]` with `en = "General"` becomes `settings.general.en =
         * General`, which is exactly the shape the language lookup and the
         * phrase-based defaults expect, so nothing downstream had to change when
         * the storage format moved from `.dat` to TOML.
         */
        fun parseLocalizationData(raw: String): Map<String, String> {
            if (raw.isBlank()) return emptyMap()

            val document = TomlData.parse(raw)
            val result = linkedMapOf<String, String>()
            document.tablesUnder("").forEach { (table, entries) ->
                val normalizedTable = normalizeKey(table)
                if (normalizedTable.isBlank()) return@forEach
                entries.forEach { (field, value) ->
                    // Two field shapes are accepted: the bare language code that the
                    // `[settings.general]`-style tables ship (`id = "..."`), and the
                    // `local_<lang>` prefix kept for the older inline-table data.
                    // Without the bare form every entry of the asset is dropped and
                    // the UI silently falls back to English forever.
                    val bare = field.removePrefix("local_")
                    if (field.startsWith("local_") && bare in LANGUAGES) {
                        result["$normalizedTable.$bare"] = value
                    } else if (field in LANGUAGES) {
                        result["$normalizedTable.$field"] = value
                    }
                }
            }
            return result
        }

        private fun normalizeKey(key: String): String {
            return key.trim()
                .removePrefix("/")
                .replace("\\", "/")
                .trimEnd('/')
                .trim()
        }

        /** Replaces every `{name}` placeholder in [template] with the matching value. */
        fun format(template: String, args: Map<String, String>): String {
            if (args.isEmpty()) return template
            var result = template
            for ((name, value) in args) {
                result = result.replace("{$name}", value)
            }
            return result
        }
    }
}
