package com.example.thegazette.server.news

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration

/** Абстракція HTTP-завантаження (у тестах підміняється фейком). */
fun interface Fetcher {
    suspend fun get(url: String): String

    /** POST з тілом application/x-www-form-urlencoded. */
    suspend fun postForm(url: String, form: Map<String, String>): String =
        throw UnsupportedOperationException("POST is not supported by this fetcher")
}

/** Реалізація на стандартному java.net.http.HttpClient. */
class HttpFetcher(
    private val timeout: Duration = Duration.ofSeconds(15)
) : Fetcher {

    private val client: HttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(8))
        .build()

    override suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val request = HttpRequest.newBuilder(URI(url))
            .timeout(timeout)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml,application/rss+xml,application/json;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.8,uk;q=0.7")
            .GET()
            .build()
        send(request, url)
    }

    override suspend fun postForm(url: String, form: Map<String, String>): String = withContext(Dispatchers.IO) {
        val body = form.entries.joinToString("&") { (k, v) ->
            URLEncoder.encode(k, StandardCharsets.UTF_8) + "=" + URLEncoder.encode(v, StandardCharsets.UTF_8)
        }
        val request = HttpRequest.newBuilder(URI(url))
            .timeout(timeout)
            .header("User-Agent", USER_AGENT)
            .header("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()
        send(request, url)
    }

    private fun send(request: HttpRequest, url: String): String {
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() !in 200..299) {
            throw IOException("HTTP ${response.statusCode()} for $url")
        }
        return response.body()
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
    }
}
