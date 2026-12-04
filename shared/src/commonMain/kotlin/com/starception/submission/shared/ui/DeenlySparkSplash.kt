package com.starception.submission.shared.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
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
    val progress = remember { Animatable(0f) }
    val finished = rememberUpdatedState(onFinished)
    val completed = remember { mutableStateOf(false) }
    val finish = {
        if (!completed.value) {
            completed.value = true
            finished.value()
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        // Pause offscreen; Animatable also respects system reduced-motion settings.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            progress.animateTo(1f, tween((3200 * (1f - progress.value)).toInt(), easing = LinearEasing))
            finish()
        }
    }
    PlatformBackHandler(onBack = finish)
    MaterialTheme { DeenlySplashScene({ progress.value }, finish, "Continue", reminder = reminder) }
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
