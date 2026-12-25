package io.github.janhurn9400.liquidy

import io.github.janhurn9400.liquidy.data.NewsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NewsTest {
    @Test fun typedAddressesAreHttpsOrNothing() {
        assertEquals("https://example.org/feed", NewsRepository.feedAddress(" example.org/feed "))
        assertEquals("https://example.org/feed", NewsRepository.feedAddress("HTTPS://example.org/feed"))
        assertNull(NewsRepository.feedAddress("http://example.org/feed"))
        assertNull(NewsRepository.feedAddress("file:///etc/hosts"))
        assertNull(NewsRepository.feedAddress("exam"))
        assertNull(NewsRepository.feedAddress("two words.com"))
    }

    @Test fun rssCreditsTheDefaultFeedAndItsAuthor() {
        val rss = """<rss xmlns:dc="http://purl.org/dc/elements/1.1/"><channel><title>Global Voices</title><item>
            <title>A story</title><link>https://globalvoices.org/a</link><dc:creator>Ana</dc:creator>
            <pubDate>Thu, 24 Dec 2026 10:00:00 +0000</pubDate></item></channel></rss>"""
        val story = NewsRepository.parse(rss, "Global Voices · CC BY").single()
        assertEquals("A story", story.title)
        assertEquals("Global Voices · CC BY · Ana", story.source)
    }

    @Test fun atomFeedsAreRead() {
        val atom = """<feed><title>My feed</title><entry><title>Entry</title>
            <link rel="self" href="https://example.org/self"/><link href="https://example.org/e"/>
            <updated>2026-12-24T10:00:00Z</updated></entry></feed>"""
        val story = NewsRepository.parse(atom).single()
        assertEquals("https://example.org/e", story.link)
        assertEquals("My feed", story.source)
    }
}
