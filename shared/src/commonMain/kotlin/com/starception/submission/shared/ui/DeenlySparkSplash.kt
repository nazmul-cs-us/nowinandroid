package com.starception.submission.shared.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.starception.submission.core.designsystem.component.DeenlySplashPlayback
import com.starception.submission.core.designsystem.component.DeenlySplashScene
import com.starception.submission.core.designsystem.component.DeenlySplashReminder
import com.starception.submission.core.designsystem.component.nextDeenlySplashReminder
import com.starception.submission.shared.content.SharedContentStore
import com.starception.submission.shared.quran.QuranTranslationLanguage
import com.starception.submission.shared.quran.createQuranVerseRepository
import com.starception.submission.shared.storage.platformKeyValueStore
import kotlinx.coroutines.CancellationException

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun DeenlySparkSplash(onFinished: () -> Unit) {
    val reminder by produceState<DeenlySplashReminder?>(null) { value = localSplashReminder() }
    DeenlySplashPlayback(onFinished) { progress, finish, onHoldChanged ->
        PlatformBackHandler(onBack = finish)
        MaterialTheme {
            DeenlySplashScene(progress, finish, "Continue", reminder = reminder, onHoldChanged = onHoldChanged)
        }
    }
}

private suspend fun localSplashReminder(): DeenlySplashReminder {
    val preferences = platformKeyValueStore()
    val previous = preferences.getString("previous_splash_reminder")
    val language = QuranTranslationLanguage.fromCode(SharedContentStore().quranTranslationLanguage())
    val repository = createQuranVerseRepository()
    suspend fun load(language: QuranTranslationLanguage) = try {
        repository.shortLocalTranslations(language)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptyList()
    }
    val translations = load(language).ifEmpty {
        if (language == QuranTranslationLanguage.English) emptyList() else load(QuranTranslationLanguage.English)
    }
    val choices = translations.map { DeenlySplashReminder(it.text, "Quran ${it.surahNumber}:${it.ayahNumber}") }
    val reminder = choices.filterNot { it.reference == previous }.randomOrNull()
        ?: choices.firstOrNull()
        ?: nextDeenlySplashReminder(previous, knowledgeModelDownloaded = false, hadithDownloaded = false)
    preferences.putString("previous_splash_reminder", reminder.reference)
    return reminder
}
