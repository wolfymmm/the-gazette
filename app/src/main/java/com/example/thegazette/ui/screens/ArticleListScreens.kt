package com.example.thegazette.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.thegazette.R
import com.example.thegazette.ui.components.BackButton
import com.example.thegazette.ui.components.BackTopBar
import com.example.thegazette.ui.components.FeedStatus
import com.example.thegazette.ui.components.StatusText
import com.example.thegazette.ui.util.LocalAppLanguage
import com.example.thegazette.ui.util.countryName
import com.example.thegazette.ui.viewmodel.AppViewModelProvider
import com.example.thegazette.ui.viewmodel.SearchViewModel
import com.example.thegazette.ui.viewmodel.WorldViewModel

/** Усі актуальні новини обраної на карті країни. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountryNewsScreen(
    countryCode: String,
    onBackClick: () -> Unit,
    onArticleClick: (String) -> Unit,
    viewModel: WorldViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val language = LocalAppLanguage.current

    Scaffold(
        topBar = { BackTopBar(title = countryName(countryCode, language), onBackClick = onBackClick) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing && state.articles.isNotEmpty(),
            onRefresh = viewModel::refresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item { Spacer(modifier = Modifier.height(8.dp)) }
                if (state.articles.isEmpty()) {
                    item {
                        FeedStatus(
                            isLoading = state.isRefreshing,
                            hasError = state.hasError,
                            onRetry = viewModel::refresh,
                            emptyText = stringResource(R.string.country_empty)
                        )
                    }
                } else {
                    feedArticles(state.articles, onArticleClick)
                }
            }
        }
    }
}

/** Пошук новин за ключовими словами. */
@Composable
fun SearchScreen(
    onBackClick: () -> Unit,
    onArticleClick: (String) -> Unit,
    viewModel: SearchViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val hasSearched by viewModel.hasSearched.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BackButton(onBackClick)
                OutlinedTextField(
                    value = query,
                    onValueChange = viewModel::onQueryChange,
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_hint), fontSize = 13.sp) },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { viewModel.submit() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                        cursorColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = viewModel::submit) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_search),
                        contentDescription = stringResource(R.string.search),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            item { Spacer(modifier = Modifier.height(12.dp)) }
            when {
                state.isRefreshing -> item {
                    FeedStatus(isLoading = true, hasError = false, onRetry = {})
                }
                !hasSearched -> item {
                    StatusText(
                        text = stringResource(R.string.search_prompt),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp)
                    )
                }
                state.articles.isEmpty() -> item {
                    FeedStatus(
                        isLoading = false,
                        hasError = state.hasError,
                        onRetry = viewModel::submit,
                        emptyText = stringResource(R.string.search_empty)
                    )
                }
                else -> feedArticles(state.articles, onArticleClick)
            }
        }
    }
}
