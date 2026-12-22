package com.example.ui.components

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
import com.example.data.preferences.PreferencesManager
import com.example.download.DownloadChoice
import com.example.download.DownloadEpisode
import com.example.download.DownloadOptions
import com.example.download.DownloadOptionsHelper
import com.example.download.DownloadStorageAccess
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
    onConfirm: (DownloadChoice) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val initialQuality = remember(options) {
        options.qualities.firstOrNull { it.equals(options.defaultQuality, ignoreCase = true) }
            ?: options.qualities.firstOrNull { it.equals("1080p", ignoreCase = true) }
            ?: options.qualities.firstOrNull().orEmpty()
    }
    var quality by remember(options) { mutableStateOf(initialQuality) }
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
    var episodePage by remember(options, season) { mutableStateOf(0) }
    val pageCount = ((seasonEpisodes.size + 49) / 50).coerceAtLeast(1)
    val safePage = episodePage.coerceIn(0, pageCount - 1)
    val pageEpisodes = seasonEpisodes.drop(safePage * 50).take(50)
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
        if (qualities.none { it.equals(quality, ignoreCase = true) }) {
            quality = qualities.firstOrNull { it.equals(options.defaultQuality, ignoreCase = true) }
                ?: qualities.firstOrNull { it.equals("1080p", ignoreCase = true) }
                ?: qualities.firstOrNull().orEmpty()
        }
        selectedSubtitles = subtitleLanguages.filter { lang ->
            selectedSubtitles.any { it.equals(lang, ignoreCase = true) }
        }.toSet()
        loadingVariant = false
    }

    val storageMode = remember { PreferencesManager(context).downloadStorageMode }
    val directory = remember(storageMode) { DownloadStorageAccess.directory(context, storageMode) }
    val availableSpace = remember(directory) { DownloadOptionsHelper.availableBytes(directory) }
    val reportedSizeBytes = parseReportedSize(streamSizes[quality.lowercase(Locale.ROOT)])
    val estimatedBytes = reportedSizeBytes ?: options.durationMinutes
        ?.takeIf { !options.isSeries && quality.isNotBlank() }
        ?.let { DownloadOptionsHelper.estimateBytes(quality, it) }
        ?: 0L

    ModalBottomSheet(
        onDismissRequest = { if (activePicker != null) activePicker = null else onDismiss() },
        sheetState = sheetState,
        containerColor = Color(0xFF101010),
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = options.poster,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 56.dp, height = 80.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ObsidianCard)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = options.subjectTitle,
                        color = TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (options.isSeries) "Download episodes · Offline viewing" else "Download movie · Offline viewing",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSecondary)
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (options.isSeries) {
                    DownloadSelectorTab("Season", "Season $season", Icons.Filled.CalendarToday,
                        Modifier.weight(1f), enabled = availableSeasons.isNotEmpty()) { activePicker = "season" }
                }
                DownloadSelectorTab("Language", audio?.name?.takeIf { it.isNotBlank() } ?: "Original", Icons.Filled.GraphicEq,
                    Modifier.weight(1f), enabled = options.audios.isNotEmpty()) { activePicker = "language" }
                val subtitleLabel = when {
                    loadingVariant -> "Checking…"
                    selectedSubtitles.isEmpty() -> "Off"
                    selectedSubtitles.size == 1 -> selectedSubtitles.first()
                    else -> "${selectedSubtitles.size} selected"
                }
                DownloadSelectorTab("Subtitle", subtitleLabel, Icons.Filled.Subtitles,
                    Modifier.weight(1f), enabled = !loadingVariant) { activePicker = "subtitle" }
            }
            HorizontalDivider(color = Color(0xFF292929))

            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Series season & episode selector
                if (options.isSeries && options.episodes.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Episodes", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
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
                                    val first = seasonEpisodes[page * 50].number
                                    val last = seasonEpisodes[minOf((page + 1) * 50, seasonEpisodes.size) - 1].number
                                    FilterChip(selected = safePage == page, onClick = { episodePage = page },
                                        label = { Text("$first–$last") }, colors = sheetChipColors())
                                }
                            }
                        }
                    }
                    items(pageEpisodes.chunked(4)) { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { ep ->
                                val checked = selectedEpisodes.any { it.id == ep.id }
                                Box(
                                    Modifier.weight(1f).height(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (checked) Color.White else Color(0xFF222222))
                                        .border(1.dp, if (checked) Color.White else Color(0xFF333333), RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (checked) selectedEpisodes.removeAll { it.id == ep.id }
                                            else selectedEpisodes.add(ep)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("E${ep.number}", color = if (checked) Color.Black else Color.White,
                                            fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        if (checked) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.Black, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }

                // Video quality selector
                item {
                    SheetSectionTitle("Video quality")
                    when {
                        loadingVariant -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Checking this source…", color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                        qualities.isEmpty() -> {
                            Text(
                                text = "The provider did not report downloadable qualities.",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        else -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                qualities.distinctBy { it.lowercase(Locale.ROOT) }.sortedByDescending { DownloadOptionsHelper.qualityRank(it) }.forEach { value ->
                                    val checked = quality.equals(value, ignoreCase = true)
                                    val reported = streamSizes[value.lowercase(Locale.ROOT)]
                                    val size = parseReportedSize(reported)?.let { DownloadOptionsHelper.formatBytes(it) }
                                        ?: options.durationMinutes?.takeIf { !options.isSeries }?.let { "≈ " + DownloadOptionsHelper.formatBytes(DownloadOptionsHelper.estimateBytes(value, it)) }
                                        ?: "Size unknown"
                                    val rank = DownloadOptionsHelper.qualityRank(value)
                                    val description = when {
                                        rank >= 2160 -> "4K"
                                        rank >= 1080 -> "Full HD"
                                        rank >= 720 -> "HD"
                                        rank >= 480 -> "SD"
                                        rank >= 360 -> "Low"
                                        else -> "Available source"
                                    }
                                    DownloadOptionRow(
                                        title = value, subtitle = description,
                                        trailing = size, selected = checked,
                                        onSelect = { quality = value }
                                    )
                                }
                            }
                        }
                    }
                }

                // Quality fallback (series only)
                if (options.isSeries && qualities.isNotEmpty()) {
                    item {
                        SheetSectionTitle("When a quality is unavailable")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            QualityFallback.entries.forEach { policy ->
                                FilterChip(
                                    selected = fallback == policy,
                                    onClick = { fallback = policy },
                                    label = { Text(policy.label, fontSize = 12.sp) },
                                    colors = sheetChipColors()
                                )
                            }
                        }
                    }
                }

                // Summary
                item {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = Color.White.copy(alpha = 0.06f)
                    )
                    SheetSummaryRow(
                        "Items",
                        if (options.isSeries) "${selectedEpisodes.size} episode${if (selectedEpisodes.size == 1) "" else "s"}" else "1 movie"
                    )
                    SheetSummaryRow(
                        if (options.isSeries) "Size · sample episode" else "Download size",
                        if (estimatedBytes > 0L) (if (reportedSizeBytes != null) DownloadOptionsHelper.formatBytes(estimatedBytes) else "≈ ${DownloadOptionsHelper.formatBytes(estimatedBytes)}") else "Unknown"
                    )
                    if (options.isSeries && selectedEpisodes.size > 1) {
                        Text("Total size varies by episode and is not yet known.", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(vertical = 4.dp))
                    }
                    SheetSummaryRow("Storage free", if (availableSpace == 0L) "0 B or unavailable" else DownloadOptionsHelper.formatBytes(availableSpace))
                    SheetSummaryRow("Destination", directory.absolutePath, small = true)
                }
            }

            // Persistent download action and selected options.
            HorizontalDivider(color = Color(0xFF2A2A2A))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                val canConfirm = !loadingVariant &&
                    quality.isNotBlank() &&
                    qualities.any { it.equals(quality, ignoreCase = true) } &&
                    (!options.isSeries || selectedEpisodes.isNotEmpty())
                Text(
                    text = listOfNotNull(quality.takeIf { it.isNotBlank() }, audio?.name?.takeIf { it.isNotBlank() },
                        if (options.isSeries) "${selectedEpisodes.size} selected" else null).joinToString("  ·  "),
                    color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(bottom = 9.dp)
                )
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
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black,
                        disabledContainerColor = Color(0xFF3F3F46)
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
                            "Download ${selectedEpisodes.size} episode${if (selectedEpisodes.size == 1) "" else "s"}"
                        } else {
                            "Download · $quality"
                        },
                        color = if (canConfirm) Color.Black else TextSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }

        when (activePicker) {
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

@Composable
private fun DownloadSelectorTab(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier,
    enabled: Boolean = true, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, modifier = modifier,
        color = Color(0xFF1D1D1D), shape = RoundedCornerShape(13.dp),
        border = BorderStroke(1.dp, Color(0xFF383838))) {
        Column(Modifier.padding(horizontal = 9.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(icon, null, tint = Color(0xFFAAAAAA), modifier = Modifier.size(14.dp))
                Text(label, color = TextSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(value, color = if (enabled) Color.White else TextSecondary, fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (enabled) Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Choose $label", tint = TextSecondary, modifier = Modifier.size(16.dp))
            }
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
        Surface(shape = RoundedCornerShape(24.dp), color = Color(0xFF151515),
            border = BorderStroke(1.dp, Color(0xFF343434))) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(subtitle, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, "Close", tint = Color.White)
                    }
                }
                Spacer(Modifier.height(14.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
                Spacer(Modifier.height(14.dp))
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
private fun SheetSummaryRow(label: String, value: String, small: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = TextSecondary, fontSize = 11.sp)
        Text(
            text = value,
            color = if (small) TextSecondary else TextPrimary,
            fontSize = if (small) 10.sp else 12.sp,
            fontWeight = if (small) FontWeight.Normal else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp)
        )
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
    val foreground = if (selected) Color.Black else Color.White
    val secondary = if (selected) Color(0xFF454545) else Color(0xFFAAAAAA)
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color.White else Color(0xFF222222))
            .border(1.dp, if (selected) Color.White else Color(0xFF333333), RoundedCornerShape(12.dp))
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
            Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.Black, modifier = Modifier.size(20.dp))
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
