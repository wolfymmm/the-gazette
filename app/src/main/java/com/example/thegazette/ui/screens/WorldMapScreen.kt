package com.example.thegazette.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.thegazette.R
import com.example.thegazette.data.model.Article
import com.example.thegazette.ui.components.PreviewData
import com.example.thegazette.ui.map.WorldMap
import com.example.thegazette.ui.util.LocalAppLanguage
import com.example.thegazette.ui.util.countryName
import com.example.thegazette.ui.viewmodel.AppViewModelProvider
import com.example.thegazette.ui.viewmodel.FeedUiState
import com.example.thegazette.ui.viewmodel.WorldViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Колір виділеної країни — той самий бордовий, що й Франція в оригінальному макеті. */
private val SelectedCountryFill = Color(0xFF8A2E2C)

@Composable
fun WorldMapScreen(
    onArticleClick: (String) -> Unit = {},
    onOpenCountryNews: (String) -> Unit = {},
    menuItems: List<TopBarMenuItem> = emptyList(),
    viewModel: WorldViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selected by viewModel.selectedCountry.collectAsStateWithLifecycle()

    WorldMapContent(
        selectedCountry = selected,
        state = state,
        onCountrySelected = viewModel::selectCountry,
        onReadDispatches = { onOpenCountryNews(selected) },
        onHeadlineClick = onArticleClick,
        menuItems = listOf(TopBarMenuItem(stringResource(R.string.refresh), viewModel::refresh)) + menuItems
    )
}

@Composable
fun WorldMapContent(
    selectedCountry: String?,
    state: FeedUiState,
    onCountrySelected: (String) -> Unit,
    onReadDispatches: () -> Unit,
    onHeadlineClick: (String) -> Unit,
    menuItems: List<TopBarMenuItem> = emptyList()
) {
    val context = LocalContext.current
    val language = LocalAppLanguage.current
    val worldMap by produceState<WorldMap?>(initialValue = null) {
        value = withContext(Dispatchers.Default) { WorldMap.load(context) }
    }
    var showPicker by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            GazetteTopAppBar(
                title = stringResource(R.string.app_name),
                onMenuClick = {},
                onSearchClick = { showPicker = true },
                menuItems = menuItems
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        // Точно як у FrontPageScreen: Box займає весь екран, а innerPadding
        // застосовується внутрішньо, щоб не роздувати відступи зверху/знизу!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()) // Беремо ТІЛЬКИ чистий відступ хедера
        ) {
            // 1. Інтерактивна карта (Pinch-to-zoom, Drag, Tap — вибір країни)
            InteractiveWorldMap(
                worldMap = worldMap,
                selectedCountry = selectedCountry,
                onCountryTap = onCountrySelected,
                contentDescription = stringResource(R.string.world_map_description)
            )

            // 2. Нижня шторка (картка країни)
            AnimatedVisibility(
                visible = selectedCountry != null,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it }),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                val name = selectedCountry?.let { countryName(it, language) }.orEmpty()
                val headline: Article? = state.articles.firstOrNull()
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(20.dp)
                        ),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (state.isRefreshing && state.articles.isEmpty()) "…"
                                else stringResource(R.string.topics_found, state.articles.size),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = name,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = when {
                                headline != null -> headline.title
                                state.isRefreshing -> stringResource(R.string.country_loading, name)
                                state.hasError -> stringResource(R.string.error_loading)
                                else -> stringResource(R.string.country_empty)
                            },
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                            modifier = Modifier.then(
                                if (headline != null) Modifier.clickable { onHeadlineClick(headline.id) } else Modifier
                            )
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = onReadDispatches,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.read_dispatches),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        CountryPickerDialog(
            countries = worldMap?.countryCodes.orEmpty(),
            onPick = {
                onCountrySelected(it)
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

/**
 * Карта всього світу, намальована з контурів країн (кольори — як в оригінальному макеті).
 * Щипок — масштаб (від усього світу до 12×), перетягування — зсув, подвійний дотик — наближення,
 * дотик — вибір країни.
 */
@Composable
fun InteractiveWorldMap(
    worldMap: WorldMap?,
    selectedCountry: String?,
    onCountryTap: (String) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    // zoom = 1 — увесь світ по ширині екрана; center — точка карти в центрі екрана
    var zoom by rememberSaveable { mutableFloatStateOf(0f) }
    var centerX by rememberSaveable { mutableFloatStateOf(520f) }
    var centerY by rememberSaveable { mutableFloatStateOf(170f) }
    val currentOnTap by rememberUpdatedState(onCountryTap)

    fun baseScale() = if (viewSize.width == 0) 1f else viewSize.width / WorldMap.WIDTH

    /** Не даємо карті «виїхати» за межі екрана. */
    fun clampCenter(x: Float, y: Float, z: Float): Offset {
        val s = baseScale() * z
        val halfW = viewSize.width / (2f * s)
        val halfH = viewSize.height / (2f * s)
        val cx = if (WorldMap.WIDTH > 2 * halfW) x.coerceIn(halfW, WorldMap.WIDTH - halfW) else WorldMap.WIDTH / 2f
        val cy = if (WorldMap.HEIGHT > 2 * halfH) y.coerceIn(halfH, WorldMap.HEIGHT - halfH) else WorldMap.HEIGHT / 2f
        return Offset(cx, cy)
    }

    fun setView(x: Float, y: Float, z: Float) {
        val nz = z.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val c = clampCenter(x, y, nz)
        zoom = nz; centerX = c.x; centerY = c.y
    }

    /** Екранна точка → координати карти. */
    fun toMap(p: Offset): Offset {
        val s = baseScale() * zoom
        return Offset(centerX + (p.x - viewSize.width / 2f) / s, centerY + (p.y - viewSize.height / 2f) / s)
    }

    // Початковий вигляд: карта заповнює висоту екрана (як у макеті), центр — Європа
    LaunchedEffect(viewSize) {
        if (viewSize.width > 0 && zoom == 0f) {
            val fillHeight = viewSize.height / (WorldMap.HEIGHT * baseScale())
            setView(centerX, centerY, fillHeight.coerceIn(MIN_ZOOM, 4f))
        }
    }

    // Країну обрано зі списку і її не видно — переводимо камеру на неї
    LaunchedEffect(selectedCountry, worldMap) {
        val map = worldMap ?: return@LaunchedEffect
        if (zoom == 0f || viewSize.width == 0) return@LaunchedEffect
        val bounds = map.shapes.filter { it.key == selectedCountry }.maxByOrNull { it.area }?.bounds ?: return@LaunchedEffect
        val topLeft = toMap(Offset.Zero)
        val bottomRight = toMap(Offset(viewSize.width.toFloat(), viewSize.height.toFloat()))
        val visible = bounds.center.x in topLeft.x..bottomRight.x && bounds.center.y in topLeft.y..bottomRight.y
        if (!visible) setView(bounds.center.x, bounds.center.y, zoom)
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { viewSize = it }
            .semantics { this.contentDescription = contentDescription }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, gestureZoom, _ ->
                    if (zoom == 0f) return@detectTransformGestures
                    val before = toMap(centroid)
                    val nz = (zoom * gestureZoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    val s = baseScale() * nz
                    // Точка під пальцями лишається на місці, плюс зсув
                    val nx = before.x - (centroid.x - viewSize.width / 2f) / s - pan.x / s
                    val ny = before.y - (centroid.y - viewSize.height / 2f) / s - pan.y / s
                    setView(nx, ny, nz)
                }
            }
            .pointerInput(worldMap) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        val target = toMap(tap)
                        if (zoom >= MAX_ZOOM * 0.75f) setView(centerX, centerY, MIN_ZOOM)
                        else setView(target.x, target.y, zoom * 2f)
                    },
                    onTap = { tap ->
                        val map = worldMap ?: return@detectTapGestures
                        map.countryAt(toMap(tap))?.let { currentOnTap(it) }
                    }
                )
            }
    ) {
        val map = worldMap ?: return@Canvas
        if (zoom == 0f) return@Canvas
        val s = baseScale() * zoom
        withTransform({
            translate(size.width / 2f - centerX * s, size.height / 2f - centerY * s)
            scale(s, s, pivot = Offset.Zero)
        }) {
            map.shapes.forEach { shape ->
                val fill = if (shape.key == selectedCountry) SelectedCountryFill else shape.fill
                if (fill.alpha > 0f) drawPath(shape.path, fill)
                if (shape.strokeWidth > 0f && shape.stroke.alpha > 0f) {
                    // Товщина ліній стала на екрані за будь-якого масштабу
                    drawPath(shape.path, shape.stroke, style = Stroke(width = shape.strokeWidth * density / s))
                }
            }
        }
    }
}

private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 12f

/** Вибір країни зі списку (кнопка пошуку на екрані карти). */
@Composable
fun CountryPickerDialog(
    countries: List<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val language = LocalAppLanguage.current
    var query by remember { mutableStateOf("") }
    val sorted = remember(countries, language) {
        countries.map { it to countryName(it, language) }.sortedBy { it.second }
    }
    val filtered = sorted.filter { it.second.contains(query.trim(), ignoreCase = true) }

    com.example.thegazette.ui.components.GazetteDialog(
        title = stringResource(R.string.choose_country),
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.cancel)
    ) {
        Column {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.find_country), fontSize = 13.sp) },
                shape = RoundedCornerShape(14.dp),
                textStyle = MaterialTheme.typography.bodyMedium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                    cursorColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                items(filtered, key = { it.first }) { (code, name) ->
                    Text(
                        text = name,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(code) }
                            .padding(vertical = 10.dp, horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Light Mode", showBackground = true)
@androidx.compose.ui.tooling.preview.Preview(name = "Dark Mode", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WorldMapScreenPreview() {
    com.example.thegazette.ui.theme.TheGazetteTheme {
        WorldMapContent(
            selectedCountry = "FR",
            state = FeedUiState(articles = PreviewData.articles),
            onCountrySelected = {},
            onReadDispatches = {},
            onHeadlineClick = {}
        )
    }
}
