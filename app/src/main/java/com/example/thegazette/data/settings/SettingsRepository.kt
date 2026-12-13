package com.example.thegazette.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.thegazette.data.model.AppLanguage
import com.example.thegazette.data.model.ThemeMode
import com.example.thegazette.data.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Налаштування користувача. */
data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.EN,
    val profile: UserProfile = UserProfile(id = "", name = DEFAULT_NAME, email = DEFAULT_EMAIL),
    val notificationsEnabled: Boolean = false,
    val lastNotifiedArticleId: String? = null
) {
    companion object {
        const val DEFAULT_NAME = "Ronald Richards"
        const val DEFAULT_EMAIL = "ronald_richards@gmail.com"
    }
}

/** Зберігання налаштувань у Jetpack DataStore. */
class SettingsRepository(context: Context) {

    private val dataStore = context.applicationContext.settingsDataStore

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val LANGUAGE = stringPreferencesKey("language")
        val USER_ID = stringPreferencesKey("user_id")
        val USER_NAME = stringPreferencesKey("user_name")
        val USER_EMAIL = stringPreferencesKey("user_email")
        val NOTIFICATIONS = booleanPreferencesKey("notifications")
        val LAST_NOTIFIED = stringPreferencesKey("last_notified_article")
    }

    val settings: Flow<AppSettings> = dataStore.data.map { p ->
        AppSettings(
            theme = p[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            language = AppLanguage.fromCode(p[Keys.LANGUAGE]),
            profile = UserProfile(
                id = p[Keys.USER_ID].orEmpty(),
                name = p[Keys.USER_NAME] ?: AppSettings.DEFAULT_NAME,
                email = p[Keys.USER_EMAIL] ?: AppSettings.DEFAULT_EMAIL
            ),
            notificationsEnabled = p[Keys.NOTIFICATIONS] ?: false,
            lastNotifiedArticleId = p[Keys.LAST_NOTIFIED]
        )
    }

    val language: Flow<AppLanguage> = settings.map { it.language }.distinctUntilChanged()

    /** Створює анонімний ідентифікатор користувача (для авторства коментарів). */
    suspend fun ensureUserId() {
        dataStore.edit { p -> if (p[Keys.USER_ID].isNullOrEmpty()) p[Keys.USER_ID] = UUID.randomUUID().toString() }
    }

    suspend fun setTheme(theme: ThemeMode) {
        dataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun updateProfile(name: String, email: String) {
        dataStore.edit {
            it[Keys.USER_NAME] = name.trim()
            it[Keys.USER_EMAIL] = email.trim()
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIFICATIONS] = enabled }
    }

    suspend fun setLastNotifiedArticle(id: String) {
        dataStore.edit { it[Keys.LAST_NOTIFIED] = id }
    }
}
