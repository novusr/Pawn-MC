package com.pocketsamp.server.components.FloatingRail

import com.pocketsamp.server.AppTab
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

internal data class FloatingRailItemBounds(
    val topLeft: Offset,
    val size: IntSize
)

internal data class FloatingRailDragUpdate(
    val itemOffset: IntOffset,
    val topLeft: Offset,
    val remainder: Offset
)

internal fun dragFloatingRailItem(
    currentOffset: IntOffset,
    currentTopLeft: Offset,
    delta: Offset,
    itemSize: IntSize,
    viewportSize: IntSize
): FloatingRailDragUpdate {
    val current = IntOffset(
        currentTopLeft.x.roundToInt(),
        currentTopLeft.y.roundToInt()
    )
    val requested = IntOffset(
        current.x + delta.x.roundToInt(),
        current.y + delta.y.roundToInt()
    )
    val next = clampFloatingRailOffset(requested, itemSize, viewportSize)
    val applied = IntOffset(next.x - current.x, next.y - current.y)
    return FloatingRailDragUpdate(
        itemOffset = IntOffset(
            currentOffset.x + applied.x,
            currentOffset.y + applied.y
        ),
        topLeft = Offset(next.x.toFloat(), next.y.toFloat()),
        remainder = Offset(
            if (next.x == requested.x) delta.x - applied.x else 0f,
            if (next.y == requested.y) delta.y - applied.y else 0f
        )
    )
}

internal fun isFloatingRailItemTouch(
    point: Offset,
    itemTopLeft: Offset,
    itemSize: IntSize
): Boolean =
    itemSize.width > 0 &&
        itemSize.height > 0 &&
        point.x >= itemTopLeft.x &&
        point.y >= itemTopLeft.y &&
        point.x < itemTopLeft.x + itemSize.width &&
        point.y < itemTopLeft.y + itemSize.height

internal fun clampFloatingRailOffset(
    offset: IntOffset,
    railSize: IntSize,
    viewportSize: IntSize
): IntOffset = IntOffset(
    x = offset.x.coerceIn(0, (viewportSize.width - railSize.width).coerceAtLeast(0)),
    y = offset.y.coerceIn(0, (viewportSize.height - railSize.height).coerceAtLeast(0))
)

internal fun isRailTabVisible(
    tab: AppTab,
    collapsed: Boolean,
    currentTab: AppTab
): Boolean {
    if (!collapsed) return true
    return tab == AppTab.DASHBOARD ||
        tab == AppTab.CONSOLE ||
        tab == AppTab.FILES ||
        tab == currentTab
}
