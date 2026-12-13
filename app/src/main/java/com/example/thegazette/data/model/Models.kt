package com.example.thegazette.data.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.thegazette.R

// ---------------------------------------------------------------------------------
// DTO, які приходять із сервера The Gazette (JSON → Gson)
// ---------------------------------------------------------------------------------

data class ArticleDto(
    val id: String,
    val title: String,
    val description: String?,
    val author: String?,
    val source: String?,
    val url: String,
    val imageUrl: String?,
    val publishedAt: Long,
    val category: String?,
    val country: String?,
    val language: String?,
    val contentParagraphs: List<String>?
)

data class FeedResponseDto(
    val key: String,
    val title: String?,
    val updatedAt: Long,
    val stale: Boolean,
    val articles: List<ArticleDto>?
)

data class CommentDto(
    val id: Long,
    val articleId: String,
    val userId: String,
    val userName: String,
    val text: String,
    val createdAt: Long
)

data class NewCommentRequest(
    val userId: String,
    val userName: String,
    val text: String
)

// ---------------------------------------------------------------------------------
// Доменні моделі, з якими працює інтерфейс
// ---------------------------------------------------------------------------------

data class Article(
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
    val paragraphs: List<String> = emptyList()
)

data class Comment(
    val id: Long,
    val articleId: String,
    val userId: String,
    val userName: String,
    val text: String,
    val timestamp: Long
)

/** Профіль користувача (зберігається локально в DataStore). */
data class UserProfile(
    val id: String,
    val name: String,
    val email: String
)

/** Рубрики газети: id збігається з параметром category на сервері. */
enum class NewsCategory(
    val id: String,
    @StringRes val titleRes: Int,
    @DrawableRes val iconRes: Int
) {
    FRONT("front", R.string.category_front, R.drawable.ic_front),
    WORLD("world", R.string.category_world, R.drawable.ic_world),
    COMMERCE("commerce", R.string.category_commerce, R.drawable.ic_commerce),
    INNOVATIONS("innovations", R.string.category_innovations, R.drawable.ic_science),
    SCIENCE("science", R.string.category_science, R.drawable.ic_science),
    CULTURE("culture", R.string.category_culture, R.drawable.ic_fashion),
    SPORTS("sports", R.string.category_sports, R.drawable.ic_sport);

    companion object {
        fun fromId(id: String?): NewsCategory = entries.firstOrNull { it.id == id } ?: FRONT
    }
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Мови інтерфейсу та новин. Англійська — за замовчуванням. */
enum class AppLanguage(val code: String) {
    EN("en"), UK("uk");

    companion object {
        fun fromCode(code: String?): AppLanguage = entries.firstOrNull { it.code == code } ?: EN
    }
}
