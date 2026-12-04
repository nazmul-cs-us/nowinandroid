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

package com.starception.submission.core.images

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.DrawableResource
import com.starception.submission.core.images.resources.Res
import com.starception.submission.core.images.resources.home_artwork_neutral
import com.starception.submission.core.images.resources.home_cover_prayer_sunrise_lake
import com.starception.submission.core.images.resources.home_cover_qibla_dunes
import com.starception.submission.core.images.resources.home_cover_reading_forest_lake
import com.starception.submission.core.images.resources.home_cover_salah_misty_pines
import com.starception.submission.core.images.resources.home_cover_suggestion_mountain_road

enum class HomeArtworkSubject {
    ISLAMIC_ARCHITECTURE,
    ISLAMIC_PATTERN,
    CALM_NATURE,
    SPACE,
}

data class HomeArtwork(
    val title: String,
    val artist: String,
    val sourceUrl: String,
    val day: DrawableResource,
    val night: DrawableResource,
    val subject: HomeArtworkSubject,
    val licenseName: String = "CC0",
    val licenseUrl: String = "https://creativecommons.org/publicdomain/zero/1.0/",
)

fun homeArtworkIndex(page: Int, rotation: Int): Int =
    ((rotation.toLong() + page.coerceIn(0, 4)) % homeArtworkGallery.size).toInt()

private fun generatedNatureArtwork(title: String, image: DrawableResource) = HomeArtwork(
    title = title,
    artist = "",
    sourceUrl = "",
    day = image,
    night = image,
    subject = HomeArtworkSubject.CALM_NATURE,
    licenseName = "AI-generated for Deenly",
    licenseUrl = "",
)

private val qiblaDesertArtwork = generatedNatureArtwork("Sandstone desert at dawn", Res.drawable.home_cover_qibla_dunes)

private val bundledNatureArtwork = listOf(
    generatedNatureArtwork("Mountain lake at sunrise", Res.drawable.home_cover_prayer_sunrise_lake),
    generatedNatureArtwork("Misty pine hillside", Res.drawable.home_cover_salah_misty_pines),
    generatedNatureArtwork("Forest reflected in a lake", Res.drawable.home_cover_reading_forest_lake),
    qiblaDesertArtwork,
    generatedNatureArtwork("Winding road into misty mountains", Res.drawable.home_cover_suggestion_mountain_road),
)

fun fixedHomeArtwork(page: Int): HomeArtwork? = qiblaDesertArtwork.takeIf { page == 3 }

@Composable
fun currentHomeArtwork(page: Int, useNightArtwork: Boolean = false): DrawableResource {
    // Bundled images are a stable fallback, not a pretend online refresh.
    val settings = rememberHomeArtworkSettings()
    val rotation = if (settings.theme == ArtworkTheme.SPACE) rememberHomeArtworkState(settings).rotation else 0
    val artwork = fixedHomeArtwork(page) ?: bundledHomeArtwork(page, settings.theme, rotation)
        ?: return Res.drawable.home_artwork_neutral
    return if (useNightArtwork) artwork.night else artwork.day
}

fun bundledHomeArtwork(page: Int, theme: ArtworkTheme, rotation: Int = 0): HomeArtwork? {
    val candidates = when (theme) {
        ArtworkTheme.NATURE -> bundledNatureArtwork
        ArtworkTheme.ISLAMIC -> homeArtworkGallery.filter { artwork ->
            artwork.subject == HomeArtworkSubject.ISLAMIC_ARCHITECTURE ||
                artwork.subject == HomeArtworkSubject.ISLAMIC_PATTERN
        }
        ArtworkTheme.SPACE -> spaceArtworkSamples
    }
    val start = if (theme == ArtworkTheme.SPACE) rotation.toLong().coerceAtLeast(0) else 0L
    return candidates.takeIf { it.isNotEmpty() }?.let { it[((start + page.coerceIn(0, 4)) % it.size).toInt()] }
}
