package com.pocketsamp.server

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingRailStateTest {

    @Test
    fun itemHitTestUsesOverlayCoordinatesAndExcludesTheFarEdges() {
        val itemTopLeft = Offset(820f, 340f)
        val itemSize = IntSize(160, 420)

        assertTrue(isFloatingRailItemTouch(Offset(820f, 340f), itemTopLeft, itemSize))
        assertTrue(isFloatingRailItemTouch(Offset(979.9f, 759.9f), itemTopLeft, itemSize))
        assertFalse(isFloatingRailItemTouch(Offset(980f, 500f), itemTopLeft, itemSize))
        assertFalse(isFloatingRailItemTouch(Offset(900f, 760f), itemTopLeft, itemSize))
        assertFalse(isFloatingRailItemTouch(Offset(819.9f, 500f), itemTopLeft, itemSize))
    }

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
    fun draggingComputesNewPositionAndRelativeOffset() {
        val update = dragFloatingRailItem(
            currentOffset = IntOffset.Zero,
            currentTopLeft = Offset(40f, 60f),
            delta = Offset(35f, 20f),
            itemSize = IntSize(36, 36),
            viewportSize = IntSize(300, 400)
        )

        assertEquals(IntOffset(35, 20), update.itemOffset)
        assertEquals(Offset(75f, 80f), update.topLeft)
        assertEquals(Offset.Zero, update.remainder)
    }

    @Test
    fun draggingClampsAtScreenEdgesAndAllowsMovementBackFromAnEdge() {
        val atRightEdge = dragFloatingRailItem(
            currentOffset = IntOffset(200, 10),
            currentTopLeft = Offset(250f, 20f),
            delta = Offset(30f, 0f),
            itemSize = IntSize(50, 40),
            viewportSize = IntSize(300, 300)
        )

        assertEquals(IntOffset(200, 10), atRightEdge.itemOffset)
        assertEquals(Offset(250f, 20f), atRightEdge.topLeft)
        assertEquals(Offset.Zero, atRightEdge.remainder)

        val movedBack = dragFloatingRailItem(
            currentOffset = atRightEdge.itemOffset,
            currentTopLeft = atRightEdge.topLeft,
            delta = Offset(-8f, 0f),
            itemSize = IntSize(50, 40),
            viewportSize = IntSize(300, 300)
        )

        assertEquals(IntOffset(192, 10), movedBack.itemOffset)
        assertEquals(Offset(242f, 20f), movedBack.topLeft)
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
