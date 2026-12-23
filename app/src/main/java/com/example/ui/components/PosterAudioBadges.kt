package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MovieSubject
import java.util.Locale

private val aliases = linkedMapOf(
    "Hindi" to listOf("hindi", "hi", "hin"),
    "Bengali" to listOf("bengali", "bangla", "bn", "ben"),
    "English" to listOf("english", "en", "eng"),
    "Korean" to listOf("korean", "ko", "kor"),
    "Japanese" to listOf("japanese", "ja", "jpn"),
    "Chinese" to listOf("chinese", "mandarin", "cantonese", "zh", "zho", "chi", "cmn", "yue"),
    "Tamil" to listOf("tamil", "ta", "tam"),
    "Telugu" to listOf("telugu", "te", "tel"),
    "Malayalam" to listOf("malayalam", "ml", "mal"),
    "Kannada" to listOf("kannada", "kn", "kan"),
    "Urdu" to listOf("urdu", "ur", "urd"),
    "Punjabi" to listOf("punjabi", "pa", "pan"),
    "Marathi" to listOf("marathi", "mr", "mar"),
    "Gujarati" to listOf("gujarati", "gu", "guj"),
    "Spanish" to listOf("spanish", "es", "spa"),
    "French" to listOf("french", "fr", "fra", "fre"),
    "Arabic" to listOf("arabic", "ar", "ara"),
    "Turkish" to listOf("turkish", "tr", "tur"),
    "Thai" to listOf("thai", "th", "tha"),
    "Indonesian" to listOf("indonesian", "id", "ind"),
    "Russian" to listOf("russian", "ru", "rus"),
    "German" to listOf("german", "de", "deu", "ger"),
    "Italian" to listOf("italian", "it", "ita"),
    "Portuguese" to listOf("portuguese", "pt", "por"),
    "Vietnamese" to listOf("vietnamese", "vi", "vie"),
    "Tagalog" to listOf("tagalog", "filipino", "tl", "tgl", "fil"),
    "Persian" to listOf("persian", "farsi", "fa", "fas", "per"),
    "Dutch" to listOf("dutch", "nl", "nld", "dut"),
    "Polish" to listOf("polish", "pl", "pol"),
    "Malay" to listOf("malay", "ms", "msa", "may"),
    "Nepali" to listOf("nepali", "ne", "nep")
)
private val names = aliases.flatMap { (label, keys) -> keys.filter { it.length > 3 }.map { it to label } }.toMap()
private val codes = aliases.flatMap { (label, keys) -> keys.filter { it.length <= 3 }.map { it to label } }.toMap()
private val wordPattern = Regex("""[A-Za-z]+""")
private val titleGroups = Regex("""\[([^\]]+)\]|\(([^)]+)\)""")
private val subtitleMarker = Regex("""\b(subtitles?|subbed|subs?|caption[s]?)\b""", RegexOption.IGNORE_CASE)
private val originalMarker = Regex("""\b(original|native)\b""", RegexOption.IGNORE_CASE)
private val dubMarker = Regex("""\b(dub|dubbed|dubbing)\b""", RegexOption.IGNORE_CASE)
private val titleAudio = Regex("""\b(hindi|bengali|bangla|english|korean|japanese|chinese|tamil|telugu|malayalam|kannada|urdu|punjabi|spanish|french|arabic|turkish|thai)\s+(?:dubbed|dub|audio)\b""", RegexOption.IGNORE_CASE)

private fun languages(value: String, allowCodes: Boolean = false): Set<String> {
    if (subtitleMarker.containsMatchIn(value)) return emptySet()
    val lower = value.lowercase(Locale.ROOT).trim()
    val words = wordPattern.findAll(lower).map { it.value }.toList()
    val result = words.mapNotNull { names[it] }.toMutableSet()
    if (allowCodes) {
        // Locale codes can appear in explicit metadata, not ordinary movie titles.
        words.forEach { codes[it]?.let(result::add) }
    }
    return result
}

internal fun posterAudioLanguages(movie: MovieSubject): List<String> {
    if (movie.itemType.uppercase(Locale.ROOT) in setOf("FILTER", "STAFF", "COLLECTION")) return emptyList()
    val audio = movie.dubs + movie.resourceDetectors.map { it.name }
    val titleLabels = titleGroups.findAll(movie.name).map { it.groupValues[1].ifBlank { it.groupValues[2] } }.toList() +
        titleAudio.findAll(movie.name).map { it.value }.toList()
    val known = audio.flatMap { languages(it, true) }.toSet() + titleLabels.flatMap { languages(it) }
    val original = movie.originalLanguage?.let { languages(it, true).singleOrNull() }
    listOf("Hindi", "Bengali", "English").firstOrNull { it in known || original == it }?.let {
        return listOf(if (it == "Bengali") "Bangla" else it)
    }
    if (original != null) return listOf(original)
    val explicitlyOriginal = (audio + titleLabels).filter { originalMarker.containsMatchIn(it) }
        .flatMap { languages(it, true) }.toSet().singleOrNull()
    if (explicitlyOriginal != null) return listOf(explicitlyOriginal)
    // A single known language may be displayed when no original field is sent.
    // Never pick arbitrarily from several languages or mistake a dub-only label for original audio.
    val only = known.singleOrNull()
    return if (only != null && (audio + titleLabels).none { dubMarker.containsMatchIn(it) && only in languages(it, true) }) listOf(only) else emptyList()
}

@Composable
fun PosterAudioBadges(movie: MovieSubject, modifier: Modifier = Modifier, compact: Boolean = false) {
    val language = remember(movie.name, movie.dubs, movie.resourceDetectors, movie.itemType, movie.originalLanguage) {
        posterAudioLanguages(movie).singleOrNull()
    } ?: return
    Text(
        text = language,
        color = Color.White,
        fontSize = if (compact) 8.sp else 10.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = modifier.padding(3.dp)
            .background(Color.Black.copy(alpha = 0.84f), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 2.dp)
    )
}
