package com.example.data.repository

import com.example.data.model.*

/** Release has no test data, fixtures, media URLs or activation flag. */
internal object UiAuditCatalog {
    const val enabled = false
    fun movies(category: Int, page: Int): List<MovieSubject> = emptyList()
    fun sections(category: Int, page: Int): List<CategorySection> = emptyList()
    fun detail(id: String): MovieSubject? = null
    fun episodes(id: String, season: Int): List<Episode> = emptyList()
    fun search(query: String, page: Int): List<MovieSubject> = emptyList()
    fun playInfo(id: String): PlayInfo = PlayInfo()
}
