package com.starception.submission.feature.prayertimes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.room.withTransaction
import com.starception.submission.core.contentdatabase.NewsDatabase
import com.starception.submission.core.contentdatabase.NewsResourceEntity
import com.starception.submission.core.data.repository.UserDataRepository
import com.starception.submission.core.hadithdatabase.Hadith
import com.starception.submission.core.hadithdatabase.HadithRepository
import com.starception.submission.core.model.data.HadithSourceIdentity
import com.starception.submission.feature.quran.QuranData
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface HomeReadingBookmarksEntryPoint {
    fun newsDatabase(): NewsDatabase
    fun userDataRepository(): UserDataRepository
}

@Composable
internal fun rememberHomeReadingBookmarks(): HomeReadingBookmarks {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        val entry = EntryPointAccessors.fromApplication(context, HomeReadingBookmarksEntryPoint::class.java)
        HomeReadingBookmarks(entry.newsDatabase(), entry.userDataRepository()) { target ->
            HadithRepository.getInstance(context).getHadith(target.databaseFile, target.hadithNumber)
        }
    }
}

/** Uses the same Room records and UserDataRepository bookmarks as the existing Saved page. */
internal class HomeReadingBookmarks(
    private val database: NewsDatabase,
    private val userDataRepository: UserDataRepository,
    private val loadHadith: suspend (NowNudgeKnowledgeTarget.Hadith) -> Hadith? = { null },
) {
    val savedIds = userDataRepository.userData.map { it.bookmarkedNewsResources }
    private val dao get() = database.newsDao()

    suspend fun existingId(candidate: NowNudgeKnowledgeCandidate): String? = withContext(Dispatchers.IO) {
        findId(candidate.target)?.toString()
    }

    suspend fun setSaved(candidate: NowNudgeKnowledgeCandidate, saved: Boolean): String? = withContext(Dispatchers.IO) {
        var id = findId(candidate.target)
        if (id == null && saved) {
            val draft = draft(candidate)
            id = database.withTransaction {
                findId(candidate.target) ?: run {
                    val next = if (candidate.target is NowNudgeKnowledgeTarget.QuranAyah)
                        SURAH_NEWS_OFFSET + candidate.target.surahNumber else dao.getNextUserNewsResourceId()
                    check(dao.getNewsResourceById(next) == null) { "A different reading already uses this resource ID" }
                    dao.insertNewsResource(draft.copy(id = next))
                    next
                }
            }
        }
        id?.toString()?.also { userDataRepository.setNewsResourceBookmarked(it, saved) }
    }

    private suspend fun findId(target: NowNudgeKnowledgeTarget): Int? = when (target) {
        is NowNudgeKnowledgeTarget.Hadith -> dao.getNewsIdByExactUrl(hadithUrl(target))
        is NowNudgeKnowledgeTarget.FortressDua -> dao.getNewsIdByExactUrl(duaUrl(target))
            ?: dao.getNewsIdByExactTitleAndType(duaTitle(target), "Dua")
        is NowNudgeKnowledgeTarget.QuranAyah -> dao.getNewsResourceById(SURAH_NEWS_OFFSET + target.surahNumber)
            ?.takeIf { it.type.orEmpty().contains("Surah", ignoreCase = true) }?.id
    }

    private suspend fun draft(candidate: NowNudgeKnowledgeCandidate): NewsResourceEntity {
        val now = Instant.now().toString()
        val (title, content, url, type) = when (val target = candidate.target) {
            is NowNudgeKnowledgeTarget.Hadith -> {
                val record = loadHadith(target)
                listOf(HadithSourceIdentity.reference(target.collectionName, target.hadithNumber),
                    record?.englishText?.takeIf(String::isNotBlank) ?: record?.textPlain?.takeIf(String::isNotBlank)
                        ?: record?.textArabic?.takeIf(String::isNotBlank)
                        ?: candidate.nudge.supportingText.orEmpty(), hadithUrl(target), "Hadith 📖")
            }
            is NowNudgeKnowledgeTarget.FortressDua -> listOf(duaTitle(target), buildString {
                val dua = target.dua
                for ((label, text) in listOf("Context" to dua.context, "Arabic" to dua.arabic,
                    "Transliteration" to dua.transliteration, "Translation" to dua.translation,
                    "Instruction" to dua.instruction, "Note" to dua.note, "Additional Context" to dua.postContext,
                    "Audio" to dua.audioUrl)) {
                    if (!text.isNullOrBlank()) append("**$label:**\n$text\n\n")
                }
            }.trim(), duaUrl(target), "Dua 🤲")
            is NowNudgeKnowledgeTarget.QuranAyah -> {
                val surah = QuranData.surahs.firstOrNull { it.number == target.surahNumber }
                listOf("Surah ${target.surahNumber}: ${surah?.nameEnglish.orEmpty()}",
                    candidate.nudge.supportingText.orEmpty(), "", "Surah 📖")
            }
        }
        check(content.isNotBlank()) { "The reading has no source text to save" }
        return NewsResourceEntity(0, title, content, url, "drawable://masjid_al_nawabi", now, type,
            isSystem = 0, isUserCreated = 1, source = "home_saved_reading", createdAt = now, updatedAt = now)
    }

    private fun hadithUrl(target: NowNudgeKnowledgeTarget.Hadith) =
        "hadith-local://${target.databaseFile.removeSuffix(".db")}/${target.hadithNumber}"
    private fun duaUrl(target: NowNudgeKnowledgeTarget.FortressDua) =
        "dua-local://fortress/${target.dua.chapterId}/${target.dua.position}"
    private fun duaTitle(target: NowNudgeKnowledgeTarget.FortressDua) =
        "${target.dua.chapterTitle.ifBlank { "Dua" }}: Dua ${target.dua.position}"

    private companion object {
        // Existing NewsDbGenerator / Saved Surah identity, not a guessed invocation ID.
        const val SURAH_NEWS_OFFSET = 2000
    }
}
