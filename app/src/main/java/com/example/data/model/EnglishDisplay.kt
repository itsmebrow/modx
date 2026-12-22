package com.example.data.model

import android.os.Build

// Presentation only. Preserve original titles, IDs and audio/subtitle track identities.
internal fun isLatinDisplayText(value: String): Boolean =
    value.none { ch -> ch.isLetter() && Character.UnicodeScript.of(ch.code) != Character.UnicodeScript.LATIN }

private val englishNames = mapOf(
    "বাংলা" to "Bengali",
    "العَرَبِيةُ" to "Arabic",
    "اُردُو" to "Urdu",
    "हिन्दी" to "Hindi",
    "ਪੰਜਾਬੀ" to "Punjabi",
    "தமிழ்" to "Tamil",
    "తెలుగు" to "Telugu",
    "ಕನ್ನಡ" to "Kannada",
    "മലയാളം" to "Malayalam",
    "ગુજરાતી" to "Gujarati",
    "français" to "French",
    "português" to "Portuguese",
    "русский" to "Russian",
    "ภาษาไทย" to "Thai",
    "tiếng việt" to "Vietnamese",
    "中文" to "Chinese",
    "日本語" to "Japanese",
    "한국어" to "Korean",
    "español" to "Spanish",
    "deutsch" to "German",
    "italiano" to "Italian",
    "türkçe" to "Turkish",
    "ελληνικά" to "Greek",
    "עברית" to "Hebrew",
    "polski" to "Polish",
    "nederlands" to "Dutch",
    "বাংলা ডাব" to "Bengali Dub",
    "বাংলা ডাবিং" to "Bengali Dub",
    "হিন্দি" to "Hindi",
    "হিন্দি ডাব" to "Hindi Dub",
    "ইংরেজি" to "English",
    "हिंदी" to "Hindi",
    "हिंदी डब" to "Hindi Dub",
    "अंग्रेज़ी" to "English",
    "अंग्रेजी" to "English",
    "العربية" to "Arabic",
    "اردو" to "Urdu",
    "सभी" to "All",
    "श्रेणियाँ" to "Categories",
    "एक्शन" to "Action",
    "कॉमेडी" to "Comedy",
    "ड्रामा" to "Drama",
    "रोमांस" to "Romance",
    "थ्रिलर" to "Thriller",
    "ক্যাটাগরি" to "Categories",
    "বিভাগ" to "Categories",
    "সব" to "All",
    "সকল" to "All"
)

private val latinTransliterator by lazy {
    if (Build.VERSION.SDK_INT >= 29) runCatching {
        android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII")
    }.getOrNull() else null
}

internal fun englishUiText(value: String?, fallback: String = "Not available in English"): String {
    val raw = value?.trim().orEmpty()
    if (raw.isBlank() || raw.equals("null", true)) return fallback
    val known = englishNames[raw.lowercase(java.util.Locale.ROOT)] ?: englishCatalogLabel(raw)
    if (isLatinDisplayText(known)) return known
    val roman = if (Build.VERSION.SDK_INT >= 29) runCatching {
        val converter = latinTransliterator ?: return@runCatching ""
        synchronized(converter) { converter.transliterate(known) }
    }.getOrNull().orEmpty() else ""
    return roman.takeIf { it.isNotBlank() && isLatinDisplayText(it) } ?: fallback
}

internal fun MovieSubject.englishUiTitle(): String =
    englishTitle?.trim()?.takeIf { it.isNotBlank() && isLatinDisplayText(it) }
        ?: englishUiText(name, "Title unavailable in English")

internal fun MovieSubject.englishUiDescription(): String =
    listOfNotNull(englishDescription, description).firstOrNull {
        it.isNotBlank() && !it.equals("null", true) && isLatinDisplayText(it)
    } ?: "Description unavailable in English."

internal fun englishUiLanguage(raw: String): String =
    englishUiText(raw, "Unknown language")
