package com.example.thegazette.server

import com.example.thegazette.server.model.CommentDto
import com.example.thegazette.server.model.FeedRequest
import com.example.thegazette.server.model.FeedResponse
import com.example.thegazette.server.model.Lang
import com.example.thegazette.server.model.RawArticle
import com.example.thegazette.server.news.ContentExtractor
import com.example.thegazette.server.news.Fetcher
import com.example.thegazette.server.news.NewsProvider
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Інтеграційні тести REST API з фейковими джерелами новин і БД у пам'яті. */
class ApiTest {

    private val json = Json { ignoreUnknownKeys = true }

    private class FakeProvider(private val items: List<RawArticle>) : NewsProvider {
        val calls = AtomicInteger(0)
        var lastRequest: FeedRequest? = null
        override val name = "fake"
        override suspend fun fetch(request: FeedRequest): List<RawArticle> {
            calls.incrementAndGet()
            lastRequest = request
            return items
        }
    }

    private fun raw(title: String, url: String, minutesAgo: Long, image: String? = null) = RawArticle(
        url = url,
        title = title,
        description = "Description of $title",
        source = "Test Source",
        author = null,
        imageUrl = image,
        publishedAt = System.currentTimeMillis() - minutesAgo * 60_000,
        language = Lang.EN,
        provider = "bbc"
    )

    private val sampleHtml = """
        <html><head><meta property="og:image" content="https://img.example.com/a.jpg"></head>
        <body><article>
        <p>The first paragraph of this test article is long enough to be extracted by the server.</p>
        <p>The second paragraph also contains enough characters to pass the minimal length filter.</p>
        </article></body></html>
    """.trimIndent()

    private fun withServer(provider: FakeProvider, block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        val deps = ServerDependencies.create(
            config = ServerConfig(databaseUrl = "jdbc:sqlite::memory:"),
            providers = listOf(provider),
            extractor = ContentExtractor(Fetcher { sampleHtml })
        )
        application { gazetteModule(deps) }
        block()
    }

    @Test
    fun `health endpoint responds ok`() {
        withServer(FakeProvider(emptyList())) {
            val response = client.get("/health")
            assertEquals(HttpStatusCode.OK, response.status)
            assertTrue(response.bodyAsText().contains("\"status\":\"ok\""))
        }
    }

    @Test
    fun `feed is sorted, deduplicated and cached`() {
        val provider = FakeProvider(
            listOf(
                raw("Older story", "https://example.com/1", 120),
                raw("Newest story", "https://example.com/2", 5, image = "https://img/2.jpg"),
                raw("Newest  story!", "https://example.com/2-copy", 6), // дублікат заголовка
                raw("Too old story", "https://example.com/old", 60L * 24 * 30)
            )
        )
        withServer(provider) {
            val first = json.decodeFromString<FeedResponse>(client.get("/api/v1/articles?category=world&lang=en").bodyAsText())
            assertEquals(listOf("Newest story", "Older story"), first.articles.map { it.title })
            assertEquals("https://img/2.jpg", first.articles.first().imageUrl)
            assertEquals("world", first.articles.first().category)

            // Повторний запит у межах TTL береться з кешу БД
            client.get("/api/v1/articles?category=world&lang=en")
            assertEquals(1, provider.calls.get())

            // refresh=true примусово звертається до джерел
            client.get("/api/v1/articles?category=world&lang=en&refresh=true")
            assertEquals(2, provider.calls.get())
        }
    }

    @Test
    fun `unknown category returns 400`() {
        withServer(FakeProvider(emptyList())) {
            assertEquals(HttpStatusCode.BadRequest, client.get("/api/v1/articles?category=gossip").status)
        }
    }

    @Test
    fun `country feed uses country request and validates code`() {
        val provider = FakeProvider(listOf(raw("Paris news", "https://example.com/fr", 10)))
        withServer(provider) {
            val ok = client.get("/api/v1/countries/fr/articles?lang=uk")
            assertEquals(HttpStatusCode.OK, ok.status)
            val feed = json.decodeFromString<FeedResponse>(ok.bodyAsText())
            assertEquals("FR", feed.articles.single().country)
            assertEquals(FeedRequest.CountryFeed("FR", Lang.UK), provider.lastRequest)

            assertEquals(HttpStatusCode.BadRequest, client.get("/api/v1/countries/QQ/articles").status)
        }
    }

    @Test
    fun `article details include extracted paragraphs`() {
        withServer(FakeProvider(listOf(raw("Story", "https://example.com/story", 3)))) {
            val feed = json.decodeFromString<FeedResponse>(client.get("/api/v1/articles").bodyAsText())
            val id = feed.articles.single().id
            val body = client.get("/api/v1/articles/$id").bodyAsText()
            assertTrue(body.contains("The first paragraph"))
            assertTrue(body.contains("https://img.example.com/a.jpg"))

            assertEquals(HttpStatusCode.NotFound, client.get("/api/v1/articles/unknown").status)
        }
    }

    @Test
    fun `comments can be added, listed and deleted only by author`() {
        withServer(FakeProvider(listOf(raw("Story", "https://example.com/story", 3)))) {
            val feed = json.decodeFromString<FeedResponse>(client.get("/api/v1/articles").bodyAsText())
            val id = feed.articles.single().id

            val created = client.post("/api/v1/articles/$id/comments") {
                contentType(ContentType.Application.Json)
                setBody("""{"userId":"u1","userName":"Yana","text":"Great piece"}""")
            }
            assertEquals(HttpStatusCode.Created, created.status)
            val comment = json.decodeFromString<CommentDto>(created.bodyAsText())

            val list = json.decodeFromString<List<CommentDto>>(client.get("/api/v1/articles/$id/comments").bodyAsText())
            assertEquals(listOf("Great piece"), list.map { it.text })

            val empty = client.post("/api/v1/articles/$id/comments") {
                contentType(ContentType.Application.Json)
                setBody("""{"userId":"u1","userName":"Yana","text":"   "}""")
            }
            assertEquals(HttpStatusCode.BadRequest, empty.status)

            assertEquals(HttpStatusCode.Forbidden, client.delete("/api/v1/comments/${comment.id}?userId=u2").status)
            assertEquals(HttpStatusCode.NoContent, client.delete("/api/v1/comments/${comment.id}?userId=u1").status)
            assertEquals(HttpStatusCode.NotFound, client.delete("/api/v1/comments/${comment.id}?userId=u1").status)
        }
    }

    @Test
    fun `search validates query length`() {
        withServer(FakeProvider(listOf(raw("Mars mission", "https://example.com/mars", 3)))) {
            assertEquals(HttpStatusCode.BadRequest, client.get("/api/v1/search?q=a").status)
            val feed = json.decodeFromString<FeedResponse>(client.get("/api/v1/search?q=mars").bodyAsText())
            assertEquals("Mars mission", feed.articles.single().title)
        }
    }
}
