package com.example.thegazette.server.db

import com.example.thegazette.server.model.CommentDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Коментарі читачів до статей. */
class CommentStore(private val db: GazetteDatabase) {

    enum class DeleteResult { DELETED, NOT_FOUND, FORBIDDEN }

    suspend fun list(articleId: String): List<CommentDto> = withContext(Dispatchers.IO) {
        db.read { c ->
            c.prepareStatement("SELECT * FROM comments WHERE article_id = ? ORDER BY created_at DESC, id DESC").use { ps ->
                ps.setString(1, articleId)
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) add(
                            CommentDto(
                                id = rs.getLong("id"),
                                articleId = rs.getString("article_id"),
                                userId = rs.getString("user_id"),
                                userName = rs.getString("user_name"),
                                text = rs.getString("text"),
                                createdAt = rs.getLong("created_at")
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun add(articleId: String, userId: String, userName: String, text: String, createdAt: Long): CommentDto =
        withContext(Dispatchers.IO) {
            db.transaction { c ->
                c.prepareStatement(
                    "INSERT INTO comments(article_id, user_id, user_name, text, created_at) VALUES (?, ?, ?, ?, ?)"
                ).use { ps ->
                    ps.setString(1, articleId)
                    ps.setString(2, userId)
                    ps.setString(3, userName)
                    ps.setString(4, text)
                    ps.setLong(5, createdAt)
                    ps.executeUpdate()
                }
                val id = c.createStatement().use { st ->
                    st.executeQuery("SELECT last_insert_rowid()").use { rs -> rs.next(); rs.getLong(1) }
                }
                CommentDto(id, articleId, userId, userName, text, createdAt)
            }
        }

    /** Видалити коментар може лише його автор. */
    suspend fun delete(commentId: Long, userId: String): DeleteResult = withContext(Dispatchers.IO) {
        db.transaction { c ->
            val owner = c.prepareStatement("SELECT user_id FROM comments WHERE id = ?").use { ps ->
                ps.setLong(1, commentId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
            }
            when {
                owner == null -> DeleteResult.NOT_FOUND
                owner != userId -> DeleteResult.FORBIDDEN
                else -> {
                    c.prepareStatement("DELETE FROM comments WHERE id = ?").use { ps -> ps.setLong(1, commentId); ps.executeUpdate() }
                    DeleteResult.DELETED
                }
            }
        }
    }
}
