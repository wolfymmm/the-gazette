package com.example.thegazette.server.model

import kotlinx.serialization.Serializable

/** Мова контенту, яку підтримує сервіс. */
enum class Lang(val code: String) {
    EN("en"), UK("uk");

    companion object {
        /** Невідома або порожня мова → англійська (мова за замовчуванням). */
        fun parse(value: String?): Lang = entries.firstOrNull { it.code.equals(value, ignoreCase = true) } ?: EN
    }
}

/** Рубрики газети (збігаються з вкладками на головному екрані застосунку). */
enum class Category(val id: String, val titleEn: String, val titleUk: String) {
    FRONT("front", "Front Page", "Головна"),
    WORLD("world", "World", "Світ"),
    COMMERCE("commerce", "Commerce", "Економіка"),
    INNOVATIONS("innovations", "Innovations", "Інновації"),
    SCIENCE("science", "Science", "Наука"),
    CULTURE("culture", "Culture", "Культура"),
    SPORTS("sports", "Sports", "Спорт");

    fun title(lang: Lang) = if (lang == Lang.UK) titleUk else titleEn

    companion object {
        fun parse(value: String?): Category? =
            if (value.isNullOrBlank()) FRONT else entries.firstOrNull { it.id.equals(value, ignoreCase = true) }
    }
}

/** Запит стрічки новин. key — ключ кешу в базі даних. */
sealed interface FeedRequest {
    val lang: Lang
    val key: String
    /** Рубрика, яку отримають статті цієї стрічки. */
    val category: Category

    data class CategoryFeed(override val category: Category, override val lang: Lang) : FeedRequest {
        override val key get() = "cat:${category.id}:${lang.code}"
    }

    data class CountryFeed(val country: String, override val lang: Lang) : FeedRequest {
        override val key get() = "country:$country:${lang.code}"
        override val category get() = Category.WORLD
    }

    data class SearchFeed(val query: String, override val lang: Lang) : FeedRequest {
        override val key get() = "search:${query.lowercase().trim()}:${lang.code}"
        override val category get() = Category.FRONT
    }
}

/** Стаття в тому вигляді, в якому її повертає зовнішнє джерело. */
data class RawArticle(
    val url: String,
    val title: String,
    val description: String,
    val source: String,
    val author: String?,
    val imageUrl: String?,
    val publishedAt: Long,
    val language: Lang,
    val provider: String
)

/** Стаття, збережена в базі даних сервера. */
data class ArticleRecord(
    val id: String,
    val url: String,
    val title: String,
    val description: String,
    val source: String,
    val author: String?,
    val imageUrl: String?,
    val publishedAt: Long,
    val language: Lang,
    val category: Category,
    val country: String?,
    val provider: String,
    val contentParagraphs: List<String>?,
    val contentFetchedAt: Long?
) {
    fun toDto(includeContent: Boolean = false) = ArticleDto(
        id = id,
        title = title,
        description = description,
        author = author,
        source = source,
        url = url,
        imageUrl = imageUrl,
        publishedAt = publishedAt,
        category = category.id,
        country = country,
        language = language.code,
        contentParagraphs = if (includeContent) contentParagraphs.orEmpty() else emptyList()
    )
}

// ---------- DTO, що передаються клієнту (JSON) ----------

@Serializable
data class ArticleDto(
    val id: String,
    val title: String,
    val description: String,
    val author: String?,
    val source: String,
    val url: String,
    val imageUrl: String?,
    val publishedAt: Long,
    val category: String,
    val country: String?,
    val language: String,
    val contentParagraphs: List<String> = emptyList()
)

@Serializable
data class FeedResponse(
    val key: String,
    val title: String,
    val updatedAt: Long,
    val stale: Boolean,
    val articles: List<ArticleDto>
)

@Serializable
data class CountryDto(val code: String, val name: String)

@Serializable
data class CommentDto(
    val id: Long,
    val articleId: String,
    val userId: String,
    val userName: String,
    val text: String,
    val createdAt: Long
)

@Serializable
data class NewCommentRequest(val userId: String, val userName: String, val text: String)

@Serializable
data class ErrorResponse(val error: String)

@Serializable
data class HealthResponse(val status: String, val time: Long, val cachedArticles: Long)
