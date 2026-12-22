package com.example.data.model

// For providers with separate fixed-resolution URLs, choose a reasonable initial
// quality. Native adaptive manifests are handled by Media3, not URL rewriting.
internal fun playbackHeight(label: String): Int? {
    val q = label.trim().lowercase(java.util.Locale.ROOT)
    return when {
        q.contains("4k") -> 2160
        q.contains("2k") -> 1440
        else -> Regex("""(?<!\d)(2160|1440|1080|720|540|480|360|240|144)(?!\d)""").find(q)?.value?.toIntOrNull()
    }
}

internal fun selectBalancedPlaybackStream(candidates: List<StreamItem>, preferredHeight: Int): StreamItem? {
    val known = candidates.mapNotNull { stream -> playbackHeight(stream.quality)?.let { it to stream } }
    return known.filter { it.first <= preferredHeight }.maxByOrNull { it.first }?.second
        ?: known.minByOrNull { it.first }?.second
        ?: candidates.firstOrNull()
}
