package com.starception.submission.core.images

import com.starception.submission.core.images.resources.Res
import com.starception.submission.core.images.resources.home_space_moon_1
import com.starception.submission.core.images.resources.home_space_moon_2
import com.starception.submission.core.images.resources.home_space_moon_3
import com.starception.submission.core.images.resources.home_space_moon_4
import com.starception.submission.core.images.resources.home_space_moon_5
import com.starception.submission.core.images.resources.home_space_moon_6

val spaceArtworkSamples: List<HomeArtwork> = listOf(
    "Mineral Moon" to Res.drawable.home_space_moon_1,
    "Lunar Edge" to Res.drawable.home_space_moon_2,
    "Lunar Highlands" to Res.drawable.home_space_moon_3,
    "Crater Detail" to Res.drawable.home_space_moon_4,
    "Half Moon" to Res.drawable.home_space_moon_5,
    "Moon in Color" to Res.drawable.home_space_moon_6,
).map { (title, image) ->
    HomeArtwork(
        title = title,
        artist = "",
        sourceUrl = "",
        day = image,
        night = image,
        subject = HomeArtworkSubject.SPACE,
        licenseName = "User-supplied image",
        licenseUrl = "",
    )
}
