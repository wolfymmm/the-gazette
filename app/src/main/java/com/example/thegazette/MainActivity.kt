package com.example.thegazette

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.thegazette.data.model.ThemeMode
import com.example.thegazette.data.settings.AppSettings
import com.example.thegazette.ui.screens.AccountScreen
import com.example.thegazette.ui.screens.ArchivesScreen
import com.example.thegazette.ui.screens.ArticleDetailsScreen
import com.example.thegazette.ui.screens.CountryNewsScreen
import com.example.thegazette.ui.screens.FrontPageScreen
import com.example.thegazette.ui.screens.SearchScreen
import com.example.thegazette.ui.screens.TopBarMenuItem
import com.example.thegazette.ui.screens.WorldMapScreen
import com.example.thegazette.ui.theme.TheGazetteTheme
import com.example.thegazette.ui.util.ProvideAppLanguage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

enum class BottomNavItem(@StringRes val titleRes: Int, val iconRes: Int) {
    FRONT(R.string.nav_front, R.drawable.ic_front),
    WORLD(R.string.nav_world, R.drawable.ic_world),
    SAVED(R.string.nav_saved, R.drawable.ic_saved),
    ACCOUNT(R.string.nav_account, R.drawable.ic_account)
}

/** Екрани, що відкриваються поверх нижнього меню (простий стек навігації). */
sealed interface Overlay {
    val key: String

    data class ArticleDetails(val articleId: String) : Overlay {
        override val key get() = "article-$articleId"
    }

    data class CountryNews(val countryCode: String) : Overlay {
        override val key get() = "country-$countryCode"
    }

    data object Search : Overlay {
        override val key get() = "search"
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val settingsRepository = appContainer.settings
        // Читаємо збережені тему й мову до першого кадру, щоб не було «мигання»
        val initialSettings = runBlocking { settingsRepository.settings.first() }

        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = initialSettings)
            GazetteRoot(settings) {
                MainRootScreen()
            }
        }
    }
}

@Composable
fun GazetteRoot(settings: AppSettings, content: @Composable () -> Unit) {
    val darkTheme = when (settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    ProvideAppLanguage(settings.language) {
        TheGazetteTheme(darkTheme = darkTheme, content = content)
    }
}

@Composable
fun MainRootScreen() {
    val navItems = remember { BottomNavItem.entries.toTypedArray() }
    var currentItem by rememberSaveable { mutableStateOf(BottomNavItem.FRONT) }

    // Стек екранів поверх вкладок (порожній = відображаються вкладки)
    val backStack = remember { mutableStateListOf<Overlay>() }
    val stateHolder = rememberSaveableStateHolder()

    fun open(overlay: Overlay) {
        backStack.add(overlay)
    }

    fun close() {
        if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex)
    }

    // Обробка системного жесту/кнопки "Назад" на пристрої
    BackHandler(enabled = backStack.isNotEmpty()) { close() }

    val openArticle: (String) -> Unit = { id -> open(Overlay.ArticleDetails(id)) }
    val commonMenu = listOf(
        TopBarMenuItem(stringResource(R.string.search)) { open(Overlay.Search) },
        TopBarMenuItem(stringResource(R.string.archives)) { currentItem = BottomNavItem.SAVED },
        TopBarMenuItem(stringResource(R.string.profile)) { currentItem = BottomNavItem.ACCOUNT }
    )

    val top = backStack.lastOrNull()
    if (top != null) {
        stateHolder.SaveableStateProvider(top.key) {
            when (top) {
                is Overlay.ArticleDetails -> ArticleDetailsScreen(
                    articleId = top.articleId,
                    onBackClick = ::close
                )
                is Overlay.CountryNews -> CountryNewsScreen(
                    countryCode = top.countryCode,
                    onBackClick = ::close,
                    onArticleClick = openArticle
                )
                Overlay.Search -> SearchScreen(
                    onBackClick = ::close,
                    onArticleClick = openArticle
                )
            }
        }
    } else {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(
                    modifier = Modifier
                        .navigationBarsPadding() // 1. Безпечна зона системних кнопок Android знизу
                        .fillMaxWidth()
                        .height(56.dp), // 2. Компактна фіксована висота самого меню без роздутих верхів
                    containerColor = MaterialTheme.colorScheme.background,
                    tonalElevation = 0.dp,
                    windowInsets = WindowInsets(0, 0, 0, 0) // 3. Прибираємо дефолтний відступ Material 3 вгору
                ) {
                    navItems.forEach { item ->
                        val isSelected = currentItem == item
                        val title = stringResource(item.titleRes)
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = { currentItem = item },
                            icon = {
                                Icon(
                                    painter = painterResource(id = item.iconRes),
                                    contentDescription = title,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = title,
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    maxLines = 1
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onBackground,
                                selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                indicatorColor = MaterialTheme.colorScheme.surface,
                                unselectedIconColor = MaterialTheme.colorScheme.secondary,
                                unselectedTextColor = MaterialTheme.colorScheme.secondary
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.padding(innerPadding)) {
                stateHolder.SaveableStateProvider("tab-${currentItem.name}") {
                    when (currentItem) {
                        BottomNavItem.FRONT -> FrontPageScreen(
                            onArticleClick = openArticle,
                            onSearchClick = { open(Overlay.Search) },
                            menuItems = commonMenu.drop(1)
                        )
                        BottomNavItem.WORLD -> WorldMapScreen(
                            onArticleClick = openArticle,
                            onOpenCountryNews = { code -> open(Overlay.CountryNews(code)) },
                            menuItems = commonMenu
                        )
                        BottomNavItem.SAVED -> ArchivesScreen(onArticleClick = openArticle)
                        BottomNavItem.ACCOUNT -> AccountScreen()
                    }
                }
            }
        }
    }
}
