package com.starception.submission.core.ui

import com.starception.submission.core.model.data.UserNewsResource

data class ChapterAudioTrack(val url: String, val title: String)

/** Preserve the topic's visible order, skipping missing clips and repeated chapter fallbacks. */
fun newsRecitationPlaylist(resources: List<UserNewsResource>): List<ChapterAudioTrack> = resources
    .mapNotNull { resource ->
        newsRecitationAudioUrl(resource.content, resource.type)?.let { ChapterAudioTrack(it, resource.title) }
    }
    .distinctBy(ChapterAudioTrack::url)
