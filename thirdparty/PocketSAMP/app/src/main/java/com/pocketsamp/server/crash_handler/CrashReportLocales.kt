package com.pocketsamp.server.crash_handler

import android.content.Context
import com.pocketsamp.server.Locales

/**
 * Localisation for the crash-report information (clipboard dump and device info).
 *
 * Strings are loaded from the `assets/_crashreport.toml` asset, which ships one
 * table per crash-report section with `id` / `en` / `tl` / `es` / `ru` leaves.
 * English is the fallback for any missing entry; the key itself is the last resort.
 *
 * The TOML subset supported is deliberately tiny: `[table.name]` headers,
 * `key = "value"` leaves, `#` comments and blank lines. Anything unrecognised is
 * skipped so a typo drops one entry instead of corrupting the whole table.
 */
object CrashReportLocales {

    private const val ASSET_PATH = "_crashreport.toml"

    private val LANGUAGES = setOf("id", "en", "tl", "es", "ru")

    /** The language of the running UI, mirrored from [Locales.current]. */
    var lang: Locales.Lang = Locales.Lang.EN
        private set

    fun setLang(localesLang: Locales.Lang) {
        lang = localesLang
    }

    @Volatile
    private var entries: Map<String, String> = emptyMap()

    /** Look up [key] for the current language; falls back to English, then the key itself. */
    fun text(key: String): String {
        val languageKey = "$key.${lang.name.lowercase()}"
        return entries[languageKey]
            ?: entries["$key.en"]
            ?: entries[key]
            ?: key
    }

    /**
     * Loads (and caches) the table from `assets/_crashreport.toml`. Safe to call
     * from any thread; a missing or unreadable asset leaves the table empty so every
     * lookup gracefully falls back to English / the key.
     */
    fun load(context: Context) {
        val data = runCatching {
            context.applicationContext.assets.open(ASSET_PATH).bufferedReader().use { it.readText() }
        }.getOrNull()
        if (data.isNullOrBlank()) return
        val table = parseCrashReportToml(data)
        entries = table
    }

    /** Returns `true` once [load] has populated at least one entry. */
    fun isLoaded(): Boolean = entries.isNotEmpty()

    private fun parseCrashReportToml(raw: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        var currentTable = ""
        for (line in raw.lineSequence()) {
            val clean = stripComment(line).trim()
            if (clean.isEmpty()) continue
            if (clean.startsWith("[") && clean.endsWith("]") && !clean.startsWith("[[") && !clean.startsWith("[[") {
                currentTable = clean.substring(1, clean.length - 1).trim()
                continue
            }
            val equals = clean.indexOf('=')
            if (equals < 0) continue
            val key = clean.substring(0, equals).trim()
            val rawValue = clean.substring(equals + 1).trim()
            if (key.isEmpty()) continue
            val value = parseBasicString(rawValue) ?: continue
            val table = if (currentTable.isBlank()) key else "$currentTable.$key"
            for (leaf in LANGUAGES) {
                if (table.endsWith(".$leaf")) {
                    result[table] = value
                    break
                }
            }
        }
        return result
    }

    private fun stripComment(line: String): String {
        var inString = false
        var escaped = false
        var cut = line.length
        line.forEachIndexed { index, ch ->
            when {
                escaped -> escaped = false
                ch == '\\' && inString -> escaped = true
                ch == '"' -> inString = !inString
                ch == '#' && !inString -> { cut = index; return@forEachIndexed }
            }
        }
        return line.substring(0, cut)
    }

    private fun parseBasicString(raw: String): String? {
        if (!raw.startsWith("\"")) return null
        val builder = StringBuilder()
        var index = 1
        while (index < raw.length) {
            val ch = raw[index]
            when {
                ch == '"' -> return builder.toString()
                ch == '\\' -> {
                    index++
                    if (index >= raw.length) return null
                    when (val escape = raw[index]) {
                        '"' -> builder.append('"')
                        '\\' -> builder.append('\\')
                        'n' -> builder.append('\n')
                        'r' -> builder.append('\r')
                        't' -> builder.append('\t')
                        else -> builder.append(escape)
                    }
                }
                else -> builder.append(ch)
            }
            index++
        }
        return null
    }
}
