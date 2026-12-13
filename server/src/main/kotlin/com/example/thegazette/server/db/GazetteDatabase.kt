package com.example.thegazette.server.db

import java.sql.Connection
import java.sql.DriverManager
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Обгортка над SQLite-з'єднанням.
 * SQLite дозволяє одного «записувача», тому всі звернення серіалізуються блокуванням.
 *
 * @param jdbcUrl напр. "jdbc:sqlite:gazette.db" або "jdbc:sqlite::memory:" для тестів
 */
class GazetteDatabase(jdbcUrl: String) : AutoCloseable {

    private val lock = ReentrantLock()
    private val connection: Connection = DriverManager.getConnection(jdbcUrl)

    init {
        connection.createStatement().use { st ->
            st.execute("PRAGMA foreign_keys = ON")
            if (!jdbcUrl.contains(":memory:")) st.execute("PRAGMA journal_mode = WAL")
            SCHEMA.forEach { st.execute(it) }
        }
    }

    /** Виконує блок у транзакції; при помилці зміни відкочуються. */
    fun <T> transaction(block: (Connection) -> T): T = lock.withLock {
        connection.autoCommit = false
        try {
            val result = block(connection)
            connection.commit()
            result
        } catch (e: Throwable) {
            connection.rollback()
            throw e
        } finally {
            connection.autoCommit = true
        }
    }

    /** Виконує читання (без транзакції). */
    fun <T> read(block: (Connection) -> T): T = lock.withLock { block(connection) }

    override fun close() = lock.withLock { connection.close() }

    companion object {
        val SCHEMA = listOf(
            """
            CREATE TABLE IF NOT EXISTS articles (
                id                 TEXT PRIMARY KEY,
                url                TEXT NOT NULL,
                title              TEXT NOT NULL,
                description        TEXT NOT NULL DEFAULT '',
                source             TEXT NOT NULL DEFAULT '',
                author             TEXT,
                image_url          TEXT,
                published_at       INTEGER NOT NULL,
                language           TEXT NOT NULL,
                category           TEXT NOT NULL,
                country            TEXT,
                provider           TEXT NOT NULL,
                content            TEXT,
                content_fetched_at INTEGER,
                created_at         INTEGER NOT NULL
            )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS idx_articles_published ON articles(published_at)",
            """
            CREATE TABLE IF NOT EXISTS feeds (
                feed_key   TEXT PRIMARY KEY,
                fetched_at INTEGER NOT NULL
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS feed_items (
                feed_key   TEXT NOT NULL,
                article_id TEXT NOT NULL REFERENCES articles(id) ON DELETE CASCADE,
                position   INTEGER NOT NULL,
                PRIMARY KEY (feed_key, article_id)
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS comments (
                id         INTEGER PRIMARY KEY AUTOINCREMENT,
                article_id TEXT NOT NULL,
                user_id    TEXT NOT NULL,
                user_name  TEXT NOT NULL,
                text       TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS idx_comments_article ON comments(article_id)"
        )
    }
}
