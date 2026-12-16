package com.sereneova.neovanime.extensions

import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.model.*
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.*
import org.json.JSONArray
import org.json.JSONObject
import rx.Observable
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

object Net {
    fun get(url: String, headers: Map<String, String> = emptyMap()): String {
        var current = url
        repeat(6) {
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 20000
            conn.readTimeout = 30000
            conn.setRequestProperty("User-Agent", "Neovanime/1.1 (Sereneova; legal-source extension)")
            conn.setRequestProperty("Accept", "application/json,text/html,application/xhtml+xml,*/*;q=0.8")
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location") ?: throw IllegalStateException("Redirect without location")
                current = URL(URL(current), loc).toString()
                conn.disconnect()
                return@repeat
            }
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() } ?: ""
            conn.disconnect()
            if (code !in 200..299) throw IllegalStateException("HTTP $code from ${URL(current).host}: ${text.take(180)}")
            return text
        }
        throw IllegalStateException("Too many redirects")
    }
    fun json(url: String, headers: Map<String, String> = emptyMap()) = JSONObject(get(url, headers))
    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

fun sourceId(name: String, lang: String): Long {
    val bytes = MessageDigest.getInstance("MD5").digest("${name.lowercase()}/$lang/1".toByteArray())
    return (0..7).map { bytes[it].toLong() and 0xff shl 8 * (7 - it) }.reduce(Long::or) and Long.MAX_VALUE
}
fun JSONObject.str(key: String): String = optString(key, "").takeIf { it != "null" } ?: ""
fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
fun String.cleanHtml(): String = replace(Regex("<[^>]+>"), " ")
    .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
    .replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim()
fun String.abs(base: String): String = when {
    startsWith("http://") || startsWith("https://") -> this
    startsWith("//") -> "https:$this"
    else -> URL(URL(base), this).toString()
}

abstract class BaseAnimeSource(
    override val name: String,
    override val lang: String,
    val baseUrl: String,
) : AnimeCatalogueSource {
    override val id: Long = sourceId(name, lang)
    override val supportsLatest: Boolean = true
    override fun getFilterList(): AnimeFilterList = AnimeFilterList()
    override fun fetchPopularAnime(page: Int): Observable<AnimesPage> = throw UnsupportedOperationException()
    override fun fetchSearchAnime(page: Int, query: String, filters: AnimeFilterList): Observable<AnimesPage> = throw UnsupportedOperationException()
    override fun fetchLatestUpdates(page: Int): Observable<AnimesPage> = throw UnsupportedOperationException()
    override suspend fun getAnimeSeasonUpdate(anime: SAnime, seasons: List<SAnime>, fetchDetails: Boolean, fetchSeasons: Boolean) =
        SAnimeSeasonUpdate(if (fetchDetails) getAnimeDetails(anime) else anime, seasons)
    override suspend fun getRelatedAnimeList(anime: SAnime): List<AnimeRelation> = emptyList()
    override suspend fun getSeasonList(anime: SAnime): List<SAnime> = emptyList()
    override fun fetchAnimeDetails(anime: SAnime): Observable<SAnime> = throw UnsupportedOperationException()
    override fun fetchEpisodeList(anime: SAnime): Observable<List<SEpisode>> = throw UnsupportedOperationException()
    override fun fetchVideoList(episode: SEpisode): Observable<List<Video>> = throw UnsupportedOperationException()
    override suspend fun getVideoList(episode: SEpisode): List<Video> =
        getHosterList(episode).flatMap { it.videoList ?: getVideoList(it) }
    protected fun anime(url: String, title: String, thumb: String? = null, desc: String? = null): SAnime =
        SAnime.create().apply {
            this.url = url; this.title = title; thumbnail_url = thumb; description = desc
            status = SAnime.UNKNOWN; initialized = desc != null
        }
    protected fun episode(url: String, name: String, number: Float = -1f, date: Long = 0, summary: String? = null): SEpisode =
        SEpisode.create().apply {
            this.url = url; this.name = name; episode_number = number; date_upload = date; this.summary = summary
        }
}

abstract class BaseMangaSource(
    override val name: String,
    override val lang: String,
    val baseUrl: String,
) : CatalogueSource {
    override val id: Long = sourceId(name, lang)
    override val supportsLatest: Boolean = true
    override fun getFilterList(): FilterList = FilterList()
    override fun fetchPopularManga(page: Int): Observable<MangasPage> = throw UnsupportedOperationException()
    override fun fetchSearchManga(page: Int, query: String, filters: FilterList): Observable<MangasPage> = throw UnsupportedOperationException()
    override fun fetchLatestUpdates(page: Int): Observable<MangasPage> = throw UnsupportedOperationException()
    override fun fetchMangaDetails(manga: SManga): Observable<SManga> = throw UnsupportedOperationException()
    override fun fetchChapterList(manga: SManga): Observable<List<SChapter>> = throw UnsupportedOperationException()
    override fun fetchPageList(chapter: SChapter): Observable<List<Page>> = throw UnsupportedOperationException()
    protected fun manga(url: String, title: String, thumb: String? = null, desc: String? = null): SManga =
        SManga.create().apply {
            this.url = url; this.title = title; thumbnail_url = thumb; description = desc
            status = SManga.UNKNOWN; initialized = desc != null
        }
    protected fun chapter(url: String, name: String, number: Float = -1f, date: Long = 0): SChapter =
        SChapter.create().apply {
            this.url = url; this.name = name; chapter_number = number; date_upload = date
        }
}
