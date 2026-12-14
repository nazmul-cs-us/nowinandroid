package com.starception.submission.shared.audio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object IosReciterLibrary : ReciterLibrary {
    override suspend fun previewUrl(source: QuranReciterSource?): String? = previewUrl(source, null)
    override suspend fun previewUrl(source: QuranReciterSource?, surahNumber: Int?): String? {
        val sample = surahNumber ?: source?.availableSurahs?.minOrNull() ?: 1
        return if (source == null) resolveIosQuranAudioUrl(sample, "ar", false)
        else IosReciterAudioStore.cachedUrl(source.id, sample) ?: source.urlForSurah(sample)
    }
    override fun createPreviewPlayer(): ReciterPreviewPlayback = IosReciterPreviewPlayback()
    private val catalogCache by lazy {
        val store = com.starception.submission.shared.storage.platformKeyValueStore()
        com.starception.submission.feature.quran.ReciterCatalogCache<QuranReciterSource>(
            read = { store.getString("quran_reciter_catalog") },
            write = { store.putString("quran_reciter_catalog", it) },
            readUpdatedAt = { store.getString("quran_reciter_catalog_updated_at")?.toLongOrNull() },
            writeUpdatedAt = { store.putString("quran_reciter_catalog_updated_at", it.toString()) },
            parse = { kotlinx.serialization.json.Json.decodeFromString<List<QuranReciterSource>>(it) },
        )
    }
    private suspend fun loadCatalog(forceRefresh: Boolean): List<QuranReciterSource> =
        catalogCache.load(forceRefresh) {
            kotlinx.serialization.json.Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(QuranReciterSource.serializer()), IosReciterCatalog.fetch())
        }
    override suspend fun catalog(): List<QuranReciterSource> = loadCatalog(false)
    override suspend fun refreshCatalog(): List<QuranReciterSource> = loadCatalog(true)
    override suspend fun timingCoverage(): Map<Int, Set<Int>>? = IosQdcMatches.coverage()
    override suspend fun download(source: QuranReciterSource, onCompleted: (Int, Int) -> Unit) {
        val expected = source.availableSurahs.size
        val completed = withContext(Dispatchers.Default) {
            IosReciterAudioStore.downloadAll(source, onCompleted)
        }
        check(completed == expected) {
            if (source.qdcRecordingId != null) "Saved $completed matching Surahs. Verified audio/timing pairs are unavailable for some remaining Surahs."
            else "Download interrupted. Retry to download the remaining surahs."
        }
    }
    override suspend fun offline(catalog: List<QuranReciterSource>): List<QuranReciterSource> = withContext(Dispatchers.Default) {
        val store = com.starception.submission.shared.storage.platformKeyValueStore()
        val remembered = runCatching {
            kotlinx.serialization.json.Json.decodeFromString<List<QuranReciterSource>>(store.getString("quran_offline_reciters").orEmpty())
        }.getOrDefault(emptyList())
        val cached = runCatching {
            kotlinx.serialization.json.Json.decodeFromString<List<QuranReciterSource>>(store.getString("quran_reciter_catalog").orEmpty())
        }.getOrDefault(emptyList())
        (remembered + catalog + cached + listOfNotNull(QuranReciterPreferences().selectedSource()))
            .distinctBy { it.id }.filter { count(it) > 0 }.sortedBy { it.displayName }
            .also { available -> available.forEach(IosReciterAudioStore::rememberSource) }
    }
    override fun count(source: QuranReciterSource): Int = IosReciterAudioStore.downloadedCount(source)
    override fun bytes(source: QuranReciterSource): Long = IosReciterAudioStore.downloadedBytes(source)
    override fun delete(source: QuranReciterSource) { IosReciterAudioStore.deleteAll(source) }
}
