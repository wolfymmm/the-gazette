package com.example.thegazette.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
abstract class NewsDao {

    @Query(
        """
        SELECT a.* FROM articles a
        INNER JOIN feed_items f ON a.id = f.articleId
        WHERE f.feedKey = :feedKey
        ORDER BY f.position
        """
    )
    abstract fun observeFeed(feedKey: String): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM feeds WHERE feedKey = :feedKey")
    abstract suspend fun feedInfo(feedKey: String): FeedEntity?

    @Query("SELECT * FROM feeds WHERE feedKey = :feedKey")
    abstract fun observeFeedInfo(feedKey: String): Flow<FeedEntity?>

    @Upsert
    abstract suspend fun upsertArticles(articles: List<ArticleEntity>)

    @Query("DELETE FROM feed_items WHERE feedKey = :feedKey")
    abstract suspend fun clearFeedItems(feedKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertFeedItems(items: List<FeedItemEntity>)

    @Upsert
    abstract suspend fun upsertFeed(feed: FeedEntity)

    /** Атомарно замінює вміст стрічки. */
    @Transaction
    open suspend fun replaceFeed(feed: FeedEntity, articles: List<ArticleEntity>) {
        upsertArticles(articles)
        clearFeedItems(feed.feedKey)
        insertFeedItems(articles.mapIndexed { index, a -> FeedItemEntity(feed.feedKey, a.id, index) })
        upsertFeed(feed)
    }

    @Query("SELECT * FROM articles WHERE id = :id")
    abstract fun observeArticle(id: String): Flow<ArticleEntity?>

    @Query("SELECT * FROM article_content WHERE articleId = :id")
    abstract fun observeContent(id: String): Flow<ArticleContentEntity?>

    @Upsert
    abstract suspend fun upsertContent(content: ArticleContentEntity)

    @Query("DELETE FROM feed_items")
    abstract suspend fun deleteAllFeedItems()

    @Query("DELETE FROM feeds")
    abstract suspend fun deleteAllFeeds()

    @Query("DELETE FROM article_content")
    abstract suspend fun deleteAllContent()

    @Query("DELETE FROM articles")
    abstract suspend fun deleteAllArticles()

    /** Очищення кешу новин (збережені статті не зачіпаються). */
    @Transaction
    open suspend fun clearCache() {
        deleteAllFeedItems()
        deleteAllFeeds()
        deleteAllContent()
        deleteAllArticles()
    }
}

@Dao
abstract class SavedArticleDao {

    @Query("SELECT * FROM saved_articles ORDER BY savedAt DESC")
    abstract fun observeAll(): Flow<List<SavedArticleEntity>>

    @Query("SELECT * FROM saved_articles WHERE id = :id")
    abstract fun observe(id: String): Flow<SavedArticleEntity?>

    @Query("SELECT * FROM saved_articles WHERE id = :id")
    abstract suspend fun get(id: String): SavedArticleEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM saved_articles WHERE id = :id)")
    abstract fun observeIsSaved(id: String): Flow<Boolean>

    @Upsert
    abstract suspend fun upsert(article: SavedArticleEntity)

    @Query("DELETE FROM saved_articles WHERE id = :id")
    abstract suspend fun delete(id: String)
}
