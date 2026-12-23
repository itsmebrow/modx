package com.example.download

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadStorageAccessTest {
    @Test fun currentAndLegacyFoldersIncludeRemovableStorageWithoutDuplicates() {
        val publicMovies = File("/public/Movies")
        val external = File("/app/Movies")
        val removable = File("/sd/Movies")
        val internal = File("/internal")
        val roots = DownloadStorageAccess.mediaRoots(
            publicMovies, listOf(external, removable, external), internal
        )
        val bases = listOf(publicMovies, external, removable, internal)
        assertEquals(
            bases.map { File(it, "CineFlix") } + bases.map { File(it, "AnyFilm") } +
                File(publicMovies, "Genga World"),
            roots
        )
    }

    @Test fun missingExternalVolumesKeepPrivateAndPublicDownloadsDiscoverable() {
        val roots = DownloadStorageAccess.mediaRoots(File("/movies"), emptyList(), File("/data"))
        assertEquals(
            listOf("/movies/CineFlix", "/data/CineFlix", "/movies/AnyFilm", "/data/AnyFilm", "/movies/Genga World"),
            roots.map { it.path }
        )
    }
}
