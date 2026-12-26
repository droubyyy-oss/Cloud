package com.droubyyy.cloud

import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

/** These tests use the real archive.org, so they need an internet connection. */
class InternetArchiveProviderTest {
    private val provider = InternetArchiveProvider()

    private fun load(id: String): LoadResponse = runBlocking { provider.load("https://archive.org/details/$id") }

    private fun links(data: String): Pair<List<ExtractorLink>, List<SubtitleFile>> = runBlocking {
        val links = mutableListOf<ExtractorLink>()
        val subtitles = mutableListOf<SubtitleFile>()
        assertTrue(provider.loadLinks(data, false, { subtitles.add(it) }, { links.add(it) }))
        links to subtitles
    }

    @Test
    fun everyHomePageRowHasItems() = runBlocking {
        provider.mainPage.forEach {
            val row = provider.getMainPage(1, MainPageRequest(it.name, it.data, it.horizontalImages))
            println("${it.name}: ${row.items.first().list.size}")
            assertTrue(it.name, row.items.first().list.isNotEmpty())
        }
    }

    @Test
    fun searchFindsFilmAndSurvivesSpecialCharacters() = runBlocking {
        val results = provider.search("His Girl: (Friday", 1)!!.items
        assertTrue(results.any { it.url.endsWith("/his_girl_friday") })
        assertEquals(null, provider.search("():", 1))
    }

    @Test
    fun filmHasPlayableLinksAndSubtitles() {
        val film = load("his_girl_friday") as MovieLoadResponse
        assertEquals("His Girl Friday", film.name)
        assertEquals(1940, film.year)
        assertEquals(92, film.duration)
        val (links, subtitles) = links(film.dataUrl)
        assertEquals(listOf(480, 240), links.map { it.quality })
        assertEquals(1, subtitles.size)
        links.forEach {
            val connection = URL(it.url).openConnection() as HttpURLConnection
            connection.requestMethod = "HEAD"
            assertEquals(it.url, 200, connection.responseCode)
        }
    }

    @Test
    fun versionsOfOneFilmAreNotEpisodes() {
        val film = load("Sintel") as MovieLoadResponse
        assertEquals(4, links(film.dataUrl).first.size)
    }

    @Test
    fun itemWithSeveralVideosBecomesEpisodes() {
        val series = load("JudexEpisode01LOmbreMystrieuse1916") as TvSeriesLoadResponse
        println(series.episodes.map { it.name })
        assertTrue(series.episodes.size > 1)
        assertTrue(links(series.episodes.first().data).first.isNotEmpty())
    }

    @Test
    fun emptySubtitlesAreSkipped() {
        val film = load("AboutBan1935") as MovieLoadResponse
        assertTrue(links(film.dataUrl).second.isEmpty())
    }

    @Test
    fun removedItemGivesClearError() {
        try {
            load("night_of_the_living_dead")
            fail("Expected an error")
        } catch (e: Exception) {
            assertEquals("This item is no longer available", e.message)
        }
    }
}
