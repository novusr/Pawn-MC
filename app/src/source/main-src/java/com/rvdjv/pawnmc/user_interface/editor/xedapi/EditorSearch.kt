package com.rvdjv.pawnmc.user_interface.editor.xedapi

import io.github.rosemoe.sora.widget.EditorSearcher

/**
 * Safe wrappers around Sora's [EditorSearcher] for the in-file search bar.
 *
 * `EditorSearcher.gotoNext()` / `gotoPrevious()` throw `IllegalStateException("pattern not
 * set")` when no search pattern has been set yet — for example when the bar is opened
 * with an empty query, after the search was stopped/cleared, or after the field was
 * restored without an `onValueChange`. Every call from the UI goes through here so a
 * stale/empty state can never crash the editor: a blank query is a no-op, and a move
 * on a query whose search is not active starts the search first.
 */
internal object EditorSearch {

    /** The search options every in-file search uses (plain text, no regex, no case). */
    private val OPTIONS = EditorSearcher.SearchOptions(false, false)

    /** Starts the search for [query]; a blank query stops the current search instead. */
    fun start(searcher: EditorSearcher?, query: String): Boolean {
        if (searcher == null) return false
        return runCatching {
            if (query.isEmpty()) {
                searcher.stopSearch()
            } else {
                searcher.search(query, OPTIONS)
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Moves to the next/previous match of [query]. Returns true when the move was
     * performed. With a blank query nothing runs. If the searcher has no pattern yet
     * (or it is stale) the search is restarted for [query] before moving.
     */
    fun move(
        searcher: EditorSearcher?,
        query: String,
        forward: Boolean,
        searchActiveForQuery: Boolean
    ): Boolean {
        if (searcher == null || query.isEmpty()) return false
        if (!searchActiveForQuery) {
            val started = start(searcher, query)
            if (!started) return false
        }
        return runCatching {
            if (forward) searcher.gotoNext() else searcher.gotoPrevious()
            true
        }.getOrElse {
            // The pattern may have been cleared without the query changing (e.g. the
            // document was replaced/reloaded). Re-start the search once, then move.
            val restarted = start(searcher, query)
            if (!restarted) return false
            runCatching {
                if (forward) searcher.gotoNext() else searcher.gotoPrevious()
                true
            }.getOrDefault(false)
        }
    }

    /** Stops the current search without letting a stale searcher state crash. */
    fun stop(searcher: EditorSearcher?) {
        if (searcher == null) return
        runCatching { searcher.stopSearch() }
    }

    /**
     * Replaces the current match of [query] with [replacement]; safe when no match is set.
     * The current pattern/selection is kept when it exists; only a missing pattern falls
     * back to starting the search for [query] first.
     */
    fun replaceThis(searcher: EditorSearcher?, query: String, replacement: String) {
        if (searcher == null || query.isEmpty()) return
        runCatching { searcher.replaceThis(replacement) }.onFailure {
            val started = start(searcher, query)
            if (started) runCatching { searcher.replaceThis(replacement) }
        }
    }

    /** Replaces every match of [query] with [replacement]; safe when no match is set. */
    fun replaceAll(searcher: EditorSearcher?, query: String, replacement: String) {
        if (searcher == null || query.isEmpty()) return
        runCatching { searcher.replaceAll(replacement) }.onFailure {
            val started = start(searcher, query)
            if (started) runCatching { searcher.replaceAll(replacement) }
        }
    }
}