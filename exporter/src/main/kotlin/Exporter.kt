import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.AnimeLoadResponse
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.LiveStreamLoadResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.plugins.BasePlugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import java.io.File
import java.net.URLClassLoader
import java.security.MessageDigest
import java.time.Instant
import java.util.jar.JarFile
import kotlin.system.exitProcess

data class Catalog(val updated: String, val items: List<Item>)

data class Item(
    val id: String,
    val title: String,
    /** movie, series or live */
    val type: String,
    val poster: String?,
    val year: Int?,
    /** Rows of the extension's home page, such as "Silent films" */
    val groups: List<String>,
    /** Name of the extension */
    val source: String,
    /** Path of the [Details], relative to catalog.json */
    val details: String,
)

data class Details(
    val id: String,
    val title: String,
    val type: String,
    val poster: String?,
    val year: Int?,
    val plot: String?,
    val tags: List<String>,
    val minutes: Int?,
    val source: String,
    /** Filled for movies and live */
    val streams: List<Stream>,
    val subtitles: List<Subtitle>,
    /** Filled for series */
    val episodes: List<Part>,
)

data class Part(
    val title: String,
    val season: Int?,
    val episode: Int?,
    val minutes: Int?,
    val streams: List<Stream>,
    val subtitles: List<Subtitle>,
)

data class Stream(val url: String, val label: String, val quality: Int?, val headers: Map<String, String>)
data class Subtitle(val url: String, val label: String)

private class Found(val api: MainAPI, val result: SearchResponse, val groups: MutableSet<String>)

private val json = jacksonObjectMapper().setSerializationInclusion(JsonInclude.Include.NON_NULL)

/** Stay polite to the sites: only a few requests at the same time. */
private val requests = Semaphore(6)

private suspend fun <T> attempt(what: String, block: suspend () -> T): T? = requests.withPermit {
    repeat(2) { round ->
        try {
            return@withPermit withTimeout(60_000) { block() }
        } catch (e: Exception) {
            if (round == 1) println("Skipped $what: ${e.message?.take(150)}")
        }
    }
    null
}

private fun loadExtensions(root: File) {
    root.listFiles().orEmpty().sorted().flatMap { File(it, "build").listFiles { f -> f.extension == "jar" }.orEmpty().toList() }
        .filter { it.parentFile.parentFile.name != "exporter" }
        .forEach { jar ->
            val loader = URLClassLoader(arrayOf(jar.toURI().toURL()), BasePlugin::class.java.classLoader)
            val plugin = JarFile(jar).use { file ->
                file.entries().toList().filter { it.name.endsWith(".class") && '$' !in it.name }
                    .map { loader.loadClass(it.name.removeSuffix(".class").replace('/', '.')) }
                    .firstOrNull { BasePlugin::class.java.isAssignableFrom(it) }
            } ?: return@forEach println("No extension in ${jar.name}")
            (plugin.getDeclaredConstructor().newInstance() as BasePlugin).load()
            println("Loaded ${jar.name}")
        }
}

private suspend fun list(api: MainAPI, pages: Int): List<Found> = coroutineScope {
    val found = LinkedHashMap<String, Found>()
    api.mainPage.map { row ->
        async {
            val results = mutableListOf<Pair<String, SearchResponse>>()
            for (page in 1..pages) {
                val response = attempt("${api.name}, ${row.name}, page $page") {
                    api.getMainPage(page, MainPageRequest(row.name, row.data, row.horizontalImages))
                } ?: break
                response.items.forEach { list -> list.list.forEach { results.add(list.name to it) } }
                if (!response.hasNext) break
            }
            results
        }
    }.awaitAll().flatten().forEach { (group, result) ->
        found.getOrPut(result.url) { Found(api, result, linkedSetOf()) }.groups.add(group)
    }
    found.values.filter { it.result.type != TvType.NSFW }
}

private suspend fun links(api: MainAPI, data: String): Pair<List<Stream>, List<Subtitle>> {
    val streams = mutableListOf<Stream>()
    val subtitles = mutableListOf<Subtitle>()
    api.loadLinks(data, false, { synchronized(subtitles) { subtitles.add(Subtitle(it.url, it.lang)) } }) {
        val headers = it.headers + if (it.referer.isNotBlank()) mapOf("Referer" to it.referer) else emptyMap()
        synchronized(streams) { streams.add(Stream(it.url, it.name, it.quality.takeIf { q -> q > 0 }, headers)) }
    }
    return streams.sortedByDescending { it.quality ?: 0 } to subtitles
}

private suspend fun part(api: MainAPI, episode: Episode, index: Int): Part {
    val (streams, subtitles) = links(api, episode.data)
    val number = episode.episode ?: (index + 1)
    return Part(episode.name ?: "$number", episode.season, number, episode.runTime, streams, subtitles)
}

private suspend fun details(found: Found, id: String): Details? {
    val response: LoadResponse = found.api.load(found.result.url) ?: return null
    if (response.type == TvType.NSFW) return null
    val episodes = when (response) {
        is TvSeriesLoadResponse -> response.episodes
        is AnimeLoadResponse -> response.episodes.values.firstOrNull().orEmpty()
        else -> emptyList()
    }.mapIndexed { index, episode -> part(found.api, episode, index) }.filter { it.streams.isNotEmpty() }
    val (streams, subtitles) = when (response) {
        is MovieLoadResponse -> links(found.api, response.dataUrl)
        is LiveStreamLoadResponse -> links(found.api, response.dataUrl)
        else -> emptyList<Stream>() to emptyList()
    }
    if (streams.isEmpty() && episodes.isEmpty()) return null
    return Details(
        id = id,
        title = response.name,
        type = when {
            response is LiveStreamLoadResponse || response.type == TvType.Live -> "live"
            episodes.isNotEmpty() -> "series"
            else -> "movie"
        },
        poster = response.posterUrl ?: found.result.posterUrl,
        year = response.year,
        plot = response.plot,
        tags = response.tags.orEmpty(),
        minutes = response.duration,
        source = found.api.name,
        streams = streams,
        subtitles = subtitles,
        episodes = episodes,
    )
}

/** Arguments: repository folder, output folder, pages to read of every row. */
fun main(args: Array<String>) {
    val output = File(args[1]).apply { deleteRecursively() }
    val itemsFolder = File(output, "items").apply { mkdirs() }
    val pages = args[2].toInt()

    loadExtensions(File(args[0]))

    val items = runBlocking(Dispatchers.IO) {
        val found = APIHolder.allProviders.toList().filter { it.hasMainPage }
            .map { async { list(it, pages) } }.awaitAll().flatten()
        println("Found ${found.size} items")
        found.map { entry ->
            async {
                val id = MessageDigest.getInstance("SHA-256")
                    .digest("${entry.api.name} ${entry.result.url}".toByteArray())
                    .joinToString("") { "%02x".format(it) }.take(16)
                val details = attempt(entry.result.url) { details(entry, id) } ?: return@async null
                File(itemsFolder, "$id.json").writeText(json.writeValueAsString(details))
                Item(id, details.title, details.type, details.poster, details.year, entry.groups.toList(), details.source, "items/$id.json")
            }
        }.awaitAll().filterNotNull()
    }

    // Never replace a good catalog with an empty one because a site was down.
    if (items.isEmpty()) {
        println("Nothing was exported")
        exitProcess(1)
    }
    File(output, "catalog.json").writeText(json.writeValueAsString(Catalog(Instant.now().toString(), items)))
    println("Exported ${items.size}: " + items.groupingBy { it.type }.eachCount())
    exitProcess(0)
}
