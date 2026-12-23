package com.example.download

import java.io.File
import java.io.IOException
import java.util.UUID

/** Keeps the existing root/show/episode/video layout, including for removable storage. */
object OfflineMedia {
    private val episode = Regex("""^(.+)_S(\d+)E(\d+)$""", RegexOption.IGNORE_CASE)
    private val unsafe = Regex("""[^\p{L}\p{M}\p{N}.-]""")
    internal fun component(value: String): String =
        value.trim().replace(unsafe, "_").take(56).trim('.').ifBlank { "video" }

    fun destination(root: File, id: String, name: String, title: String, quality: String?): File {
        val identity = if (id.isBlank() || id == "0") "name:$name" else "id:$id"
        val show = File(root, "cf-" + UUID.nameUUIDFromBytes(identity.toByteArray()))
        val series = component(name)
        // Keep the suffix even if the display name is long or contains non-Latin characters.
        val suffix = Regex("""[ _]S(\d+)E(\d+)$""").find(title.takeUnless { it == name }.orEmpty())
        val stem = if (suffix == null) component(title) else {
            val season = suffix.groupValues[1]
            val number = suffix.groupValues[2].padStart(2, '0')
            "${series}_S${season}E$number"
        }
        val variant = quality?.takeIf { it.isNotBlank() }?.let(::component)?.take(16) ?: "default"
        return File(File(show, "$stem--$variant"), "$stem.mp4")
    }

    /** Both partial and final files are in the same directory. Never delete a playable copy first. */
    @Synchronized
    fun publish(part: File, target: File) {
        if (part.length() <= 0L || target.exists() || !part.renameTo(target)) {
            throw IOException("Could not save ${target.name} without replacing an existing file")
        }
    }

    fun showTitle(file: File): String =
        (episode.matchEntire(file.nameWithoutExtension)?.groupValues?.get(1) ?: file.nameWithoutExtension)
            .replace('_', ' ').trim().ifBlank { file.nameWithoutExtension }

    private fun isEpisodeDirectory(parent: File, file: File) =
        parent.name == file.nameWithoutExtension || parent.name.startsWith(file.nameWithoutExtension + "--")

    fun groupKey(file: File): String {
        val parent = file.parentFile
        return if (parent != null && isEpisodeDirectory(parent, file))
            parent.parentFile?.absolutePath + "/" + showTitle(file)
        else parent?.absolutePath + "/" + showTitle(file)
    }

    private data class Position(val season: Int, val number: Int) : Comparable<Position> {
        override fun compareTo(other: Position) = compareValuesBy(this, other, Position::season, Position::number)
    }

    private fun position(file: File): Position? {
        val m = episode.matchEntire(file.nameWithoutExtension) ?: return null
        return Position(m.groupValues[2].toIntOrNull() ?: return null, m.groupValues[3].toIntOrNull() ?: return null)
    }

    /** Supports old flat series folders and one subfolder per episode. */
    fun nextEpisode(file: File): File? {
        val current = position(file) ?: return null
        val parent = file.parentFile ?: return null
        val videos = if (isEpisodeDirectory(parent, file)) {
            parent.parentFile?.listFiles().orEmpty().asSequence()
                .filter { it.isDirectory && it.name.startsWith(file.nameWithoutExtension.substringBeforeLast("_S") + "_S") }
                .flatMap { it.listFiles().orEmpty().asSequence() }
        } else parent.listFiles().orEmpty().asSequence()
        val variant = parent.name.substringAfterLast("--", "")
        return videos.filter {
            it.isFile && it.length() > 0 && (it.extension.equals("mp4", true) || it.extension.equals("mkv", true)) &&
                groupKey(it) == groupKey(file)
        }.mapNotNull { candidate ->
            position(candidate)?.takeIf { it > current }?.let { it to candidate }
        }.minWithOrNull(compareBy({ it.first }, { it.second.parentFile?.name?.substringAfterLast("--", "") != variant },
            { it.second.absolutePath }))?.second
    }
}
