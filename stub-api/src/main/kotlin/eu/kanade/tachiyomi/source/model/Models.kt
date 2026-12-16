package eu.kanade.tachiyomi.source.model
import java.io.Serializable
enum class UpdateStrategy { ALWAYS_UPDATE, ONLY_FETCH_ONCE }
interface SManga:Serializable {
 var url:String; var title:String; var artist:String?; var author:String?; var description:String?; var genre:String?; var status:Int; var thumbnail_url:String?; var update_strategy:UpdateStrategy; var initialized:Boolean
 fun getGenres():List<String>?
 companion object { const val UNKNOWN=0; const val ONGOING=1; const val COMPLETED=2; const val LICENSED=3; const val PUBLISHING_FINISHED=4; const val CANCELLED=5; const val ON_HIATUS=6; fun create():SManga=throw UnsupportedOperationException() }
}
interface SChapter:Serializable {
 var url:String; var name:String; var date_upload:Long; var chapter_number:Float; var scanlator:String?
 fun copyFrom(other:SChapter)
 companion object { fun create():SChapter=throw UnsupportedOperationException() }
}
open class Page(val index:Int,val url:String="",var imageUrl:String?=null,var uri:android.net.Uri?=null)
data class MangasPage(val mangas:List<SManga>,val hasNextPage:Boolean)
sealed class Filter<T>(val name:String,var state:T){
 open class Header(name:String):Filter<Any>(name,0)
 open class Separator(name:String=""):Filter<Any>(name,0)
 abstract class Select<V>(name:String,val values:Array<V>,state:Int=0):Filter<Int>(name,state)
 abstract class Text(name:String,state:String=""):Filter<String>(name,state)
 abstract class CheckBox(name:String,state:Boolean=false):Filter<Boolean>(name,state)
 abstract class TriState(name:String,state:Int=0):Filter<Int>(name,state)
 abstract class Group<V>(name:String,state:List<V>):Filter<List<V>>(name,state)
 abstract class Sort(name:String,val values:Array<String>,state:Selection?=null):Filter<Sort.Selection?>(name,state){data class Selection(val index:Int,val ascending:Boolean)}
}
data class FilterList(val list:List<Filter<*>>):List<Filter<*>> by list { constructor(vararg fs:Filter<*>):this(fs.asList()) }
