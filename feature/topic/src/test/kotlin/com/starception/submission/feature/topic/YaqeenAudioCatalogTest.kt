package com.starception.submission.feature.topic

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class YaqeenAudioCatalogTest {
    @Test fun historySurvivesReopenAndCompletionReplaysFromZero() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val first = com.starception.submission.core.ui.YaqeenHistory(context)
        first.save("one", 65000, 130000)
        first.save("two", 4000, 0)
        val reopened = com.starception.submission.core.ui.YaqeenHistory(context)
        assertEquals(65000, reopened["one"]!!.resumeMs)
        assertEquals(.5f, reopened["one"]!!.fraction)
        assertEquals(4000, reopened["two"]!!.resumeMs)
        reopened.save("one", 130000, 130000, completed = true)
        val replay = com.starception.submission.core.ui.YaqeenHistory(context)
        assertEquals(true, replay["one"]!!.completed)
        assertEquals(0, replay["one"]!!.resumeMs)
        replay.save("one", 6000, 130000)
        assertEquals(false, replay["one"]!!.completed)
        assertEquals(6000, replay["one"]!!.resumeMs)
    }

    @Test fun globalSearchKeepsEachEpisodeSourceAndRanksExactTitlesFirst() {
        val index = YaqeenAudioSource.entries.map { group ->
            EpisodeMatch(group, YaqeenAudioEpisode("Learning the Qur’an — Part 1", group.url))
        }
        assertEquals(YaqeenAudioSource.entries, searchEpisodes(index, "part quran").map { it.collection })
        val exact = EpisodeMatch(YaqeenAudioSource.FIRSTS, YaqeenAudioEpisode("Quran", "episode"))
        assertEquals(exact, searchEpisodes(index + exact, "QUR'AN").first())
        assertEquals(emptyList<EpisodeMatch>(), searchEpisodes(index, "unknown"))
        assertEquals(emptyList<EpisodeMatch>(), searchEpisodes(index, "  "))
    }

    @Test fun numberedEpisodesStayInsideTheirSeriesWithoutInventingMissingNumbers() {
        val feed = """<rss xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"><channel>
          <item><title>Ep.10 Ten</title><pubDate>Tue, 09 Jun 2026 14:00:00 -0500</pubDate><enclosure url="https://www.buzzsprout.com/10.mp3" type="audio/mpeg"/></item>
          <item><title>Ep.7 Seven</title><pubDate>Sat, 23 May 2026 14:00:00 -0500</pubDate><enclosure url="https://www.buzzsprout.com/7.mp3" type="audio/mpeg"/></item>
          <item><title>Another series</title><itunes:season>4</itunes:season><itunes:episode>1</itunes:episode><pubDate>Thu, 19 Mar 2026 14:00:00 -0500</pubDate><enclosure url="https://www.buzzsprout.com/1.mp3" type="audio/mpeg"/></item>
        </channel></rss>"""
        val items = YaqeenAudioCatalog.parseRss(feed)
        fun numbers(order: EpisodeOrder) = orderedEpisodes(YaqeenAudioSource.RAMADAN, items, order).map { it.number }
        assertEquals(listOf(7, 10, 1), numbers(EpisodeOrder.SERIES))
        assertEquals(listOf(10, 7, 1), numbers(EpisodeOrder.NEWEST))
        assertEquals(listOf(1, 7, 10), numbers(EpisodeOrder.OLDEST))
    }

    @Test fun podcastFeedOnlyAcceptsSecureAudioAndDeduplicates() {
        val xml = """<rss><channel>
          <item><title>First &amp; second</title><enclosure url="https://www.buzzsprout.com/1194665/a.mp3" type="audio/mpeg"/></item>
          <item><title>Duplicate</title><enclosure url="https://www.buzzsprout.com/1194665/a.mp3" type="audio/mpeg"/></item>
          <item><title>Unsafe</title><enclosure url="http://www.buzzsprout.com/a.mp3" type="audio/mpeg"/></item>
          <item><title>Other host</title><enclosure url="https://example.com/a.mp3" type="audio/mpeg"/></item>
          <item><title>Not audio</title><enclosure url="https://www.buzzsprout.com/a.mp3" type="text/html"/></item>
        </channel></rss>"""
        val items = YaqeenAudioCatalog.parseRss(xml)
        assertEquals(1, items.size)
        assertEquals("First & second", items.single().title)
    }

    @Test fun archiveUsesOnlyEncodedMp3Files() {
        val json = """{"files":[
          {"name":"first lecture.mp3","title":"First lecture","format":"VBR MP3"},
          {"name":"../bad.mp3","title":"Bad","format":"VBR MP3"},
          {"name":"first.ogg","format":"Ogg Vorbis"}] }"""
        val items = YaqeenAudioCatalog.parseArchive(json)
        assertEquals(1, items.size)
        assertEquals("First lecture", items.single().title)
        assertEquals("https://archive.org/download/omar-suleiman/first%20lecture.mp3", items.single().audioUrl)
    }
}
