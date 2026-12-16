package eu.kanade.tachiyomi.source
import eu.kanade.tachiyomi.source.model.*
import rx.Observable
interface MangaSource {
 val id:Long; val name:String; val lang:String get()=""
 suspend fun getMangaDetails(manga:SManga):SManga
 suspend fun getChapterList(manga:SManga):List<SChapter>
 suspend fun getPageList(chapter:SChapter):List<Page>
 fun fetchMangaDetails(manga:SManga):Observable<SManga>
 fun fetchChapterList(manga:SManga):Observable<List<SChapter>>
 fun fetchPageList(chapter:SChapter):Observable<List<Page>>
}
interface CatalogueSource:MangaSource {
 override val lang:String; val supportsLatest:Boolean
 suspend fun getPopularManga(page:Int):MangasPage
 suspend fun getSearchManga(page:Int,query:String,filters:FilterList):MangasPage
 suspend fun getLatestUpdates(page:Int):MangasPage
 fun getFilterList():FilterList
 fun fetchPopularManga(page:Int):Observable<MangasPage>
 fun fetchSearchManga(page:Int,query:String,filters:FilterList):Observable<MangasPage>
 fun fetchLatestUpdates(page:Int):Observable<MangasPage>
}
interface SourceFactory { fun createSources():List<MangaSource> }
