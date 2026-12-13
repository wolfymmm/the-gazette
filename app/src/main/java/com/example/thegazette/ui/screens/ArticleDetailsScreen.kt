package com.example.thegazette.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.thegazette.R
import com.example.thegazette.data.model.Comment
import com.example.thegazette.ui.components.BackButton
import com.example.thegazette.ui.components.PreviewData
import com.example.thegazette.ui.components.StatusText
import com.example.thegazette.ui.util.DateFormats
import com.example.thegazette.ui.util.LocalAppLanguage
import com.example.thegazette.ui.viewmodel.AppViewModelProvider
import com.example.thegazette.ui.viewmodel.ArticleUiState
import com.example.thegazette.ui.viewmodel.ArticleViewModel

@Composable
fun ArticleDetailsScreen(
    articleId: String,
    onBackClick: () -> Unit = {}
) {
    val viewModel: ArticleViewModel = viewModel(
        key = "article-$articleId",
        factory = AppViewModelProvider.articleFactory(articleId)
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ArticleDetailsContent(
        state = state,
        onBackClick = onBackClick,
        onToggleSaved = viewModel::toggleSaved,
        onPostComment = viewModel::postComment,
        onDeleteComment = viewModel::deleteComment
    )
}

@Composable
fun ArticleDetailsContent(
    state: ArticleUiState,
    onBackClick: () -> Unit,
    onToggleSaved: () -> Unit,
    onPostComment: (String, () -> Unit) -> Unit,
    onDeleteComment: (Comment) -> Unit
) {
    val context = LocalContext.current
    val language = LocalAppLanguage.current
    val scrollState = rememberScrollState()
    val article = state.article
    val shareTitle = stringResource(R.string.share_dispatch)
    val shareFooter = stringResource(R.string.share_footer)

    Scaffold(
        topBar = {
            ArticleTopBar(
                onBackClick = onBackClick,
                isSaved = state.isSaved,
                onSaveClick = onToggleSaved,
                onShareClick = {
                    if (article == null) return@ArticleTopBar
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, article.title)
                        putExtra(Intent.EXTRA_TEXT, "${article.title}\n${article.url}\n\n$shareFooter")
                    }
                    context.startActivity(Intent.createChooser(shareIntent, shareTitle))
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (article == null) {
                Spacer(modifier = Modifier.height(48.dp))
                if (state.isLoadingContent) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
                } else {
                    StatusText(stringResource(R.string.article_not_found))
                }
                return@Column
            }

            Text(
                text = article.title,
                fontSize = 24.sp,
                lineHeight = 30.sp,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            HorizontalDivider(
                modifier = Modifier.width(100.dp),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.by_author, article.author ?: article.source),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.tertiary
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = DateFormats.fullDate(article.publishedAt, language),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
            )

            Spacer(modifier = Modifier.height(24.dp))

            val paragraphs = article.paragraphs.ifEmpty { listOfNotNull(article.description.takeIf { it.isNotBlank() }) }

            if (paragraphs.isNotEmpty()) {
                val first = paragraphs.first()
                // Буквиця (First Big Letter) та перший абзац
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = first.take(1),
                        fontSize = 46.sp,
                        lineHeight = 44.sp,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(end = 6.dp)
                    )

                    Text(
                        text = first.drop(1),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Основний текст статті
                paragraphs.drop(1).forEach { paragraph ->
                    Text(
                        text = paragraph,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            if (state.isLoadingContent) {
                Spacer(modifier = Modifier.height(8.dp))
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                StatusText(stringResource(R.string.loading_article))
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Перехід до першоджерела
            Button(
                onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(article.url)))
                    } catch (e: ActivityNotFoundException) {
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.read_original, article.source),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            CommentsSection(
                comments = state.comments,
                currentUserId = state.currentUserId,
                isPosting = state.isPostingComment,
                hasError = state.commentError,
                onPost = onPostComment,
                onDelete = onDeleteComment
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CommentsSection(
    comments: List<Comment>,
    currentUserId: String,
    isPosting: Boolean,
    hasError: Boolean,
    onPost: (String, () -> Unit) -> Unit,
    onDelete: (Comment) -> Unit
) {
    val language = LocalAppLanguage.current
    var draft by rememberSaveable { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.comments_title, comments.size),
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = draft,
            onValueChange = { if (it.length <= 1000) draft = it },
            placeholder = { Text(stringResource(R.string.comment_hint), fontSize = 13.sp) },
            textStyle = MaterialTheme.typography.bodyMedium,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                cursorColor = MaterialTheme.colorScheme.primary
            ),
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasError) {
                Text(
                    text = stringResource(R.string.comment_error),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            TextButton(
                onClick = { onPost(draft) { draft = "" } },
                enabled = draft.isNotBlank() && !isPosting
            ) {
                Text(stringResource(R.string.post), fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            }
        }

        if (comments.isEmpty()) {
            StatusText(stringResource(R.string.no_comments), modifier = Modifier.fillMaxWidth())
        }

        comments.forEach { comment ->
            DottedDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = comment.userName,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = DateFormats.relative(comment.timestamp, language),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = comment.text,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.fillMaxWidth()
            )
            if (comment.userId == currentUserId) {
                Text(
                    text = stringResource(R.string.delete),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.End)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onDelete(comment) }
                        .padding(6.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
fun ArticleTopBar(
    onBackClick: () -> Unit,
    onShareClick: () -> Unit,
    isSaved: Boolean = false,
    onSaveClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Кнопка Back
        BackButton(onBackClick)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Кругла кнопка «Зберегти» (закладка)
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    .clickable { onSaveClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_saved),
                    contentDescription = stringResource(if (isSaved) R.string.remove_bookmark else R.string.save_article),
                    tint = if (isSaved) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }

            // Кругла кнопка Share
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable { onShareClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_share),
                    contentDescription = stringResource(R.string.share_dispatch),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Light Mode", showBackground = true)
@androidx.compose.ui.tooling.preview.Preview(name = "Dark Mode", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ArticleDetailsScreenPreview() {
    com.example.thegazette.ui.theme.TheGazetteTheme {
        ArticleDetailsContent(
            state = ArticleUiState(article = PreviewData.articles.first()),
            onBackClick = {},
            onToggleSaved = {},
            onPostComment = { _, _ -> },
            onDeleteComment = {}
        )
    }
}
