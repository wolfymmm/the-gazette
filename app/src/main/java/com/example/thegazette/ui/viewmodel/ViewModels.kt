@file:OptIn(ExperimentalCoroutinesApi::class)

package com.example.thegazette.ui.viewmodel

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.thegazette.GazetteApp
import com.example.thegazette.data.model.AppLanguage
import com.example.thegazette.data.model.Article
import com.example.thegazette.data.model.Comment
import com.example.thegazette.data.model.NewsCategory
import com.example.thegazette.data.model.ThemeMode
import com.example.thegazette.data.repository.NewsRepository
import com.example.thegazette.data.settings.AppSettings
import com.example.thegazette.data.settings.SettingsRepository
import com.example.thegazette.work.NewsNotifications
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Стан будь-якої стрічки новин. */
data class FeedUiState(
    val articles: List<Article> = emptyList(),
    val isRefreshing: Boolean = false,
    val hasError: Boolean = false
)

/** Через скільки повторно запитати стрічку, поки сервер догружає фото. */
private const val FOLLOW_UP_DELAY_MS = 12_000L

private fun CreationExtras.gazetteApp(): GazetteApp = this[APPLICATION_KEY] as GazetteApp

/** Фабрика ViewModel-ів із залежностями з AppContainer. */
object AppViewModelProvider {
    val Factory: ViewModelProvider.Factory = viewModelFactory {
        initializer { gazetteApp().container.let { FrontPageViewModel(it.news, it.settings) } }
        initializer { gazetteApp().container.let { WorldViewModel(it.news, it.settings) } }
        initializer { gazetteApp().container.let { SearchViewModel(it.news, it.settings) } }
        initializer { ArchivesViewModel(gazetteApp().container.news) }
        initializer { gazetteApp().let { AccountViewModel(it, it.container.settings, it.container.news) } }
    }

    fun articleFactory(articleId: String): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            gazetteApp().container.let { ArticleViewModel(articleId, it.news, it.settings) }
        }
    }
}

// =====================================================================================
// Головна сторінка: рубрики
// =====================================================================================
class FrontPageViewModel(
    private val news: NewsRepository,
    settings: SettingsRepository
) : ViewModel() {

    private val _category = MutableStateFlow(NewsCategory.FRONT)
    val category: StateFlow<NewsCategory> = _category.asStateFlow()

    private val refreshing = MutableStateFlow(false)
    private val error = MutableStateFlow(false)
    private var language = AppLanguage.EN

    private val articles = combine(_category, settings.language) { c, l -> NewsRepository.categoryKey(c, l) }
        .flatMapLatest { news.observeFeed(it) }

    val uiState: StateFlow<FeedUiState> = combine(articles, refreshing, error) { a, r, e ->
        FeedUiState(a, r, e)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FeedUiState(isRefreshing = true))

    init {
        viewModelScope.launch {
            combine(_category, settings.language) { c, l -> c to l }.collectLatest { (c, l) ->
                language = l
                load(c, l, force = false)
            }
        }
    }

    fun selectCategory(category: NewsCategory) {
        _category.value = category
    }

    fun refresh() {
        viewModelScope.launch { load(_category.value, language, force = true) }
    }

    private suspend fun load(category: NewsCategory, language: AppLanguage, force: Boolean) {
        refreshing.value = true
        error.value = false
        val result = try {
            news.refreshCategory(category, language, force)
        } finally {
            refreshing.value = false
        }
        error.value = result.isFailure
        // Сервер догружає фото й текст у фоні — тихо оновлюємо стрічку ще раз
        if (result.getOrNull() == true) {
            delay(FOLLOW_UP_DELAY_MS)
            news.refreshCategory(category, language, followUp = true)
        }
    }
}

// =====================================================================================
// Карта світу: новини обраної країни
// =====================================================================================
class WorldViewModel(
    private val news: NewsRepository,
    settings: SettingsRepository
) : ViewModel() {

    private val _selectedCountry = MutableStateFlow("FR")
    val selectedCountry: StateFlow<String> = _selectedCountry.asStateFlow()

    private val refreshing = MutableStateFlow(false)
    private val error = MutableStateFlow(false)
    private var language = AppLanguage.EN

    private val articles = combine(_selectedCountry, settings.language) { c, l -> NewsRepository.countryKey(c, l) }
        .flatMapLatest { news.observeFeed(it) }

    val uiState: StateFlow<FeedUiState> = combine(articles, refreshing, error) { a, r, e ->
        FeedUiState(a, r, e)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FeedUiState(isRefreshing = true))

    init {
        viewModelScope.launch {
            combine(_selectedCountry, settings.language) { c, l -> c to l }.collectLatest { (c, l) ->
                language = l
                load(c, l, force = false)
            }
        }
    }

    fun selectCountry(code: String) {
        _selectedCountry.value = code
    }

    fun refresh() {
        viewModelScope.launch { load(_selectedCountry.value, language, force = true) }
    }

    private suspend fun load(country: String, language: AppLanguage, force: Boolean) {
        refreshing.value = true
        error.value = false
        val result = try {
            news.refreshCountry(country, language, force)
        } finally {
            refreshing.value = false
        }
        error.value = result.isFailure
        if (result.getOrNull() == true) {
            delay(FOLLOW_UP_DELAY_MS)
            news.refreshCountry(country, language, followUp = true)
        }
    }
}

// =====================================================================================
// Пошук
// =====================================================================================
class SearchViewModel(
    private val news: NewsRepository,
    private val settings: SettingsRepository
) : ViewModel() {

    val query = MutableStateFlow("")
    private val submittedQuery = MutableStateFlow("")
    private val searching = MutableStateFlow(false)
    private val error = MutableStateFlow(false)

    private val results = combine(submittedQuery, settings.language) { q, l -> q to l }
        .flatMapLatest { (q, l) -> if (q.isBlank()) flowOf(emptyList()) else news.observeFeed(NewsRepository.searchKey(l)) }

    val uiState: StateFlow<FeedUiState> = combine(results, searching, error) { r, s, e ->
        FeedUiState(r, s, e)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FeedUiState())

    val hasSearched: StateFlow<Boolean> = submittedQuery.map { it.isNotBlank() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun submit() {
        val q = query.value.trim()
        if (q.length < 2) return
        viewModelScope.launch {
            searching.value = true
            error.value = false
            try {
                val language = settings.language.first()
                error.value = news.search(q, language).isFailure
                submittedQuery.value = q
            } finally {
                searching.value = false
            }
        }
    }

    fun reset() {
        query.value = ""
        submittedQuery.value = ""
        error.value = false
    }
}

// =====================================================================================
// Стаття
// =====================================================================================
data class ArticleUiState(
    val article: Article? = null,
    val isSaved: Boolean = false,
    val isLoadingContent: Boolean = false,
    val comments: List<Comment> = emptyList(),
    val currentUserId: String = "",
    val isPostingComment: Boolean = false,
    val commentError: Boolean = false
)

class ArticleViewModel(
    private val articleId: String,
    private val news: NewsRepository,
    private val settings: SettingsRepository
) : ViewModel() {

    private val loadingContent = MutableStateFlow(false)
    private val posting = MutableStateFlow(false)
    private val commentError = MutableStateFlow(false)

    private val base = combine(
        news.observeArticle(articleId),
        news.observeIsSaved(articleId),
        news.observeComments(articleId),
        settings.settings
    ) { article, saved, comments, s -> ArticleUiState(article, saved, false, comments, s.profile.id) }

    val uiState: StateFlow<ArticleUiState> = combine(base, loadingContent, posting, commentError) { b, l, p, e ->
        b.copy(isLoadingContent = l, isPostingComment = p, commentError = e)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArticleUiState(isLoadingContent = true))

    init {
        viewModelScope.launch {
            if (!news.observeContentLoaded(articleId).first()) {
                loadingContent.value = true
                try {
                    news.loadArticleContent(articleId, settings.language.first())
                } finally {
                    loadingContent.value = false
                }
            }
        }
        viewModelScope.launch { news.refreshComments(articleId) }
    }

    fun toggleSaved() {
        val state = uiState.value
        val article = state.article ?: return
        viewModelScope.launch { news.setSaved(article, !state.isSaved) }
    }

    fun postComment(text: String, onPosted: () -> Unit) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || posting.value) return
        viewModelScope.launch {
            posting.value = true
            commentError.value = false
            try {
                val profile = settings.settings.first().profile
                val result = news.postComment(articleId, profile.id, profile.name.ifBlank { "Reader" }, trimmed)
                if (result.isSuccess) onPosted() else commentError.value = true
            } finally {
                posting.value = false
            }
        }
    }

    fun deleteComment(comment: Comment) {
        viewModelScope.launch {
            val userId = settings.settings.first().profile.id
            commentError.value = news.deleteComment(comment, userId).isFailure
        }
    }
}

// =====================================================================================
// Архів (збережені статті)
// =====================================================================================
class ArchivesViewModel(private val news: NewsRepository) : ViewModel() {

    val saved: StateFlow<List<Article>> = news.observeSaved()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun remove(id: String) {
        viewModelScope.launch { news.removeSaved(id) }
    }
}

// =====================================================================================
// Профіль і налаштування
// =====================================================================================
class AccountViewModel(
    private val application: Application,
    private val settings: SettingsRepository,
    private val news: NewsRepository
) : ViewModel() {

    val state: StateFlow<AppSettings> = settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    fun setTheme(theme: ThemeMode) = viewModelScope.launch { settings.setTheme(theme) }

    fun setLanguage(language: AppLanguage) = viewModelScope.launch { settings.setLanguage(language) }

    fun updateProfile(name: String, email: String) = viewModelScope.launch { settings.updateProfile(name, email) }

    fun setNotifications(enabled: Boolean) = viewModelScope.launch {
        settings.setNotificationsEnabled(enabled)
        NewsNotifications.schedule(application, enabled)
    }

    fun clearCache(onDone: () -> Unit) = viewModelScope.launch {
        news.clearCache()
        onDone()
    }
}
