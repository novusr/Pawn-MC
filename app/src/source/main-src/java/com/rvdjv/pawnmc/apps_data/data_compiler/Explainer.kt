package com.rvdjv.pawnmc.apps_data.data_compiler

import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Human readable explanation of raw compiler output.
 */
object Explainer {

    private const val MISSING_STRING_VALUE = "\u0000"
    // `fatal error` comes first: without it the alternation matches the `error` of
    // `fatal error 100`, and a fatal line would be marked as a plain error.
    // `user error` / `user warning` are the codeless shapes the compiler prints for
    // `#error` and `#warning`: they carry no number, so the code group is optional.
    private val COMPILER_MESSAGE_REGEX =
        Regex("""(?i)(user\s+warning|user\s+error|fatal\s+error|warning|error|fatal)(?:\s+(\d+))?""")

    /** The text a codeless `user error:` line carries after its severity word. */
    private val USER_MESSAGE_REGEX = Regex("""(?i)user\s+(?:error|warning)\s*:\s*(.*)$""")
    private val ARGUMENT_INDEX_REGEX = Regex("""(?i)\bargument\s+(\d+)\b""")
    private val LINE_INDEX_REGEX = Regex("""(?i)\bstarted\s+at\s+line\s+(\d+)\b""")
    private val VALUE_NUMBER_REGEX = Regex("""(?i)\bvalue\s+(-?\d+)\b""")
    private val CHARACTER_COUNT_REGEX = Regex("""(?i)\b(\d+)\s+characters?\b""")
    private val BYTE_COUNT_REGEX = Regex("""(?i)\b(\d+)\s+bytes?\b""")
    private val FORMAT_PLACEHOLDER_REGEX = Regex("""%(ld|d|s)\b""")
    private val QUOTED_VALUE_REGEX = Regex(""""([^"]*)"|'([^']+)'""")

    /**
     * File path the compiler names in a `cannot read from file` / `cannot write to
     * file` line when it is written WITHOUT quotes. The quoted shapes are already
     * picked up by [QUOTED_VALUE_REGEX]; this one keeps a bare path such as
     * `fatal error 100: cannot read from file: foo.pwn` from leaving every `%s` of
     * the explanation empty.
     */
    private val UNQUOTED_FILE_PATH_REGEX =
        Regex("""(?i)cannot\s+(?:read\s+from|write\s+to)\s+file\s*:?,?\s*([^\s"']\S*)""")

    /**
     * Shape of a diagnostic line the Pawn compilers emit:
     * `<path>(<line>) : error 017: undefined symbol "x"`.
     *
     * The line number and the code both get recorded into
     * `Documents/PawnMC/compiler/injector_data.json` so the xed editor can later match
     * a stored explainer with the line the user is on.
     */
    private val DIAGNOSTIC_LOCATION_REGEX = Regex(
        """(?i)^\s*(.+?)\((\d+)\)\s*:?\s*(user\s+warning|user\s+error|fatal\s+error|warning|error|fatal)(?:\s+(\d+))?"""
    )

    /**
     * Parses one compiler output line into the values [DiagnosticsStore] keeps,
     * or null when the line is not a located error/warning/fatal.
     */
    internal data class LocatedDiagnostic(
        val file: String,
        val line: Int,
        val kind: String,
        val code: String,
        val message: String,
        val explainer: String
    )

    /**
     * Error 013 (`no entry point`) never points at a line worth hinting: it is
     * a script-shape complaint, so it is exempted from recording and injection.
     */
    private const val EXEMPT_CODE_NO_ENTRY_POINT = "13"

    /** Code used for the codeless `user error:` shape `#error` and `#pragma error` print. */
    private const val USER_ERROR_CODE = "112"

    /** Code used for the codeless `user warning:` shape `#warning` prints. */
    private const val USER_WARNING_CODE = "240"

    /**
     * Table key for [kind], or `null` when no explanation exists for it.
     *
     * The compiler writes `error 017:`, but it writes `user error: msg` for `#error`
     * without any number; that shape maps to its own entry so the two are not confused.
     */
    private fun codeFor(kind: String, rawCode: String?): String? {
        if (rawCode != null) return rawCode
        return when (kind.trim().lowercase().replace(Regex("\\s+"), " ")) {
            "user error" -> USER_ERROR_CODE
            "user warning" -> USER_WARNING_CODE
            else -> null
        }
    }

    /** The text after `user error:` / `user warning:`, or empty when there is none. */
    private fun userMessage(line: String): String =
        USER_MESSAGE_REGEX.find(line)?.groupValues?.get(1)?.trim().orEmpty()

    /** Turns a raw compiler line into a record for [DiagnosticsStore]. */
    internal fun locatedDiagnostic(
        line: String,
        language: ContentConfig.AppLanguage,
        marker: String
    ): LocatedDiagnostic? {
        val match = DIAGNOSTIC_LOCATION_REGEX.find(line) ?: return null
        val kind = match.groupValues[3]
        val resolvedCode = codeFor(kind, match.groups[4]?.value) ?: return null
        val code = resolvedCode.trimStart('0').ifEmpty { "0" }
        if (code == EXEMPT_CODE_NO_ENTRY_POINT) return null
        val explanation = Explanations.explanationFor(code, language)
            ?: Explanations.explanationFor(resolvedCode, language)
            ?: noLocalExplanation(language)
        return LocatedDiagnostic(
            file = match.groupValues[1].trim(),
            line = match.groupValues[2].toIntOrNull() ?: return null,
            kind = kind.lowercase(),
            code = code,
            message = line.trim(),
            explainer = explainerText(kind, line, explanation, marker)
        )
    }

    /**
     * Markers a hint carried before the severity markers replaced them.
     *
     * Kept only so an older injected comment or an older log is still recognised as a
     * hint; nothing writes these any more.
     */
    private val LEGACY_EXPLAIN_PREFIX = listOf(
        "[alasan]", "[cause]", "[explicar]", "[obyasnenie]", "[paliwanag]",
    )

    /** True when [text] starts with a marker this app can recognise as a hint. */
    internal fun isHintMarker(text: String): Boolean {
        val n_text = text.trimStart()
        if (KIND_MARKERS.values.any { n_text.startsWith(it) }) return true
        return LEGACY_EXPLAIN_PREFIX.any { n_text.startsWith(it) }
    }

    /**
     * Quote patterns used to identify undefined symbols consistently for
     * compiler recovery and source-symbol matching.
     */
    private val QUOTED_SYMBOL_PATTERNS = listOf(
        Regex("""(?i)undefined\s+symbol\s*:?\s*"([^"]+)""""),
        Regex("""(?i)undefined\s+symbol\s*:?\s*'([^']+)'"""),
        Regex("""(?i)symbol\s+is\s+never\s+used\s*:?\s*"([^"]+)""""),
        Regex("""(?i)symbol\s+is\s+never\s+used\s*:?\s*'([^']+)'"""),
        Regex("""(?i)cannot\s+read\s+from\s+file\s+"([^"]+)""""),
        Regex("""(?i)cannot\s+write\s+to\s+file\s+"([^"]+)""""),
        Regex("""(?i)cannot\s+read\s+from\s+file\s*:?\s*(\S+)"""),
        Regex("""(?i)cannot\s+write\s+to\s+file\s*:?\s*(\S+)"""),
        // Generic fall-back: a trailing quoted token on the message line, e.g.
        // "tag mismatch: "x" is an integer" or unknown user messages.
        Regex("""""([^"]+)"""""),
        Regex("""'([^']{2,})'"""),
    )

    private fun noLocalExplanation(language: ContentConfig.AppLanguage): String = when (language) {
        ContentConfig.AppLanguage.ID -> "Penyebabnya belum terpetakan. Buka baris tersebut dan cek token di sekitarnya."
        ContentConfig.AppLanguage.ES -> "La causa no esta mapeada. Abre la linea y revisa los tokens cercanos."
        ContentConfig.AppLanguage.RU -> "Prichina ne opisana. Otkrojte stroku i proverte tokeny ryadom."
        ContentConfig.AppLanguage.TL -> "Hindi pa naka-map ang dahilan. Buksan ang linya at tingnan ang mga token sa paligid."
        ContentConfig.AppLanguage.EN -> "The cause is not mapped yet. Open the line and check the tokens around it."
    }

    /**
     * Prefix of every explanation, picked by the compiler's own severity word.
     *
     * These are not translated: the compiler prints `warning`, `error` and `fatal
     * error`, and the log that carries the hint already uses those words, so a reader
     * can match a hint to its line at a glance in every app language. The brackets are
     * doubled so the marker can never be confused with a Pascal `(*..*)` comment.
     */
    private val KIND_MARKERS = mapOf(
        "warning" to "<<warning>>",
        "user warning" to "<<warning>>",
        "fatal" to "<<fatal error>>",
        "fatal error" to "<<fatal error>>",
        "error" to "<<error>>",
        "user error" to "<<error>>",
    )

    /** Marker for the severity word [kind] the compiler printed on a line. */
    internal fun kindMarker(kind: String): String {
        val n_kind = kind.trim().lowercase().replace(Regex("\\s+"), " ")
        return when {
            n_kind.startsWith("fatal") -> "<<fatal error>>"
            n_kind == "warning" || n_kind == "user warning" -> "<<warning>>"
            n_kind == "error" || n_kind == "user error" -> "<<error>>"
            else -> "<<cause>>"
        }
    }

    /**
     * Fills compiler-format placeholders from the diagnostic line and removes its
     * repeated error prefix, leaving only the additional explanation.
     */
    internal fun explanationText(line: String, explanation: String): String {
        val quotedValues = QUOTED_VALUE_REGEX.findAll(line).map { match ->
            (match.groups[1]?.value ?: match.groups[2]?.value).orEmpty()
        }.toMutableList()
        // A bare path after `cannot read/write to file:` counts as one more quoted
        // value for the `%s` slots, so an extended clause that repeats the file name
        // (`File "%s" from the #include "%s" line`) still names the same file.
        if (quotedValues.isEmpty()) {
            UNQUOTED_FILE_PATH_REGEX.find(line)?.groupValues?.get(1)?.let { quotedValues.add(it.trim('.', ',', ';')) }
        }
        val argumentIndex = ARGUMENT_INDEX_REGEX.find(line)?.groupValues?.get(1).orEmpty()
        val lineIndex = LINE_INDEX_REGEX.find(line)?.groupValues?.get(1).orEmpty()
        val value = VALUE_NUMBER_REGEX.find(line)?.groupValues?.get(1).orEmpty()
        val characterCount = CHARACTER_COUNT_REGEX.find(line)?.groupValues?.get(1).orEmpty()
        val byteCount = BYTE_COUNT_REGEX.find(line)?.groupValues?.get(1).orEmpty()
        // `#error hello` prints `user error: hello` with no quotes at all, so the text
        // after the colon is the only place the value can come from.
        val userText = userMessage(line)
        var quotedValueIndex = 0

        val n_rendered = FORMAT_PLACEHOLDER_REGEX.replace(explanation) { match ->
            val filled = when (match.groupValues[1]) {
                "s" -> {
                    val index = quotedValueIndex++
                    quotedValues.getOrNull(index)
                        // Extended clauses repeat the values: `A A` (`the #include
                        // "%s" line`), `A B A` (`%d characters of
                        // "%s"`) and even `A B B A` (warning 230, `state "%s" in
                        // function "%s" ... function "%s" for state "%s"`). Once
                        // the sequential run is used up, cycle back in reverse so
                        // each pattern re-reads the value it named first.
                        ?: quotedValues.getOrNull(quotedValues.size - 1 - (index - quotedValues.size))
                            ?: quotedValues.lastOrNull()
                        // An empty `user error:` message must fall through to the sentinel too:
                        // the table writes `"%s"`, so leaving the value empty would print `""`
                        // instead of letting the cleanup below drop the quotes with it.
                        ?: userText.takeIf { it.isNotEmpty() }
                        ?: MISSING_STRING_VALUE
                }
                "d" -> {
                    val context = (
                        explanation.substring(0, match.range.first) +
                            explanation.substring(match.range.last + 1).substringBefore('.')
                        ).substringAfterLast('.').substringAfterLast(':')
                    when {
                        Regex("(?i)\\bargument\\b").containsMatchIn(context) -> argumentIndex
                        Regex("(?i)\\bline\\b").containsMatchIn(context) -> lineIndex
                        Regex("(?i)\\bvalue\\b").containsMatchIn(context) -> value
                        Regex("(?i)\\bcharacters?\\b").containsMatchIn(context) -> characterCount
                        // A repeated `%d` names the same number as its first
                        // occurrence (error 030: `line %d` then `line %d` again),
                        // so fall back to whichever number the line itself carried
                        // instead of printing nothing.
                        else -> listOf(argumentIndex, lineIndex, value, characterCount)
                            .firstOrNull { it.isNotEmpty() } ?: ""
                    }
                }
                "ld" -> byteCount
                else -> ""
            }
            // The value a placeholder stands for is the thing the user has to read
            // off the message, so every filled one is wrapped and painted gold. A
            // placeholder that found no value stays empty, as before - there is
            // nothing to read and therefore nothing to mark.
            when (filled) {
                MISSING_STRING_VALUE, "" -> filled
                else -> wrapPlaceholder(filled)
            }
        }
        val rendered = n_rendered
            .replace(Regex("""\(\s*(?:argument|value|started at line)\s*\)"""), "")
            .replace(Regex("""\(\s*bytes\s*\)"""), "")
            .replace("\"$MISSING_STRING_VALUE\"", "")
            .replace("'$MISSING_STRING_VALUE'", "")
            .replace(MISSING_STRING_VALUE, "")
            .replace(Regex("\\s{2,}"), " ")
            .replace(Regex("\\s+([.,;])"), "$1")
            .trim()

        // Codes are compared numerically so "017", "17" and the table's "001"
        // all match the code the compiler printed; neither side may be padded.
        // A codeless `user error:` line has no number to compare, so it is matched by the
        // same severity word the table entry opens with.
        fun stripKey(source: String): String? {
            val m = COMPILER_MESSAGE_REGEX.find(source) ?: return null
            val kind = m.groupValues[1].trim().lowercase().replace(Regex("\\s+"), " ")
            val number = m.groups[2]?.value?.trimStart('0')?.ifEmpty { "0" }
            return if (number != null) "$kind#$number" else kind
        }
        val sourceKey = stripKey(line)
        if (sourceKey != null && sourceKey == stripKey(rendered)) {
            val stripped = rendered.replaceFirst(
                Regex("""^(?i)(?:user\s+)?(?:fatal\s+error|warning|error)(?:\s+\d+)?:\s*"""),
                ""
            )
            return stripped.trim()
        }
        return rendered
    }

    /** `<<kind>>` prefix plus the rendered explanation, as printed and stored. */
    internal fun explainerText(
        kind: String,
        line: String,
        explanation: String,
        marker: String? = null
    ): String = (marker ?: kindMarker(kind)) + " " + explanationText(line, explanation)

    /**
     * Gold the filled `%d` / `%ld` / `%s` values are painted with.
     *
     * Two shades because one hue cannot clear contrast on both canvases: the bright gold
     * belongs to a dark surface, the deeper one to a white surface. They live here so the
     * output panel and the editor scheme paint the same value the same colour.
     */
    object Gold {
        /** Gold for a dark canvas; leads the eye without glowing. */
        const val ON_DARK = 0xFFFFD27A.toInt()

        /** Gold for a light canvas, deepened so it still clears 3:1 on white. */
        const val ON_LIGHT = 0xFFA16207.toInt()
    }

    private val paletteListeners = CopyOnWriteArrayList<(Boolean) -> Unit>()

    /** `true` while the dark-canvas gold applies; `null` before any interface reported. */
    @Volatile
    private var darkPalette: Boolean? = null

    /** Called with the current reading, and again whenever it changes. */
    internal fun onPaletteReady(observer: (Boolean) -> Unit) {
        paletteListeners += observer
        darkPalette?.let(observer)
    }

    /**
     * Publishes the canvas the compiler output is read on, as reported by the theme.
     *
     * Both the output panel and the editor scheme report here, so a value filled into an
     * explanation is the same gold wherever it is read. The last report wins: it comes
     * from the interface that is actually on screen.
     */
    fun bindPalette(dark: Boolean) {
        if (darkPalette == dark) return
        darkPalette = dark
        for (observer in paletteListeners) {
            runCatching { observer(dark) }
        }
    }

    /**
     * Characters that bracket a filled value in the plain explanation text.
     *
     * Compiler output is also copied and downloaded, so the bracket must survive the
     * output panel's own `**{{COMPILER}}` split unchanged - a real `[` would be read as the
     * start of a marker. `\u276E` / `\u276F` are not brackets for that regex, no Pawn
     * source types them, and they still read as angle brackets to a user.
     */
    internal val PLACEHOLDER_OPEN_TEXT = "\u276E"
    internal val PLACEHOLDER_CLOSE_TEXT = "\u276F"

    /** Wraps one filled value so every renderer can paint it gold. */
    internal fun wrapPlaceholder(value: String): String {
        if (value.isEmpty()) return ""
        return "$PLACEHOLDER_OPEN_TEXT$value$PLACEHOLDER_CLOSE_TEXT"
    }

    /**
     * True when [output] carries an `undefined symbol` hit naming [symbol].
     *
     * Read with the compiler's quoted-symbol patterns, so the recovery decision
     * uses the same diagnostic symbol the user sees in the explanation.
     */
    internal fun explainsUndefinedSymbol(output: String, symbol: String): Boolean {
        if (output.isBlank() || symbol.isBlank()) return false
        val n_symbol = symbol.trim()
        val n_undefinedLines = output.lineSequence().filter { line ->
            line.contains("undefined", ignoreCase = true) &&
                line.contains("symbol", ignoreCase = true)
        }
        for (line in n_undefinedLines) {
            val n_quoted = QUOTED_SYMBOL_PATTERNS.firstNotNullOfOrNull { pattern ->
                pattern.find(line)?.groupValues?.get(1)?.trim()
            }
            if (n_quoted != null && n_quoted.equals(n_symbol, ignoreCase = true)) return true
            // Unquoted spelling: `undefined symbol __addressof` (the newer
            // message shape writes the symbol without quotes).
            if (Regex("(?i)undefined\\s+symbol\\s*:?\\s+" + Regex.escape(n_symbol))
                    .containsMatchIn(line)
            ) return true
        }
        return false
    }

    /**
     * True when [output] is the `error 17: undefined symbol "__addressof"`
     * diagnostic that the `__addressof` handler reacts to.
     *
     * The explainer marks such a hit as `<<error>> undefined symbol "__addressof"`;
     * the raw compiler line is `error 17: undefined symbol "__addressof"`. Both
     * shapes are matched through [explainsUndefinedSymbol], so an explainer pass
     * and the raw compiler output decide the same way.
     */
    internal fun canBindAddressOf(output: String): Boolean =
        explainsUndefinedSymbol(output, "__addressof")

    /**
     * Source file the current compile is working on, remembered by [explainCompilerOutput].
     *
     * A clean run has no located line to read the path from, yet the file still has to
     * be named so its pending hints can be retired - hence this one-shot memo.
     */
    @Volatile
    private var lastSourcePath: String? = null

    /** Remembers which file the next clean run belongs to. */
    internal fun noteSourcePath(path: String?) {
        lastSourcePath = path
    }

    private fun currentSourcePath(): String? = lastSourcePath

    fun explainCompilerOutput(
        rawText: String,
        cacheDir: File,
        language: ContentConfig.AppLanguage = ContentConfig.AppLanguage.EN,
        sourcePath: String? = null
    ): String {
        if (!sourcePath.isNullOrBlank()) noteSourcePath(sourcePath)
        if (rawText.isBlank()) {
            // A clean run retires the stored record of the file. The comments
            // already in the buffer stay: removing them is the user's decision
            // (Discard), not the compiler's.
            recordDiagnostics(rawText, emptyList())
            return rawText
        }

        val n_language = ContentConfig.getInstanceOrNull()?.n_app_language ?: language
        val outputCache = File(cacheDir, "compiler_output_cache_${System.nanoTime()}.log")
        outputCache.writeText(rawText)

        val located = mutableListOf<LocatedDiagnostic>()
        val builder = StringBuilder()
        outputCache.useLines { lines ->
            lines.forEach { line ->
                builder.appendLine(line)
                // The explanation is keyed off the diagnostic occurrence: the severity
                // word *after* a `path(line) :` prefix (or one standing alone). Matching
                // any severity word anywhere made `error.pwn(5) : error 017` resolve to
                // the `error` inside the filename - which carries no code - so the line
                // got no explanation at all while a file named anything else did.
                val locationMatch = DIAGNOSTIC_LOCATION_REGEX.find(line)
                val match = when {
                    locationMatch != null -> locationMatch
                    // Codeless shapes (`user error: msg`) have no location prefix.
                    USER_MESSAGE_REGEX.containsMatchIn(line) -> COMPILER_MESSAGE_REGEX.find(line)
                    else -> null
                }
                // Every located error/warning also goes to the JSON the xed
                // editor later reads, so its hints match this run.
                locatedDiagnostic(line, n_language, kindMarker(match?.groupValues?.get(1).orEmpty()))
                    ?.let { located.add(it) }
                if (match != null) {
                    // The location regex (used on located lines) keeps the severity word
                    // in group 3 and the code in group 4; the bare message regex uses
                    // groups 1 and 2. Pick the right pair per matcher.
                    val isLocated = match === locationMatch
                    val kind = if (isLocated) match.groupValues[3] else match.groupValues[1]
                    val rawCode = codeFor(kind, if (isLocated) match.groups[4]?.value else match.groups[2]?.value)
                    if (rawCode != null) {
                        val code = rawCode.trimStart('0').ifEmpty { "0" }
                        val explanation = Explanations.explanationFor(code, n_language)
                            ?: Explanations.explanationFor(rawCode, n_language)
                            ?: noLocalExplanation(n_language)
                        val renderedExplanation = explanationText(line, explanation)
                        // The severity marker sits in brackets on its own, so a reader can
                        // tell a hint at a glance without the hint being localised.
                        builder.appendLine("    ${kindMarker(kind)} $renderedExplanation")
                    }
                }
            }
        }

        outputCache.delete()
        recordDiagnostics(rawText, located)
        // File-level checks that look the named file up on disk (Fatal error 100 and
        // friends). Only runs while the explainer is enabled; the task is part of the
        // data layer so the UI only displays what it returns.
        val inspected = Inspector.inspect(rawText, sourcePath, n_language)
        if (inspected.isNotEmpty()) {
            inspected.forEach { builder.appendLine(it) }
        }
        return builder.toString()
    }

    /**
     * Hands the located diagnostics of one run to [DiagnosticsStore].
     *
     * The store keeps no tombstones: each run replaces the record of the file it
     * compiled, and a clean run leaves the store without a record for it at all.
     * The comments already printed stay in the buffer either way - removing them
     * is the user's call (Discard or a manual save).
     */
    private fun recordDiagnostics(rawText: String, located: List<LocatedDiagnostic>) {
        val context = Runner.hostContext() ?: return
        // A failed persist is logged by DiagnosticsStore and must not abort the
        // explanation pass: the compiler output is still useful without the JSON.
        if (located.isEmpty()) {
            // Nothing located in this run: the file's record is dropped, so no
            // later pass prints a hint from an older run.
            currentSourcePath()?.let { path ->
                runCatching { DiagnosticsStore.record(context, path, emptyList()) }
                    .onFailure { android.util.Log.e("Compiler", "Failed to record diagnostics", it) }
            }
            return
        }
        // Hints are printed into the file the user has open, so a diagnostic found
        // inside an `#include` (`.../pawno/include/3DTryg.inc(120) : error 017`) has to be
        // recorded against the edited script. Keyed by the include path it would land in
        // a record no open tab ever asks for, and the hint silently never appeared.
        val target = currentSourcePath()?.takeIf { it.isNotBlank() }
        val grouped = located.groupBy { entry -> target ?: entry.file }
        for ((file, entries) in grouped) {
            val fromInclude = entries.any { it.file != file }
            runCatching {
                DiagnosticsStore.record(
                    context,
                    file,
                    entries.map { entry ->
                        DiagnosticsStore.Entry(
                            line = entry.line,
                            code = entry.code,
                            kind = entry.kind,
                            // Keep the message readable when it came from another file: the
                            // hint then still names where the compiler actually stopped.
                            message = if (fromInclude && entry.file != file) {
                                "${entry.message} [${entry.file.substringAfterLast('/').substringAfterLast('\\')}]"
                            } else {
                                entry.message
                            },
                            explainer = entry.explainer,
                            at = System.currentTimeMillis()
                        )
                    }
                )
            }.onFailure { android.util.Log.e("Compiler", "Failed to record diagnostics", it) }
        }
    }
}
