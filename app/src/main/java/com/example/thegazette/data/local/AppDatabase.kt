package com.example.thegazette.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ArticleEntity::class,
        FeedItemEntity::class,
        FeedEntity::class,
        ArticleContentEntity::class,
        SavedArticleEntity::class,
        CommentEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun newsDao(): NewsDao
    abstract fun savedArticleDao(): SavedArticleDao
    abstract fun commentDao(): CommentDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "gazette.db")
                .fallbackToDestructiveMigration(true)
                .build()
    }
}
