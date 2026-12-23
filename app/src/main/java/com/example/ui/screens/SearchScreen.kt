package com.example.ui.screens

import com.example.data.model.englishUiText
import com.example.data.model.englishUiTitle
import com.example.data.model.matchesAudioLanguageCategory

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(viewModel: MovieViewModel, onBack: () -> Unit = {}) {
    val context = LocalContext.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val rawResults by viewModel.searchResults.collectAsState()
    val results = remember(rawResults) { rawResults.filterNot { it.isNigeriaCatalogTitle() }.distinctBy { it.id } }
    val rawSuggestions by viewModel.searchSuggestions.collectAsState()
    val suggestions = remember(rawSuggestions) { rawSuggestions.filterNot { isNigeriaCatalogLabel(it) }.distinctBy { it.lowercase() } }
    val rawTrending by viewModel.trendingMovies.collectAsState()
    val trending = remember(rawTrending) { rawTrending.filterNot { it.isNigeriaCatalogTitle() }.filter { it.id.isNotBlank() && it.id != "0" && it.itemType.uppercase() !in setOf("FILTER", "STAFF", "COLLECTION") }.distinctBy { it.id } }
    val favorites by viewModel.favoritesList.collectAsState()
    var searchInput by rememberSaveable { mutableStateOf(viewModel.searchQuery) }
    var browseFilter by rememberSaveable { mutableStateOf("All") }
    val hasQuery = searchInput.isNotBlank()
    val listState = rememberLazyListState()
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
        saveRecent(listOf(query) + recentSearches.filterNot { it.equals(query, true) })
        viewModel.searchMovies(query, immediate = true)
        viewModel.loadSearchSuggestions(query)
        focusManager.clearFocus()
    }
    fun clearSearch() {
        searchInput = ""
        viewModel.searchMovies("")
    }
    val voiceLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { response ->
        if (response.resultCode == android.app.Activity.RESULT_OK) {
            response.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { submit(it) }
        }
    }
    fun voiceSearch() {
        val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Search CineFlix")
        }
        try { voiceLauncher.launch(intent) }
        catch (_: Exception) { Toast.makeText(context, "Voice search is unavailable on this device", Toast.LENGTH_SHORT).show() }
    }
    LaunchedEffect(viewModel.customCountryIso) {
        viewModel.loadSearchSuggestions(searchInput.ifBlank { null })
    }
    LaunchedEffect(viewModel.searchQuery) { listState.scrollToItem(0) }
    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && last >= total - 4
        }
    }
    LaunchedEffect(shouldLoadMore, results.size, hasQuery, viewModel.isSearching, viewModel.isSearchLoadingMore, viewModel.canSearchLoadMore) {
        if (hasQuery && shouldLoadMore && results.isNotEmpty() && !viewModel.isSearching && !viewModel.isSearchLoadingMore && viewModel.canSearchLoadMore) {
            viewModel.loadMoreSearchResults()
        }
    }
    BackHandler(enabled = hasQuery) {
        clearSearch()
        focusManager.clearFocus()
    }
    val hot = if (suggestions.isNotEmpty()) suggestions.take(8) else trending.map { it.englishUiTitle() }.distinct().take(8)
    val browsed = remember(trending, browseFilter) {
        trending.filter { movie ->
            val anime = movie.genres.any { it.contains("anime", true) || it.equals("Animation", true) }
            when (browseFilter) {
                "Movie" -> !movie.isTvShow
                "Series" -> movie.isTvShow
                "Anime" -> anime
                "Hindi" -> movie.matchesAudioLanguageCategory(15)
                "Bangla" -> movie.matchesAudioLanguageCategory(22)
                else -> true
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { focusManager.clearFocus(); onBack() }, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Filled.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(21.dp))
            }
            OutlinedTextField(
                value = searchInput,
                onValueChange = { value ->
                    searchInput = value
                    viewModel.searchMovies(value)
                    if (value.isNotBlank()) viewModel.loadSearchSuggestions(value)
                },
                placeholder = { Text("Search movies, series, anime...", color = TextSecondary, fontSize = 12.sp, maxLines = 1) },
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(19.dp)) },
                trailingIcon = {
                    IconButton(onClick = { if (hasQuery) clearSearch() else voiceSearch() }) {
                        Icon(if (hasQuery) Icons.Filled.Close else Icons.Filled.Mic, contentDescription = if (hasQuery) "Clear search" else "Voice search", tint = TextSecondary, modifier = Modifier.size(19.dp))
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit(searchInput) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedContainerColor = Color(0xFF1B1B1B), unfocusedContainerColor = Color(0xFF1B1B1B),
                    focusedBorderColor = Color(0xFF5B5B5B), unfocusedBorderColor = Color(0xFF292929),
                    cursorColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp), singleLine = true,
                modifier = Modifier.weight(1f).testTag("search_text_input")
            )
            TextButton(onClick = { submit(searchInput) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text("Search", color = Color(0xFFFF405C), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
        HorizontalDivider(color = Color(0xFF202020))
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            if (!hasQuery) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Recent Searches", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { saveRecent(emptyList()) }, enabled = recentSearches.isNotEmpty(), contentPadding = PaddingValues(0.dp)) {
                            Icon(Icons.Filled.DeleteOutline, null, tint = TextSecondary, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                    if (recentSearches.isEmpty()) Text("No recent searches", color = TextSecondary, fontSize = 12.sp)
                    else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        recentSearches.forEach { query ->
                            Row(Modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xFF1B1B1B))
                                .clickable { submit(query) }.padding(start = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(query, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 170.dp))
                                IconButton(onClick = { saveRecent(recentSearches.filterNot { it == query }) }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Filled.Close, "Remove search", tint = TextSecondary, modifier = Modifier.size(13.dp))
                                }
                            }
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.LocalFireDepartment, null, tint = Color(0xFFFF405C), modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Hot Searches", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.loadSearchSuggestions() }, contentPadding = PaddingValues(0.dp)) {
                            Icon(Icons.Filled.Refresh, null, tint = TextSecondary, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Refresh", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
                if (hot.isEmpty()) item { Text("No trending searches available", color = TextSecondary, fontSize = 12.sp) }
                items(hot.chunked(2).size) { rowIndex ->
                    val row = hot.chunked(2)[rowIndex]
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEachIndexed { columnIndex, name ->
                            val rank = rowIndex * 2 + columnIndex + 1
                            Row(Modifier.weight(1f).heightIn(min = 36.dp).clickable { submit(name) }, verticalAlignment = Alignment.CenterVertically) {
                                Text(rank.toString(), color = if (rank <= 2) Color(0xFFFF405C) else TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(21.dp))
                                Text(englishUiText(name, "Title unavailable"), color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            }
                        }
                        repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                item {
                    Text("Trending Titles", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 9.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("All", "Movie", "Series", "Anime", "Hindi", "Bangla")) { value ->
                            CineflixCompactTab(value, browseFilter == value) { browseFilter = value }
                        }
                    }
                }
                if (browsed.isEmpty()) item { Text("No matching titles", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp)) }
                itemsIndexed(browsed, key = { _, movie -> "trend:" + movie.id }) { index, movie ->
                    CineflixSearchResultCard(movie, rank = index + 1, saved = favorites.any { it.id.removePrefix("moviebox_") == movie.id.removePrefix("moviebox_") },
                        onOpen = { focusManager.clearFocus(); viewModel.selectSubject(movie) }, onSave = { viewModel.toggleFavorite(movie) })
                }
            } else {
                if (suggestions.isNotEmpty()) {
                    item { Text("Suggestions", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    items(suggestions.take(5), key = { "suggestion:" + it }) { name ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).clickable { submit(name) }, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Search, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(englishUiText(name, "Title unavailable"), color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Icon(Icons.Filled.ChevronRight, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Search Results", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (!viewModel.isSearching) Text("${results.size} titles", color = TextSecondary, fontSize = 12.sp)
                    }
                }
                if (viewModel.isSearching && results.isEmpty()) item {
                    Box(Modifier.fillMaxWidth().padding(26.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White, modifier = Modifier.size(25.dp), strokeWidth = 2.dp) }
                }
                else if (results.isEmpty()) item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No results found", color = Color.White, fontSize = 14.sp)
                        TextButton(onClick = { submit(searchInput) }) { Text("Try again", color = Color.White) }
                    }
                }
                items(results, key = { "result:" + it.id }) { movie ->
                    CineflixSearchResultCard(movie, saved = favorites.any { it.id.removePrefix("moviebox_") == movie.id.removePrefix("moviebox_") },
                        onOpen = {
                            saveRecent(listOf(searchInput.trim()) + recentSearches.filterNot { it.equals(searchInput.trim(), true) })
                            focusManager.clearFocus()
                            viewModel.selectSubject(movie)
                        }, onSave = { viewModel.toggleFavorite(movie) })
                }
                if (viewModel.isSearchLoadingMore) item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CineflixSearchResultCard(movie: MovieSubject, rank: Int? = null, saved: Boolean, onOpen: () -> Unit, onSave: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF141414))
        .border(1.dp, Color(0xFF252525), RoundedCornerShape(10.dp)).clickable(onClick = onOpen).padding(9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.size(width = 60.dp, height = 90.dp).clip(RoundedCornerShape(6.dp)).background(ObsidianCard)) {
            AsyncImage(model = movie.poster, contentDescription = movie.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            PosterAudioBadges(movie, Modifier.align(Alignment.TopEnd), compact = true)
            rank?.let { Text(it.toString(), color = Color(0xFFFF405C), fontSize = 22.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.BottomStart).background(Color.Black.copy(alpha = .75f)).padding(horizontal = 3.dp)) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(movie.englishUiTitle(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                movie.rating?.takeIf { it.isNotBlank() && it !in listOf("0", "0.0", "Not available") }?.let {
                    Text("★ $it", color = Color(0xFFFF405C), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(listOfNotNull(movie.year?.takeIf { it.isNotBlank() && it != "Not available" }, if (movie.isTvShow) "Series" else "Movie").joinToString(" · "),
                    color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val genres = movie.genres.take(2).joinToString(" · ")
            if (genres.isNotBlank()) Text(genres, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val description = englishUiText(movie.englishDescription?.takeIf { it.isNotBlank() } ?: movie.description, "")
            if (description.isNotBlank()) Text(description, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            IconButton(onClick = onOpen, modifier = Modifier.size(36.dp).clip(CircleShape).background(Color.White)) {
                Icon(Icons.Filled.PlayArrow, "Play", tint = Color.Black, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onSave, modifier = Modifier.size(36.dp).clip(CircleShape).background(Color(0xFF272727))) {
                Icon(if (saved) Icons.Filled.Check else Icons.Filled.Add, if (saved) "Remove from My List" else "Add to My List", tint = Color.White, modifier = Modifier.size(19.dp))
            }
        }
    }
}
