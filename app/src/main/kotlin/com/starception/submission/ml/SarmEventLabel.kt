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

package com.starception.submission.ml

/** SARM paper event labels; distinct from the app's posture labels. */
enum class SarmEventLabel(
    val code: String,
    val title: String,
    val instruction: String,
) {
    ST(
        code = "ST",
        title = "Standing",
        instruction = "Stand still and upright for the full capture.",
    ),
    STB(
        code = "STB",
        title = "Standing → Bowing",
        instruction = "Start standing; perform one smooth standing-to-bowing movement during the capture.",
    ),
    STP(
        code = "STP",
        title = "Standing → Prostration",
        instruction = "Start standing; perform one smooth standing-to-prostration movement during the capture.",
    ),
    BACKGROUND(
        code = "BACKGROUND",
        title = "Everyday activity",
        instruction = "Walk, sit or move normally without praying. Vary the activity between takes.",
    ),
}
