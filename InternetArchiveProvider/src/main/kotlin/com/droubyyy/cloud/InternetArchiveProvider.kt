package com.droubyyy.cloud

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import com.lagradost.cloudstream3.ErrorLoadingException
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SearchResponseList
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.mainPageOf
import com.lagradost.cloudstream3.newEpisode
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.newSearchResponseList
import com.lagradost.cloudstream3.newSubtitleFile
import com.lagradost.cloudstream3.newTvSeriesLoadResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink
import org.jsoup.Jsoup
import java.net.URLEncoder
import kotlin.math.roundToInt

class InternetArchiveProvider : MainAPI() {
    override var mainUrl = "https://archive.org"
    override var name = "Internet Archive"
    override var lang = "en"
    override val hasMainPage = true
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries)

    // archive.org collection -> title of the row on the home page
    override val mainPage = mainPageOf(
        "feature_films" to "Feature films",
        "silent_films" to "Silent films",
        "SciFi_Horror" to "Sci-Fi & horror",
        "animationandcartoons" to "Animation",
        "prelinger" to "Documentary & archive footage",
    )

    private val mapper = jacksonObjectMapper()

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val (items, hasNext) = query("collection:${request.data}", page, "downloads desc")
        return newHomePageResponse(request, items, hasNext)
    }

    override suspend fun search(query: String, page: Int): SearchResponseList? {
        // Keep letters and digits of any language, so that input can't break the query syntax.
        val words = Regex("[\\p{L}\\p{M}\\p{N}]+").findAll(query).map { it.value.lowercase() }.toList()
        if (words.isEmpty()) return null
        val (items, hasNext) = query("title:(${words.joinToString(" AND ")})", page, "downloads desc")
        return newSearchResponseList(items, hasNext)
    }

    private suspend fun query(filter: String, page: Int, sort: String): Pair<List<SearchResponse>, Boolean> {
        val q = "$filter AND $LICENSE_FILTER"
        val url = "$mainUrl/advancedsearch.php?q=${encode(q)}&fl=identifier,title,year" +
            "&sort=${encode(sort)}&rows=$PAGE_SIZE&page=$page&output=json"
        val response = mapper.readTree(app.get(url).text).path("response")
        val items = response.path("docs").mapNotNull { doc ->
            val id = doc.text("identifier") ?: return@mapNotNull null
            newMovieSearchResponse(doc.text("title") ?: id, "$mainUrl/details/$id", TvType.Movie) {
                posterUrl = poster(id)
                year = doc.text("year")?.toIntOrNull()
            }
        }
        return items to (response.path("numFound").asInt() > page * PAGE_SIZE)
    }

    override suspend fun load(url: String): LoadResponse {
        val id = url.trimEnd('/').substringAfterLast('/')
        val root = mapper.readTree(app.get("$mainUrl/metadata/$id").text)
        val metadata = root.path("metadata")
        // Items that were taken down return an almost empty object.
        if (metadata.isEmpty) throw ErrorLoadingException("This item is no longer available")

        val parts = findParts(id, root.path("files").toList())
        if (parts.isEmpty()) throw ErrorLoadingException("This item has no playable video")

        val title = metadata.text("title") ?: id
        val plotText = metadata.path("description").texts()
            .joinToString("\n\n") { Jsoup.parse(it).text() }.ifBlank { null }
        val yearNumber = (metadata.text("year") ?: metadata.text("date"))
            ?.let { Regex("\\d{4}").find(it)?.value?.toIntOrNull() }
        val tagList = metadata.path("subject").texts()
            .flatMap { it.split(';') }.map { it.trim() }.filter { it.isNotEmpty() }

        // Parts of the same length are versions of one film (stereo/surround, re-encodes...).
        val longest = parts.maxOf { it.seconds }
        val isSingleFilm = parts.size == 1 || longest > 0 && parts.all { longest - it.seconds <= 2 }

        if (isSingleFilm) {
            val playback = Playback(parts.flatMap { it.playback.videos }, parts.flatMap { it.playback.subtitles })
            return newMovieLoadResponse(title, url, TvType.Movie, mapper.writeValueAsString(playback)) {
                posterUrl = poster(id)
                plot = plotText
                year = yearNumber
                tags = tagList
                duration = minutes(longest)
            }
        }

        val episodes = parts.mapIndexed { index, part ->
            newEpisode(mapper.writeValueAsString(part.playback)) {
                name = part.title
                season = 1
                episode = index + 1
                runTime = minutes(part.seconds)
            }
        }
        return newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodes) {
            posterUrl = poster(id)
            plot = plotText
            year = yearNumber
            tags = tagList
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val playback = mapper.readValue<Playback>(data)
        playback.subtitles.forEach { subtitleCallback(newSubtitleFile(it.label, it.url)) }
        playback.videos.forEach { video ->
            callback(
                newExtractorLink(name, "$name ${video.label}", video.url, ExtractorLinkType.VIDEO) {
                    quality = video.quality
                }
            )
        }
        return playback.videos.isNotEmpty()
    }

    /** Groups the files of an item, so that all encodes of the same video end up in one part. */
    private fun findParts(id: String, files: List<JsonNode>): List<Part> {
        val available = files.filter { it.text("private") != "true" && (it.text("size")?.toLongOrNull() ?: 0) > 0 }
        val videos = PLAYABLE.firstNotNullOfOrNull { extensions ->
            available.filter { extension(it) in extensions }.ifEmpty { null }
        } ?: return emptyList()
        val subtitles = available.filter { extension(it) in SUBTITLES }

        return videos.groupBy { (it.text("original") ?: it.text("name")!!).substringBeforeLast('.') }
            .map { (key, encodes) ->
                Part(
                    title = encodes.firstNotNullOfOrNull { it.text("title") }
                        ?: key.substringAfterLast('/').replace('_', ' '),
                    seconds = encodes.maxOf { seconds(it.text("length")) },
                    playback = Playback(
                        videos = encodes.sortedByDescending { it.text("size")!!.toLong() }.map {
                            val height = it.text("height")?.toIntOrNull()?.takeIf { h -> h > 0 }
                            Video(
                                url = fileUrl(id, it),
                                label = it.text("format") ?: extension(it),
                                quality = height ?: Qualities.Unknown.value,
                            )
                        },
                        subtitles = subtitles.filter { it.text("name")!!.startsWith("$key.") }.map {
                            val isAutomatic = it.text("name")!!.contains(".asr.")
                            Subtitle(fileUrl(id, it), if (isAutomatic) "Auto-generated" else "Subtitles")
                        },
                    ),
                )
            }
            .sortedWith(compareBy(NATURAL_ORDER) { it.title })
    }

    private fun poster(id: String) = "$mainUrl/services/img/$id"

    private fun fileUrl(id: String, file: JsonNode) =
        "$mainUrl/download/$id/" + file.text("name")!!.split('/').joinToString("/") { encode(it) }

    data class Playback(val videos: List<Video>, val subtitles: List<Subtitle>)
    data class Video(val url: String, val label: String, val quality: Int)
    data class Subtitle(val url: String, val label: String)
    private class Part(val title: String, val seconds: Double, val playback: Playback)

    private companion object {
        const val PAGE_SIZE = 30

        /** Only items whose uploader declared a public domain or Creative Commons license. */
        const val LICENSE_FILTER =
            "mediatype:movies AND licenseurl:(*publicdomain* OR *creativecommons*)"

        /** Formats that Android plays well, then the older ones that only some players support. */
        val PLAYABLE = listOf(
            setOf("mp4", "m4v", "mkv", "webm"),
            setOf("mpeg", "mpg", "avi", "ogv", "mov"),
        )
        val SUBTITLES = setOf("srt", "vtt")

        /** Sorts "Part 2" before "Part 10". */
        val NATURAL_ORDER = Comparator<String> { a, b -> naturalKey(a).compareTo(naturalKey(b)) }

        fun naturalKey(text: String) =
            text.lowercase().replace(Regex("\\d+")) { it.value.padStart(12, '0') }

        fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

        fun extension(file: JsonNode) = file.text("name").orEmpty().substringAfterLast('.', "").lowercase()

        fun minutes(seconds: Double) = (seconds / 60).roundToInt().takeIf { it > 0 }

        /** Accepts both "5504.57" and "1:31:44". */
        fun seconds(length: String?): Double =
            length.orEmpty().split(':').fold(0.0) { total, part -> total * 60 + (part.toDoubleOrNull() ?: 0.0) }

        /** archive.org returns the same field either as a single value or as a list. */
        fun JsonNode.texts(): List<String> = when {
            isMissingNode || isNull -> emptyList()
            isArray -> map { it.asText() }
            else -> listOf(asText())
        }

        fun JsonNode.text(field: String): String? = path(field).texts().firstOrNull { it.isNotBlank() }
    }
}
