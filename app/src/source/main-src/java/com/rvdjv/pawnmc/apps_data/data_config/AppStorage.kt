package com.rvdjv.pawnmc.apps_data.data_config
import com.rvdjv.pawnmc.apps_data.data_logging.faultCheck
import com.rvdjv.pawnmc.apps_data.data_logging.fault
import com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault

import android.content.Context
import android.os.Environment
import java.io.File
import java.io.IOException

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

    /** Test seam for the shared-storage root used by the default Pawn template. */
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

    /**
     * The app directory the user can browse: `Documents/PawnMC` when public storage
     * is available, otherwise an app-private default under `files/`.
     *
     * Never throws: every storage probe is wrapped so a rapidly changing storage
     * state (SD card pulled, user profile switched, all-files access revoked mid
     * session) degrades to the private root instead of surfacing EACCES.
     */
    fun dataRoot(context: Context): File {
        val fromDocuments = documentsRoot(context)
        if (fromDocuments != null) return fromDocuments
        val external = runCatching { context.getExternalFilesDir(null) }.getOrNull()
        val base = if (external != null) File(external, PUBLIC_DIR_NAME) else context.filesDir
        return runCatching { File(base, PUBLIC_DIR_NAME).ensureDir() }
            .getOrDefault(File(context.filesDir, PUBLIC_DIR_NAME).apply { mkdirs() })
    }

    /** Marker that suppresses button-help dialogs: `Documents/PawnMC/._DISABLE_BUTTON_INFO`. */
    fun disnotifyMarker(context: Context): File? =
        documentsRoot(context)?.let { File(it, "._DISABLE_BUTTON_INFO") }

    /** Toggle button-help notifications and return the new disabled state. */
    @Synchronized
    @Throws(IOException::class)
    fun toggleButtonHelpNotifications(context: Context): Boolean {
        return toggleButtonHelpNotificationsAtRoot(documentsRoot(context))
    }

    @Synchronized
    @Throws(IOException::class)
    internal fun toggleButtonHelpNotificationsAtRoot(pawnMcRoot: File?): Boolean {
        val marker = pawnMcRoot?.let { File(it, "._DISABLE_BUTTON_INFO") }
            ?: throw IOException("Documents/PawnMC is not available for the ._DISABLE_BUTTON_INFO marker.")
        if (marker.exists()) {
            if (!marker.isFile) {
                throw IOException("The ._DISABLE_BUTTON_INFO marker exists but is not a file.")
            }
            if (!marker.delete()) {
                throw IOException("Could not remove the ._DISABLE_BUTTON_INFO marker.")
            }
            return false
        }
        if (!marker.createNewFile() && !marker.isFile) {
            throw IOException("Could not create the ._DISABLE_BUTTON_INFO marker.")
        }
        return true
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
        val entry = "_v${version}_"
        synchronized(this) {
            val markerContents = "$entry\n"
            if (!marker.isFile || marker.readText() != markerContents) {
                marker.writeText(markerContents)
            }
            root.listFiles()
                ?.filter { it.isFile && it != marker &&
                    (it.name.startsWith("_PAWN_MC") ||
                        (it.name.startsWith("_v") && it.name.endsWith("_"))) }
                ?.forEach { oldMarker ->
                    faultCheck(oldMarker.delete()) {
                        "Could not remove stale PawnMC version marker: ${oldMarker.name}"
                    }
                }
                ?: fault("Could not inspect Documents/PawnMC for stale version markers.")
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
            canonicalPath(File(root, "normal.pwn")) == candidate ||
                canonicalPath(File(root, "blank.pwn")) == candidate
        }
    }

    /** Shared template used by Xed when the user has no other file open. */
    fun blankPawnTemplateFile(): File =
        blankPawnTemplateFile(
            sharedStorageRootOverride?.invoke() ?: Environment.getExternalStorageDirectory()
        )

    internal fun blankPawnTemplateFile(sharedStorageRoot: File): File =
        File(sharedStorageRoot, "$DOWNLOAD_DIRECTORY_NAME/.Pawn-MC/template/normal.pwn")

    /**
     * Pawn compiler's implicit prefix file, kept beside `normal.pwn` / `error.pwn` /
     * `warning.pwn` in `Download/.Pawn-MC/template/`.
     *
     * `pawncc` parses `default.inc` before the script, so a starter template can call
     * `print()` / `printf()` without an `#include <console>` of its own.
     */
    fun templateDefaultIncludeFile(): File =
        File(blankPawnTemplateFile().parentFile, "default.inc")

    /** Name of `default.inc`, the implicit prefix file `pawncc` parses before a source. */
    const val DEFAULT_INCLUDE_FILE_NAME: String = "default.inc"

    /** Content written to `default.inc`: common SA-MP/open.mp definitions and console natives. */
    const val DEFAULT_INCLUDE_CONTENT: String =
        "// Default Pawn definitions\n" +
            "\n" +
            "// Server limits\n" +
            "#define MAX_PLAYER_NAME                    (24)\n" +
            "#define MAX_PLAYERS                        (1000)\n" +
            "#define MAX_VEHICLES                       (2000)\n" +
            "#define MAX_ACTORS                         (1000)\n" +
            "#define MAX_OBJECTS                        (1000)\n" +
            "#define MAX_GANG_ZONES                     (1024)\n" +
            "#define MAX_TEXT_DRAWS                     (2048)\n" +
            "#define MAX_PLAYER_TEXT_DRAWS               (256)\n" +
            "#define MAX_MENUS                           (128)\n" +
            "#define MAX_3DTEXT_GLOBAL                   (1024)\n" +
            "#define MAX_3DTEXT_PLAYER                   (1024)\n" +
            "#define MAX_PICKUPS                         (4096)\n" +
            "\n" +
            "// Invalid identifiers\n" +
            "#define INVALID_PLAYER_ID                   (0xFFFF)\n" +
            "#define INVALID_VEHICLE_ID                  (0xFFFF)\n" +
            "#define INVALID_ACTOR_ID                    (0xFFFF)\n" +
            "#define INVALID_OBJECT_ID                   (0xFFFF)\n" +
            "#define INVALID_MENU                        (0xFF)\n" +
            "#define INVALID_TEXT_DRAW                   (0xFFFF)\n" +
            "#define INVALID_GANG_ZONE                   (-1)\n" +
            "#define INVALID_3DTEXT_ID                   (0xFFFF)\n" +
            "\n" +
            "// General constants\n" +
            "#define NO_TEAM                             (255)\n" +
            "#define MAX_PLAYER_VEHICLES                 (2)\n" +
            "#define MAX_PLAYER_ATTACHED_OBJECTS         (10)\n" +
            "#define MAX_PLAYER_ATTACHED_OBJECTS_SAMP    (10)\n" +
            "#define MAX_PLAYER_NAME_LENGTH              (24)\n" +
            "\n" +
            "// Player states\n" +
            "#define PLAYER_STATE_NONE                   (0)\n" +
            "#define PLAYER_STATE_ONFOOT                 (1)\n" +
            "#define PLAYER_STATE_DRIVER                 (2)\n" +
            "#define PLAYER_STATE_PASSENGER              (3)\n" +
            "#define PLAYER_STATE_EXIT_VEHICLE            (4)\n" +
            "#define PLAYER_STATE_ENTER_VEHICLE           (5)\n" +
            "#define PLAYER_STATE_WASTED                 (6)\n" +
            "#define PLAYER_STATE_SPAWNED                (7)\n" +
            "#define PLAYER_STATE_SPECTATING             (9)\n" +
            "\n" +
            "// Vehicle parameters\n" +
            "#define VEHICLE_PARAMS_UNSET                (-1)\n" +
            "#define VEHICLE_PARAMS_OFF                  (0)\n" +
            "#define VEHICLE_PARAMS_ON                   (1)\n" +
            "\n" +
            "// Weapons\n" +
            "#define MAX_WEAPONS                         (13)\n" +
            "#define MAX_WEAPON_SLOTS                    (13)\n" +
            "\n" +
            "// Dialog styles\n" +
            "#define DIALOG_STYLE_MSGBOX                 (0)\n" +
            "#define DIALOG_STYLE_INPUT                  (1)\n" +
            "#define DIALOG_STYLE_LIST                   (2)\n" +
            "#define DIALOG_STYLE_PASSWORD               (3)\n" +
            "#define DIALOG_STYLE_TABLIST                 (4)\n" +
            "#define DIALOG_STYLE_TABLIST_HEADERS         (5)\n" +
            "\n" +
            "// Keyboard and text limits\n" +
            "#define MAX_CHATBUBBLE_LENGTH               (144)\n" +
            "#define MAX_CLIENT_MESSAGE                  (144)\n" +
            "#define MAX_PLAYER_MARKERS                  (100)\n" +
            "\n" +
            "// Console natives\n" +
            "native print(const string[]);\n" +
            "native printf(const format[], {Float,_}:...);\n" +
            "\n" +
            "// String formatting\n" +
            "native format(output[], len, const format[], {Float,_}:...);\n" +
            "\n" +
            "// Client messages\n" +
            "native SendClientMessage(playerid, color, const message[]);\n" +
            "native SendClientMessageToAll(color, const message[]);\n" +
            "native SendPlayerMessageToPlayer(playerid, senderid, const message[]);\n" +
            "native SendPlayerMessageToAll(senderid, const message[]);\n" +
            "\n" +
            "// Death messages\n" +
            "native SendDeathMessage(killer, killee, weapon);\n" +
            "native SendDeathMessageToPlayer(playerid, killer, killee, weapon);\n" +
            "\n" +
            "// Game text\n" +
            "native GameTextForAll(const string[], time, style);\n" +
            "native GameTextForPlayer(playerid, const string[], time, style);\n" +
            "\n" +
            "// Timers\n" +
            "native SetTimer(funcname[], interval, repeating);\n" +
            "native SetTimerEx(funcname[], interval, repeating, const format[], {Float,_}:...);\n" +
            "native KillTimer(timerid);\n" +
            "\n" +
            "// Server information\n" +
            "native GetTickCount();\n" +
            "native GetMaxPlayers();\n"
        
    /** Writes `default.inc` beside the starter templates when it is missing. */
    fun ensureDefaultInclude(): File? = runCatching {
        val file = templateDefaultIncludeFile()
        file.parentFile?.mkdirs()
        if (!file.isFile) {
            file.writeText(DEFAULT_INCLUDE_CONTENT)
        }
        file
    }.getOrNull()

    /** True only when [path] resolves to PawnMC's default blank Pawn template. */
    fun isBlankPawnTemplateFile(path: String): Boolean =
        canonicalPath(File(path)) == canonicalPath(blankPawnTemplateFile())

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
