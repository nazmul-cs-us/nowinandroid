/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.download

import com.starception.submission.feature.prayertimes.CatPettingAsset
import com.starception.submission.feature.quran.QuranSetupContent

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.starception.submission.core.contentdatabase.NewsDatabase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * State for a single download category displayed in the UI.
 */
data class CategoryDownloadState(
    val categoryKey: String,
    val displayName: String,
    val description: String,
    val totalSize: Long,
    val downloadedSize: Long,
    val fileCount: Int,
    val required: Boolean,
    val isComplete: Boolean,
    val isDownloading: Boolean = false,
    val progress: Float = 0f,
    val error: String? = null,
    val modelVersion: String? = null,
)

/** Merge live transfer bytes with the last completed-file snapshot without rescanning disk per tick. */
internal fun CategoryDownloadState.withTransfer(transfer: AssetDownloadManager.DownloadState?): CategoryDownloadState =
    when (transfer) {
        is AssetDownloadManager.DownloadState.Downloading -> copy(
            isDownloading = true,
            isComplete = false,
            progress = transfer.progress.coerceIn(0f, 1f),
            downloadedSize = maxOf(downloadedSize, transfer.bytesDownloaded),
            error = null,
        )
        is AssetDownloadManager.DownloadState.Failed -> copy(isDownloading = false, error = transfer.error.takeUnless { isComplete })
        else -> this
    }

/**
 * Overall download screen state.
 */
sealed class DownloadScreenState {
    data object Loading : DownloadScreenState()
    data object AllReady : DownloadScreenState()
    data class NeedsDownload(
        val categories: List<CategoryDownloadState>,
        val totalRequiredSize: Long,
        val totalOptionalSize: Long,
        val requiredComplete: Boolean,
        val overallProgress: Float,
        val isDownloading: Boolean,
        val error: String? = null,
    ) : DownloadScreenState()
    data class Error(val message: String) : DownloadScreenState()
}

@HiltViewModel
class AssetDownloadViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadManager: AssetDownloadManager,
) : ViewModel() {

    private val contentSetupPreferences = ContentSetupPreferences(context)
    private val translationService = com.starception.submission.core.translation.TranslationService.getInstance(context)
    private val _selectedLanguage = MutableStateFlow(translationService.getSelectedLanguage())
    val selectedLanguage: StateFlow<String> = _selectedLanguage.asStateFlow()

    fun selectLanguage(code: String) {
        if (isCurrentlyDownloading || ContentReadingLanguage.languages.none { it.first == code }) return
        translationService.setSelectedLanguage(code)
        context.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("show_translation", code != "ar").apply()
        _selectedLanguage.value = code
        refreshCategoryStates()
    }

    private fun selectedTranslationReady(): Boolean =
        ContentReadingLanguage.assetKey(_selectedLanguage.value)?.let(downloadManager::isAssetAvailable) ?: true

    private fun requiredSetupCategories(m: AssetManifest): Set<String> = QuranSetupContent.requiredCategories(
        m.categories.filter { it.value.required }.keys, _selectedLanguage.value, contentSetupPreferences.isComplete)

    private fun selectedTafsirReady(m: AssetManifest): Boolean = QuranSetupContent.tafsirReady(
        _selectedLanguage.value, contentSetupPreferences.isComplete) { key ->
        m.assets.containsKey(key) && downloadManager.isAssetAvailable(key)
    }

    private suspend fun manifestForSetup(current: AssetManifest): AssetManifest {
        val keys = QuranSetupContent.tafsirAssets(_selectedLanguage.value, contentSetupPreferences.isComplete)
        return if (keys.any { it !in current.assets }) downloadManager.refreshManifest() ?: current else current
    }

    private val _screenState = MutableStateFlow<DownloadScreenState>(DownloadScreenState.Loading)
    val screenState: StateFlow<DownloadScreenState> = _screenState.asStateFlow()

    private val _isContentSetupComplete = MutableStateFlow(contentSetupPreferences.isComplete)
    val isContentSetupComplete: StateFlow<Boolean> = _isContentSetupComplete.asStateFlow()

    private var manifest: AssetManifest? = null
    private var isCurrentlyDownloading = false

    init {
        loadManifest()
    }

    /**
     * Re-evaluate content readiness — e.g. on app resume — so a decision made in [init] while assets
     * were still settling self-corrects to [DownloadScreenState.AllReady] once they're present.
     * No-op while a download is in progress.
     */
    fun recheck() {
        if (!isCurrentlyDownloading) loadManifest()
    }

    private fun loadManifest() {
        viewModelScope.launch {
            try {
                val initialManifest = downloadManager.loadManifest()
                if (initialManifest == null) {
                    _screenState.value = DownloadScreenState.Error("No asset manifest found")
                    return@launch
                }
                _selectedLanguage.value = translationService.getSelectedLanguage()
                val m = manifestForSetup(initialManifest)
                manifest = m

                // Check if all required assets are already available (bundled fallback works)
                if (downloadManager.hasEssentialAssets(m) && selectedTranslationReady() && selectedTafsirReady(m)) {
                    markContentSetupComplete()
                    _screenState.value = DownloadScreenState.AllReady
                    Log.i(TAG, "All essential assets ready")
                    return@launch
                }

                // Also check if all required categories are individually complete
                val requiredKeys = requiredSetupCategories(m)
                if (requiredKeys.all { downloadManager.isCategoryComplete(it, m) } && selectedTranslationReady() && selectedTafsirReady(m)) {
                    markContentSetupComplete()
                    _screenState.value = DownloadScreenState.AllReady
                    Log.i(TAG, "All required categories complete, skipping download screen")
                    return@launch
                }

                refreshCategoryStates()
            } catch (e: Exception) {
                Log.e(TAG, "Error loading manifest", e)
                _screenState.value = DownloadScreenState.Error(e.message ?: "Unknown error")
            }
        }
    }

    private fun refreshCategoryStates() {
        val m = manifest ?: return

        val requiredKeys = requiredSetupCategories(m)
        val selectedTafsirCategory = QuranSetupContent.tafsirEdition(_selectedLanguage.value,
            contentSetupPreferences.isComplete)?.category
        val categories = m.categories.filterKeys { !com.starception.submission.feature.quran.PublishedTafsirs.isRetiredCategory(it) }.map { (key, info) ->
            val downloadedSize = downloadManager.getCategoryDownloadedSize(key, m)
            val isComplete = if (key == selectedTafsirCategory) selectedTafsirReady(m)
                else downloadManager.isCategoryComplete(key, m)
            CategoryDownloadState(
                categoryKey = key,
                displayName = formatCategoryName(key),
                description = categoryDescription(key),
                modelVersion = if (key.startsWith("model_")) com.starception.submission.feature.ai.modelVersion(key,
                    m.assets.filterValues { it.category == key }.keys) else null,
                totalSize = info.totalSize,
                downloadedSize = downloadedSize,
                fileCount = info.fileCount,
                required = key in requiredKeys,
                isComplete = isComplete,
                progress = if (info.totalSize > 0) downloadedSize.toFloat() / info.totalSize else 0f,
            )
        }.toMutableList()
        ContentReadingLanguage.assetKey(_selectedLanguage.value)?.let { key ->
            val size = m.assets[key]?.size ?: 0L
            val ready = selectedTranslationReady()
            categories += CategoryDownloadState(
                categoryKey = ContentReadingLanguage.CATEGORY,
                displayName = "Quran · ${ContentReadingLanguage.displayName(_selectedLanguage.value)}",
                description = "Selected reading translation for offline use",
                totalSize = size,
                downloadedSize = if (ready) size else 0L,
                fileCount = 1,
                required = true,
                isComplete = ready,
                progress = if (ready) 1f else 0f,
            )
        }
        categories.sortWith(compareByDescending<CategoryDownloadState> { it.required }.thenBy { it.displayName })

        val totalRequiredSize = categories.filter { it.required }.sumOf { it.totalSize }
        val totalOptionalSize = categories.filter { !it.required }.sumOf { it.totalSize }
        val requiredComplete = categories.filter { it.required }.all { it.isComplete } && selectedTafsirReady(m)

        val overallRequired = categories.filter { it.required }
        val overallProgress = if (totalRequiredSize > 0) {
            overallRequired.sumOf { it.downloadedSize }.toFloat() / totalRequiredSize
        } else {
            1f
        }

        _screenState.value = DownloadScreenState.NeedsDownload(
            categories = categories,
            totalRequiredSize = totalRequiredSize,
            totalOptionalSize = totalOptionalSize,
            requiredComplete = requiredComplete,
            overallProgress = overallProgress,
            isDownloading = isCurrentlyDownloading,
        )
    }

    /**
     * Download all required categories.
     */
    fun downloadRequired() {
        val m = manifest ?: return
        if (isCurrentlyDownloading) return
        // Persist even the unchanged default so all readers use the same code.
        selectLanguage(_selectedLanguage.value)

        val requiredCategories = requiredSetupCategories(m)
        val allAlreadyComplete = requiredCategories.all { downloadManager.isCategoryComplete(it, m) } && selectedTranslationReady() && selectedTafsirReady(m)

        if (allAlreadyComplete) {
            Log.i(TAG, "All required categories already complete, skipping download")
            viewModelScope.launch {
                try {
                    Log.i(TAG, "Regenerating news.db from downloaded sources...")
                    val result = withContext(Dispatchers.IO) {
                        NewsDatabase.regenerateFromSources(context)
                    }
                    if (result.success) {
                        Log.i(TAG, "News.db regenerated: ${result.totalNewsResources} resources, ${result.topicMappings} mappings")
                    } else {
                        Log.e(TAG, "News.db regeneration failed: ${result.error}")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error regenerating news.db", e)
                }
                markContentSetupComplete()
                _screenState.value = DownloadScreenState.AllReady
            }
            return
        }

        isCurrentlyDownloading = true
        updateDownloadingState(true)

        viewModelScope.launch {
            try {
                val activeManifest = manifestForSetup(m)
                manifest = activeManifest
                refreshCategoryStates()
                val failedCategories = mutableListOf<String>()
                for (category in requiredSetupCategories(activeManifest)) {
                    val selectedTafsir = QuranSetupContent.tafsirEdition(_selectedLanguage.value, contentSetupPreferences.isComplete)
                    if (category == selectedTafsir?.category) {
                        check(QuranSetupContent.tafsirAssets(_selectedLanguage.value).all { activeManifest.assets[it]?.category == category }) {
                            "Selected tafsir is missing from the content catalog. Please refresh content and retry."
                        }
                    }
                    if (downloadManager.isCategoryComplete(category, activeManifest)) continue

                    val completed = downloadManager.downloadCategory(category, activeManifest) { progress, downloaded, _ ->
                        viewModelScope.launch {
                            updateCategoryProgress(category, progress, downloaded)
                        }
                    }
                    if (!completed) failedCategories += formatCategoryName(category)
                }
                ContentReadingLanguage.assetKey(_selectedLanguage.value)?.let { key ->
                    if (!selectedTranslationReady()) {
                        val progressJob = launch {
                            downloadManager.getDownloadState(key).collect { transfer ->
                                if (transfer is AssetDownloadManager.DownloadState.Downloading) {
                                    updateCategoryProgress(ContentReadingLanguage.CATEGORY, transfer.progress, transfer.bytesDownloaded)
                                }
                            }
                        }
                        val ready = try {
                            ContentReadingLanguage.ensureAvailable(_selectedLanguage.value, downloadManager::isAssetAvailable) { selectedKey ->
                                downloadManager.downloadAsset(selectedKey, activeManifest) is AssetDownloadManager.DownloadState.Completed
                            }
                        } finally {
                            progressJob.cancel()
                        }
                        if (!ready) {
                            failedCategories += "${ContentReadingLanguage.displayName(_selectedLanguage.value)} translation"
                        }
                    }
                }
                if (!selectedTafsirReady(activeManifest)) {
                    val edition = QuranSetupContent.tafsirEdition(_selectedLanguage.value)
                    if (edition != null && formatCategoryName(edition.category) !in failedCategories)
                        failedCategories += formatCategoryName(edition.category)
                }
                isCurrentlyDownloading = false
                refreshCategoryStates()

                if (failedCategories.isNotEmpty()) {
                    val message = "Could not download: ${failedCategories.joinToString()}. Tap Continue to retry."
                    Log.e(TAG, message)
                    val current = _screenState.value
                    if (current is DownloadScreenState.NeedsDownload) {
                        _screenState.value = current.copy(error = message)
                    }
                    return@launch
                }

                Log.i(TAG, "Required downloads complete")

                // Regenerate news.db from CDN-downloaded source databases
                // (quran.db, fortress_of_the_muslim_v2.db, quranic_duas.db, sahih_bukhari.json)
                try {
                    Log.i(TAG, "Regenerating news.db from downloaded sources...")
                    val result = withContext(Dispatchers.IO) {
                        NewsDatabase.regenerateFromSources(context)
                    }
                    if (result.success) {
                        Log.i(TAG, "News.db regenerated: ${result.totalNewsResources} resources, ${result.topicMappings} mappings")
                    } else {
                        Log.e(TAG, "News.db regeneration failed: ${result.error}")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error regenerating news.db after download", e)
                }
                markContentSetupComplete()
                _screenState.value = DownloadScreenState.AllReady
            } catch (e: Exception) {
                Log.e(TAG, "Download error", e)
                isCurrentlyDownloading = false
                val current = _screenState.value
                if (current is DownloadScreenState.NeedsDownload) {
                    _screenState.value = current.copy(
                        isDownloading = false,
                        error = e.message ?: "Download failed",
                    )
                }
            }
        }
    }

    /**
     * Download a specific optional category.
     */
    fun downloadCategory(categoryKey: String) {
        if (categoryKey == ContentReadingLanguage.CATEGORY) {
            downloadRequired()
            return
        }
        val m = manifest ?: return

        viewModelScope.launch {
            try {
                val completed = downloadManager.downloadCategory(categoryKey, m) { progress, downloaded, total ->
                    viewModelScope.launch {
                        refreshCategoryStates()
                    }
                }
                // Room copies downloadable hadith databases into databases/ on first open.
                // Re-downloading the source alone would otherwise leave that older managed copy
                // active, so newly corrected translations/explanations would not appear.
                hadithDatabaseFileForCategory(categoryKey).takeIf { completed }?.let { databaseFile ->
                    com.starception.submission.core.hadithdatabase.HadithDatabase.clearInstance(
                        context,
                        databaseFile,
                    )
                }
                refreshCategoryStates()
            } catch (e: Exception) {
                Log.e(TAG, "Error downloading category $categoryKey", e)
            }
        }
    }

    private fun hadithDatabaseFileForCategory(categoryKey: String): String? = when (categoryKey) {
        "hadith_sahih_bukhari" -> "sahih_bukhari.db"
        "hadith_sahih_muslim" -> "sahih_muslim.db"
        "hadith_sunan_abu_dawud" -> "sunan_abu_dawud.db"
        "hadith_sunan_tirmidhi" -> "sunan_tirmidhi.db"
        "hadith_shamayele_tirmidhi" -> "shamayele_tirmidhi_complete.db"
        "hadith_sunan_nasai" -> "sunan_nasai.db"
        "hadith_sunan_ibn_majah" -> "sunan_ibn_majah.db"
        "hadith_musnad_ahmad" -> "musnad_ahmad.db"
        "hadith_muwatta_malik" -> "muwatta_malik.db"
        "hadith_sunan_darimi" -> "sunan_darimi.db"
        else -> null
    }

    /**
     * Delete a downloaded category to free storage.
     */
    fun deleteCategory(categoryKey: String) {
        val m = manifest ?: return
        downloadManager.deleteCategory(categoryKey, m)
        refreshCategoryStates()
    }

    /**
     * Skip downloading optional content and proceed with bundled assets.
     */
    fun skipOptionalDownloads() {
        markContentSetupComplete()
        _screenState.value = DownloadScreenState.AllReady
    }

    private fun markContentSetupComplete() {
        if (_isContentSetupComplete.value) return
        contentSetupPreferences.markComplete()
        _isContentSetupComplete.value = true
    }

    private fun updateDownloadingState(downloading: Boolean) {
        val current = _screenState.value
        if (current is DownloadScreenState.NeedsDownload) {
            _screenState.value = current.copy(isDownloading = downloading)
        }
    }

    private fun updateCategoryProgress(
        categoryKey: String,
        progress: Float,
        downloadedSize: Long,
    ) {
        val current = _screenState.value as? DownloadScreenState.NeedsDownload ?: return
        val categories = current.categories.map { category ->
            if (category.categoryKey == categoryKey) {
                category.copy(
                    downloadedSize = downloadedSize,
                    isDownloading = true,
                    progress = progress,
                )
            } else {
                category
            }
        }
        val requiredDownloaded = categories.filter { it.required }.sumOf { it.downloadedSize }
        val overallProgress = if (current.totalRequiredSize > 0L) {
            requiredDownloaded.toFloat() / current.totalRequiredSize
        } else {
            1f
        }
        _screenState.value = current.copy(
            categories = categories,
            overallProgress = overallProgress.coerceIn(0f, 1f),
            isDownloading = true,
        )
    }

    companion object {
        private const val TAG = "AssetDownloadVM"

        fun formatCategoryName(category: String): String = com.starception.submission.feature.quran.PublishedTafsirs.forCategory(category)?.let {
        "${it.englishLanguageName} tafsir · ${it.title}"
    } ?: when (category) {
            "quran_core" -> "Quran (Arabic + Tafseer)"
            "quran_translation" -> "Quran Translations"
            "quran_tafsir_bn" -> "Bengali Tafsir Ibn Kathir"
            "hadith_sahih_bukhari" -> "Sahih Bukhari"
            "hadith_sahih_muslim" -> "Sahih Muslim"
            "hadith_sunan_abu_dawud" -> "Sunan Abu Dawud"
            "hadith_sunan_tirmidhi" -> "Jami at-Tirmidhi"
            "hadith_shamayele_tirmidhi" -> "Shamai'l At-Tirmidhi"
            "hadith_sunan_nasai" -> "Sunan an-Nasa'i"
            "hadith_sunan_ibn_majah" -> "Sunan Ibn Majah"
            "hadith_musnad_ahmad" -> "Musnad Ahmad"
            "hadith_muwatta_malik" -> "Muwatta Malik"
            "hadith_sunan_darimi" -> "Sunan ad-Darimi"
            "json_data" -> "Islamic Reference Data"
            "news" -> "News Content"
            "model_tts_kokoro" -> "Kokoro TTS Engine"
            "model_tts_vits" -> "VITS TTS Engine"
            "model_tts_ryan" -> "Ryan TTS Voice"
            "model_tts_espeak" -> "eSpeak Phoneme Data"
            "model_asr" -> "Speech Recognition"
            "model_whisper" -> "Whisper STT Engine"
            "model_kws" -> "Keyword Detection"
            CatPettingAsset.CATEGORY -> CatPettingAsset.NAME
            "model_now_nudge" -> "Now Nudge Question Model"
            "model_now_nudge_knowledge" -> "Now Nudge Knowledge Model"
            "model_hadith_categorizer" -> "Hadith Book Generator Model"
            "bukhari_audio_bn" -> "Bukhari Audio (Bengali)"
            "quran_audio_arabic" -> "Quran Audio (Arabic)"
            "quran_audio_bengali" -> "Quran Audio (Bengali)"
            "quran_audio_english" -> "Quran Audio (English)"
            "quran_audio_urdu" -> "Quran Audio (Urdu)"
            "quran_audio_hindi" -> "Quran Audio (Hindi)"
            "other" -> "Additional Resources"
            else -> category.replace('_', ' ')
                .replaceFirstChar { it.uppercase() }
        }

        /**
         * Returns a display group for organizing categories in the UI.
         */
        fun categoryGroup(category: String): String = when {
            category.startsWith("quran_tafsir_") -> "Tafsir"
            category == "quran_core" || category == "quran_translation" -> "Holy Quran"
            category.startsWith("hadith_") -> "Hadith Collections"
            category.startsWith("quran_audio_") || category == "bukhari_audio_bn" -> "Audio Recitations"
            category.startsWith("model_tts_") -> "Text-to-Speech"
            category == "model_now_nudge" || category == "model_now_nudge_knowledge" ||
                category == "model_hadith_categorizer" || category == CatPettingAsset.CATEGORY -> "On-device AI"
            category.startsWith("model_") -> "Voice Recognition"
            category == "json_data" || category == "news" || category == "other" -> "App Data"
            else -> "Other"
        }

        /**
         * Returns a short description for a content group.
         */
        fun groupDescription(group: String): String = when (group) {
            "Holy Quran" -> "Arabic text, translations, and Arabic commentary"
            "Tafsir" -> "Published commentary by language · Offline downloads"
            "Hadith Collections" -> "Prophetic traditions and narrations"
            "Audio Recitations" -> "Quran and Hadith audio playback"
            "Text-to-Speech" -> "On-device voice engines for reading"
            "On-device AI" -> "Private models that run entirely on your device"
            "Voice Recognition" -> "Speech-to-text and voice commands"
            "App Data" -> "Reference data and news content"
            else -> ""
        }

        /**
         * Returns a sort order for groups to ensure consistent display.
         */
        fun groupSortOrder(group: String): Int = when (group) {
            "Holy Quran" -> 0
            "Tafsir" -> 1
            "Hadith Collections" -> 2
            "Audio Recitations" -> 3
            "Text-to-Speech" -> 4
            "On-device AI" -> 5
            "Voice Recognition" -> 6
            "App Data" -> 7
            else -> 8
        }

        fun categoryDescription(category: String): String = com.starception.submission.feature.quran.PublishedTafsirs.forCategory(category)?.let {
        "Published commentary · All 114 surahs · ${it.attribution}"
    } ?: when (category) {
            "quran_core" -> "Arabic text, Tafseer, and word meanings"
            "quran_translation" -> "11 languages including English and Bengali"
            "quran_tafsir_bn" -> "Tawheed Publication · All 114 surahs · Published Bengali commentary"
            "hadith_sahih_bukhari" -> "Most authentic collection, 7,563 hadith"
            "hadith_sahih_muslim" -> "Second most authentic, 7,453 hadith"
            "hadith_sunan_abu_dawud" -> "Focus on legal rulings, 5,274 hadith"
            "hadith_sunan_tirmidhi" -> "Includes grading of hadith, 3,956 hadith"
            "hadith_shamayele_tirmidhi" -> "56 chapters and 322 hadiths on the Prophet's character and appearance"
            "hadith_sunan_nasai" -> "Known for strict criteria, 5,758 hadith"
            "hadith_sunan_ibn_majah" -> "Covers fiqh topics, 4,341 hadith"
            "hadith_musnad_ahmad" -> "Largest collection, 27,647 hadith"
            "hadith_muwatta_malik" -> "Earliest compiled, Medina school of thought"
            "hadith_sunan_darimi" -> "Companion to the six major books"
            "json_data" -> "Duas, topics, and reference content"
            "news" -> "Islamic news and articles"
            "model_tts_kokoro" -> "High-quality neural voice for reading"
            "model_tts_vits" -> "Multi-speaker voice synthesis"
            "model_tts_ryan" -> "Natural English male voice"
            "model_tts_espeak" -> "Pronunciation data for text-to-speech"
            "model_asr" -> "On-device speech-to-text engine"
            "model_whisper" -> "Accurate English voice transcription"
            "model_kws" -> "Wake word and voice command detection"
            CatPettingAsset.CATEGORY -> CatPettingAsset.DESCRIPTION
            "model_now_nudge" -> "Creates source-grounded questions locally without sending content off-device"
            "model_now_nudge_knowledge" -> "Answers your questions from the downloaded Quran and Hadith, entirely on-device"
            "model_hadith_categorizer" -> "Generates the book/chapter structure of a hadith collection entirely on-device"
            "bukhari_audio_bn" -> "Sahih Bukhari narration in Bengali"
            "quran_audio_arabic" -> "Full Quran recitation by renowned Qari"
            "quran_audio_bengali" -> "Bengali translation audio recitation"
            "quran_audio_english" -> "English translation audio recitation"
            "quran_audio_urdu" -> "Urdu translation audio recitation"
            "quran_audio_hindi" -> "Hindi translation audio recitation"
            "other" -> "Supplementary app content"
            else -> ""
        }

        fun formatSize(bytes: Long): String = when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${bytes / 1024} KB"
            bytes < 1024 * 1024 * 1024 -> "%.1f MB".format(bytes.toFloat() / (1024 * 1024))
            else -> "%.2f GB".format(bytes.toFloat() / (1024 * 1024 * 1024))
        }
    }
}
