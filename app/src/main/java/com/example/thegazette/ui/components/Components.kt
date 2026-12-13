package com.example.thegazette.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.thegazette.BuildConfig
import com.example.thegazette.R
import com.example.thegazette.data.model.Article
import com.example.thegazette.ui.util.LocalAppLanguage
import com.example.thegazette.ui.util.ProvideAppLanguage

/**
 * Ілюстрація статті з мережі. Якщо фото немає або воно не завантажилось —
 * показується ілюстрація за замовчуванням (газета й глобус у палітрі застосунку).
 */
@Composable
fun ArticleImage(
    imageUrl: String?,
    source: String,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        Image(
            painter = painterResource(id = R.drawable.img_article_default),
            contentDescription = source,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(imageUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

/** Стани порожньої стрічки: завантаження / помилка / немає новин. */
@Composable
fun FeedStatus(
    isLoading: Boolean,
    hasError: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    emptyText: String = stringResource(R.string.no_news)
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when {
            isLoading -> {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                StatusText(stringResource(R.string.loading_dispatches))
            }
            hasError -> {
                StatusText(stringResource(R.string.error_loading))
                Spacer(modifier = Modifier.height(6.dp))
                StatusText(BuildConfig.SERVER_URL)
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onRetry) {
                    Text(stringResource(R.string.retry), fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
            else -> StatusText(emptyText)
        }
    }
}

@Composable
fun StatusText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
        modifier = modifier
    )
}

/** Рядок «джерело · час» під заголовком. */
@Composable
fun ArticleMeta(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
        modifier = modifier
    )
}

/** Верхня панель вкладених екранів: «← Back» і заголовок (у стилі екрана статті). */
@Composable
fun BackTopBar(
    title: String,
    onBackClick: () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        BackButton(onBackClick)
        Text(
            text = title,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp)
        )
        trailing()
    }
}

@Composable
fun BackButton(onBackClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .clickable { onBackClick() }
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_arrow_back),
            contentDescription = stringResource(R.string.back),
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.back),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

/**
 * Діалог у стилі застосунку (кремова картка з заокругленням 20dp).
 * Діалог відкривається в окремому вікні, яке бере мову з системи,
 * тому мову застосунку передаємо всередину явно.
 */
@Composable
fun GazetteDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    dismissText: String = stringResource(R.string.close),
    content: @Composable () -> Unit
) {
    val language = LocalAppLanguage.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onBackground,
        textContentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(20.dp),
        title = { Text(title, fontSize = 18.sp) },
        text = { ProvideAppLanguage(language) { content() } },
        confirmButton = {
            if (confirmText != null && onConfirm != null) {
                TextButton(onClick = onConfirm) {
                    Text(confirmText, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(dismissText, fontSize = 13.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
            }
        }
    )
}

/** Тестові дані для @Preview. */
object PreviewData {
    val articles = listOf(
        Article(
            id = "1",
            title = "Nasa heads to Scottish Highlands in its search for life on Mars",
            description = "Nasa scientists are studying rocks in the Scottish Highlands to help them understand if there was once life on Mars.",
            author = "Lora Palmer",
            source = "BBC News",
            url = "https://example.com/1",
            imageUrl = null,
            publishedAt = System.currentTimeMillis() - 2 * 60 * 60_000,
            category = "science",
            country = null,
            paragraphs = listOf(
                "Nasa scientists are studying rocks in the Scottish Highlands to help them understand if there was once life on Mars.",
                "The US space agency announced last year that its Perseverance rover had found potential biosignatures."
            )
        ),
        Article(
            id = "2",
            title = "Hamilton Revives the 1920s with the American Classic Cushion",
            description = "",
            author = null,
            source = "Watch Journal",
            url = "https://example.com/2",
            imageUrl = null,
            publishedAt = System.currentTimeMillis() - 5 * 60 * 60_000,
            category = "culture",
            country = null
        ),
        Article(
            id = "3",
            title = "Australian university coatings boost sensitivity for gravitational wave hunts",
            description = "",
            author = null,
            source = "Science Daily",
            url = "https://example.com/3",
            imageUrl = null,
            publishedAt = System.currentTimeMillis() - 26 * 60 * 60_000,
            category = "innovations",
            country = null
        )
    )
}
