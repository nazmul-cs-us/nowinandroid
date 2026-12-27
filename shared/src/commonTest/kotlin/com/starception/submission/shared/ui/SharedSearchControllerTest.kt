package com.starception.submission.shared.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class SharedSearchControllerTest {
    @Test
    fun eachTabKeepsItsOwnVoiceAndNavigationCallbacks() {
        val events = mutableListOf<String>()
        fun tab(name: String) = SharedSearchController().apply {
            startCapture = { events.add("$name start") }
            stopCapture = { events.add("$name stop") }
            destinations = SharedSearchDestinations(
                onOpenSurah = { events.add("$name surah $it") },
                onOpenBukhariBook = {},
                onOpenBukhariHadith = {},
                onOpenQuranicDua = {},
                onOpenFortressChapter = {},
                onOpenNews = {},
                onRecordRecent = {},
            )
        }
        val home = tab("home")
        val saved = tab("saved")

        home.openVoice()
        home.stopVoice()
        home.destinations?.onOpenSurah?.invoke(27)
        saved.destinations?.onOpenSurah?.invoke(1)

        assertEquals(listOf("home start", "home stop", "home surah 27", "saved surah 1"), events)
    }
}
