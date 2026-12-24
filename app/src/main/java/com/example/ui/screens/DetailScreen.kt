package com.example.ui.screens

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
    val displayTitle = subject.englishTitle?.takeIf { it.isNotBlank() } ?: subject.name
    val displayDescription = subject.englishDescription?.takeIf { it.isNotBlank() } ?: subject.description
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
        if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) return@LaunchedEffect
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
    var showAllEpisodes by rememberSaveable(viewModel.detailsSession, viewModel.selectedSeason) { mutableStateOf(false) }
    var episodeRange by rememberSaveable(viewModel.detailsSession, viewModel.selectedSeason) { mutableStateOf(0) }
    var audioMenu by remember { mutableStateOf(false) }
    var seasonMenu by remember { mutableStateOf(false) }
    fun requestPlayback() {
        if (viewModel.isLoadingDetails || viewModel.isLoadingEpisodes || viewModel.isPlaybackLoading) return
        if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) {
            viewModel.showSupportDialog = true
            return
        }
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
    Box(Modifier.fillMaxSize().background(ObsidianDark)) {
        PlayerScreen(
            viewModel = viewModel,
            onRequestPlay = { requestPlayback() },
            onRequestDownload = { episode ->
                if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) viewModel.showSupportDialog = true
                else openDownloadSheet(episode)
            },
            detailContent = {
                BackHandler(enabled = showAllEpisodes) { showAllEpisodes = false }
                LazyColumn(state = detailsScroll, modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                    // Keep the same Details content under the existing Mini Player.
                    item(key = "detail_information") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = displayTitle,
                                color = Color.White,
                                fontSize = 24.sp,
                                lineHeight = 29.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (com.example.BuildConfig.DEBUG) {
                                TextButton(onClick = {
                                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Playback diagnostics", com.example.debug.PlaybackDiagnostics.report()))
                                    android.widget.Toast.makeText(context, "Playback diagnostics copied", android.widget.Toast.LENGTH_SHORT).show()
                                }) { Text("Copy Playback Diagnostics", color = Color.White) }
                            }
                            val metadata = listOfNotNull(
                                subject.year?.takeIf { it.isNotBlank() && it != "Not available" },
                                if (subject.isTvShow) "Series" else "Movie",
                                if (subject.isTvShow) viewModel.seasonsList.size.takeIf { it > 0 }?.let { "$it season${if (it == 1) "" else "s"}" }
                                else subject.duration?.takeIf { it.isNotBlank() && it != "Not available" }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(metadata.joinToString("  ·  "), color = Color(0xFFAAAAAA), fontSize = 12.sp,
                                    modifier = Modifier.weight(1f), maxLines = 2)
                                subject.rating?.takeIf { it.isNotBlank() && it !in listOf("Not available", "0", "0.0") }?.let { rating ->
                                    Row(Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF1C1C1C)).padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Icon(Icons.Filled.Star, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(14.dp))
                                        Text(rating, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            if (subject.genres.isNotEmpty()) {
                                Text(displayGenres.filter { it.isNotBlank() }.joinToString("  ·  "),
                                    color = Color(0xFFB5B5B5), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }

                            // One prominent download action, shared by movies and series.
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = {
                                        if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus())
                                            viewModel.showSupportDialog = true
                                        else openDownloadSheet(if (subject.isTvShow) viewModel.currentEpisode else null)
                                    },
                                    enabled = !isPreparingDownload && !viewModel.isLoadingDetails && (!subject.isTvShow || !viewModel.isLoadingEpisodes),
                                    modifier = Modifier.weight(1f).height(50.dp).testTag("download_movie_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black,
                                        disabledContainerColor = Color(0xFF252525), disabledContentColor = Color(0xFFBDBDBD))
                                ) {
                                    if (isPreparingDownload) CircularProgressIndicator(color = Color(0xFFBDBDBD),
                                        modifier = Modifier.size(17.dp), strokeWidth = 2.dp)
                                    else Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.width(9.dp))
                                    Text(if (isPreparingDownload) "Preparing…" else if (subject.isTvShow) "Download Episodes" else "Download",
                                        fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
                                }
                                Surface(onClick = { viewModel.toggleFavorite(subject) },
                                    shape = RoundedCornerShape(12.dp), color = Color(0xFF191919),
                                    border = BorderStroke(1.dp, Color(0xFF333333)), modifier = Modifier.height(50.dp).width(92.dp)) {
                                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Icon(if (isFav) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                            contentDescription = if (isFav) "Remove from My List" else "Add to My List",
                                            tint = Color.White, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(if (isFav) "Saved" else "My List", fontSize = 11.sp, color = Color.White)
                                    }
                                }
                            }

                            val audioOptions = (viewModel.originalSubjectDetail?.resourceDetectors.orEmpty() + subject.resourceDetectors)
                                .distinctBy { it.resourceId }.filter { it.name.isNotBlank() }
                            if (audioOptions.isNotEmpty() || subject.dubs.isNotEmpty() || !subject.originalLanguage.isNullOrBlank()) {
                                Box {
                                    Surface(
                                        onClick = { audioMenu = true },
                                        enabled = audioOptions.isNotEmpty() && !viewModel.isLoadingDetails && !viewModel.isPlaybackLoading,
                                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFF161616), border = BorderStroke(1.dp, Color(0xFF292929))
                                    ) {
                                        Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                            Spacer(Modifier.width(10.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text("Audio", color = TextSecondary, fontSize = 10.sp)
                                                Text(englishDetailLabel(viewModel.selectedResource?.name ?: subject.originalLanguage ?: subject.dubs.firstOrNull() ?: "Select audio"),
                                                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                            }
                                            if (audioOptions.isNotEmpty()) Icon(Icons.Filled.ArrowDropDown, contentDescription = "Select audio", tint = Color.White)
                                        }
                                    }
                                    DropdownMenu(expanded = audioMenu, onDismissRequest = { audioMenu = false }) {
                                        audioOptions.forEach { option ->
                                            DropdownMenuItem(
                                                text = { Text(englishDetailLabel(option.name)) },
                                                trailingIcon = {
                                                    if (option.resourceId == viewModel.selectedResource?.resourceId)
                                                        Icon(Icons.Filled.Check, contentDescription = "Selected")
                                                },
                                                onClick = {
                                                    audioMenu = false
                                                    if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus())
                                                        viewModel.showSupportDialog = true
                                                    else viewModel.selectLanguageResource(option)
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (displayDescription.isNotBlank()) {
                                var expanded by rememberSaveable(subject.id) { mutableStateOf(false) }
                                var canExpand by remember(subject.id, displayDescription) { mutableStateOf(false) }
                                Text(displayDescription, color = Color(0xFFBDBDBD), fontSize = 13.sp,
                                    lineHeight = 20.sp, maxLines = if (expanded) Int.MAX_VALUE else 3,
                                    overflow = TextOverflow.Ellipsis,
                                    onTextLayout = { if (!expanded) canExpand = it.hasVisualOverflow })
                                if (canExpand || expanded) {
                                    Text(if (expanded) "Show less" else "Read more", color = Color.White,
                                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable { expanded = !expanded }.padding(vertical = 3.dp))
                                }
                            }
                        }
                    }
                    // Cast/actors/characters shelf intentionally omitted.
                    if (subject.isTvShow) {
                        item(key = "episode_heading") {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Episodes", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                    if (!viewModel.isLoadingEpisodes && viewModel.episodesList.isNotEmpty())
                                        Text("${viewModel.episodesList.size} available", color = TextSecondary, fontSize = 11.sp)
                                }
                                Box {
                                    Surface(onClick = { seasonMenu = true }, enabled = viewModel.seasonsList.size > 1,
                                        shape = RoundedCornerShape(9.dp), color = Color(0xFF1B1B1B),
                                        border = BorderStroke(1.dp, Color(0xFF333333))) {
                                        Row(Modifier.padding(horizontal = 13.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text("Season ${viewModel.selectedSeason}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            if (viewModel.seasonsList.size > 1) Icon(Icons.Filled.ArrowDropDown, contentDescription = "Select season", tint = Color.White)
                                        }
                                    }
                                    DropdownMenu(expanded = seasonMenu, onDismissRequest = { seasonMenu = false }) {
                                        viewModel.seasonsList.forEach { season ->
                                            DropdownMenuItem(text = { Text("Season $season") }, trailingIcon = {
                                                if (season == viewModel.selectedSeason) Icon(Icons.Filled.Check, contentDescription = "Selected")
                                            }, onClick = {
                                                seasonMenu = false
                                                showAllEpisodes = false
                                                if (season != viewModel.selectedSeason) viewModel.loadEpisodesForSeason(season)
                                            })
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
                    item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(previewEpisodes, key = { it.episodeId }) { ep ->
                                val playing = ep.episodeId == viewModel.currentEpisode?.episodeId
                                Column(Modifier.width(156.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF141414)).clickable {
                                    if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) viewModel.showSupportDialog = true
                                    else if (!playing) viewModel.selectEpisode(ep)
                                }) {
                                    Box(Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(8.dp))
                                        .background(ObsidianCard).then(if (playing) Modifier.border(2.dp, Color.White, RoundedCornerShape(8.dp)) else Modifier),
                                        contentAlignment = Alignment.Center) {
                                        AsyncImage(model = ep.stillPath.ifBlank { subject.poster }, contentDescription = ep.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f)))
                                        Icon(if (playing && viewModel.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = "Play episode", tint = Color.White, modifier = Modifier.size(28.dp))
                                        val progress = episodeProgress[ep.seasonNumber to ep.episodeNumber] ?: 0f
                                        if (progress > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(3.dp).background(Color.White))
                                    }
                                    Row(Modifier.padding(start = 8.dp, end = 4.dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("S${ep.seasonNumber} E${ep.episodeNumber}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        IconButton(onClick = {
                                            if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) viewModel.showSupportDialog = true
                                            else openDownloadSheet(ep)
                                        }, enabled = !isPreparingDownload, modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF292929))) {
                                            Icon(Icons.Filled.Download, contentDescription = "Download episode", tint = Color.White, modifier = Modifier.size(18.dp))
                                        }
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
                                        Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(8.dp))
                                            .background(if (playing) Color.White else ObsidianCard).clickable {
                                                if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) viewModel.showSupportDialog = true
                                                else { if (!playing) viewModel.selectEpisode(ep); showAllEpisodes = false }
                                            }, contentAlignment = Alignment.Center) {
                                            Text(ep.episodeNumber.toString(), color = if (playing) Color.Black else Color.White)
                                            val progress = episodeProgress[ep.seasonNumber to ep.episodeNumber] ?: 0f
                                            if (progress > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(2.dp).background(if (playing) Color.Black else Color.White))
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
                item {
                    Text("More Like This", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(recommendations, key = { it.id }) { movie ->
                            MovieGridItem(movie) { viewModel.selectSubject(movie) }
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

        downloadOptions?.let { options ->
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

internal fun filterDetailRecommendations(subject: MovieSubject, original: MovieSubject?, items: List<MovieSubject>): List<MovieSubject> {
    fun titleKey(name: String): String = name.lowercase(java.util.Locale.ROOT)
        .replace(Regex("""\s*[\[(][^\])]*(?:dubbed|hindi|english|bengali|bangla|tamil|telugu|korean|japanese|audio)[^\])]*[\])]"""), "")
        .replace(Regex("""\s+(?:hindi|english|bengali|bangla|tamil|telugu|korean|japanese)\s*(?:dubbed|dub)?$"""), "")
        .replace(Regex("""[^\p{L}\p{N}]"""), "")
    val related = listOfNotNull(subject, original)
    val ids = related.flatMap { listOf(it.id) + it.resourceDetectors.map { r -> r.resourceId.removePrefix("dub_") } }.toSet()
    val keys = related.map { titleKey(it.name) }.filter { it.isNotBlank() }.toSet()
    return items.filter { it.id !in ids && titleKey(it.name) !in keys }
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
    return labels[value.trim()] ?: value
}
