package com.example.thegazette.server.news

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/** Результат розбору сторінки статті. */
data class ExtractedContent(
    val url: String,
    val paragraphs: List<String>,
    val imageUrl: String?,
    val author: String?,
    val description: String?
)

/**
 * Витягує зі сторінки статті уривок тексту (перші абзаци), опис, автора та ілюстрацію.
 * Посилання Google News спершу перетворюються на пряму адресу статті.
 * Повний текст не копіюється: у застосунку є кнопка переходу на першоджерело.
 */
class ContentExtractor(
    private val fetcher: Fetcher,
    private val decoder: GoogleNewsDecoder? = GoogleNewsDecoder(fetcher),
    private val maxParagraphs: Int = 12
) {
    suspend fun extract(url: String): ExtractedContent {
        val googleDecoder = decoder
        val realUrl = if (googleDecoder != null && googleDecoder.isGoogleNewsUrl(url)) {
            runCatching { googleDecoder.decode(url) }.getOrNull() ?: url
        } else url
        // Не вдалося розшифрувати посилання Google — сторінки статті немає
        if (googleDecoder != null && googleDecoder.isGoogleNewsUrl(realUrl)) {
            return ExtractedContent(url, emptyList(), null, null, null)
        }
        return parse(fetcher.get(realUrl), realUrl, maxParagraphs)
    }

    companion object {
        private val junk = listOf(
            "cookie", "subscribe", "sign up", "newsletter", "all rights reserved", "©", "javascript",
            "advertisement", "підпис", "реклама", "передплат", "copyright"
        )

        fun parse(html: String, baseUrl: String, maxParagraphs: Int = 12): ExtractedContent {
            val doc = Jsoup.parse(html, baseUrl)
            val jsonLd = readJsonLd(doc)

            val description = doc.meta("og:description") ?: doc.meta("description") ?: doc.meta("twitter:description")
            val image = (doc.meta("og:image") ?: doc.meta("twitter:image") ?: doc.meta("twitter:image:src") ?: jsonLd.image)
                ?.let { img -> if (img.startsWith("//")) "https:$img" else img }
                ?.let { img -> if (img.startsWith("/")) doc.absUrlOf(img) else img }
                ?.takeIf { it.startsWith("http") }
            val author = (doc.meta("author") ?: doc.meta("article:author") ?: jsonLd.author)
                ?.takeIf { !it.startsWith("http") && it.length in 3..80 }

            fun clean(texts: List<String>) = texts
                .map { it.replace(Regex("\\s+"), " ").trim() }
                .filter { t -> t.length >= 40 && junk.none { t.contains(it, ignoreCase = true) } }
                .distinct()

            // 1) Текст із розмітки статті
            val containers = listOfNotNull(
                doc.selectFirst("[itemprop=articleBody]"),
                doc.selectFirst("article"),
                doc.selectFirst("main"),
                doc.selectFirst("[class*=article-body]"),
                doc.selectFirst("[class*=story-body]"),
                doc.selectFirst("[class*=post-content]")
            )
            var paragraphs = containers.asSequence()
                .map { c -> clean(c.select("p").map { it.text() }) }
                .firstOrNull { it.size >= 2 }
                .orEmpty()
            // 2) Усі абзаци сторінки
            if (paragraphs.size < 2) paragraphs = clean(doc.select("p").map { it.text() })
            // 3) articleBody з JSON-LD
            if (paragraphs.isEmpty() && !jsonLd.body.isNullOrBlank()) {
                paragraphs = clean(jsonLd.body.split(Regex("\\n+|(?<=[.!?])\\s{2,}")))
            }
            // 4) Хоча б опис
            if (paragraphs.isEmpty()) paragraphs = listOfNotNull(description ?: jsonLd.description)

            return ExtractedContent(baseUrl, paragraphs.take(maxParagraphs), image, author, description ?: jsonLd.description)
        }

        private fun Document.meta(name: String): String? =
            (selectFirst("meta[property=$name]") ?: selectFirst("meta[name=$name]"))
                ?.attr("content")?.trim()?.takeIf { it.isNotEmpty() }

        private fun Document.absUrlOf(path: String): String =
            runCatching { java.net.URI(location()).resolve(path).toString() }.getOrDefault(path)

        private data class JsonLdInfo(val body: String?, val image: String?, val author: String?, val description: String?)

        /** Дані schema.org/NewsArticle з <script type="application/ld+json">. */
        private fun readJsonLd(doc: Document): JsonLdInfo {
            var body: String? = null
            var image: String? = null
            var author: String? = null
            var description: String? = null

            fun visit(e: JsonElement) {
                when (e) {
                    is JsonArray -> e.forEach(::visit)
                    is JsonObject -> {
                        if (body == null) (e["articleBody"] as? JsonPrimitive)?.content?.let { body = it }
                        if (description == null) (e["description"] as? JsonPrimitive)?.content?.let { description = it }
                        if (image == null) image = when (val img = e["image"]) {
                            is JsonPrimitive -> img.content
                            is JsonObject -> (img["url"] as? JsonPrimitive)?.content
                            is JsonArray -> img.firstOrNull()?.let { first ->
                                (first as? JsonPrimitive)?.content ?: ((first as? JsonObject)?.get("url") as? JsonPrimitive)?.content
                            }
                            else -> null
                        }
                        if (author == null) author = when (val a = e["author"]) {
                            is JsonObject -> (a["name"] as? JsonPrimitive)?.content
                            is JsonArray -> ((a.firstOrNull() as? JsonObject)?.get("name") as? JsonPrimitive)?.content
                            is JsonPrimitive -> a.content
                            else -> null
                        }
                        e["@graph"]?.let(::visit)
                    }
                    else -> Unit
                }
            }

            doc.select("script[type=application/ld+json]").forEach { script ->
                runCatching { visit(Json.parseToJsonElement(script.data())) }
            }
            return JsonLdInfo(body, image, author, description)
        }
    }
}
