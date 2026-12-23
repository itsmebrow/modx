package com.example.ui.screens

import com.example.data.model.englishUiText
import com.example.data.model.englishUiTitle

import com.example.ui.components.PosterAudioBadges
import com.example.data.model.isNigeriaCatalogTitle
import com.example.data.model.isNigeriaCatalogLabel
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.FavoriteEntity
import com.example.data.local.HistoryEntity
import com.example.data.model.Episode
import com.example.data.model.MovieSubject
import com.example.data.model.StreamItem
import com.example.data.model.SubtitleItem
import com.example.ui.theme.*
import com.example.ui.viewmodel.MovieViewModel
import com.example.ui.viewmodel.ActiveDownload
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import android.net.Uri
import android.content.Intent
import com.example.R
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.input.PasswordVisualTransformation
import android.widget.Toast
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.roundToInt


import com.example.ui.player.*

@Composable
fun MovieGridItem(
    movie: MovieSubject,
    modifier: Modifier = Modifier.width(110.dp),
    showRating: Boolean = false,
    titleMaxLines: Int = 1,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(8.dp))
        ) {
            val optimalPosterUrl = androidx.compose.runtime.remember(movie.poster) {
                com.example.util.ImageOptimizer.getOptimalUrl(movie.poster, 360)
            }
            val placeholderColor = androidx.compose.runtime.remember(movie.averageHue) {
                com.example.util.ImageOptimizer.parseAverageHue(movie.averageHue)
            }
            val placeholderPainter = androidx.compose.runtime.remember(movie.blurHash, placeholderColor) {
                com.example.util.ImageOptimizer.getBlurHashPainter(movie.blurHash, 20, 20)
                    ?: androidx.compose.ui.graphics.painter.ColorPainter(placeholderColor)
            }

            AsyncImage(
                model = coil.request.ImageRequest.Builder(LocalContext.current)
                    .data(optimalPosterUrl)
                    .memoryCacheKey(optimalPosterUrl)
                    .diskCacheKey(optimalPosterUrl)
                    .size(width = 330, height = 480) // Decode at exact 110dp x 160dp card resolution (~3x density) like Vega
                    .precision(coil.size.Precision.INEXACT) // Fast decoding without full uncompressed bitmap in RAM
                    .crossfade(false)
                    .build(),
                contentDescription = movie.name,
                contentScale = ContentScale.Crop,
                placeholder = placeholderPainter,
                error = placeholderPainter,
                modifier = Modifier.fillMaxSize()
            )
            PosterAudioBadges(movie, Modifier.align(Alignment.TopEnd))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = movie.englishUiTitle(),
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
            maxLines = titleMaxLines,
            overflow = TextOverflow.Ellipsis
        )
        if (!movie.year.isNullOrBlank() && movie.year != "Not available") {
            Text(
                text = movie.year,
                fontSize = 11.sp,
                color = TextSecondary
            )
        }
    }
}

@Composable
fun SearchScreen(viewModel: MovieViewModel, onBack: () -> Unit = {}) {
    val context = LocalContext.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val rawResults by viewModel.searchResults.collectAsState()
    val results = remember(rawResults) { rawResults.filterNot { it.isNigeriaCatalogTitle() }.distinctBy { it.id } }
    val rawSuggestions by viewModel.searchSuggestions.collectAsState()
    val suggestions = remember(rawSuggestions) { rawSuggestions.filterNot { isNigeriaCatalogLabel(it) }.distinctBy { it.lowercase() } }
    var searchInput by rememberSaveable { mutableStateOf(viewModel.searchQuery) }
    var isSearchSubmitted by rememberSaveable { mutableStateOf(viewModel.searchQuery.isNotBlank()) }
    val searchGridState = rememberLazyGridState()
    val historyPrefs = remember(context) { context.getSharedPreferences("cineflix_recent_searches", android.content.Context.MODE_PRIVATE) }
    var recentSearches by remember {
        mutableStateOf(runCatching {
            val json = org.json.JSONArray(historyPrefs.getString("queries", "[]") ?: "[]")
            (0 until json.length()).map { json.optString(it) }.filter { it.isNotBlank() }.take(12)
        }.getOrDefault(emptyList()))
    }
    fun saveRecent(values: List<String>) {
        recentSearches = values.take(12)
        val array = org.json.JSONArray()
        recentSearches.forEach { array.put(it) }
        historyPrefs.edit().putString("queries", array.toString()).apply()
    }
    fun submit(value: String) {
        val query = value.trim()
        if (query.isBlank()) return
        searchInput = query
        isSearchSubmitted = true
        saveRecent(listOf(query) + recentSearches.filterNot { it.equals(query, true) })
        viewModel.searchMovies(query, immediate = true)
        focusManager.clearFocus()
    }
    fun clearSearch() {
        searchInput = ""
        isSearchSubmitted = false
        viewModel.searchMovies("")
    }
    LaunchedEffect(viewModel.customCountryIso) {
        if (!isSearchSubmitted) viewModel.loadSearchSuggestions(searchInput.ifBlank { null })
    }
    LaunchedEffect(viewModel.searchQuery, isSearchSubmitted) {
        if (isSearchSubmitted) searchGridState.scrollToItem(0)
    }
    val shouldLoadMore by remember {
        derivedStateOf {
            val total = searchGridState.layoutInfo.totalItemsCount
            val last = searchGridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && last >= total - 6
        }
    }
    LaunchedEffect(shouldLoadMore, results.size, isSearchSubmitted, viewModel.isSearching, viewModel.isSearchLoadingMore, viewModel.canSearchLoadMore) {
        if (isSearchSubmitted && shouldLoadMore && !viewModel.isSearching && !viewModel.isSearchLoadingMore && viewModel.canSearchLoadMore) {
            viewModel.loadMoreSearchResults()
        }
    }
    BackHandler(enabled = searchInput.isNotBlank()) {
        clearSearch()
        focusManager.clearFocus()
    }

    Column(Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) { Icon(Icons.Filled.ArrowBack, "Back", tint = Color.White) }
        OutlinedTextField(
            value = searchInput,
            onValueChange = { value ->
                searchInput = value
                isSearchSubmitted = false
                if (viewModel.searchQuery.isNotBlank() || viewModel.isSearching) viewModel.searchMovies("")
                if (value.isNotBlank()) viewModel.loadSearchSuggestions(value)
                else viewModel.loadSearchSuggestions()
            },
            placeholder = { Text("Movies, series, anime and more", color = TextSecondary, fontSize = 13.sp) },
            leadingIcon = { IconButton(onClick = { submit(searchInput) }) {
                Icon(Icons.Filled.Search, contentDescription = "Search", tint = Color.White)
            } },
            trailingIcon = {
                if (searchInput.isNotBlank()) IconButton(onClick = { clearSearch() }) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = TextSecondary)
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit(searchInput) }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedContainerColor = Color(0xFF1C1C1C), unfocusedContainerColor = Color(0xFF1C1C1C),
                focusedBorderColor = Color.White.copy(alpha = 0.65f), unfocusedBorderColor = Color.Transparent,
                cursorColor = Color.White
            ),
            shape = RoundedCornerShape(8.dp), singleLine = true,
            modifier = Modifier.weight(1f).testTag("search_text_input")
        )
        TextButton(onClick = { submit(searchInput) }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Search", color = Color.White, fontSize = 12.sp) }
        }
        Spacer(Modifier.height(8.dp))
        if (!isSearchSubmitted) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (searchInput.isBlank() && recentSearches.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Recent searches", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                            TextButton(onClick = { saveRecent(emptyList()) }) { Text("Clear all", color = TextSecondary) }
                        }
                    }
                    items(recentSearches.chunked(2)) { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { query ->
                                Row(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Color(0xFF1B1B1B)).clickable { submit(query) }.padding(start = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(query, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    IconButton(onClick = { saveRecent(recentSearches.filterNot { it == query }) }, modifier = Modifier.size(40.dp)) {
                                        Icon(Icons.Filled.Close, "Remove search", tint = TextSecondary, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                            repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                item {
                    Text(if (searchInput.isBlank()) "Hot Searches" else "Suggestions", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                }
                itemsIndexed(suggestions, key = { _, name -> "suggestion:$name" }) { index, name ->
                    Row(
                        Modifier.fillMaxWidth().clickable { submit(name) }.heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                            if (searchInput.isBlank()) Text((index + 1).toString().padStart(2, '0'), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            else Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(englishUiText(name, "Title unavailable in English"), color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Icon(if (searchInput.isBlank()) Icons.Filled.TrendingUp else Icons.Filled.NorthWest, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
                if (searchInput.isNotBlank() && suggestions.isEmpty()) {
                    item {
                        TextButton(onClick = { submit(searchInput) }) { Text("Search for \"$searchInput\"", color = Color.White) }
                    }
                }
            }
        } else if (viewModel.isSearching && results.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White, modifier = Modifier.size(32.dp)) }
        } else if (results.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(Icons.Filled.SearchOff, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("No results found", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Try a different title or spelling.", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp), textAlign = TextAlign.Center)
                    TextButton(onClick = { if (viewModel.canSearchLoadMore) viewModel.loadMoreSearchResults() else submit(searchInput) }) { Text(if (viewModel.canSearchLoadMore) "Load more results" else "Try again", color = Color.White) }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Search results", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${results.size} loaded", color = TextSecondary, fontSize = 12.sp)
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3), state = searchGridState,
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 20.dp), modifier = Modifier.fillMaxSize()
            ) {
                items(results, key = { it.id }) { movie ->
                    MovieGridItem(movie = movie, modifier = Modifier.fillMaxWidth(), titleMaxLines = 1, onClick = {
                        focusManager.clearFocus()
                        viewModel.selectSubject(movie)
                    })
                }
                if (viewModel.isSearchLoadingMore) item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
            }
        }
    }
}
