package com.example.thegazette.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Коментар до статті (кеш коментарів із сервера). */
@Entity(tableName = "comments", indices = [Index("articleId")])
data class CommentEntity(
    @PrimaryKey
    val id: Long,
    val articleId: String,
    val userId: String,
    val userName: String,
    val text: String,
    val timestamp: Long
)
