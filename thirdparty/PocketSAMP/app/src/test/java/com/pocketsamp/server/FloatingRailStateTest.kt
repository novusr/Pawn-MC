package com.pocketsamp.server

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingRailStateTest {

    @Test
    fun dragBoundsUseTheMeasuredRailSizeAcrossTheWholeViewport() {
        val viewport = IntSize(width = 1080, height = 1920)
        val rail = IntSize(width = 156, height = 420)

        assertEquals(
            IntOffset(x = 924, y = 1500),
            clampFloatingRailOffset(IntOffset(2000, 2000), rail, viewport)
        )
        assertEquals(
            IntOffset.Zero,
            clampFloatingRailOffset(IntOffset(-200, -200), rail, viewport)
        )
        assertEquals(
            IntOffset.Zero,
            clampFloatingRailOffset(IntOffset(100, 100), IntSize(1200, 2000), viewport)
        )
    }

    @Test
    fun collapsedRailKeepsEssentialTabsAndTheCurrentSecondaryTab() {
        assertTrue(isRailTabVisible(AppTab.DASHBOARD, true, AppTab.DASHBOARD))
        assertTrue(isRailTabVisible(AppTab.CONSOLE, true, AppTab.DASHBOARD))
        assertTrue(isRailTabVisible(AppTab.FILES, true, AppTab.DASHBOARD))
        assertTrue(isRailTabVisible(AppTab.DATABASE, true, AppTab.DATABASE))
        assertFalse(isRailTabVisible(AppTab.DATABASE, true, AppTab.DASHBOARD))
        assertFalse(isRailTabVisible(AppTab.HELP, true, AppTab.DASHBOARD))
        assertFalse(isRailTabVisible(AppTab.CRASHES, true, AppTab.DASHBOARD))
        assertFalse(isRailTabVisible(AppTab.CONFIG, true, AppTab.DASHBOARD))
    }

    @Test
    fun expandedRailShowsEveryTab() {
        AppTab.values().forEach { tab ->
            assertTrue(isRailTabVisible(tab, collapsed = false, currentTab = AppTab.DASHBOARD))
        }
    }
}
