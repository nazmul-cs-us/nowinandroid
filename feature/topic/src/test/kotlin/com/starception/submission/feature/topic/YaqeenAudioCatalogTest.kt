package com.starception.submission.feature.topic

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class YaqeenAudioCatalogTest {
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
