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

package com.starception.submission.feature.surah

import com.starception.submission.core.designsystem.theme.QuranFonts as SharedQuranFonts

/**
 * Font families for Quran display
 * Most commonly used Arabic fonts for Quranic text rendering
 *
 * - PDMSSaleem (Lateef): Traditional Quranic style, widely used in printed Qurans
 * - NoorEHidayat (Noto Naskh Arabic): Clean, modern Naskh style for excellent readability
 * - Thabit (Aref Ruqaa): Traditional Ruq'ah script style
 * - UthmanicScript (Scheherazade): Classical Uthmanic Hafs script
 * - Amiri: Classical Arabic typeface for Quranic text
 * - Poppins: Modern, clean font for English UI text
 */
object QuranFonts {
    /**
     * PDMS Saleem - Traditional Quranic font
     * Uses Lateef font (SIL Open Font License)
     * Professional Arabic typeface designed for Quranic text with full diacritical support
     */
    val PDMSSaleem get() = SharedQuranFonts.PDMSSaleem

    /**
     * Noor-e-Hidayat - Clean, readable Naskh style
     * Uses Noto Naskh Arabic (Google Fonts)
     * Modern, professional Arabic Naskh font optimized for digital Quran display
     */
    val NoorEHidayat get() = SharedQuranFonts.NoorEHidayat

    /**
     * Thabit - Traditional Arabic script
     * Uses Lateef Medium/SemiBold (SIL Open Font License)
     * Professional Arabic font with excellent readability for Quranic text
     */
    val Thabit get() = SharedQuranFonts.Thabit

    /**
     * Uthmanic Script - Authentic Quranic manuscript style
     * Uses Amiri Quran (SIL Open Font License)
     * Official font designed by Khaled Hosny specifically for Quranic text
     * Matches the traditional Mushaf Uthmani style used in most printed Qurans
     */
    val UthmanicScript get() = SharedQuranFonts.UthmanicScript

    /**
     * Amiri - Classical Arabic typeface
     * Elegant font for Quranic and classical Arabic text
     */
    val Amiri get() = SharedQuranFonts.Amiri

    /**
     * Scheherazade - New Testament style Arabic font
     * Alternative name for UthmanicScript
     */
    val Scheherazade get() = SharedQuranFonts.Scheherazade

    /**
     * IndoPak Script - Traditional Indo-Pakistani Quran style
     * Uses Naskh-Nastaleeq-IndoPak-QWBW (Islamic Studies Font)
     * Authentic Indo-Pakistani Mushaf style combining Naskh and Nastaliq scripts
     * Professional Quranic font optimized for word-by-word (QWBW) layouts
     * Source: https://islamicstudies.info/quran/arabic/fonts/
     */
    val IndoPakScript get() = SharedQuranFonts.IndoPakScript

    /**
     * Poppins - Modern UI font for English text
     * Used for UI elements, buttons, and English translations
     */
    val Poppins get() = SharedQuranFonts.Poppins
}
