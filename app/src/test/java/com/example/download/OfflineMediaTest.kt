package com.example.download

import java.io.File
import java.io.IOException
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OfflineMediaTest {
    @get:Rule val temp = TemporaryFolder()
    private fun saved(file: File) = file.apply { parentFile!!.mkdirs(); writeText("complete") }
    private fun video(id: String, name: String, episode: String = "", quality: String = "720p") =
        OfflineMedia.destination(temp.root, id, name, (name + " " + episode).trim(), quality)

    @Test fun bengaliNamesAndRemakesAreDistinct() {
        val first = video("1", "বন")
        val second = video("2", "মন")
        val remake = video("3", "বন")
        assertEquals("বন.mp4", first.name)
        assertEquals("মন.mp4", second.name)
        assertNotEquals(first, remake)
        assertNotEquals(OfflineMedia.groupKey(first), OfflineMedia.groupKey(remake))
        assertNotEquals(first, video("1", "বন", quality = "1080p"))
    }

    @Test fun longNameKeepsEpisodeAndStaysInRoot() {
        val movie = video("../", "../" + "মেঘ".repeat(60), "S1E9")
        assertTrue(movie.name.endsWith("_S1E09.mp4"))
        assertTrue(movie.canonicalPath.startsWith(temp.root.canonicalPath + "/"))
        assertTrue(movie.name.toByteArray().size < 240)
    }

    @Test fun advancesNumericallyInSameShowAndQualityOnly() {
        val first = saved(video("1", "Show", "S1E9"))
        saved(video("2", "Show", "S1E10"))
        saved(video("1", "Show", "S1E10", "360p"))
        val next = saved(video("1", "Show", "S1E10"))
        val last = saved(video("1", "Show", "S2E1"))
        assertEquals(next, OfflineMedia.nextEpisode(first))
        assertEquals(last, OfflineMedia.nextEpisode(next))
        assertNull(OfflineMedia.nextEpisode(last))
    }

    @Test fun priorNestedAndFlatLayoutsStillWork() {
        val first = saved(File(temp.root, "TV/TV_S1E01/TV_S1E01.mp4"))
        val next = saved(File(temp.root, "TV/TV_S1E02/TV_S1E02.mp4"))
        assertEquals(next, OfflineMedia.nextEpisode(first))
        val flat = saved(File(temp.root, "Show_S1E9.mp4"))
        val end = saved(File(temp.root, "Show_S1E10.mkv"))
        saved(File(temp.root, "Other_S1E11.mp4"))
        assertEquals(end, OfflineMedia.nextEpisode(flat))
        assertNull(OfflineMedia.nextEpisode(end))
    }

    @Test fun existingVideoSurvivesPublicationConflict() {
        val target = saved(video("1", "Film"))
        val part = File(target.path + ".part").apply { writeText("new") }
        assertThrows(IOException::class.java) { OfflineMedia.publish(part, target) }
        assertEquals("complete", target.readText())
        assertEquals("new", part.readText())
    }
}
