package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.MovieDatabase
import com.example.data.model.AniFamGenreItem
import com.example.data.model.CategorySection
import com.example.data.model.MovieSubject
import com.example.data.model.isNigeriaCatalogTitle
import com.example.data.network.MovieBoxRetrofitClient
import com.example.data.preferences.PreferencesManager
import com.example.data.repository.MovieRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = PreferencesManager(application)
    private val database = MovieDatabase.getDatabase(application)
    private val repository = MovieRepository(
        MovieBoxRetrofitClient.getApi(prefs),
        database.movieDao(),
        prefs
    )

    private var adultUnlocked by mutableStateOf(false)
    var selectedCategoryTab by mutableStateOf(0)
    private fun hasVerifiedAdultAccount(): Boolean = com.example.ui.screens.CineflixEntryAccount.let { it.isVerified(it.authOrNull()?.currentUser) }
    fun unlockAdultCategory() { if (!hasVerifiedAdultAccount()) { lockAdultCategory(); return }; adultUnlocked = true; loadCategoryList(9) }
    fun lockAdultCategory() {
        adultUnlocked = false
        if (selectedCategoryTab == 9) loadCategoryList(0)
    }
    var isDashboardLoading by mutableStateOf(false)
    var isCategoryLoading by mutableStateOf(false)
    var isSearching by mutableStateOf(false)
    var searchQuery by mutableStateOf("")
    var searchPage by mutableStateOf(1)
        private set
    var isSearchLoadingMore by mutableStateOf(false)
        private set
    var canSearchLoadMore by mutableStateOf(true)
        private set

    var aniFamGenres by mutableStateOf<List<AniFamGenreItem>>(emptyList())
    var isLoadingAniFamGenres by mutableStateOf(false)

    private val _trendingMovies = MutableStateFlow<List<MovieSubject>>(emptyList())
    val trendingMovies: StateFlow<List<MovieSubject>> = _trendingMovies.asStateFlow()

    private val _categoryMovies = MutableStateFlow<List<MovieSubject>>(emptyList())
    val categoryMovies: StateFlow<List<MovieSubject>> = _categoryMovies.asStateFlow()

    private val _categorySections = MutableStateFlow<List<CategorySection>>(emptyList())
    val categorySections: StateFlow<List<CategorySection>> = _categorySections.asStateFlow()

    private val _searchResults = MutableStateFlow<List<MovieSubject>>(emptyList())
    val searchResults: StateFlow<List<MovieSubject>> = _searchResults.asStateFlow()

    private val _searchSuggestions = MutableStateFlow<List<String>>(emptyList())
    val searchSuggestions: StateFlow<List<String>> = _searchSuggestions.asStateFlow()

    val categoryCache = java.util.concurrent.ConcurrentHashMap<String, List<MovieSubject>>()
    val categorySectionsCache = java.util.concurrent.ConcurrentHashMap<String, List<CategorySection>>()

    private val currentProviderKey: String
        get() = when {
            prefs.isMxPlayer -> "mxplayer"
            prefs.isCastle -> "castle"
            prefs.isAniFam -> "anifam"
            else -> "moviebox_${prefs.localIso.lowercase().ifEmpty { "in" }}"
        }

    private val defaultMovieBoxCategories = listOf(
        0 to "Home", 2 to "Movie", 20 to "Indian", 18 to "Asian",
        8 to "Anime", 19 to "Western", 5 to "Series",
        23 to "Kids Movies", 9 to "18+"
    )

    private fun orderActiveCategories(list: List<Pair<Int, String>>): List<Pair<Int, String>> {
        val unique = list.distinctBy { it.first }
        return if (!prefs.isMxPlayer && !prefs.isCastle && !prefs.isAniFam) {
            (defaultMovieBoxCategories.filterNot { it.first == 9 } +
                unique.filterNot { cat -> cat.first in setOf(9, 13, 28, 15, 22, -102) || cat.second.trim().equals("Short TV", true) ||
                    cat.second.trim().equals("Drama", true) || defaultMovieBoxCategories.any { it.first == cat.first } }) +
                (9 to "18+")
        } else unique
    }
    private val defaultAniFamCategories = listOf(0 to "Home")
    private val defaultCastleCategories = listOf(0 to "Home", 2 to "Movies", 1 to "Series", 5 to "Anime")
    private val defaultMxPlayerCategories = listOf(0 to "Home")

    val defaultCategories: List<Pair<Int, String>>
        get() = when {
            prefs.isMxPlayer -> defaultMxPlayerCategories
            prefs.isCastle -> defaultCastleCategories
            prefs.isAniFam -> defaultAniFamCategories
            else -> defaultMovieBoxCategories
        }

    private val _activeCategories = MutableStateFlow(defaultCategories)
    val activeCategories: StateFlow<List<Pair<Int, String>>> = _activeCategories.asStateFlow()

    private var searchJob: Job? = null
    private var searchMoreJob: Job? = null
    private var searchGeneration = 0
    private var suggestionGeneration = 0
    private var categoryJob: Job? = null
    private var warmupJob: Job? = null
    private val prefetching = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var pageJob: Job? = null
    private var feedGeneration = 0
    private data class FeedPages(val movies: List<MovieSubject>, val page: Int, val hasMore: Boolean)
    private val feedPages = mutableMapOf<String, FeedPages>()
    var isFeedLoadingMore by mutableStateOf(false)
        private set
    var canFeedLoadMore by mutableStateOf(true)
        private set

    private fun resetFeedPaging() {
        pageJob?.cancel()
        feedGeneration++
        isFeedLoadingMore = false
        canFeedLoadMore = true
    }

    fun loadNextFeedPage() {
        if (isFeedLoadingMore || isCategoryLoading || isDashboardLoading || !canFeedLoadMore) return
        if (selectedCategoryTab == 9 && (!adultUnlocked || !hasVerifiedAdultAccount())) { loadCategoryList(0); return }
        val tab = selectedCategoryTab
        val provider = currentProviderKey
        val key = "${provider}_$tab"
        val generation = feedGeneration
        val current = feedPages[key] ?: FeedPages(_categoryMovies.value, 1, true)
        val existing = (current.movies + _categoryMovies.value).distinctBy { it.id }
        val next = current.page + 1
        isFeedLoadingMore = true
        pageJob = viewModelScope.launch {
            try {
                val (fetched, fetchedShelves) = withContext(Dispatchers.IO) {
                    if (prefs.isAniFam && tab == 0) repository.getAniFamBrowse(page = next) to emptyList<CategorySection>()
                    else {
                        val (list, shelves) = repository.getCategoryFeed(tab, next, 50)
                        val items = if (list.isNotEmpty()) list
                        else shelves
                            .filter { it.cardShape.uppercase() !in setOf("CHIP", "STAR", "SQUARE", "WIDE", "TALL_CARD") && !it.type.contains("BANNER", true) }
                            .flatMap { it.items }
                        items to shelves
                    }
                }
                if (generation != feedGeneration || provider != currentProviderKey || tab != selectedCategoryTab) return@launch
                var addedNativeShelfContent = false
                if (provider.startsWith("moviebox_")) {
                    // Preserve each native tab's actual shelf names and order on every page.
                    // Do not invent thematic rows from a generic or empty response.
                    val originalShelves = _categorySections.value
                    val mergedShelves = originalShelves.toMutableList()
                    fun shelfKey(section: CategorySection) = listOf(
                        section.title.trim().lowercase(java.util.Locale.ROOT),
                        section.type, section.deepLink, section.rankingListId, section.cardShape
                    )
                    for (shelf in fetchedShelves) {
                        if (shelf.title.isBlank() || shelf.items.isEmpty()) continue
                        val index = mergedShelves.indexOfFirst { shelfKey(it) == shelfKey(shelf) }
                        if (index < 0) {
                            mergedShelves.add(shelf)
                            addedNativeShelfContent = true
                        } else {
                            val prior = mergedShelves[index]
                            val knownItems = prior.items.map { it.id }.toHashSet()
                            val newItems = shelf.items.filter { it.id.isNotBlank() && knownItems.add(it.id) }
                            if (newItems.isNotEmpty()) {
                                mergedShelves[index] = prior.copy(items = prior.items + newItems)
                                addedNativeShelfContent = true
                            }
                        }
                    }
                    if (addedNativeShelfContent) {
                        val updated = mergedShelves.toList()
                        _categorySections.value = updated
                        categorySectionsCache[key] = updated
                    }
                }
                val known = (existing + _categorySections.value.flatMap { it.items }).map { it.id }.toHashSet()
                val added = fetched.filter { it.id.isNotBlank() && it.id != "0" && it.itemType.uppercase() !in setOf("FILTER", "STAFF", "COLLECTION") }.distinctBy { it.id }.filter { it.id !in known }
                val merged = existing + added
                canFeedLoadMore = added.isNotEmpty() || addedNativeShelfContent
                feedPages[key] = FeedPages(merged, next, canFeedLoadMore)
                _categoryMovies.value = merged
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == feedGeneration) canFeedLoadMore = false
            } finally {
                if (generation == feedGeneration) isFeedLoadingMore = false
            }
        }
    }

    fun clearAllFeeds() {
        searchGeneration++
        suggestionGeneration++
        searchJob?.cancel()
        searchMoreJob?.cancel()
        suggestionsJob?.cancel()
        warmupJob?.cancel()
        isSearching = false
        isSearchLoadingMore = false
        canSearchLoadMore = false
        categoryJob?.cancel()
        resetFeedPaging()
        feedPages.clear()
        _trendingMovies.value = emptyList()
        _categoryMovies.value = emptyList()
        _categorySections.value = emptyList()
        _searchResults.value = emptyList()
        categoryCache.clear()
        categorySectionsCache.clear()
    }

    fun applyFeedSnapshot(
        trending: List<MovieSubject>,
        categories: List<MovieSubject>,
        sections: List<CategorySection>
    ) {
        categoryJob?.cancel()
        resetFeedPaging()
        if (categories.isNotEmpty()) _categoryMovies.value = categories else _categoryMovies.value = emptyList()
        if (sections.isNotEmpty()) _categorySections.value = sections else _categorySections.value = emptyList()
        if (trending.isNotEmpty()) _trendingMovies.value = trending else _trendingMovies.value = emptyList()
    }

    fun refreshAllTabs(forceNetwork: Boolean = true) {
        val currentTab = selectedCategoryTab
        val defaultHomeTab = 0

        if (currentTab == defaultHomeTab) {
            loadDashboardContent(forceNetwork = forceNetwork)
        } else {
            loadCategoryList(currentTab, forceNetwork = forceNetwork)
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val trending = repository.getTrending(1, 20)
                    if (trending.isNotEmpty()) _trendingMovies.value = trending
                } catch (_: Exception) {}
            }
        }

        warmupJob?.cancel()
        val provider = currentProviderKey
        warmupJob = viewModelScope.launch {
            // Let the foreground feed and its posters finish before opportunistic requests.
            delay(2000)
            while (provider == currentProviderKey && (isDashboardLoading || isCategoryLoading)) delay(300)
            val am = getApplication<Application>().getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            val lowRam = am?.let { it.isLowRamDevice || it.memoryClass <= 128 } ?: true
            val otherTabs = _activeCategories.value.map { it.first }
                .filter { it != currentTab && it != 9 }.take(if (lowRam) 0 else 1)
            for (tabId in otherTabs) {
                if (provider != currentProviderKey) break
                prefetchCategory(tabId)
            }
            if (provider == currentProviderKey) loadSearchSuggestions()
        }
    }

    fun loadAniFamGenres() {
        if (aniFamGenres.isEmpty()) {
            aniFamGenres = repository.defaultAniFamGenres
        }
        viewModelScope.launch {
            isLoadingAniFamGenres = true
            try {
                val list = repository.getAniFamGenres()
                if (list.isNotEmpty()) {
                    aniFamGenres = list
                }
            } catch (_: Exception) {
                if (aniFamGenres.isEmpty()) {
                    aniFamGenres = repository.defaultAniFamGenres
                }
            } finally {
                isLoadingAniFamGenres = false
            }
        }
    }

    fun loadActiveCategories(activeProvider: String = prefs.activeProvider) {
        val saved = prefs.getActiveCategories(activeProvider)
        if (saved != null) {
            try {
                val list = saved.split(",").mapNotNull {
                    val parts = it.split(":")
                    if (parts.size == 2) {
                        val id = parts[0].toInt()
                        val name = if (id == 0) "Home" else parts[1]
                        id to name
                    } else null
                }
                val combined = defaultCategories.toMutableList()
                list.forEach { savedCat ->
                    if (combined.none { it.first == savedCat.first }) {
                        combined.add(savedCat)
                    }
                }
                _activeCategories.value = orderActiveCategories(combined)
            } catch (_: Exception) {
                _activeCategories.value = defaultCategories
            }
        } else {
            _activeCategories.value = defaultCategories
        }
    }

    fun addCategory(id: Int, name: String) {
        if (!prefs.isMxPlayer && !prefs.isCastle && !prefs.isAniFam && (id in setOf(13, 15, 22, 28, -102) || name.trim().equals("Drama", true) || name.trim().equals("Short TV", true))) return
        val current = _activeCategories.value.toMutableList()
        if (current.none { it.first == id }) {
            current.add(id to name)
            saveActiveCategories(current)
            prefetchCategory(id)
        }
    }

    fun prefetchCategory(categoryId: Int) {
        if (categoryId == 9 || categoryId == selectedCategoryTab) return
        val provider = currentProviderKey
        val key = "${provider}_$categoryId"
        if (categoryCache[key].orEmpty().isNotEmpty() ||
            categorySectionsCache[key].orEmpty().isNotEmpty()) return
        if (!prefetching.add(key)) return
        viewModelScope.launch {
            try {
                val (cat, sec) = repository.getCategoryFeed(categoryId)
                if (provider != currentProviderKey) return@launch
                if (cat.isNotEmpty()) categoryCache[key] = cat
                if (sec.isNotEmpty()) categorySectionsCache[key] = sec
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("HomeViewModel", "Background category prefetch failed: ${e.javaClass.simpleName}")
            } finally {
                prefetching.remove(key)
            }
        }
    }

    fun removeCategory(id: Int) {
        val current = _activeCategories.value.toMutableList()
        if (defaultCategories.none { it.first == id }) {
            current.removeAll { it.first == id }
            categoryCache.remove("${currentProviderKey}_$id")
            saveActiveCategories(current)
            if (selectedCategoryTab == id) {
                val fallbackCategory = current.firstOrNull()?.first ?: defaultCategories.first().first
                loadCategoryList(fallbackCategory)
            }
        }
    }

    private fun saveActiveCategories(list: List<Pair<Int, String>>) {
        val ordered = orderActiveCategories(list)
        _activeCategories.value = ordered
        val extraCategories = ordered.filter { cat -> defaultCategories.none { it.first == cat.first } }
        val toSave = extraCategories.joinToString(",") { "${it.first}:${it.second}" }
        prefs.setActiveCategories(toSave, prefs.activeProvider)
    }

    private var suggestionsJob: Job? = null

    fun loadSearchSuggestions(query: String? = null) {
        suggestionsJob?.cancel()
        val generation = ++suggestionGeneration
        _searchSuggestions.value = emptyList()
        suggestionsJob = viewModelScope.launch {
            if (!query.isNullOrBlank()) {
                delay(150)
            }
            try {
                val suggestions = repository.getSearchSuggestions(query)
                if (generation == suggestionGeneration) _searchSuggestions.value = suggestions.filterNot { com.example.data.model.isNigeriaCatalogLabel(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("HomeViewModel", "Failed to load suggestions", e)
            }
        }
    }

    fun loadDashboardContent(forceNetwork: Boolean = false) {
        if (!forceNetwork && categoryJob?.isActive == true && selectedCategoryTab == 0) return
        categoryJob?.cancel()
        resetFeedPaging()
        val tab = selectedCategoryTab
        val provider = currentProviderKey
        val generation = feedGeneration
        feedPages.remove("${provider}_$tab")
        isDashboardLoading = _categoryMovies.value.isEmpty() && _categorySections.value.isEmpty() && _trendingMovies.value.isEmpty()
        categoryJob = viewModelScope.launch {
            try {
                val (cachedSec, cachedCat, cachedTrending) = withContext(Dispatchers.IO) {
                    Triple(repository.getCachedCategorySections(tab), repository.getCachedCategoryList(tab), repository.getCachedTrending())
                }
                if (generation != feedGeneration || provider != currentProviderKey || tab != selectedCategoryTab) return@launch
                if (cachedSec.isNotEmpty()) _categorySections.value = cachedSec
                if (cachedCat.isNotEmpty()) _categoryMovies.value = cachedCat
                if (cachedTrending.isNotEmpty()) _trendingMovies.value = cachedTrending
                if (cachedSec.isNotEmpty() || cachedCat.isNotEmpty() || cachedTrending.isNotEmpty()) isDashboardLoading = false
                val (trending, categories, sections) = coroutineScope {
                    val trendingDeferred = async(Dispatchers.IO) { repository.getTrending(1, 20) }
                    val feedDeferred = async(Dispatchers.IO) { repository.getCategoryFeed(tab, forceNetwork = forceNetwork) }
                    val (movies, shelves) = feedDeferred.await()
                    Triple(trendingDeferred.await(), movies, shelves)
                }

                if (generation != feedGeneration || provider != currentProviderKey || tab != selectedCategoryTab) return@launch
                if (trending.isNotEmpty()) _trendingMovies.value = trending
                if (categories.isNotEmpty()) {
                    categoryCache["${currentProviderKey}_$selectedCategoryTab"] = categories
                    _categoryMovies.value = categories
                }
                if (sections.isNotEmpty()) {
                    categorySectionsCache["${currentProviderKey}_$selectedCategoryTab"] = sections
                    _categorySections.value = sections
                }

                val app = getApplication<Application>()
                val imgLoader = coil.Coil.imageLoader(app)
                val am = app.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
                val prefetchCount = if (am.isLowRamDevice || am.memoryClass <= 128) 1 else 3
                (trending.take(prefetchCount) + categories.take(prefetchCount)).distinctBy { it.id }.forEach { item ->
                    if (item.poster.isNotEmpty()) {
                        val optimalUrl = com.example.util.ImageOptimizer.getOptimalUrl(item.poster, 360)
                        val req = coil.request.ImageRequest.Builder(app)
                            .data(optimalUrl)
                            .memoryCacheKey(optimalUrl)
                            .diskCacheKey(optimalUrl)
                            .size(width = 330, height = 480)
                            .precision(coil.size.Precision.INEXACT)
                            .build()
                        imgLoader.enqueue(req)
                    }
                }

            } catch (e: Exception) {
                android.util.Log.e("HomeViewModel", "Failed to load dashboard content", e)
            } finally {
                if (generation == feedGeneration) {
                    isDashboardLoading = false
                    isCategoryLoading = false
                }
            }
        }
    }

    fun loadCategoryList(categoryId: Int, forceNetwork: Boolean = false) {
        if (categoryId == 13 && !prefs.isMxPlayer && !prefs.isCastle && !prefs.isAniFam) { loadCategoryList(0, forceNetwork); return }
        if (categoryId == 9 && (!adultUnlocked || !hasVerifiedAdultAccount())) return
        if (categoryId != 9) adultUnlocked = false
        if (!forceNetwork && categoryId == selectedCategoryTab && categoryJob?.isActive == true) return
        categoryJob?.cancel()
        resetFeedPaging()
        selectedCategoryTab = categoryId
        isDashboardLoading = false
        val provider = currentProviderKey
        val key = "${provider}_$categoryId"
        val generation = feedGeneration
        if (forceNetwork) feedPages.remove(key)
        val paged = feedPages[key]
        val cachedCat = paged?.movies ?: categoryCache[key].orEmpty()
        val cachedSec = categorySectionsCache[key].orEmpty()
        _categoryMovies.value = cachedCat
        _categorySections.value = cachedSec
        canFeedLoadMore = paged?.hasMore ?: true
        isCategoryLoading = cachedCat.isEmpty() && cachedSec.isEmpty()
        // A grid-only cache must not prevent fetching provider category sections.
        // Refresh Anime from the native feed instead of freezing an old flattened cache.
        if (!forceNetwork && (paged != null || (categoryId != 8 && cachedCat.isNotEmpty() && cachedSec.isNotEmpty()))) return

        categoryJob = viewModelScope.launch {
            try {
                val (diskMovies, diskShelves) = withContext(Dispatchers.IO) {
                    repository.getCachedCategoryList(categoryId) to repository.getCachedCategorySections(categoryId)
                }
                if (generation != feedGeneration || provider != currentProviderKey || categoryId != selectedCategoryTab) return@launch
                if (_categoryMovies.value.isEmpty() && diskMovies.isNotEmpty()) _categoryMovies.value = diskMovies
                if (_categorySections.value.isEmpty() && diskShelves.isNotEmpty()) _categorySections.value = diskShelves
                if (_categoryMovies.value.isNotEmpty() || _categorySections.value.isNotEmpty()) isCategoryLoading = false
                val (categories, sections) = repository.getCategoryFeed(categoryId, forceNetwork = forceNetwork)
                if (generation != feedGeneration || provider != currentProviderKey || categoryId != selectedCategoryTab) return@launch
                if (categories.isNotEmpty()) {
                    categoryCache[key] = categories
                    _categoryMovies.value = categories
                }
                if (sections.isNotEmpty()) {
                    categorySectionsCache[key] = sections
                    _categorySections.value = sections
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("HomeViewModel", "Failed to load category list", e)
            } finally {
                if (generation == feedGeneration) isCategoryLoading = false
            }
        }
    }

    suspend fun getPlaylistContentForSection(section: CategorySection): List<MovieSubject> {
        val uri = try { Uri.parse(section.deepLink) } catch (_: Exception) { null }
        val label = uri?.getQueryParameter("label") ?: ""
        val category = uri?.getQueryParameter("category") ?: ""
        val recType = uri?.getQueryParameter("recType") ?: ""
        val topIds = uri?.getQueryParameter("topIds") ?: ""
        val tabId = uri?.getQueryParameter("tabId")?.toIntOrNull() ?: selectedCategoryTab
        val fullList = repository.getPlaylistContent(
            label = label,
            category = category,
            recType = recType,
            topIds = topIds,
            tabId = tabId,
            page = 1,
            perPage = 50
        )
        return if (fullList.isNotEmpty()) fullList else section.items
    }

    suspend fun getGenreTopForSection(section: CategorySection): List<MovieSubject> {
        val catType = when {
            section.deepLink.contains("categoryType=") -> section.deepLink.substringAfter("categoryType=").substringBefore("&")
            section.deepLink.contains("category=") -> section.deepLink.substringAfter("category=").substringBefore("&")
            else -> ""
        }
        if (catType.isBlank()) return section.items
        val fullList = repository.getGenreTop(type = catType, page = 1, perPage = 50)
        return if (fullList.isNotEmpty()) fullList else section.items
    }

    suspend fun getRankingListForSection(section: CategorySection): List<MovieSubject> =
        getRankingListWithCategoriesForSection(section).first

    suspend fun getRankingListWithCategoriesForSection(
        section: CategorySection,
        categoryTypeOverride: String? = null
    ): Pair<List<MovieSubject>, List<com.example.data.model.RankingCategory>> {
        val tabId = if (section.deepLink.contains("tabId=")) {
            section.deepLink.substringAfter("tabId=").substringBefore("&").toIntOrNull() ?: selectedCategoryTab
        } else {
            selectedCategoryTab
        }
        val rankingId = if (section.deepLink.contains("rankingListId=")) {
            section.deepLink.substringAfter("rankingListId=").substringBefore("&").ifEmpty { null }
        } else {
            null
        }
        val catType = categoryTypeOverride ?: if (section.deepLink.contains("category=")) {
            section.deepLink.substringAfter("category=").substringBefore("&")
        } else if (section.deepLink.contains("categoryType=")) {
            section.deepLink.substringAfter("categoryType=").substringBefore("&")
        } else {
            "all"
        }
        val (fullList, cats) = repository.getRankingListWithCategories(
            tabId = tabId,
            categoryType = catType.ifEmpty { "all" },
            rankingListId = rankingId,
            perPage = 100
        )
        val items = if (fullList.isNotEmpty()) fullList else if (categoryTypeOverride == null) section.items else emptyList()
        return Pair(items, cats)
    }

    suspend fun getAniFamBrowseForSection(section: CategorySection, page: Int = 1): List<MovieSubject> {
        val dl = section.deepLink
        val uri = try { Uri.parse(dl) } catch (_: Exception) { null }
        return repository.getAniFamBrowse(
            genre = uri?.getQueryParameter("genre"),
            type = uri?.getQueryParameter("type"),
            sort = uri?.getQueryParameter("sort"),
            status = uri?.getQueryParameter("status"),
            page = page
        )
    }

    fun searchMovies(query: String, immediate: Boolean = false) {
        val generation = ++searchGeneration
        searchQuery = query.trim()
        searchPage = 1
        searchJob?.cancel()
        searchMoreJob?.cancel()
        isSearchLoadingMore = false
        canSearchLoadMore = false
        _searchResults.value = emptyList()
        isSearching = query.isNotBlank()
        if (query.isBlank()) {
            loadSearchSuggestions(null)
            return
        }
        searchJob = viewModelScope.launch {
            try {
                if (!immediate) delay(350)
                var page = 1
                var raw = repository.search(query.trim(), page)
                var visible = raw.filterNot { it.isNigeriaCatalogTitle() }.distinctBy { it.id }
                // Skip a bounded number of fully filtered pages, rather than displaying a false empty result.
                while (visible.isEmpty() && raw.size >= 10 && page < 4) {
                    if (generation != searchGeneration) return@launch
                    raw = repository.search(query.trim(), ++page)
                    visible = raw.filterNot { it.isNigeriaCatalogTitle() }.distinctBy { it.id }
                }
                if (generation != searchGeneration) return@launch
                searchPage = page
                _searchResults.value = visible
                canSearchLoadMore = raw.size >= 10
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (generation == searchGeneration) _searchResults.value = emptyList()
            } finally {
                if (generation == searchGeneration) isSearching = false
            }
        }
    }

    fun loadMoreSearchResults() {
        val query = searchQuery
        if (query.isBlank() || isSearching || isSearchLoadingMore || !canSearchLoadMore) return
        val generation = searchGeneration
        isSearchLoadingMore = true
        searchMoreJob = viewModelScope.launch {
            try {
                var nextPage = searchPage + 1
                val current = _searchResults.value
                val existingIds = current.map { it.id }.toHashSet()
                var raw = repository.search(query, nextPage)
                var added = raw.filterNot { it.isNigeriaCatalogTitle() }.filter { existingIds.add(it.id) }
                var skipped = 0
                while (added.isEmpty() && raw.size >= 10 && skipped < 3) {
                    if (generation != searchGeneration) return@launch
                    skipped++
                    raw = repository.search(query, ++nextPage)
                    added = raw.filterNot { it.isNigeriaCatalogTitle() }.filter { existingIds.add(it.id) }
                }
                if (generation != searchGeneration) return@launch
                searchPage = nextPage
                _searchResults.value = current + added
                canSearchLoadMore = raw.size >= 10 && added.isNotEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (generation == searchGeneration) canSearchLoadMore = false
            } finally {
                if (generation == searchGeneration) isSearchLoadingMore = false
            }
        }
    }
}
