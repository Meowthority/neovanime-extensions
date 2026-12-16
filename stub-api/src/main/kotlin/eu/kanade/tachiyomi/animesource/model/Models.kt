package eu.kanade.tachiyomi.animesource.model
import kotlinx.serialization.json.JsonObject
import okhttp3.Headers
import java.io.Serializable
enum class AnimeUpdateStrategy { ALWAYS_UPDATE, ONLY_FETCH_ONCE }
enum class FetchType { Seasons, Episodes }
interface SAnime : Serializable {
 var url:String; var title:String; var thumbnail_url:String?; var background_url:String?; var artist:String?; var author:String?; var status:Int; var description:String?; var genre:String?; var update_strategy:AnimeUpdateStrategy; var fetch_type:FetchType; var season_number:Double; var initialized:Boolean; var memo:JsonObject
 fun getGenres():List<String>?
 companion object { const val UNKNOWN=0; const val ONGOING=1; const val COMPLETED=2; const val LICENSED=3; const val PUBLISHING_FINISHED=4; const val CANCELLED=5; const val ON_HIATUS=6; const val UPCOMING=7; fun create():SAnime=throw UnsupportedOperationException() }
}
interface SEpisode : Serializable {
 var url:String; var name:String; var episode_number:Float; var fillermark:Boolean; var scanlator:String?; var date_upload:Long; var summary:String?; var preview_url:String?; var memo:JsonObject
 fun copyFrom(other:SEpisode)
 companion object { fun create():SEpisode=throw UnsupportedOperationException() }
}
class AnimesPage(val animes:List<SAnime>, val hasNextPage:Boolean)
class AnimeRelation(val name:String, val animes:List<SAnime>)
class SAnimeEpisodeUpdate(val anime:SAnime, val episodes:List<SEpisode>)
class SAnimeSeasonUpdate(val anime:SAnime, val seasons:List<SAnime>)
sealed class AnimeFilter<T>(val name:String, var state:T) {
 open class Header(name:String):AnimeFilter<Any>(name,0)
 open class Separator(name:String=""):AnimeFilter<Any>(name,0)
 abstract class Select<V>(name:String,val values:Array<V>,state:Int=0):AnimeFilter<Int>(name,state)
 abstract class Text(name:String,state:String=""):AnimeFilter<String>(name,state)
 abstract class CheckBox(name:String,state:Boolean=false):AnimeFilter<Boolean>(name,state)
 abstract class TriState(name:String,state:Int=0):AnimeFilter<Int>(name,state)
 abstract class Group<V>(name:String,state:List<V>):AnimeFilter<List<V>>(name,state)
 abstract class Sort(name:String,val values:Array<String>,state:Selection?=null):AnimeFilter<Sort.Selection?>(name,state){data class Selection(val index:Int,val ascending:Boolean)}
}
data class AnimeFilterList(val list:List<AnimeFilter<*>>):List<AnimeFilter<*>> by list { constructor(vararg fs:AnimeFilter<*>):this(fs.asList()) }
data class Track(val url:String,val lang:String)
enum class ChapterType { Opening, Ending, Recap, MixedOp, Other }
data class TimeStamp(val start:Double,val end:Double,val name:String,val type:ChapterType=ChapterType.Other)
data class Video(var videoUrl:String="",val videoTitle:String="",val resolution:Int?=null,val bitrate:Int?=null,val headers:Headers?=null,val preferred:Boolean=false,val subtitleTracks:List<Track> =emptyList(),val audioTracks:List<Track> =emptyList(),val timestamps:List<TimeStamp> =emptyList(),val mpvArgs:List<Pair<String,String>> =emptyList(),val ffmpegStreamArgs:List<Pair<String,String>> =emptyList(),val ffmpegVideoArgs:List<Pair<String,String>> =emptyList(),val internalData:String="",val initialized:Boolean=false,val memo:JsonObject=JsonObject())
open class Hoster(val hosterUrl:String="",val hosterName:String="",val videoList:List<Video>?=null,val internalData:String="",val lazy:Boolean=false,val memo:JsonObject=JsonObject())
