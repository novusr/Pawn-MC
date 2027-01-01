package com.rvdjv.pawnmc.apps_data.data_compiler

import com.rvdjv.pawnmc.apps_data.data_compiler.Names.COMPILER_BINARY_NAMES
import com.rvdjv.pawnmc.apps_data.data_compiler.Names.INCLUDE_PATH_VARIANTS
import com.rvdjv.pawnmc.apps_data.data_compiler.Names.STR_PAWNO_DIR_NAME
import com.rvdjv.pawnmc.apps_data.data_compiler.Names.STR_QAWNO_DIR_NAME
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Discovery of a native Pawn compiler next to the opened source.
 */
object Detection {

    private val PRODUCT_VERSION_REGEX = """\b\d+\.\d+\.\d+\b""".toRegex()
    private val compilerMetadataCache = ConcurrentHashMap<String, CachedCompilerMetadata>()

    data class NearbyCompilerMatch(
        val version: ContentConfig.CompilerVersion,
        val filePath: String,
        val productVersion: String?,
        val sizeBytes: Long,
        val md5: String?
    )

    private data class CompilerMetadata(
        val version: ContentConfig.CompilerVersion?,
        val productVersion: String?,
        val sizeBytes: Long,
        val md5: String?
    )

    private data class CachedCompilerMetadata(
        val sizeBytes: Long,
        val lastModified: Long,
        val metadata: CompilerMetadata
    )

    /** Nearby compiler version mapped to a supported PawnMC version, or null. */
    fun detectCompilerVersionForFile(sourceFile: String): ContentConfig.CompilerVersion? {
        val n_config = ContentConfig.getInstanceOrNull()
        if (n_config?.n_forced_compiler_mode == true) {
            // Forced mode pins the stored version: never read the disk to pick
            // another one, and never let the metadata cache feed a different version
            // into a forced compile.
            n_config.n_detected_compiler_product_version = null
            n_config.n_detected_compiler_size_bytes = 0L
            n_config.n_detected_compiler_md5 = null
            return null
        }

        val n_match = detectNearbyCompiler(sourceFile) ?: return null
        if (n_config != null) {
            n_config.n_detected_compiler_product_version = n_match.productVersion
            n_config.n_detected_compiler_size_bytes = n_match.sizeBytes
            n_config.n_detected_compiler_md5 = n_match.md5
        }
        return n_match.version
    }

    /** Best nearby compiler match for [sourceFile], or null. */
    fun detectNearbyCompiler(sourceFile: String): NearbyCompilerMatch? {
        val source = File(sourceFile)
        if (!source.exists() || source.extension.isBlank()) return null

        val sr_root = linkedSetOf<File>()
        var dir = source.parentFile
        var depth = 0
        while (dir != null && depth < 6) {
            sr_root += dir
            sr_root += File(dir, STR_PAWNO_DIR_NAME)
            sr_root += File(dir, STR_QAWNO_DIR_NAME)
            dir = dir.parentFile
            depth += 1
        }

        val compilerNames = COMPILER_BINARY_NAMES

        for (root in sr_root) {
            val rootCandidates = listOf(
                root,
                File(root, STR_PAWNO_DIR_NAME)
            )

            val candidates = rootCandidates.flatMap { baseDir ->
                compilerNames.map { name -> File(baseDir, name) }
            }.distinctBy { it.absolutePath }

            for (candidate in candidates) {
                if (!candidate.exists() || !candidate.isFile) continue
                val metadata = readCompilerMetadata(candidate)
                val version = metadata.version ?: continue
                return NearbyCompilerMatch(
                    version = version,
                    filePath = candidate.absolutePath,
                    productVersion = metadata.productVersion,
                    sizeBytes = metadata.sizeBytes,
                    md5 = metadata.md5
                )
            }
        }

        return null
    }

    /**
     * Selects one existing conventional include folder next to [sourceFile].
     *
     * Only real folders are reported: a path is returned when it already exists on disk,
     * and an empty list when none of the conventional layouts is there. The old stable
     * `projectRoot/include` default was returned even when the folder did not exist, and
     * the caller created it - in the app cache, for a staged document. That empty folder
     * then sat in the include list of a project that actually keeps its headers in
     * `pawno/include`, so the compiler was handed the wrong search root.
     */
    fun discoverRelevantIncludePaths(sourceFile: String, knownPaths: List<String> = emptyList()): List<String> {
        val known = knownPaths.asSequence()
            .map { ContentConfig.includePathKey(it) }
            .filter { it.isNotBlank() && it != "/" }
            .toSet()

        val sourceDir = File(sourceFile).absoluteFile.parentFile ?: return emptyList()
        val projectRoot = if (sourceDir.name.equals("gamemodes", ignoreCase = true)) {
            sourceDir.parentFile ?: sourceDir
        } else {
            sourceDir
        }

        // Nearest location first: a project whose headers live in `gamemodes/include`
        // must win over a same-named folder further up the tree.
        val candidateRoots = linkedSetOf(projectRoot, sourceDir)
        sourceDir.parentFile?.let { candidateRoots += it }
        detectNearbyCompiler(sourceFile)?.filePath?.let { compilerPath ->
            File(compilerPath).parentFile?.let { compilerDir ->
                candidateRoots += if (compilerDir.name.equals(STR_PAWNO_DIR_NAME, ignoreCase = true)) {
                    compilerDir.parentFile ?: compilerDir
                } else {
                    compilerDir
                }
            }
        }

        val existing = INCLUDE_PATH_VARIANTS.asSequence()
            .flatMap { variant -> candidateRoots.asSequence().map { root -> File(root, variant) } }
            .firstOrNull { candidate -> runCatching { candidate.isDirectory }.getOrDefault(false) }
            ?: return emptyList()

        val normalizedPath = ContentConfig.normalPath(existing.absolutePath)
        val key = ContentConfig.includePathKey(normalizedPath)
        return if (key.isBlank() || key == "/" || key in known) emptyList() else listOf(normalizedPath)
    }

    /** Reads product version, size and MD5 from a detected pawncc binary. */
    private fun readCompilerMetadata(file: File): CompilerMetadata {
        val n_cacheKey = file.absolutePath
        val n_sizeBytes = file.length()
        val n_lastModified = file.lastModified()
        val n_cached = compilerMetadataCache[n_cacheKey]
        if (n_cached != null &&
            n_cached.sizeBytes == n_sizeBytes &&
            n_cached.lastModified == n_lastModified
        ) {
            return n_cached.metadata
        }

        val n_bytes = runCatching { file.readBytes() }.getOrElse {
            return CompilerMetadata(null, null, n_sizeBytes, null)
        }
        val n_utf16Text = runCatching { String(n_bytes, Charsets.UTF_16LE) }.getOrElse { "" }
        val n_backupText = runCatching { String(n_bytes, Charsets.ISO_8859_1) }.getOrElse { "" }
        val n_productVersion = PRODUCT_VERSION_REGEX.find(n_utf16Text)?.value
            ?: PRODUCT_VERSION_REGEX.find(n_backupText)?.value
        val n_md5 = try {
            val n_digest = java.security.MessageDigest.getInstance("MD5")
            val n_hash = n_digest.digest(n_bytes)
            n_hash.joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }

        val n_version = ContentConfig.CompilerVersion.entries.firstOrNull { it.matchesDetected(n_productVersion, n_sizeBytes, n_md5) }
            ?: ContentConfig.CompilerVersion.entries.firstOrNull {
                it.nearestSupportedEquivalent(n_productVersion, n_sizeBytes, n_md5) != null
            }?.nearestSupportedEquivalent(n_productVersion, n_sizeBytes, n_md5)
        val n_metadata = CompilerMetadata(n_version, n_productVersion, n_sizeBytes, n_md5)
        compilerMetadataCache[n_cacheKey] = CachedCompilerMetadata(n_sizeBytes, n_lastModified, n_metadata)
        return n_metadata
    }
}