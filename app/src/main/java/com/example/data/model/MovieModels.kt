package com.example.data.model

import com.squareup.moshi.FromJson
import com.squareup.moshi.JsonClass
import com.squareup.moshi.ToJson

@JsonClass(generateAdapter = true)
data class SeasonInfo(
    val season: Int,
    val episodeList: List<EpisodeInfo> = emptyList(),
    val resolutions: List<Int> = emptyList(),
    val resolutionEpCounts: Map<String, Int> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class EpisodeInfo(
    val episode: Int,
    val title: String = "",
    val duration: String = "",
    val stillPath: String = ""
)

@JsonClass(generateAdapter = true)
data class CastMember(
    val name: String,
    val role: String = "",
    val avatar: String = ""
)

@JsonClass(generateAdapter = true)
data class MovieSubject(
    val id: String,
    val name: String,
    val poster: String,
    val description: String = "",
    val rating: String? = null,
    val year: String? = null,
    val genres: List<String> = emptyList(),
    val isTvShow: Boolean = false,
    val totalSeasons: Int = 1,
    val duration: String? = null,
    val cast: List<CastMember> = emptyList(),
    val dubs: List<String> = emptyList(),
    val seasonList: List<SeasonInfo> = emptyList(),
    val resourceDetectors: List<ResourceDetector> = emptyList(),
    val blurHash: String? = null,
    val averageHue: String? = null,
    val backdrop: String? = null,
    val deepLink: String = "",
    val itemType: String = "SUBJECT",
    val originalLanguage: String? = null,
    val englishTitle: String? = null,
    val englishDescription: String? = null,
    val productionCountries: List<String> = emptyList()
)

// Filter results carry subjectType rather than the app's isTvShow flag.
internal fun readCatalogIsTvShow(item: Map<*, *>): Boolean {
    val type = (item["subjectType"] ?: item["subject_type"] ?: item["type"])
        ?.toString()?.trim()?.lowercase(java.util.Locale.ROOT)
    val resource = item["resource"] as? Map<*, *>
    val sources = listOfNotNull(item, resource)
    val hasEpisodes = sources.any { source ->
        listOf("episodeCount", "totalEpisodes", "totalEpisode", "epNum", "maxEp").any { key ->
            (source[key]?.toString()?.toDoubleOrNull() ?: 0.0) > 1.0
        } || listOf("seasonList", "seasons", "episodeList", "episodes").any { key ->
            (source[key] as? List<*>)?.isNotEmpty() == true
        }
    }
    return when {
        type?.toDoubleOrNull() == 2.0 || type in setOf("tv", "series", "tv series", "tv_show", "tvshow", "drama", "short tv", "short_tv", "short drama", "short_drama", "short series", "short_series", "minidrama", "mini drama") -> true
        item["isTvShow"] == true || hasEpisodes -> true
        else -> false
    }
}

// Original language is kept separately from available dubs. Do not infer it from the country.
internal fun readOriginalAudioLanguage(map: Map<*, *>): String? {
    for (key in listOf("originalLanguage", "original_language", "originalAudioLanguage", "original_audio_language", "originalLang", "originalLangCode")) {
        val raw = map[key]
        val value = when (raw) {
            is String -> raw
            is Map<*, *> -> (raw["name"] ?: raw["lanName"] ?: raw["language"] ?: raw["code"])?.toString()
            else -> null
        }
        if (!value.isNullOrBlank()) return value.trim()
    }
    return null
}

/** Only audio metadata is used; never infer language from country or subtitles. */
internal fun readCatalogAudioLabels(map: Map<*, *>): List<String> {
    val keys = listOf("dubs", "audioList", "audioLanguages", "audioLanguage", "audio_languages", "audio_language", "audio", "dubLanguages")
    fun labels(value: Any?): List<String> = when (value) {
        is String -> value.split(',', '/', ';', '|').map { it.trim() }.filter { it.isNotBlank() }
        is List<*> -> value.flatMap { labels(it) }
        is Map<*, *> -> labels(value["lanName"] ?: value["languageName"] ?: value["audioLanguage"] ?: value["language"] ?: value["name"] ?: value["lan"] ?: value["code"])
        else -> emptyList()
    }
    return keys.flatMap { labels(map[it]) }.distinct()
}

internal fun isAudioLanguageCategory(categoryId: Int): Boolean = categoryId == 15 || categoryId == 22

internal fun MovieSubject.matchesAudioLanguageCategory(categoryId: Int): Boolean {
    if (!isAudioLanguageCategory(categoryId)) return true
    if (itemType.uppercase(java.util.Locale.ROOT) in setOf("FILTER", "STAFF", "COLLECTION")) return false
    val labels = listOfNotNull(originalLanguage) + dubs + resourceDetectors.map { it.name }
    return labels.any { raw ->
        val label = raw.lowercase(java.util.Locale.ROOT).trim()
        if (Regex("""\b(subtitles?|subbed|subs?|captions?|cc)\b""").containsMatchIn(label)) return@any false
        val code = label.replace('_', '-').substringBefore('-')
        val localeTag = Regex("""^[a-z]{2,3}(?:[-_][a-z0-9]{2,8})*$""").matches(label)
        when (categoryId) {
            15 -> Regex("""\bhindi\b""").containsMatchIn(label) ||
                label.contains("हिन्दी") || label.contains("हिंदी") || label.contains("হিন্দি") ||
                (localeTag && code in setOf("hi", "hin"))
            22 -> Regex("""\b(bangla|bengali)\b""").containsMatchIn(label) ||
                label.contains("বাংলা") ||
                (localeTag && code in setOf("bn", "ben"))
            else -> false
        }
    }
}

@JsonClass(generateAdapter = true)
data class Episode(
    val episodeId: String,
    val title: String,
    val episodeNumber: Int,
    val seasonNumber: Int,
    val duration: String = "45 min",
    val stillPath: String = ""
)

@JsonClass(generateAdapter = true)
data class ResourceDetector(
    val resourceId: String,
    val name: String
)

@JsonClass(generateAdapter = true)
data class PlayInfo(
    val streamList: List<StreamItem> = emptyList(),
    val subTitleList: List<SubtitleItem> = emptyList(),
    val skipIntroStartSec: Int? = null,
    val skipIntroEndSec: Int? = null,
    // Actual playable source URLs returned by the provider, not synthesized quality variants.
    val sourceList: List<StreamItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class StreamItem(
    val quality: String, // 720p, 1080p, 4K
    val url: String,
    val size: String = "1.2 GB",
    val cookie: String = ""
)

@JsonClass(generateAdapter = true)
data class SubtitleItem(
    val language: String,
    val url: String,
    val format: String = "vtt"
)

@JsonClass(generateAdapter = true)
data class SubjectDetailResponse(
    val code: Int = 200,
    val message: String = "success",
    val data: MovieSubject? = null,
    val resourceDetectors: List<ResourceDetector> = emptyList()
)

@JsonClass(generateAdapter = true)
data class SearchData(
    val list: List<MovieSubject> = emptyList(),
    val items: List<MovieSubject> = emptyList()
)

@JsonClass(generateAdapter = true)
data class SearchResponse(
    val code: Int = 200,
    val data: SearchData? = null
)

@JsonClass(generateAdapter = true)
data class CategorySection(
    val title: String = "",
    val type: String = "SUBJECTS_MOVIE",
    val items: List<MovieSubject> = emptyList(),
    val deepLink: String = "",
    val rankingListId: String = "",
    val cardShape: String = "PORTRAIT"
)

data class StaffProfile(
    val staffId: String,
    val name: String,
    val role: String = "",
    val avatar: String = "",
    val bio: String = "",
    val filmography: List<MovieSubject> = emptyList()
)

data class CollectionDetail(
    val title: String,
    val bannerUrl: String = "",
    val items: List<MovieSubject> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RankingCategory(
    val name: String = "",
    val type: String = ""
)

@JsonClass(generateAdapter = true)
data class HomeListData(
    val list: List<MovieSubject> = emptyList(),
    val items: List<MovieSubject> = emptyList(),
    val sections: List<CategorySection> = emptyList(),
    val categories: List<RankingCategory> = emptyList()
)

@JsonClass(generateAdapter = true)
data class HomeListResponse(
    val code: Int = 200,
    val data: HomeListData? = null
)

@JsonClass(generateAdapter = true)
data class LoginApiRequest(
    val account: String,
    val password: String,
    val authType: Int = 1
)

@JsonClass(generateAdapter = true)
data class RegisterApiRequest(
    val account: String,
    val password: String,
    val otp: String,
    val authType: Int = 1
)

@JsonClass(generateAdapter = true)
data class OtpApiRequest(
    val account: String,
    val authType: Int = 1,
    val type: Int = 1
)

@JsonClass(generateAdapter = true)
data class UserProfile(
    val username: String = "",
    val nickname: String = "",
    val avatar: String = "",
    val email: String = "",
    val vip: Int = 0,
    val userId: String = "",
    val vipExpire: String = "",
    val vipDaysLeft: Int = 0,
    val vipPoint: Int = 0,
    val wantToSeeCount: Int = 0,
    val haveSeenCount: Int = 0,
    val favoriteCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class AuthResponse(
    val status: String = "success",
    val message: String = "",
    val token: String? = null,
    val user: UserProfile? = null
)

@JsonClass(generateAdapter = true)
data class UserInfoResponse(
    val logged_in: Boolean = false,
    val mode: String = "Guest Access",
    val user: UserProfile? = null,
    val session_id: String? = null
)

class MovieSubjectAdapter {
    @FromJson
    fun fromJson(map: Map<String, Any?>): MovieSubject {
        val item = (map["subject"] as? Map<String, Any?>) ?: map

        val id = (item["subjectId"] ?: item["id"] ?: "").toString()
        
        val name = (
            item["title"] ?: 
            item["name"] ?: 
            item["subjectName"] ?: 
            item["subject_name"] ?: 
            item["categoryName"] ?: 
            item["content"] ?: 
            item["keyword"] ?: 
            item["keywordName"] ?: 
            item["itemName"] ?: 
            item["show_name"] ?: 
            item["showTitle"] ?: 
            item["titleName"] ?: 
            item["title_en"] ?: 
            item["tag"] ?: 
            item["label"] ?: 
            map["title"] ?:
            map["name"] ?:
            "Unknown"
        ).toString()

        var posterUrl = ""
        val poster = item["poster"]
        if (poster is Map<*, *>) {
            posterUrl = poster["url"]?.toString() ?: poster["webpUrl"]?.toString() ?: poster["thumbUrl"]?.toString() ?: ""
        } else if (poster is String) {
            posterUrl = poster
        }
        if (posterUrl.isEmpty()) {
            val cover = item["cover"]
            if (cover is Map<*, *>) {
                posterUrl = cover["url"]?.toString() ?: cover["webpUrl"]?.toString() ?: cover["thumbUrl"]?.toString() ?: ""
            } else if (cover is String) {
                posterUrl = cover
            }
        }
        if (posterUrl.isEmpty()) {
            val hp = item["horizontalPoster"] ?: item["horizontalCover"]
            if (hp is Map<*, *>) {
                posterUrl = hp["url"]?.toString() ?: hp["webpUrl"]?.toString() ?: hp["thumbUrl"]?.toString() ?: ""
            } else if (hp is String) {
                posterUrl = hp
            }
        }
        if (posterUrl.startsWith("//")) {
            posterUrl = "https:$posterUrl"
        }

        var backdropUrl: String? = null
        val hpMap = item["horizontalPoster"] ?: item["horizontalCover"] ?: item["banner"]
        if (hpMap is Map<*, *>) {
            backdropUrl = hpMap["url"]?.toString() ?: hpMap["webpUrl"]?.toString() ?: hpMap["thumbUrl"]?.toString()
        } else if (hpMap is String && hpMap.isNotBlank()) {
            backdropUrl = hpMap
        }
        if (backdropUrl.isNullOrBlank()) {
            val coverMap = item["cover"] ?: item["poster"]
            if (coverMap is Map<*, *>) {
                backdropUrl = coverMap["url"]?.toString() ?: coverMap["webpUrl"]?.toString()
            }
        }
        if (backdropUrl != null && backdropUrl.startsWith("//")) {
            backdropUrl = "https:$backdropUrl"
        }

        var blurHash: String? = null
        var averageHue: String? = null

        val coverMaps = listOfNotNull(
            item["cover"] as? Map<*, *>,
            item["poster"] as? Map<*, *>,
            item["horizontalPoster"] as? Map<*, *>,
            item["horizontalCover"] as? Map<*, *>
        )
        for (cm in coverMaps) {
            if (blurHash == null) {
                blurHash = (cm["thumbnail"] ?: cm["blurHash"])?.toString()
            }
            if (averageHue == null) {
                averageHue = (cm["averageHueDark"] ?: cm["averageHueLight"] ?: cm["averageHue"])?.toString()
            }
        }
        if (blurHash == null) {
            blurHash = (item["blurHash"] ?: item["thumbnail"] ?: map["blurHash"])?.toString()
        }
        if (averageHue == null) {
            averageHue = (item["averageHue"] ?: item["averageHueDark"] ?: map["averageHue"])?.toString()
        }

        val ratingRaw = (item["imdbRatingValue"] ?: item["imdbRate"] ?: item["starRating"] ?: item["score"] ?: map["rating"])?.toString()?.trim()
        val rating = if (ratingRaw.isNullOrEmpty() || ratingRaw.equals("null", ignoreCase = true) || ratingRaw == "0" || ratingRaw == "0.0") null else ratingRaw
        
        val releaseDateRaw = (item["releaseDate"] ?: item["releaseTime"] ?: item["year"] ?: map["year"])?.toString()?.trim()
        val year = when {
            releaseDateRaw.isNullOrEmpty() || releaseDateRaw.equals("null", ignoreCase = true) -> null
            releaseDateRaw.length >= 4 -> releaseDateRaw.substring(0, 4)
            else -> releaseDateRaw
        }

        val isTvShow = readCatalogIsTvShow(item) || readCatalogIsTvShow(map)

        val resource = (item["resource"] ?: map["resource"]) as? Map<*, *>
        val seasonListRaw = resource?.get("seasons") ?: resource?.get("seasonList")
            ?: item["seasonList"] ?: item["seasons"] ?: map["seasonList"] ?: map["seasons"]
        val totalSeasonsVal = (item["seasonCount"] ?: 1)
        var totalSeasons = when (totalSeasonsVal) {
            is Number -> totalSeasonsVal.toInt()
            is String -> totalSeasonsVal.toIntOrNull() ?: 1
            else -> 1
        }
        if (seasonListRaw is List<*>) {
            if (seasonListRaw.size > totalSeasons) {
                totalSeasons = seasonListRaw.size
            }
        }

        val durationVal = item["duration"] ?: item["runtime"] ?: item["minute"] ?: map["duration"]
        val duration = when {
            durationVal == null || durationVal.toString().isBlank() || durationVal.toString().equals("null", ignoreCase = true) || durationVal == 0 || durationVal == "0" -> null
            durationVal is Number -> if (durationVal.toInt() > 0) "${durationVal.toInt()} min" else null
            else -> {
                val str = durationVal.toString().trim()
                if (str.all { it.isDigit() }) "$str min" else str
            }
        }

        val description = (item["description"] ?: item["synopsis"] ?: item["overview"] ?: map["description"] ?: "").toString()
        val englishTitle = readEnglishMetadata(item, map, listOf("englishTitle", "titleEn", "title_en", "enTitle", "englishName", "name_en", "nameEn"), listOf("title", "name"))
        val englishDescription = readEnglishMetadata(item, map, listOf("englishDescription", "descriptionEn", "description_en", "enDescription", "synopsis_en", "englishSynopsis", "overview_en"), listOf("description", "synopsis", "overview"))

        // Cast mapping
        val castList = mutableListOf<CastMember>()
        val seenNames = mutableSetOf<String>()
        val staffList = item["cast"] ?: item["staffList"] ?: item["actorList"]
        if (staffList is List<*>) {
            for (staff in staffList) {
                if (staff is Map<*, *>) {
                    val staffName = (staff["name"] ?: staff["actorName"] ?: "").toString().trim()
                    if (staffName.isNotEmpty() && !seenNames.contains(staffName)) {
                        seenNames.add(staffName)
                        val role = (staff["character"] ?: staff["role"] ?: "Cast").toString()
                        val avatar = (staff["avatarUrl"] ?: staff["avatar"] ?: staff["photo"] ?: staff["poster"] ?: "").toString()
                        castList.add(CastMember(name = staffName, role = role, avatar = avatar))
                    }
                } else if (staff is String) {
                    val staffName = staff.trim()
                    if (staffName.isNotEmpty() && !seenNames.contains(staffName)) {
                        seenNames.add(staffName)
                        castList.add(CastMember(name = staffName))
                    }
                }
            }
        }

        // Genres mapping
        val genresList = mutableListOf<String>()
        val genresRaw = item["genres"] ?: item["cats"] ?: item["category"]
        if (genresRaw is List<*>) {
            for (g in genresRaw) {
                if (g != null) genresList.add(g.toString())
            }
        } else if (genresRaw is String) {
            genresList.addAll(genresRaw.split(",").map { it.trim() })
        }

        // Resource Detectors mapping
        val detectorsList = mutableListOf<ResourceDetector>()
        val detectorsRaw = item["resourceDetectors"] ?: map["resourceDetectors"]
        if (detectorsRaw is List<*>) {
            for (det in detectorsRaw) {
                if (det is Map<*, *>) {
                    val resourceId = (det["resourceId"] ?: "").toString()
                    val detName = (det["name"] ?: "").toString()
                    if (resourceId.isNotEmpty()) {
                        detectorsList.add(ResourceDetector(resourceId, detName))
                    }
                }
            }
        }

        // Season List mapping
        val seasonList = mutableListOf<SeasonInfo>()
        if (seasonListRaw is List<*>) {
            for (s in seasonListRaw) {
                if (s is Map<*, *>) {
                    val seasonNum = (s["season"] ?: s["seasonNumber"] ?: s["se"] ?: 1).toString().toDoubleOrNull()?.toInt() ?: 1
                    val epsList = mutableListOf<EpisodeInfo>()
                    val episodeListRaw = s["episodeList"] ?: s["episodes"] ?: s["allEp"] ?: s["epList"] ?: s["list"] ?: s["items"]
                    if (episodeListRaw is List<*>) {
                        for (ep in episodeListRaw) {
                            if (ep is Map<*, *>) {
                                val epNum = (ep["episode"] ?: ep["episodeNumber"] ?: ep["ep"] ?: ep["number"] ?: ep["epNo"])?.toString()?.toDoubleOrNull()?.toInt() ?: 0
                                val epTitle = (ep["title"] ?: ep["name"] ?: "Episode $epNum").toString()
                                val epDuration = (ep["duration"] ?: ep["runtime"] ?: "").toString()
                                val epStill = (ep["stillPath"] ?: ep["poster"] ?: "").toString()
                                if (epNum > 0) epsList.add(EpisodeInfo(episode = epNum, title = epTitle, duration = epDuration, stillPath = epStill))
                            } else {
                                val epNum = ep?.toString()?.toDoubleOrNull()?.toInt() ?: 0
                                if (epNum > 0) epsList.add(EpisodeInfo(episode = epNum, title = "Episode $epNum"))
                            }
                        }
                    }
                    val resEpCounts = mutableMapOf<String, Int>()
                    val resList = (s["resolutions"] as? List<*>)?.mapNotNull { r ->
                        if (r is Map<*, *>) {
                            val resVal = (r["resolution"] as? Number)?.toInt() ?: r["resolution"]?.toString()?.toIntOrNull()
                            val epVal = (r["epNum"] as? Number)?.toInt() ?: r["epNum"]?.toString()?.toIntOrNull() ?: 0
                            if (resVal != null) {
                                resEpCounts[resVal.toString()] = epVal
                                resVal
                            } else null
                        } else if (r is Number) {
                            r.toInt()
                        } else {
                            r?.toString()?.toIntOrNull()
                        }
                    } ?: emptyList()
                    val existingCounts = (s["resolutionEpCounts"] as? Map<*, *>)?.mapNotNull { (k, v) ->
                        val key = k?.toString() ?: return@mapNotNull null
                        val count = (v as? Number)?.toInt() ?: v?.toString()?.toIntOrNull() ?: 0
                        key to count
                    }?.toMap() ?: emptyMap()
                    resEpCounts.putAll(existingCounts)
                    val explicitCount = listOf("episodeCount", "epNum", "totalEpisodes", "totalEpisode", "episodeNum", "maxEpisode", "allEp")
                        .mapNotNull { key -> s[key]?.toString()?.toDoubleOrNull()?.toInt() }
                        .maxOrNull() ?: 0
                    val count = maxOf(explicitCount, resEpCounts.values.maxOrNull() ?: 0).coerceIn(0, 10000)
                    val known = epsList.distinctBy { it.episode }.associateBy { it.episode }
                    val merged = if (count > known.size) (1..count).map { ep -> known[ep] ?: EpisodeInfo(ep, "Episode $ep") } + known.values.filter { it.episode > count }
                        else known.values.toList()
                    seasonList.add(SeasonInfo(season = seasonNum, episodeList = merged.sortedBy { it.episode }, resolutions = resList, resolutionEpCounts = resEpCounts))
                }
            }
        }

        // Use an explicit top-level episode count only for a single season.
        if (isTvShow && seasonList.size <= 1 && totalSeasons <= 1) {
            val declared = listOfNotNull(resource, item, map).flatMap { source ->
                listOf("episodeCount", "totalEpisodes", "totalEpisode", "epNum").mapNotNull { key -> source[key]?.toString()?.toDoubleOrNull()?.toInt() }
            }.maxOrNull()?.coerceIn(0, 10000) ?: 0
            val old = seasonList.firstOrNull() ?: SeasonInfo(1)
            if (declared > old.episodeList.size) {
                val known = old.episodeList.associateBy { it.episode }
                if (known.keys.all { it in 1..declared }) {
                    seasonList.clear()
                    seasonList.add(old.copy(episodeList = (1..declared).map { known[it] ?: EpisodeInfo(it, "Episode $it") }))
                }
            }
        }

        val dubsList = (readCatalogAudioLabels(item) + readCatalogAudioLabels(map)).distinct()

        val deepLink = (item["deepLink"] ?: map["deepLink"] ?: item["url"] ?: map["url"] ?: "").toString()
        val itemTypeRaw = (item["itemType"] ?: map["itemType"] ?: "").toString().trim()
        val itemType = when {
            itemTypeRaw.isNotEmpty() -> itemTypeRaw
            deepLink.contains("/home/category", ignoreCase = true) || deepLink.contains("categoryType=", ignoreCase = true) -> "COLLECTION"
            deepLink.contains("/movie/detail", ignoreCase = true) -> "SUBJECT"
            else -> "SUBJECT"
        }

        return MovieSubject(
            id = id,
            name = name,
            poster = posterUrl,
            description = description,
            rating = rating,
            year = year,
            genres = genresList.map(::englishCatalogLabel).distinct(),
            isTvShow = isTvShow,
            totalSeasons = totalSeasons,
            duration = duration,
            cast = castList,
            dubs = dubsList,
            seasonList = seasonList,
            resourceDetectors = detectorsList,
            blurHash = blurHash,
            averageHue = averageHue,
            backdrop = backdropUrl,
            deepLink = deepLink,
            itemType = itemType,
            originalLanguage = readOriginalAudioLanguage(item) ?: readOriginalAudioLanguage(map),
            englishTitle = englishTitle,
            englishDescription = englishDescription,
            productionCountries = readProductionCountries(item) + readProductionCountries(map)
        )
    }

    @ToJson
    fun toJson(subject: MovieSubject): Map<String, Any?> {
        return mapOf(
            "id" to subject.id,
            "name" to subject.name,
            "poster" to subject.poster,
            "description" to subject.description,
            "rating" to subject.rating,
            "year" to subject.year,
            "genres" to subject.genres,
            "isTvShow" to subject.isTvShow,
            "totalSeasons" to subject.totalSeasons,
            "duration" to subject.duration,
            "cast" to subject.cast,
            "dubs" to subject.dubs,
            "blurHash" to subject.blurHash,
            "averageHue" to subject.averageHue,
            "backdrop" to subject.backdrop,
            "deepLink" to subject.deepLink,
            "itemType" to subject.itemType,
            "originalLanguage" to subject.originalLanguage,
            "englishTitle" to subject.englishTitle,
            "englishDescription" to subject.englishDescription,
            "productionCountries" to subject.productionCountries,
            "seasonList" to subject.seasonList.map { s ->
                mapOf(
                    "season" to s.season,
                    "resolutions" to s.resolutions,
                    "resolutionEpCounts" to s.resolutionEpCounts,
                    "episodeList" to s.episodeList.map { ep ->
                        mapOf(
                            "episode" to ep.episode,
                            "title" to ep.title,
                            "duration" to ep.duration,
                            "stillPath" to ep.stillPath
                        )
                    }
                )
            },
            "resourceDetectors" to subject.resourceDetectors.map { det ->
                mapOf(
                    "resourceId" to det.resourceId,
                    "name" to det.name
                )
            }
        )
    }
}

@JsonClass(generateAdapter = true)
data class WatchlistItemSubject(
    val subjectId: String = "",
    val subjectType: Int = 1,
    val title: String = "",
    val cover: Map<String, String>? = null,
    val imdbRatingValue: String = "",
    val releaseDate: String = ""
)

@JsonClass(generateAdapter = true)
data class WatchlistItem(
    val type: Int = 0,
    val subject: WatchlistItemSubject? = null
)

@JsonClass(generateAdapter = true)
data class WatchlistData(
    val items: List<WatchlistItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class WatchlistResponse(
    val code: Int = 0,
    val message: String = "",
    val data: WatchlistData? = null
)

@JsonClass(generateAdapter = true)
data class WantToSeeRequest(
    val subjectId: String,
    val action: Int,
    val subjectType: Int
)

@JsonClass(generateAdapter = true)
data class CommonResponse(
    val code: Int = 0,
    val message: String = ""
)

@JsonClass(generateAdapter = true)
data class SearchSuggestionsResponse(
    val code: Int = 0,
    val data: List<String> = emptyList()
)

private fun readEnglishMetadata(item: Map<*, *>, root: Map<*, *>, explicitKeys: List<String>, fields: List<String>): String? {
    fun english(value: Any?): String? = (value as? String)?.trim()?.takeIf {
        it.isNotEmpty() && !it.equals("null", true) && isLatinDisplayText(it)
    }
    for (source in listOf(item, root)) {
        explicitKeys.firstNotNullOfOrNull { english(source[it]) }?.let { return it }
        for (field in fields) {
            val localized = source[field] as? Map<*, *> ?: continue
            listOf("en", "en-US", "en_US", "en-GB", "English").firstNotNullOfOrNull { english(localized[it]) }?.let { return it }
        }
        for (key in listOf("translations", "localizations", "localized")) {
            val localized = source[key] as? Map<*, *> ?: continue
            for (language in listOf("en", "en-US", "en_US", "en-GB", "English")) {
                val entry = localized[language] as? Map<*, *> ?: continue
                fields.firstNotNullOfOrNull { english(entry[it]) }?.let { return it }
            }
        }
    }
    return null
}

/** Filter catalog titles by explicit production metadata, not viewers or cast nationality. */
internal fun readProductionCountries(source: Map<*, *>): List<String> {
    fun flatten(raw: Any?, depth: Int = 0): List<String> {
        if (depth > 4) return emptyList()
        return when (raw) {
            is String -> raw.split(',', '/', '|', ';', '•').map { it.trim() }.filter { it.isNotEmpty() }
            is Iterable<*> -> raw.flatMap { flatten(it, depth + 1) }
            is Map<*, *> -> listOf("name", "countryName", "englishName", "code", "iso", "iso2", "iso3", "iso_3166_1", "countryCode", "value")
                .flatMap { flatten(raw[it], depth + 1) }
            else -> emptyList()
        }
    }
    return listOf("productionCountries", "production_countries", "productionCountry", "originCountry", "origin_country", "countryOfOrigin", "country", "countries", "countryName", "countryCode", "countryList", "area", "areaList")
        .flatMap { flatten(source[it]) }.distinct()
}

internal fun isNigeriaCatalogLabel(label: String): Boolean {
    val normalized = label.trim().lowercase(java.util.Locale.ROOT).replace(Regex("""\s*\((?:ng|nga)\)$"""), "").trim()
    return normalized in setOf("ng", "nga", "nigeria", "nigerian", "nollywood", "নাইজেরিয়া", "নাইজেরিয়া", "নলিউড") ||
        Regex("""(?i)\bnollywood\b|\bnigerian\s+(?:movies?|films?|series|dramas?|cinema|tv|content)\b""").containsMatchIn(normalized)
}

internal fun isNigeriaCatalogItem(source: Map<*, *>): Boolean {
    val subject = source["subject"] as? Map<*, *> ?: source
    return (readProductionCountries(subject) + readProductionCountries(source)).any(::isNigeriaCatalogLabel) ||
        listOf(subject, source).any { item ->
            listOf("genres", "genre", "tags", "tagList", "categoryList", "categoryName").any { key ->
                val raw = item[key]
                val labels = if (raw is Iterable<*>) raw.mapNotNull { if (it is Map<*, *>) (it["name"] ?: it["title"])?.toString() else it?.toString() }
                    else raw?.toString()?.split(',', '/', '|', '•').orEmpty()
                labels.any(::isNigeriaCatalogLabel)
            }
        }
}

internal fun MovieSubject.isNigeriaCatalogTitle(): Boolean =
    productionCountries.any(::isNigeriaCatalogLabel) || genres.any(::isNigeriaCatalogLabel) ||
        (itemType != "SUBJECT" && isNigeriaCatalogLabel(name))


// Resolve country names separately from genres and languages so that codes like
// IN, US and JP do not affect unrelated catalog text. Keep raw metadata intact.
private val countryNameAliases by lazy {
    val aliases = mutableMapOf<String, String>()
    val root = java.util.Locale.ROOT
    val locales = listOf(java.util.Locale.ENGLISH, java.util.Locale("bn"), java.util.Locale("hi"),
        java.util.Locale("zh"), java.util.Locale("ja"), java.util.Locale("ko"))
    for (code in java.util.Locale.getISOCountries()) {
        val country = java.util.Locale("", code)
        val english = country.getDisplayCountry(java.util.Locale.ENGLISH)
        if (english.isBlank()) continue
        aliases[code.lowercase(root)] = english
        runCatching { country.isO3Country }.getOrNull()?.let { aliases[it.lowercase(root)] = english }
        locales.forEach { locale ->
            country.getDisplayCountry(locale).takeIf { it.isNotBlank() }?.let {
                aliases[it.lowercase(root)] = english
            }
        }
    }
    aliases.putAll(mapOf(
        "সব" to "All", "সকল" to "All", "সমস্ত" to "All", "all" to "All",
        "ভারত" to "India", "বাংলাদেশ" to "Bangladesh", "আমেরিকা" to "United States",
        "মার্কিন যুক্তরাষ্ট্র" to "United States", "যুক্তরাষ্ট্র" to "United States",
        "মার্কিন যুক্তরাজ্য" to "United Kingdom", "যুক্তরাজ্য" to "United Kingdom",
        "uk" to "United Kingdom", "usa" to "United States", "জাপান" to "Japan",
        "চীন" to "China", "চায়না" to "China", "কোরিয়া" to "Korea", "কোরিয়া" to "Korea",
        "দক্ষিণ কোরিয়া" to "South Korea", "দক্ষিণ কোরিয়া" to "South Korea",
        "উত্তর কোরিয়া" to "North Korea", "পাকিস্তান" to "Pakistan",
        "থাইল্যান্ড" to "Thailand", "তুরস্ক" to "Turkey", "তুর্কিয়ে" to "Turkey",
        "ফ্রান্স" to "France", "জার্মানি" to "Germany", "রাশিয়া" to "Russia",
        "ইন্দোনেশিয়া" to "Indonesia", "ফিলিপাইন" to "Philippines", "মালয়েশিয়া" to "Malaysia",
        "অস্ট্রেলিয়া" to "Australia", "নাইজেরিয়া" to "Nigeria", "নাইজেরিয়া" to "Nigeria",
        "korea" to "Korea", "kr" to "South Korea", "kor" to "South Korea",
        "republic of korea" to "South Korea", "korea, republic of" to "South Korea"
    ))
    aliases
}

internal fun englishCountryLabel(raw: String): String {
    val label = raw.trim()
    if (label.isBlank() || label.equals("null", true)) return ""
    val key = label.lowercase(java.util.Locale.ROOT)
    return countryNameAliases[key] ?: label.takeIf { isLatinDisplayText(it) }.orEmpty()
}

// Shared catalog label normalization for localized API metadata.
internal fun englishCatalogLabel(raw: String): String {
    val label = raw.trim()
    return when (label.lowercase(java.util.Locale.ROOT)) {
        "অ্যানিমেশন", "এনিমেশন", "animation", "animated" -> "Animation"
        "অ্যানিমে", "এনিমে", "আনিমে", "anime", "japanese anime", "অ্যানিমে anime", "anime অ্যানিমে", "এনিমে anime", "anime এনিমে" -> "Anime"
        "কমেডি", "হাস্যরস", "comedy" -> "Comedy"
        "ক্রীড়া", "ক্রীড়া", "খেলাধুলা", "sports", "sport" -> "Sports"
        "অ্যাডভেঞ্চার", "অভিযান", "adventure" -> "Adventure"
        "অ্যাকশন", "একশন", "action" -> "Action"
        "ড্রামা", "নাটক", "drama" -> "Drama"
        "রোমান্স", "প্রেম", "romance" -> "Romance"
        "থ্রিলার", "thriller" -> "Thriller"
        "হরর", "ভৌতিক", "horror" -> "Horror"
        "রহস্য", "mystery" -> "Mystery"
        "অপরাধ", "ক্রাইম", "crime" -> "Crime"
        "ফ্যান্টাসি", "fantasy" -> "Fantasy"
        "বিজ্ঞান কল্পকাহিনী", "বিজ্ঞান কল্পকাহিনি", "সাই-ফাই", "science fiction", "sci-fi" -> "Sci-Fi"
        "পরিবার", "পারিবারিক", "family" -> "Family"
        "ইতিহাস", "ঐতিহাসিক", "history" -> "History"
        "সঙ্গীত", "সংগীত", "music" -> "Music"
        "যুদ্ধ", "war" -> "War"
        "ডকুমেন্টারি", "প্রামাণ্যচিত্র", "documentary" -> "Documentary"
        "সব", "সকল", "all" -> "All"
        "বাংলা", "বাঙালি", "bangla", "bengali" -> "Bengali"
        "জাপান", "japan" -> "Japan"
        "চীন", "china" -> "China"
        "কোরিয়া", "কোরিয়া", "korea" -> "Korea"
        "ভারত", "india" -> "India"
        "বাংলাদেশ", "bangladesh" -> "Bangladesh"
        "যুক্তরাষ্ট্র", "united states" -> "United States"
        "যুক্তরাজ্য", "united kingdom" -> "United Kingdom"
        else -> label
    }
}
internal fun MovieSubject.matchesCineflixTab(tab: Int): Boolean {
    if (itemType.uppercase(java.util.Locale.ROOT) in setOf("FILTER", "STAFF", "COLLECTION")) return false
    val labels = genres.map { englishCatalogLabel(it) }
    val anime = labels.any { it.equals("Anime", true) }
    val animated = anime || labels.any { it.equals("Animation", true) }
    val japan = productionCountries.any { englishCatalogLabel(it).equals("Japan", true) || it.equals("JP", true) || it.equals("JPN", true) }
    val japanese = originalLanguage?.lowercase(java.util.Locale.ROOT)?.let { it == "ja" || it == "jpn" || it == "japanese" || it.startsWith("ja-") } == true
    return when (tab) {
        2 -> !isTvShow && !animated
        5 -> isTvShow && !animated
        8 -> animated && (anime || japan || japanese)
        -102 -> isTvShow && !animated && labels.any { it.equals("Drama", true) }
        -103 -> animated
        else -> true
    }
}
