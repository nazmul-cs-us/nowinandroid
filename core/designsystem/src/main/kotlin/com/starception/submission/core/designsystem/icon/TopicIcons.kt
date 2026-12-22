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

package com.starception.submission.core.designsystem.icon

import androidx.annotation.DrawableRes
import com.starception.submission.core.designsystem.R

/**
 * Maps a topic name to its bundled artwork. Matched by keyword so
 * minor name variations still resolve. Returns null for unknown topics, letting the
 * caller fall back to its remote image / default icon.
 */
@DrawableRes
fun topicIconResFor(name: String): Int? {
    val n = name.lowercase()
    return when {
        "yaqeen" in n -> R.drawable.topic_yaqeen
        "shamai" in n || "shamay" in n -> R.drawable.topic_shamayele_tirmidhi
        "bukhari" in n -> R.drawable.topic_sahih_bukhari
        "muslim" in n -> R.drawable.topic_sahih_muslim
        "tirmidhi" in n -> R.drawable.topic_jami_tirmidhi
        "dawud" in n -> R.drawable.topic_sunan_abu_dawud
        "nasai" in n || "nasa'i" in n -> R.drawable.topic_sunan_nasai
        "majah" in n -> R.drawable.topic_sunan_ibn_majah
        "muwatta" in n || "malik" in n -> R.drawable.topic_muwatta_malik
        "darimi" in n -> R.drawable.topic_sunan_darimi
        "musnad" in n || "ahmad" in n -> R.drawable.topic_musnad_ahmad
        "hadith" in n -> R.drawable.topic_sahih_bukhari
        "dua" in n -> R.drawable.topic_quranic_duas
        "quran" in n || "surah" in n -> R.drawable.topic_holy_quran
        "morning" in n || "evening" in n -> R.drawable.topic_morning_evening
        "prayer" in n -> R.drawable.topic_prayer
        "home" in n -> R.drawable.topic_home_daily
        "food" in n || "drink" in n -> R.drawable.topic_food_drink
        "travel" in n -> R.drawable.topic_travel
        "protection" in n -> R.drawable.topic_protection
        "distress" in n || "anxiety" in n -> R.drawable.topic_distress_anxiety
        "health" in n || "sick" in n -> R.drawable.topic_health_sickness
        "social" in n || "etiquette" in n -> R.drawable.topic_social_etiquette
        "death" in n || "funeral" in n -> R.drawable.topic_death_funeral
        "weather" in n || "nature" in n -> R.drawable.topic_weather_nature
        "hajj" in n || "umrah" in n -> R.drawable.topic_hajj_umrah
        "forgive" in n || "repent" in n -> R.drawable.topic_forgiveness_repentance
        "guidance" in n || "faith" in n -> R.drawable.topic_guidance_faith
        "remembrance" in n || "dhikr" in n -> R.drawable.topic_remembrance_dhikr
        "family" in n || "marriage" in n -> R.drawable.topic_family_marriage
        "sacrifice" in n || "worship" in n -> R.drawable.topic_sacrifice_worship
        else -> null
    }
}

/**
 * True for topic icons that are single-color glyphs and must be tinted to the theme
 * (otherwise they vanish against a dark background). Colorful icons return false.
 * Currently none — all topic icons are colorful — but kept for future solid-glyph icons.
 */
@Suppress("UNUSED_PARAMETER")
fun isMonochromeTopicIcon(name: String): Boolean = false
