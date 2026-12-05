package com.starception.submission.ui

import androidx.activity.compose.BackHandler
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import com.starception.submission.R
import com.starception.submission.core.designsystem.component.DeenlySplashPlayback
import com.starception.submission.core.designsystem.component.DeenlySplashScene
import com.starception.submission.core.designsystem.component.deenlySplashReminder
import com.starception.submission.core.designsystem.component.DeenlySplashReminder
import com.starception.submission.ml.DeenlyKnowledgeModel
import com.starception.submission.ml.DeenlyKnowledgeTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun DeenlySparkSplash(
    reminderLoader: suspend (Context) -> DeenlySplashReminder = ::loadNextSplashReminder,
    onFinished: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val reminder by produceState<DeenlySplashReminder?>(null, context) {
        value = withContext(Dispatchers.IO) {
            runCatching { reminderLoader(context) }.getOrDefault(deenlySplashReminder(0, false, false))
        }
    }
    DeenlySplashPlayback(onFinished) { progress, finish, onHoldChanged ->
        BackHandler(onBack = finish)
        MaterialTheme { SparkSplashArtwork(progress, finish, reminder, onHoldChanged) }
    }
}

@Composable
internal fun SparkSplashArtwork(
    progress: () -> Float,
    onContinue: () -> Unit,
    reminder: DeenlySplashReminder? = deenlySplashReminder(0, false, false),
    onHoldChanged: (Boolean) -> Unit = {},
) {
    DeenlySplashScene(
        progress, onContinue, stringResource(R.string.splash_continue),
        versionLabel = "v${com.starception.submission.BuildConfig.VERSION_NAME}",
        reminder = reminder,
        onHoldChanged = onHoldChanged,
    )
}

/** Called on IO once per splash; never load a model or generate text on the startup path. */
internal fun loadNextSplashReminder(context: Context): DeenlySplashReminder {
    val preferences = context.getSharedPreferences("splash_reminders", Context.MODE_PRIVATE)
    val model = DeenlyKnowledgeModel.isModelDownloaded(context, DeenlyKnowledgeTask.ANSWER)
    val hadith = File(context.filesDir, "cdn_assets/databases/hadith/sahih_bukhari.db")
        .let { it.isFile && it.length() > 1024 }
    val language = context.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE)
        .getString("quran_translation", "ar") ?: "ar"
    var poolLanguage = language
    var pool = shortQuranReminderPool(context, language)
    if (pool.isEmpty() && language != "en") {
        poolLanguage = "en"
        pool = shortQuranReminderPool(context, "en")
    }
    if (pool.isEmpty()) {
        poolLanguage = "en-fallback"
        val first = deenlySplashReminder(0, false, false)
        pool = buildList {
            var index = 0L
            do { add(deenlySplashReminder(index++, false, false)) }
            while (deenlySplashReminder(index, false, false) != first)
        }
    }
    if (model && hadith && poolLanguage.startsWith("en")) {
        // Keep the existing verified English Hadith option; never translate it with an LLM.
        pool = pool + deenlySplashReminder(7, true, true)
    }
    return SplashReminderShuffleBag(preferences).next(poolLanguage, pool)
}
