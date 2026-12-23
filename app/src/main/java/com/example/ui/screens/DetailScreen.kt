package com.example.ui.screens

import com.example.data.model.englishUiText
import com.example.data.model.englishUiTitle
import com.example.data.model.englishUiDescription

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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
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
import com.example.data.model.isNigeriaCatalogTitle
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.model.StreamItem
import com.example.data.model.SubtitleItem
import com.example.ui.theme.*
import com.example.ui.components.UniversalDownloadSheet
import com.example.ui.viewmodel.MovieViewModel
import com.example.ui.viewmodel.ActiveDownload
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(viewModel: MovieViewModel) {
    val subject = viewModel.selectedSubject ?: return
    val displayTitle = subject.englishUiTitle()
    val displayDescription = subject.englishUiDescription()
    val displayGenres = subject.genres.map(::englishDetailLabel).distinct()
    val isFav by viewModel.isFavoriteFlow(subject.id).collectAsState(false)
    val historyEntries by viewModel.historyList.collectAsState()
    val episodeProgress = remember(historyEntries, subject.id, viewModel.originalSubjectDetail?.id) {
        val ids = listOfNotNull(subject.id, viewModel.originalSubjectDetail?.id).map { it.removePrefix("moviebox_").removePrefix("castle_").removePrefix("anifam_").removePrefix("mxplayer_") }.toSet()
        historyEntries.filter { it.isTvShow && it.subjectId.removePrefix("moviebox_").removePrefix("castle_").removePrefix("anifam_").removePrefix("mxplayer_") in ids && it.totalTime > 0L }
            .groupBy { it.season to it.episode }.mapValues { (_, entries) -> entries.maxOf { (it.seeTime.toFloat() / it.totalTime).coerceIn(0f, 1f) } }
    }
    val context = LocalContext.current
    // Autoplay only once for each opened title, after metadata and episodes arrive.
    var autoStarted by rememberSaveable(viewModel.detailsSession) { mutableStateOf(false) }
    LaunchedEffect(viewModel.detailsSession, viewModel.isLoadingDetails, viewModel.isLoadingEpisodes, viewModel.episodesList, viewModel.playInfo) {
        if (autoStarted || viewModel.isLoadingDetails || viewModel.isLoadingEpisodes) return@LaunchedEffect
        if (viewModel.playInfo != null) {
            autoStarted = true
            return@LaunchedEffect
        }
                if (subject.isTvShow) {
            val first = viewModel.episodesList.firstOrNull() ?: return@LaunchedEffect
            autoStarted = true
            viewModel.selectEpisode(first)
        } else {
            autoStarted = true
            viewModel.selectMovieDirect()
        }
    }
    val detailsScroll = rememberLazyListState()
    var showInfo by rememberSaveable(subject.id) { mutableStateOf(false) }
    LaunchedEffect(viewModel.detailsSession) { detailsScroll.scrollToItem(0) }
    var showAllEpisodes by rememberSaveable(viewModel.detailsSession, viewModel.selectedSeason) { mutableStateOf(false) }
    var episodeRange by rememberSaveable(viewModel.detailsSession, viewModel.selectedSeason) { mutableStateOf(0) }
    var audioMenu by remember { mutableStateOf(false) }
    var seasonMenu by remember { mutableStateOf(false) }
    fun requestPlayback() {
        if (viewModel.isLoadingDetails || viewModel.isLoadingEpisodes || viewModel.isPlaybackLoading) return
                if (subject.isTvShow) {
            (viewModel.currentEpisode ?: viewModel.episodesList.firstOrNull())?.let { viewModel.selectEpisode(it) }
                ?: viewModel.loadEpisodesForSeason(viewModel.selectedSeason)
        } else viewModel.selectMovieDirect()
    }
    var downloadOptions by remember(subject.id) { mutableStateOf<com.example.download.DownloadOptions?>(null) }
    var isPreparingDownload by remember(subject.id) { mutableStateOf(false) }
    val downloadScope = rememberCoroutineScope()

    fun openDownloadSheet(episode: Episode? = null) {
        if (isPreparingDownload) return
        isPreparingDownload = true
        downloadScope.launch {
            val options = runCatching { viewModel.prepareDownloadOptions(subject, episode) }.getOrNull()
            isPreparingDownload = false
            if (options == null) {
                android.widget.Toast.makeText(
                    context,
                    "Download options are unavailable for this title",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            } else {
                downloadOptions = options
            }
        }
    }

    // One Details screen: the original metadata list is hosted below the retained video surface.
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        PlayerScreen(
            viewModel = viewModel,
            onRequestPlay = { requestPlayback() },
            onRequestDownload = { episode ->
                openDownloadSheet(episode)
            },
            detailContent = {
                BackHandler(enabled = showAllEpisodes) { showAllEpisodes = false }
                LazyColumn(state = detailsScroll, modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                    // Keep the same Details content under the existing Mini Player.
                    item(key = "detail_information") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.width(3.dp).height(23.dp).background(Color(0xFFE50914), RoundedCornerShape(3.dp)))
                                Text(displayTitle, color = Color.White, fontSize = 18.sp, lineHeight = 22.sp,
                                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 2,
                                    overflow = TextOverflow.Ellipsis)
                                TextButton(onClick = { showInfo = true }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                                    Text("Info", color = Color(0xFFFF5964), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Icon(Icons.Filled.ChevronRight, null, tint = Color(0xFFFF5964), modifier = Modifier.size(16.dp))
                                }
                            }
                            val metadata = listOfNotNull(
                                subject.year?.takeIf { it.isNotBlank() && it != "Not available" },
                                subject.productionCountries.filter { it.isNotBlank() }.distinct().take(2).joinToString(", ").takeIf { it.isNotBlank() },
                                displayGenres.filter { it.isNotBlank() }.joinToString(", ").takeIf { it.isNotBlank() },
                                if (subject.isTvShow && viewModel.seasonsList.isNotEmpty()) "${viewModel.seasonsList.size} ${if (viewModel.seasonsList.size == 1) "Season" else "Seasons"}" else null
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp),
                                verticalAlignment = Alignment.Top) {
                                subject.rating?.takeIf { it.isNotBlank() && it !in listOf("Not available", "0", "0.0") }?.let { rating ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Filled.Star, null, tint = Color(0xFFFFD36A), modifier = Modifier.size(17.dp))
                                        Text(rating, color = Color(0xFFFFD36A), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Text(metadata.joinToString("  |  "), color = Color(0xFFBDBDBD), fontSize = 13.sp,
                                    modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DetailActionButton(
                                    label = if (isFav) "Saved" else "My List",
                                    icon = if (isFav) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                    modifier = Modifier.weight(1f),
                                    onClick = { viewModel.toggleFavorite(subject) }
                                )
                                DetailActionButton(label = "Share", icon = Icons.Filled.Share, modifier = Modifier.weight(1f),
                                    onClick = {
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "$displayTitle\\nCineFlix")
                                        }
                                        context.startActivity(Intent.createChooser(send, "Share title"))
                                    })
                                DetailActionButton(
                                    label = if (isPreparingDownload) "Preparing" else "Download",
                                    icon = Icons.Filled.Download,
                                    loading = isPreparingDownload,
                                    enabled = !isPreparingDownload && !viewModel.isLoadingDetails && (!subject.isTvShow || !viewModel.isLoadingEpisodes),
                                    modifier = Modifier.weight(1f).testTag("download_movie_button"),
                                    onClick = {
                                        openDownloadSheet(if (subject.isTvShow) viewModel.currentEpisode else null)
                                    }
                                )
                            }

                            if (viewModel.isLoadingDetails || viewModel.isLoadingEpisodes || viewModel.isPlaybackLoading) {
                                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Text(when {
                                        viewModel.isPlaybackLoading -> "Preparing video…"
                                        viewModel.isLoadingEpisodes -> "Loading episodes…"
                                        else -> "Loading details…"
                                    }, color = TextSecondary, fontSize = 12.sp)
                                }
                            }
                            val audioOptions = (viewModel.originalSubjectDetail?.resourceDetectors.orEmpty() +
                                subject.resourceDetectors + listOfNotNull(viewModel.selectedResource))
                                .distinctBy { it.resourceId }.filter { it.resourceId.isNotBlank() && it.name.isNotBlank() }
                            val hasAudio = audioOptions.isNotEmpty() || subject.dubs.isNotEmpty() || !subject.originalLanguage.isNullOrBlank()
                            if (hasAudio || subject.isTvShow) {
                                DetailSectionHeading("Resources", Modifier.padding(top = 6.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (hasAudio) {
                                        Box(Modifier.weight(1f)) {
                                            DetailResourceButton(
                                                label = englishDetailLabel(viewModel.selectedResource?.name ?: subject.originalLanguage ?: subject.dubs.firstOrNull() ?: "Original Audio"),
                                                icon = Icons.Filled.GraphicEq,
                                                enabled = audioOptions.isNotEmpty() && !viewModel.isLoadingDetails && !viewModel.isPlaybackLoading,
                                                onClick = { audioMenu = true }
                                            )
                                            DropdownMenu(expanded = audioMenu, onDismissRequest = { audioMenu = false },
                                                shape = RoundedCornerShape(18.dp), containerColor = com.example.ui.theme.CineflixPopupSurface,
                                                border = BorderStroke(1.dp, com.example.ui.theme.CineflixPopupBorder), tonalElevation = 0.dp) {
                                                audioOptions.forEach { option ->
                                                    DropdownMenuItem(
                                                        text = { Text(englishDetailLabel(option.name)) },
                                                        trailingIcon = {
                                                            if (option.resourceId == viewModel.selectedResource?.resourceId)
                                                                Icon(Icons.Filled.Check, contentDescription = "Selected")
                                                        },
                                                        onClick = {
                                                            audioMenu = false
                                                            viewModel.selectLanguageResource(option)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (subject.isTvShow) {
                                        Box(Modifier.weight(1f)) {
                                            DetailResourceButton(
                                                label = "Season ${viewModel.selectedSeason}",
                                                icon = Icons.Filled.Layers,
                                                enabled = viewModel.seasonsList.size > 1 && !viewModel.isLoadingEpisodes,
                                                onClick = { seasonMenu = true }
                                            )
                                            DropdownMenu(expanded = seasonMenu, onDismissRequest = { seasonMenu = false },
                                                shape = RoundedCornerShape(18.dp), containerColor = com.example.ui.theme.CineflixPopupSurface,
                                                border = BorderStroke(1.dp, com.example.ui.theme.CineflixPopupBorder), tonalElevation = 0.dp) {
                                                viewModel.seasonsList.forEach { season ->
                                                    DropdownMenuItem(
                                                        text = { Text("Season $season") },
                                                        trailingIcon = {
                                                            if (season == viewModel.selectedSeason) Icon(Icons.Filled.Check, contentDescription = "Selected")
                                                        },
                                                        onClick = {
                                                            seasonMenu = false
                                                            showAllEpisodes = false
                                                            if (season != viewModel.selectedSeason) viewModel.loadEpisodesForSeason(season)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
            // TV Show Episodes List Section
            if (subject.isTvShow) {
                if (viewModel.isLoadingEpisodes) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Loading episodes...",
                                    color = TextSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                } else if (viewModel.episodesList.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No episodes available for this season",
                                color = TextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                } else {
                    val episodes = viewModel.episodesList.distinctBy { it.episodeId }
                    val currentIndex = episodes.indexOfFirst { it.episodeId == viewModel.currentEpisode?.episodeId }.coerceAtLeast(0)
                    val previewEpisodes = episodes.drop((currentIndex / 12) * 12).take(12)
                    item(key = "episode_preview") {
                        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            val tileWidth = ((maxWidth - 40.dp) / 6).coerceAtLeast(36.dp)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(previewEpisodes, key = { it.episodeId }) { ep ->
                                    val playing = ep.episodeId == viewModel.currentEpisode?.episodeId
                                    val progress = episodeProgress[ep.seasonNumber to ep.episodeNumber] ?: 0f
                                    DetailEpisodeTile(ep.episodeNumber, playing, progress, Modifier.width(tileWidth)) {
                                        if (!playing) viewModel.selectEpisode(ep)
                                    }
                                }
                            }
                        }
                    }
                    if (episodes.size > 12) {
                        item {
                            OutlinedButton(onClick = {
                                episodeRange = currentIndex / 50
                                showAllEpisodes = !showAllEpisodes
                            }, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, Color(0xFF383838)), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
                                Text(if (showAllEpisodes) "Close All Episodes" else "All ${episodes.size} Episodes")
                            }
                        }
                        if (showAllEpisodes) {
                            val pageCount = (episodes.size + 49) / 50
                            val safePage = episodeRange.coerceIn(0, pageCount - 1)
                            if (pageCount > 1) item {
                                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(pageCount) { page ->
                                        val first = episodes[page * 50].episodeNumber
                                        val last = episodes[minOf((page + 1) * 50, episodes.size) - 1].episodeNumber
                                        FilterChip(selected = page == safePage, onClick = { episodeRange = page }, label = { Text("$first–$last") },
                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color.White, selectedLabelColor = Color.Black))
                                    }
                                }
                            }
                            items(episodes.drop(safePage * 50).take(50).chunked(5)) { row ->
                                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { ep ->
                                        val playing = ep.episodeId == viewModel.currentEpisode?.episodeId
                                        DetailEpisodeTile(ep.episodeNumber, playing,
                                            episodeProgress[ep.seasonNumber to ep.episodeNumber] ?: 0f, Modifier.weight(1f)) {
                                            if (!playing) viewModel.selectEpisode(ep)
                                            showAllEpisodes = false
                                        }
                                    }
                                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
            }
            val recommendations = filterDetailRecommendations(subject, viewModel.originalSubjectDetail, viewModel.detailRecommendations)
            if (recommendations.isNotEmpty()) {
                item(key = "for_you_heading") {
                    DetailSectionHeading("For You", Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                }
                item(key = "for_you_horizontal") {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val posterWidth = ((maxWidth - 50.dp) / 3).coerceIn(96.dp, 144.dp)
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            itemsIndexed(recommendations, key = { index, movie -> "${movie.id}:$index" }) { _, movie ->
                                Column(Modifier.width(posterWidth).clickable { viewModel.selectSubject(movie) }) {
                                    AsyncImage(model = movie.poster, contentDescription = movie.englishUiTitle(),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(0.68f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF181818)))
                                    Text(movie.englishUiTitle(),
                                        color = Color.White, fontSize = 12.sp, lineHeight = 15.sp,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 6.dp))
                                }
                            }
                        }
                    }
                }
            }
            // Bottom space
            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
                }
            }
        )

        if (showInfo && !viewModel.isInAppPlayerMinimized) {
            com.example.ui.theme.CineflixAlertDialog(onDismissRequest = { showInfo = false }, containerColor = com.example.ui.theme.CineflixPopupSurface,
                title = { Text(displayTitle, color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(listOfNotNull(subject.year, subject.duration, if (subject.isTvShow) "Series" else "Movie").filter { it.isNotBlank() }.joinToString("  |  "), color = Color(0xFFCCCCCC), fontSize = 13.sp)
                        if (displayGenres.isNotEmpty()) Text(displayGenres.joinToString(", "), color = Color(0xFFBBBBBB), fontSize = 13.sp)
                        Text(displayDescription.ifBlank { "Description unavailable" }, color = Color.White, fontSize = 14.sp, lineHeight = 21.sp)
                    }
                }, confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Close", color = Color.White) } })
        }
        downloadOptions?.takeUnless { viewModel.isInAppPlayerMinimized }?.let { options ->
            UniversalDownloadSheet(
                options = options,
                resolveVariant = { opts, resId, ep -> viewModel.resolveDownloadVariant(opts, resId, ep) },
                onDismiss = { downloadOptions = null },
                onConfirm = { choice ->
                    downloadOptions = null
                    viewModel.downloadWithChoice(context, options.subject, choice)
                }
            )
        }
    }
}

@Composable
private fun DetailResourceButton(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().height(44.dp),
        shape = RoundedCornerShape(12.dp), color = Color(0xFF191919),
        border = BorderStroke(1.dp, Color(0xFF333333))) {
        Row(Modifier.padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).background(Color(0xFF292929), RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color(0xFFE50914), modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(7.dp))
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.KeyboardArrowDown, null, tint = Color(0xFFAAAAAA), modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
private fun DetailEpisodeTile(number: Int, selected: Boolean, progress: Float, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(49.dp).clip(RoundedCornerShape(10.dp))
        .background(if (selected) Color(0xFF30171A) else Color(0xFF1A1A1A))
        .border(1.dp, if (selected) Color(0xFFE50914) else Color(0xFF303030), RoundedCornerShape(10.dp))
        .clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(number.toString().padStart(2, '0'), color = if (selected) Color.White else Color(0xFFB7B7B7),
            fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (progress > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress.coerceIn(0f, 1f))
            .height(2.dp).background(Color(0xFFE50914)))
    }
}

@Composable
private fun DetailSectionHeading(label: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(3.dp).height(21.dp).background(Color(0xFFE50914), RoundedCornerShape(3.dp)))
        Text(label, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DetailActionButton(label: String, icon: ImageVector, modifier: Modifier = Modifier,
    enabled: Boolean = true, loading: Boolean = false, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, modifier = modifier.height(40.dp),
        shape = RoundedCornerShape(12.dp), color = Color(0xFF181818), border = BorderStroke(1.dp, Color(0xFF393939))) {
        Row(Modifier.fillMaxSize().padding(horizontal = 5.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (loading) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            else Icon(icon, null, tint = if (enabled) Color.White else Color.Gray, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, color = if (enabled) Color.White else Color.Gray, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

internal fun filterDetailRecommendations(subject: MovieSubject, original: MovieSubject?, items: List<MovieSubject>): List<MovieSubject> {
    fun titleKey(name: String): String = name.lowercase(java.util.Locale.ROOT)
        .replace(Regex("""\s*[\[(][^\])]*(?:dubbed|hindi|english|bengali|bangla|tamil|telugu|korean|japanese|audio)[^\])]*[\])]"""), "")
        .replace(Regex("""\s+(?:hindi|english|bengali|bangla|tamil|telugu|korean|japanese)\s*(?:dubbed|dub)?$"""), "")
        .replace(Regex("""[^\p{L}\p{N}]"""), "")
    val related = listOfNotNull(subject, original)
    val ids = related.flatMap { listOf(it.id) + it.resourceDetectors.map { r -> r.resourceId.removePrefix("dub_") } }.toSet()
    val keys = related.map { titleKey(it.name) }.filter { it.isNotBlank() }.toSet()
    return items.filter { !it.isNigeriaCatalogTitle() && it.id !in ids && titleKey(it.name) !in keys }
        .distinctBy { titleKey(it.name).ifBlank { it.id } + "|" + it.year.orEmpty() }
}

private fun englishDetailLabel(value: String): String {
    val labels = mapOf(
        "বাংলা" to "Bengali", "বাংলা ডাব" to "Bengali Dub", "বাংলা ডাবিং" to "Bengali Dub",
        "হিন্দি" to "Hindi", "হিন্দি ডাব" to "Hindi Dub", "ইংরেজি" to "English",
        "তামিল" to "Tamil", "তেলুগু" to "Telugu", "কোরিয়ান" to "Korean",
        "জাপানি" to "Japanese", "চীনা" to "Chinese", "মূল ভাষা" to "Original",
        "অ্যাকশন" to "Action", "একশন" to "Action", "ড্রামা" to "Drama", "নাটক" to "Drama",
        "থ্রিলার" to "Thriller", "রহস্য" to "Mystery", "কমেডি" to "Comedy", "হাস্যরস" to "Comedy",
        "রোমান্স" to "Romance", "ভৌতিক" to "Horror", "হরর" to "Horror",
        "অ্যানিমেশন" to "Animation", "অ্যানিমে" to "Anime", "অ্যাডভেঞ্চার" to "Adventure",
        "অপরাধ" to "Crime", "পারিবারিক" to "Family", "ফ্যান্টাসি" to "Fantasy",
        "বিজ্ঞান কল্পকাহিনী" to "Science Fiction", "ডকুমেন্টারি" to "Documentary",
        "ইতিহাস" to "History", "যুদ্ধ" to "War", "সঙ্গীত" to "Music"
    )
    return labels[value.trim()] ?: englishUiText(value, "Unknown")
}
