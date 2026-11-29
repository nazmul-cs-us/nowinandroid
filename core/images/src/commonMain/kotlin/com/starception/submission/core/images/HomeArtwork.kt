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

private val qiblaDuneArtwork = generatedNatureArtwork("Sand dunes at sunset", Res.drawable.home_cover_qibla_dunes)

private val bundledNatureArtwork = listOf(
    generatedNatureArtwork("Mountain lake at sunrise", Res.drawable.home_cover_prayer_sunrise_lake),
    generatedNatureArtwork("Misty pine hillside", Res.drawable.home_cover_salah_misty_pines),
    generatedNatureArtwork("Forest reflected in a lake", Res.drawable.home_cover_reading_forest_lake),
    qiblaDuneArtwork,
    generatedNatureArtwork("Winding road into misty mountains", Res.drawable.home_cover_suggestion_mountain_road),
)

fun fixedHomeArtwork(page: Int): HomeArtwork? = qiblaDuneArtwork.takeIf { page == 3 }

@Composable
fun currentHomeArtwork(page: Int, useNightArtwork: Boolean = false): DrawableResource {
    // Bundled images are a stable fallback, not a pretend online refresh.
    val artwork = fixedHomeArtwork(page) ?: bundledHomeArtwork(page, rememberHomeArtworkSettings().theme)
        ?: return Res.drawable.home_artwork_neutral
    return if (useNightArtwork) artwork.night else artwork.day
}

fun bundledHomeArtwork(page: Int, theme: ArtworkTheme): HomeArtwork? {
    val candidates = when (theme) {
        ArtworkTheme.NATURE -> bundledNatureArtwork
        ArtworkTheme.ISLAMIC -> homeArtworkGallery.filter { artwork ->
            artwork.subject == HomeArtworkSubject.ISLAMIC_ARCHITECTURE ||
                artwork.subject == HomeArtworkSubject.ISLAMIC_PATTERN
        }
        ArtworkTheme.SPACE -> return null
    }
    return candidates.takeIf { it.isNotEmpty() }?.let { it[page.coerceIn(0, 4) % it.size] }
}
