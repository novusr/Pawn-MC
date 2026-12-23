package com.rvdjv.pawnmc.apps_data.data_compiler

/**
 * Shared constants of the compiler layer.
 *
 * Every file of the compiler package reuses these names so a binary name, folder
 * name or extension is only declared in one place.
 */
internal object Names {

    const val STR_PAWNO_DIR_NAME = "pawno"
    const val STR_QAWNO_DIR_NAME = "qawno"

    const val STR_PAWNCC_BINARY_NAME = "pawncc"
    const val STR_PAWNCC_FILE_NAME = "pawncc.exe"

    const val STR_INCLUDE_DIR_NAME = "include"

    const val STR_PAWN_FILE_EXTENSION = "pawn"
    const val STR_PWN_FILE_EXTENSION = "pwn"
    const val STR_PAWN_SOURCE_SHORT_EXTENSION = "p"
    const val STR_PAWN_INCLUDE_EXTENSION = "inc"

    /** Suffix of the untouched copy created next to a converted folder. */
    const val BACKUP_DIR_SUFFIX = ".backup"

    const val SSCANF_NO_NICE_FEATURES_FLAG = "SSCANF_NO_NICE_FEATURES=1"

    /** Error count from which an Auto run tries the alternative compiler version. */
    const val AUTO_ALTERNATIVE_ERROR_THRESHOLD = 5

    /** Extensions whose static include references are rewritten. */
    val CONVERTIBLE_EXTENSIONS = setOf(
        STR_PAWN_FILE_EXTENSION,
        STR_PWN_FILE_EXTENSION,
        STR_PAWN_SOURCE_SHORT_EXTENSION,
        STR_PAWN_INCLUDE_EXTENSION
    )

    val INCLUDE_PATH_VARIANTS = listOf(
        "$STR_PAWNO_DIR_NAME/$STR_INCLUDE_DIR_NAME",
        "$STR_QAWNO_DIR_NAME/$STR_INCLUDE_DIR_NAME",
        "includes",
        // A plain `include/` next to the source is a conventional layout too, and it is
        // the one the old phantom default used to create. Listing it last keeps
        // `pawno/include` and `qawno/include` in front when a project has both.
        STR_INCLUDE_DIR_NAME
    )

    /**
     * Folder names that make a folder a Pawn project root.
     *
     * Used by the include discovery and by the staging copy: a folder holding any of
     * these is the place the compiler's `-i` search is expected to start from.
     */
    val INCLUDE_PROJECT_DIR_NAMES = listOf(
        STR_INCLUDE_DIR_NAME,
        STR_PAWNO_DIR_NAME,
        STR_QAWNO_DIR_NAME,
        "includes"
    )

    val COMPILER_BINARY_NAMES = listOf(
        STR_PAWNCC_FILE_NAME,
        STR_PAWNCC_BINARY_NAME
    )
}