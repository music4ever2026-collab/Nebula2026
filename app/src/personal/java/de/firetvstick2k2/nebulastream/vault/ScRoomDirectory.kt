package de.firetvstick2k2.nebulastream.vault
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
private val ScBlue=Color(0xFFFF8A65)
private val ScPanel=Color(0xFF101A27)
private data class ScRoom(val id:String,val username:String,val status:String,val viewers:Int,val imageUrl:String,val previewUrl:String)
private data class ScLiveTag(val id:String,val count:Int)
private data class ScTagGroup(val id:String,val tags:List<ScLiveTag>)
private object ScApi {
 private const val MODELS="https://stripchat.com/api/front/models"
 private const val TAGS="https://stripchat.com/api/front/models/liveTags"
 private fun json(url:String):JSONObject {
  val c=URL(url).openConnection() as HttpURLConnection
  try {
   c.connectTimeout=12000;c.readTimeout=18000;c.instanceFollowRedirects=true
   c.setRequestProperty("User-Agent","Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")
   c.setRequestProperty("Accept","application/json, text/plain, */*");c.setRequestProperty("Referer","https://stripchat.com/")
   val code=c.responseCode;val stream=if(code in 200..299)c.inputStream else c.errorStream
   val body=stream?.bufferedReader(Charsets.UTF_8)?.use{it.readText()}.orEmpty()
   check(code in 200..299){if(code==403)"Stripchat hat die öffentliche API-Anfrage abgelehnt (HTTP 403)." else "Stripchat antwortet mit HTTP $code."}
   return JSONObject(body)
  } finally {c.disconnect()}
 }
 suspend fun groups(category:String):List<ScTagGroup> = withContext(Dispatchers.IO) {
  val root=json("$TAGS?primaryTag=${URLEncoder.encode(category,"UTF-8")}")
  val details=root.optJSONObject("liveTagDetails")?:JSONObject()
  val arr=root.optJSONArray("liveTagGroups")?:return@withContext emptyList()
  buildList {
   for(i in 0 until arr.length()) {
    val g=arr.optJSONObject(i)?:continue;val id=g.optString("alias");val a=g.optJSONArray("tags")?:continue
    val tags=buildList {
     for(j in 0 until a.length()) {val tag=a.optString(j);val count=details.optJSONObject(tag)?.optInt("modelsLive",0)?:0;if(tag.isNotBlank()&&count>0)add(ScLiveTag(tag,count))}
    }.sortedByDescending{it.count}
    if(id.isNotBlank()&&tags.isNotEmpty())add(ScTagGroup(id,tags))
   }
  }
 }
 suspend fun rooms(category:String,tag:String?=null):List<ScRoom> = withContext(Dispatchers.IO) {
  val filter=tag?.let{"&filterGroupTags=%5B%5B%22${URLEncoder.encode(it,"UTF-8")}%22%5D%5D"}.orEmpty()
  val root=json("$MODELS?limit=50&offset=0&primaryTag=${URLEncoder.encode(category,"UTF-8")}$filter")
  val arr=root.optJSONArray("models")?:return@withContext emptyList()
  buildList {
   for(i in 0 until arr.length()) {
    val item=arr.optJSONObject(i)?:continue;val name=item.optString("username").trim();if(name.isBlank())continue
    val id=item.optString("id");val image=item.optString("previewUrlThumbSmall").ifBlank{item.optString("avatarUrl")};val ts=item.optLong("snapshotTimestamp",0L)
    add(ScRoom(id,name,item.optString("status","unknown"),item.optInt("viewers",item.optInt("numUsers",item.optInt("usersCount",0))),if(id.isNotBlank()&&ts>0)"https://img.doppiocdn.net/thumbs/$ts/${id}_webp" else image,image))
   }
  }
 }
}
private fun scGroupName(id:String)=when(id) {
 "age"->"Alter";"allTags"->"Beliebt";"hairLength"->"Haarlänge";"bodyType"->"Figur";"categories"->"Kategorien";"ethnicity"->"Ethnizität";"device"->"Gerät";"hairColor"->"Haarfarbe";"interestedIn"->"Interessiert an";"main"->"Haupt";"orientation"->"Orientierung";"personalized"->"Für dich";"privatePrice"->"Privat-Shows";"sex"->"Geschlecht";"specials"->"Specials";else->id.replace(Regex("([a-z])([A-Z])"),"$1 $2").replaceFirstChar{it.uppercase()}
}
private fun scTagName(id:String)=id.replace(Regex("([a-z])([A-Z])"),"$1 $2").replaceFirstChar{it.uppercase()}
@Composable
internal fun ScRoomDirectoryDialog(context:Context,onDismiss:()->Unit) {
 var rooms by remember{mutableStateOf<List<ScRoom>>(emptyList())};var groups by remember{mutableStateOf<List<ScTagGroup>>(emptyList())}
 var category by remember{mutableStateOf("girls")};var showTags by remember{mutableStateOf(false)};var group by remember{mutableStateOf<String?>(null)};var tag by remember{mutableStateOf<ScLiveTag?>(null)}
 var loading by remember{mutableStateOf(false)};var error by remember{mutableStateOf<String?>(null)};val scope=rememberCoroutineScope()
 // Keep independent in-memory positions while loading or switching views in this dialog.
 val categoryListState=remember{LazyListState()}
 val groupListState=remember(category){LazyListState()}
 val tagListState=remember(category,group){LazyListState()}
 val roomListState=remember(category,tag?.id){LazyListState()}
 suspend fun loadRooms(c:String=category,t:String?=tag?.id){loading=true;error=null;try{rooms=ScApi.rooms(c,t);if(rooms.isEmpty())error="Für diese Auswahl sind aktuell keine öffentlichen Räume gelistet."}catch(e:Exception){error=e.message?:"Die SC-Raumliste konnte nicht geladen werden."}finally{loading=false}}
 suspend fun loadTags(c:String=category){loading=true;error=null;try{groups=ScApi.groups(c);group=null;tag=null;if(groups.isEmpty())error="Aktuell konnten keine Live-Tags geladen werden."}catch(e:Exception){error=e.message?:"Die Live-Tags konnten nicht geladen werden."}finally{loading=false}}
 LaunchedEffect(category){showTags=false;group=null;tag=null;loadRooms(category,null)}
 BackHandler(enabled=true){when{tag!=null->{tag=null;scope.launch{loadTags()}};group!=null->group=null;showTags->{showTags=false;scope.launch{loadRooms(category,null)}};else->onDismiss()}}
 Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)){
  Surface(Modifier.fillMaxWidth().fillMaxHeight(.92f).padding(horizontal=12.dp),color=Color(0xFF05080D),shape=RoundedCornerShape(20.dp)){
   Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
    Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("Rocky Media Center · SC",color=ScBlue,fontSize=12.sp,fontWeight=FontWeight.Black,letterSpacing=2.sp);Text("LIVE-RÄUME",color=Color.White,fontSize=22.sp,fontWeight=FontWeight.ExtraBold)};TextButton(onClick=onDismiss){Text("Schließen",color=ScBlue)}}
    LazyRow(state=categoryListState,horizontalArrangement=Arrangement.spacedBy(7.dp)){items(listOf("girls" to "Frauen","couples" to "Paare","men" to "Männer","trans" to "Trans")){(key,label)->FilterChip(selected=category==key,onClick={category=key},label={Text(label)},colors=FilterChipDefaults.filterChipColors(selectedContainerColor=ScBlue.copy(alpha=.22f),selectedLabelColor=ScBlue))}}
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
     FilterChip(selected=!showTags,onClick={showTags=false;group=null;tag=null;scope.launch{loadRooms(category,null)}},label={Text("Alle Räume")})
     FilterChip(selected=showTags,onClick={showTags=true;scope.launch{loadTags()}},label={Text("Live-Tags")},colors=FilterChipDefaults.filterChipColors(selectedContainerColor=ScBlue.copy(alpha=.22f),selectedLabelColor=ScBlue))
     Spacer(Modifier.weight(1f));TextButton(enabled=!loading,onClick={scope.launch{if(showTags)loadTags()else loadRooms()}}){Text("Aktualisieren",color=ScBlue)}
    }
    if(showTags&&group!=null&&tag==null)TextButton(onClick={group=null}){Text("‹ Alle Gruppen",color=ScBlue)}
    if(showTags&&tag!=null)Row(verticalAlignment=Alignment.CenterVertically){TextButton(onClick={tag=null;scope.launch{loadTags()}}){Text("‹ Live-Tags",color=ScBlue)};Text(scTagName(tag!!.id),color=Color.White,fontWeight=FontWeight.Bold)}
    when {
     loading->Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){CircularProgressIndicator(color=ScBlue)}
     error!=null->Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)){Text(error!!,color=Color(0xFFB8C3CF));Button(onClick={scope.launch{if(showTags)loadTags()else loadRooms()}}){Text("Erneut versuchen")};OutlinedButton(onClick={runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://stripchat.com/")))}}){Text("Offizielle SC-Website öffnen")}}}
     showTags&&group==null&&tag==null->LazyColumn(Modifier.weight(1f),state=groupListState,verticalArrangement=Arrangement.spacedBy(8.dp)){items(groups,key={it.id}){g->Surface(color=ScPanel,shape=RoundedCornerShape(13.dp),modifier=Modifier.fillMaxWidth().clickable{group=g.id}){Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){Row(verticalAlignment=Alignment.CenterVertically){Text(scGroupName(g.id),color=Color.White,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Text("${g.tags.size} Tags",color=ScBlue,fontSize=12.sp)};Text(g.tags.take(5).joinToString(" · "){"${scTagName(it.id)} (${it.count})"},color=Color(0xFFB8C3CF),fontSize=11.sp,maxLines=2)}}}}
     showTags&&group!=null&&tag==null->LazyColumn(Modifier.weight(1f),state=tagListState,verticalArrangement=Arrangement.spacedBy(7.dp)){items(groups.firstOrNull{it.id==group}?.tags.orEmpty(),key={it.id}){t->Surface(color=ScPanel,shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth().clickable{tag=t;scope.launch{loadRooms(category,t.id)}}){Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically){Text(scTagName(t.id),color=Color.White,modifier=Modifier.weight(1f));Text("${t.count} live",color=ScBlue,fontWeight=FontWeight.Bold,fontSize=12.sp)}}}}
     else->LazyColumn(Modifier.weight(1f),state=roomListState,verticalArrangement=Arrangement.spacedBy(9.dp)){items(rooms,key={it.id.ifBlank{it.username}}){room->Surface(color=ScPanel,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth().clickable{runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://stripchat.com/${room.username}")))}}){Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){AsyncImage(model=room.imageUrl.ifBlank{room.previewUrl},contentDescription="Vorschaubild von ${room.username}",modifier=Modifier.size(76.dp),contentScale=androidx.compose.ui.layout.ContentScale.Crop);Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){Text(room.username,color=Color.White,fontWeight=FontWeight.Bold);Text(room.status,color=ScBlue,fontSize=12.sp);if(room.viewers>0)Text("${room.viewers} Zuschauer",color=Color(0xFFB8C3CF),fontSize=11.sp)};Text("↗",color=ScBlue,fontSize=20.sp)}}}}
    }
   }
  }
 }
}
