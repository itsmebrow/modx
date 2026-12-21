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
            // Title block
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = subject.name,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (!subject.isTvShow) {
                            IconButton(onClick = {
                                if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) {
                                    viewModel.showSupportDialog = true
                                } else {
                                    openDownloadSheet(null)
                                }
                            }) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = "Download Movie",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        IconButton(onClick = { viewModel.toggleFavorite(subject) }) {
                            Icon(
                                imageVector = if (isFav) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = "Favorite",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!subject.rating.isNullOrBlank() && subject.rating != "Not available" && subject.rating != "0" && subject.rating != "0.0") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Star, contentDescription = "Rating", tint = AccentAmber, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(subject.rating, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                        if (!subject.year.isNullOrBlank() && subject.year != "Not available") {
                            Text(subject.year, color = TextSecondary, fontSize = 14.sp)
                        }
                        if (!subject.duration.isNullOrBlank() && subject.duration != "Not available") {
                            Text(subject.duration, color = TextSecondary, fontSize = 14.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Genres row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        subject.genres.forEach { gen ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = gen,
                                    fontSize = 11.sp,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    val audioOptions = (viewModel.originalSubjectDetail?.resourceDetectors.orEmpty() + subject.resourceDetectors).distinctBy { it.resourceId }
                    Box(Modifier.padding(top = 10.dp)) {
                        OutlinedButton(onClick = { audioMenu = true },
                            enabled = audioOptions.isNotEmpty() && !viewModel.isLoadingDetails && !viewModel.isPlaybackLoading,
                            border = BorderStroke(1.dp, Color(0xFF383838)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
                            Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(viewModel.selectedResource?.name ?: subject.originalLanguage ?: subject.dubs.firstOrNull() ?: "Audio")
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = audioMenu, onDismissRequest = { audioMenu = false }) {
                            audioOptions.forEach { option ->
                                DropdownMenuItem(text = { Text(option.name) }, onClick = {
                                    audioMenu = false
                                    if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) viewModel.showSupportDialog = true
                                    else viewModel.selectLanguageResource(option)
                                })
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))

                    // Action buttons
                    if (!subject.isTvShow && !viewModel.isLoadingEpisodes) {
                        OutlinedButton(
                            onClick = {
                                if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) {
                                    viewModel.showSupportDialog = true
                                } else {
                                    openDownloadSheet(null)
                                }
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ObsidianCard,
                                contentColor = Color.White
                            ),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("download_movie_button"),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            if (isPreparingDownload) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Loading options...", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            } else {
                                Icon(Icons.Filled.Download, contentDescription = "Download Movie", tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Download Movie", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Description text
                    if (subject.description.isNotBlank()) Text(
                        text = subject.description,
                        fontSize = 14.sp,
                        color = TextSecondary,
                        lineHeight = 20.sp
                    )

                    // Live Cast / Characters Section
                    if (subject.cast.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = if (viewModel.isAniFam) "Characters" else "Cast",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(bottom = 16.dp)
                        ) {
                            items(subject.cast) { actor ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.width(80.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(androidx.compose.foundation.shape.CircleShape)
                                            .background(ObsidianCard)
                                    ) {
                                        if (actor.avatar.isNotEmpty()) {
                                            coil.compose.AsyncImage(
                                                model = actor.avatar,
                                                contentDescription = actor.name,
                                                contentScale = ContentScale.Crop, placeholder = androidx.compose.ui.graphics.painter.ColorPainter(androidx.compose.ui.graphics.Color.DarkGray), error = androidx.compose.ui.graphics.painter.ColorPainter(androidx.compose.ui.graphics.Color.DarkGray),
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Person,
                                                    contentDescription = "Avatar placeholder",
                                                    tint = TextSecondary,
                                                    modifier = Modifier.size(28.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = actor.name,
                                        fontSize = 11.sp,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = actor.role.ifEmpty { if (viewModel.isAniFam) "Character" else "Cast" },
                                        fontSize = 9.sp,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    if (subject.isTvShow) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Episodes", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Box {
                                OutlinedButton(onClick = { seasonMenu = true }, enabled = viewModel.seasonsList.size > 1,
                                    border = BorderStroke(1.dp, Color(0xFF383838)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
                                    Text("Season ${viewModel.selectedSeason}")
                                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                                }
                                DropdownMenu(expanded = seasonMenu, onDismissRequest = { seasonMenu = false }) {
                                    viewModel.seasonsList.forEach { season ->
                                        DropdownMenuItem(text = { Text("Season $season") }, onClick = {
                                            seasonMenu = false
                                            showAllEpisodes = false
                                            viewModel.loadEpisodesForSeason(season)
                                        })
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
                    item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(previewEpisodes, key = { it.episodeId }) { ep ->
                                val playing = ep.episodeId == viewModel.currentEpisode?.episodeId
                                Column(Modifier.width(146.dp).clickable {
                                    if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) viewModel.showSupportDialog = true
                                    else if (!playing) viewModel.selectEpisode(ep)
                                }) {
                                    Box(Modifier.fillMaxWidth().height(82.dp).clip(RoundedCornerShape(8.dp))
                                        .background(ObsidianCard).then(if (playing) Modifier.border(2.dp, Color.White, RoundedCornerShape(8.dp)) else Modifier),
                                        contentAlignment = Alignment.Center) {
                                        AsyncImage(model = ep.stillPath.ifBlank { subject.poster }, contentDescription = ep.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f)))
                                        Icon(if (playing && viewModel.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = "Play episode", tint = Color.White, modifier = Modifier.size(28.dp))
                                        val progress = episodeProgress[ep.seasonNumber to ep.episodeNumber] ?: 0f
                                        if (progress > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(3.dp).background(Color.White))
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("S${ep.seasonNumber} E${ep.episodeNumber}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        IconButton(onClick = {
                                            if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) viewModel.showSupportDialog = true
                                            else openDownloadSheet(ep)
                                        }, modifier = Modifier.size(32.dp)) {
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
                    Text("More Like This", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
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
