package com.example.ui.screens

import com.example.data.model.englishUiText
import com.example.data.model.englishUiTitle
import com.example.data.model.englishUiDescription

import com.example.ui.components.PosterAudioBadges
import com.example.ui.components.MovieGridItem
import com.example.ui.components.RankedMovieGridItem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.saveable.rememberSaveable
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
    onItemClick: (MovieSubject) -> Unit,
    rankingViewModel: MovieViewModel? = null,
    sourceTab: Int = 0,
    onOpenRanking: ((CategorySection) -> Unit)? = null
) {
    val context = LocalContext.current
    val tabs = if (rankingViewModel != null && sourceTab != 9) section.rankingTabs else emptyList()
    val firstTabId = tabs.firstOrNull()?.rankingListId.orEmpty()
    var selectedRankId by rememberSaveable(section.title, section.deepLink, firstTabId) { mutableStateOf(firstTabId) }
    val activeRankTab = tabs.firstOrNull { it.rankingListId == selectedRankId } ?: tabs.firstOrNull()
    val activeRankId = activeRankTab?.rankingListId.orEmpty()
    val rankCache = remember(section.title, section.deepLink, sourceTab, firstTabId) { mutableStateMapOf<String, List<MovieSubject>>() }
    var retryRank by remember { mutableIntStateOf(0) }
    var rankLoading by remember { mutableStateOf(false) }
    var rankFailed by remember { mutableStateOf(false) }
    val selectedRankingSection = activeRankTab?.let { tab ->
        section.copy(
            title = tab.name,
            type = "RANKING",
            items = if (activeRankId == firstTabId) section.items else rankCache[activeRankId].orEmpty(),
            deepLink = "cineflix://ranking?tabId=$sourceTab&rankingListId=${tab.rankingListId}",
            rankingListId = tab.rankingListId,
            cardShape = "RANKED",
            rankingTabs = emptyList()
        )
    }
    LaunchedEffect(activeRankId, retryRank, sourceTab) {
        rankFailed = false
        rankLoading = false
        if (activeRankId.isBlank() || activeRankId == firstTabId || rankCache.containsKey(activeRankId)) return@LaunchedEffect
        val target = selectedRankingSection ?: return@LaunchedEffect
        val vm = rankingViewModel ?: return@LaunchedEffect
        rankLoading = true
        try {
            val fetched = vm.getRankingListForSection(target.copy(items = emptyList()))
                .filterNot { it.isNigeriaCatalogTitle() }
                .distinctBy { it.id }
            rankCache[activeRankId] = fetched
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            rankFailed = true
        } finally {
            rankLoading = false
        }
    }
    val openActiveShelf: () -> Unit = {
        if (selectedRankingSection != null && onOpenRanking != null) onOpenRanking(selectedRankingSection)
        else onSeeAll()
    }
    val isRankedShelf = section.type.contains("RANKING", true) ||
        section.type.contains("TRENDING", true) ||
        section.title.contains("Trending", true) ||
        section.title.trim().equals("Top Movies", true) ||
        section.title.trim().equals("Top Series", true) ||
        section.title.trim().equals("Top TV Series", true)
    val shape = if (tabs.isNotEmpty()) "RANKED"
        else if (section.cardShape.equals("CHIP", true) || section.items.all { it.itemType.equals("FILTER", true) }) "CHIP"
        else if (isRankedShelf && section.cardShape.equals("PORTRAIT", true)) "RANKED"
        else section.cardShape.uppercase()
    val showHeader = (index > 0 || shape == "CHIP" || shape == "STAR" || shape == "SQUARE" || shape == "WIDE" || shape == "TALL_CARD") && section.title.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (index == 0) 5.dp else 13.dp)
    ) {
        if (showHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = englishUiText(section.title, "Category"),
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (shape in setOf("PORTRAIT", "RANKED", "CHIP", "WIDE", "SQUARE", "TALL_CARD")) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = openActiveShelf)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "All",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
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

        if (tabs.size > 1) {
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(tabs, key = { it.rankingListId }) { tab ->
                    CompactCategoryChip(englishUiText(tab.name, "Category"), tab.rankingListId == activeRankId) {
                        selectedRankId = tab.rankingListId
                    }
                }
            }
        }
        val displayedItems = if (activeRankId.isNotBlank() && activeRankId != firstTabId) rankCache[activeRankId].orEmpty() else section.items
        val uniqueItems = displayedItems.distinctBy { it.id.ifBlank { it.name + "|" + it.deepLink } }
        if (uniqueItems.isEmpty() && activeRankId.isNotBlank()) {
            Box(Modifier.fillMaxWidth().height(165.dp), contentAlignment = Alignment.Center) {
                if (rankLoading || (!rankFailed && !rankCache.containsKey(activeRankId))) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    TextButton(onClick = { rankCache.remove(activeRankId); retryRank++ }) {
                        Text("No titles available · Retry", color = TextSecondary)
                    }
                }
            }
        }
        val shelfState = rememberLazyListState()
        LaunchedEffect(activeRankId) { if (uniqueItems.isNotEmpty()) shelfState.scrollToItem(0) }
        LazyRow(
            state = shelfState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(if (shape == "CHIP") 10.dp else 12.dp)
        ) {
            when (shape) {
                "CHIP" -> {
                    items(uniqueItems, key = { it.id }) { item ->
                        val isAllChip = item.name.equals("All", ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .width(if (isAllChip) 54.dp else 88.dp)
                                .height(54.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianCard)
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                .clickable { onItemClick(item) },
                            contentAlignment = if (isAllChip) Alignment.Center else Alignment.BottomStart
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
                                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.88f))))
                                )
                            }
                            Text(
                                text = englishUiText(item.name, "Title"),
                                color = Color.White,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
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
                    itemsIndexed(uniqueItems, key = { index, movie -> "${movie.id}:$index" }) { rankIdx, movie ->
                        RankedMovieGridItem(movie, rank = rankIdx + 1) { onItemClick(movie) }
                    }
                }

                else -> {
                    items(uniqueItems, key = { it.id }) { movie ->
                        MovieGridItem(movie) { onItemClick(movie) }
                    }
                }
            }
            // Open the same full-section destination as the header's All action.
            if (uniqueItems.isNotEmpty() && section.title.isNotBlank() &&
                shape in setOf("PORTRAIT", "RANKED", "WIDE", "SQUARE", "TALL_CARD")) {
                item(key = "cineflix:more:${section.title}:${section.deepLink}") {
                    val cardWidth = when (shape) {
                        "WIDE" -> 220.dp
                        "SQUARE" -> 132.dp
                        "TALL_CARD" -> 106.dp
                        else -> 110.dp
                    }
                    val cardHeight = when (shape) {
                        "WIDE" -> 114.dp
                        "SQUARE" -> 132.dp
                        "TALL_CARD" -> 138.dp
                        else -> 165.dp
                    }
                    Surface(
                        onClick = openActiveShelf,
                        modifier = Modifier.width(cardWidth).height(cardHeight),
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF1A1A1A),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier.size(38.dp)
                                    .clip(RoundedCornerShape(19.dp))
                                    .background(Color.White.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.ChevronRight, contentDescription = null,
                                    tint = Color.White, modifier = Modifier.size(24.dp))
                            }
                            Spacer(Modifier.height(9.dp))
                            Text("More", color = Color.White, fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold)
                        }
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
    onDismiss: () -> Unit
) {
    var selectedChannel by remember { mutableIntStateOf(initialChannelId) }
    var selectedGenre by remember { mutableStateOf(initialGenre.ifBlank { "All" }) }
    var selectedCountry by remember { mutableStateOf(if (sourceTab == 20) "India" else initialCountry.ifBlank { "All" }) }
    var selectedYear by remember { mutableStateOf("All") }
    var selectedLanguage by remember { mutableStateOf("All") }
    var selectedSort by remember { mutableStateOf("For You") }
    var showMoreFilters by remember { mutableStateOf(false) }
    var draftLanguage by remember { mutableStateOf("All") }
    var draftSort by remember { mutableStateOf("For You") }
    val languages = listOf("All", "Hindi", "English", "Japanese", "Bangla", "Korean", "Chinese")
    fun matches(movie: MovieSubject): Boolean {
        val tab = if (sourceTab != 0) sourceTab else when (selectedChannel) { 1 -> 2; 2 -> 5; 1006 -> 8; else -> 0 }
        val audio = listOfNotNull(movie.originalLanguage) + movie.dubs + movie.resourceDetectors.map { it.name }
        val langCodes = when (selectedLanguage) { "Hindi" -> setOf("hi", "hin"); "English" -> setOf("en", "eng"); "Japanese" -> setOf("ja", "jpn"); "Bangla" -> setOf("bn", "ben", "bengali"); "Korean" -> setOf("ko", "kor"); "Chinese" -> setOf("zh", "zho", "chi", "mandarin"); else -> emptySet() }
        return !movie.isNigeriaCatalogTitle() && (movie.matchesCineflixTab(tab) || (tab == 8 && selectedChannel == 1006 && movie.genres.isEmpty() && movie.itemType.equals("SUBJECT", true))) && (selectedGenre == "All" || movie.genres.isEmpty() || movie.genres.any { englishCatalogLabel(it).equals(selectedGenre, true) }) && (selectedLanguage == "All" || audio.any { label -> label.contains(selectedLanguage, true) || label.lowercase(java.util.Locale.ROOT).substringBefore('-') in langCodes })
    }
    var results by remember { mutableStateOf<List<MovieSubject>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var currentPage by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(true) }
    var activeDropdown by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    val genres = remember {
        listOf("All", "Action", "Adventure", "Animation", "Comedy", "Crime", "Drama", "Fantasy", "Horror", "Mystery", "Romance", "Sci-Fi", "Thriller")
    }
    val countries = remember {
        listOf("All", "United States", "United Kingdom", "France", "Japan", "China", "Korea", "India", "Bangladesh", "Thailand", "Turkey", "Other")
    }
    val years = remember {
        listOf("All", "2026", "2025", "2024", "2023", "2022", "2021", "2020", "2010s", "2000s", "1990s", "1980s")
    }

    LaunchedEffect(selectedChannel, selectedGenre, selectedCountry, selectedYear, selectedLanguage) {
        isLoading = true
        isLoadingMore = false
        currentPage = 0
        results = emptyList()
        hasMore = true
        var emptyMatches = 0
        val seen = mutableSetOf<String>()
        try {
            while (hasMore) {
                if (results.isNotEmpty()) {
                    snapshotFlow {
                        val info = listState.layoutInfo
                        info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 2
                    }.first { it }
                }
                isLoadingMore = results.isNotEmpty()
                val page = currentPage + 1
                val channels = if (sourceTab == -103) listOf(1, 2) else listOf(selectedChannel)
                val apiGenre = when {
                    sourceTab == -103 && selectedGenre == "All" -> "Animation"
                    else -> selectedGenre
                }
                val raw = channels.flatMap { channel ->
                    viewModel.loadFilterItems(channel, apiGenre, selectedCountry, selectedYear, page)
                }.filter { it.id.isNotBlank() && it.id != "0" }
                val fresh = raw.filter { seen.add(it.id) }
                val matched = fresh.filter(::matches)
                currentPage = page
                if (matched.isNotEmpty()) {
                    results = results + matched
                    emptyMatches = 0
                    isLoading = false
                } else emptyMatches++
                // A filtered-out page is not the end of the API feed; cap consecutive misses.
                hasMore = fresh.isNotEmpty() && emptyMatches < 8
                isLoadingMore = false
            }
        } finally {
            isLoading = false
            isLoadingMore = false
        }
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text(
                    text = when (sourceTab) { 2 -> "Movie"; 5 -> "Series"; 8 -> "Anime"; 20 -> "Indian"; 18 -> "Asian"; 19 -> "Western"; -103 -> "Animation"; else -> "Filter" },
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                (if (sourceTab == 0) listOf(1 to "Movie", 1006 to "Anime", 2 to "TV") else emptyList()).forEach { (chId, label) ->
                    val isSel = selectedChannel == chId
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(IntrinsicSize.Max).clickable {
                            selectedChannel = chId
                            if (chId == 1006) selectedGenre = "All"
                        }
                    ) {
                        Text(
                            text = label,
                            color = if (isSel) Color.White else TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.5.dp)
                                .background(if (isSel) Color.White else Color.Transparent, RoundedCornerShape(1.dp))
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                run {
                    FilterDropdownChip(
                        label = if (selectedGenre == "All") "Genre" else selectedGenre,
                        active = selectedGenre != "All",
                        onClick = { activeDropdown = "genre" }
                    )
                }
                if (sourceTab != 20) FilterDropdownChip(
                    label = if (selectedCountry == "All") "Country" else selectedCountry,
                    active = selectedCountry != "All",
                    onClick = { activeDropdown = "country" }
                )
                FilterDropdownChip(
                    label = if (selectedYear == "All") "Year" else selectedYear,
                    active = selectedYear != "All",
                    onClick = { activeDropdown = "year" }
                )
                FilterDropdownChip(label = if (selectedLanguage == "All") "Language" else selectedLanguage, active = selectedLanguage != "All", onClick = { activeDropdown = "language" })
                FilterDropdownChip(label = "More Filters", active = selectedSort != "For You", onClick = {
                    draftLanguage = selectedLanguage; draftSort = selectedSort; showMoreFilters = true
                })
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CinematicRed)
                }
            } else if (results.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No results found", color = TextSecondary, fontSize = 14.sp)
                }
            } else {
                val displayed = when (selectedSort) {
                    "Latest" -> results.sortedByDescending { it.year?.toIntOrNull() ?: 0 }
                    "Rating" -> results.sortedByDescending { it.rating?.toDoubleOrNull() ?: 0.0 }
                    else -> results
                }
                val chunked = displayed.chunked(3)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(chunked) { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                    if (isLoadingMore) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = CinematicRed, modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                }
            }
        }

        if (showMoreFilters) {
            CineflixAlertDialog(
                onDismissRequest = { showMoreFilters = false },
                title = { Text("More Filters", color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Sort loaded results", color = TextSecondary, fontSize = 12.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf("For You", "Latest", "Rating")) { option ->
                                FilterChip(selected = draftSort == option, onClick = { draftSort = option }, label = { Text(option) })
                            }
                        }
                        Text("Language", color = TextSecondary, fontSize = 12.sp)
                        languages.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { option ->
                                    FilterChip(selected = draftLanguage == option, onClick = { draftLanguage = option }, label = { Text(option) })
                                }
                            }
                        }
                    }
                },
                dismissButton = { TextButton(onClick = { draftLanguage = "All"; draftSort = "For You" }) { Text("Reset") } },
                confirmButton = { TextButton(onClick = {
                    selectedLanguage = draftLanguage; selectedSort = draftSort; showMoreFilters = false
                }) { Text("Confirm") } }
            )
        }
        if (activeDropdown != null) {
            val (title, opts, current) = when (activeDropdown) {
                "genre" -> Triple("Genre", genres, selectedGenre)
                "country" -> Triple("Country", countries, selectedCountry)
                "language" -> Triple("Language", languages, selectedLanguage)
                else -> Triple("Year", years, selectedYear)
            }
            CineflixAlertDialog(
                onDismissRequest = { activeDropdown = null },
                title = { Text(title, color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(opts) { opt ->
                            val isSel = opt == current
                            Text(
                                text = englishUiText(opt),
                                color = if (isSel) Color.White else Color(0xFFAAAAAA),
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 15.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        when (activeDropdown) {
                                            "genre" -> selectedGenre = opt
                                            "country" -> selectedCountry = opt
                                            "language" -> selectedLanguage = opt
                                            "year" -> selectedYear = opt
                                        }
                                        activeDropdown = null
                                    }
                                    .padding(vertical = 10.dp)
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDropdown = null }) {
                        Text("Close", color = TextSecondary)
                    }
                }
            )
        }
    }
}

@Composable
internal fun CompactCategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(5.dp))
            .background(if (selected) Color.White.copy(alpha = 0.10f) else Color.Transparent)
            .border(0.75.dp, if (selected) Color.White.copy(alpha = 0.42f) else Color.Transparent, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) Color.White else TextSecondary,
            fontSize = 11.sp, lineHeight = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

@Composable
private fun FilterDropdownChip(label: String, active: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) Color.White.copy(alpha = 0.10f) else Color.Transparent)
            .border(0.75.dp, if (active) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = englishUiText(label), color = if (active) Color.White else TextSecondary,
            fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(modifier = Modifier.width(2.dp))
        Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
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
