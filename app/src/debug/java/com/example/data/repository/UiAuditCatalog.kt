package com.example.data.repository

import com.example.BuildConfig
import com.example.data.model.*

/** Synthetic UI fixtures, compiled only into debug. Never contacts a catalog provider. */
internal object UiAuditCatalog {
    val enabled: Boolean get() = BuildConfig.CINEFLIX_UI_FIXTURES
    private const val base = "http://127.0.0.1:8765"
    private val titles = listOf(
        "Nature: Mountain Pass", "Nature: Midnight Coast", "Nature: Golden Valley",
        "Nature: City Lights", "Nature: Painted Sky", "Nature: Hidden Forest",
        "Nature: River Journey", "Nature: Quiet Island", "Nature: Northern Lights",
        "Nature: Desert Bloom", "Nature: Blue Horizon", "Nature: Moonrise"
    )
    private val colors = listOf("#274354", "#50364A", "#70533A", "#264B43", "#383F72", "#4B5136")
    private val audio = listOf(
        ResourceDetector("audit_en", "English (test)"),
        ResourceDetector("audit_hi", "Hindi (test)"),
        ResourceDetector("audit_bn", "Bangla (test)")
    )
    private val all: List<MovieSubject> by lazy {
        titles.mapIndexed { index, name ->
            val art = index % colors.size
            val series = index % 3 != 0
            val id = "ui_audit_${index + 1}"
            MovieSubject(
                id = id, name = name, englishTitle = name,
                poster = "android.resource://${BuildConfig.APPLICATION_ID}/drawable/ui_audit_poster_$art",
                backdrop = "android.resource://${BuildConfig.APPLICATION_ID}/drawable/ui_audit_banner_$art",
                description = "Synthetic CineFlix UI fixture. Original generated art and local test media only.",
                rating = "8.0", year = "2026",
                genres = listOf(if (index % 3 == 2) "Animation" else if (series) "Drama" else "Documentary"),
                isTvShow = series, totalSeasons = if (series) 2 else 1,
                duration = "45 sec", originalLanguage = "English",
                dubs = listOf("Hindi", "Bangla"), resourceDetectors = audio,
                averageHue = colors[art], productionCountries = listOf("Bangladesh"),
                seasonList = if (series) (1..2).map { season ->
                    SeasonInfo(season = season, episodeList = (1..12).map { ep ->
                        EpisodeInfo(episode = ep, title = "Test episode $ep", duration = "45 sec")
                    })
                } else emptyList()
            )
        }
    }
    fun movies(category: Int, page: Int): List<MovieSubject> {
        if (page != 1 || category == 9) return emptyList()
        return when (category) {
            2 -> all.filterNot { it.isTvShow }
            5, 18, 19 -> all.filter { it.isTvShow }
            8, 23, -103 -> all.filter { "Animation" in it.genres }
            else -> all
        }
    }
    fun sections(category: Int, page: Int): List<CategorySection> {
        val items = movies(category, page)
        if (items.isEmpty()) return emptyList()
        return listOf(
            CategorySection(title = "Hero Banner", type = "BANNER", items = items.take(4), cardShape = "WIDE"),
            CategorySection(title = "Trending Now", type = "TRENDING", items = items.take(8), cardShape = "RANKED"),
            CategorySection(title = "Test films and series", items = items.reversed()),
            CategorySection(title = "More to explore", items = items.drop(2) + items.take(2))
        )
    }
    fun detail(id: String): MovieSubject? = all.firstOrNull { it.id == id }
    fun episodes(id: String, season: Int): List<Episode> {
        val movie = detail(id) ?: return emptyList()
        if (!movie.isTvShow || season !in 1..2) return emptyList()
        return (1..12).map { ep ->
            Episode("${id}_S${season}_E$ep", "Test episode $ep", ep, season, "45 sec", movie.backdrop.orEmpty())
        }
    }
    fun search(query: String, page: Int): List<MovieSubject> =
        if (page != 1) emptyList() else all.filter { it.name.contains(query.trim(), ignoreCase = true) }
    fun playInfo(id: String): PlayInfo {
        if (detail(id) == null) return PlayInfo()
        val streams = listOf(
            StreamItem("360p", "$base/fixture-360.mp4", "Test video"),
            StreamItem("720p", "$base/fixture-720.mp4", "Test video")
        )
        return PlayInfo(streamList = streams, sourceList = streams,
            subTitleList = listOf(SubtitleItem("English (test)", "$base/fixture.vtt")))
    }
}
