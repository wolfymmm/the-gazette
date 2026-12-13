package com.example.thegazette.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class CommentDao {
    @Query("SELECT * FROM comments WHERE articleId = :articleId ORDER BY timestamp DESC")
    abstract fun getCommentsForArticle(articleId: String): Flow<List<CommentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertComment(comment: CommentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertComments(comments: List<CommentEntity>)

    @Query("DELETE FROM comments WHERE id = :commentId")
    abstract suspend fun deleteComment(commentId: Long)

    @Query("DELETE FROM comments WHERE articleId = :articleId")
    abstract suspend fun deleteForArticle(articleId: String)

    /** Замінює кеш коментарів статті актуальним списком із сервера. */
    @Transaction
    open suspend fun replaceForArticle(articleId: String, comments: List<CommentEntity>) {
        deleteForArticle(articleId)
        insertComments(comments)
    }
}
