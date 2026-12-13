package com.example.thegazette.server.news

import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import java.util.Base64

/**
 * Перетворює посилання Google News (news.google.com/rss/articles/…) на пряму адресу статті,
 * щоб можна було завантажити її текст та ілюстрацію.
 *
 * Новий формат посилань розшифровується через внутрішній ендпоінт batchexecute:
 * зі сторінки статті беруться підпис (data-n-a-sg) і час (data-n-a-ts).
 */
class GoogleNewsDecoder(private val fetcher: Fetcher) {

    fun isGoogleNewsUrl(url: String) = url.contains("news.google.com/") && url.contains("/articles/")

    suspend fun decode(url: String): String? {
        val id = articleId(url) ?: return null
        decodeLegacy(id)?.let { return it }

        val page = runCatching { fetcher.get("https://news.google.com/articles/$id") }
            .recoverCatching { fetcher.get("https://news.google.com/rss/articles/$id") }
            .getOrNull() ?: return null
        val element = Jsoup.parse(page).selectFirst("[data-n-a-sg]") ?: return null
        val signature = element.attr("data-n-a-sg")
        val timestamp = element.attr("data-n-a-ts")
        if (signature.isEmpty() || timestamp.isEmpty()) return null

        val inner = "[\"garturlreq\",[[\"X\",\"X\",[\"X\",\"X\"],null,null,1,1,\"US:en\",null,1,null,null,null,null,null,0,1]," +
            "\"X\",\"X\",1,[1,1,1],1,1,null,0,0,null,0],\"$id\",$timestamp,\"$signature\"]"
        val fReq = "[[[\"Fbv4je\",${Json.encodeToString(String.serializer(), inner)},null,\"generic\"]]]"
        val response = fetcher.postForm(
            "https://news.google.com/_/DotsSplashUi/data/batchexecute",
            mapOf("f.req" to fReq)
        )
        return parseBatchResponse(response)
    }

    companion object {
        fun articleId(url: String): String? =
            Regex("/articles/([A-Za-z0-9_\\-]+)").find(url)?.groupValues?.get(1)

        /** Старий формат: адреса закодована в самому ідентифікаторі (base64). */
        fun decodeLegacy(id: String): String? {
            if (id.startsWith("AU_yqL")) return null
            val bytes = runCatching { Base64.getUrlDecoder().decode(id.padEnd((id.length + 3) / 4 * 4, '=')) }.getOrNull()
                ?: return null
            val text = String(bytes, Charsets.ISO_8859_1)
            if (text.contains("AU_yqL")) return null
            return Regex("https?://[\\x21-\\x7E]+").find(text)?.value
                ?.takeIf { !it.contains("news.google.com") }
        }

        /** Відповідь batchexecute: )]}' … [["wrb.fr","Fbv4je","[\"garturlres\",\"https://…\",1]", …]] */
        fun parseBatchResponse(body: String): String? {
            val jsonPart = body.substringAfter("\n\n", body).trim()
            runCatching {
                val outer = Json.parseToJsonElement(jsonPart).jsonArray
                val payload = outer[0].jsonArray[2].jsonPrimitive.content
                val url = Json.parseToJsonElement(payload).jsonArray[1].jsonPrimitive.content
                if (url.startsWith("http")) return url
            }
            return Regex("garturlres\\\\\",\\\\\"(https?://[^\\\\\"]+)").find(body)?.groupValues?.get(1)
        }
    }
}
