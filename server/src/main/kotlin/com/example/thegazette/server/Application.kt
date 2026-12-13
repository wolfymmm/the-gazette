package com.example.thegazette.server

import com.example.thegazette.server.db.ArticleStore
import com.example.thegazette.server.db.CommentStore
import com.example.thegazette.server.db.GazetteDatabase
import com.example.thegazette.server.model.ErrorResponse
import com.example.thegazette.server.news.BbcRssProvider
import com.example.thegazette.server.news.ContentExtractor
import com.example.thegazette.server.news.GdeltProvider
import com.example.thegazette.server.news.GoogleNewsProvider
import com.example.thegazette.server.news.HttpFetcher
import com.example.thegazette.server.news.NewsProvider
import com.example.thegazette.server.news.NewsService
import com.example.thegazette.server.routes.configureRouting
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.NotFoundException
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.path
import io.ktor.server.response.respond
import kotlinx.serialization.json.Json
import org.slf4j.event.Level

/** Налаштування сервера зі змінних середовища. */
data class ServerConfig(
    val port: Int = 8095,
    val databaseUrl: String = "jdbc:sqlite:gazette.db",
    val cacheTtlMinutes: Long = 10
) {
    companion object {
        fun fromEnv(): ServerConfig = ServerConfig(
            port = System.getenv("PORT")?.toIntOrNull() ?: 8095,
            databaseUrl = "jdbc:sqlite:" + (System.getenv("DB_PATH") ?: "gazette.db"),
            cacheTtlMinutes = System.getenv("CACHE_TTL_MINUTES")?.toLongOrNull() ?: 10
        )
    }
}

/** Усі залежності сервера в одному місці (простий ручний DI). */
class ServerDependencies(
    val database: GazetteDatabase,
    val articles: ArticleStore,
    val comments: CommentStore,
    val news: NewsService
) : AutoCloseable {

    override fun close() {
        news.close()
        database.close()
    }

    companion object {
        fun create(
            config: ServerConfig,
            providers: List<NewsProvider>? = null,
            extractor: ContentExtractor? = null
        ): ServerDependencies {
            val database = GazetteDatabase(config.databaseUrl)
            val articles = ArticleStore(database)
            val fetcher = HttpFetcher()
            val news = NewsService(
                store = articles,
                providers = providers ?: listOf(BbcRssProvider(fetcher), GoogleNewsProvider(fetcher), GdeltProvider(fetcher)),
                extractor = extractor ?: ContentExtractor(fetcher),
                cacheTtlMs = config.cacheTtlMinutes * 60_000
            )
            return ServerDependencies(database, articles, CommentStore(database), news)
        }
    }
}

fun main() {
    val config = ServerConfig.fromEnv()
    val deps = ServerDependencies.create(config)
    embeddedServer(Netty, port = config.port, host = "0.0.0.0") {
        gazetteModule(deps)
    }.start(wait = true)
}

fun Application.gazetteModule(deps: ServerDependencies) {
    install(CallLogging) {
        level = Level.INFO
        filter { call -> call.request.path().startsWith("/api") }
    }
    install(ContentNegotiation) {
        json(Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            explicitNulls = true
        })
    }
    install(StatusPages) {
        exception<BadRequestException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(cause.message ?: "Bad request"))
        }
        exception<NotFoundException> { call, cause ->
            call.respond(HttpStatusCode.NotFound, ErrorResponse(cause.message ?: "Not found"))
        }
        exception<Throwable> { call, cause ->
            call.application.environment.log.error("Unhandled error", cause)
            call.respond(HttpStatusCode.InternalServerError, ErrorResponse("Internal server error"))
        }
    }
    monitor.subscribe(ApplicationStopped) { deps.close() }
    configureRouting(deps)
}
