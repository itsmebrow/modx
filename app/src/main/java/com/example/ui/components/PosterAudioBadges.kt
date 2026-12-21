package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MovieSubject

private val namedAudio = Regex("""\b(hindi|bengali|bangla|english)\b""", RegexOption.IGNORE_CASE)
private val audioCodes = Regex("""\b(hi|hin|bn|ben|en|eng)\b""", RegexOption.IGNORE_CASE)
private val titleAudio = Regex("""\b(hindi|bengali|bangla|english)\s+(?:dubbed|dub|audio)\b""", RegexOption.IGNORE_CASE)
private val titleGroups = Regex("""\[([^\]]+)\]|\(([^)]+)\)""")
private val subtitleMarker = Regex("""\b(subtitles?|subbed|subs?|caption[s]?)\b""", RegexOption.IGNORE_CASE)

internal fun posterAudioLanguages(movie: MovieSubject): List<String> {
    if (movie.itemType.uppercase() in setOf("FILTER", "STAFF", "COLLECTION")) return emptyList()
    val found = mutableSetOf<String>()
    fun add(value: String, allowCodes: Boolean) {
        if (subtitleMarker.containsMatchIn(value)) return
        val matches = namedAudio.findAll(value).map { it.value }.toList() +
            if (allowCodes) audioCodes.findAll(value).map { it.value }.toList() else emptyList()
        matches.forEach {
            when (it.lowercase(java.util.Locale.ROOT)) {
                "hindi", "hi", "hin" -> found.add("Hindi")
                "bengali", "bangla", "bn", "ben" -> found.add("Bengali")
                "english", "en", "eng" -> found.add("English")
            }
        }
    }
    movie.dubs.forEach { add(it, true) }
    movie.resourceDetectors.forEach { add(it.name, true) }
    titleGroups.findAll(movie.name).forEach {
        val group = it.groupValues[1].ifBlank { it.groupValues[2] }
        add(group, false)
    }
    titleAudio.findAll(movie.name).forEach { add(it.value, false) }
    return listOf("Hindi", "Bengali", "English").filter { it in found }
}

@Composable
fun PosterAudioBadges(movie: MovieSubject, modifier: Modifier = Modifier, compact: Boolean = false) {
    val languages = remember(movie.name, movie.dubs, movie.resourceDetectors, movie.itemType) { posterAudioLanguages(movie) }
    if (languages.isEmpty()) return
    Column(modifier = modifier.padding(3.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        languages.forEach { language ->
            Text(
                text = language,
                color = Color.White,
                fontSize = if (compact) 8.sp else 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.background(Color.Black.copy(alpha = 0.84f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}
