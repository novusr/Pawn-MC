package com.pocketsamp.server

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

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
