package com.rvdjv.pawnmc.user_interface.common

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/**
 * Makes a floating button movable by press-and-hold dragging.
 *
 * The gesture physics follow the editor's floating controls (the Xed round actions and
 * the rectangle toolbar): a plain tap still fires the button's `onClick` because the
 * drag detector only consumes events after the touch slop is passed, while a held move
 * drags the button anywhere on the screen and clamps it inside the window edges so it
 * can never be flung off-screen.
 *
 * The offset lives only in composition state - like the editor buttons, the position is
 * remembered for the lifetime of the screen (it survives recomposition and theme
 * changes) and returns to its docked spot the next time the screen is opened.
 *
 * Clamping works from the *undragged* anchor: `onGloballyPositioned` reports the
 * position including the drag offset already applied, so the anchor is recovered by
 * subtracting the current drag offset before the window bounds are applied.
 */
@Composable
internal fun Modifier.floatingDrag(): Modifier {
    var dragOffset by remember { mutableStateOf(IntOffset.Zero) }
    var anchor by remember { mutableStateOf(IntOffset.Zero) }
    var measured by remember { mutableStateOf(IntSize.Zero) }
    val context = LocalContext.current
    val screenWidth = context.resources.displayMetrics.widthPixels
    val screenHeight = context.resources.displayMetrics.heightPixels

    return this
        .offset { dragOffset }
        .onGloballyPositioned { coordinates ->
            measured = coordinates.size
            val root = coordinates.positionInRoot()
            anchor = IntOffset(
                root.x.roundToInt() - dragOffset.x,
                root.y.roundToInt() - dragOffset.y
            )
        }
        .pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                val requested = IntOffset(
                    dragOffset.x + dragAmount.x.roundToInt(),
                    dragOffset.y + dragAmount.y.roundToInt()
                )
                dragOffset = if (measured.width <= 0 || measured.height <= 0) {
                    // Not laid out yet (first frame): accept the drag unclamped.
                    requested
                } else {
                    IntOffset(
                        requested.x
                            .coerceAtLeast(-anchor.x)
                            .coerceAtMost((screenWidth - anchor.x - measured.width).coerceAtLeast(-anchor.x)),
                        requested.y
                            .coerceAtLeast(-anchor.y)
                            .coerceAtMost((screenHeight - anchor.y - measured.height).coerceAtLeast(-anchor.y))
                    )
                }
            }
        }
}
