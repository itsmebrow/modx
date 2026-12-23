package com.example.ui.components

import com.example.ui.theme.CineflixCompactTab
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.PlayInfo
import com.example.data.model.ResourceDetector
import com.example.download.DownloadChoice
import com.example.download.DownloadEpisode
import com.example.download.DownloadOptions
import com.example.download.DownloadOptionsHelper
import com.example.download.QualityFallback
import com.example.ui.theme.CinematicRed
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

/**
 * Download configuration sheet adapted from AnyFilm_Fix's UniversalDownloadDialog.
 * Offers Video Quality, Audio/Language source, Subtitle languages, and (for series)
 * episode selection, using the exact values reported by the active provider.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UniversalDownloadSheet(
    options: DownloadOptions,
    resolveVariant: suspend (DownloadOptions, String?, DownloadEpisode?) -> PlayInfo,
    onDismiss: () -> Unit,
    onConfirm: (DownloadChoice) -> Unit,
    activeQueue: List<Pair<String, Int>> = emptyList(),
    completedNames: Set<String> = emptySet(),
    availableBytes: Long = 0L
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val initialQuality = remember(options) { rankedDownloadQualities(options.qualities).firstOrNull().orEmpty() }
    var quality by remember(options) { mutableStateOf(initialQuality) }
    var manualQuality by remember(options) { mutableStateOf<String?>(null) }
    var audio by remember(options) {
        mutableStateOf<ResourceDetector?>(
            options.audios.firstOrNull { it.resourceId == options.selectedResourceId }
                ?: options.audios.firstOrNull()
        )
    }
    var fallback by remember(options) { mutableStateOf(QualityFallback.LOWER) }
    var selectedSubtitles by remember(options) {
        val defaultEnglish = options.subtitleLanguages.filter {
            it.contains("english", ignoreCase = true) || it.equals("en", ignoreCase = true)
        }.take(1).toSet()
        mutableStateOf(defaultEnglish)
    }
    val availableSeasons = remember(options) { (options.seasons + options.episodes.map { it.season }).distinct().sorted() }
    var season by remember(options) { mutableStateOf(options.preselectedSeason.takeIf { it in availableSeasons } ?: availableSeasons.firstOrNull() ?: options.preselectedSeason) }
    var activePicker by remember(options) { mutableStateOf<String?>(null) }
    val selectedEpisodes = remember(options) {
        mutableStateListOf<DownloadEpisode>().apply {
            options.episodes.firstOrNull {
                it.season == options.preselectedSeason && it.number == options.preselectedEpisode
            }?.let { add(it) }
        }
    }

    val seasonEpisodes = remember(options, season) {
        options.episodes.filter { it.season == season }.sortedBy { it.number }
    }
    val episodesPerPage = 40
    var episodePage by remember(options, season) {
        val selectedIndex = seasonEpisodes.indexOfFirst { it.season == options.preselectedSeason && it.number == options.preselectedEpisode }
        mutableStateOf(selectedIndex.coerceAtLeast(0) / episodesPerPage)
    }
    val pageCount = ((seasonEpisodes.size + episodesPerPage - 1) / episodesPerPage).coerceAtLeast(1)
    val safePage = episodePage.coerceIn(0, pageCount - 1)
    val pageEpisodes = seasonEpisodes.drop(safePage * episodesPerPage).take(episodesPerPage)
    val probe = selectedEpisodes.lastOrNull { it.season == season } ?: seasonEpisodes.firstOrNull()
    val initialProbe = remember(options) {
        options.episodes.firstOrNull {
            it.season == options.preselectedSeason &&
                (options.preselectedEpisode == null || it.number == options.preselectedEpisode)
        }
    }
    val resourceId = audio?.resourceId ?: options.selectedResourceId
    val isInitialSelection = resourceId == options.selectedResourceId && probe?.id == initialProbe?.id

    var qualities by remember(options, resourceId, probe) {
        mutableStateOf(if (isInitialSelection) options.qualities else emptyList())
    }
    var subtitleLanguages by remember(options, resourceId, probe) {
        mutableStateOf(if (isInitialSelection) options.subtitleLanguages else emptyList())
    }
    var loadingVariant by remember(options, resourceId, probe) {
        mutableStateOf(!isInitialSelection)
    }
    var streamSizes by remember(options, resourceId, probe) {
        mutableStateOf(if (isInitialSelection) options.qualitySizes else emptyMap())
    }

    LaunchedEffect(options, resourceId, probe) {
        if (!isInitialSelection) {
            loadingVariant = true
            val info = try { resolveVariant(options, resourceId, probe) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (info != null) {
                val usable = info.streamList.filter { it.url.isNotBlank() }
                qualities = usable.map { it.quality }
                    .filter(String::isNotBlank)
                    .distinctBy { it.lowercase(Locale.ROOT) }
                    .sortedByDescending { DownloadOptionsHelper.qualityRank(it) }
                streamSizes = usable.associate { it.quality.lowercase(Locale.ROOT) to it.size }
                subtitleLanguages = info.subTitleList
                    .map { it.language.trim() }
                    .filter(String::isNotBlank)
                    .distinctBy { it.lowercase(Locale.ROOT) }
            } else {
                qualities = emptyList()
                streamSizes = emptyMap()
                subtitleLanguages = emptyList()
            }
        }
        // Default to the highest real quality on each source. Retain an explicit
        // manual choice whenever that quality is available on the current source.
        quality = manualQuality?.let { requested -> qualities.firstOrNull { it.equals(requested, ignoreCase = true) } }
            ?: rankedDownloadQualities(qualities).firstOrNull().orEmpty()
        selectedSubtitles = subtitleLanguages.filter { lang ->
            selectedSubtitles.any { it.equals(lang, ignoreCase = true) }
        }.toSet()
        loadingVariant = false
    }

    val reportedSizeBytes = parseReportedSize(streamSizes[quality.lowercase(Locale.ROOT)])
    val activeNames = activeQueue.map { it.first.replace(Regex("[^a-zA-Z0-9.-]"), "_") }.toSet()
    val completedEpisodes = remember(options, completedNames, activeNames) {
        options.episodes.filter { ep ->
            val file = ("${options.subject.name} S${ep.season}E${ep.number.toString().padStart(2, '0')}").replace(Regex("[^a-zA-Z0-9.-]"), "_")
            file in completedNames && file !in activeNames
        }.map { it.id }.toSet()
    }
    val estimatedBytes = reportedSizeBytes ?: options.durationMinutes
        ?.takeIf { !options.isSeries && quality.isNotBlank() }
        ?.let { DownloadOptionsHelper.estimateBytes(quality, it) }
        ?: 0L

    val totalEstimate = if (options.isSeries) estimatedBytes * selectedEpisodes.size else estimatedBytes

    ModalBottomSheet(
        onDismissRequest = { if (activePicker != null) activePicker = null else onDismiss() },
        sheetState = sheetState,
        containerColor = Color(0xFF141414),
        contentColor = Color(0xFFF4F4F4),
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = options.subjectTitle,
                        color = TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(if (options.isSeries) "Series" else "Movie", options.subject.year?.takeIf { it.isNotBlank() && it != "Not available" }, options.subject.rating?.takeIf { it.isNotBlank() && it != "Not available" }?.let { "★ $it" }).joinToString(" · "),
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSecondary)
                }
            }

            val subtitleLabel = when {
                loadingVariant -> "Checking…"
                selectedSubtitles.isEmpty() -> "Off"
                selectedSubtitles.size == 1 -> selectedSubtitles.first()
                else -> "${selectedSubtitles.size} selected"
            }
            val qualityLabel = when {
                loadingVariant -> "Checking…"
                quality.isBlank() -> "Unavailable"
                else -> quality
            }
            val tabs = buildList {
                add(DownloadSelectorSpec("language", "Language", audio?.name?.takeIf { it.isNotBlank() } ?: "Original", Icons.Filled.GraphicEq, options.audios.isNotEmpty()))
                add(DownloadSelectorSpec("subtitle", "Subtitle", subtitleLabel, Icons.Filled.Subtitles, !loadingVariant))
            }
            val tabColumns = 2
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tabs.chunked(tabColumns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { tab ->
                            DownloadSelectorTab(tab.label, tab.value, tab.icon, Modifier.weight(1f), enabled = tab.enabled) {
                                activePicker = tab.key
                            }
                        }
                        repeat(tabColumns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            HorizontalDivider(color = Color(0xFF292929))

            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "quality_tiles") {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Quality", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        rankedDownloadQualities(qualities).asReversed().chunked(4).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { value ->
                                    val checked = quality.equals(value, ignoreCase = true)
                                    val size = parseReportedSize(streamSizes[value.lowercase(Locale.ROOT)])?.let { DownloadOptionsHelper.formatBytes(it) }
                                        ?: options.durationMinutes?.takeIf { !options.isSeries }?.let { "≈ " + DownloadOptionsHelper.formatBytes(DownloadOptionsHelper.estimateBytes(value, it)) }
                                        ?: "Unknown"
                                    Column(Modifier.weight(1f).height(58.dp).clip(RoundedCornerShape(9.dp))
                                        .background(if (checked) Color(0xFF2D2D2D) else Color(0xFF202020))
                                        .border(1.dp, if (checked) Color(0xFFF1F1F1) else Color(0xFF2B2B2B), RoundedCornerShape(9.dp))
                                        .clickable(enabled = !loadingVariant) { manualQuality = value; quality = value },
                                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                        Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(size, color = if (checked) Color(0xFFD7D7D7) else Color(0xFFA5A5A5), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        if (options.isSeries && qualities.isNotEmpty()) TextButton(onClick = { activePicker = "quality" }, contentPadding = PaddingValues(0.dp)) {
                            Text("Episode quality fallback", color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
                // Series season & episode selector
                if (options.isSeries && options.episodes.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DownloadSelectorTab("Season", "Season $season", Icons.Filled.CalendarToday, Modifier.weight(1f), enabled = availableSeasons.isNotEmpty()) { activePicker = "season" }
                            TextButton(
                                enabled = seasonEpisodes.isNotEmpty(),
                                onClick = {
                                    val allSelected = seasonEpisodes.isNotEmpty() &&
                                        seasonEpisodes.all { ep -> selectedEpisodes.any { it.id == ep.id } }
                                    selectedEpisodes.removeAll { it.season == season }
                                    if (!allSelected) selectedEpisodes.addAll(seasonEpisodes)
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text(if (seasonEpisodes.isNotEmpty() && seasonEpisodes.all { ep -> selectedEpisodes.any { it.id == ep.id } }) "Deselect all" else "Select all", color = Color.White, fontSize = 12.sp)
                            }
                            Text(
                                text = "${selectedEpisodes.count { it.season == season }} / ${seasonEpisodes.size}",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (pageCount > 1) {
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(pageCount) { page ->
                                    val first = seasonEpisodes[page * episodesPerPage].number
                                    val last = seasonEpisodes[minOf((page + 1) * episodesPerPage, seasonEpisodes.size) - 1].number
                                    CineflixCompactTab("$first–$last", safePage == page) { episodePage = page }
                                }
                            }
                        }
                    }
                    items(pageEpisodes.chunked(5)) { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { ep ->
                                val checked = selectedEpisodes.any { it.id == ep.id }
                                val completed = ep.id in completedEpisodes
                                Box(
                                    Modifier.weight(1f).height(52.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (checked) Color(0xFF2D2D2D) else Color(0xFF202020))
                                        .border(1.dp, if (checked) Color(0xFFF1F1F1) else Color(0xFF2B2B2B), RoundedCornerShape(9.dp))

                                        .clickable {
                                            if (checked) selectedEpisodes.removeAll { it.id == ep.id }
                                            else selectedEpisodes.add(ep)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(ep.number.toString().padStart(2, '0'), color = Color(0xFFF1F1F1),
                                            fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        if (completed) Icon(Icons.Filled.Check, contentDescription = "Previously downloaded", tint = Color(0xFF76D6A1), modifier = Modifier.size(12.dp))
                                    }
                                    if (checked) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(6.dp).background(Color.White, CircleShape))
                                }
                            }
                            repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }

                if (loadingVariant || qualities.isEmpty()) {
                    item(key = "quality_status") {
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (loadingVariant) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(if (loadingVariant) "Checking available qualities…" else "No downloadable quality reported for this source.",
                                color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                }

            }

            // Persistent download action and selected options.
            HorizontalDivider(color = Color(0xFF2A2A2A))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Available: " + if (availableBytes > 0L) DownloadOptionsHelper.formatBytes(availableBytes) else "Unknown",
                        color = TextSecondary, fontSize = 11.sp)
                    val sizeLabel = if (totalEstimate > 0L) (if (options.isSeries || reportedSizeBytes == null) "≈ " else "") + DownloadOptionsHelper.formatBytes(totalEstimate) else "Unknown"
                    Text(if (options.isSeries) "${selectedEpisodes.size} eps · $sizeLabel" else "Size: $sizeLabel", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                if (options.isSeries && selectedEpisodes.size > 1 && totalEstimate > 0L) {
                    Text("Estimate uses one episode; actual sizes vary.", color = TextSecondary, fontSize = 10.sp)
                }
                Spacer(Modifier.height(8.dp))
                val canConfirm = !loadingVariant &&
                    quality.isNotBlank() &&
                    qualities.any { it.equals(quality, ignoreCase = true) } &&
                    (!options.isSeries || selectedEpisodes.isNotEmpty())
                Text(
                    text = listOfNotNull(quality.takeIf { it.isNotBlank() }, audio?.name?.takeIf { it.isNotBlank() },
                        if (options.isSeries) "${selectedEpisodes.size} selected" else null).joinToString("  ·  "),
                    color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(bottom = 9.dp)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        if (!canConfirm) return@Button
                        onConfirm(
                            DownloadChoice(
                                episodes = selectedEpisodes.toList(),
                                quality = quality,
                                resourceId = audio?.resourceId ?: options.selectedResourceId,
                                sourceId = options.sourceId,
                                isAniFam = options.isAniFam,
                                fallback = fallback,
                                subtitleLanguages = selectedSubtitles
                            )
                        )
                    },
                    enabled = canConfirm,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFF2F2F2),
                        contentColor = Color(0xFF111111),
                        disabledContainerColor = Color(0xFF292929),
                        disabledContentColor = Color(0xFF777777)
                    )
                ) {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = null,
                        tint = if (canConfirm) Color.Black else TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (loadingVariant) "Checking options…" else if (options.isSeries) {
                            "Download (${selectedEpisodes.size})"
                        } else {
                            "Download"
                        },
                        color = if (canConfirm) Color.Black else TextSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                Button(onClick = { activePicker = "queue" }, modifier = Modifier.height(46.dp),
                    shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF242424), contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text("Queue ${activeQueue.size}", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
                }
            }
        }

        when (activePicker) {
            "queue" -> DownloadPickerDialog("Download queue", "Active and pending downloads", onDismiss = { activePicker = null }) {
                if (activeQueue.isEmpty()) item { Text("No active downloads", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(10.dp)) }
                items(activeQueue) { entry ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Download, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(entry.first, color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("${entry.second.coerceIn(0, 100)}%", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
            "season" -> DownloadPickerDialog("Select season", "Choose a season to browse its episodes", onDismiss = { activePicker = null }) {
                items(availableSeasons, key = { it }) { value ->
                    DownloadOptionRow(title = "Season $value",
                        subtitle = "${options.episodes.count { it.season == value }} episodes",
                        trailing = selectedEpisodes.count { it.season == value }.takeIf { it > 0 }?.let { "$it selected" },
                        selected = season == value,
                        onSelect = { season = value; activePicker = null })
                }
            }
            "language" -> DownloadPickerDialog("Audio language", "Choose an available audio source", onDismiss = { activePicker = null }) {
                items(options.audios.distinctBy { it.resourceId }, key = { it.resourceId }) { value ->
                    DownloadOptionRow(title = value.name.ifBlank { "Audio source" }, subtitle = null,
                        trailing = null, selected = audio?.resourceId == value.resourceId,
                        onSelect = { audio = value; activePicker = null })
                }
            }
            "quality" -> DownloadPickerDialog("Video quality", "Highest available by default · choose any available quality", onDismiss = { activePicker = null }) {
                val ranked = rankedDownloadQualities(qualities)
                items(ranked, key = { "quality:" + it.lowercase(Locale.ROOT) }) { value ->
                    val reported = streamSizes[value.lowercase(Locale.ROOT)]
                    val size = parseReportedSize(reported)?.let { DownloadOptionsHelper.formatBytes(it) }
                        ?: options.durationMinutes?.takeIf { !options.isSeries }?.let { "≈ " + DownloadOptionsHelper.formatBytes(DownloadOptionsHelper.estimateBytes(value, it)) }
                        ?: "Size unknown"
                    val rank = DownloadOptionsHelper.qualityRank(value)
                    val description = when {
                        rank >= 2160 -> "4K"
                        rank >= 1440 -> "QHD"
                        rank >= 1080 -> "Full HD"
                        rank >= 720 -> "HD"
                        rank >= 480 -> "SD"
                        rank >= 360 -> "Low"
                        else -> "Available source"
                    }
                    DownloadOptionRow(title = value,
                        subtitle = if (value == ranked.firstOrNull()) "$description · Highest available" else description,
                        trailing = size, selected = quality.equals(value, ignoreCase = true),
                        onSelect = { manualQuality = value; quality = value; activePicker = null })
                }
                if (options.isSeries && ranked.isNotEmpty()) {
                    item(key = "quality_fallback_heading") { SheetSectionTitle("If unavailable in another episode") }
                    items(QualityFallback.entries, key = { "fallback:" + it.name }) { policy ->
                        DownloadOptionRow(title = policy.label, subtitle = null, trailing = null,
                            selected = fallback == policy, onSelect = { fallback = policy })
                    }
                }
            }
            "subtitle" -> DownloadPickerDialog("Subtitles", "Choose one or more subtitle files", onDismiss = { activePicker = null }) {
                item(key = "subtitle_off") {
                    DownloadOptionRow(title = "Off", subtitle = "Video only", trailing = null,
                        selected = selectedSubtitles.isEmpty(), onSelect = { selectedSubtitles = emptySet() })
                }
                if (subtitleLanguages.isEmpty()) {
                    item { Text("No external subtitles reported for this source.", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(8.dp)) }
                } else {
                    items(subtitleLanguages.distinctBy { it.lowercase(Locale.ROOT) }, key = { "subtitle:" + it.lowercase(Locale.ROOT) }) { lang ->
                        val checked = selectedSubtitles.any { it.equals(lang, ignoreCase = true) }
                        DownloadOptionRow(title = lang, subtitle = null, trailing = null, selected = checked,
                            selectionRole = Role.Checkbox,
                            onSelect = {
                                selectedSubtitles = if (checked) selectedSubtitles.filterNot { it.equals(lang, ignoreCase = true) }.toSet()
                                else selectedSubtitles + lang
                            })
                    }
                }
            }
        }
    }
}

private data class DownloadSelectorSpec(
    val key: String,
    val label: String,
    val value: String,
    val icon: ImageVector,
    val enabled: Boolean
)

private fun rankedDownloadQualities(values: List<String>): List<String> =
    values.filter { it.isNotBlank() }.distinctBy { it.lowercase(Locale.ROOT) }
        .sortedByDescending { DownloadOptionsHelper.qualityRank(it) }

@Composable
private fun DownloadSelectorTab(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier,
    enabled: Boolean = true, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp),
        color = Color(0xFF202020), shape = RoundedCornerShape(9.dp),
        border = BorderStroke(1.dp, Color(0xFF2B2B2B)), tonalElevation = 0.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = Color(0xFFAAAAAA), modifier = Modifier.size(15.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(label, color = TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(value, color = if (enabled) Color.White else TextSecondary, fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (enabled) Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Choose $label", tint = TextSecondary, modifier = Modifier.size(15.dp))
        }
    }
}

@Composable
private fun DownloadPickerDialog(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFF141414), tonalElevation = 0.dp,
            border = BorderStroke(1.dp, Color(0xFF2B2B2B))) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(subtitle, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, "Close", tint = Color.White)
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
                Spacer(Modifier.height(8.dp))
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SheetSectionTitle(text: String) {
    Text(
        text = text,
        color = TextPrimary,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
    )
}

@Composable
private fun DownloadSummaryMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun sheetChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = Color.White,
    selectedLabelColor = Color.Black,
    containerColor = ObsidianCard,
    labelColor = TextSecondary
)

@Composable
private fun DownloadOptionRow(
    title: String,
    subtitle: String?,
    trailing: String?,
    selected: Boolean,
    selectionRole: Role = Role.RadioButton,
    onSelect: () -> Unit
) {
    val foreground = Color(0xFFF4F4F4)
    val secondary = if (selected) Color(0xFFD7D7D7) else Color(0xFFA5A5A5)
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0xFF2D2D2D) else Color(0xFF202020))
            .border(1.dp, if (selected) Color(0xFFF1F1F1) else Color(0xFF2B2B2B), RoundedCornerShape(12.dp))
            .selectable(selected = selected, onClick = onSelect, role = selectionRole)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = foreground, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = secondary, fontSize = 11.sp)
        }
        if (trailing != null) Text(trailing, color = secondary, fontWeight = FontWeight.Medium, fontSize = 12.sp)
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(20.dp))
        } else {
            Box(Modifier.size(18.dp).border(1.5.dp, Color(0xFF777777), CircleShape))
        }
    }
}

private fun parseReportedSize(raw: String?): Long? {
    val value = raw?.trim().orEmpty()
    value.toLongOrNull()?.takeIf { it > 0L }?.let { return it }
    val match = Regex("""^(\d+(?:\.\d+)?)\s*(B|KB|KIB|MB|MIB|GB|GIB)$""", RegexOption.IGNORE_CASE).matchEntire(value) ?: return null
    val number = match.groupValues[1].toDoubleOrNull() ?: return null
    val multiplier = when (match.groupValues[2].uppercase(Locale.ROOT)) {
        "GB", "GIB" -> 1024.0 * 1024 * 1024
        "MB", "MIB" -> 1024.0 * 1024
        "KB", "KIB" -> 1024.0
        else -> 1.0
    }
    return (number * multiplier).takeIf { it.isFinite() && it > 0 && it < Long.MAX_VALUE.toDouble() }?.toLong()
}
