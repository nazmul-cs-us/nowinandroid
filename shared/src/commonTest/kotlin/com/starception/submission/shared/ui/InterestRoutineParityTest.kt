package com.starception.submission.shared.ui

import com.starception.submission.shared.content.*
import kotlin.test.*

class InterestRoutineParityTest {
    @Test fun calculatedWindowsAndMidnightIshaMatchAndroid() {
        val schedule = RoutinePrayerSchedule(250, 350, 750, 910, 1070, 1160)
        assertTrue(schedule.valid)
        assertEquals(InterestRoutine.BEDTIME, schedule.at(249)); assertEquals(InterestRoutine.MORNING, schedule.at(250))
        assertEquals(InterestRoutine.MORNING, schedule.at(469)); assertNull(schedule.at(470))
        assertEquals(InterestRoutine.EVENING, schedule.at(910)); assertEquals(InterestRoutine.BEDTIME, schedule.at(1160))
        val midnight = RoutinePrayerSchedule(300, 390, 720, 900, 1200, 30)
        assertEquals(InterestRoutine.EVENING, midnight.at(15)); assertEquals(InterestRoutine.BEDTIME, midnight.at(30))
        assertEquals(InterestRoutine.MORNING, midnight.at(300))
    }

    @Test fun variantsStayOriginalAndExactDuaNavigationKeepsPosition() {
        assertTrue(InterestRoutine.MORNING.accepts(27, "اللَّهُمَّ إِنِّي أَصْبَحْتُ", "Original morning"))
        assertFalse(InterestRoutine.EVENING.accepts(27, "اللَّهُمَّ إِنِّي أَصْبَحْتُ", "Original morning"))
        assertTrue(InterestRoutine.EVENING.accepts(27, "اللَّهُمَّ إِنِّي أَمْسَيْتُ", "Original evening"))
        var selected: Pair<Int, Int>? = null
        DeenlyKnowledgeTarget.FortressDua(27, 6, 79).openExact({ error("Do not lose the invocation position") },
            { chapter, position -> selected = chapter to position })
        assertEquals(27 to 6, selected)
        var legacy: Int? = null
        DeenlyKnowledgeTarget.FortressDua(27).openExact({ legacy = it }, { _, _ -> error("No invented position") })
        assertEquals(27, legacy)
    }
}
