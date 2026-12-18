package com.starception.submission.feature.prayertimes

import org.junit.Assert.*
import org.junit.Test

class HomeSystemBarProtectionTest {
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
