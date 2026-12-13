package com.example.thegazette.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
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
import com.example.thegazette.ui.components.PreviewData
import com.example.thegazette.ui.components.StatusText
import com.example.thegazette.ui.util.DateFormats
import com.example.thegazette.ui.util.LocalAppLanguage
import com.example.thegazette.ui.viewmodel.AppViewModelProvider
import com.example.thegazette.ui.viewmodel.ArchivesViewModel

data class SavedArticleItem(
    val id: String,
    val title: String,
    val date: String,
    val categoryId: String,
    val category: String,
    @DrawableRes val categoryIconRes: Int
)

/** Ідентифікатор фільтра «Усі теми». */
private const val ALL_TOPICS = "__all__"

@Composable
fun ArchivesScreen(
    onArticleClick: (String) -> Unit = {},
    viewModel: ArchivesViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    ArchivesContent(
        savedArticles = saved,
        onArticleClick = onArticleClick,
        onRemoveBookmark = viewModel::remove
    )
}

@Composable
fun ArchivesContent(
    savedArticles: List<Article>,
    onArticleClick: (String) -> Unit = {},
    onRemoveBookmark: (String) -> Unit = {}
) {
    val language = LocalAppLanguage.current
    val items = savedArticles.map { article ->
        val category = NewsCategory.fromId(article.category)
        SavedArticleItem(
            id = article.id,
            title = article.title,
            date = DateFormats.shortDate(article.publishedAt, language),
            categoryId = category.id,
            category = stringResource(category.titleRes),
            categoryIconRes = category.iconRes
        )
    }

    val dynamicCategories = remember(items) {
        listOf(ALL_TOPICS) + items.map { it.categoryId }.distinct()
    }
    var chosenCategory by rememberSaveable { mutableStateOf(ALL_TOPICS) }
    // Якщо останню статтю теми прибрали — повертаємося до «Усі теми»
    val selectedCategory = if (chosenCategory in dynamicCategories) chosenCategory else ALL_TOPICS

    val filteredArticles = if (selectedCategory == ALL_TOPICS) items else items.filter { it.categoryId == selectedCategory }

    Scaffold(
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.archives),
                    fontSize = 24.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Рядок фільтрів (категорії)
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(dynamicCategories) { categoryId ->
                    val isSelected = categoryId == selectedCategory
                    val label = if (categoryId == ALL_TOPICS) stringResource(R.string.all_topics)
                    else stringResource(NewsCategory.fromId(categoryId).titleRes)
                    FilterChip(
                        selected = isSelected,
                        onClick = { chosenCategory = categoryId },
                        label = {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                            )
                        },
                        shape = RoundedCornerShape(20.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF9E7B4F),
                            selectedLabelColor = Color(0xFFF6F2E9),
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.tertiary // Зелений колір неактивного тексту фільтра
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = if (isSelected) Color(0xFF9E7B4F) else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f),
                            borderWidth = 1.dp
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (items.isEmpty()) {
                StatusText(
                    text = stringResource(R.string.no_saved),
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 48.dp)
                )
            }

            // Сітка збережених карток (2 колонки)
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredArticles, key = { it.id }) { article ->
                    SavedArticleCard(
                        article = article,
                        onCardClick = { onArticleClick(article.id) },
                        onBookmarkClick = { onRemoveBookmark(article.id) }
                    )
                }
            }
        }
    }
}

@Composable
fun SavedArticleCard(
    article: SavedArticleItem,
    onCardClick: () -> Unit,
    onBookmarkClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable { onCardClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(id = article.categoryIconRes),
                    contentDescription = article.category,
                    tint = MaterialTheme.colorScheme.tertiary, // Автоматично обирає зелений для світлої або темної теми
                    modifier = Modifier.size(20.dp)
                )

                IconButton(
                    onClick = onBookmarkClick,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_saved_light_brown),
                        contentDescription = stringResource(R.string.remove_bookmark),
                        tint = Color(0xFF9E7B4F),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = article.title,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                DottedDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = article.date,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                )
            }
        }
    }
}

@Composable
fun DottedDivider(
    modifier: Modifier = Modifier,
    color: Color
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .drawBehind {
                drawLine(
                    color = color,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )
            }
    )
}

@androidx.compose.ui.tooling.preview.Preview(name = "Light Mode", showBackground = true)
@androidx.compose.ui.tooling.preview.Preview(name = "Dark Mode", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ArchivesScreenPreview() {
    com.example.thegazette.ui.theme.TheGazetteTheme {
        ArchivesContent(savedArticles = PreviewData.articles)
    }
}
