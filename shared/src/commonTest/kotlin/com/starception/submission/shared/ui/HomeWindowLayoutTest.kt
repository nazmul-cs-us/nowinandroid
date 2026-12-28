package com.starception.submission.shared.ui

import kotlin.test.*

class HomeWindowLayoutTest {
    @Test fun everyIphoneIpadAndMacWindowUsesCurrentHome() {
        for ((width, height) in listOf(390f to 844f, 844f to 390f, 1032f to 1376f,
            1376f to 1032f, 1440f to 550f, 400f to 900f)) {
            assertTrue(useArtworkHomeLayout(width, height))
        }
    }
    @Test fun ipadWidthsUseReadableColumnsInsteadOfStretchedPhoneCards() {
        assertEquals(3, homeWindowLayout(1376f).prayerColumns)
        assertEquals(2, homeWindowLayout(744f).prayerColumns)
        assertEquals(2, homeWindowLayout(390f).prayerColumns)
        assertEquals(1, homeWindowLayout(280f).prayerColumns)
    }
    @Test fun splitViewAndLargeFontsNeverOverflowTheWindow() {
        for (width in listOf(280f, 320f, 390f, 540f, 744f, 1032f, 1440f, 2400f)) {
            val layout = homeWindowLayout(width, 2f)
            assertTrue(layout.contentWidth + layout.gutter * 2 <= width)
            assertTrue(layout.headerWidth + layout.gutter * 2 <= width)
            assertTrue(layout.readerWidth <= width)
            assertTrue(layout.contentWidth <= 960f)
            assertEquals(width, layout.readerWidth)
            assertEquals(layout.contentWidth, layout.headerWidth)
        }
        assertEquals(1, homeWindowLayout(540f, 2f).prayerColumns)
    }
    @Test fun desktopContentUsesWideWindowsWithoutOverflowingNarrowOnes() {
        assertEquals(1200f, homeWindowLayout(1600f, desktop = true).contentWidth)
        for (width in listOf(400f, 600f, 900f, 1440f, 2400f)) {
            val layout = homeWindowLayout(width, desktop = true)
            assertTrue(layout.contentWidth + layout.gutter * 2 <= width)
            assertEquals(layout.contentWidth, layout.headerWidth)
        }
    }
    @Test fun dashboardReservesTheRailAndStacksReflectionWhenNarrow() {
        for (window in listOf(600f, 680f, 744f, 768f, 820f, 1024f)) {
            val layout = dashboardLayout(window - 76f, 1f)
            assertFalse(layout.sideBySide)
            assertEquals(if (window == 600f) 2 else 3, layout.prayerColumns)
        }
        for (width in listOf(1120f, 1290f, 1524f, 2400f)) {
            val layout = dashboardLayout(width, 1f)
            assertTrue(layout.sideBySide)
            assertEquals(3, layout.prayerColumns)
            assertTrue(layout.gutter <= 28f)
        }
    }

    @Test fun artworkStaysBesideFeedAndFitsTheViewport() {
        for (height in listOf(550f, 1000f, 1600f)) {
            val layout = dashboardLayout(1440f, 1f, height)
            assertTrue(layout.sideBySide)
            assertEquals(height, layout.artworkHeight)
            assertEquals(648f, layout.artworkWidth)
        }
        assertFalse(dashboardLayout(1440f, 1f, 490f).sideBySide)
        assertTrue(dashboardLayout(524f, 1f, 1200f).artworkHeight < 360f)
        assertEquals(760f, dashboardLayout(2400f, 1f).artworkWidth)
    }

    @Test fun desktopReadingsUseTheFeedWidthAndRespectTypeSize() {
        assertEquals(2, dashboardLayout(1780f, 1f).readingColumns)
        assertEquals(1, dashboardLayout(1780f, 1.5f).readingColumns)
        assertEquals(1, dashboardLayout(1200f, 1f).readingColumns)
        assertEquals(1, dashboardLayout(600f, 1f).readingColumns)
    }

    @Test fun dashboardReservesRoomForLargerTypeBeforeAddingColumns() {
        assertFalse(dashboardLayout(1200f, 1.5f).sideBySide)
        assertTrue(dashboardLayout(1650f, 1.5f).sideBySide)
        assertEquals(1, dashboardLayout(524f, 2f).prayerColumns)
        for (scale in listOf(1f, 1.03f, 1.25f, 1.5f, 2f)) {
            var wasSplit = false
            for (width in 524..2100) {
                val layout = dashboardLayout(width.toFloat(), scale)
                if (wasSplit) assertTrue(layout.sideBySide)
                wasSplit = layout.sideBySide
                val feed = if (layout.sideBySide) minOf(width - layout.artworkWidth, desktopFeedLimit) else width.toFloat()
                val available = feed - layout.gutter * 2
                assertTrue(layout.prayerRowHeight >= 96f * scale)
                if (layout.prayerColumns == 3) assertTrue((available - 24f) / 3 >= 168f * scale)
                if (layout.prayerColumns == 2) assertTrue((available - 12f) / 2 >= 156f * scale)
                if (layout.readingColumns == 2) assertTrue((available - 16f) / 2 >= 320f * scale)
            }
        }
    }

    @Test fun desktopGridReflowsWithUsableWidthAndTypeSize() {
        assertEquals(1, desktopGridColumns(524f, 1f))
        assertEquals(2, desktopGridColumns(744f, 1f))
        assertEquals(3, desktopGridColumns(1200f, 1f))
        assertEquals(4, desktopGridColumns(1560f, 1f))
        assertEquals(2, desktopGridColumns(1560f, 1.5f))
        assertEquals(1, desktopGridColumns(1200f, 2f))
    }

    @Test fun splitReadersAndSettingsRequireEnoughWidthForText() {
        assertFalse(hasRoomForReaderPanes(959f, 1f))
        assertTrue(hasRoomForReaderPanes(960f, 1f))
        assertFalse(hasRoomForSettingsColumns(1099f, 1f))
        assertTrue(hasRoomForSettingsColumns(1100f, 1f))
        assertFalse(hasRoomForReaderPanes(1376f, 1.5f))
        assertFalse(hasRoomForSettingsColumns(1376f, 1.5f))
        assertTrue(hasRoomForSettingsColumns(1800f, 1.5f))
    }

    @Test fun greetingMatchesAndroidSignedInAndSignedOutPresentation() {
        assertEquals("Sign In", homeAccountGreetingLabel(null, "Reader"))
        assertEquals("Amina", homeAccountGreetingLabel("amina@example.com", "Amina"))
        assertEquals("amina khan", homeAccountGreetingLabel("amina.khan@example.com", "Reader"))
    }
}
