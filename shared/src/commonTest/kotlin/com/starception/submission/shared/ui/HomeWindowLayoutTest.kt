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
    @Test fun dashboardUsesSpaceRemainingAfterTheNativeRail() {
        val railWidth = 76f
        for (window in listOf(600f, 680f, 744f)) {
            val dashboard = dashboardLayout(window - railWidth, 1f)
            assertFalse(dashboard.sideBySide)
            assertEquals(2, dashboard.prayerColumns)
        }
        for (window in listOf(768f, 820f, 1024f)) {
            val dashboard = dashboardLayout(window - railWidth, 1f)
            assertTrue(dashboard.sideBySide)
            assertEquals(2, dashboard.prayerColumns)
            assertEquals(dashboard.artworkHeight + 58f, dashboard.prayerRowHeight * 3, 1f)
        }
    }

    @Test fun wideDashboardFitsThreePrayersAndReflectionBesideArtwork() {
        for (width in listOf(1120f, 1290f, 1524f, 2400f)) {
            val layout = dashboardLayout(width, 1f)
            assertTrue(layout.sideBySide)
            assertEquals(3, layout.prayerColumns)
            assertTrue(layout.gutter <= 28f)
            assertEquals(layout.artworkHeight + 16f + 58f, layout.prayerRowHeight * 2 + 8f + 16f + 148f)
        }
    }

    @Test fun desktopReadingsUseAvailableWidthAndRespectTypeSize() {
        val wide = dashboardLayout(1780f, 1f)
        assertEquals(24f, wide.gutter)
        assertEquals(3, wide.readingColumns)
        assertEquals(2, dashboardLayout(1780f, 1.5f).readingColumns)
        assertEquals(2, dashboardLayout(1200f, 1f).readingColumns)
        assertEquals(1, dashboardLayout(600f, 1f).readingColumns)
    }

    @Test fun dashboardReservesRoomForLargerTypeBeforeAddingColumns() {
        assertFalse(dashboardLayout(900f, 1.5f).sideBySide)
        assertTrue(dashboardLayout(1200f, 1.5f).sideBySide)
        assertEquals(1, dashboardLayout(524f, 2f).prayerColumns)
        for (scale in listOf(1f, 1.03f, 1.25f, 1.5f, 2f)) {
            var wasSplit = false
            for (width in 524..1800) {
                val layout = dashboardLayout(width.toFloat(), scale)
                if (wasSplit) assertTrue(layout.sideBySide, "Growing the window must keep both panes")
                wasSplit = layout.sideBySide
                val content = width - layout.gutter * 2
                val schedule = if (layout.sideBySide) (content - 16f) / 2 else content
                assertTrue(layout.prayerRowHeight >= 96f * scale)
                if (layout.prayerColumns == 3) assertTrue((schedule - 24f) / 3 >= 168f * scale)
                if (layout.prayerColumns == 2) assertTrue((schedule - 12f) / 2 >= 156f * scale)
            }
        }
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
