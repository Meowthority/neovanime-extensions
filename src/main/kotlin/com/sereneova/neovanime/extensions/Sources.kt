package com.sereneova.neovanime.extensions

import eu.kanade.tachiyomi.animesource.model.*
import eu.kanade.tachiyomi.source.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private fun encPath(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
private fun xmlUnescape(s: String): String = s.replace("&amp;", "&").replace("&quot;", "\"")
.replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
private fun tag(block: String, name: String): String =
Regex("<$name[^>]*>(.*?)</$name>", RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1)?.let(::xmlUnescape)?.trim()?: ""
private fun attr(block: String, name: String): String =
Regex("$name=\"([^\"]+)\"").find(block)?.groupValues?.get(1)?.let(::xmlUnescape)?: ""
private fun isoDate(s: String): Long = try {
SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC")}.parse(s)?.time?: 0
} catch (_: Exception) { 0}
private fun JSONObject.strOrArray(key: String): String {
val v = opt(key)?: return ""
return when (v) {
is JSONArray -> (0 until v.length()).joinToString(", ") { v.optString(it)}
else -> v.toString().takeIf { it!= "null"}?: ""
}
}

/** Official YouTube channels via public RSS. Playback stays on YouTube (metadata/deep-link). */
abstract class YouTubeOfficialSource(
name: String, lang: String, private val channelId: String, private val note: String,
): BaseAnimeSource(name, lang, "https://www.youtube.com/channel/$channelId") {
private data class Vid(val id: String, val title: String, val series: String, val thumb: String, val desc: String, val date: Long)
private fun seriesOf(title: String): String {
var t = title
t = t.replace(Regex("]*】"), " ").replace(Regex("\\[[^\\]]*\\]"), " ")
t = t.replace(Regex("(?i)\\s*[-–—|]\\s*(episode|ep\\.?|#)\\s*\\d+.*$"), "")
t = t.replace(Regex("(?i)\\s+(episode|ep\\.?|#)\\s*\\d+.*$"), "")
t = t.replace(Regex("(?i)\\s*[-–—|]\\s*(sub indo|subtitle indonesia|takarir indonesia|bahasa indonesia|dub jp|english sub).*$"), "")
t = t.replace(Regex("\\s+"), " ").trim(' ', '-', '–', '—', '|')
return t.ifBlank { title}
}
private fun videos(): List<Vid> {
val xml = Net.get("https://www.youtube.com/feeds/videos.xml?channel_id=$channelId")
return Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { m ->
val b = m.groupValues[1]
val title = tag(b, "title")
Vid(
id = tag(b, "yt:videoId"),
title = title,
series = seriesOf(title),
thumb = attr(b, "url").ifBlank { "https://i.ytimg.com/vi/${tag(b, "yt:videoId")}/hqdefault.jpg"},
desc = tag(b, "media:description"),
date = isoDate(tag(b, "published")),
)
}.filter { v ->
v.id.isNotBlank() &&!Regex("(?i)#shorts|highlight|trailer|teaser|\\bPV\\b|preview|marathon|live stream").containsMatchIn(v.title)
}.toList()
}
private fun catalog(query: String = ""): AnimesPage {
val groups = videos().groupBy { it.series.lowercase()}.values
.filter { query.isBlank() || it.first().series.contains(query, true) || it.any { v -> v.title.contains(query, true)}}
.sortedByDescending { g -> g.maxOf { it.date}}
return AnimesPage(groups.map { g ->
val first = g.maxBy { it.date}
anime("yt:$channelId:${first.series}", first.series, first.thumb,
"$note\n\nOfficial channel: $name. Latest in feed: ${first.title}. Playback opens on official YouTube; Neovanime does not extract YouTube streams.")
.apply { status = SAnime.ONGOING; genre = "Official YouTube, Licensed"}
}, false)
}
override suspend fun getPopularAnime(page: Int): AnimesPage = if (page == 1) catalog() else AnimesPage(emptyList(), false)
override suspend fun getLatestUpdates(page: Int): AnimesPage = getPopularAnime(page)
override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage =
if (page == 1) catalog(query) else AnimesPage(emptyList(), false)
override suspend fun getAnimeDetails(anime: SAnime): SAnime = anime.apply { initialized = true}
private fun episodesFor(anime: SAnime): List<SEpisode> {
val series = anime.url.substringAfterLast(":")
return videos().filter { it.series.equals(series, true)}.sortedBy { it.date}.mapIndexed { i, v ->
episode("https://www.youtube.com/watch?v=${v.id}", v.title, (i + 1).toFloat(), v.date,
"Watch on official YouTube: https://www.youtube.com/watch?v=${v.id}\n${v.desc.take(500)}")
.apply { preview_url = v.thumb}
}
}
override suspend fun getEpisodeList(anime: SAnime): List<SEpisode> = episodesFor(anime)
override suspend fun getAnimeEpisodeUpdate(anime: SAnime, episodes: List<SEpisode>, fetchDetails: Boolean, fetchEpisodes: Boolean): SAnimeEpisodeUpdate =
SAnimeEpisodeUpdate(if (fetchDetails) getAnimeDetails(anime) else anime, if (fetchEpisodes) episodesFor(anime) else episodes)
override suspend fun getHosterList(episode: SEpisode): List<Hoster> = listOf(
Hoster(hosterUrl = episode.url, hosterName = "Official YouTube — open externally (link in episode summary)", videoList = emptyList())
)
override suspend fun getVideoList(hoster: Hoster): List<Video> = emptyList()
}

class MuseIndonesia: YouTubeOfficialSource("Muse Indonesia", "id", "UCxxnxya_32jcKj4yN1_kD7A", "Anime berlisensi resmi dengan takarir Indonesia dari Muse Communication.")
class MuseIdDub: YouTubeOfficialSource("Muse ID Dub TV", "id", "UCp7MA1u3CgxnfRC8b20oiXw", "Anime berlisensi resmi sulih suara Bahasa Indonesia dari Muse.")
class MuseIdCollection: YouTubeOfficialSource("Muse ID Best Anime Collection", "id", "UCjcAfwNEjkXA352e2uMt5Jg", "Koleksi anime berlisensi resmi Bahasa Indonesia dari Muse.")
class MuseIdWonderland: YouTubeOfficialSource("Muse ID Wonderland", "id", "UCj2wJYXvCOmdZ0UW_OO5GWw", "Anime keluarga berlisensi resmi Bahasa Indonesia dari Muse.")
class AniOneIndonesia: YouTubeOfficialSource("Ani-One Indonesia", "id", "UCUn0hEbVJc273anl_0ozDMQ", "Anime berlisensi resmi subtitle Indonesia dari Medialink / Ani-One.")
class MuseAsia: YouTubeOfficialSource("Muse Asia", "en", "UCGbshtvS9t-8CW11W7TooQg", "Officially licensed anime from Muse Communication for Asia; subtitle availability varies by title.")
class AniOneAsia: YouTubeOfficialSource("Ani-One Asia", "en", "UC0wNSTMWIL3qaorLx0jie6A", "Officially licensed anime from Medialink / Ani-One Asia; subtitle availability varies by title and territory.")

/** Internet Archive public-domain animation with direct MP4 playback. */
abstract class ArchiveAnimeSource(name: String, private val baseQuery: String):
BaseAnimeSource(name, "en", "https://archive.org") {
private fun search(page: Int, query: String, sort: String): AnimesPage {
val q = if (query.isBlank()) baseQuery else "($baseQuery) AND title:(${query.replace(Regex("[^A-Za-z0-9]"), " ")})"
val fields = listOf("identifier", "title", "description", "year", "creator", "licenseurl", "downloads")
.joinToString("") { "&fl[]=$it"}
val url = "https://archive.org/advancedsearch.php?q=${Net.enc(q)}$fields&rows=30&page=$page&sort[]=${Net.enc(sort)}&output=json"
val res = Net.json(url).getJSONObject("response")
val docs = res.getJSONArray("docs").objects()
val items = docs.map { d ->
anime(d.str("identifier"), d.str("title").ifBlank { d.str("identifier")},
"https://archive.org/services/img/${d.str("identifier")}",
(d.str("description").cleanHtml() + "\n\nPublic-domain/CC0 marked on Internet Archive. License: " + d.str("licenseurl")).trim())
.apply { author = d.strOrArray("creator"); status = SAnime.COMPLETED; genre = "Public Domain, Animation"}
}
return AnimesPage(items, page * 30 < res.optInt("numFound", 0))
}
override suspend fun getPopularAnime(page: Int) = search(page, "", "downloads desc")
override suspend fun getLatestUpdates(page: Int) = search(page, "", "publicdate desc")
override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList) = search(page, query, "downloads desc")
private fun meta(id: String): JSONObject = Net.json("https://archive.org/metadata/${encPath(id)}")
override suspend fun getAnimeDetails(anime: SAnime): SAnime {
val m = meta(anime.url).optJSONObject("metadata")?: JSONObject()
val license = m.str("licenseurl")
require(license.contains("publicdomain", true)) { "Item is not marked public domain/CC0; refusing to list it."}
return anime.apply {
title = m.str("title").ifBlank { title}
description = (m.str("description").cleanHtml() + "\n\nInternet Archive: https://archive.org/details/${anime.url}\nLicense: $license").trim()
author = m.strOrArray("creator"); status = SAnime.COMPLETED; initialized = true
}
}
private fun episodesFor(anime: SAnime): List<SEpisode> {
val root = meta(anime.url)
val license = root.optJSONObject("metadata")?.str("licenseurl")?: ""
require(license.contains("publicdomain", true)) { "Item is not marked public domain/CC0; refusing playback."}
val files = root.optJSONArray("files")?.objects()?: emptyList()
val mp4 = files.filter { it.str("name").lowercase().endsWith(".mp4")}
.sortedBy { it.str("name").lowercase()}
return mp4.mapIndexed { i, f ->
episode("https://archive.org/download/${encPath(anime.url)}/${encPath(f.str("name"))}",
f.str("name").removeSuffix(".mp4").replace('_', ' '), (i + 1).toFloat(), 0,
"Direct public-domain MP4 from Internet Archive.")
}
}
override suspend fun getEpisodeList(anime: SAnime) = episodesFor(anime)
override suspend fun getAnimeEpisodeUpdate(anime: SAnime, episodes: List<SEpisode>, fetchDetails: Boolean, fetchEpisodes: Boolean): SAnimeEpisodeUpdate =
SAnimeEpisodeUpdate(if (fetchDetails) getAnimeDetails(anime) else anime, if (fetchEpisodes) episodesFor(anime) else episodes)
override suspend fun getHosterList(episode: SEpisode): List<Hoster> = listOf(
Hoster(hosterUrl = episode.url, hosterName = "Internet Archive",
videoList = listOf(Video(videoUrl = episode.url, videoTitle = "MP4 • Public Domain", preferred = true)))
)
override suspend fun getVideoList(hoster: Hoster): List<Video> = hoster.videoList?: emptyList()
}
class ArchiveClassicCartoons: ArchiveAnimeSource("Internet Archive Classic Cartoons",
"collection:classic_cartoons AND mediatype:movies AND licenseurl:*publicdomain*")
class ArchivePdAnimation: ArchiveAnimeSource("Internet Archive Public Domain Animation",
"mediatype:movies AND licenseurl:*publicdomain* AND (subject:animation OR subject:cartoon) AND year:[1900 TO 1969]")

/** Wikimedia Commons CC/PD animated films. */
class WikimediaAnimation: BaseAnimeSource("Wikimedia Commons Animation", "en", "https://commons.wikimedia.org") {
private fun fetch(page: Int, query: String): AnimesPage {
val search = (if (query.isBlank()) "animated film" else query) + " filetype:video"
val url = "https://commons.wikimedia.org/w/api.php?action=query&format=json&generator=search" +
"&gsrsearch=${Net.enc(search)}&gsrnamespace=6&gsrlimit=30&gsroffset=${(page - 1) * 30}" +
"&prop=imageinfo&iiprop=url|mime|size|extmetadata&iiurlwidth=480"
val pages = Net.json(url).optJSONObject("query")?.optJSONObject("pages")?: JSONObject()
val items = mutableListOf<SAnime>()
val keys = pages.keys()
while (keys.hasNext()) {
val p = pages.optJSONObject(keys.next())?: continue
val info = p.optJSONArray("imageinfo")?.optJSONObject(0)?: continue
val mime = info.str("mime")
if (!mime.startsWith("video/")) continue
val ext = info.optJSONObject("extmetadata")?: JSONObject()
val license = ext.optJSONObject("LicenseShortName")?.str("value")?: ""
if (!(license.contains("CC", true) || license.contains("Public domain", true) || license.contains("PD", true))) continue
val title = p.str("title").removePrefix("File:").substringBeforeLast(".").replace('_', ' ')
items += anime(info.str("url"), title, info.str("thumburl").ifBlank { null},
"Wikimedia Commons free-licensed animation. License: $license. Source: ${info.str("descriptionurl")}")
.apply { status = SAnime.COMPLETED; genre = "Creative Commons, Animation"}
}
return AnimesPage(items, items.size >= 20)
}
override suspend fun getPopularAnime(page: Int) = fetch(page, "")
override suspend fun getLatestUpdates(page: Int) = fetch(page, "")
override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList) = fetch(page, query)
override suspend fun getAnimeDetails(anime: SAnime) = anime.apply { initialized = true}
private fun eps(anime: SAnime) = listOf(episode(anime.url, anime.title, 1f, 0, "Direct free-licensed video from Wikimedia Commons."))
override suspend fun getEpisodeList(anime: SAnime) = eps(anime)
override suspend fun getAnimeEpisodeUpdate(anime: SAnime, episodes: List<SEpisode>, fetchDetails: Boolean, fetchEpisodes: Boolean) =
SAnimeEpisodeUpdate(anime, if (fetchEpisodes) eps(anime) else episodes)
override suspend fun getHosterList(episode: SEpisode) = listOf(
Hoster(hosterUrl = episode.url, hosterName = "Wikimedia Commons",
videoList = listOf(Video(videoUrl = episode.url, videoTitle = "Direct • CC/PD", preferred = true))))
override suspend fun getVideoList(hoster: Hoster) = hoster.videoList?: emptyList()
}

/** Internet Archive public-domain comics/books with in-app page images. */
abstract class ArchiveMangaSource(name: String, private val baseQuery: String):
BaseMangaSource(name, "en", "https://archive.org") {
private fun search(page: Int, query: String, sort: String): MangasPage {
val q = if (query.isBlank()) baseQuery else "($baseQuery) AND title:(${query.replace(Regex("[^A-Za-z0-9]"), " ")})"
val fields = listOf("identifier", "title", "description", "year", "creator", "licenseurl", "downloads")
.joinToString("") { "&fl[]=$it"}
val url = "https://archive.org/advancedsearch.php?q=${Net.enc(q)}$fields&rows=30&page=$page&sort[]=${Net.enc(sort)}&output=json"
val res = Net.json(url).getJSONObject("response")
val items = res.getJSONArray("docs").objects().map { d ->
manga(d.str("identifier"), d.str("title").ifBlank { d.str("identifier")},
"https://archive.org/services/img/${d.str("identifier")}",
(d.str("description").cleanHtml() + "\n\nPublic-domain/CC0 marked on Internet Archive. License: " + d.str("licenseurl")).trim())
.apply { author = d.strOrArray("creator"); status = SManga.COMPLETED; genre = "Public Domain, Comics"}
}
return MangasPage(items, page * 30 < res.optInt("numFound", 0))
}
override suspend fun getPopularManga(page: Int) = search(page, "", "downloads desc")
override suspend fun getLatestUpdates(page: Int) = search(page, "", "publicdate desc")
override suspend fun getSearchManga(page: Int, query: String, filters: FilterList) = search(page, query, "downloads desc")
private fun meta(id: String) = Net.json("https://archive.org/metadata/${encPath(id)}")
override suspend fun getMangaDetails(manga: SManga): SManga {
val m = meta(manga.url).optJSONObject("metadata")?: JSONObject()
val license = m.str("licenseurl")
require(license.contains("publicdomain", true)) { "Item is not marked public domain/CC0; refusing to list it."}
return manga.apply {
title = m.str("title").ifBlank { title}
description = (m.str("description").cleanHtml() + "\n\nInternet Archive: https://archive.org/details/${manga.url}\nLicense: $license").trim()
author = m.strOrArray("creator"); status = SManga.COMPLETED; initialized = true
}
}
override suspend fun getChapterList(manga: SManga): List<SChapter> =
listOf(chapter(manga.url, "Read complete item", 1f))
override suspend fun getPageList(chapter: SChapter): List<Page> {
val id = chapter.url
val root = meta(id)
val license = root.optJSONObject("metadata")?.str("licenseurl")?: ""
require(license.contains("publicdomain", true)) { "Item is not marked public domain/CC0; refusing pages."}
val files = root.optJSONArray("files")?.objects()?: emptyList()
var count = 0
val pageNumbers = files.firstOrNull { it.str("name").endsWith("_page_numbers.json")}?.str("name")
if (pageNumbers!= null) {
try {
val pj = Net.json("https://archive.org/download/${encPath(id)}/${encPath(pageNumbers)}")
count = pj.optJSONArray("pages")?.length()?: 0
} catch (_: Exception) {}
}
if (count <= 0) count = root.optJSONObject("metadata")?.optInt("imagecount", 0)?: 0
if (count <= 0) count = 200
count = count.coerceAtMost(600)
return (0 until count).map { i ->
Page(i, "https://archive.org/details/$id/page/n$i",
"https://archive.org/download/${encPath(id)}/page/n${i}_w1200.jpg")
}
}
}
class ArchivePdComics: ArchiveMangaSource("Internet Archive Public Domain Comics",
"collection:comics AND mediatype:texts AND licenseurl:*publicdomain* AND year:[1900 TO 1959]")
class ArchiveGoldenAgeComics: ArchiveMangaSource("Internet Archive Golden Age Comics",
"collection:comics AND mediatype:texts AND licenseurl:*publicdomain* AND year:[1930 TO 1955]")
class ArchiveClassicIllustrated: ArchiveMangaSource("Internet Archive Classic Illustrated Books",
"mediatype:texts AND licenseurl:*publicdomain* AND year:[1800 TO 1929] AND (subject:illustrated OR subject:\"picture books\" OR subject:juvenile)")

/** Wikimedia Commons CC/PD comic strips/images. */
class WikimediaComics: BaseMangaSource("Wikimedia Commons Comics", "en", "https://commons.wikimedia.org") {
private fun fetch(page: Int, query: String): MangasPage {
val search = (if (query.isBlank()) "comic strip" else query) + " filetype:bitmap"
val url = "https://commons.wikimedia.org/w/api.php?action=query&format=json&generator=search" +
"&gsrsearch=${Net.enc(search)}&gsrnamespace=6&gsrlimit=30&gsroffset=${(page - 1) * 30}" +
"&prop=imageinfo&iiprop=url|mime|size|extmetadata&iiurlwidth=480"
val pages = Net.json(url).optJSONObject("query")?.optJSONObject("pages")?: JSONObject()
val items = mutableListOf<SManga>()
val keys = pages.keys()
while (keys.hasNext()) {
val p = pages.optJSONObject(keys.next())?: continue
val info = p.optJSONArray("imageinfo")?.optJSONObject(0)?: continue
if (!info.str("mime").startsWith("image/")) continue
val ext = info.optJSONObject("extmetadata")?: JSONObject()
val license = ext.optJSONObject("LicenseShortName")?.str("value")?: ""
if (!(license.contains("CC", true) || license.contains("Public domain", true) || license.contains("PD", true))) continue
val title = p.str("title").removePrefix("File:").substringBeforeLast(".").replace('_', ' ')
items += manga(info.str("url"), title, info.str("thumburl").ifBlank { info.str("url")},
"Wikimedia Commons free-licensed comic/image. License: $license. Source: ${info.str("descriptionurl")}")
.apply { status = SManga.COMPLETED; genre = "Creative Commons, Comics"}
}
return MangasPage(items, items.size >= 20)
}
override suspend fun getPopularManga(page: Int) = fetch(page, "")
override suspend fun getLatestUpdates(page: Int) = fetch(page, "")
override suspend fun getSearchManga(page: Int, query: String, filters: FilterList) = fetch(page, query)
override suspend fun getMangaDetails(manga: SManga) = manga.apply { initialized = true}
override suspend fun getChapterList(manga: SManga) = listOf(chapter(manga.url, "Read image", 1f))
override suspend fun getPageList(chapter: SChapter) = listOf(Page(0, chapter.url, chapter.url))
}

/** Licensed platforms: metadata/deep-link only. No page extraction, no paywall/DRM bypass. */
abstract class OfficialLinkMangaSource(
name: String, lang: String, baseUrl: String,
private val entries: List<Triple<String, String, String>>,
): BaseMangaSource(name, lang, baseUrl) {
private fun page(query: String = ""): MangasPage = MangasPage(
entries.filter { query.isBlank() || it.first.contains(query, true) || it.third.contains(query, true)}
.map { (title, url, desc) ->
manga(url, title, null, "$desc\n\nMetadata/deep-link only: reading opens on the official platform. Neovanime does not extract pages or bypass account/paywall rules.")
.apply { status = SManga.LICENSED; genre = "Official Platform"}
}, false)
override suspend fun getPopularManga(page: Int) = if (page == 1) page() else MangasPage(emptyList(), false)
override suspend fun getLatestUpdates(page: Int) = getPopularManga(page)
override suspend fun getSearchManga(page: Int, query: String, filters: FilterList) =
if (page == 1) page(query) else MangasPage(emptyList(), false)
override suspend fun getMangaDetails(manga: SManga) = manga.apply { initialized = true}
override suspend fun getChapterList(manga: SManga) =
listOf(chapter(manga.url, "Open on official platform", 1f))
override suspend fun getPageList(chapter: SChapter): List<Page> =
throw IllegalStateException("Metadata/deep-link only. Open the official platform: ${chapter.url}")
}
class MangaPlusId: OfficialLinkMangaSource("MANGA Plus Indonesia (Official Link)", "id", "https://mangaplus.shueisha.co.jp", listOf(
Triple("MANGA Plus — Completed / catalogue", "https://mangaplus.shueisha.co.jp/manga_list/completed", "Katalog resmi Shueisha. Judul berbahasa Indonesia tersedia untuk seri tertentu; ketersediaan mengikuti wilayah dan lisensi."),
Triple("MANGA Plus — Ranking", "https://mangaplus.shueisha.co.jp/ranking/completed", "Peringkat resmi MANGA Plus by SHUEISHA."),
Triple("MANGA Plus — Search", "https://mangaplus.shueisha.co.jp/search_result?keyword", "Pencarian resmi MANGA Plus. Bab gratis dan aturan baca mengikuti platform resmi."),
))
class MangaPlusEn: OfficialLinkMangaSource("MANGA Plus English (Official Link)", "en", "https://mangaplus.shueisha.co.jp", listOf(
Triple("MANGA Plus — Completed / catalogue", "https://mangaplus.shueisha.co.jp/manga_list/completed", "Official Shueisha catalogue. Free first/latest chapters follow official platform rules."),
Triple("MANGA Plus — Ranking", "https://mangaplus.shueisha.co.jp/ranking/completed", "Official MANGA Plus ranking."),
Triple("MANGA Plus — Search", "https://mangaplus.shueisha.co.jp/search_result?keyword", "Official MANGA Plus search."),
))
class WebtoonId: OfficialLinkMangaSource("WEBTOON Indonesia (Official Link)", "id", "https://www.webtoons.com/id", listOf(
Triple("WEBTOON Indonesia — Originals", "https://www.webtoons.com/id/originals", "Komik resmi WEBTOON Indonesia. Episode gratis/berbayar mengikuti aturan platform."),
Triple("WEBTOON Indonesia — Tamat", "https://www.webtoons.com/id/originals/complete", "Serial tamat resmi WEBTOON Indonesia."),
Triple("WEBTOON Indonesia — Canvas", "https://www.webtoons.com/id/canvas/list?genreTab=ALL&sortOrder=LIKEIT&page=1", "Canvas resmi WEBTOON Indonesia dari kreator."),
))
class WebtoonEn: OfficialLinkMangaSource("WEBTOON English (Official Link)", "en", "https://www.webtoons.com/en", listOf(
Triple("WEBTOON English — Collections", "https://www.webtoons.com/en/collection/live-laugh-binge/1190", "Official WEBTOON English collection. Free/paid episode rules follow the platform."),
Triple("WEBTOON English — Suspenseful Scrolls", "https://www.webtoons.com/en/collection/suspenseful-scrolls/1193", "Official WEBTOON English collection."),
))
class TapasEn: OfficialLinkMangaSource("Tapas English (Official Link)", "en", "https://tapas.io", listOf(
Triple("Tapas — Official site", "https://tapas.io", "Official Tapas comics/novels platform. Wait-until-free and Ink rules follow Tapas; Neovanime does not unlock episodes."),
))
