package com.rvdjv.pawnmc.apps_data.data_compiler

import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import java.io.File

/**
 * Post-compile file checks that answer "what does this error mean, concretely?".
 *
 * The explainer text for `Fatal error 100: cannot read from file` only says the file
 * cannot be read; this layer actually looks for the file so the console can print
 * where it is (or that it is not there) and what to do about it.
 *
 * One pass, cheap: each searched folder is listed once and compared case-insensitively
 * against the candidate names (a `File.exists()` probe per candidate cannot tell
 * capitals apart on `/storage/emulated`, which is case-insensitive).
 *
 * The registry is keyed by error code so later codes can plug in their own check; only
 * code 100 is registered today. It only runs while the explainer is enabled in settings
 * (the same switch that gates hint injection).
 */
object Inspector {

    /** An error code this layer knows how to inspect. */
    interface Check {
        val code: String

        fun run(
            rawText: String,
            sourcePath: String?,
            language: ContentConfig.AppLanguage,
            config: ContentConfig?
        ): List<String>
    }

    private const val CODE_CANNOT_READ_FILE = "100"

    private val CHECKS: List<Check> = listOf(FileReadCheck(CODE_CANNOT_READ_FILE))

    /** Extensions tried next to the name the compiler printed (`xxx` -> `xxx.pwn`, ...). */
    private val CANDIDATE_EXTENSIONS = listOf("pwn", "inc", "p", "pawn")

    /**
     * Matches the quoted file name after `cannot read from file:` (or the unquoted tail
     * when no quotes are present). The name must be captured completely - a lazy
     * capture with an optional closing quote previously returned only the first letter
     * (`Another` -> `A`).
     */
    private val FILE_100_REGEX = Regex(
        """(?i)fatal\s+error\s+100\s*:\s*cannot\s+read\s+from\s+file\s*:\s*(?:"([^"\r\n]+)"|([^\r\n]+))"""
    )

    /** The file name a [FILE_100_REGEX] match captured (quoted group first, then bare tail). */
    internal fun capturedFileName(match: MatchResult): String? {
        val quoted = match.groupValues[1].trim()
        if (quoted.isNotEmpty()) return quoted
        return match.groupValues[2].trim().trim('"').ifBlank { null }
    }

    /**
     * Candidate file names to look up for the name the compiler printed.
     *
     * The printed name is tried as-is first; when that is not found and the name ends
     * with a dot, the dot is removed first and the Pawn extensions are appended again
     * (`name.pwn` -> `name.pwn`, `name.inc`, `name.p`, `name.pawn`; `name.pwn.` ->
     * `name.pwn.`, `name.pwn`, `name.inc`, `name.p`, `name.pawn`).
     */
    internal fun candidateNames(name: String): List<String> {
        val clean = name.replace('\\', '/').substringAfterLast('/')
        val trimmed = clean.trimEnd('.')
        val extension = trimmed.substringAfterLast('.', "").lowercase()
        val base = if (extension in CANDIDATE_EXTENSIONS) trimmed.substringBeforeLast('.') else trimmed
        return (listOf(clean, trimmed) + CANDIDATE_EXTENSIONS.map { "$base.$it" })
            .filter { it.isNotBlank() }
            .distinct()
    }

    private val PLACEHOLDER_REGEX = Regex("""%(?:ld|d|s)\b""")

    /** True when the explainer is switched on in settings (same gate as hint injection). */
    fun isEnabled(config: ContentConfig?): Boolean =
        config?.let { it.n_explain_output || it.n_explain_auto } ?: false

    /**
     * Runs every registered check against [rawText] and returns the extra console lines.
     *
     * Empty when the explainer is disabled or no check matched.
     */
    fun inspect(
        rawText: String,
        sourcePath: String?,
        language: ContentConfig.AppLanguage,
        config: ContentConfig? = ContentConfig.getInstanceOrNull()
    ): List<String> {
        if (rawText.isBlank() || !isEnabled(config)) return emptyList()
        val out = mutableListOf<String>()
        for (check in CHECKS) {
            out += check.run(rawText, sourcePath, language, config)
        }
        return out
    }

    /** Looks the file named in `Fatal error 100` up in the source folder and include paths. */
    private class FileReadCheck(override val code: String) : Check {

        override fun run(
            rawText: String,
            sourcePath: String?,
            language: ContentConfig.AppLanguage,
            config: ContentConfig?
        ): List<String> {
            val names = rawText.lineSequence()
                .mapNotNull { FILE_100_REGEX.find(it)?.let { m -> capturedFileName(m) } }
                .filter { it.isNotBlank() }
                .distinct()
                .toList()
            if (names.isEmpty()) return emptyList()

            val searchDirs = searchDirectories(sourcePath, config)
            val out = mutableListOf<String>()
            for (name in names) {
                out += inspectFile(name, searchDirs, language)
            }
            return out
        }

        private fun inspectFile(
            name: String,
            searchDirs: List<File>,
            language: ContentConfig.AppLanguage
        ): List<String> {
            val candidates = Inspector.candidateNames(name)
            var exact: File? = null
            var caseDiffers: File? = null
            var extensionDiffers: File? = null
            val wantedExtension = name.substringAfterLast('.', "").lowercase()
            for (dir in searchDirs) {
                val files = runCatching { dir.listFiles() }.getOrNull()
                    ?.filter { it.isFile }
                    .orEmpty()
                if (files.isEmpty()) continue
                // Exact name first.
                val exactHit = files.firstOrNull { it.name == name }
                if (exactHit != null) {
                    exact = exactHit
                    break
                }
                // Case-insensitive match among the candidate names.
                val lowerCandidates = candidates.map { it.lowercase() }
                val ciHit = files.firstOrNull { it.name.lowercase() in lowerCandidates }
                if (ciHit != null) {
                    val hitExtension = ciHit.extension.lowercase()
                    val extensionChanged = wantedExtension.isNotEmpty() && hitExtension != wantedExtension
                    if (extensionChanged) {
                        if (extensionDiffers == null) extensionDiffers = ciHit
                    } else if (caseDiffers == null) {
                        caseDiffers = ciHit
                    }
                }
            }

            val found: File? = exact ?: caseDiffers ?: extensionDiffers
            val lines = mutableListOf<String>()
            lines += "@error: ${errorLine(name, language)}"
            lines += "@path: ${found?.absolutePath ?: "not found"}"
            lines += "@suggestion: ${suggestion(name, exact, caseDiffers, extensionDiffers, language)}"
            return lines
        }

        /**
         * Folders searched: the folder of the compiled `.pwn` first (the current path an
         * include lookup starts from), then every configured include path.
         */
        private fun searchDirectories(sourcePath: String?, config: ContentConfig?): List<File> {
            val dirs = mutableListOf<File>()
            sourcePath?.takeIf { it.isNotBlank() }?.let { path ->
                File(path).parentFile?.let { dirs += it }
            }
            config?.n_include_paths.orEmpty().forEach { path ->
                if (path.isNotBlank()) dirs += File(path)
            }
            return dirs
                .filter { it.isDirectory }
                .distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
        }

        /** The `@error` text: raw line plus the localized explanation for code 100. */
        private fun errorLine(name: String, language: ContentConfig.AppLanguage): String {
            val raw = "Fatal error 100: cannot read from file: \"$name\""
            val template = Explanations.explanationFor("100", language)
            if (template.isNullOrBlank()) return raw
            val filled = PLACEHOLDER_REGEX.replace(template) { name }
            // The template repeats the raw sentence; keep only its extra sentence so
            // the console line does not say the same thing twice.
            val extras = filled.split(". ").drop(1).joinToString(". ")
            return if (extras.isBlank()) raw else "$raw. $extras"
        }

        private data class Localized(val id: String, val en: String, val tl: String, val es: String, val ru: String)

        private fun pick(language: ContentConfig.AppLanguage, text: Localized): String =
            when (language) {
                ContentConfig.AppLanguage.ID -> text.id
                ContentConfig.AppLanguage.TL -> text.tl
                ContentConfig.AppLanguage.ES -> text.es
                ContentConfig.AppLanguage.RU -> text.ru
                else -> text.en
            }

        private fun suggestion(
            name: String,
            exact: File?,
            caseDiffers: File?,
            extensionDiffers: File?,
            language: ContentConfig.AppLanguage
        ): String = when {
            exact != null -> pick(language, Localized(
                id = "berkas ada dan bisa ditemukan — penyebabnya bukan keberadaan berkas; periksa kembali baris #include dan izin baca berkasnya.",
                en = "the file exists and was found — the cause is not the file's existence; re-check the #include line and the file's read permission.",
                tl = "nahanap ang file at umiral — hindi ang pag-iral nito ang sanhi; suriin muli ang #include at ang read permission ng file.",
                es = "el archivo existe y se encontró — la causa no es su existencia; revise la línea #include y el permiso de lectura del archivo.",
                ru = "fajl sushchestvuet i najden — prichina ne v ego nalichii; prover'te stroku #include i prava chteniya fajla."
            ))
            caseDiffers != null -> pick(language, Localized(
                id = "berkas ditemukan dengan penulisan kapital berbeda (`${caseDiffers.name}`) — samakan penulisan di #include dengan nama berkas sebenarnya.",
                en = "the file was found with different capitalization (`${caseDiffers.name}`) — match the #include spelling to the actual file name.",
                tl = "nahanap ang file na may ibang pagpapakapitolyo (`${caseDiffers.name}`) — itugma ang #include sa aktwal na pangalan ng file.",
                es = "el archivo se encontró con mayúsculas diferentes (`${caseDiffers.name}`) — ajuste el #include al nombre real del archivo.",
                ru = "fajl najden s drugim registro (${caseDiffers.name}) — privedite #include v sootvetstvie s real'nym imenem fajla."
            ))
            extensionDiffers != null -> pick(language, Localized(
                id = "berkas ditemukan sebagai `${extensionDiffers.name}` — sesuaikan #include atau ganti ekstensi berkasnya.",
                en = "the file was found as `${extensionDiffers.name}` — adjust the #include or rename the file's extension.",
                tl = "nahanap ang file bilang `${extensionDiffers.name}` — itugma ang #include o palitan ang extension ng file.",
                es = "el archivo se encontró como `${extensionDiffers.name}` — ajuste el #include o cambie la extensión del archivo.",
                ru = "fajl najden kak ${extensionDiffers.name} — skorrektirujte #include ili izmenite rasshirenie fajla."
            ))
            else -> pick(language, Localized(
                id = "berkas benar-benar tidak ada di folder gamemode maupun include path yang dikonfigurasi — buat berkasnya, pindahkan include ke folder include, atau perbaiki include path di pengaturan.",
                en = "the file is truly missing from the gamemode folder and the configured include paths — create it, move the include into the include folder, or fix the include paths in settings.",
                tl = "talagang wala ang file sa gamemode folder o sa mga naka-configure na include path — gawin ito, ilipat ang include sa include folder, o ayusin ang include paths sa settings.",
                es = "el archivo no está en la carpeta gamemode ni en las rutas include configuradas — créelo, mueva el include a la carpeta include o corrija las rutas include en ajustes.",
                ru = "fajl otsutstvuet v papke gamemode i v nastroennykh putyakh include — sozdajte ego, perenesite include v papku include ili isprav'te puti include v nastroykakh."
            ))
        }
    }
}