package com.example.ui.screens

import com.example.data.model.englishUiText
import com.example.data.model.englishUiTitle
import com.example.data.model.englishUiDescription

import com.example.ui.components.PosterAudioBadges
import com.example.ui.components.MovieGridItem

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.CategorySection
import com.example.data.model.CollectionDetail
import com.example.data.model.MovieSubject
import com.example.data.model.englishCatalogLabel
import com.example.data.model.matchesCineflixTab
import com.example.data.model.isNigeriaCatalogTitle
import com.example.data.model.StaffProfile
import com.example.ui.theme.*
import com.example.ui.viewmodel.MovieViewModel

@Composable
fun MovieBoxSectionRow(
    section: CategorySection,
    index: Int,
    onSeeAll: () -> Unit,
    onItemClick: (MovieSubject) -> Unit
) {
    val context = LocalContext.current
    val shape = if (section.cardShape.equals("PORTRAIT", true) &&
        (section.type.equals("TRENDING", true) || section.title.contains("Trending", true))) "RANKED"
        else section.cardShape.uppercase()
    val showHeader = (index > 0 || shape == "CHIP" || shape == "STAR" || shape == "SQUARE" || shape == "WIDE" || shape == "TALL_CARD") && section.title.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (index == 0) 4.dp else 10.dp)
    ) {
        if (showHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = englishUiText(section.title, "Category"),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (shape == "PORTRAIT" || shape == "RANKED") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onSeeAll)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "All",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "All",
                            tint = TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        val uniqueItems = section.items.distinctBy { it.id }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(if (shape == "CHIP") 8.dp else 8.dp)
        ) {
            when (shape) {
                "CHIP" -> {
                    items(uniqueItems, key = { it.id }) { item ->
                        val isAllChip = item.name.equals("All", ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .width(if (isAllChip) 58.dp else 116.dp)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianCard)
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                .clickable { onItemClick(item) },
                            contentAlignment = if (isAllChip) Alignment.Center else Alignment.CenterStart
                        ) {
                            if (item.poster.isNotBlank()) {
                                OptimizedSectionImage(
                                    url = item.poster,
                                    blurHash = item.blurHash,
                                    averageHue = item.averageHue,
                                    contentDescription = item.name,
                                    targetWidth = 360,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.55f))
                                )
                            }
                            Text(
                                text = englishUiText(item.name, "Title"),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }
                    }
                }

                "WIDE" -> {
                    items(uniqueItems, key = { it.id }) { item ->
                        val imgUrl = item.backdrop?.takeIf { it.isNotBlank() } ?: item.poster
                        Box(
                            modifier = Modifier
                                .width(220.dp)
                                .height(114.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianCard)
                                .clickable { onItemClick(item) }
                        ) {
                            if (imgUrl.isNotBlank()) {
                                OptimizedSectionImage(
                                    url = imgUrl,
                                    blurHash = item.blurHash,
                                    averageHue = item.averageHue,
                                    contentDescription = item.name,
                                    targetWidth = 540,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                                        )
                                    )
                            )
                            if (item.name.isNotBlank()) {
                                Text(
                                    text = englishUiText(item.name, "Title"),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                            PosterAudioBadges(item, Modifier.align(Alignment.TopEnd))
                        }
                    }
                }

                "SQUARE" -> {
                    items(uniqueItems, key = { it.id }) { item ->
                        Box(
                            modifier = Modifier
                                .size(132.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianCard)
                                .clickable { onItemClick(item) }
                        ) {
                            if (item.poster.isNotBlank()) {
                                OptimizedSectionImage(
                                    url = item.poster,
                                    blurHash = item.blurHash,
                                    averageHue = item.averageHue,
                                    contentDescription = item.name,
                                    targetWidth = 360,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (item.name.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))
                                            )
                                        )
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = englishUiText(item.name, "Title"),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            PosterAudioBadges(item, Modifier.align(Alignment.TopEnd))
                        }
                    }
                }

                "STAR" -> {
                    items(uniqueItems, key = { it.id }) { item ->
                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianCard)
                                .clickable { onItemClick(item) }
                        ) {
                            if (item.poster.isNotBlank()) {
                                OptimizedSectionImage(
                                    url = item.poster,
                                    blurHash = item.blurHash,
                                    averageHue = item.averageHue,
                                    contentDescription = item.name,
                                    targetWidth = 360,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                                        )
                                    )
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = englishUiText(item.name, "Category").uppercase(),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 2,
                                    lineHeight = 13.sp,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                "TALL_CARD" -> {
                    items(uniqueItems, key = { it.id }) { item ->
                        Box(
                            modifier = Modifier
                                .width(106.dp)
                                .height(138.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianCard)
                                .clickable { onItemClick(item) }
                        ) {
                            if (item.poster.isNotBlank()) {
                                OptimizedSectionImage(
                                    url = item.poster,
                                    blurHash = item.blurHash,
                                    averageHue = item.averageHue,
                                    contentDescription = item.name,
                                    targetWidth = 360,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            PosterAudioBadges(item, Modifier.align(Alignment.TopEnd))
                        }
                    }
                }

                "RANKED" -> {
                    itemsIndexed(uniqueItems, key = { _, it -> it.id }) { rankIdx, movie ->
                        Box(modifier = Modifier.width(110.dp)) {
                            MovieGridItem(movie, modifier = Modifier.fillMaxWidth()) { onItemClick(movie) }
                            Box(Modifier.fillMaxWidth().height(165.dp)) {
                                Text(
                                    text = "${rankIdx + 1}",
                                    color = Color.White,
                                    fontSize = 52.sp,
                                    fontWeight = FontWeight.Black,
                                    style = androidx.compose.ui.text.TextStyle(
                                        shadow = androidx.compose.ui.graphics.Shadow(
                                            color = Color.Black.copy(alpha = 0.9f),
                                            offset = androidx.compose.ui.geometry.Offset(1f, 2f),
                                            blurRadius = 9f
                                        )
                                    ),
                                    modifier = Modifier.align(Alignment.BottomStart)
                                        .padding(start = 4.dp, bottom = 1.dp)
                                )
                            }
                        }
                    }
                }

                else -> {
                    items(uniqueItems, key = { it.id }) { movie ->
                        MovieGridItem(movie) { onItemClick(movie) }
                    }
                }
            }
        }
    }
}

@Composable
private fun OptimizedSectionImage(
    url: String,
    blurHash: String?,
    averageHue: String?,
    contentDescription: String,
    targetWidth: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val optimalUrl = remember(url, targetWidth) {
        com.example.util.ImageOptimizer.getOptimalUrl(url, targetWidth)
    }
    val hueColor = remember(averageHue) {
        com.example.util.ImageOptimizer.parseAverageHue(averageHue, ObsidianCard)
    }
    val placeholderPainter = remember(blurHash, hueColor) {
        com.example.util.ImageOptimizer.getBlurHashPainter(blurHash, 20, 20) ?: ColorPainter(hueColor)
    }
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(optimalUrl)
            .memoryCacheKey(optimalUrl)
            .diskCacheKey(optimalUrl)
            .crossfade(120)
            .build(),
        placeholder = placeholderPainter,
        error = placeholderPainter,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

@Composable
fun MovieBoxFilterSheet(
    initialChannelId: Int,
    sourceTab: Int = 0,
    initialGenre: String,
    initialCountry: String,
    viewModel: MovieViewModel,
    onSelectSubject: (MovieSubject) -> Unit,
    onDismiss: () -> Unit,
    initialYear: String = "All",
    initialAudio: String = "All",
    initialSort: String = "For You"
) {
    var selectedChannel by remember { mutableIntStateOf(initialChannelId) }
    var selectedGenre by remember { mutableStateOf(initialGenre.ifBlank { "All" }) }
    var selectedCountry by remember { mutableStateOf(if (sourceTab == 20) "India" else initialCountry.ifBlank { "All" }) }
    var selectedYear by remember { mutableStateOf(initialYear.ifBlank { "All" }) }
    var selectedAudio by remember { mutableStateOf(initialAudio.ifBlank { "All" }) }
    var selectedSort by remember { mutableStateOf(if (initialSort.equals("ForYou", true)) "For You" else initialSort) }
    val effectiveTab = if (sourceTab != 0) sourceTab else when (selectedChannel) { 1 -> 2; 2 -> 5; 1006 -> 8; else -> 0 }
    val nativeOnly = sourceTab !in setOf(0, 2, 5, 8, 20, -103)
    var results by remember { mutableStateOf<List<MovieSubject>>(emptyList()) }
    var observed by remember { mutableStateOf<List<MovieSubject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    fun options(defaults: List<String>, selected: String, discovered: List<String> = emptyList()): List<String> =
        (defaults + selected + discovered).filter { it.isNotBlank() && !it.equals("null", true) }.distinctBy { it.lowercase(java.util.Locale.ROOT) }
    val genres = options(listOf("All", "Action", "Adventure", "Animation", "Comedy", "Crime", "Drama", "Fantasy", "Horror", "Mystery", "Romance", "Sci-Fi", "Thriller"), selectedGenre, observed.flatMap { it.genres }.map(::englishCatalogLabel))
    val countries = options(listOf("All", "India", "United States", "United Kingdom", "Japan", "China", "Korea", "France", "Bangladesh", "Thailand", "Turkey"), selectedCountry, observed.flatMap { it.productionCountries }.map(::englishCatalogLabel))
        .filterNot { it.equals("Nigeria", true) }
    val years = options(listOf("All") + (java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) downTo 1980).map { it.toString() }, selectedYear)
    val audioOptions = options(listOf("All", "Hindi Dubbed", "English Dubbed", "Bengali Dubbed", "Hindi", "English", "Bangla", "Japanese", "Korean", "Chinese"), selectedAudio)
    fun matches(movie: MovieSubject): Boolean {
        if (movie.isNigeriaCatalogTitle() || !movie.matchesCineflixTab(effectiveTab)) return false
        if (movie.itemType.uppercase() in setOf("FILTER", "STAFF", "COLLECTION")) return false
        if (selectedGenre != "All" && movie.genres.none { englishCatalogLabel(it).equals(selectedGenre, true) }) return false
        if (selectedCountry != "All" && (nativeOnly || movie.productionCountries.isNotEmpty()) &&
            movie.productionCountries.none { englishCatalogLabel(it).equals(selectedCountry, true) }) return false
        if (selectedYear != "All" && (nativeOnly || !movie.year.isNullOrBlank()) && movie.year != selectedYear) return false
        if (selectedAudio == "All") return true
        val dubbed = selectedAudio.endsWith(" Dubbed", true)
        val language = selectedAudio.substringBefore(" Dubbed").let { if (it.equals("Bengali", true)) "Bangla" else it }
        val labels = if (dubbed) movie.dubs + movie.resourceDetectors.map { it.name }.filter { it.contains("dub", true) }
            else listOfNotNull(movie.originalLanguage) + movie.dubs + movie.resourceDetectors.map { it.name }
        val codes = when (language) {
            "Hindi" -> setOf("hi", "hin"); "English" -> setOf("en", "eng"); "Bangla" -> setOf("bn", "ben", "bengali")
            "Japanese" -> setOf("ja", "jpn"); "Korean" -> setOf("ko", "kor"); "Chinese" -> setOf("zh", "zho", "chi", "mandarin")
            else -> emptySet()
        }
        return labels.any { it.contains(language, true) || it.lowercase(java.util.Locale.ROOT).substringBefore('-') in codes }
    }
    LaunchedEffect(selectedChannel, selectedGenre, selectedCountry, selectedYear, selectedAudio, selectedSort) {
        loading = true
        loadingMore = false
        results = emptyList()
        listState.scrollToItem(0)
        var page = 1
        var misses = 0
        val seen = mutableSetOf<String>()
        try {
            while (misses < 8) {
                if (results.isNotEmpty()) snapshotFlow {
                    val info = listState.layoutInfo
                    info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 3
                }.first { it }
                loadingMore = results.isNotEmpty()
                val raw = if (nativeOnly) {
                    val (items, sections) = viewModel.repository.getCategoryFeed(sourceTab, page, 50)
                    (items + sections.flatMap { it.items }).distinctBy { it.id }
                } else {
                    val channels = if (sourceTab == -103) listOf(1, 2) else listOf(selectedChannel)
                    val apiGenre = if (sourceTab == -103) "Animation" else selectedGenre
                    channels.flatMap { channel ->
                        viewModel.loadFilterItems(channel, apiGenre, selectedCountry, selectedYear, page, selectedSort)
                    }
                }
                val fresh = raw.filter { it.id.isNotBlank() && it.id != "0" && seen.add(it.id) }
                if (fresh.isEmpty()) break
                observed = (observed + fresh).distinctBy { it.id }.takeLast(500)
                val matched = fresh.filter(::matches)
                if (matched.isNotEmpty()) {
                    val merged = results + matched
                    results = when (selectedSort) {
                        "Latest" -> merged.sortedByDescending { it.year?.toIntOrNull() ?: 0 }
                        "Rating" -> merged.sortedByDescending { it.rating?.toDoubleOrNull() ?: 0.0 }
                        else -> merged
                    }
                    misses = 0
                    loading = false
                } else misses++
                page++
                loadingMore = false
            }
        } finally {
            loading = false
            loadingMore = false
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Text("CineFlix", color = CinematicRed, fontSize = 23.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(4.dp))
            CatalogFilterRow("Genre", genres, selectedGenre) { selectedGenre = it }
            CatalogFilterRow("Country", if (sourceTab == 20) listOf("India") else countries, selectedCountry) { selectedCountry = it }
            CatalogFilterRow("Year", years, selectedYear) { selectedYear = it }
            CatalogFilterRow("Audio", audioOptions, selectedAudio) { selectedAudio = it }
            CatalogFilterRow("Sort", options(listOf("For You", "Hottest", "Latest", "Rating"), selectedSort), selectedSort) { selectedSort = it }
            if (loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CinematicRed)
            } else if (results.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No results found", color = TextSecondary, fontSize = 14.sp)
            } else LazyColumn(state = listState, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(results.chunked(3), key = { row -> row.joinToString("|") { it.id } }) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { movie ->
                            Box(Modifier.weight(1f)) { MovieGridItem(movie, modifier = Modifier.fillMaxWidth()) { onSelectSubject(movie) } }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (loadingMore) item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = CinematicRed, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogFilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(6.dp), color = if (selected) Color.White else Color.Transparent) {
        Box(Modifier.height(34.dp).padding(horizontal = 13.dp), contentAlignment = Alignment.Center) {
            Text(label, color = if (selected) Color.Black else Color(0xFFCCCCCC), fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
        }
    }
}

@Composable
private fun CatalogFilterRow(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    val rowState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(selected, options) {
        val index = options.indexOfFirst { it.equals(selected, true) }
        if (index >= 0 && rowState.layoutInfo.visibleItemsInfo.none { it.index == index }) rowState.scrollToItem(index)
    }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.width(76.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        LazyRow(state = rowState, modifier = Modifier.weight(1f), contentPadding = PaddingValues(end = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(options) { option -> CatalogFilterPill(option, option.equals(selected, true)) { onSelect(option) } }
        }
    }
}

@Composable
fun MovieBoxCollectionSheet(
    id: String,
    kind: String,
    title: String,
    fallbackBanner: String,
    viewModel: MovieViewModel,
    onSelectSubject: (MovieSubject) -> Unit,
    onDismiss: () -> Unit
) {
    var detail by remember { mutableStateOf<CollectionDetail?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    val context = LocalContext.current

    LaunchedEffect(id, kind) {
        isLoading = true
        detail = viewModel.loadCollectionDetail(id, kind, title, fallbackBanner)
        isLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianDark)
                .statusBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .background(ObsidianCard)
            ) {
                val banner = detail?.bannerUrl?.takeIf { it.isNotBlank() } ?: fallbackBanner
                if (banner.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(banner).crossfade(100).build(),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(0.35f), ObsidianDark)))
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text(
                    text = englishUiText(detail?.title ?: title, "Collection"),
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.align(Alignment.BottomStart).padding(16.dp)
                )
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CinematicRed)
                }
            } else {
                val itemsList = detail?.items ?: emptyList()
                if (itemsList.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No items in this collection", color = TextSecondary, fontSize = 14.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(itemsList, key = { _, it -> it.id }) { idx, movie ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ObsidianCard)
                                    .clickable { onSelectSubject(movie) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(92.dp)
                                        .height(126.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(movie.poster).crossfade(100).build(),
                                        contentDescription = movie.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    PosterAudioBadges(movie, Modifier.align(Alignment.TopEnd), compact = true)
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .background(if (idx < 3) CinematicRed else Color.Black.copy(0.7f), RoundedCornerShape(bottomEnd = 8.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (idx < 3) "TOP 0${idx + 1}" else "${idx + 1}".padStart(2, '0'),
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = movie.englishUiTitle(),
                                            color = Color.White,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (!movie.rating.isNullOrBlank()) {
                                            Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(movie.rating, color = Color(0xFFFBBF24), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (movie.description.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = movie.englishUiDescription(),
                                            color = TextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFF10B981))
                                            .padding(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Play", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MovieBoxStaffSheet(
    staffId: String,
    fallbackName: String,
    fallbackAvatar: String,
    viewModel: MovieViewModel,
    onSelectSubject: (MovieSubject) -> Unit,
    onDismiss: () -> Unit
) {
    var profile by remember { mutableStateOf<StaffProfile?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    val context = LocalContext.current

    LaunchedEffect(staffId) {
        isLoading = true
        profile = viewModel.loadStaffProfile(staffId, fallbackName, fallbackAvatar)
        isLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianDark)
                .statusBarsPadding()
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .background(ObsidianCard)
                ) {
                    val av = profile?.avatar?.takeIf { it.isNotBlank() } ?: fallbackAvatar
                    if (av.isNotBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(av).crossfade(100).build(),
                            contentDescription = fallbackName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(listOf(Color.Black.copy(0.3f), ObsidianDark)))
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column(modifier = Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                        Text(
                            text = englishUiText(profile?.name ?: fallbackName, "Cast member"),
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = profile?.role?.ifBlank { "Actor" } ?: "Actor",
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            if (isLoading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = CinematicRed)
                    }
                }
            } else {
                val p = profile
                if (p != null && p.bio.isNotBlank()) {
                    item {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text("Info", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(p.bio, color = TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                    }
                }
                val filmography = p?.filmography ?: emptyList()
                item {
                    Text(
                        text = "Filmography (${filmography.size})",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
                items(filmography.chunked(3)) { rowItems ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { movie ->
                            Box(modifier = Modifier.weight(1f)) {
                                MovieGridItem(movie, modifier = Modifier.fillMaxWidth()) {
                                    onSelectSubject(movie)
                                }
                            }
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
