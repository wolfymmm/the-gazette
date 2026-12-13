package com.example.thegazette.server.routes

import com.example.thegazette.server.ServerDependencies
import com.example.thegazette.server.db.CommentStore
import com.example.thegazette.server.model.Category
import com.example.thegazette.server.model.CountryDto
import com.example.thegazette.server.model.ErrorResponse
import com.example.thegazette.server.model.FeedRequest
import com.example.thegazette.server.model.HealthResponse
import com.example.thegazette.server.model.Lang
import com.example.thegazette.server.model.NewCommentRequest
import com.example.thegazette.server.news.Countries
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.NotFoundException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing

/**
 * REST API сервера The Gazette.
 *
 * GET    /health
 * GET    /api/v1/articles?category=front&lang=en&refresh=false
 * GET    /api/v1/articles/{id}
 * GET    /api/v1/articles/{id}/comments
 * POST   /api/v1/articles/{id}/comments
 * DELETE /api/v1/comments/{commentId}?userId=...
 * GET    /api/v1/countries?lang=en
 * GET    /api/v1/countries/{code}/articles?lang=en&refresh=false
 * GET    /api/v1/search?q=...&lang=en
 */
fun Application.configureRouting(deps: ServerDependencies) {
    routing {
        get("/") {
            call.respondText("The Gazette API is running. See /health and /api/v1/articles")
        }

        get("/health") {
            call.respond(HealthResponse(status = "ok", time = System.currentTimeMillis(), cachedArticles = deps.articles.count()))
        }

        route("/api/v1") {

            get("/articles") {
                val lang = Lang.parse(call.request.queryParameters["lang"])
                val category = Category.parse(call.request.queryParameters["category"])
                    ?: throw BadRequestException("Unknown category")
                val refresh = call.request.queryParameters["refresh"] == "true"
                call.respond(deps.news.feed(FeedRequest.CategoryFeed(category, lang), category.title(lang), refresh))
            }

            get("/articles/{id}") {
                val id = call.parameters["id"] ?: throw BadRequestException("Missing id")
                val article = deps.news.article(id) ?: throw NotFoundException("Article not found")
                call.respond(article)
            }

            get("/articles/{id}/comments") {
                val id = call.parameters["id"] ?: throw BadRequestException("Missing id")
                call.respond(deps.comments.list(id))
            }

            post("/articles/{id}/comments") {
                val id = call.parameters["id"] ?: throw BadRequestException("Missing id")
                val body = runCatching { call.receive<NewCommentRequest>() }.getOrElse {
                    throw BadRequestException("Invalid comment body")
                }
                val text = body.text.trim()
                val userName = body.userName.trim()
                if (text.isEmpty() || text.length > 1000) throw BadRequestException("Comment must be 1..1000 characters")
                if (userName.isEmpty() || userName.length > 60) throw BadRequestException("User name must be 1..60 characters")
                if (body.userId.isBlank()) throw BadRequestException("Missing userId")
                deps.articles.get(id) ?: throw NotFoundException("Article not found")
                val comment = deps.comments.add(id, body.userId, userName, text, System.currentTimeMillis())
                call.respond(HttpStatusCode.Created, comment)
            }

            delete("/comments/{commentId}") {
                val commentId = call.parameters["commentId"]?.toLongOrNull() ?: throw BadRequestException("Invalid comment id")
                val userId = call.request.queryParameters["userId"] ?: throw BadRequestException("Missing userId")
                when (deps.comments.delete(commentId, userId)) {
                    CommentStore.DeleteResult.DELETED -> call.respond(HttpStatusCode.NoContent)
                    CommentStore.DeleteResult.NOT_FOUND -> call.respond(HttpStatusCode.NotFound, ErrorResponse("Comment not found"))
                    CommentStore.DeleteResult.FORBIDDEN -> call.respond(HttpStatusCode.Forbidden, ErrorResponse("Not your comment"))
                }
            }

            get("/countries") {
                val lang = Lang.parse(call.request.queryParameters["lang"])
                call.respond(
                    Countries.supported
                        .map { CountryDto(it, Countries.displayName(it, lang)) }
                        .sortedBy { it.name }
                )
            }

            get("/countries/{code}/articles") {
                val code = call.parameters["code"]?.uppercase() ?: throw BadRequestException("Missing country code")
                if (!Countries.isSupported(code)) throw BadRequestException("Unsupported country: $code")
                val lang = Lang.parse(call.request.queryParameters["lang"])
                val refresh = call.request.queryParameters["refresh"] == "true"
                call.respond(deps.news.feed(FeedRequest.CountryFeed(code, lang), Countries.displayName(code, lang), refresh))
            }

            get("/search") {
                val query = call.request.queryParameters["q"]?.trim().orEmpty()
                if (query.length < 2) throw BadRequestException("Query must contain at least 2 characters")
                if (query.length > 100) throw BadRequestException("Query is too long")
                val lang = Lang.parse(call.request.queryParameters["lang"])
                call.respond(deps.news.feed(FeedRequest.SearchFeed(query, lang), query))
            }
        }
    }
}
