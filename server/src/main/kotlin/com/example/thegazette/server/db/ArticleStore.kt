package com.example.thegazette.server.db

import com.example.thegazette.server.model.ArticleRecord
import com.example.thegazette.server.model.Category
import com.example.thegazette.server.model.Lang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.sql.ResultSet

/** Кешовані стрічки та статті: зберігання й отримання з SQLite. */
class ArticleStore(private val db: GazetteDatabase) {

    private val paragraphsSerializer = ListSerializer(String.serializer())

    /** Повністю замінює вміст стрічки [feedKey] новим списком статей. */
    suspend fun replaceFeed(feedKey: String, articles: List<ArticleRecord>, fetchedAt: Long) = withContext(Dispatchers.IO) {
        db.transaction { c ->
            c.prepareStatement(UPSERT_ARTICLE).use { ps ->
                for (a in articles) {
                    ps.setString(1, a.id)
                    ps.setString(2, a.url)
                    ps.setString(3, a.title)
                    ps.setString(4, a.description)
                    ps.setString(5, a.source)
                    ps.setString(6, a.author)
                    ps.setString(7, a.imageUrl)
                    ps.setLong(8, a.publishedAt)
                    ps.setString(9, a.language.code)
                    ps.setString(10, a.category.id)
                    ps.setString(11, a.country)
                    ps.setString(12, a.provider)
                    ps.setLong(13, fetchedAt)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
            c.prepareStatement("DELETE FROM feed_items WHERE feed_key = ?").use { ps ->
                ps.setString(1, feedKey); ps.executeUpdate()
            }
            c.prepareStatement("INSERT OR IGNORE INTO feed_items(feed_key, article_id, position) VALUES (?, ?, ?)").use { ps ->
                articles.forEachIndexed { index, a ->
                    ps.setString(1, feedKey); ps.setString(2, a.id); ps.setInt(3, index); ps.addBatch()
                }
                ps.executeBatch()
            }
            c.prepareStatement(
                "INSERT INTO feeds(feed_key, fetched_at) VALUES (?, ?) ON CONFLICT(feed_key) DO UPDATE SET fetched_at = excluded.fetched_at"
            ).use { ps ->
                ps.setString(1, feedKey); ps.setLong(2, fetchedAt); ps.executeUpdate()
            }
        }
    }

    /** Час останнього оновлення стрічки або null, якщо її ще не завантажували. */
    suspend fun feedFetchedAt(feedKey: String): Long? = withContext(Dispatchers.IO) {
        db.read { c ->
            c.prepareStatement("SELECT fetched_at FROM feeds WHERE feed_key = ?").use { ps ->
                ps.setString(1, feedKey)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else null }
            }
        }
    }

    suspend fun feed(feedKey: String): List<ArticleRecord> = withContext(Dispatchers.IO) {
        db.read { c ->
            c.prepareStatement(
                "SELECT a.* FROM articles a JOIN feed_items f ON f.article_id = a.id WHERE f.feed_key = ? ORDER BY f.position"
            ).use { ps ->
                ps.setString(1, feedKey)
                ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.toRecord()) } }
            }
        }
    }

    suspend fun get(id: String): ArticleRecord? = withContext(Dispatchers.IO) {
        db.read { c ->
            c.prepareStatement("SELECT * FROM articles WHERE id = ?").use { ps ->
                ps.setString(1, id)
                ps.executeQuery().use { rs -> if (rs.next()) rs.toRecord() else null }
            }
        }
    }

    /** Зберігає витягнутий текст статті та доповнює відсутні поля. */
    suspend fun updateContent(
        id: String,
        resolvedUrl: String?,
        paragraphs: List<String>,
        imageUrl: String?,
        author: String?,
        description: String?,
        fetchedAt: Long
    ) = withContext(Dispatchers.IO) {
        db.transaction { c ->
            c.prepareStatement(
                """
                UPDATE articles SET
                    url = COALESCE(?, url),
                    content = ?,
                    content_fetched_at = ?,
                    image_url = COALESCE(image_url, ?),
                    author = COALESCE(author, ?),
                    description = CASE WHEN description = '' AND ? IS NOT NULL THEN ? ELSE description END
                WHERE id = ?
                """.trimIndent()
            ).use { ps ->
                ps.setString(1, resolvedUrl)
                ps.setString(2, Json.encodeToString(paragraphsSerializer, paragraphs))
                ps.setLong(3, fetchedAt)
                ps.setString(4, imageUrl)
                ps.setString(5, author)
                ps.setString(6, description)
                ps.setString(7, description)
                ps.setString(8, id)
                ps.executeUpdate()
            }
        }
    }

    suspend fun count(): Long = withContext(Dispatchers.IO) {
        db.read { c -> c.createStatement().use { st -> st.executeQuery("SELECT COUNT(*) FROM articles").use { rs -> rs.next(); rs.getLong(1) } } }
    }

    /** Видаляє старі статті, які не входять у жодну стрічку і не мають коментарів. */
    suspend fun cleanup(olderThan: Long): Int = withContext(Dispatchers.IO) {
        db.transaction { c ->
            c.prepareStatement(
                """
                DELETE FROM articles
                WHERE created_at < ?
                  AND id NOT IN (SELECT article_id FROM feed_items)
                  AND id NOT IN (SELECT article_id FROM comments)
                """.trimIndent()
            ).use { ps -> ps.setLong(1, olderThan); ps.executeUpdate() }
        }
    }

    private fun ResultSet.toRecord(): ArticleRecord {
        val content = getString("content")
        val fetched = getLong("content_fetched_at").takeIf { !wasNull() }
        return ArticleRecord(
            id = getString("id"),
            url = getString("url"),
            title = getString("title"),
            description = getString("description"),
            source = getString("source"),
            author = getString("author"),
            imageUrl = getString("image_url"),
            publishedAt = getLong("published_at"),
            language = Lang.parse(getString("language")),
            category = Category.parse(getString("category")) ?: Category.FRONT,
            country = getString("country"),
            provider = getString("provider"),
            contentParagraphs = content?.let { runCatching { Json.decodeFromString(paragraphsSerializer, it) }.getOrNull() },
            contentFetchedAt = fetched
        )
    }

    private companion object {
        // Нова стаття додається; для наявної оновлюються лише змінні поля,
        // а витягнутий текст і рубрика першої появи зберігаються.
        const val UPSERT_ARTICLE = """
            INSERT INTO articles(id, url, title, description, source, author, image_url, published_at,
                                 language, category, country, provider, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(id) DO UPDATE SET
                title = excluded.title,
                description = CASE WHEN excluded.description <> '' THEN excluded.description ELSE articles.description END,
                image_url = COALESCE(excluded.image_url, articles.image_url),
                author = COALESCE(excluded.author, articles.author),
                published_at = excluded.published_at
        """
    }
}
