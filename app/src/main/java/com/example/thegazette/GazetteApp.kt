package com.example.thegazette

import android.app.Application
import android.content.Context
import com.example.thegazette.data.local.AppDatabase
import com.example.thegazette.data.remote.GazetteApiService
import com.example.thegazette.data.remote.NetworkModule
import com.example.thegazette.data.repository.NewsRepository
import com.example.thegazette.data.settings.SettingsRepository
import com.example.thegazette.work.NewsNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Простий контейнер залежностей застосунку. */
class AppContainer(context: Context) {
    val database: AppDatabase = AppDatabase.create(context)
    val api: GazetteApiService = NetworkModule.createApi(BuildConfig.SERVER_URL)
    val settings: SettingsRepository = SettingsRepository(context)
    val news: NewsRepository = NewsRepository(api, database)
}

class GazetteApp : Application() {

    lateinit var container: AppContainer
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NewsNotifications.createChannel(this)
        appScope.launch { container.settings.ensureUserId() }
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as GazetteApp).container
