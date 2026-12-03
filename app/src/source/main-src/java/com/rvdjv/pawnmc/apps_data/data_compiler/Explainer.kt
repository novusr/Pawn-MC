package com.rvdjv.pawnmc.apps_data.data_compiler

import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import java.io.File

/**
 * Human readable explanation of raw compiler output.
 */
object Explainer {

    private const val MISSING_STRING_VALUE = "\u0000"
    private val COMPILER_MESSAGE_REGEX = Regex("""(?i)(warning|error|fatal)\s+(\d+)""")
    private val ARGUMENT_INDEX_REGEX = Regex("""(?i)\bargument\s+(\d+)\b""")
    private val LINE_INDEX_REGEX = Regex("""(?i)\bstarted\s+at\s+line\s+(\d+)\b""")
    private val VALUE_NUMBER_REGEX = Regex("""(?i)\bvalue\s+(-?\d+)\b""")
    private val CHARACTER_COUNT_REGEX = Regex("""(?i)\b(\d+)\s+characters?\b""")
    private val BYTE_COUNT_REGEX = Regex("""(?i)\b(\d+)\s+bytes?\b""")
    private val FORMAT_PLACEHOLDER_REGEX = Regex("""%(ld|d|s)\b""")
    private val QUOTED_VALUE_REGEX = Regex(""""([^"]*)"|'([^']+)'""")

    /**
     * Shape of a diagnostic line the Pawn compilers emit:
     * `<path>(<line>) : error 017: undefined symbol "x"`.
     *
     * The line number and the code both get recorded into
     * `Documents/PawnMC/compiler/injector_data.json` so the xed editor can later match
     * a stored explainer with the line the user is on.
     */
    private val DIAGNOSTIC_LOCATION_REGEX = Regex(
        """(?i)^\s*(.+?)\((\d+)\)\s*:?\s*(warning|error|fatal)\s+(\d+)"""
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

    /** Turns a raw compiler line into a record for [DiagnosticsStore]. */
    internal fun locatedDiagnostic(
        line: String,
        language: ContentConfig.AppLanguage,
        marker: String
    ): LocatedDiagnostic? {
        val match = DIAGNOSTIC_LOCATION_REGEX.find(line) ?: return null
        val rawCode = match.groupValues[4]
        val code = rawCode.trimStart('0').ifEmpty { "0" }
        if (code == EXEMPT_CODE_NO_ENTRY_POINT) return null
        val explanation = Explanations.explanationFor(code, language)
            ?: Explanations.explanationFor(rawCode, language)
            ?: noLocalExplanation(language)
        return LocatedDiagnostic(
            file = match.groupValues[1].trim(),
            line = match.groupValues[2].toIntOrNull() ?: return null,
            kind = match.groupValues[3].lowercase(),
            code = code,
            message = line.trim(),
            explainer = "$marker ${explanationText(line, explanation)}"
        )
    }

    /** The `[cause]` marker prefix, localised per app language. */
    private val EXPLAIN_PREFIX = mapOf(
        ContentConfig.AppLanguage.ID to "[alasan]",
        ContentConfig.AppLanguage.EN to "[cause]",
        ContentConfig.AppLanguage.ES to "[explicar]",
        ContentConfig.AppLanguage.RU to "[obyasnenie]",
        ContentConfig.AppLanguage.TL to "[paliwanag]",
    )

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
        ContentConfig.AppLanguage.ID -> "Belum ada penjelasan lokal untuk pesan ini. Cek referensi error Pawn untuk detailnya."
        ContentConfig.AppLanguage.ES -> "¡Vaya! Aún no tenemos una explicación para este mensaje. Consulta la referencia de errores de Pawn."
        ContentConfig.AppLanguage.RU -> "Poka ne nashli obyasnenie dlya etogo soobshcheniya. Podrobnosti est v spravochnike oshibok Pawn."
        ContentConfig.AppLanguage.TL -> "Wala pang paliwanag para sa mensaheng ito. Tingnan ang Pawn error reference para sa detalye."
        ContentConfig.AppLanguage.EN -> "No explanation for this one yet! Check the Pawn error reference for details."
    }

    /**
     * Fills compiler-format placeholders from the diagnostic line and removes its
     * repeated error prefix, leaving only the additional explanation.
     */
    internal fun explanationText(line: String, explanation: String): String {
        val quotedValues = QUOTED_VALUE_REGEX.findAll(line).map { match ->
            (match.groups[1]?.value ?: match.groups[2]?.value).orEmpty()
        }.toList()
        val argumentIndex = ARGUMENT_INDEX_REGEX.find(line)?.groupValues?.get(1).orEmpty()
        val lineIndex = LINE_INDEX_REGEX.find(line)?.groupValues?.get(1).orEmpty()
        val value = VALUE_NUMBER_REGEX.find(line)?.groupValues?.get(1).orEmpty()
        val characterCount = CHARACTER_COUNT_REGEX.find(line)?.groupValues?.get(1).orEmpty()
        val byteCount = BYTE_COUNT_REGEX.find(line)?.groupValues?.get(1).orEmpty()
        var quotedValueIndex = 0

        val rendered = FORMAT_PLACEHOLDER_REGEX.replace(explanation) { match ->
            when (match.groupValues[1]) {
                "s" -> quotedValues.getOrNull(quotedValueIndex++)
                    ?: quotedValues.lastOrNull()
                    ?: MISSING_STRING_VALUE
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
                        else -> ""
                    }
                }
                "ld" -> byteCount
                else -> ""
            }
        }.replace(Regex("""\(\s*(?:argument|value|started at line)\s*\)"""), "")
            .replace(Regex("""\(\s*bytes\s*\)"""), "")
            .replace("\"$MISSING_STRING_VALUE\"", "")
            .replace("'$MISSING_STRING_VALUE'", "")
            .replace(MISSING_STRING_VALUE, "")
            .replace(Regex("\\s{2,}"), " ")
            .replace(Regex("\\s+([.,;])"), "$1")
            .trim()

        val sourceCode = COMPILER_MESSAGE_REGEX.find(line)?.groupValues?.get(2)?.toIntOrNull()
        val explanationMatch = COMPILER_MESSAGE_REGEX.find(rendered)
        val explanationCode = explanationMatch?.groupValues?.get(2)?.toIntOrNull()
        if (sourceCode != null && sourceCode == explanationCode) {
            val stripped = rendered.replaceFirst(
                Regex("""^(?i)(warning|error|fatal)\s+\d+:\s*"""),
                ""
            )
            return stripped.trim()
        }
        return rendered
    }

    /** Localised `[cause]` marker for [language]. */
    internal fun explainMarker(language: ContentConfig.AppLanguage): String =
        EXPLAIN_PREFIX[language] ?: "[cause]"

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
        val marker = explainMarker(n_language)
        val outputCache = File(cacheDir, "compiler_output_cache_${System.nanoTime()}.log")
        outputCache.writeText(rawText)

        val located = mutableListOf<LocatedDiagnostic>()
        val builder = StringBuilder()
        outputCache.useLines { lines ->
            lines.forEach { line ->
                builder.appendLine(line)
                // Every located error/warning also goes to the JSON the xed
                // editor later reads, so its `[cause]` hints match this run.
                locatedDiagnostic(line, n_language, marker)?.let { located.add(it) }
                val match = COMPILER_MESSAGE_REGEX.find(line)
                if (match != null) {
                    val rawCode = match.groupValues[2]
                    val code = rawCode.trimStart('0').ifEmpty { "0" }
                    val explanation = Explanations.explanationFor(code, n_language)
                        ?: Explanations.explanationFor(rawCode, n_language)
                        ?: noLocalExplanation(n_language)
                    val renderedExplanation = explanationText(line, explanation)
                    // Marker with explicit padding so interfaces that colourise the
                    // token by substring keep matching it even when the hint text is
                    // long enough to wrap.
                    builder.appendLine("    $marker $renderedExplanation")
                }
            }
        }

        outputCache.delete()
        recordDiagnostics(rawText, located)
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
        if (located.isEmpty()) {
            // Nothing located in this run: the file's record is dropped, so no
            // later pass prints a hint from an older run.
            currentSourcePath()?.let { path -> DiagnosticsStore.record(context, path, emptyList()) }
            return
        }
        val grouped = located.groupBy { it.file }
        for ((file, entries) in grouped) {
            DiagnosticsStore.record(
                context,
                file,
                entries.map { entry ->
                    DiagnosticsStore.Entry(
                        line = entry.line,
                        code = entry.code,
                        kind = entry.kind,
                        message = entry.message,
                        explainer = entry.explainer,
                        at = System.currentTimeMillis()
                    )
                }
            )
        }
    }
}
