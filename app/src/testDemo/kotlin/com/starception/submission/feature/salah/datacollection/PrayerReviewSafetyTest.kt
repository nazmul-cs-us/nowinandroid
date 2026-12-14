package com.starception.submission.feature.salah.datacollection

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.starception.submission.ml.LabeledPrayerStructure
import com.starception.submission.ml.SalahPosture
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.IOException
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.sensor.SalahDataCollectionService

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class PrayerReviewSafetyTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val files = TemporaryFolder()
    private fun segment(start: Int, end: Int, posture: SalahPosture = SalahPosture.QIYAM) =
        PostureSegment(start, end, posture, posture, .5f)

    @Test fun androidUsesTheSameTwoProstrationReviewContractAsPythonForTwoThreeAndFourRakahs() {
        val source = javaClass.classLoader!!.getResourceAsStream("salah_review_contract.json")!!.bufferedReader().use { it.readText() }
        val cases = JSONArray(source)
        for (index in 0 until cases.length()) {
            val case = cases.getJSONObject(index)
            val labels = case.getJSONArray("labels").let { array -> List(array.length()) { SalahPosture.valueOf(array.getString(it)) } }
            val structure = LabeledPrayerStructure.assess(labels)
            assertEquals(case.getString("name"), case.getInt("cycles"), structure.completedRakahs)
            assertEquals(case.getString("name"), case.getBoolean("complete"), structure.completeFor(case.getInt("target")))
            val segments = labels.mapIndexed { i, label -> segment(i * 25, i * 25 + 24, label) }
            assertEquals(case.getBoolean("complete"), assessPrayerReview(segments, labels.size * 25, case.getInt("target")).canConfirm)
        }
    }

    @Test fun gapsOverlapsAndInvalidFullPrayerLabelsCannotBeConfirmed() {
        assertFalse(assessPrayerReview(listOf(segment(0, 4), segment(6, 9)), 10, null).canConfirm)
        assertFalse(assessPrayerReview(listOf(segment(0, 5), segment(5, 9)), 10, null).canConfirm)
        assertFalse(assessPrayerReview(listOf(segment(0, 9)), 10, 2).canConfirm)
        assertTrue(assessPrayerReview(listOf(segment(0, 9)), 10, null).canConfirm)
    }

    @Test fun draftSavePreservesSensorAndPocketMetadataButCannotClaimHumanReviewedGroundTruth() {
        val file = files.newFile()
        val row = JSONObject().put("posture", "QIYAM").put("collection_mode", "live")
            .put("human_reviewed", true).put("pocket_placement", "shirt_chest")
            .put("participant_id", "P01").put("accel_x", JSONArray(listOf(1, 2, 3, 4, 5))).toString()
        file.writeText(row + "\n")
        writePrayerReview(file, listOf(row), listOf(segment(0, 0, SalahPosture.SUJUD).copy(wasEdited = true)), false, 1234)
        val draft = JSONObject(file.readText())
        assertEquals("draft", draft.getString("review_status"))
        assertFalse(draft.getBoolean("human_reviewed"))
        assertEquals("shirt_chest", draft.getString("pocket_placement"))
        assertEquals("P01", draft.getString("participant_id"))
        assertEquals("[1,2,3,4,5]", draft.getJSONArray("accel_x").toString())
        assertEquals("QIYAM", draft.getString("original_posture"))
    }

    @Test fun failedSaveCannotTruncateOrReplaceTheOriginalRecording() {
        val file = files.newFile()
        val row = """{"posture":"QIYAM","collection_mode":"manual","sensor":"keep exactly"}"""
        file.writeText(row + "\n")
        assertThrows(IOException::class.java) {
            writePrayerReview(file, listOf(row), listOf(segment(0, 0)), true, 1234) { throw IOException("Disk full") }
        }
        assertEquals(row + "\n", file.readText())
    }

    @Test fun unclassifiedWindowsStayUnclassifiedInDraftAndRequireReview() {
        val file = files.newFile()
        val row = """{"posture":"NOT_PRAYING","collection_mode":"live","label_source":"unclassified"}"""
        val segments = listOf(segment(0, 0, SalahPosture.NOT_PRAYING).copy(unclassified = true))
        writePrayerReview(file, listOf(row), segments, false, 1234)
        assertEquals("unclassified", JSONObject(file.readText()).getString("label_source"))
        assertThrows(IllegalArgumentException::class.java) {
            writePrayerReview(file, listOf(row), segments, true, 1234)
        }
    }

    @Test fun reviewUiExplainsThatImpossibleLabelsNeedCorrectionAndAcknowledgementIsExplicit() {
        val acknowledged = mutableStateOf(false)
        compose.setContent { MaterialTheme {
            PrayerReviewReadinessCard(PrayerReviewState(segments = listOf(segment(0, 24)), totalSamples = 25,
                targetRakahCount = 2, isLoading = false, reviewAcknowledged = acknowledged.value),
                onAcknowledge = { acknowledged.value = it })
        } }
        compose.onNodeWithText("Labels: 0 complete cycles · Target: 2 rak'ahs").assertIsDisplayed()
        compose.onNodeWithText("Save a draft if you need to continue later. Draft labels are excluded from training.").assertIsDisplayed()
        compose.onNode(isToggleable()).performClick()
        assertTrue(acknowledged.value)
    }

    @Test fun aLongPredictedSegmentCanBeSplitAtAnActualWindowBoundary() {
        var split = -1
        compose.setContent { MaterialTheme {
            SegmentSplitControls(segment(0, 99), List(100) { 1000L + it * 100 }, onSplit = { split = it })
        } }
        compose.onNodeWithText("Split here").performClick()
        assertTrue(split in 1..99)
    }

    @Test fun draftAndImpossiblePrayerFilesDoNotInflateCollectionProgress() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val service = SalahDataCollectionService(context)
        val directory = service.getDataDirectory().apply { mkdirs() }
        val draft = java.io.File(directory, "salah_guided_safety_draft.jsonl")
        val suspect = java.io.File(directory, "salah_reviewed_safety_impossible.jsonl")
        val valid = java.io.File(directory, "salah_data_safety_valid.jsonl")
        draft.writeText("""{"posture":"QIYAM","collection_mode":"guided","review_status":"draft"}""" + "\n")
        suspect.writeText("""{"posture":"QIYAM","collection_mode":"live","human_reviewed":true,"target_rakah_count":2}""" + "\n")
        valid.writeText("""{"posture":"RUKU","collection_mode":"manual"}""" + "\n")
        assertTrue(service.getFileTrainingIssue(draft.name)!!.startsWith("Draft"))
        assertTrue(service.getFileTrainingIssue(suspect.name)!!.startsWith("Prayer labels"))
        val (counts, total) = service.getGlobalPostureCounts()
        assertEquals(1, total)
        assertEquals(mapOf("RUKU" to 1), counts)
    }
}
