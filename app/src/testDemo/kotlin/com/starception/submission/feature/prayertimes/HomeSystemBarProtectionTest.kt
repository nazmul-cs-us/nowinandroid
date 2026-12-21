package com.starception.submission.feature.prayertimes

import org.junit.Assert.*
import org.junit.Test

class HomeSystemBarProtectionTest {
    @Test fun normalHomeNeverPaintsAnOpaqueNetworkBar() {
        assertEquals(0f, homeReaderGestureProtectionAlpha(false, false), 0f)
        assertEquals(0f, homeReaderGestureProtectionAlpha(true, false), 0f)
        assertEquals(0f, homeReaderGestureProtectionAlpha(true, true), 0f)
        assertEquals(1f, homeReaderGestureProtectionAlpha(false, true), 0f)
    }
    @Test fun aBannerDisplacedSheetDoesNotOwnTheStatusBar() {
        assertEquals(HomeSystemBarBands(navigationTop = 752f, navigationHeight = 24f),
            homeSystemBarBands(76f, 776f, 852f, 28f, 24f))
    }

    @Test fun aSheetAlreadyInsetAboveAndBelowGetsNoSecondBorder() {
        assertEquals(HomeSystemBarBands(), homeSystemBarBands(76f, 752f, 852f, 28f, 24f))
    }

    @Test fun edgeToEdgeContentStillProtectsBothRealSystemBars() {
        assertEquals(HomeSystemBarBands(0f, 28f, 828f, 24f),
            homeSystemBarBands(0f, 852f, 852f, 28f, 24f))
    }

    @Test fun partialOverlapsAndTranslatedSurfacesUseWindowCoordinates() {
        assertEquals(HomeSystemBarBands(0f, 16f, 816f, 20f),
            homeSystemBarBands(12f, 836f, 852f, 28f, 24f))
        assertEquals(HomeSystemBarBands(20f, 28f, 848f, 24f),
            homeSystemBarBands(-20f, 900f, 852f, 28f, 24f))
    }

    @Test fun hiddenBarsOrUnknownGeometryCannotPaintAcrossTheFeed() {
        assertEquals(HomeSystemBarBands(), homeSystemBarBands(0f, 852f, 852f, 0f, 0f))
        for (bad in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            assertEquals(HomeSystemBarBands(), homeSystemBarBands(bad, 852f, 852f, 28f, 24f))
            assertEquals(HomeSystemBarBands(), homeSystemBarBands(0f, 852f, bad, 28f, 24f))
        }
        assertEquals(HomeSystemBarBands(), homeSystemBarBands(0f, 0f, 852f, 28f, 24f))
        assertEquals(HomeSystemBarBands(), homeSystemBarBands(0f, 852f, 852f, -1f, 24f))
    }

    @Test fun barsAreClearAtRestAndProtectedWhenReadingTheScrolledFeed() {
        assertEquals(0f, homeSystemBarProtectionAlpha(0f, 700f, false), 0f)
        assertEquals(1f, homeSystemBarProtectionAlpha(900f, 700f, false), 0f)
        assertTrue(homeSystemBarProtectionAlpha(400f, 700f, false) in 0f..1f)
    }
    @Test fun immersiveReadersAndInvalidGeometryDoNotGetAFeedColoredStrip() {
        assertEquals(0f, homeSystemBarProtectionAlpha(900f, 700f, true), 0f)
        assertEquals(0f, homeSystemBarProtectionAlpha(Float.NaN, 700f, false), 0f)
        assertEquals(0f, homeSystemBarProtectionAlpha(900f, Float.NaN, false), 0f)
    }
}
