package com.starception.submission.core.model.data

/** Stable identity for the online audio collection; not an ID in topics.db. */
object YaqeenTopic {
    const val ID = "yaqeen_audio"
    val topic = Topic(
        id = ID,
        name = "Yaqeen Institute",
        shortDescription = "Podcasts and Omar Suleiman lectures",
        longDescription = "Listen to Yaqeen Institute podcasts and Omar Suleiman lectures. " +
            "The enDawah Internet Archive collection is independently uploaded and is labelled separately.",
        url = "https://yaqeeninstitute.org/",
        imageUrl = "",
    )
}
