package com.example.thegazette.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.thegazette.R
import com.example.thegazette.data.model.Article
import com.example.thegazette.data.model.NewsCategory
import com.example.thegazette.ui.components.ArticleImage
import com.example.thegazette.ui.components.ArticleMeta
import com.example.thegazette.ui.components.FeedStatus
import com.example.thegazette.ui.components.PreviewData
import com.example.thegazette.ui.components.StatusText
import com.example.thegazette.ui.util.DateFormats
import com.example.thegazette.ui.util.LocalAppLanguage
import com.example.thegazette.ui.viewmodel.AppViewModelProvider
import com.example.thegazette.ui.viewmodel.FeedUiState
import com.example.thegazette.ui.viewmodel.FrontPageViewModel

/** Пункт меню верхньої панелі. */
data class TopBarMenuItem(val title: String, val onClick: () -> Unit)

@Composable
fun FrontPageScreen(
    onArticleClick: (String) -> Unit = {},
    onSearchClick: () -> Unit = {},
    menuItems: List<TopBarMenuItem> = emptyList(),
    viewModel: FrontPageViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val category by viewModel.category.collectAsStateWithLifecycle()

    FrontPageContent(
        state = state,
        selectedCategory = category,
        onCategorySelected = viewModel::selectCategory,
        onRefresh = viewModel::refresh,
        onArticleClick = onArticleClick,
        onSearchClick = onSearchClick,
        menuItems = listOf(TopBarMenuItem(stringResource(R.string.refresh), viewModel::refresh)) + menuItems
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrontPageContent(
    state: FeedUiState,
    selectedCategory: NewsCategory,
    onCategorySelected: (NewsCategory) -> Unit,
    onRefresh: () -> Unit,
    onArticleClick: (String) -> Unit,
    onSearchClick: () -> Unit,
    menuItems: List<TopBarMenuItem> = emptyList()
) {
    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            GazetteTopAppBar(
                title = stringResource(R.string.app_name),
                onMenuClick = {},
                onSearchClick = onSearchClick,
                menuItems = menuItems
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing && state.articles.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize()
            ) {
                // 1. Горизонтальні таби категорій
                item {
                    CategoryTabs(
                        categories = NewsCategory.entries,
                        selectedCategory = selectedCategory,
                        onCategorySelected = onCategorySelected
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                if (state.hasError && state.articles.isNotEmpty()) {
                    item {
                        StatusText(
                            text = stringResource(R.string.error_stale),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                        )
                    }
                }

                if (state.articles.isEmpty()) {
                    item {
                        FeedStatus(isLoading = state.isRefreshing, hasError = state.hasError, onRetry = onRefresh)
                    }
                } else {
                    feedArticles(state.articles, onArticleClick)
                }
            }
        }
    }
}

/**
 * Стрічка у стилі газети: головна картка з фото, роздільник,
 * далі статті парами у дві колонки.
 */
fun LazyListScope.feedArticles(articles: List<Article>, onArticleClick: (String) -> Unit) {
    val featured = articles.firstOrNull { it.imageUrl != null } ?: articles.first()
    val rest = articles.filter { it.id != featured.id }

    // 2. Головна картка статті (Featured News)
    item(key = "featured-${featured.id}") {
        FeaturedArticleCard(
            article = featured,
            onClick = { onArticleClick(featured.id) }
        )
        Spacer(modifier = Modifier.height(20.dp))
    }

    // 3. Розділювач
    item(key = "divider") {
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            thickness = 0.8.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        )
        Spacer(modifier = Modifier.height(16.dp))
    }

    // 4. Дві колонки новин у рядку
    items(rest.chunked(2), key = { row -> "row-" + row.joinToString("-") { it.id } }) { row ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            row.forEach { article ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    SubArticleCard(
                        article = article,
                        onClick = { onArticleClick(article.id) }
                    )
                }
            }
            if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
fun GazetteTopAppBar(
    title: String,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    menuItems: List<TopBarMenuItem> = emptyList()
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box {
            IconButton(onClick = { if (menuItems.isEmpty()) onMenuClick() else menuOpen = true }) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_menu),
                    contentDescription = stringResource(R.string.menu),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(24.dp)
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                modifier = Modifier.background(MaterialTheme.colorScheme.surface)
            ) {
                menuItems.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(item.title, fontSize = 13.sp, color = MaterialTheme.colorScheme.onBackground) },
                        onClick = {
                            menuOpen = false
                            item.onClick()
                        }
                    )
                }
            }
        }

        Text(
            text = title,
            fontSize = 24.sp,
            color = MaterialTheme.colorScheme.onBackground
        )

        IconButton(onClick = onSearchClick) {
            Icon(
                painter = painterResource(id = R.drawable.ic_search),
                contentDescription = stringResource(R.string.search),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun CategoryTabs(
    categories: List<NewsCategory>,
    selectedCategory: NewsCategory,
    onCategorySelected: (NewsCategory) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        items(categories) { category ->
            val isSelected = category == selectedCategory
            Column(
                modifier = Modifier
                    .clickable { onCategorySelected(category) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(category.titleRes),
                    fontSize = 12.sp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .height(1.5.dp)
                        .width(if (isSelected) 36.dp else 0.dp)
                        .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                )
            }
        }
    }
}

@Composable
fun FeaturedArticleCard(
    article: Article,
    onClick: () -> Unit
) {
    val language = LocalAppLanguage.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        ArticleImage(
            imageUrl = article.imageUrl,
            source = article.source,
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(14.dp))
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = article.title,
            fontSize = 18.sp,
            lineHeight = 23.sp,
            color = MaterialTheme.colorScheme.onBackground
        )

        if (article.description.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = article.description,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        ArticleMeta("${article.source} · ${DateFormats.relative(article.publishedAt, language)}")
    }
}

@Composable
fun SubArticleCard(
    article: Article,
    onClick: () -> Unit
) {
    val language = LocalAppLanguage.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { onClick() }
            .padding(10.dp)
    ) {
        ArticleImage(
            imageUrl = article.imageUrl,
            source = article.source,
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(12.dp))
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = article.title,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )

        Spacer(modifier = Modifier.height(6.dp))
        ArticleMeta(DateFormats.relative(article.publishedAt, language))
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Light Mode", showBackground = true)
@androidx.compose.ui.tooling.preview.Preview(name = "Dark Mode", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FrontPageScreenPreview() {
    com.example.thegazette.ui.theme.TheGazetteTheme {
        FrontPageContent(
            state = FeedUiState(articles = PreviewData.articles),
            selectedCategory = NewsCategory.FRONT,
            onCategorySelected = {},
            onRefresh = {},
            onArticleClick = {},
            onSearchClick = {}
        )
    }
}
