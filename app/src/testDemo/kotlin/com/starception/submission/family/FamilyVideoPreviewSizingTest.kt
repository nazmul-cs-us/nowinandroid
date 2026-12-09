package com.starception.submission.family

import org.junit.Assert.assertEquals
import org.junit.Test

class FamilyVideoPreviewSizingTest {
    @Test fun selfPreviewUsesTheViewportAspectRatherThanTheCameraAspect() {
        assertEquals(104f / 132f, familyVideoLayoutAspectRatio(104, 132, true), .0001f)
        assertEquals(80f / 72f, familyVideoLayoutAspectRatio(80, 72, true), .0001f)
    }

    @Test fun rotatingOrResizingThePreviewUpdatesTheCropWithoutStretching() {
        assertEquals(132f / 104f, familyVideoLayoutAspectRatio(132, 104, true), .0001f)
        assertEquals(104f / 132f, familyVideoLayoutAspectRatio(312, 396, true), .0001f)
    }

    @Test fun remoteVideoStillFitsTheFullFrame() {
        assertEquals(0f, familyVideoLayoutAspectRatio(104, 132, false), 0f)
        assertEquals(0f, familyVideoLayoutAspectRatio(132, 104, false), 0f)
    }

    @Test fun unmeasuredViewsNeverSendAnInvalidAspectToTheRenderer() {
        assertEquals(0f, familyVideoLayoutAspectRatio(0, 132, true), 0f)
        assertEquals(0f, familyVideoLayoutAspectRatio(104, 0, true), 0f)
        assertEquals(0f, familyVideoLayoutAspectRatio(-1, -1, true), 0f)
    }
}
