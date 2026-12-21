package com.example.data.repository

import com.example.data.local.FavoriteEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.MovieDao
import com.example.data.model.*
import com.example.data.network.AniFamApi
import com.example.data.network.AniFamRetrofitClient
import com.example.data.network.CastleNetworkClient
import com.example.data.network.GetListRequest
import com.example.data.network.MovieBoxApi
import com.example.data.network.MxPlayerNetworkClient
import com.example.data.preferences.PreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

class MovieRepository(
    private val api: MovieBoxApi,
    private val dao: MovieDao,
    private val prefs: PreferencesManager? = null
) {
    // Room Databases operations
    val favorites: Flow<List<FavoriteEntity>> = dao.getAllFavorites()
    val history: Flow<List<HistoryEntity>> = dao.getAllHistory()

    suspend fun insertFavorite(favorite: FavoriteEntity) = withContext(Dispatchers.IO) {
        dao.insertFavorite(favorite)
    }

    suspend fun deleteFavorite(id: String) = withContext(Dispatchers.IO) {
        dao.deleteFavoriteById(id)
    }

    suspend fun syncFavorites(favorites: List<FavoriteEntity>) = withContext(Dispatchers.IO) {
        dao.syncFavorites(favorites)
    }

    fun isFavorite(id: String): Flow<Boolean> = dao.isFavorite(id)
    suspend fun isFavoriteDirect(id: String): Boolean = withContext(Dispatchers.IO) {
        dao.isFavoriteDirect(id)
    }

    suspend fun insertHistory(history: HistoryEntity) = withContext(Dispatchers.IO) {
        dao.insertHistory(history)
    }

    suspend fun deleteHistory(id: String) = withContext(Dispatchers.IO) {
        dao.deleteHistoryById(id)
    }

    suspend fun deleteHistoryBySubject(subjectId: String) = withContext(Dispatchers.IO) {
        val clean = subjectId.removePrefix("anifam_").removePrefix("moviebox_").removePrefix("castle_").removePrefix("mxplayer_")
        if (isMxPlayer) {
            dao.deleteHistoryBySubject(subjectId, "mxplayer_$clean", "mxplayer_$clean")
        } else if (isCastle) {
            dao.deleteHistoryBySubject(subjectId, "castle_$clean", "castle_$clean")
        } else if (isAniFam) {
            dao.deleteHistoryBySubject(subjectId, "anifam_$clean", "anifam_$clean")
        } else {
            dao.deleteHistoryBySubject(subjectId, "moviebox_$clean", clean)
        }
    }

    suspend fun getHistoryById(id: String): HistoryEntity? = withContext(Dispatchers.IO) {
        dao.getHistoryById(id)
    }

    suspend fun getAllHistoryDirect(): List<HistoryEntity> = withContext(Dispatchers.IO) {
        dao.getAllHistoryDirect()
    }

    // AniFam API & Helper
    private val aniFamApi: AniFamApi
        get() = AniFamRetrofitClient.getApi(prefs)

    val isAniFam: Boolean
        get() = prefs?.isAniFam == true

    val isCastle: Boolean
        get() = prefs?.isCastle == true

    val isMxPlayer: Boolean
        get() = prefs?.isMxPlayer == true

    private val detailCache = ConcurrentHashMap<String, MovieSubject>()
    private val aniFamDetailCache = ConcurrentHashMap<Int, AniFamAnimeDetail>()
    private val aniFamEpisodeMap = ConcurrentHashMap<String, Int>() // "subjectId_epNumber" -> episodeId
    private val aniFamEpisodeItemMap = ConcurrentHashMap<Int, AniFamEpisodeItem>()
    private val aniFamGenresCache = CopyOnWriteArrayList<AniFamGenreItem>()
    private val memoryTrendingCache = ConcurrentHashMap<String, List<MovieSubject>>()
    private val memoryCategoryCache = ConcurrentHashMap<String, List<MovieSubject>>()
    private val memorySectionsCache = ConcurrentHashMap<String, List<CategorySection>>()

    private val moshi = com.squareup.moshi.Moshi.Builder()
        .add(MovieSubjectAdapter())
        .build()
    private val sectionsListAdapter: com.squareup.moshi.JsonAdapter<List<CategorySection>> = moshi.adapter(
        com.squareup.moshi.Types.newParameterizedType(List::class.java, CategorySection::class.java)
    )
    private val moviesListAdapter: com.squareup.moshi.JsonAdapter<List<MovieSubject>> = moshi.adapter(
        com.squareup.moshi.Types.newParameterizedType(List::class.java, MovieSubject::class.java)
    )

    private fun getCacheFile(filename: String): java.io.File? {
        val dir = prefs?.context?.cacheDir ?: return null
        return java.io.File(dir, filename)
    }

    private fun saveSectionsToDisk(key: String, sections: List<CategorySection>) {
        try {
            val file = getCacheFile("feed_sec_origin2_${key}.json") ?: return
            file.writeText(sectionsListAdapter.toJson(sections))
        } catch (_: Exception) {}
    }

    private fun loadSectionsFromDisk(key: String): List<CategorySection>? {
        try {
            val file = getCacheFile("feed_sec_origin2_${key}.json") ?: return null
            if (!file.exists()) return null
            val json = file.readText()
            if (json.isBlank()) return null
            return sectionsListAdapter.fromJson(json)?.filterNot { com.example.data.model.isNigeriaCatalogLabel(it.title) }?.map { it.copy(items = it.items.filterNot { movie -> movie.isNigeriaCatalogTitle() }) }?.filter { it.items.isNotEmpty() }
        } catch (_: Exception) {
            return null
        }
    }

    private fun saveMoviesToDisk(key: String, items: List<MovieSubject>) {
        try {
            val file = getCacheFile("feed_mov_origin2_${key}.json") ?: return
            file.writeText(moviesListAdapter.toJson(items))
        } catch (_: Exception) {}
    }

    private fun loadMoviesFromDisk(key: String): List<MovieSubject>? {
        try {
            val file = getCacheFile("feed_mov_origin2_${key}.json") ?: return null
            if (!file.exists()) return null
            val json = file.readText()
            if (json.isBlank()) return null
            return moviesListAdapter.fromJson(json)?.filterNot { it.isNigeriaCatalogTitle() }
        } catch (_: Exception) {
            return null
        }
    }

    val providerCacheKey: String
        get() {
            if (isMxPlayer) return "mxplayer"
            if (isCastle) return "castle"
            if (isAniFam) return "anifam"
            val iso = prefs?.localIso?.lowercase()?.ifEmpty { "in" } ?: "in"
            return "moviebox_$iso"
        }

    fun clearFeedCache(clearDisk: Boolean = true) {
        memoryCategoryCache.clear()
        memorySectionsCache.clear()
        memoryTrendingCache.clear()
        if (clearDisk) {
            try {
                val dir = prefs?.context?.cacheDir
                dir?.listFiles()?.forEach { file ->
                    if (file.name.startsWith("feed_sec_") || 
                        file.name.startsWith("feed_mov_") || 
                        file.name.startsWith("feed_trending")) {
                        file.delete()
                    }
                }
            } catch (_: Exception) {}
        }
    }

    fun getCachedCategorySections(categoryId: Int): List<CategorySection> {
        val key = "${providerCacheKey}_$categoryId"
        val mem = memorySectionsCache[key]
        if (!mem.isNullOrEmpty() && (!isCastle || mem.size > 1 || categoryId == 0)) return mem
        val disk = loadSectionsFromDisk(key)
        if (!disk.isNullOrEmpty() && (!isCastle || disk.size > 1 || categoryId == 0)) {
            memorySectionsCache[key] = disk
            return disk
        }
        return emptyList()
    }

    fun getCachedCategoryList(categoryId: Int): List<MovieSubject> {
        val key = "${providerCacheKey}_$categoryId"
        val mem = memoryCategoryCache[key]
        if (!mem.isNullOrEmpty()) return mem
        val disk = loadMoviesFromDisk(key)
        if (!disk.isNullOrEmpty()) {
            memoryCategoryCache[key] = disk
            return disk
        }
        return emptyList()
    }

    fun getCachedTrending(): List<MovieSubject> {
        val key = providerCacheKey
        val mem = memoryTrendingCache[key]
        if (!mem.isNullOrEmpty()) return mem
        val disk = loadMoviesFromDisk("trending_$key")
        if (!disk.isNullOrEmpty()) {
            memoryTrendingCache[key] = disk
            return disk
        }
        return emptyList()
    }

    private suspend fun <T> retryWithBackoff(
        retries: Int = 2,
        initialDelayMs: Long = 400,
        factor: Double = 2.0,
        block: suspend () -> T
    ): T {
        var currentDelay = initialDelayMs
        var lastException: Exception? = null
        repeat(retries) { attempt ->
            try {
                return block()
            } catch (e: Exception) {
                lastException = e
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (attempt < retries - 1) {
                    kotlinx.coroutines.delay(currentDelay)
                    currentDelay = (currentDelay * factor).toLong()
                }
            }
        }
        throw lastException ?: java.io.IOException("Request failed after retries")
    }

    val defaultAniFamGenres = listOf(
        AniFamGenreItem(1, "action", "Action"),
        AniFamGenreItem(22, "action-adventure", "Action & Adventure"),
        AniFamGenreItem(2, "adventure", "Adventure"),
        AniFamGenreItem(23, "animation", "Animation"),
        AniFamGenreItem(5, "comedy", "Comedy"),
        AniFamGenreItem(12, "drama", "Drama"),
        AniFamGenreItem(3, "fantasy", "Fantasy"),
        AniFamGenreItem(19, "horror", "Horror"),
        AniFamGenreItem(40, "isekai", "Isekai"),
        AniFamGenreItem(15, "romance", "Romance"),
        AniFamGenreItem(8, "sci-fi", "Sci-Fi"),
        AniFamGenreItem(13, "sports", "Sports"),
        AniFamGenreItem(9, "supernatural", "Supernatural"),
        AniFamGenreItem(20, "suspense", "Suspense"),
        AniFamGenreItem(29, "thriller", "Thriller"),
        AniFamGenreItem(17, "slice-of-life", "Slice of Life")
    )

    suspend fun getAniFamGenres(): List<AniFamGenreItem> = withContext(Dispatchers.IO) {
        if (aniFamGenresCache.isNotEmpty()) return@withContext aniFamGenresCache.toList()
        try {
            val list = retryWithBackoff { aniFamApi.getGenres() }
            if (list.isNotEmpty()) {
                aniFamGenresCache.clear()
                aniFamGenresCache.addAll(list)
                return@withContext list
            }
        } catch (_: Exception) {}
        defaultAniFamGenres
    }

    suspend fun getTrending(page: Int = 1, pageSize: Int = 20): List<MovieSubject> = withContext(Dispatchers.IO) {
        val providerKey = providerCacheKey
        val cached = if (page == 1) getCachedTrending() else emptyList()
        try {
            val response = retryWithBackoff { api.getTrending(page, pageSize) }
            val list = response.data?.let { data ->
                if (data.list.isNotEmpty()) data.list else data.items
            } ?: emptyList()
            if ((response.code == 200 || response.code == 0) && list.isNotEmpty()) {
                if (page == 1) {
                    memoryTrendingCache[providerKey] = list
                    saveMoviesToDisk("trending_${providerKey}", list)
                }
                list
            } else {
                cached.ifEmpty { memoryTrendingCache[providerKey] ?: emptyList() }
            }
        } catch (e: Exception) {
            cached.ifEmpty { memoryTrendingCache[providerKey] ?: emptyList() }
        }
    }

    suspend fun getPlaylistContent(
        label: String = "",
        category: String = "",
        recType: String = "",
        topIds: String = "",
        tabId: Int = 0,
        page: Int = 1,
        perPage: Int = 50
    ): List<MovieSubject> = withContext(Dispatchers.IO) {
        if (isAniFam) return@withContext emptyList()
        try {
            val resp: HomeListResponse = retryWithBackoff {
                api.getPlaylistContent(
                    page = page,
                    perPage = perPage,
                    label = label,
                    category = category,
                    recType = recType,
                    topIds = topIds,
                    tabId = tabId
                )
            }
            resp.data?.list?.takeIf { it.isNotEmpty() } ?: resp.data?.items ?: emptyList()
        } catch (e: Exception) {
            android.util.Log.e("MovieRepository", "Error fetching playlist content", e)
            emptyList()
        }
    }

    suspend fun getGenreTop(
        type: String,
        page: Int = 1,
        perPage: Int = 50
    ): List<MovieSubject> = withContext(Dispatchers.IO) {
        if (isAniFam || type.isBlank()) return@withContext emptyList()
        try {
            val resp: HomeListResponse = retryWithBackoff {
                api.getGenreTop(type = type, page = page, perPage = perPage)
            }
            resp.data?.list?.takeIf { it.isNotEmpty() } ?: resp.data?.items ?: emptyList()
        } catch (e: Exception) {
            android.util.Log.e("MovieRepository", "Error fetching genre top", e)
            emptyList()
        }
    }

    suspend fun getRankingList(
        tabId: Int = 2,
        categoryType: String = "all",
        rankingListId: String? = null,
        page: Int = 1,
        perPage: Int = 100
    ): List<MovieSubject> = getRankingListWithCategories(
        tabId = tabId,
        categoryType = categoryType,
        rankingListId = rankingListId,
        page = page,
        perPage = perPage
    ).first

    suspend fun getRankingListWithCategories(
        tabId: Int = 2,
        categoryType: String = "all",
        rankingListId: String? = null,
        page: Int = 1,
        perPage: Int = 100
    ): Pair<List<MovieSubject>, List<com.example.data.model.RankingCategory>> = withContext(Dispatchers.IO) {
        if (isAniFam) return@withContext Pair(emptyList(), emptyList())
        try {
            val resp: HomeListResponse = retryWithBackoff {
                api.getRankingList(
                    tabId = tabId,
                    categoryType = categoryType,
                    rankingListId = rankingListId,
                    page = page,
                    perPage = perPage
                )
            }
            val list = resp.data?.list?.takeIf { it.isNotEmpty() } ?: resp.data?.items ?: emptyList()
            val cats = resp.data?.categories ?: emptyList()
            Pair(list, cats)
        } catch (e: Exception) {
            android.util.Log.e("MovieRepository", "Error fetching ranking list", e)
            Pair(emptyList(), emptyList())
        }
    }

    suspend fun getDetailRec(subjectId: String): List<MovieSubject> = withContext(Dispatchers.IO) {
        if (isLegacyProviderId(subjectId)) return@withContext emptyList()
        try {
            val req = mapOf(
                "subjectId" to subjectId,
                "page" to 1,
                "pageSize" to 15
            )
            val response = api.getDetailRec(req)
            val list = response.data?.let { data ->
                if (data.list.isNotEmpty()) data.list else data.items
            } ?: emptyList()
            if (response.code == 0 || response.code == 200) list else emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun getCategorySections(categoryId: Int, page: Int = 1, pageSize: Int = 50): List<CategorySection> = withContext(Dispatchers.IO) {
        val providerKey = providerCacheKey
        val cacheKey = "${providerKey}_$categoryId"
        val cached = if (page == 1) getCachedCategorySections(categoryId) else (memorySectionsCache[cacheKey] ?: emptyList())
        if (categoryId == 28) return@withContext emptyList()
        try {
            val response = retryWithBackoff { api.getList(GetListRequest(categoryId, page, pageSize)) }
            val sections = response.data?.sections ?: emptyList()
            if ((response.code == 200 || response.code == 0) && sections.isNotEmpty()) {
                if (page == 1) {
                    memorySectionsCache[cacheKey] = sections
                    saveSectionsToDisk(cacheKey, sections)
                }
                sections
            } else {
                cached
            }
        } catch (e: Exception) {
            cached
        }
    }

    suspend fun getCategoryList(categoryId: Int, page: Int = 1, pageSize: Int = 50): List<MovieSubject> = withContext(Dispatchers.IO) {
        val providerKey = providerCacheKey
        val cacheKey = "${providerKey}_$categoryId"
        val cached = if (page == 1) getCachedCategoryList(categoryId) else (memoryCategoryCache[cacheKey] ?: emptyList())
        if (categoryId == 28) return@withContext emptyList()
        try {
            val response = retryWithBackoff { api.getList(GetListRequest(categoryId, page, pageSize)) }
            val sections = response.data?.sections ?: emptyList()
            if (sections.isNotEmpty() && page == 1) {
                memorySectionsCache[cacheKey] = sections
                saveSectionsToDisk(cacheKey, sections)
            }
            val list = response.data?.let { data ->
                if (data.list.isNotEmpty()) data.list else data.items
            } ?: emptyList()
            if ((response.code == 200 || response.code == 0) && list.isNotEmpty()) {
                if (page == 1) {
                    memoryCategoryCache[cacheKey] = list
                    saveMoviesToDisk(cacheKey, list)
                }
                list
            } else {
                cached
            }
        } catch (e: Exception) {
            cached
        }
    }

    suspend fun getAniFamBrowse(
        genre: String? = null,
        type: String? = null,
        sort: String? = null,
        status: String? = null,
        page: Int = 1
    ): List<MovieSubject> = withContext(Dispatchers.IO) {
        try {
            val resp = retryWithBackoff {
                aniFamApi.browse(
                    genre = genre?.ifBlank { null },
                    type = type?.ifBlank { null },
                    sort = sort?.ifBlank { null },
                    status = status?.ifBlank { null },
                    page = page
                )
            }
            resp.data.map { it.toMovieSubject() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun getCachedDetail(subjectId: String): MovieSubject? {
        return detailCache[subjectId]
    }

    fun getCachedEpisodes(subjectId: String, season: Int): List<Episode> {
        val detail = detailCache[subjectId] ?: return emptyList()
        val seasonInfo = detail.seasonList.find { it.season == season } ?: return emptyList()
        return seasonInfo.episodeList.map { epInfo ->
            Episode(
                episodeId = "${subjectId}_S${season}_E${epInfo.episode}",
                title = epInfo.title.ifEmpty { "Episode ${epInfo.episode}" },
                episodeNumber = epInfo.episode,
                seasonNumber = season,
                stillPath = epInfo.stillPath
            )
        }
    }

    private fun isLegacyProviderId(subjectId: String): Boolean =
        listOf("anifam_", "castle_", "mxplayer_", "pikashow_").any { subjectId.startsWith(it, ignoreCase = true) }

    private fun parseAniFamId(subjectId: String): Int? {
        return subjectId.removePrefix("anifam_").toIntOrNull()
    }

    suspend fun getDetail(subjectId: String): MovieSubject? = withContext(Dispatchers.IO) {
        val cached = detailCache[subjectId]
        if (cached != null) return@withContext cached

        if (isLegacyProviderId(subjectId)) return@withContext null
        try {
            val response = api.getDetail(subjectId)
            if ((response.code == 200 || response.code == 0) && response.data != null) {
                detailCache[subjectId] = response.data
                response.data
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    suspend fun getEpisodes(subjectId: String, season: Int): List<Episode> = withContext(Dispatchers.IO) {
        if (isLegacyProviderId(subjectId)) return@withContext emptyList()
        val detail = getDetail(subjectId)
        if (detail != null && detail.seasonList.isNotEmpty()) {
            val seasonInfo = detail.seasonList.find { it.season == season }
            if (seasonInfo != null) {
                return@withContext seasonInfo.episodeList.map { epInfo ->
                    Episode(
                        episodeId = "${subjectId}_S${season}_E${epInfo.episode}",
                        title = epInfo.title.ifEmpty { "Episode ${epInfo.episode}" },
                        episodeNumber = epInfo.episode,
                        seasonNumber = season,
                        duration = epInfo.duration.ifEmpty { "45 min" },
                        stillPath = epInfo.stillPath
                    )
                }
            }
        }
        emptyList()
    }

    suspend fun getPlayInfo(
        subjectId: String,
        season: Int,
        episode: Int,
        quality: String = "1080p",
        resourceId: String? = null
    ): PlayInfo = withContext(Dispatchers.IO) {
        if (isLegacyProviderId(subjectId)) return@withContext PlayInfo()
        try {
            val rawInfo = api.playInfo(subjectId, season, episode, quality, resourceId)
            rawInfo.copy(subTitleList = deduplicateSubtitles(rawInfo.subTitleList))
        } catch (e: Exception) {
            PlayInfo(emptyList(), emptyList())
        }
    }

    private fun deduplicateSubtitles(subtitles: List<SubtitleItem>): List<SubtitleItem> {
        if (subtitles.isEmpty()) return emptyList()
        val seenUrls = mutableSetOf<String>()
        val deduped = mutableListOf<SubtitleItem>()
        for (sub in subtitles) {
            val cleanUrl = sub.url.trim()
            if (cleanUrl.isEmpty()) continue
            if (seenUrls.add(cleanUrl.lowercase())) {
                val mappedLang = com.example.ui.screens.mapLanguageCodeToName(sub.language.trim().ifBlank { "Track" })
                deduped.add(sub.copy(language = mappedLang, url = cleanUrl))
            }
        }
        val langCounts = mutableMapOf<String, Int>()
        return deduped.map { sub ->
            val key = sub.language.lowercase()
            val count = langCounts.getOrDefault(key, 0) + 1
            langCounts[key] = count
            if (count > 1) sub.copy(language = "${sub.language} ($count)") else sub
        }
    }

    suspend fun search(query: String, page: Int = 1): List<MovieSubject> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext emptyList()
        try {
            val response = retryWithBackoff { api.search(cleanQuery, page, 30) }
            val items = response.data?.let { data ->
                if (data.items.isNotEmpty()) data.items else data.list
            } ?: emptyList()
            if ((response.code == 200 || response.code == 0) && items.isNotEmpty()) {
                items
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun getAniFamEpisodeId(animeId: Int, episodeNumber: Int): Int? = withContext(Dispatchers.IO) {
        val cached = aniFamEpisodeMap["${animeId}_${episodeNumber}"]
        if (cached != null) return@withContext cached
        try {
            val epResponse = aniFamApi.getEpisodes(animeId)
            val found = epResponse.data.find { it.episodeNumber == episodeNumber }
            if (found != null) {
                aniFamEpisodeMap["${animeId}_${episodeNumber}"] = found.id
                found.id
            } else null
        } catch (e: Exception) {
            null
        }
    }

    suspend fun getSearchSuggestions(query: String? = null): List<String> = withContext(Dispatchers.IO) {
        val cleanQuery = query?.trim()
        if (!cleanQuery.isNullOrEmpty()) {
            return@withContext try {
                val response = api.getSearchSuggestions(cleanQuery)
                if (response.code == 0 || response.code == 200) response.data else emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        }

        try {
            val response = api.getSearchSuggestions(null)
            if ((response.code == 0 || response.code == 200) && response.data.isNotEmpty()) {
                response.data
            } else {
                listOf(
                    "Deadpool & Wolverine",
                    "Dune: Part Two",
                    "Loki",
                    "Stranger Things",
                    "House of the Dragon",
                    "Oppenheimer",
                    "The Boys",
                    "Avengers: Endgame",
                    "Breaking Bad",
                    "Spider-Man: Across the Spider-Verse"
                )
            }
        } catch (e: Exception) {
            if (query.isNullOrBlank()) {
                listOf(
                    "Deadpool & Wolverine",
                    "Dune: Part Two",
                    "Loki",
                    "Stranger Things",
                    "House of the Dragon",
                    "Oppenheimer",
                    "The Boys",
                    "Avengers: Endgame",
                    "Breaking Bad",
                    "Spider-Man: Across the Spider-Verse"
                )
            } else {
                emptyList()
            }
        }
    }

    fun clearCaches() {
        detailCache.clear()
        aniFamDetailCache.clear()
        aniFamEpisodeMap.clear()
        aniFamEpisodeItemMap.clear()
        memoryTrendingCache.clear()
        memoryCategoryCache.clear()
        memorySectionsCache.clear()
        CastleNetworkClient.clearCache()
    }

    // ==================== AniFam Continue Watching & Progress ====================

    suspend fun getAniFamContinueWatching(page: Int = 1): List<AniFamContinueWatchingItem> = withContext(Dispatchers.IO) {
        if (!isAniFam) return@withContext emptyList()
        try {
            val res = aniFamApi.getContinueWatching(page)
            res.data.forEach { item ->
                val animeId = item.anime?.id
                val epId = item.episode_id
                val epNum = item.epNumber
                if (animeId != null && epId != null) {
                    aniFamEpisodeMap["${animeId}_${epNum}"] = epId
                }
            }
            res.data
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun syncAniFamWatchProgress(
        episodeId: Int,
        positionSeconds: Int,
        durationSeconds: Int,
        track: String = "sub"
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isAniFam) return@withContext false
        try {
            val isoNow = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date())
            val req = AniFamProgressRequest(
                items = listOf(
                    AniFamProgressItem(
                        episode_id = episodeId,
                        position = positionSeconds,
                        duration = durationSeconds,
                        track = track,
                        client_ts = isoNow
                    )
                )
            )
            aniFamApi.syncProgress(req)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun syncAniFamWatchProgressBatch(items: List<AniFamProgressItem>): Boolean = withContext(Dispatchers.IO) {
        if (!isAniFam || items.isEmpty()) return@withContext false
        try {
            val req = AniFamProgressRequest(items = items)
            aniFamApi.syncProgress(req)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun deleteAniFamContinueWatching(id: Int): Boolean = withContext(Dispatchers.IO) {
        if (!isAniFam) return@withContext false
        try {
            val res = aniFamApi.deleteContinueWatching(id)
            res.isSuccessful
        } catch (_: Exception) {
            false
        }
    }

    // ==================== AniFam W2G (Watch Together) ====================

    suspend fun getW2GRooms(tab: String = "on_air", page: Int = 1): List<W2GRoomItem> = withContext(Dispatchers.IO) {
        if (!isAniFam) return@withContext emptyList()
        try {
            val response = aniFamApi.getW2GRooms(tab = tab, page = page)
            response.data
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun getW2GRoomDetail(roomId: String): W2GRoomDetail? = withContext(Dispatchers.IO) {
        if (!isAniFam) return@withContext null
        try {
            aniFamApi.getW2GRoomDetail(roomId.trim())
        } catch (e: Exception) {
            null
        }
    }

    suspend fun joinW2GRoom(roomId: String): W2GRoomDetail? = withContext(Dispatchers.IO) {
        if (!isAniFam) return@withContext null
        try {
            aniFamApi.joinW2GRoom(roomId.trim())
        } catch (e: Exception) {
            null
        }
    }

    suspend fun getMineW2GRoom(): W2GRoomItem? = withContext(Dispatchers.IO) {
        if (!isAniFam) return@withContext null
        try {
            aniFamApi.getMineW2GRoom().room
        } catch (_: Exception) {
            null
        }
    }

    suspend fun createW2GRoom(episodeId: Int, name: String, track: String = "sub"): W2GRoomDetail? = withContext(Dispatchers.IO) {
        if (!isAniFam) return@withContext null
        try {
            val payload = mapOf(
                "episode_id" to episodeId,
                "name" to name,
                "is_private" to false,
                "track" to track
            )
            aniFamApi.createW2GRoom(payload)
        } catch (e: retrofit2.HttpException) {
            val code = e.code()
            val errorBody = e.response()?.errorBody()?.string() ?: ""
            if (code == 409 || errorBody.contains("active_room_exists")) {
                val mineRoom = getMineW2GRoom()
                throw W2GActiveRoomException(
                    serverMessage = "You already have an active room. End it before creating a new one.",
                    activeRoom = mineRoom
                )
            } else if (code == 401) {
                throw W2GUnauthorizedException("AUTH_REQUIRED")
            } else {
                val msg = try {
                    val json = org.json.JSONObject(errorBody)
                    json.optString("message", e.message())
                } catch (_: Exception) {
                    e.message()
                }
                throw Exception(msg)
            }
        }
    }

    suspend fun startW2GRoom(roomId: String): Boolean = withContext(Dispatchers.IO) {
        if (!isAniFam) return@withContext false
        try {
            aniFamApi.startW2GRoom(roomId.trim())
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun syncW2GRoom(roomId: String, action: String, position: Int): Boolean = withContext(Dispatchers.IO) {
        if (!isAniFam) return@withContext false
        try {
            aniFamApi.syncW2GRoom(roomId, mapOf("action" to action, "position" to position))
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun sendW2GMessage(roomId: String, messageText: String): W2GMessage? = withContext(Dispatchers.IO) {
        if (!isAniFam) return@withContext null
        try {
            aniFamApi.sendW2GMessage(roomId, mapOf("body" to messageText))
        } catch (e: Exception) {
            null
        }
    }

    suspend fun leaveW2GRoom(roomId: String): Boolean = withContext(Dispatchers.IO) {
        if (!isAniFam) return@withContext false
        try {
            aniFamApi.leaveW2GRoom(roomId)
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun endW2GRoom(roomId: String): Boolean = withContext(Dispatchers.IO) {
        if (!isAniFam) return@withContext false
        try {
            aniFamApi.endW2GRoom(roomId)
            true
        } catch (e: Exception) {
            false
        }
    }
}
