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


// Choose the highest available real resolution that fits the initial network
// estimate, reserving 25% for bitrate bursts. Unknown speed uses a modest start.
internal fun selectInitialAutoPlaybackStream(
    candidates: List<StreamItem>, estimatedBps: Long, deviceCap: Int
): StreamItem? {
    val usable = candidates.filter(::validPlaybackStream)
    if (usable.isEmpty()) return null
    usable.firstOrNull { it.quality.equals("Auto", true) }?.let { return it }
    val known = usable.mapNotNull { item -> playbackHeight(item.quality)?.let { it to item } }
    val budget = if (estimatedBps > 0L) (estimatedBps * 0.75).toLong() else 0L
    val withinCap = known.filter { it.first <= deviceCap }
    if (estimatedBps <= 0L) return selectBalancedPlaybackStream(usable, minOf(480, deviceCap))
    return withinCap.filter { autoQualityRequiredBps(it.first) <= budget }.maxByOrNull { it.first }?.second
        ?: withinCap.minByOrNull { it.first }?.second
        ?: known.minByOrNull { it.first }?.second
        ?: usable.firstOrNull()
}

// Conservative estimates include headroom for audio and variable bitrate.
// The provider may encode at a different bitrate; these are not guaranteed speeds.
internal fun autoQualityRequiredBps(height: Int): Long = when {
    height <= 240 -> 650_000L
    height <= 360 -> 1_200_000L
    height <= 480 -> 2_000_000L
    height <= 720 -> 4_000_000L
    height <= 1080 -> 7_000_000L
    else -> 12_000_000L
}

internal fun validPlaybackStream(stream: StreamItem): Boolean {
    val url = stream.url.trim()
    return (url.startsWith("https://", true) || url.startsWith("http://", true)) &&
        !url.contains("dummy.mp4", true) && !url.contains("example.invalid", true) &&
        !url.contains("notice.mp4", true) && !url.contains("please_update", true) &&
        !url.contains("b164fbfb4347792950bdfbfb563d39d9.mp4", true)
}

// Shared URLs are handled by native track selection, not source reopens.
internal fun nextAutoPlaybackStream(
    streams: List<StreamItem>, current: StreamItem, cap: Int, bitrate: Long, downgrade: Boolean
): StreamItem? {
    val height = playbackHeight(current.quality) ?: return null
    val candidates = streams.filter { validPlaybackStream(it) && it.url != current.url }
        .mapNotNull { item -> playbackHeight(item.quality)?.let { it to item } }
        .filter { it.first <= cap }
    if (downgrade) {
        val lower = candidates.filter { it.first < height }
        return lower.filter { autoQualityRequiredBps(it.first) <= bitrate }
            .maxByOrNull { it.first }?.second ?: lower.minByOrNull { it.first }?.second
    }
    return candidates.filter { it.first > height && autoQualityRequiredBps(it.first) <= bitrate }
        .minByOrNull { it.first }?.second
}
