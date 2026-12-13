package com.example.thegazette.server

import com.example.thegazette.server.model.Category
import com.example.thegazette.server.model.FeedRequest
import com.example.thegazette.server.model.Lang
import com.example.thegazette.server.news.BbcRssProvider
import com.example.thegazette.server.news.ContentExtractor
import com.example.thegazette.server.news.Countries
import com.example.thegazette.server.news.GdeltProvider
import com.example.thegazette.server.news.GoogleNewsDecoder
import com.example.thegazette.server.news.GoogleNewsProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Модульні тести розбору відповідей сторонніх сервісів. */
class ParsingTest {

    @Test
    fun `google news rss is parsed and source suffix removed`() {
        val xml = """
            <rss version="2.0"><channel><title>Top stories</title>
            <item>
              <title>Leaders meet in Paris - Reuters</title>
              <link>https://news.google.com/rss/articles/abc?oc=5</link>
              <guid isPermaLink="false">abc</guid>
              <pubDate>Sat, 12 Dec 2026 10:00:00 GMT</pubDate>
              <description>&lt;a href="x"&gt;Leaders meet&lt;/a&gt;</description>
              <source url="https://www.reuters.com">Reuters</source>
            </item>
            </channel></rss>
        """.trimIndent()
        val items = GoogleNewsProvider.parse(xml, Lang.EN)
        assertEquals(1, items.size)
        assertEquals("Leaders meet in Paris", items[0].title)
        assertEquals("Reuters", items[0].source)
        assertEquals(1_797_069_600_000L, items[0].publishedAt)
    }

    @Test
    fun `google news urls depend on language`() {
        val uk = GoogleNewsProvider.urlFor(FeedRequest.CategoryFeed(Category.SPORTS, Lang.UK))
        assertTrue(uk.contains("topic/SPORTS") && uk.contains("ceid=UA:uk"))
        val country = GoogleNewsProvider.urlFor(FeedRequest.CountryFeed("FR", Lang.EN))
        assertTrue(country.contains("France"))
    }

    @Test
    fun `bbc rss picks thumbnail and enlarges it`() {
        val xml = """
            <rss xmlns:media="http://search.yahoo.com/mrss/"><channel>
            <item>
              <title><![CDATA[Nasa heads to Scottish Highlands]]></title>
              <description><![CDATA[Scientists study rocks.]]></description>
              <link>https://www.bbc.co.uk/news/articles/x1</link>
              <pubDate>Sat, 12 Dec 2026 09:30:00 GMT</pubDate>
              <media:thumbnail width="240" height="135" url="https://ichef.bbci.co.uk/ace/standard/240/cpsprodpb/a.jpg"/>
            </item>
            </channel></rss>
        """.trimIndent()
        val item = BbcRssProvider.parse(xml, Lang.EN).single()
        assertEquals("Nasa heads to Scottish Highlands", item.title)
        assertEquals("Scientists study rocks.", item.description)
        assertEquals("https://ichef.bbci.co.uk/ace/standard/800/cpsprodpb/a.jpg", item.imageUrl)
    }

    @Test
    fun `gdelt json is parsed and rate limit text ignored`() {
        val body = """
            {"articles": [
              {"url":"https://site.fr/a","url_mobile":"","title":"France ' s new plan , explained",
               "seendate":"20261212T101500Z","socialimage":"https://site.fr/a.jpg","domain":"www.site.fr",
               "language":"English","sourcecountry":"France"},
              {"url":"https://site.de/b","title":"Deutsch","seendate":"20261212T101500Z","language":"German"}
            ]}
        """.trimIndent()
        val items = GdeltProvider.parse(body, Lang.EN)
        assertEquals(1, items.size)
        assertEquals("France's new plan, explained", items[0].title)
        assertEquals("site.fr", items[0].source)
        assertEquals("https://site.fr/a.jpg", items[0].imageUrl)

        assertTrue(GdeltProvider.parse("Please limit requests to one every 5 seconds", Lang.EN).isEmpty())
    }

    @Test
    fun `content extractor keeps long paragraphs only`() {
        val html = """
            <html><head><meta name="description" content="Short summary"><meta name="author" content="Lora Palmer"></head>
            <body><nav><p>Menu</p></nav><article>
              <p>Short.</p>
              <p>This paragraph is definitely long enough to be considered part of the article text.</p>
            </article></body></html>
        """.trimIndent()
        val content = ContentExtractor.parse(html, "https://example.com")
        assertEquals(1, content.paragraphs.size)
        assertEquals("Lora Palmer", content.author)
        assertEquals("Short summary", content.description)
        assertNull(content.imageUrl)
    }

    @Test
    fun `country names are localized`() {
        assertEquals("France", Countries.displayName("FR", Lang.EN))
        assertEquals("Франція", Countries.displayName("FR", Lang.UK))
        assertEquals("Косово", Countries.displayName("XK", Lang.UK))
        assertTrue(Countries.isSupported("ua"))
    }

    @Test
    fun `google news batch response is decoded`() {
        val body = ")]}'\n\n[[\"wrb.fr\",\"Fbv4je\",\"[\\\"garturlres\\\",\\\"https://www.example.com/news/story\\\",1]\",null,null,null,\"generic\"]]"
        assertEquals("https://www.example.com/news/story", GoogleNewsDecoder.parseBatchResponse(body))
        assertEquals("CBMiK2h0dHBz", GoogleNewsDecoder.articleId("https://news.google.com/rss/articles/CBMiK2h0dHBz?oc=5"))
    }
}
