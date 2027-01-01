package com.rvdjv.pawnmc.apps_data.data_compiler

import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import java.io.File

/**
 * Facade of the compiler layer, forwarding to the focused helpers.
 */
object Compiler {

    /** True when auto-detection and alternative switching are disabled by the user. */
    fun isForcedModeEnabled(): Boolean = Runner.isForcedModeEnabled()

    internal fun compilerVersionForMode(
        forcedMode: Boolean,
        selectedVersion: ContentConfig.CompilerVersion,
        detectedVersion: ContentConfig.CompilerVersion?
    ): ContentConfig.CompilerVersion =
        Runner.compilerVersionForMode(forcedMode, selectedVersion, detectedVersion)

    /** Resets the compile alternative state for this session. */
    fun resetSessionState() = Runner.resetSessionState()

    internal fun shouldRecoverAddressOf(output: String): Boolean =
        output.contains("__addressof", ignoreCase = true)

    /**
     * Auto-switch driven purely by the compiler output: `__addressof` under
     * 3.10.11 is ignored, under 3.10.7 in Auto mode the stored version becomes 3.10.11.
     * Forced mode never rewrites the stored version.
     */
    fun bindAddressOfPolicy(output: String, runningVersion: ContentConfig.CompilerVersion) =
        Runner.bindAddressOfPolicy(output, runningVersion)

    /**
     * Pins [version] as the one and only compiler: stores the version and turns
     * Forced mode on, so Auto detection and the automatic alternative cannot pull the
     * next compile back to another version.
     */
    fun bindForcedContentVersion(version: ContentConfig.CompilerVersion) =
        Runner.bindForcedContentVersion(version)

    /**
     * Resolves the version a compile for [sourcePath] must run with.
     *
     * Forced mode pins the stored selection; Auto mode only prefers a nearby
     * compiler when one was detected and otherwise keeps the stored selection.
     */
    fun resolveCompileVersion(
        sourcePath: String,
        selectedVersion: ContentConfig.CompilerVersion,
        detectedVersion: ContentConfig.CompilerVersion? = null,
        forcedMode: Boolean = isForcedModeEnabled()
    ): ContentConfig.CompilerVersion =
        compilerVersionForMode(forcedMode, selectedVersion, detectedVersion)

    /** Loaded native compiler version, or null before the first compile. */
    fun getLoadedVersion(): ContentConfig.CompilerVersion? = Runner.getLoadedVersion()

    /**
     * Points the compiler at `Documents/PawnMC/library/`, where the per-ABI archive is
     * unpacked. Called once from the app entry point.
     */
    fun attachHost(context: android.content.Context?) = Runner.attachHost(context)

    /** `Documents/PawnMC/library/<abi>`, the folder the compile reads its `.so` from. */
    fun libraryDirectory(): File? = Runner.libraryDirectory()

    /** True when switching to [requestedVersion] needs an app restart. */
    fun isRestartRequired(requestedVersion: ContentConfig.CompilerVersion): Boolean =
        Runner.isRestartRequired(requestedVersion)

    /** True when the error count in [output] reaches the alternative [threshold]. */
    internal fun shouldRetryWithAlternative(output: String, threshold: Int = Names.AUTO_ALTERNATIVE_ERROR_THRESHOLD): Boolean =
        Runner.shouldRetryWithAlternative(output, threshold)

    /** Highest error total found in compiler output. */
    internal fun extractErrorCount(output: String): Int = Runner.extractErrorCount(output)

    /** Nearby compiler version mapped to a supported PawnMC version, or null. */
    fun detectCompilerVersionForFile(sourceFile: String): ContentConfig.CompilerVersion? =
        Detection.detectCompilerVersionForFile(sourceFile)

    /** Best nearby compiler match for [sourceFile], or null. */
    fun detectNearbyCompiler(sourceFile: String): Detection.NearbyCompilerMatch? =
        Detection.detectNearbyCompiler(sourceFile)

    /** Selects one real, existing conventional include folder next to [sourceFile], if any. */
    fun discoverRelevantIncludePaths(sourceFile: String, knownPaths: List<String> = emptyList()): List<String> =
        Detection.discoverRelevantIncludePaths(sourceFile, knownPaths)

    /** Lowercases every double-quoted static `#include` reference of a source. */
    fun lowercaseIncludeReferences(content: String): String =
        CaseConversion.lowercaseIncludeReferences(content)

    /** Folder that receives the untouched copy of [workingDir]. */
    fun backupDirFor(workingDir: File): File = CaseConversion.backupDirFor(workingDir)

    /** Replaces the backup with a snapshot of the current working folder. */
    fun refreshBackupForCompile(workingDir: File): Boolean =
        CaseConversion.refreshBackupForCompile(workingDir)

    /** True when [workingDir] still has to be converted. */
    fun needsConversion(workingDir: File, rememberedBackupDir: String? = null): Boolean =
        CaseConversion.needsConversion(workingDir, rememberedBackupDir)

    /** Backs up the folder of the browsed file and lowercases it for a case sensitive filesystem. */
    fun convertFolderToLowerCase(
        selectedFilePath: String,
        rememberedBackupDir: String? = null
    ): CaseConversion.ConversionResult =
        CaseConversion.convertFolderToLowerCase(selectedFilePath, rememberedBackupDir)

    /** Finds a file inside [dir] whose name matches [name] ignoring case. */
    fun findFileIgnoreCase(dir: File, name: String): File? =
        CaseConversion.findFileIgnoreCase(dir, name)

    /** Starts the native Pawn compiler job for the selected source file. */
    fun compile(
        sourceFile: String,
        options: List<String> = emptyList(),
        version: ContentConfig.CompilerVersion =
            ContentConfig.getInstanceOrNull()?.n_compiler_version ?: ContentConfig.CompilerVersion.V3107
    ): Pair<Int, String> = Runner.compile(sourceFile, options, version)

    /** Runs a console-specified pawncc invocation without GUI options or automatic alternative. */
    fun compileManual(
        sourceFile: String,
        options: List<String>,
        version: ContentConfig.CompilerVersion
    ): Pair<Int, String> = Runner.compileManual(sourceFile, options, version)

    internal fun compilerArgumentsForManual(sourceFile: String, options: List<String>): List<String> =
        Runner.compilerArgumentsForManual(sourceFile, options)

    internal fun compilerOptionsForVersion(
        options: List<String>,
        version: ContentConfig.CompilerVersion
    ): List<String> = Runner.compilerOptionsForVersion(options, version)

    internal fun compilerArgumentsForVersion(
        sourceFile: String,
        options: List<String>,
        version: ContentConfig.CompilerVersion
    ): List<String> = Runner.compilerArgumentsForVersion(sourceFile, options, version)

    /**
     * Attaches explanations to [rawText] and refreshes `injector_data.json`.
     *
     * [sourcePath] names the file that was just compiled; it is what lets a clean run
     * retire that file's pending hints without touching the comments the user kept.
     */
    fun explainCompilerOutput(
        rawText: String,
        cacheDir: File,
        language: ContentConfig.AppLanguage = ContentConfig.AppLanguage.EN,
        sourcePath: String? = null
    ): String = Explainer.explainCompilerOutput(rawText, cacheDir, language, sourcePath)

    /**
     * Returns the last captured compiler output from the native layer.
     *
     * @return output string or empty when not initialized
     */
    fun getCapturedOutput(): String = Runner.getCapturedOutput()

    /**
     * True when [output] carries a located error/warning of the Pawn compilers.
     *
     * Used by the editor to decide whether a finished run has anything for the
     * explainer to analyse: "shown only when warnings or errors exist" is expressed by
     * this predicate, while the JSON is still refreshed on every run so the hints
     * recorded by an earlier run keep their state.
     */
    fun hasLocatedDiagnostics(output: String): Boolean =
        output.lineSequence().any { line -> LOCATED_DIAGNOSTIC.containsMatchIn(line) }

    /**
     * A located diagnostic: `file.pwn(12) : error 017:` or the codeless
     * `file.pwn(12) : user error:` shape `#error` prints.
     */
    private val LOCATED_DIAGNOSTIC =
        Regex("""\(\d+\)\s*:?\s*(?i:(?:user\s+)?warning|(?:user\s+|fatal\s+)?error|fatal)(?:\s+\d+)?""")

    /**
     * Returns the last captured compiler errors from the native layer.
     *
     * @return error string or empty when not initialized
     */
    fun getCapturedErrors(): String = Runner.getCapturedErrors()
}
