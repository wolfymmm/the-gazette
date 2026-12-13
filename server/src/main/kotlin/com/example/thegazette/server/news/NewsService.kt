package com.example.thegazette.server.news

import com.example.thegazette.server.db.ArticleStore
import com.example.thegazette.server.model.ArticleDto
import com.example.thegazette.server.model.ArticleRecord
import com.example.thegazette.server.model.FeedRequest
import com.example.thegazette.server.model.FeedResponse
import com.example.thegazette.server.model.RawArticle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Збирає новини з кількох джерел, усуває дублікати, кешує результат у БД
 * і віддає клієнту. Оновлення стрічки відбувається не частіше, ніж раз на [cacheTtlMs].
 *
 * Після оновлення статті «збагачуються»: зі сторінки першоджерела витягуються
 * ілюстрація та перші абзаци тексту. Перші [syncEnrichCount] статей — одразу
 * (у межах [syncEnrichBudgetMs]), решта — у фоні.
 */
class NewsService(
    private val store: ArticleStore,
    private val providers: List<NewsProvider>,
    private val extractor: ContentExtractor?,
    private val cacheTtlMs: Long = 10 * 60_000,
    private val maxAgeMs: Long = 7 * 24 * 60 * 60_000L,
    private val syncEnrichCount: Int = 8,
    private val syncEnrichBudgetMs: Long = 8_000,
    private val backgroundEnrichCount: Int = 40,
    private val clock: () -> Long = System::currentTimeMillis
) : AutoCloseable {

    private val log = LoggerFactory.getLogger(NewsService::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val feedLocks = ConcurrentHashMap<String, Mutex>()
    private val articleLocks = ConcurrentHashMap<String, Mutex>()
    private val enrichPermits = Semaphore(6)

    /** Повертає стрічку: з кешу, якщо він свіжий, інакше оновлює з джерел. */
    suspend fun feed(request: FeedRequest, title: String, forceRefresh: Boolean = false): FeedResponse {
        val lock = feedLocks.getOrPut(request.key) { Mutex() }
        return lock.withLock {
            val fetchedAt = store.feedFetchedAt(request.key)
            val fresh = fetchedAt != null && clock() - fetchedAt < cacheTtlMs
            var stale = false
            if (!fresh || forceRefresh) {
                val refreshed = refresh(request)
                if (!refreshed) stale = fetchedAt != null
            }
            val articles = store.feed(request.key)
            FeedResponse(
                key = request.key,
                title = title,
                updatedAt = store.feedFetchedAt(request.key) ?: 0L,
                stale = stale,
                articles = articles.map { it.toDto() }
            )
        }
    }

    /** Повертає статтю разом з уривком тексту (витягується при першому відкритті). */
    suspend fun article(id: String): ArticleDto? {
        val record = store.get(id) ?: return null
        val fetchedAt = record.contentFetchedAt
        // Немає тексту — пробуємо (повторно, але не частіше ніж раз на 30 хв)
        val retry = fetchedAt != null && record.contentParagraphs.isNullOrEmpty() && clock() - fetchedAt > 30 * 60_000
        if (fetchedAt == null || retry) {
            withTimeoutOrNull(25_000) { enrich(id, force = retry) }
        }
        return (store.get(id) ?: record).toDto(includeContent = true)
    }

    /** Завантажує сторінку статті й зберігає ілюстрацію, автора, опис і абзаци. */
    private suspend fun enrich(id: String, force: Boolean = false) {
        val ex = extractor ?: return
        val lock = articleLocks.getOrPut(id) { Mutex() }
        lock.withLock {
            val record = store.get(id) ?: return
            if (record.contentFetchedAt != null && !force) return
            enrichPermits.withPermit {
                runCatching { withTimeout(20_000) { ex.extract(record.url) } }
                    .onSuccess { c ->
                        store.updateContent(
                            id = id,
                            resolvedUrl = c.url.takeIf { it != record.url },
                            paragraphs = c.paragraphs,
                            imageUrl = c.imageUrl,
                            author = c.author,
                            description = c.description,
                            fetchedAt = clock()
                        )
                    }
                    .onFailure { e ->
                        log.info("Content extraction failed for {}: {}", record.url, e.message)
                        // Запам'ятовуємо спробу, щоб не завантажувати сторінку щоразу
                        store.updateContent(id, null, emptyList(), null, null, null, clock())
                    }
            }
        }
        articleLocks.remove(id)
    }

    /** Збагачення стрічки: перші статті — синхронно (з лімітом часу), решта — у фоні. */
    private suspend fun enrichFeed(records: List<ArticleRecord>) {
        if (extractor == null) return
        val pending = records.filter { it.contentFetchedAt == null && (it.imageUrl == null || it.provider == "google") }
        val now = pending.take(syncEnrichCount)
        val later = pending.drop(syncEnrichCount).take(backgroundEnrichCount)
        val jobs = now.map { r -> scope.async { enrich(r.id) } }
        withTimeoutOrNull(syncEnrichBudgetMs) { jobs.awaitAll() }
        if (later.isNotEmpty()) scope.launch {
            coroutineScope { later.forEach { r -> launch { enrich(r.id) } } }
        }
    }

    /** @return true, якщо хоча б одне джерело повернуло новини. */
    private suspend fun refresh(request: FeedRequest): Boolean {
        val jobs: List<Pair<NewsProvider, Deferred<List<RawArticle>>>> = providers.map { p ->
            p to scope.async { safeFetch(p, request) }
        }
        val collected = mutableListOf<ArticleRecord>()
        for ((provider, job) in jobs) {
            val result = withTimeoutOrNull(provider.responseBudgetMs) { job.await() }
            if (result != null) {
                collected += result.map { it.toRecord(request) }
            } else {
                // Повільне джерело: не тримаємо клієнта, домерджимо результат у фоні
                scope.launch {
                    val late = job.await()
                    if (late.isNotEmpty()) mergeLate(request, late.map { it.toRecord(request) })
                }
            }
        }
        val merged = merge(collected)
        if (merged.isEmpty()) return false
        store.replaceFeed(request.key, merged, clock())
        enrichFeed(store.feed(request.key))
        scope.launch { runCatching { store.cleanup(clock() - 14 * 24 * 60 * 60_000L) } }
        return true
    }

    private suspend fun mergeLate(request: FeedRequest, late: List<ArticleRecord>) {
        val lock = feedLocks.getOrPut(request.key) { Mutex() }
        lock.withLock {
            val current = store.feed(request.key)
            val merged = merge(current + late)
            store.replaceFeed(request.key, merged, store.feedFetchedAt(request.key) ?: clock())
        }
        val updated = store.feed(request.key)
        scope.launch { enrichFeed(updated) }
    }

    private suspend fun safeFetch(provider: NewsProvider, request: FeedRequest): List<RawArticle> =
        try {
            withTimeout(40_000) { provider.fetch(request) }
        } catch (e: Exception) {
            log.warn("Provider {} failed for {}: {}", provider.name, request.key, e.message)
            emptyList()
        }

    /** Об'єднання: свіжі (≤ 7 днів), без дублікатів, у дублікатах перевага — з фото й прямим посиланням. */
    internal fun merge(articles: List<ArticleRecord>, limit: Int = 50): List<ArticleRecord> {
        val minDate = clock() - maxAgeMs
        return articles
            .filter { it.publishedAt >= minDate && it.title.isNotBlank() }
            .groupBy { dedupeKey(it.title) }
            .values
            .map { group -> group.minWith(compareBy<ArticleRecord>({ it.imageUrl == null }, { providerRank(it.provider) })) }
            .distinctBy { it.id }
            .sortedByDescending { it.publishedAt }
            .take(limit)
    }

    private fun providerRank(provider: String) = when (provider) {
        "bbc" -> 0
        "gdelt" -> 1
        else -> 2
    }

    private fun RawArticle.toRecord(request: FeedRequest) = ArticleRecord(
        id = articleId(url),
        url = url,
        title = title,
        description = description,
        source = source,
        author = author,
        imageUrl = imageUrl,
        publishedAt = publishedAt,
        language = language,
        category = request.category,
        country = (request as? FeedRequest.CountryFeed)?.country,
        provider = provider,
        contentParagraphs = null,
        contentFetchedAt = null
    )

    override fun close() = scope.cancel()

    companion object {
        /** Стабільний ідентифікатор статті — перші 16 символів SHA-1 від URL. */
        fun articleId(url: String): String {
            val digest = MessageDigest.getInstance("SHA-1").digest(url.toByteArray())
            return digest.joinToString("") { "%02x".format(it) }.take(16)
        }

        fun dedupeKey(title: String): String =
            title.lowercase().filter { it.isLetterOrDigit() }.take(70)
    }
}
