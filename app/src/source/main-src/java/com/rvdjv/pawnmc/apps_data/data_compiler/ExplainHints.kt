package com.rvdjv.pawnmc.apps_data.data_compiler

/**
 * Text rules for the explainer hints the app writes into (and reads back from) a source
 * file.
 *
 * A hint is a trailing `//// Oops! <<kind>> ...` comment. The rules here are pure JVM
 * text checks (no Android / editor widget), so the injector, the bracket scan and the
 * unit tests all agree on one definition of:
 *
 *  - [hasHint]: the line already carries an explainer hint;
 *  - [stripHint]: the line without its hint;
 *  - [hasComment]: the line already has any comment (a user comment included), in which
 *    case no hint is added or replaced;
 *  - [canAttachHint]: a non-blank, hint-free, comment-free line the hint may be glued to.
 */
internal object ExplainHints {

    /** Prefix of every injected explanation, so a hint is recognisable at a glance. */
    const val HINT_PREFIX: String = "Oops!"

    /**
     * Where an injected hint starts on a line.
     *
     * The old `Oops!` prefix and the legacy `[cause]`-style shapes are still
     * matched so a hint written by an earlier build stays recognisable.
     */
    internal val HINT_START =
        Regex("""////\s*(?:Oops!|\*\*\{\{COMPILER\}\}|<<[^<>]*>>|\[[^\]]*])""")

    /** Trailing hint comment to strip, in its `//` / `////` forms. */
    private val HINT_TAIL =
        Regex("""\s*////?\s*(?:Oops!|\*\*\{\{COMPILER\}\}|<<[^<>]*>>|\[[^\]]*])\s*:?.*$""")

    /** True when [lineText] already carries an injected hint. */
    fun hasHint(lineText: String): Boolean = HINT_START.containsMatchIn(lineText)

    /** Strips any injected hint from [lineText]. */
    fun stripHint(lineText: String): String = lineText.replace(HINT_TAIL, "").trimEnd()

    /**
     * True when [lineText] already has a comment: an injected hint or any line or block
     * comment written by the user. A hint is never installed on (or forced over) such
     * a line.
     */
    fun hasComment(lineText: String): Boolean {
        if (hasHint(lineText)) return true
        val code = stripHint(lineText)
        return code.contains("//") || code.contains("/*")
    }

    /** True when a hint comment may be attached to [lineText]. */
    fun canAttachHint(lineText: String): Boolean =
        lineText.isNotBlank() && !hasComment(lineText)

    /** The hint comment for [explainer], as written into the buffer. */
    fun hintComment(explainer: String): String = "//// $HINT_PREFIX $explainer"
}