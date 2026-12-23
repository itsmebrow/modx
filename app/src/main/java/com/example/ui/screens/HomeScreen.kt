package com.example.ui.screens

import com.example.data.model.englishUiText
import com.example.data.model.englishUiTitle
import com.example.data.model.englishUiDescription

import com.example.ui.components.PosterAudioBadges

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.material.icons.filled.WifiOff
import kotlinx.coroutines.launch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.collect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.example.data.network.OttPlatform
import com.example.data.network.TmdbOttService
import com.example.data.model.CategorySection
import com.example.data.model.MovieSubject
import com.example.data.model.englishCatalogLabel
import com.example.data.model.englishCountryLabel
import com.example.data.model.matchesCineflixTab
import com.example.data.model.isNigeriaCatalogTitle
import com.example.data.model.isAudioLanguageCategory
import com.example.data.model.matchesAudioLanguageCategory
import com.example.data.model.isNigeriaCatalogLabel
import com.example.data.model.RankingCategory
import com.example.ui.components.DashboardShimmerScreen
import com.example.ui.components.MovieGridItem
import com.example.ui.theme.*
import com.example.ui.viewmodel.MovieViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    viewModel: MovieViewModel,
    onSearch: () -> Unit = {},
    onLiveTv: () -> Unit = {},
    onChromeHidden: (Boolean) -> Unit = {},
    bottomChromePadding: Dp = 0.dp
) {
    var chromeHidden by remember { mutableStateOf(false) }
    var heroScrollOffsetPx by remember { mutableIntStateOf(0) }
    var heroHeaderVisible by remember { mutableStateOf(false) }
    var heroHeaderColor by remember { mutableStateOf(Color.Black) }
    var heroArtwork by remember { mutableStateOf<String?>(null) }
    val headerFadeDistance = with(androidx.compose.ui.platform.LocalDensity.current) { 100.dp.toPx() }
    val ambientAlpha by remember(headerFadeDistance) { derivedStateOf {
        if (heroHeaderVisible && heroArtwork != null) (1f - heroScrollOffsetPx / headerFadeDistance).coerceIn(0f, 1f) else 0f
    } }
    val homeContext = LocalContext.current
    val lowRam = remember(homeContext) {
        val am = homeContext.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        am?.let { it.isLowRamDevice || it.memoryClass <= 128 } ?: true
    }
    val latestChromeCallback by rememberUpdatedState(onChromeHidden)
    val categoryBarState = rememberLazyListState()
    val setChromeHidden: (Boolean) -> Unit = { hidden ->
        if (chromeHidden != hidden) {
            chromeHidden = hidden
            latestChromeCallback(hidden)
        }
    }
    DisposableEffect(Unit) {
        onDispose { latestChromeCallback(false) }
    }
    val rawTrending by viewModel.trendingMovies.collectAsState()
    val trending = remember(rawTrending) { rawTrending.filterNot { it.isNigeriaCatalogTitle() } }
    var showNotifications by remember { mutableStateOf(false) }
    val rawCategoryMovies by viewModel.categoryMovies.collectAsState()
    val rawCategorySections by viewModel.categorySections.collectAsState()
    val languageCategory = viewModel.selectedCategoryTab
    val strictLanguageTab = viewModel.isMovieBox && isAudioLanguageCategory(languageCategory)
    val categoryMovies = remember(rawCategoryMovies, languageCategory, strictLanguageTab) {
        rawCategoryMovies.filter { !it.isNigeriaCatalogTitle() && (!viewModel.isMovieBox || languageCategory !in setOf(2, 5) || it.matchesCineflixTab(languageCategory)) && (!strictLanguageTab || it.matchesAudioLanguageCategory(languageCategory)) }
    }
    val categorySections = remember(rawCategorySections, languageCategory, strictLanguageTab) {
        rawCategorySections.filterNot { isNigeriaCatalogLabel(it.title) || (viewModel.isMovieBox && (it.title.contains("Short TV", true) || it.title.contains("Short Drama", true) || it.deepLink.contains("tabId=13") || it.deepLink.contains("/short-tv"))) }.map { section ->
            section.copy(items = section.items.filter { !it.isNigeriaCatalogTitle() && (!strictLanguageTab || it.matchesAudioLanguageCategory(languageCategory)) && (!viewModel.isMovieBox || languageCategory !in setOf(2, 5) || section.cardShape.equals("CHIP", true) || it.itemType.uppercase() in setOf("FILTER", "STAFF", "COLLECTION") || it.matchesCineflixTab(languageCategory)) }.map { if (section.cardShape.equals("CHIP", true) || it.itemType.equals("FILTER", true)) it.copy(name = englishCatalogLabel(it.name)) else it })
        }.filter { it.items.isNotEmpty() }
    }
    val categories by viewModel.activeCategories.collectAsState()
    val history by viewModel.historyList.collectAsState()
    var specialTab by rememberSaveable(viewModel.activeProvider) { mutableStateOf<Int?>(null) }
    LaunchedEffect(specialTab, viewModel.isMovieBox) {
        // Migrate the formerly synthetic Movie tab to the provider-native feed.
        if (viewModel.isMovieBox && specialTab == -101) {
            specialTab = null
            viewModel.loadCategoryList(2)
        }
    }
    var confirmAdult by remember { mutableStateOf(false) }
    val specialCache = remember(viewModel.activeProvider) { mutableStateMapOf<Int, CineflixCategoryPage>() }
    val displayCategories = remember(categories, viewModel.isMovieBox) {
        val ordered = if (viewModel.isMovieBox) listOf(
            0 to "Home", 2 to "Movie", 20 to "Indian", 18 to "Asian",
            8 to "Anime", 19 to "Western", 5 to "Series",
            -103 to "Animation", 23 to "Kids Movies"
        ) else emptyList()
        val combined = (ordered + categories).distinctBy { it.first }
            .map { (id, name) -> id to englishCatalogLabel(name) }
            .distinctBy { it.second.lowercase(java.util.Locale.ROOT) }
        if (viewModel.isMovieBox) combined.filterNot { it.first in setOf(9, 13, 28, 15, 22, -102) || it.second.trim().equals("Drama", true) || it.second.trim().equals("Short TV", true) } + (9 to "18+")
        else combined
    }
    val selectedTab = specialTab ?: viewModel.selectedCategoryTab
    val isHomeTab = selectedTab == 0
    BackHandler(enabled = specialTab != null) { specialTab = null }
    if (confirmAdult) {
        AdultPinDialog(manage = false, onDismiss = { confirmAdult = false }, onSuccess = {
            confirmAdult = false
            specialTab = null
            viewModel.unlockAdultCategory()
        })
    }
    val scrollStates = rememberSaveableStateHolder()
    val catalogMovies = remember(categoryMovies, categorySections, isHomeTab, strictLanguageTab) {
        val shelves = categorySections.filter { section ->
            !section.type.contains("BANNER", true) && !section.type.contains("SPOTLIGHT", true) &&
            section.cardShape.uppercase() !in setOf("CHIP", "STAR", "SQUARE", "WIDE", "TALL_CARD")
        }.flatMap { it.items }
        val candidates = (categoryMovies + if (isHomeTab) emptyList() else shelves)
            .filter { it.id.isNotBlank() && it.id != "0" && it.itemType.uppercase() !in setOf("FILTER", "STAFF", "COLLECTION") }.distinctBy { it.id }
        val shelfIds = shelves.map { it.id }.toHashSet()
        // Titles already shown in native shelves need not be repeated in the grid.
        if (strictLanguageTab) (categoryMovies + categorySections.flatMap { it.items }).filter { it.id.isNotBlank() && it.id != "0" }.distinctBy { it.id }
        else candidates.filter { it.id !in shelfIds }
    }
    LaunchedEffect(categories) {
        if (categories.isNotEmpty() && categories.none { it.first == viewModel.selectedCategoryTab }) {
            viewModel.loadCategoryList(categories.first().first)
        }
    }

    var selectedCatalogSection by remember { mutableStateOf<CategorySection?>(null) }
    var filterSheetConfig by remember { mutableStateOf<Triple<Int, String, String>?>(null) }
    var filterSourceTab by remember { mutableIntStateOf(0) }
    var filterInitialYear by remember { mutableStateOf("All") }
    var filterInitialAudio by remember { mutableStateOf("All") }
    var filterInitialSort by remember { mutableStateOf("For You") }
    fun openCategoryFilters(tab: Int) {
        filterSourceTab = tab
        filterInitialYear = "All"
        filterInitialAudio = when (tab) { 15 -> "Hindi"; 22 -> "Bangla"; else -> "All" }
        filterInitialSort = "For You"
        filterSheetConfig = Triple(when (tab) { 8 -> 1006; 5 -> 2; 2, -103, 23 -> 1; else -> 0 },
            if (tab == -103) "Animation" else "All", if (tab == 20) "India" else "All")
    }
    var selectedCollectionItem by remember { mutableStateOf<Pair<CategorySection, MovieSubject>?>(null) }
    var selectedStaffItem by remember { mutableStateOf<MovieSubject?>(null) }
    var selectedOttPlatform by remember { mutableStateOf<OttPlatform?>(null) }

    val validSections = remember(categorySections, strictLanguageTab, isHomeTab, selectedTab) {
        if (strictLanguageTab) emptyList() else categorySections.filter { sec ->
            sec.items.isNotEmpty() && !sec.cardShape.equals("CHIP", true) && !sec.items.all { it.itemType.equals("FILTER", true) } &&
            !sec.type.contains("BANNER", ignoreCase = true) &&
            !sec.title.contains("Banner", ignoreCase = true) &&
            (selectedTab == 8 || !sec.type.contains("SPOTLIGHT", ignoreCase = true)) &&
            (selectedTab == 8 || !sec.title.contains("Spotlight", ignoreCase = true)) &&
            (!isHomeTab || !sec.title.contains("Short", ignoreCase = true)) &&
            !sec.title.contains("Join Us", ignoreCase = true) &&
            !sec.title.contains("Watch on TV", ignoreCase = true) &&
            !sec.title.contains("Get Free Premium", ignoreCase = true) &&
            !sec.title.contains("Diwali", ignoreCase = true) &&
            !sec.title.contains("Offer", ignoreCase = true) &&
            !sec.type.contains("SINGLE_IMAGE", ignoreCase = true)
        }
    }

    // Keep the real catalog shelves from Trending Now onward on Home only.
    val homeSections = remember(validSections, trending) {
        val splitTrending = { sections: List<CategorySection> -> splitMixedTrendingShelf(sections) }
        val exactTrending = validSections.indexOfFirst {
            it.title.trim().equals("Trending Now", ignoreCase = true)
        }
        val trendingIndex = if (exactTrending >= 0) exactTrending else validSections.indexOfFirst {
            it.title.contains("trending", ignoreCase = true) ||
                it.type.equals("TRENDING", ignoreCase = true)
        }
        if (trendingIndex >= 0) {
            splitTrending(validSections.drop(trendingIndex))
        } else {
            // Some providers do not label their trending shelf; use their existing
            // trending feed and keep regular catalog shelves, not shortcut chips.
            val catalog = validSections.filter {
                it.cardShape.uppercase() !in setOf("CHIP", "STAR", "SQUARE", "WIDE", "TALL_CARD")
            }
            val trendingItems = trending.filter { it.id.isNotBlank() && it.id != "0" }.distinctBy { it.id }
            if (trendingItems.isNotEmpty()) splitTrending(listOf(CategorySection("Trending Now", "TRENDING", trendingItems)) + catalog)
            else catalog
        }
    }

    // Only use artwork from the selected category, never Home's global trending feed.
    val bannerMovies = remember(categorySections, categoryMovies, validSections, selectedTab) {
        val nativeBanners = categorySections.filter {
            it.type.contains("BANNER", true) || it.title.contains("Banner", true) ||
                it.type.contains("SPOTLIGHT", true) || it.title.contains("Spotlight", true)
        }.flatMap { it.items }
        val shelfTitles = validSections.filter {
            it.cardShape.uppercase() !in setOf("CHIP", "STAR")
        }.flatMap { it.items }
        selectCategoryHeroMovies(nativeBanners, categoryMovies, shelfTitles)
    }

    if (showNotifications) {
        CineflixNotificationDialog(onDismiss = { showNotifications = false })
    }

    val categoryPadding = if (displayCategories.size > 1) 44.dp else 0.dp
    if (selectedCatalogSection != null) {
        Box(Modifier.fillMaxSize().padding(bottom = bottomChromePadding)) {
        AllCatalogScreen(
            section = selectedCatalogSection,
            viewModel = viewModel,
            onBack = { selectedCatalogSection = null }
        )
        }
    } else if (selectedOttPlatform != null) {
        Box(Modifier.fillMaxSize().padding(bottom = bottomChromePadding)) {
        OttHubScreen(
            platform = selectedOttPlatform!!,
            viewModel = viewModel,
            onBack = { selectedOttPlatform = null }
        )
        }
    } else {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).clipToBounds()) {
            if (heroArtwork != null && heroHeaderVisible) {
                val ambientContext = LocalContext.current
                val ambientRequest = remember(heroArtwork, ambientContext) {
                    coil.request.ImageRequest.Builder(ambientContext).data(heroArtwork).size(64, 64).crossfade(false).build()
                }
                val ambientHeight = 92.dp + (maxWidth * 0.56f).coerceIn(190.dp, 330.dp)
                Box(Modifier.fillMaxWidth().height(ambientHeight)
                    .graphicsLayer {
                        translationY = -heroScrollOffsetPx.toFloat()
                        alpha = ambientAlpha
                        clip = true
                    }) {
                    AsyncImage(model = ambientRequest, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().blur(if (lowRam) 10.dp else 16.dp))
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                        0f to Color(0x80000000), .45f to Color(0x45000000), .72f to Color(0x99000000), 1f to Color.Black
                    )))
                }
            }
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().drawBehind { drawRect(Color.Black.copy(alpha = 1f - ambientAlpha)) }.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White)) { append("Cine") }
                        withStyle(SpanStyle(color = CinematicRed)) { append("Flix") }
                    },
                    fontSize = 20.sp, fontWeight = FontWeight.Black,
                    letterSpacing = (-0.8).sp
                )
                Spacer(Modifier.width(10.dp))
                Row(
                    modifier = Modifier.weight(1f).height(34.dp)
                        .clip(RoundedCornerShape(18.dp)).background(Color(0xFF202020))
                        .clickable(onClick = onSearch).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Search, contentDescription = "Search", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    RotatingTrendingSearchHint(trending, Modifier.weight(1f))
                }
                IconButton(onClick = { showNotifications = true }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.NotificationsNone, contentDescription = "Notifications", tint = Color.White, modifier = Modifier.size(25.dp))
                }
                IconButton(onClick = onLiveTv, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.LiveTv, contentDescription = "Live TV", tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }
            // Overlay chrome: showing or hiding the category bar must not remeasure the feed.
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            if (specialTab != null) {
                val tab = specialTab!!
                Box(Modifier.fillMaxSize().padding(top = categoryPadding).clipToBounds()) {
                    scrollStates.SaveableStateProvider("${viewModel.activeProvider}_special_$tab") {
                        CineflixFilteredCategory(
                            tab = tab, viewModel = viewModel,
                            cached = specialCache[tab],
                            onOpenFilter = { genre -> openCategoryFilters(tab); filterSheetConfig = Triple(1, if (genre == "All") "Animation" else genre, "All") },
                            onCache = { specialCache[tab] = it },
                            onChromeHidden = setChromeHidden,
                            contentPadding = PaddingValues(bottom = bottomChromePadding)
                        )
                    }
                }
            } else if ((viewModel.isDashboardLoading || viewModel.isCategoryLoading) && bannerMovies.isEmpty() && validSections.isEmpty() && categoryMovies.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(top = categoryPadding, bottom = bottomChromePadding)) { DashboardShimmerScreen() }
            } else {
                scrollStates.SaveableStateProvider("${viewModel.activeProvider}_${viewModel.selectedCategoryTab}") {
                    val listState = rememberLazyListState()
                    ObserveHomeChrome(listState, setChromeHidden)
                    val headerThresholdPx = headerFadeDistance.toInt()
                    LaunchedEffect(listState, bannerMovies.isNotEmpty(), headerThresholdPx) {
                        snapshotFlow {
                            if (bannerMovies.isNotEmpty() && listState.firstVisibleItemIndex == 0)
                                listState.firstVisibleItemScrollOffset.coerceIn(0, headerThresholdPx)
                            else headerThresholdPx
                        }.distinctUntilChanged().collect { offset ->
                            heroScrollOffsetPx = offset
                            heroHeaderVisible = offset < headerThresholdPx
                        }
                    }
                    DisposableEffect(listState) { onDispose { heroHeaderVisible = false; heroScrollOffsetPx = 0 } }
                    val nearEnd by remember(listState) { derivedStateOf {
                        val info = listState.layoutInfo
                        info.totalItemsCount > 0 &&
                            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 5
                    } }
                    LaunchedEffect(nearEnd, viewModel.isFeedLoadingMore, viewModel.canFeedLoadMore, viewModel.isCategoryLoading) {
                        if (nearEnd && viewModel.canFeedLoadMore && !viewModel.isFeedLoadingMore && !viewModel.isCategoryLoading) {
                            viewModel.loadNextFeedPage()
                        }
                    }
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(top = categoryPadding).clipToBounds(),
                        contentPadding = PaddingValues(bottom = bottomChromePadding)) {
            // Every category begins with the same compact hero carousel.
            if (bannerMovies.isNotEmpty()) {
                item(key = "category_hero") {
                    CategoryHeroCarousel(bannerMovies, viewModel, listState, onHeroColor = { heroHeaderColor = it }, onHeroArtwork = { heroArtwork = it })
                }
            } else if (viewModel.isDashboardLoading || viewModel.isCategoryLoading) {
                item(key = "category_hero") { CategoryHeroPlaceholder() }
            }

            if (isHomeTab && history.isNotEmpty()) {
                item(key = "continue_watching") {
                    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        Text("Continue Watching", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(history.distinctBy { it.subjectId }.take(15)) { entry ->
                                Column(Modifier.width(146.dp).clickable {
                                    val subject = MovieSubject(id = entry.subjectId, name = entry.name, poster = entry.poster, isTvShow = entry.isTvShow)
                                    viewModel.selectSubject(subject)
                                }) {
                                    Box(Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(8.dp)).background(ObsidianCard), contentAlignment = Alignment.Center) {
                                        AsyncImage(model = entry.poster, contentDescription = entry.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
                                    }
                                    val progress = if (entry.totalTime > 0) (entry.seeTime.toFloat() / entry.totalTime.toFloat()).coerceIn(0f, 1f) else 0f
                                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp), color = Color.White, trackColor = Color(0xFF343434))
                                    Text(englishUiText(entry.name, "Title unavailable in English"), color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Category Content & Thematic Sections
            // Every native tab shows its own API sections, not only Home or empty grids.
            if (isHomeTab || validSections.isNotEmpty()) {
                val displayedSections = if (isHomeTab) homeSections else validSections
                val sectionKeys = mutableMapOf<String, Int>()
                displayedSections.forEachIndexed { index, section ->
                    val baseKey = "section:${section.title}:${section.type}:${section.deepLink}"
                    val occurrence = sectionKeys.getOrDefault(baseKey, 0)
                    sectionKeys[baseKey] = occurrence + 1
                    item(key = "$baseKey:$occurrence") {
                        MovieBoxSectionRow(
                            section = section,
                            index = index + 1,
                            onSeeAll = {
                                selectedCatalogSection = section
                            },
                            onItemClick = { clicked ->
                                val secShape = section.cardShape.uppercase()
                                val iType = clicked.itemType.uppercase()
                                val isMovieDetail = clicked.deepLink.contains("/movie/detail", ignoreCase = true)
                                val isCategoryCollection = clicked.deepLink.contains("/home/category", ignoreCase = true) ||
                                    clicked.deepLink.contains("categoryType=", ignoreCase = true)
                                when {
                                    secShape == "CHIP" || iType == "FILTER" -> {
                                        val label = englishCatalogLabel(clicked.name.trim())
                                        var chId = when (viewModel.selectedCategoryTab) {
                                            8 -> 1006
                                            5, 18, 19 -> 2
                                            2 -> 1
                                            20 -> 0
                                            else -> 1
                                        }
                                        val knownCountries = setOf("Japan", "United States", "United Kingdom", "France", "China", "Korea", "India", "Bangladesh", "Thailand", "Turkey")
                                        var country = if (label in knownCountries) label else "All"
                                        var genre = if (label != "All" && label !in knownCountries) label else "All"
                                        when {
                                            label.equals("All", ignoreCase = true) -> {
                                                genre = "All"
                                                country = "All"
                                            }
                                            label.equals("All Movies", ignoreCase = true) -> {
                                                chId = 1
                                                genre = "All"
                                                country = "All"
                                            }
                                            label.equals("All Dramas", ignoreCase = true) || label.equals("All Series", ignoreCase = true) -> {
                                                chId = 2
                                                genre = "All"
                                                country = "All"
                                            }
                                        }
                                        filterInitialYear = "All"
                                        filterInitialAudio = "All"
                                        filterInitialSort = "For You"
                                        val dl = clicked.deepLink
                                        if (dl.contains("filterType=")) {
                                            try {
                                                val ftRaw = android.net.Uri.parse(dl).getQueryParameter("filterType")
                                                if (!ftRaw.isNullOrBlank()) {
                                                    val ftJson = org.json.JSONObject(ftRaw)
                                                    val ftCountry = ftJson.optString("country", "")
                                                    val ftGenre = ftJson.optString("genre", "")
                                                    if (ftCountry.isNotBlank() && !ftCountry.equals("All", ignoreCase = true)) {
                                                        country = ftCountry
                                                    }
                                                    if (ftGenre.isNotBlank() && !ftGenre.equals("All", ignoreCase = true)) {
                                                        genre = ftGenre
                                                    }
                                                    filterInitialYear = ftJson.optString("year", "All").ifBlank { "All" }
                                                    filterInitialAudio = ftJson.optString("audio", ftJson.optString("language", "All")).ifBlank { "All" }
                                                    filterInitialSort = ftJson.optString("sort", "For You").ifBlank { "For You" }
                                                }
                                            } catch (_: Exception) {}
                                        }
                                        filterSourceTab = selectedTab
                                        if (filterSourceTab == 8) chId = 1006
                                        if (filterSourceTab == 5) chId = 2
                                        if (filterSourceTab == 2) chId = 1
                                        if (filterSourceTab == 20) {
                                            country = "India"
                                        }
                                        if (filterSourceTab == 18 || filterSourceTab == 19) chId = 2
                                        val uri = runCatching { android.net.Uri.parse(dl) }.getOrNull()
                                        uri?.getQueryParameter("year")?.takeIf { it.isNotBlank() }?.let { filterInitialYear = it }
                                        (uri?.getQueryParameter("audio") ?: uri?.getQueryParameter("language"))?.takeIf { it.isNotBlank() }?.let { filterInitialAudio = it }
                                        uri?.getQueryParameter("sort")?.takeIf { it.isNotBlank() }?.let { filterInitialSort = it }
                                        filterSheetConfig = Triple(chId, englishCatalogLabel(genre), englishCountryLabel(country).ifBlank { "All" })
                                    }
                                    secShape == "STAR" || iType == "STAFF" -> selectedStaffItem = clicked
                                    isCategoryCollection || iType == "COLLECTION" ||
                                        (!isMovieDetail && iType != "SUBJECT" && (secShape == "SQUARE" || secShape == "WIDE" || secShape == "TALL_CARD")) -> {
                                        selectedCollectionItem = section to clicked
                                    }
                                    else -> viewModel.selectSubject(clicked)
                                }
                            }
                        )
                    }
                }
            }

            val singleList = catalogMovies
            if (singleList.isNotEmpty()) {
                    if (isHomeTab || validSections.isNotEmpty()) item(key = "explore_more") {
                        Text("Explore More", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp))
                    }
                    val chunked = singleList.chunked(3)
                    items(chunked, key = { row -> "grid:" + row.joinToString("|") { it.id } }) { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { movie ->
                                Box(modifier = Modifier.weight(1f)) {
                                    MovieGridItem(movie, modifier = Modifier.fillMaxWidth()) { viewModel.selectSubject(movie) }
                                }
                            }
                            repeat(3 - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                        }
                    }
                } else if (viewModel.isCategoryLoading) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                } else if (validSections.isEmpty() && (strictLanguageTab || bannerMovies.isEmpty())) {
                    item {
                        Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WifiOff,
                                contentDescription = "Connection issue",
                                tint = TextSecondary,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (strictLanguageTab) "No confirmed audio matches" else "Unable to load feed",
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (strictLanguageTab) "Language information is missing or no matching titles were returned." else "Check your network and retry",
                                color = TextSecondary,
                                fontSize = 13.sp
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { viewModel.refreshAllTabs(forceNetwork = true) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Retry", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            if (viewModel.isFeedLoadingMore) item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            }

            // Bottom space padding
            item { Spacer(modifier = Modifier.height(12.dp)) }
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = displayCategories.size > 1,
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().zIndex(1f),
                enter = slideInVertically(animationSpec = tween(180), initialOffsetY = { -it }) + fadeIn(tween(160)),
                exit = slideOutVertically(animationSpec = tween(160), targetOffsetY = { -it }) + fadeOut(tween(140))
            ) {
                Row(Modifier.fillMaxWidth().height(44.dp).drawBehind { drawRect(Color.Black.copy(alpha = 1f - ambientAlpha)) }, verticalAlignment = Alignment.CenterVertically) {
                LazyRow(
                    state = categoryBarState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    items(displayCategories, key = { it.first }) { cat ->
                        val selected = selectedTab == cat.first
                        CineflixHomeCategoryTab(englishUiText(cat.second, "Category"), selected) {
                            if (!selected) {
                                when (cat.first) {
                                    9 -> confirmAdult = true
                                    -103 -> { viewModel.lockAdultCategory(); specialTab = cat.first }
                                    else -> {
                                        specialTab = null
                                        if (viewModel.selectedCategoryTab != cat.first) viewModel.loadCategoryList(cat.first)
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
    }

    selectedCollectionItem?.let { (sec, item) ->
        val rawId = Regex("""[?&](?:id|opId|playlistId|rankingListId|categoryType)=([^&]+)""")
            .find(item.deepLink)?.groupValues?.getOrNull(1)
            ?: item.id.ifBlank { sec.rankingListId }
        val kind = when {
            item.deepLink.contains("ranking", ignoreCase = true) || sec.cardShape == "RANKED" -> "RANKING"
            item.deepLink.contains("playlist", ignoreCase = true) -> "PLAYLIST"
            item.deepLink.contains("/home/category", ignoreCase = true) || item.deepLink.contains("categoryType=", ignoreCase = true) -> "CATEGORY"
            else -> "COLLECTION"
        }
        MovieBoxCollectionSheet(
            id = rawId,
            kind = kind,
            title = item.name.ifBlank { sec.title },
            fallbackBanner = item.backdrop ?: item.poster,
            viewModel = viewModel,
            onSelectSubject = {
                selectedCollectionItem = null
                viewModel.selectSubject(it)
            },
            onDismiss = { selectedCollectionItem = null }
        )
    }

    selectedStaffItem?.let { staff ->
        MovieBoxStaffSheet(
            staffId = staff.id,
            fallbackName = staff.name,
            fallbackAvatar = staff.poster,
            viewModel = viewModel,
            onSelectSubject = {
                selectedStaffItem = null
                viewModel.selectSubject(it)
            },
            onDismiss = { selectedStaffItem = null }
        )
    }
}

@Composable
private fun RotatingTrendingSearchHint(trending: List<MovieSubject>, modifier: Modifier = Modifier) {
    val titles = remember(trending) {
        trending.asSequence()
            .filter { !it.isTvShow && it.id.isNotBlank() && it.id != "0" && it.name.isNotBlank() && it.itemType.equals("SUBJECT", true) }
            .map { it.name.trim() }
            .distinct()
            .take(20)
            .toList()
    }
    var index by remember(titles) { mutableIntStateOf(0) }
    LaunchedEffect(titles) {
        while (titles.size > 1) {
            kotlinx.coroutines.delay(3000)
            index = (index + 1) % titles.size
        }
    }
    Crossfade(
        targetState = titles.getOrNull(index) ?: "Search movies & series",
        modifier = modifier,
        animationSpec = tween(240),
        label = "Trending search hint"
    ) { title ->
        Text(englishUiText(title, "Search titles"), color = TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CineflixNotificationDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val alerts = remember {
        runCatching {
            val manager = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            manager.activeNotifications.sortedByDescending { it.postTime }
        }.getOrDefault(emptyList())
    }
    com.example.ui.theme.CineflixAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = com.example.ui.theme.CineflixPopupSurface,
        title = { Text("Notifications", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            if (alerts.isEmpty()) {
                Text("No new notifications", color = TextSecondary)
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                    items(alerts, key = { it.key }) { alert ->
                        val notification = alert.notification
                        val extras = notification.extras
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = notification.contentIntent != null) {
                                    runCatching { notification.contentIntent?.send() }
                                    onDismiss()
                                }.padding(vertical = 12.dp, horizontal = 4.dp)
                        ) {
                            Text(extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty(),
                                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString().orEmpty(),
                                color = TextSecondary, fontSize = 13.sp)
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = Color.White) } }
    )
}

// Vertical drag and fling share the same visibility state. Horizontal hero/tab
// swipes do not change the vertical LazyListState.
@Composable
private fun ObserveHomeChrome(listState: LazyListState, onHidden: (Boolean) -> Unit) {
    val callback by rememberUpdatedState(onHidden)
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collectLatest { moving ->
                if (!moving) kotlinx.coroutines.delay(280L)
                callback(moving)
            }
    }
    DisposableEffect(listState) {
        onDispose { callback(false) }
    }
}

// Preserve native ranking sections; split only a generic mixed shelf, in provider order.
private fun splitMixedTrendingShelf(sections: List<CategorySection>): List<CategorySection> {
    val hasMovieShelf = sections.any { it.title.contains("Trending", true) && it.title.contains("Movie", true) }
    val hasSeriesShelf = sections.any { it.title.contains("Trending", true) && (it.title.contains("Series", true) || it.title.contains("TV", true)) }
    if (hasMovieShelf || hasSeriesShelf) return sections
    return sections.flatMap { section ->
        val generic = section.title.trim().equals("Trending Now", true) || section.type.equals("TRENDING", true)
        val movies = section.items.filter { !it.isTvShow && it.itemType.equals("SUBJECT", true) }
        val series = section.items.filter { it.isTvShow && it.itemType.equals("SUBJECT", true) }
        if (generic && movies.isNotEmpty() && series.isNotEmpty()) listOf(
            CategorySection("Trending Movies", "TRENDING", movies, cardShape = "RANKED"),
            CategorySection("Trending TV Series", "TRENDING", series, cardShape = "RANKED")
        ) else listOf(section)
    }
}

private fun selectCategoryHeroMovies(vararg sources: List<MovieSubject>): List<MovieSubject> =
    sources.asSequence().flatten().filter { movie ->
        movie.id.isNotBlank() && movie.id != "0" && movie.name.isNotBlank() &&
            movie.itemType.uppercase() !in setOf("FILTER", "STAFF", "COLLECTION") &&
            (!movie.backdrop.isNullOrBlank() || movie.poster.isNotBlank()) &&
            !movie.isNigeriaCatalogTitle() &&
            !movie.name.contains("Diwali Offer", true) &&
            !movie.name.contains("Get Free Premium", true) &&
            !movie.name.contains("Watch on TV", true) &&
            !movie.name.contains("Join Us", true)
    }.distinctBy { it.id }.take(10).toList()

@Composable
private fun CineflixHomeCategoryTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.height(44.dp).widthIn(min = 48.dp).clipToBounds().clickable(onClick = onClick).padding(horizontal = 7.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Text(label, fontSize = 14.sp, color = if (selected) Color.White else Color(0xFFBDBDBD),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(5.dp))
        Box(Modifier.width(20.dp).height(2.dp).background(if (selected) Color.White else Color.Transparent, RoundedCornerShape(2.dp)))
    }
}

@Composable
private fun CategoryHeroPlaceholder() {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Box(Modifier.fillMaxWidth().height((maxWidth * 0.56f).coerceIn(190.dp, 330.dp))
            .clip(RoundedCornerShape(18.dp)).background(ObsidianCard))
    }
}

@Composable
private fun CategoryHeroCarousel(
    bannerMovies: List<MovieSubject>,
    viewModel: MovieViewModel,
    listState: LazyListState,
    onHeroColor: (Color) -> Unit = {},
    onHeroArtwork: (String?) -> Unit = {}
) {
    if (bannerMovies.isEmpty()) return
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { bannerMovies.size })
    val heroContext = LocalContext.current
    val currentHeroColor = rememberUpdatedState(onHeroColor)
    val currentHeroArtwork = rememberUpdatedState(onHeroArtwork)
    LaunchedEffect(pagerState.currentPage, bannerMovies) {
        val hero = bannerMovies.getOrNull(pagerState.currentPage)
        currentHeroColor.value(com.example.util.ImageOptimizer.parseAverageHue(hero?.averageHue))
        currentHeroArtwork.value(hero?.backdrop?.takeIf { it.isNotBlank() } ?: hero?.poster)
    }
    val favorites by viewModel.favoritesList.collectAsState()
    LaunchedEffect(pagerState, bannerMovies.map { it.id }) {
        while (bannerMovies.size > 1) {
            kotlinx.coroutines.delay(5000)
            // Do not move the hero while the viewer is swiping or browsing lower shelves.
            if (!pagerState.isScrollInProgress && !listState.isScrollInProgress && listState.firstVisibleItemIndex == 0) {
                val nextPage = (pagerState.currentPage + 1) % bannerMovies.size
                if (nextPage == 0) pagerState.scrollToPage(0)
                else pagerState.animateScrollToPage(nextPage, animationSpec = tween(500))
            }
        }
    }
    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val artHeight = (maxWidth * 0.56f).coerceIn(190.dp, 330.dp)
            androidx.compose.foundation.pager.HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().height(artHeight)
            ) { page ->
                val movie = bannerMovies.getOrNull(page) ?: return@HorizontalPager
                val art = remember(movie.poster, movie.backdrop) {
                    com.example.util.ImageOptimizer.getOptimalUrl(
                        movie.backdrop?.takeIf { it.isNotBlank() } ?: movie.poster, 1080)
                }
                val ambient = remember(movie.averageHue) {
                    com.example.util.ImageOptimizer.parseAverageHue(movie.averageHue)
                }
                val placeholder = com.example.util.rememberCineflixBlurHashPainter(movie.blurHash, 30, 20, ambient)
                val request = remember(art, heroContext) {
                    coil.request.ImageRequest.Builder(heroContext).data(art).crossfade(false).build()
                }
                val isFav = favorites.any { it.id.removePrefix("moviebox_") == movie.id.removePrefix("moviebox_") }
                Box(Modifier.fillMaxSize().clickable { viewModel.selectSubject(movie) }) {
                    AsyncImage(model = request, contentDescription = movie.name,
                        placeholder = placeholder, error = placeholder, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(Brush.verticalGradient(0f to Color.Transparent, .12f to Color.Black, .83f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                                drawRect(Brush.horizontalGradient(0f to Color.Transparent, .035f to Color.Black, .965f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                            })
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                        0f to Color.Transparent, .30f to Color.Transparent, .66f to Color(0x66000000), 1f to Color.Black
                    )))
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                        horizontalAlignment = Alignment.Start) {
                        Text(movie.englishUiTitle(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(.85f))
                        val meta = listOfNotNull(movie.year?.takeIf { it.isNotBlank() }, movie.genres.firstOrNull(), movie.rating?.takeIf { it.isNotBlank() && it != "Not available" }).joinToString(" · ")
                        if (meta.isNotBlank()) Text(meta, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(.65f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { viewModel.selectSubject(movie) }, modifier = Modifier.weight(1f).height(34.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black), shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                                Text("Play", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            }
                            Button(onClick = { viewModel.toggleFavorite(movie) }, modifier = Modifier.weight(1f).height(34.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF242424), contentColor = Color.White), shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Icon(if (isFav) Icons.Filled.Check else Icons.Filled.Add, null, modifier = Modifier.size(17.dp))
                                Text("My List", fontSize = 13.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        if (bannerMovies.size > 1) {
            Row(Modifier.fillMaxWidth().padding(top = 7.dp, bottom = 5.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                repeat(bannerMovies.size) { index ->
                    val selected = pagerState.currentPage == index
                    Box(Modifier.padding(horizontal = 2.dp).height(3.dp)
                        .width(if (selected) 14.dp else 3.dp).clip(RoundedCornerShape(3.dp))
                        .background(if (selected) Color.White else Color(0xFF555555)))
                }
            }
        }
    }
}

private data class CineflixCategoryPage(
    val movies: List<MovieSubject>,
    val nextPage: Int,
    val hasMore: Boolean
)

@Composable
private fun CineflixFilteredCategory(
    tab: Int,
    viewModel: MovieViewModel,
    cached: CineflixCategoryPage?,
    onOpenFilter: (String) -> Unit,
    onCache: (CineflixCategoryPage) -> Unit,
    onChromeHidden: (Boolean) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val listState = rememberLazyListState()
    ObserveHomeChrome(listState, onChromeHidden)
    var state by remember(tab) { mutableStateOf(cached ?: CineflixCategoryPage(emptyList(), 1, true)) }
    var loading by remember(tab) { mutableStateOf(false) }
    var selectedGenre by rememberSaveable(tab) { mutableStateOf<String?>(null) }
    val availableGenres = remember(state.movies) {
        state.movies.flatMap { it.genres }.map(::englishCatalogLabel).filter { it.isNotBlank() && !it.equals("All", true) && !it.equals("null", true) }
            .distinctBy { it.lowercase(java.util.Locale.ROOT) }
    }
    val shownMovies = remember(state.movies, selectedGenre) {
        val genre = selectedGenre
        if (genre == null) state.movies else state.movies.filter { movie -> movie.genres.any { englishCatalogLabel(it).equals(genre, true) } }
    }
    val scope = rememberCoroutineScope()
    fun loadPage() {
        if (loading || !state.hasMore) return
        loading = true
        scope.launch {
            try {
                val page = state.nextPage
                val channels = if (tab == -103) listOf(1, 2) else listOf(1)
                val genre = if (tab == -103) "Animation" else "All"
                val incoming = channels.flatMap { channel ->
                    viewModel.loadFilterItems(channelId = channel, genre = genre, country = "All", year = "All", page = page)
                }.filter { it.id.isNotBlank() && it.id != "0" && !it.isNigeriaCatalogTitle() }
                val existing = state.movies.map { it.id }.toHashSet()
                val fresh = incoming.distinctBy { it.id }.filter { it.id !in existing && it.matchesCineflixTab(tab) }
                state = CineflixCategoryPage(state.movies + fresh, page + 1, incoming.isNotEmpty() && (fresh.isNotEmpty() || page < 5))
                onCache(state)
            } finally {
                loading = false
            }
        }
    }
    val nearEnd by remember(listState) { derivedStateOf {
        val info = listState.layoutInfo
        info.totalItemsCount == 0 || (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 4
    } }
    LaunchedEffect(nearEnd, state.nextPage, state.hasMore, loading, selectedGenre) {
        if (selectedGenre == null && nearEnd && !loading && state.hasMore) loadPage()
    }
    val heroMovies = remember(state.movies) { selectCategoryHeroMovies(state.movies) }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize().background(Color.Black), contentPadding = contentPadding) {
        if (heroMovies.isNotEmpty()) {
            item(key = "category_hero") { CategoryHeroCarousel(heroMovies, viewModel, listState) }
        } else if (loading) {
            item(key = "category_hero") { CategoryHeroPlaceholder() }
        }
        if (availableGenres.isNotEmpty()) item(key = "api_genres") {
            Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp)) {
                Text("Categories", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 14.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "all_genres") {
                        CineflixCompactTab("All", selectedGenre == null) { selectedGenre = null }
                    }
                    items(availableGenres, key = { it.lowercase(java.util.Locale.ROOT) }) { genre ->
                        CineflixCompactTab(genre, selectedGenre == genre) { selectedGenre = genre }
                    }
                }
            }
        }
        items(shownMovies.chunked(3), key = { row -> "special:" + row.joinToString("|") { it.id } }) { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { movie ->
                    Box(Modifier.weight(1f)) {
                        MovieGridItem(movie, modifier = Modifier.fillMaxWidth()) { viewModel.selectSubject(movie) }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (!loading && selectedGenre != null && state.hasMore) item(key = "more_genre_titles") {
            TextButton(onClick = { loadPage() }, modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                Text("Load more", color = Color.White)
            }
        }
        if (loading) item {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }
        if (!loading && !state.hasMore && state.movies.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No titles available", color = TextSecondary)
                TextButton(onClick = { state = CineflixCategoryPage(emptyList(), 1, true) }) {
                    Text("Retry", color = Color.White)
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

/**
 * Sleek OTT Platform Row placed directly below Hero Banner
 */
@Composable
fun OttPlatformRow(
    platforms: List<OttPlatform>,
    onPlatformClick: (OttPlatform) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 4.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(platforms, key = { it.id }) { platform ->
                Surface(
                    onClick = { onPlatformClick(platform) },
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                ) {
                    Image(
                        painter = painterResource(id = platform.iconRes),
                        contentDescription = platform.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}



@Composable
fun AllCatalogScreen(
    section: CategorySection? = null,
    viewModel: MovieViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val coroutineScope = rememberCoroutineScope()
    var catalogItems by remember(section) { mutableStateOf<List<com.example.data.model.MovieSubject>>(emptyList()) }
    var rankingCategories by remember(section) { mutableStateOf<List<RankingCategory>>(emptyList()) }
    var selectedRankingCatType by remember(section) {
        val dl = section?.deepLink ?: ""
        val initial = when {
            dl.contains("category=") -> dl.substringAfter("category=").substringBefore("&")
            dl.contains("categoryType=") -> dl.substringAfter("categoryType=").substringBefore("&")
            else -> null
        }
        mutableStateOf(initial)
    }
    var isLoadingCatalog by remember(section) { mutableStateOf(false) }
    var isAppendingPage by remember(section) { mutableStateOf(false) }
    var currentPage by remember(section) { mutableStateOf(1) }
    var canLoadMore by remember(section) { mutableStateOf(true) }

    val isAniFamBrowse = remember(section, viewModel.isAniFam) {
        viewModel.isAniFam && section?.deepLink?.startsWith("anifam://browse") == true
    }

    val isMovieBoxPlaylist = remember(section, viewModel.isAniFam) {
        section != null && !viewModel.isAniFam && (
            section.deepLink.contains("playlist", ignoreCase = true) ||
            section.deepLink.contains("label=", ignoreCase = true) ||
            section.deepLink.contains("recType=", ignoreCase = true)
        )
    }

    val isMovieBoxGenreTop = remember(section, viewModel.isAniFam, isMovieBoxPlaylist) {
        section != null && !viewModel.isAniFam && !isMovieBoxPlaylist && (
            section.deepLink.contains("/home/category", ignoreCase = true) ||
            section.deepLink.contains("categoryType=", ignoreCase = true)
        )
    }

    val isMovieBoxRanking = remember(section, viewModel.isAniFam, isMovieBoxGenreTop, isMovieBoxPlaylist) {
        section != null && !viewModel.isAniFam && !isMovieBoxGenreTop && !isMovieBoxPlaylist && (
            section.deepLink.contains("/rank/all", ignoreCase = true) ||
            section.deepLink.contains("rank_all", ignoreCase = true) ||
            section.type.equals("RANKING", ignoreCase = true) ||
            section.type.equals("RANKING_LIST_MULTI_TAB", ignoreCase = true)
        )
    }

    LaunchedEffect(section) {
        currentPage = 1
        canLoadMore = true
        if (isAniFamBrowse && section != null) {
            isLoadingCatalog = true
            try {
                val fullList = viewModel.getAniFamBrowseForSection(section, page = 1)
                if (fullList.isNotEmpty()) {
                    catalogItems = fullList
                    if (fullList.size < 10) {
                        canLoadMore = false
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            } finally {
                isLoadingCatalog = false
            }
        } else if (isMovieBoxPlaylist && section != null) {
            isLoadingCatalog = true
            try {
                val fullList = viewModel.getPlaylistContentForSection(section)
                if (fullList.isNotEmpty()) {
                    catalogItems = fullList
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            } finally {
                isLoadingCatalog = false
            }
        } else if (isMovieBoxGenreTop && section != null) {
            isLoadingCatalog = true
            try {
                val fullList = viewModel.getGenreTopForSection(section)
                if (fullList.isNotEmpty()) {
                    catalogItems = fullList
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            } finally {
                isLoadingCatalog = false
            }
        } else if (isMovieBoxRanking && section != null) {
            isLoadingCatalog = true
            try {
                val (fullList, cats) = viewModel.getRankingListWithCategoriesForSection(section)
                if (fullList.isNotEmpty()) {
                    catalogItems = fullList
                }
                if (cats.isNotEmpty()) {
                    rankingCategories = cats
                    if (selectedRankingCatType.isNullOrBlank() || cats.none { it.type == selectedRankingCatType }) {
                        selectedRankingCatType = cats.first().type
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            } finally {
                isLoadingCatalog = false
            }
        }
    }

    val displayList = remember(section, catalogItems) {
        if (catalogItems.isNotEmpty()) {
            catalogItems.distinctBy { it.id }
        } else {
            section?.items?.distinctBy { it.id } ?: emptyList()
        }
    }

    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()

    // Smooth, reliable infinite scroll trigger using snapshotFlow without cancellation loops
    LaunchedEffect(gridState, isAniFamBrowse, section) {
        if (!isAniFamBrowse || section == null) return@LaunchedEffect

        snapshotFlow {
            val layoutInfo = gridState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisibleIndex >= totalItems - 6
        }
        .distinctUntilChanged()
        .collect { shouldLoad ->
            if (shouldLoad && canLoadMore && !isAppendingPage && !isLoadingCatalog) {
                isAppendingPage = true
                try {
                    val nextPage = currentPage + 1
                    val moreItems = viewModel.getAniFamBrowseForSection(section, page = nextPage)
                    if (moreItems.isNotEmpty()) {
                        currentPage = nextPage
                        val currentList = if (catalogItems.isNotEmpty()) catalogItems else (section.items ?: emptyList())
                        catalogItems = (currentList + moreItems).distinctBy { it.id }
                        if (moreItems.size < 10) {
                            canLoadMore = false
                        }
                    } else {
                        canLoadMore = false
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    canLoadMore = false
                } finally {
                    isAppendingPage = false
                }
            }
        }
    }

    val screenTitle = section?.title?.ifBlank { "All Content" } ?: "All Content"
    val localRanking = section?.let { it.cardShape.equals("RANKED", true) || it.type.equals("TRENDING", true) } == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDark)
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = englishUiText(screenTitle, "Category"),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isLoadingCatalog || isAppendingPage) {
                Spacer(modifier = Modifier.width(10.dp))
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = CinematicRed,
                    strokeWidth = 2.dp
                )
            }
        }

        // MovieBox-style Ranking split layout when categories are present, otherwise 3-column grid
        if (rankingCategories.isNotEmpty() && section != null) {
            val activeCatName = rankingCategories.firstOrNull { it.type == selectedRankingCatType }?.name ?: screenTitle
            Row(modifier = Modifier.fillMaxSize()) {
                // Left category sidebar
                LazyColumn(
                    modifier = Modifier
                        .width(86.dp)
                        .fillMaxHeight()
                        .background(Color(0xFF141418)),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(rankingCategories, key = { it.type }) { cat ->
                        val isSelected = cat.type == selectedRankingCatType
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isSelected) ObsidianDark else Color.Transparent)
                                .clickable {
                                    if (cat.type != selectedRankingCatType) {
                                        selectedRankingCatType = cat.type
                                        coroutineScope.launch {
                                            isLoadingCatalog = true
                                            try {
                                                val (items, _) = viewModel.getRankingListWithCategoriesForSection(section, cat.type)
                                                catalogItems = items
                                            } finally {
                                                isLoadingCatalog = false
                                            }
                                        }
                                    }
                                }
                                .padding(vertical = 10.dp, horizontal = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(18.dp)
                                    .background(
                                        if (isSelected) Color.White else Color.Transparent,
                                        RoundedCornerShape(2.dp)
                                    )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = englishUiText(cat.name, "Category"),
                                color = if (isSelected) Color.White else TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Right ranked cards list
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = englishUiText(activeCatName, "Category"),
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                    if (isLoadingCatalog && displayList.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color.White)
                        }
                    } else if (displayList.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No items found", color = TextSecondary, fontSize = 14.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 80.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            itemsIndexed(displayList, key = { _, m -> m.id }) { idx, movie ->
                                val rankNum = (idx + 1).toString().padStart(2, '0')
                                val badgeColor = when (idx) {
                                    0 -> Color(0xFFEC4899)
                                    1 -> Color(0xFFEA580C)
                                    2 -> Color(0xFFF59E0B)
                                    else -> Color(0xFF2563EB)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.selectSubject(movie) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(86.dp)
                                            .height(120.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(ObsidianCard)
                                    ) {
                                        AsyncImage(
                                            model = com.example.util.ImageOptimizer.getOptimalUrl(movie.poster, 360),
                                            contentDescription = movie.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        PosterAudioBadges(movie, Modifier.align(Alignment.TopEnd), compact = true)
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .background(
                                                    badgeColor,
                                                    RoundedCornerShape(bottomEnd = 8.dp)
                                                )
                                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = if (idx < 3) "TOP\n$rankNum" else rankNum,
                                                color = Color.White,
                                                fontSize = 9.sp,
                                                lineHeight = 10.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(120.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = movie.englishUiTitle(),
                                            color = TextPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (!movie.rating.isNullOrBlank() && movie.rating != "0" && movie.rating != "0.0") {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Star,
                                                        contentDescription = null,
                                                        tint = AccentAmber,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = movie.rating,
                                                        color = AccentAmber,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.width(1.dp))
                                            }
                                            Button(
                                                onClick = { viewModel.selectSubject(movie) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color(0xFF10B981)
                                                ),
                                                shape = RoundedCornerShape(6.dp),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                                modifier = Modifier.height(34.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.PlayArrow,
                                                    contentDescription = "Play",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Play",
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (localRanking && displayList.isNotEmpty()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                itemsIndexed(displayList, key = { _, movie -> movie.id }) { index, movie ->
                    Row(Modifier.fillMaxWidth().clickable { viewModel.selectSubject(movie) }
                        .padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(60.dp, 86.dp).clip(RoundedCornerShape(4.dp))) {
                            AsyncImage(model = com.example.util.ImageOptimizer.getOptimalUrl(movie.poster, 240),
                                contentDescription = movie.englishUiTitle(), contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize())
                            Text((index + 1).toString(), color = Color.White, fontSize = 11.sp,
                                fontWeight = FontWeight.Bold, modifier = Modifier.background(Color(0xCC26394A))
                                    .padding(horizontal = 4.dp, vertical = 2.dp))
                            PosterAudioBadges(movie, Modifier.align(Alignment.TopEnd), compact = true)
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(movie.englishUiTitle(), color = Color.White, fontSize = 13.sp,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(5.dp))
                            movie.rating?.takeIf { it.toDoubleOrNull()?.let { rating -> rating > 0 } == true }?.let {
                                Text("★ $it", color = AccentAmber, fontSize = 12.sp)
                            }
                        }
                        IconButton(onClick = { viewModel.selectSubject(movie) }) {
                            Box(Modifier.size(32.dp).background(Color.White, RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.PlayArrow, "Play", tint = Color.Black, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        } else if ((isMovieBoxGenreTop || isMovieBoxPlaylist) && displayList.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                    ) {
                        AsyncImage(
                            model = com.example.util.ImageOptimizer.getOptimalUrl(displayList.first().poster, 720),
                            contentDescription = screenTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.2f), ObsidianDark)
                                    )
                                )
                        )
                        Text(
                            text = englishUiText(screenTitle, "Category"),
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 16.dp)
                        )
                    }
                }
                itemsIndexed(displayList, key = { _, m -> m.id }) { idx, movie ->
                    val rankNum = (idx + 1).toString().padStart(2, '0')
                    val badgeColor = when (idx) {
                        0 -> Color(0xFFEC4899)
                        1 -> Color(0xFFEA580C)
                        2 -> Color(0xFFF59E0B)
                        else -> Color(0xFF2563EB)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.selectSubject(movie) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .width(92.dp)
                                .height(130.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(ObsidianCard)
                        ) {
                            AsyncImage(
                                model = com.example.util.ImageOptimizer.getOptimalUrl(movie.poster, 360),
                                contentDescription = movie.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            PosterAudioBadges(movie, Modifier.align(Alignment.TopEnd), compact = true)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .background(badgeColor, RoundedCornerShape(bottomEnd = 8.dp))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (idx < 3) "TOP\n$rankNum" else rankNum,
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = movie.englishUiTitle(),
                                    color = TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!movie.rating.isNullOrBlank() && movie.rating != "0" && movie.rating != "0.0") {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = null,
                                            tint = AccentAmber,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = movie.rating,
                                            color = AccentAmber,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            if (movie.description.isNotBlank()) {
                                Text(
                                    text = movie.englishUiDescription(),
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { viewModel.selectSubject(movie) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(6.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Play",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        } else if (displayList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 100.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                if (isLoadingCatalog) {
                    CircularProgressIndicator(color = Color.White)
                } else {
                    Text("No anime found", color = TextSecondary, fontSize = 14.sp)
                }
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 80.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = displayList,
                    key = { it.id }
                ) { movie ->
                    MovieGridItem(movie = movie, modifier = Modifier.fillMaxWidth()) {
                        viewModel.selectSubject(movie)
                    }
                }

                if ((isLoadingCatalog || isAppendingPage) && displayList.isNotEmpty()) {
                    item(
                        key = "anifam_catalog_loading_indicator",
                        span = { androidx.compose.foundation.lazy.grid.GridItemSpan(3) }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = CinematicRed,
                                strokeWidth = 2.dp
                            )
                        }
                    }
                }
            }
        }
    }
}



