package com.starception.submission.feature.topic

import android.net.Uri
import android.util.Xml
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser

private val numberedTitle = Regex("""(?i)\b(?:ep(?:isode)?|juz)['’]?\s*[.#:-]?\s*(\d{1,4})\b""")

internal data class YaqeenAudioEpisode(
    val title: String,
    val audioUrl: String,
    val published: Long? = null,
    val season: Int? = null,
    val feedNumber: Int? = null,
) {
    // Publishers sometimes label previews Ep. 0 while their feed field starts at 1.
    val number = numberedTitle.find(title)?.groupValues?.get(1)?.toIntOrNull() ?: feedNumber
}

internal enum class EpisodeOrder(val label: String) {
    SERIES("Series order"), NEWEST("Newest first"), OLDEST("Oldest first")
}

internal fun orderedEpisodes(
    source: YaqeenAudioSource, episodes: List<YaqeenAudioEpisode>, order: EpisodeOrder,
): List<YaqeenAudioEpisode> {
    val byDate = compareBy<YaqeenAudioEpisode> { it.published ?: Long.MAX_VALUE }
    return when (order) {
        EpisodeOrder.NEWEST -> episodes.sortedByDescending { it.published ?: Long.MIN_VALUE }
        EpisodeOrder.OLDEST -> episodes.sortedWith(byDate)
        EpisodeOrder.SERIES -> when (source) {
            YaqeenAudioSource.RAMADAN, YaqeenAudioSource.QURAN -> {
                // A series repeats its numbering each year. Some feeds omit the season on
                // individual items, so group the annual Quran series by publication year.
                val groups = episodes.groupBy {
                    if (source == YaqeenAudioSource.RAMADAN) it.season
                    else it.published?.let { time -> java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneOffset.UTC).year }
                }
                groups.values.sortedByDescending { group -> group.mapNotNull { it.published }.maxOrNull() }
                    .flatMap { group -> group.sortedWith(compareBy<YaqeenAudioEpisode> { it.number ?: Int.MAX_VALUE }.then(byDate)) }
            }
            YaqeenAudioSource.FIRSTS -> episodes.sortedWith(byDate)
            YaqeenAudioSource.YAQEEN -> episodes.sortedByDescending { it.published ?: Long.MIN_VALUE }
            YaqeenAudioSource.ARCHIVE -> episodes.sortedBy { it.title.lowercase().replace(Regex("""\d+""")) { n -> n.value.padStart(10, '0') } }
        }
    }
}

internal enum class YaqeenAudioSource(val label: String, val url: String, val attribution: String) {
    FIRSTS("The Firsts", "https://rss.buzzsprout.com/1194665.rss", "Official Yaqeen Institute podcast"),
    YAQEEN("Yaqeen Podcast", "https://rss.buzzsprout.com/1014445.rss", "Official Yaqeen Institute podcast"),
    QURAN("Qur’an 30 for 30", "https://rss.buzzsprout.com/2449265.rss", "Official Yaqeen Institute podcast"),
    RAMADAN("Ramadan & Dhul Hijjah", "https://rss.buzzsprout.com/2460101.rss", "Official Yaqeen Institute podcast"),
    ARCHIVE("Omar Suleiman archive", "https://archive.org/metadata/omar-suleiman", "Internet Archive collection uploaded by enDawah; not an official Yaqeen feed"),
}

internal object YaqeenAudioCatalog {
    suspend fun load(source: YaqeenAudioSource): List<YaqeenAudioEpisode> = withContext(Dispatchers.IO) {
        val connection = URL(source.url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", "Deenly/1.0")
            require(connection.responseCode in 200..299) { "Audio source unavailable" }
            val body = connection.inputStream.bufferedReader().use { reader ->
                val builder = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    val size = reader.read(buffer)
                    if (size < 0) break
                    require(builder.length + size <= 8_000_000) { "Audio catalogue is too large" }
                    builder.append(buffer, 0, size)
                }
                builder.toString()
            }
            val entries = if (source == YaqeenAudioSource.ARCHIVE) parseArchive(body) else parseRss(body)
            require(entries.isNotEmpty()) { "No audio episodes available" }
            entries
        } finally {
            connection.disconnect()
        }
    }

    internal fun parseRss(body: String): List<YaqeenAudioEpisode> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        parser.setInput(body.reader())
        val episodes = mutableListOf<YaqeenAudioEpisode>()
        var published: Long? = null
        var season: Int? = null
        var episode: Int? = null
        val dateFormat = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", java.util.Locale.US)
        var insideItem = false
        var title: String? = null
        var url: String? = null
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.DOCDECL -> throw IllegalArgumentException("DTD not supported")
                XmlPullParser.START_TAG -> when (parser.name.substringAfterLast(':')) {
                    "item" -> {
                        insideItem = true
                        title = null
                        url = null
                        published = null
                        season = null
                        episode = null
                    }
                    "pubDate" -> if (insideItem) {
                        val raw = parser.nextText().trim()
                        published = dateFormat.parse(raw, java.text.ParsePosition(0))?.time
                    }
                    "episode" -> if (insideItem) episode = parser.nextText().trim().toIntOrNull()
                    "season" -> if (insideItem) season = parser.nextText().trim().toIntOrNull()
                    "title" -> if (insideItem) title = parser.nextText().trim()
                    "enclosure" -> if (insideItem) {
                        val type = parser.getAttributeValue(null, "type").orEmpty()
                        val candidate = parser.getAttributeValue(null, "url").orEmpty()
                        if (type.startsWith("audio/") && isAllowedPodcastUrl(candidate)) url = candidate
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name == "item") {
                    if (!title.isNullOrBlank() && url != null) episodes += YaqeenAudioEpisode(title, url, published, season, episode)
                    insideItem = false
                }
            }
            parser.next()
        }
        return episodes.distinctBy(YaqeenAudioEpisode::audioUrl)
    }

    internal fun parseArchive(body: String): List<YaqeenAudioEpisode> {
        val files = JSONObject(body).getJSONArray("files")
        return buildList {
            for (i in 0 until files.length()) {
                val file = files.getJSONObject(i)
                if (file.optString("format") != "VBR MP3") continue
                val name = file.optString("name")
                if (name.isBlank() || '/' in name || '\\' in name || name == "." || name == "..") continue
                val title = file.optString("title").takeIf { it.isNotBlank() && it != "null" }
                    ?: name.removeSuffix(".mp3").replace('-', ' ')
                add(YaqeenAudioEpisode(title, "https://archive.org/download/omar-suleiman/${Uri.encode(name)}"))
            }
        }.distinctBy(YaqeenAudioEpisode::audioUrl)
    }

    private fun isAllowedPodcastUrl(url: String): Boolean {
        val uri = Uri.parse(url)
        return uri.scheme == "https" && uri.host == "www.buzzsprout.com" && uri.userInfo == null && uri.port == -1
    }
}

private val punctuation = Regex("""[^\p{L}\p{N}]+""")
private val apostrophes = Regex("""['‘’ʼ]""")
private val combiningMarks = Regex("""\p{M}+""")

internal fun searchKey(text: String): String = java.text.Normalizer
    .normalize(text.lowercase(), java.text.Normalizer.Form.NFKD)
    .replace(combiningMarks, "")
    .replace(apostrophes, "")
    .replace(punctuation, " ").trim()

internal data class EpisodeMatch(val collection: YaqeenAudioSource, val episode: YaqeenAudioEpisode) {
    val key = searchKey(episode.title)
}

internal fun searchEpisodes(index: List<EpisodeMatch>, query: String): List<EpisodeMatch> {
    val phrase = searchKey(query)
    if (phrase.isEmpty()) return emptyList()
    val terms = phrase.split(' ')
    return index.filter { match -> terms.all { it in match.key } }
        .sortedBy { match ->
            when {
                match.key == phrase -> 0
                match.key.startsWith(phrase) -> 1
                phrase in match.key -> 2
                else -> 3
            }
        }
}
