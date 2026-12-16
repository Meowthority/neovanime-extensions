package eu.kanade.tachiyomi.animesource
import eu.kanade.tachiyomi.animesource.model.*
import rx.Observable
interface AnimeSource {
 val id:Long; val name:String; val lang:String get()=""; val supportsLatest:Boolean
 fun getFilterList():AnimeFilterList=AnimeFilterList()
 suspend fun getPopularAnime(page:Int):AnimesPage
 suspend fun getLatestUpdates(page:Int):AnimesPage
 suspend fun getSearchAnime(page:Int,query:String,filters:AnimeFilterList):AnimesPage
 suspend fun getAnimeEpisodeUpdate(anime:SAnime,episodes:List<SEpisode>,fetchDetails:Boolean,fetchEpisodes:Boolean):SAnimeEpisodeUpdate
 suspend fun getAnimeSeasonUpdate(anime:SAnime,seasons:List<SAnime>,fetchDetails:Boolean,fetchSeasons:Boolean):SAnimeSeasonUpdate
 val supportsRelatedAnime:Boolean get()=false
 suspend fun getRelatedAnimeList(anime:SAnime):List<AnimeRelation>
 suspend fun getHosterList(episode:SEpisode):List<Hoster>
 suspend fun getVideoList(hoster:Hoster):List<Video>
 suspend fun getSeasonList(anime:SAnime):List<SAnime>
 suspend fun getVideoList(episode:SEpisode):List<Video>
 fun fetchAnimeDetails(anime:SAnime):Observable<SAnime>
 suspend fun getAnimeDetails(anime:SAnime):SAnime
 suspend fun getEpisodeList(anime:SAnime):List<SEpisode>
 fun fetchEpisodeList(anime:SAnime):Observable<List<SEpisode>>
 fun fetchVideoList(episode:SEpisode):Observable<List<Video>>
}
interface AnimeCatalogueSource:AnimeSource {
 override val lang:String
 fun fetchPopularAnime(page:Int):Observable<AnimesPage>
 fun fetchSearchAnime(page:Int,query:String,filters:AnimeFilterList):Observable<AnimesPage>
 fun fetchLatestUpdates(page:Int):Observable<AnimesPage>
}
interface AnimeSourceFactory { fun createSources():List<AnimeSource> }
