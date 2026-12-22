package com.example.data.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CineflixCatalogFilterTest {
    @Test fun seriesTypeSurvivesFilterMapping() {
        for (type in listOf<Any>(2, 2.0, "2", "2.0", "Series")) {
            val isSeries = readCatalogIsTvShow(mapOf("subjectType" to type))
            val subject = MovieSubject("fixture", "Fixture", "", isTvShow = isSeries, genres = listOf("Drama"))
            assertTrue(subject.matchesCineflixTab(5))
            assertFalse(subject.matchesCineflixTab(2))
        }
    }
    @Test fun movieTypeDoesNotEnterSeries() {
        assertFalse(readCatalogIsTvShow(mapOf("subjectType" to 1)))
        assertFalse(readCatalogIsTvShow(mapOf("subjectType" to "Movie")))
        assertTrue(readCatalogIsTvShow(mapOf("isTvShow" to true)))
    }
}
