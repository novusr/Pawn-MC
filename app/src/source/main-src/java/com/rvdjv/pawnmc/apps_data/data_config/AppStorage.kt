package com.rvdjv.pawnmc.apps_data.data_config

import android.content.Context
import android.os.Environment
import java.io.File

/**
 * Every path PawnMC keeps for the user, in one place.
 */
internal object AppStorage {

    /** Folder name of the app directory on shared storage. */
    const val PUBLIC_DIR_NAME: String = "PawnMC"

    /** Test seam for the public Documents root; `null` means the real Environment. */
    @get:JvmSynthetic
    @set:JvmSynthetic
    internal var documentsRootOverride: (() -> File?)? = null

    /** Test seam for the shared-storage root used to recognize the protected template. */
    @get:JvmSynthetic
    @set:JvmSynthetic
    internal var sharedStorageRootOverride: (() -> File)? = null

    /** `Documents/PawnMC` on shared storage, the one location that survives an uninstall. */
    fun documentsRoot(context: Context): File? {
        val documents = documentsRootOverride?.invoke()
            ?: if (hasPublicWriteAccess()) {
                android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_DOCUMENTS
                )
            } else {
                null
            } ?: return null
        val root = java.io.File(documents, PUBLIC_DIR_NAME)
        return runCatching { root.ensureDir() }.getOrNull()?.takeIf { it.isDirectory }
    }

    /** Keeps one public marker with only the version currently installed. */
    fun recordPublicVersion(context: Context, versionName: String): File? {
        val root = documentsRoot(context) ?: return null
        val version = versionName.trim()
            .removeSuffix("-nougat")
            .removeSuffix("-legacy")
            .takeIf { it.isNotBlank() && it.all { character -> character.isLetterOrDigit() || character in "._-" } }
            ?: return null
        val marker = File(root, "_PAWN_MC_VERSION_")
        val entry = "_PAWN_MC_v${version}_"
        synchronized(this) {
            val markerContents = "$entry\n"
            if (!marker.isFile || marker.readText() != markerContents) {
                marker.writeText(markerContents)
            }
            root.listFiles()
                ?.filter { it.isFile && it.name.startsWith("_PAWN_MC") && it != marker }
                ?.forEach { oldMarker ->
                    check(oldMarker.delete()) {
                        "Could not remove stale PawnMC version marker: ${oldMarker.name}"
                    }
                }
                ?: error("Could not inspect Documents/PawnMC for stale version markers.")
        }
        return marker
    }

    /** True when the app may write anywhere on shared storage right now. */
    private fun hasPublicWriteAccess(): Boolean =
        publicWriteAccessOverride?.invoke() ?: realPublicWriteAccess()

    /** Test seam; `null` means "ask the real Android APIs". */
    @get:JvmSynthetic
    @set:JvmSynthetic
    internal var publicWriteAccessOverride: (() -> Boolean)? = null

    private fun realPublicWriteAccess(): Boolean = when {
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R ->
            android.os.Environment.isExternalStorageManager()
        else -> android.os.Environment.getExternalStorageState() ==
            android.os.Environment.MEDIA_MOUNTED
    }

    /** `files/.pawnmc`, the hidden app-private root. */
    fun privateRoot(context: Context): File =
        File(context.filesDir, ".pawnmc").ensureDir()

    /** The app directory the user can browse: `Documents/PawnMC`. */
    fun dataRoot(context: Context): File {
        documentsRoot(context)?.let { return it }
        val external = runCatching { context.getExternalFilesDir(null) }.getOrNull()
        return if (external != null) File(external, PUBLIC_DIR_NAME).ensureDir() else privateRoot(context)
    }

    /** True when [dataRoot] points at the public Documents tree. */
    fun isDataRootPublic(context: Context): Boolean = documentsRoot(context) != null

    /** Default folder for the bundled starter workspace, `PawnMC/workspace`. */
    fun workspaceRoot(context: Context): File = File(dataRoot(context), "workspace").ensureDir()

    /** True only for the starter file in an app-owned location, never by basename alone. */
    fun isInternalTemporaryPawnFile(context: Context, path: String): Boolean {
        val candidate = canonicalPath(File(path))
        val roots = buildList {
            add(File(dataRoot(context), "workspace"))
            runCatching { context.getExternalFilesDir(null) }.getOrNull()
                ?.let { add(File(File(it, PUBLIC_DIR_NAME), "workspace")) }
            add(File(File(context.filesDir, PUBLIC_DIR_NAME), "workspace"))
            add(File(privateRoot(context), "workspace"))
            add(File(context.filesDir, "TMP"))
        }
        return roots.any { root ->
            canonicalPath(File(root, "blank.pwn")) == candidate
        }
    }

    /** True only for the shared read-only blank Pawn template, never by basename alone. */
    fun isProtectedBlankPawnTemplate(path: String): Boolean =
        isProtectedBlankPawnTemplate(
            path,
            sharedStorageRootOverride?.invoke() ?: Environment.getExternalStorageDirectory()
        )

    internal fun isProtectedBlankPawnTemplate(path: String, sharedStorageRoot: File): Boolean {
        val candidate = canonicalPath(File(path))
        return candidate == canonicalPath(protectedBlankPawnTemplateFile(sharedStorageRoot))
    }

    /** Shared template used by Xed as its read-only default Pawn source. */
    fun protectedBlankPawnTemplateFile(): File =
        protectedBlankPawnTemplateFile(
            sharedStorageRootOverride?.invoke() ?: Environment.getExternalStorageDirectory()
        )

    internal fun protectedBlankPawnTemplateFile(sharedStorageRoot: File): File =
        File(sharedStorageRoot, "$DOWNLOAD_DIRECTORY_NAME/.Pawn-MC/template/blank.pwn")

    /** One-time migration of the user tree from the old app-scoped location. */
    fun migrateLegacyDataRoot(context: Context) {
        val external = runCatching { context.getExternalFilesDir(null) }.getOrNull() ?: return
        val legacy = File(external, PUBLIC_DIR_NAME)
        if (!legacy.isDirectory) return
        val target = dataRoot(context)
        if (target == legacy || !target.isDirectory) return
        val marker = File(target, ".migrated-from-android-data")
        if (marker.isFile) return

        runCatching {
            legacy.walkTopDown()
                .filter { it.isFile }
                .forEach { source ->
                    val destination = File(target, source.relativeTo(legacy).path)
                    if (!destination.isFile || destination.length() < source.length()) {
                        destination.parentFile?.mkdirs()
                        source.copyTo(destination, overwrite = true)
                    }
                }
            marker.writeText("migrated ${System.currentTimeMillis()}")
        }
    }

    /** Folder holding the user-visible settings mirror, `PawnMC/config`. */
    fun configRoot(context: Context): File {
        documentsRoot(context)?.let { return File(it, "config").ensureDir() }
        val external = runCatching { context.getExternalFilesDir(null) }.getOrNull()
        val base = if (external != null) File(external, PUBLIC_DIR_NAME) else privateRoot(context)
        return File(base, "config").ensureDir()
    }

    /** Folder holding the unified compile-log SQLite database, `PawnMC/logs`. */
    fun logsRoot(context: Context): File = File(dataRoot(context), "logs").ensureDir()

    private fun File.ensureDir(): File = apply { if (!exists()) mkdirs() }

    private fun canonicalPath(file: File): String =
        runCatching { file.canonicalPath }.getOrElse { file.absolutePath }

    private const val DOWNLOAD_DIRECTORY_NAME = "Download"
}
