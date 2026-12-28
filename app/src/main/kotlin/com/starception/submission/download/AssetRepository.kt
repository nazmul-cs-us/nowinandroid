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

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.IOException
import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Unified asset access layer. Checks for downloaded CDN assets first,
 * then falls back to bundled APK assets for files that are still bundled.
 */
@Singleton
class AssetRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadManager: AssetDownloadManager,
) {
    /**
     * Get a database file, preferring CDN-downloaded version.
     * Returns the File if available, null if not yet downloaded.
     */
    fun getDatabaseFile(cdnKey: String): File? {
        // Reuse CDN downloads and persistent extracted/bundled fallbacks. This must use the same
        // resolution policy as the availability UI or a usable database can be reported missing.
        val localFile = downloadManager.getLocallyAvailableAssetFile(cdnKey)
        if (localFile != null) return localFile

        // Fall back to bundled asset by extracting to internal storage
        return tryExtractBundledAsset(cdnKey)
    }

    /**
     * Open an asset as InputStream, preferring CDN-downloaded version.
     */
    fun openAsset(cdnKey: String): InputStream? {
        // Check all persistent resolved copies first.
        val localFile = downloadManager.getLocallyAvailableAssetFile(cdnKey)
        if (localFile != null) return localFile.inputStream()

        // Fall back to bundled asset
        return tryOpenBundledAsset(cdnKey)
    }

    /**
     * Get the directory where a model category's files are stored.
     */
    fun getModelDirectory(cdnKeyPrefix: String): File? =
        downloadManager.getAssetDir(cdnKeyPrefix)

    /**
     * Check if an asset is available (either downloaded or bundled).
     */
    fun isAvailable(cdnKey: String): Boolean {
        if (downloadManager.isAssetAvailable(cdnKey)) return true
        return isBundled(cdnKey)
    }

    /**
     * Check if essential assets are ready (all required assets downloaded).
     */
    suspend fun hasEssentialAssets(): Boolean {
        val manifest = downloadManager.loadManifest() ?: return false
        return downloadManager.hasEssentialAssets(manifest)
    }

    /**
     * Get download state for UI observation.
     */
    fun getDownloadState(cdnKey: String): Flow<AssetDownloadManager.DownloadState> =
        downloadManager.getDownloadState(cdnKey)

    /** Observe an optional small text asset without initiating a download or reading on the UI thread. */
    fun downloadedText(cdnKey: String, maxBytes: Int): Flow<String?> = flow {
        getDownloadState(cdnKey).collect { emit(it) }
    }.map { state ->
        if (state != AssetDownloadManager.DownloadState.Completed) return@map null
        val file = downloadManager.getAssetFile(cdnKey) ?: return@map null
        if (file.length() !in 1L..maxBytes.toLong() || !downloadManager.isChecksumValid(cdnKey)) return@map null
        try {
            file.readText()
        } catch (_: IOException) {
            null // A simultaneous removal can race the read.
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Map from the CDN key back to the original bundled asset path.
     * This handles the path transformations done by generate_manifest.py.
     */
    private fun cdnKeyToBundledPath(cdnKey: String): String = when {
        cdnKey.startsWith("databases/quran/") ->
            "databases/${cdnKey.substringAfterLast('/')}"
        cdnKey.startsWith("json/") ->
            cdnKey.substringAfter("json/")
        cdnKey.startsWith("models/sherpa/") ->
            cdnKey.substringAfter("models/")
        cdnKey.startsWith("models/kws/") ->
            cdnKey.substringAfter("models/")
        cdnKey.startsWith("models/whisper/") ->
            cdnKey.substringAfter("models/")
        cdnKey.startsWith("models/tts/") ->
            cdnKey.substringAfter("models/")
        cdnKey.startsWith("models/") ->
            cdnKey
        else -> cdnKey
    }

    /**
     * An asset only counts as bundled if it has content. Some entries (e.g.
     * `databases/quran.db`) still ship as 0-byte placeholders now that the real file comes
     * from the CDN, and those open without error — reporting them as available hands callers
     * an empty database instead of sending them to the download.
     */
    private fun isBundled(cdnKey: String): Boolean {
        val bundledPath = cdnKeyToBundledPath(cdnKey)
        return try {
            context.assets.open(bundledPath).use { it.available() > 0 }
        } catch (_: Exception) {
            false
        }
    }

    private fun tryOpenBundledAsset(cdnKey: String): InputStream? {
        val bundledPath = cdnKeyToBundledPath(cdnKey)
        return try {
            context.assets.open(bundledPath)
        } catch (_: Exception) {
            Log.d(TAG, "Asset not bundled: $cdnKey (tried $bundledPath)")
            null
        }
    }

    /**
     * Extract a bundled asset to internal storage and return the File.
     * Used as fallback when CDN download is not yet available.
     */
    private fun tryExtractBundledAsset(cdnKey: String): File? {
        val bundledPath = cdnKeyToBundledPath(cdnKey)
        val extractDir = File(context.filesDir, "extracted_assets")
        val targetFile = File(extractDir, cdnKey)

        if (targetFile.exists() && targetFile.length() > 0) {
            return targetFile
        }

        return try {
            targetFile.parentFile?.mkdirs()
            context.assets.open(bundledPath).use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            // A 0-byte placeholder extracts "successfully" into a 0-byte file. Handing that
            // back reads as a real source and callers build empty databases from it, so
            // report nothing rather than something unusable.
            if (targetFile.length() > 0) {
                targetFile
            } else {
                targetFile.delete()
                Log.d(TAG, "Bundled asset is a 0-byte placeholder: $cdnKey")
                null
            }
        } catch (_: Exception) {
            Log.d(TAG, "Cannot extract bundled asset: $cdnKey (tried $bundledPath)")
            null
        }
    }

    companion object {
        private const val TAG = "AssetRepository"
    }
}
