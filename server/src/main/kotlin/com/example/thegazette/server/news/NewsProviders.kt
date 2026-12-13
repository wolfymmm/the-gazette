package com.example.thegazette.server.news

import com.example.thegazette.server.model.Category
import com.example.thegazette.server.model.FeedRequest
import com.example.thegazette.server.model.Lang
import com.example.thegazette.server.model.RawArticle
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Стороннє джерело новин. */
interface NewsProvider {
    /** Коротка назва (зберігається в БД як provider). */
    val name: String

    /** Скільки мілісекунд запит клієнта чекає на це джерело; решта домерджиться у фоні. */
    val responseBudgetMs: Long get() = 15_000

    /** Повертає порожній список, якщо джерело не підтримує такий запит. */
    suspend fun fetch(request: FeedRequest): List<RawArticle>
}

internal fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)

/** Пошук дочірнього елемента за назвою тега без урахування регістру (для XML-парсера Jsoup). */
internal fun Element.child(tag: String): Element? = children().firstOrNull { it.tagName().equals(tag, ignoreCase = true) }

internal fun parseRfc1123(value: String?): Long? = value?.trim()?.let {
    runCatching { ZonedDateTime.parse(it, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
}

/** Прибирає HTML-теги з опису RSS. */
internal fun htmlToText(html: String?): String =
    if (html.isNullOrBlank()) "" else Jsoup.parse(html).text().trim()

// =====================================================================================
// Google News RSS — актуальні заголовки за рубриками, країнами та пошуком (en / uk).
// =====================================================================================
class GoogleNewsProvider(private val fetcher: Fetcher) : NewsProvider {
    override val name = "google"

    override suspend fun fetch(request: FeedRequest): List<RawArticle> =
        parse(fetcher.get(urlFor(request)), request.lang)

    companion object {
        private fun edition(lang: Lang) =
            if (lang == Lang.UK) "hl=uk&gl=UA&ceid=UA:uk" else "hl=en-US&gl=US&ceid=US:en"

        private val topics = mapOf(
            Category.WORLD to "WORLD",
            Category.COMMERCE to "BUSINESS",
            Category.INNOVATIONS to "TECHNOLOGY",
            Category.SCIENCE to "SCIENCE",
            Category.CULTURE to "ENTERTAINMENT",
            Category.SPORTS to "SPORTS"
        )

        fun urlFor(request: FeedRequest): String {
            val ed = edition(request.lang)
            return when (request) {
                is FeedRequest.CategoryFeed -> {
                    val topic = topics[request.category]
                    if (topic == null) "https://news.google.com/rss?$ed"
                    else "https://news.google.com/rss/headlines/section/topic/$topic?$ed"
                }
                is FeedRequest.CountryFeed -> {
                    val name = Countries.searchName(request.country, request.lang)
                    "https://news.google.com/rss/search?q=${encode("\"$name\" when:2d")}&$ed"
                }
                is FeedRequest.SearchFeed ->
                    "https://news.google.com/rss/search?q=${encode("${request.query} when:7d")}&$ed"
            }
        }

        fun parse(xml: String, lang: Lang): List<RawArticle> {
            val doc = Jsoup.parse(xml, "", Parser.xmlParser())
            return doc.getElementsByTag("item").mapNotNull { item ->
                val link = item.child("link")?.text()?.trim().orEmpty()
                val rawTitle = item.child("title")?.text()?.trim().orEmpty()
                if (link.isEmpty() || rawTitle.isEmpty()) return@mapNotNull null
                val source = item.child("source")?.text()?.trim().orEmpty()
                // Google додає « - Джерело» в кінець заголовка
                val title = if (source.isNotEmpty() && rawTitle.endsWith(" - $source")) {
                    rawTitle.removeSuffix(" - $source").trim()
                } else rawTitle
                RawArticle(
                    url = link,
                    title = title,
                    description = "",
                    source = source.ifEmpty { "Google News" },
                    author = null,
                    imageUrl = null,
                    publishedAt = parseRfc1123(item.child("pubDate")?.text()) ?: System.currentTimeMillis(),
                    language = lang,
                    provider = "google"
                )
            }
        }
    }
}

// =====================================================================================
// BBC RSS — рубрики з фотографіями та прямими посиланнями (англійською; укр. — головна).
// =====================================================================================
class BbcRssProvider(private val fetcher: Fetcher) : NewsProvider {
    override val name = "bbc"

    override suspend fun fetch(request: FeedRequest): List<RawArticle> {
        if (request !is FeedRequest.CategoryFeed) return emptyList()
        val url = feedUrl(request.category, request.lang) ?: return emptyList()
        return parse(fetcher.get(url), request.lang)
    }

    companion object {
        fun feedUrl(category: Category, lang: Lang): String? = when (lang) {
            Lang.UK -> if (category == Category.FRONT || category == Category.WORLD) "https://feeds.bbci.co.uk/ukrainian/rss.xml" else null
            Lang.EN -> when (category) {
                Category.FRONT -> "https://feeds.bbci.co.uk/news/rss.xml"
                Category.WORLD -> "https://feeds.bbci.co.uk/news/world/rss.xml"
                Category.COMMERCE -> "https://feeds.bbci.co.uk/news/business/rss.xml"
                Category.INNOVATIONS -> "https://feeds.bbci.co.uk/news/technology/rss.xml"
                Category.SCIENCE -> "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml"
                Category.CULTURE -> "https://feeds.bbci.co.uk/news/entertainment_and_arts/rss.xml"
                Category.SPORTS -> "https://feeds.bbci.co.uk/sport/rss.xml"
            }
        }

        fun parse(xml: String, lang: Lang): List<RawArticle> {
            val doc = Jsoup.parse(xml, "", Parser.xmlParser())
            val sourceName = if (lang == Lang.UK) "BBC News Україна" else "BBC News"
            return doc.getElementsByTag("item").mapNotNull { item ->
                val link = item.child("link")?.text()?.trim().orEmpty()
                val title = item.child("title")?.text()?.trim().orEmpty()
                if (link.isEmpty() || title.isEmpty()) return@mapNotNull null
                val thumb = (item.child("media:thumbnail") ?: item.child("media:content"))?.attr("url")
                RawArticle(
                    url = link,
                    title = title,
                    description = htmlToText(item.child("description")?.text()),
                    source = sourceName,
                    author = null,
                    imageUrl = thumb?.takeIf { it.isNotBlank() }?.replace("/240/", "/800/"),
                    publishedAt = parseRfc1123(item.child("pubDate")?.text()) ?: System.currentTimeMillis(),
                    language = lang,
                    provider = "bbc"
                )
            }
        }
    }
}

// =====================================================================================
// GDELT DOC 2.0 API — світовий моніторинг ЗМІ: прямі посилання та ілюстрації.
// Обмеження сервісу: не частіше одного запиту на 5 секунд, тому виклики серіалізуються.
// =====================================================================================
class GdeltProvider(
    private val fetcher: Fetcher,
    private val minIntervalMs: Long = 5_500
) : NewsProvider {
    override val name = "gdelt"
    override val responseBudgetMs: Long = 6_000

    private val mutex = Mutex()
    private var lastCallAt = 0L

    override suspend fun fetch(request: FeedRequest): List<RawArticle> {
        val url = urlFor(request)
        val body = mutex.withLock {
            val wait = lastCallAt + minIntervalMs - System.currentTimeMillis()
            if (wait > 0) delay(wait)
            try {
                fetcher.get(url)
            } finally {
                lastCallAt = System.currentTimeMillis()
            }
        }
        return parse(body, request.lang)
    }

    @Serializable
    private data class GdeltResponse(val articles: List<GdeltArticle> = emptyList())

    @Serializable
    private data class GdeltArticle(
        val url: String = "",
        val title: String = "",
        val seendate: String = "",
        val socialimage: String = "",
        val domain: String = "",
        val language: String = "",
        val sourcecountry: String = ""
    )

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }
        private val seenDateFormat = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

        private val categoryQueries = mapOf(
            Lang.EN to mapOf(
                Category.FRONT to "(president OR government OR minister)",
                Category.WORLD to "(international OR diplomacy OR summit)",
                Category.COMMERCE to "(economy OR business OR markets)",
                Category.INNOVATIONS to "(technology OR innovation OR startup)",
                Category.SCIENCE to "(science OR research OR scientists)",
                Category.CULTURE to "(culture OR film OR music OR museum)",
                Category.SPORTS to "(football OR tennis OR basketball OR olympic)"
            ),
            Lang.UK to mapOf(
                Category.FRONT to "(президент OR уряд OR міністр)",
                Category.WORLD to "(міжнародний OR дипломатія OR саміт)",
                Category.COMMERCE to "(економіка OR бізнес OR ринок)",
                Category.INNOVATIONS to "(технології OR інновації OR стартап)",
                Category.SCIENCE to "(наука OR дослідження OR вчені)",
                Category.CULTURE to "(культура OR фільм OR музика OR музей)",
                Category.SPORTS to "(футбол OR теніс OR баскетбол OR олімпійський)"
            )
        )

        private fun langFilter(lang: Lang) = if (lang == Lang.UK) "sourcelang:ukrainian" else "sourcelang:english"

        fun queryFor(request: FeedRequest): String = when (request) {
            is FeedRequest.CategoryFeed -> "${categoryQueries.getValue(request.lang).getValue(request.category)} ${langFilter(request.lang)}"
            is FeedRequest.CountryFeed -> "\"${Countries.searchName(request.country, request.lang)}\" ${langFilter(request.lang)}"
            is FeedRequest.SearchFeed -> "\"${request.query.replace("\"", "")}\" ${langFilter(request.lang)}"
        }

        fun urlFor(request: FeedRequest): String {
            val timespan = if (request is FeedRequest.CategoryFeed) "1d" else "3d"
            return "https://api.gdeltproject.org/api/v2/doc/doc?query=${encode(queryFor(request))}" +
                "&mode=artlist&format=json&sort=datedesc&maxrecords=40&timespan=$timespan"
        }

        fun parse(body: String, lang: Lang): List<RawArticle> {
            // На помилки й перевищення ліміту GDELT відповідає простим текстом, а не JSON
            if (!body.trimStart().startsWith("{")) return emptyList()
            val response = runCatching { json.decodeFromString(GdeltResponse.serializer(), body) }.getOrNull()
                ?: return emptyList()
            val expectedLanguage = if (lang == Lang.UK) "ukrainian" else "english"
            return response.articles
                .filter { it.url.isNotBlank() && it.title.isNotBlank() }
                .filter { it.language.isBlank() || it.language.equals(expectedLanguage, ignoreCase = true) }
                .map { a ->
                    RawArticle(
                        url = a.url,
                        title = cleanTitle(a.title),
                        description = "",
                        source = a.domain.removePrefix("www."),
                        author = null,
                        imageUrl = a.socialimage.takeIf { it.startsWith("http") },
                        publishedAt = parseSeenDate(a.seendate) ?: System.currentTimeMillis(),
                        language = lang,
                        provider = "gdelt"
                    )
                }
        }

        private fun parseSeenDate(value: String): Long? = runCatching {
            LocalDateTime.parse(value, seenDateFormat).toInstant(ZoneOffset.UTC).toEpochMilli()
        }.getOrNull()

        /** GDELT інколи віддає заголовки з пробілами навколо розділових знаків. */
        fun cleanTitle(title: String): String = title
            .replace(" ' s ", "'s ")
            .replace(Regex("\\s+([,.!?:;])"), "$1")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }
}
