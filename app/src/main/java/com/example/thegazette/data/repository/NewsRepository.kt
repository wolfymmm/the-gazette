package com.example.thegazette.data.repository

import com.example.thegazette.data.local.AppDatabase
import com.example.thegazette.data.local.ArticleContentEntity
import com.example.thegazette.data.local.CommentEntity
import com.example.thegazette.data.local.FeedEntity
import com.example.thegazette.data.local.joinParagraphs
import com.example.thegazette.data.local.splitParagraphs
import com.example.thegazette.data.local.toDomain
import com.example.thegazette.data.local.toEntity
import com.example.thegazette.data.local.toSavedEntity
import com.example.thegazette.data.model.AppLanguage
import com.example.thegazette.data.model.Article
import com.example.thegazette.data.model.Comment
import com.example.thegazette.data.model.CommentDto
import com.example.thegazette.data.model.FeedResponseDto
import com.example.thegazette.data.model.NewCommentRequest
import com.example.thegazette.data.model.NewsCategory
import com.example.thegazette.data.remote.GazetteApiService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * Єдина точка доступу до новин: сервер (Retrofit) + локальний кеш (Room).
 * Інтерфейс завжди читає дані з Room (працює офлайн), а мережа лише оновлює кеш.
 */
class NewsRepository(
    private val api: GazetteApiService,
    private val db: AppDatabase,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val newsDao = db.newsDao()
    private val savedDao = db.savedArticleDao()
    private val commentDao = db.commentDao()

    // ------------------------------- Стрічки -------------------------------

    fun observeFeed(feedKey: String): Flow<List<Article>> =
        newsDao.observeFeed(feedKey).map { list -> list.map { it.toDomain() } }

    fun observeFeedUpdatedAt(feedKey: String): Flow<Long?> =
        newsDao.observeFeedInfo(feedKey).map { it?.updatedAt }

    /**
     * Оновлює стрічку рубрики.
     * @param followUp повторний запит без перевірки локальної свіжості (сервер тим часом
     *                 міг дозавантажити фото й текст статей у фоні)
     * @return true, якщо частина статей ще без фото — варто повторити запит трохи згодом
     */
    suspend fun refreshCategory(
        category: NewsCategory,
        language: AppLanguage,
        force: Boolean = false,
        followUp: Boolean = false
    ): Result<Boolean> {
        val key = categoryKey(category, language)
        if (!force && !followUp && isFresh(key)) return Result.success(false)
        return runCatching { store(key, api.getArticles(category.id, language.code, force), language) }
    }

    suspend fun refreshCountry(
        countryCode: String,
        language: AppLanguage,
        force: Boolean = false,
        followUp: Boolean = false
    ): Result<Boolean> {
        val key = countryKey(countryCode, language)
        if (!force && !followUp && isFresh(key)) return Result.success(false)
        return runCatching { store(key, api.getCountryArticles(countryCode, language.code, force), language) }
    }

    suspend fun search(query: String, language: AppLanguage): Result<Unit> = runCatching {
        store(searchKey(language), api.search(query, language.code), language, keepOldWhenEmpty = false)
        Unit
    }

    private suspend fun isFresh(key: String): Boolean {
        val info = newsDao.feedInfo(key) ?: return false
        return clock() - info.updatedAt < FRESHNESS_MS
    }

    /** @return true, якщо понад чверть статей ще без фото (сервер догружає їх у фоні). */
    private suspend fun store(key: String, response: FeedResponseDto, language: AppLanguage, keepOldWhenEmpty: Boolean = true): Boolean {
        val articles = response.articles.orEmpty().map { it.toEntity(language.code) }
        // Якщо сервер нічого не віддав (напр., джерела недоступні) — лишаємо попередній кеш
        if (articles.isEmpty() && keepOldWhenEmpty && newsDao.feedInfo(key) != null) return false
        newsDao.replaceFeed(FeedEntity(key, clock(), response.updatedAt), articles)
        val withoutImage = articles.count { it.imageUrl == null }
        return articles.isNotEmpty() && withoutImage * 4 > articles.size
    }

    // ------------------------------- Стаття -------------------------------

    /** Стаття з кешу стрічок або зі збережених (офлайн). */
    fun observeArticle(id: String): Flow<Article?> = combine(
        newsDao.observeArticle(id),
        newsDao.observeContent(id),
        savedDao.observe(id)
    ) { article, content, saved ->
        when {
            article != null -> {
                val paragraphs = content?.paragraphs?.splitParagraphs()
                    ?: saved?.paragraphs?.splitParagraphs()
                    ?: emptyList()
                article.toDomain(paragraphs)
            }
            saved != null -> saved.toDomain()
            else -> null
        }
    }

    fun observeContentLoaded(id: String): Flow<Boolean> =
        newsDao.observeContent(id).map { it != null && it.paragraphs.isNotEmpty() }

    /** Завантажує з сервера уривок тексту статті. */
    suspend fun loadArticleContent(id: String, language: AppLanguage): Result<Unit> = runCatching {
        val dto = api.getArticleDetails(id)
        val paragraphs = dto.contentParagraphs.orEmpty()
        newsDao.upsertArticles(listOf(dto.toEntity(language.code)))
        newsDao.upsertContent(ArticleContentEntity(id, paragraphs.joinParagraphs(), clock()))
        // Оновлюємо й збережену копію, щоб текст був доступний офлайн
        savedDao.get(id)?.let { saved ->
            if (paragraphs.isNotEmpty()) savedDao.upsert(saved.copy(paragraphs = paragraphs.joinParagraphs()))
        }
    }

    // ------------------------------- Збережені -------------------------------

    fun observeSaved(): Flow<List<Article>> = savedDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeIsSaved(id: String): Flow<Boolean> = savedDao.observeIsSaved(id)

    suspend fun setSaved(article: Article, saved: Boolean) {
        if (saved) savedDao.upsert(article.toSavedEntity(clock())) else savedDao.delete(article.id)
    }

    suspend fun removeSaved(id: String) = savedDao.delete(id)

    // ------------------------------- Коментарі -------------------------------

    fun observeComments(articleId: String): Flow<List<Comment>> =
        commentDao.getCommentsForArticle(articleId).map { list ->
            list.map { Comment(it.id, it.articleId, it.userId, it.userName, it.text, it.timestamp) }
        }

    suspend fun refreshComments(articleId: String): Result<Unit> = runCatching {
        commentDao.replaceForArticle(articleId, api.getComments(articleId).map { it.toEntity() })
    }

    suspend fun postComment(articleId: String, userId: String, userName: String, text: String): Result<Unit> = runCatching {
        val created = api.postComment(articleId, NewCommentRequest(userId, userName, text))
        commentDao.insertComment(created.toEntity())
    }

    suspend fun deleteComment(comment: Comment, userId: String): Result<Unit> = runCatching {
        val response = api.deleteComment(comment.id, userId)
        if (response.isSuccessful || response.code() == 404) {
            commentDao.deleteComment(comment.id)
        } else {
            error("HTTP ${response.code()}")
        }
    }

    private fun CommentDto.toEntity() = CommentEntity(id, articleId, userId, userName, text, createdAt)

    // ------------------------------- Сервісне -------------------------------

    suspend fun clearCache() = newsDao.clearCache()

    /** Отримати головну стрічку напряму (для фонової перевірки новин). */
    suspend fun fetchTopHeadline(language: AppLanguage): Article? {
        val response = api.getArticles(NewsCategory.FRONT.id, language.code)
        store(categoryKey(NewsCategory.FRONT, language), response, language)
        return response.articles.orEmpty().firstOrNull()?.toEntity(language.code)?.toDomain()
    }

    companion object {
        /** Скільки стрічка вважається свіжою (без примусового оновлення). */
        const val FRESHNESS_MS = 5 * 60_000L

        fun categoryKey(category: NewsCategory, language: AppLanguage) = "cat:${category.id}:${language.code}"
        fun countryKey(countryCode: String, language: AppLanguage) = "country:$countryCode:${language.code}"
        fun searchKey(language: AppLanguage) = "search:${language.code}"
    }
}
