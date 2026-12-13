package com.example.thegazette.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.thegazette.data.model.Article
import com.example.thegazette.data.model.ArticleDto

/** Кешована стаття зі стрічки. */
@Entity(tableName = "articles")
data class ArticleEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val author: String?,
    val source: String,
    val url: String,
    val imageUrl: String?,
    val publishedAt: Long,
    val category: String,
    val country: String?,
    val language: String
)

/** Позиція статті в конкретній стрічці (рубрика / країна / пошук). */
@Entity(
    tableName = "feed_items",
    primaryKeys = ["feedKey", "articleId"],
    indices = [Index("articleId")]
)
data class FeedItemEntity(
    val feedKey: String,
    val articleId: String,
    val position: Int
)

/** Відомості про стрічку: коли її востаннє оновлено. */
@Entity(tableName = "feeds")
data class FeedEntity(
    @PrimaryKey val feedKey: String,
    val updatedAt: Long,
    val serverUpdatedAt: Long
)

/** Текст статті, отриманий окремим запитом при відкритті. */
@Entity(tableName = "article_content")
data class ArticleContentEntity(
    @PrimaryKey val articleId: String,
    val paragraphs: String,
    val fetchedAt: Long
)

/** Збережена користувачем стаття (повна копія, доступна офлайн). */
@Entity(tableName = "saved_articles")
data class SavedArticleEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val author: String?,
    val source: String,
    val url: String,
    val imageUrl: String?,
    val publishedAt: Long,
    val category: String,
    val country: String?,
    val paragraphs: String,
    val savedAt: Long
)

// ----------------------------- Перетворення -----------------------------

private const val PARAGRAPH_SEPARATOR = "\u001F"

fun List<String>.joinParagraphs(): String = joinToString(PARAGRAPH_SEPARATOR)
fun String.splitParagraphs(): List<String> = if (isEmpty()) emptyList() else split(PARAGRAPH_SEPARATOR)

fun ArticleDto.toEntity(fallbackLanguage: String) = ArticleEntity(
    id = id,
    title = title,
    description = description.orEmpty(),
    author = author,
    source = source.orEmpty(),
    url = url,
    imageUrl = imageUrl,
    publishedAt = publishedAt,
    category = category ?: "front",
    country = country,
    language = language ?: fallbackLanguage
)

fun ArticleEntity.toDomain(paragraphs: List<String> = emptyList()) = Article(
    id = id,
    title = title,
    description = description,
    author = author,
    source = source,
    url = url,
    imageUrl = imageUrl,
    publishedAt = publishedAt,
    category = category,
    country = country,
    paragraphs = paragraphs
)

fun SavedArticleEntity.toDomain() = Article(
    id = id,
    title = title,
    description = description,
    author = author,
    source = source,
    url = url,
    imageUrl = imageUrl,
    publishedAt = publishedAt,
    category = category,
    country = country,
    paragraphs = paragraphs.splitParagraphs()
)

fun Article.toSavedEntity(savedAt: Long) = SavedArticleEntity(
    id = id,
    title = title,
    description = description,
    author = author,
    source = source,
    url = url,
    imageUrl = imageUrl,
    publishedAt = publishedAt,
    category = category,
    country = country,
    paragraphs = paragraphs.joinParagraphs(),
    savedAt = savedAt
)
