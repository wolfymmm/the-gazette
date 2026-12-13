package com.example.thegazette.data.remote

import com.example.thegazette.BuildConfig
import com.example.thegazette.data.model.ArticleDto
import com.example.thegazette.data.model.CommentDto
import com.example.thegazette.data.model.FeedResponseDto
import com.example.thegazette.data.model.NewCommentRequest
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

/** REST API сервера The Gazette (див. server/…/routes/Routes.kt). */
interface GazetteApiService {

    @GET("api/v1/articles")
    suspend fun getArticles(
        @Query("category") category: String,
        @Query("lang") lang: String,
        @Query("refresh") refresh: Boolean = false
    ): FeedResponseDto

    @GET("api/v1/articles/{id}")
    suspend fun getArticleDetails(@Path("id") articleId: String): ArticleDto

    @GET("api/v1/countries/{code}/articles")
    suspend fun getCountryArticles(
        @Path("code") countryCode: String,
        @Query("lang") lang: String,
        @Query("refresh") refresh: Boolean = false
    ): FeedResponseDto

    @GET("api/v1/search")
    suspend fun search(
        @Query("q") query: String,
        @Query("lang") lang: String
    ): FeedResponseDto

    @GET("api/v1/articles/{id}/comments")
    suspend fun getComments(@Path("id") articleId: String): List<CommentDto>

    @POST("api/v1/articles/{id}/comments")
    suspend fun postComment(
        @Path("id") articleId: String,
        @Body body: NewCommentRequest
    ): CommentDto

    @DELETE("api/v1/comments/{commentId}")
    suspend fun deleteComment(
        @Path("commentId") commentId: Long,
        @Query("userId") userId: String
    ): Response<Unit>
}

object NetworkModule {

    fun createApi(baseUrl: String): GazetteApiService {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            // перше завантаження стрічки може тривати, поки сервер опитує джерела
            .readTimeout(45, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()

        return Retrofit.Builder()
            .baseUrl(if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GazetteApiService::class.java)
    }
}
