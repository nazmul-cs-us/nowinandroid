package com.starception.submission.feature.prayertimes

import androidx.compose.ui.geometry.Offset
import com.starception.submission.core.images.resources.Res
import com.starception.submission.core.images.resources.home_cover_prayer_sunrise_lake
import com.starception.submission.core.images.resources.home_cover_qibla_red_sea
import com.starception.submission.core.images.resources.home_cover_reading_forest_lake
import com.starception.submission.core.images.resources.home_cover_salah_misty_pines
import com.starception.submission.core.images.resources.home_cover_suggestion_mountain_road
import com.starception.submission.core.images.resources.home_cover_prayer_sunrise_lake_foreground
import com.starception.submission.core.images.resources.home_cover_salah_misty_pines_foreground
import com.starception.submission.core.images.resources.home_cover_reading_forest_lake_foreground
import com.starception.submission.core.images.resources.home_cover_qibla_red_sea_foreground
import com.starception.submission.core.images.resources.home_cover_suggestion_mountain_road_foreground
import org.jetbrains.compose.resources.DrawableResource

/** Offline extraction search guides only. Runtime uses the generated source-alpha contours. */
private fun trace(height: Int, vararg samples: Int): List<Offset> =
    samples.mapIndexed { index, y -> Offset(index.toFloat() / samples.lastIndex, y.toFloat() / height) }

private val prayerSkyline = trace(
    768,
    320, 321, 321, 321, 321, 320, 320, 320, 319, 319, 318, 317, 317, 317, 317, 316, 315, 314, 314, 312,
    309, 307, 305, 303, 303, 302, 301, 299, 297, 296, 295, 297, 299, 302, 303, 302, 302, 303, 302, 298,
    298, 298, 298, 299, 299, 301, 303, 303, 304, 305, 298, 298, 298, 298, 297, 296, 296, 297, 297, 297,
    296, 295, 293, 292, 293, 293, 293, 293, 294, 294, 293, 293, 293, 293, 291, 288, 287, 285, 283, 281,
    279, 278, 275, 276, 279, 278, 277, 275, 273, 273, 273, 272, 272, 273, 275, 277, 278, 281, 284, 284,
    286, 287, 291, 292, 293, 296, 297, 298, 300, 300, 299, 298, 299, 300, 300, 300, 299, 299, 299, 300,
    301, 302, 304, 304, 306, 307, 309, 310, 311, 315, 324, 324, 323, 317, 319, 320, 320, 321, 321, 321,
    321, 323, 324, 325, 326, 327, 329, 330, 331, 332, 332, 332, 331, 331, 333, 333, 331, 330, 330, 329,
    326, 325, 324, 324, 323, 322, 321, 320, 320, 320, 320,
)

// Follow the continuous pine ridge below the mist in the center, up to the right-hand crest.
private val salahSkyline = trace(
    768,
    288, 288, 288, 287, 286, 284, 283, 283, 283, 282, 281, 279, 279, 278, 278, 276, 277, 276, 275, 274,
    274, 273, 272, 272, 271, 271, 269, 268, 267, 264, 264, 262, 260, 258, 258, 258, 256, 255, 254, 252,
    251, 250, 249, 248, 247, 246, 245, 242, 242, 240, 242, 240, 238, 240, 238, 237, 238, 238, 236, 236,
    238, 238, 236, 237, 238, 237, 236, 236, 236, 236, 234, 232, 235, 236, 234, 236, 234, 234, 232, 232,
    231, 230, 231, 229, 228, 230, 228, 228, 230, 228, 228, 229, 230, 228, 229, 229, 227, 229, 228, 229,
    229, 228, 228, 228, 226, 226, 224, 226, 224, 221, 222, 218, 218, 216, 212, 213, 209, 208, 208, 204,
    205, 202, 202, 200, 199, 197, 196, 194, 192, 194, 193, 190, 191, 192, 190, 190, 188, 188, 187, 186,
    184, 186, 184, 182, 182, 182, 180, 180, 178, 176, 178, 173, 174, 176, 176, 172, 172, 168, 169, 171,
    168, 166, 166, 163, 164, 162, 163, 160, 156, 156, 158,
)

private val readingSkyline = trace(
    768,
    158, 161, 162, 167, 170, 172, 174, 171, 171, 171, 173, 174, 173, 172, 178, 179, 180, 184, 189, 190,
    190, 192, 194, 194, 195, 199, 200, 199, 198, 196, 195, 192, 190, 188, 186, 183, 178, 175, 172, 170,
    169, 168, 168, 168, 168, 169, 170, 171, 171, 170, 168, 167, 165, 162, 159, 156, 155, 154, 152, 149,
    146, 144, 144, 143, 142, 141, 138, 137, 136, 137, 138, 139, 141, 143, 145, 144, 144, 145, 147, 148,
    150, 151, 154, 157, 160, 162, 165, 167, 168, 168, 169, 169, 170, 170, 170, 170, 170, 170, 170, 171,
    174, 174, 174, 176, 177, 177, 178, 179, 180, 182, 184, 187, 189, 191, 192, 194, 195, 196, 198, 199,
    200, 200, 201, 201, 202, 203, 203, 203, 204, 206, 206, 204, 202, 202, 202, 202, 202, 202, 203, 203,
    203, 203, 203, 203, 203, 203, 203, 203, 203, 203, 203, 203, 203, 203, 203, 203, 203, 203, 202, 202,
    200, 197, 195, 195, 195, 194, 187, 183, 182, 181, 185,
)

private val qiblaSkyline = trace(
    1536,
    794, 794, 794, 794, 794, 794, 794, 794, 794, 794, 794, 794, 794, 794, 794, 794,
    794, 794, 794, 794, 794, 794, 794, 794, 794, 794, 794, 794, 794, 794, 794, 794,
    794, 794, 794, 794, 794, 794, 794, 794, 791, 791, 794, 786, 794, 783, 782, 781,
    780, 778, 777, 775, 775, 770, 769, 766, 774, 774, 764, 764, 759, 757, 757, 757,
    756, 754, 753, 746, 746, 744, 741, 737, 733, 733, 731, 731, 729, 726, 721, 720,
    718, 716, 713, 710, 707, 702, 702, 699, 693, 693, 691, 685, 681, 675, 671, 670,
    668, 665, 659, 658, 652, 653, 651, 642, 632, 628, 631, 629, 627, 623, 620, 615,
    612, 592, 591, 589, 586, 577, 574, 574, 573, 573, 568, 566, 565, 564, 567, 570,
    571, 582, 588, 590, 591, 593, 598, 595, 595, 591, 593, 594, 596, 599, 599, 600,
    600, 604, 605, 604, 605, 606, 607, 610, 614, 615, 616, 617, 617, 618, 618, 623,
    625, 627, 628, 629, 630, 631, 632, 630, 633, 633, 633,
)

private val roadSkyline = trace(
    768,
    318, 318, 320, 322, 324, 329, 330, 331, 332, 334, 335, 335, 335, 335, 336, 337, 339, 340, 342, 345,
    347, 346, 334, 333, 331, 330, 329, 329, 329, 329, 330, 330, 330, 331, 332, 333, 334, 334, 335, 333,
    317, 315, 315, 315, 315, 314, 314, 315, 315, 315, 314, 312, 311, 310, 310, 309, 309, 309, 317, 317,
    315, 315, 313, 311, 310, 309, 308, 307, 306, 305, 304, 303, 302, 300, 299, 297, 295, 294, 292, 290,
    288, 285, 284, 282, 282, 281, 279, 277, 275, 273, 271, 270, 270, 270, 270, 270, 268, 267, 266, 266,
    266, 267, 268, 268, 268, 268, 268, 267, 266, 264, 263, 261, 261, 261, 261, 260, 259, 259, 259, 259,
    259, 259, 258, 257, 256, 254, 252, 250, 249, 248, 248, 247, 246, 245, 244, 243, 243, 244, 244, 245,
    245, 246, 247, 248, 249, 250, 251, 251, 252, 252, 252, 253, 265, 266, 265, 264, 263, 262, 261, 260,
    258, 258, 258, 257, 257, 257, 258, 258, 258, 258, 258,
)

internal fun skylineFor(resource: DrawableResource): List<Offset>? = when (resource) {
    Res.drawable.home_cover_prayer_sunrise_lake -> sourceTerrainContour("prayer")
    Res.drawable.home_cover_salah_misty_pines -> sourceTerrainContour("salah")
    Res.drawable.home_cover_reading_forest_lake -> sourceTerrainContour("reading")
    Res.drawable.home_cover_qibla_red_sea -> sourceTerrainContour("qibla")
    Res.drawable.home_cover_suggestion_mountain_road -> sourceTerrainContour("road")
    else -> null
}

internal fun foregroundFor(resource: DrawableResource): DrawableResource? = when (resource) {
    Res.drawable.home_cover_prayer_sunrise_lake -> Res.drawable.home_cover_prayer_sunrise_lake_foreground
    Res.drawable.home_cover_salah_misty_pines -> Res.drawable.home_cover_salah_misty_pines_foreground
    Res.drawable.home_cover_reading_forest_lake -> Res.drawable.home_cover_reading_forest_lake_foreground
    Res.drawable.home_cover_qibla_red_sea -> Res.drawable.home_cover_qibla_red_sea_foreground
    Res.drawable.home_cover_suggestion_mountain_road -> Res.drawable.home_cover_suggestion_mountain_road_foreground
    else -> null
}
