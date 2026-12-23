package com.example.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CineflixCatalogFilterTest {
    @Test fun localizedCountriesAndCodesDisplayInEnglish() {
        assertEquals("India", englishCountryLabel("ভারত"))
        assertEquals("Bangladesh", englishCountryLabel("বাংলাদেশ"))
        assertEquals("United States", englishCountryLabel("মার্কিন যুক্তরাষ্ট্র"))
        assertEquals("Japan", englishCountryLabel("JP"))
        assertEquals("South Korea", englishCountryLabel("দক্ষিণ কোরিয়া"))
        assertEquals("Nigeria", englishCountryLabel("নাইজেরিয়া"))
        assertEquals("", englishCountryLabel("অজানা দেশ"))
    }
    @Test fun mixedAnimeLabelsAreNormalized() {
        assertEquals("Anime", englishCatalogLabel("Anime অ্যানিমে"))
        assertEquals("Anime", englishCatalogLabel("এনিমে"))
        assertEquals("Animation", englishCatalogLabel("অ্যানিমেশন"))
    }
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
