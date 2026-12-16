package com.prism.music.playback.together

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Optional server-party controller, separate from the existing LAN protocol. No Google credentials
 * are sent. The user explicitly joins using a code and a pseudonymous session identity. */
internal class BitChordParty {
    data class View(val phase: String = "idle", val code: String = "", val title: String = "", val artist: String = "",
                    val playing: Boolean = false, val position: Long = 0, val canControl: Boolean = false,
                    val members: List<String> = emptyList(), val queue: List<String> = emptyList(), val error: Boolean = false)
    private val _state = MutableStateFlow(View())
    val state: StateFlow<View> = _state
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).callTimeout(25,TimeUnit.SECONDS).pingInterval(15,TimeUnit.SECONDS).build()
    private val scope = CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val device = UUID.randomUUID().toString()
    private var token: String? = null
    private var base: HttpUrl? = null
    private var code = ""
    private var member = ""
    private var sequence = -1L
    private var queueSequence = -1L
    private var hostOnly = false
    private var isHost = false
    private var generation = 0L
    private var socket: WebSocket? = null
    private var reconnect: Job? = null
    private var tries = 0
    private var tracks: List<com.prism.music.data.model.Song> = emptyList()
    private var trackIndex = 0
    private var currentId: String? = null
    private fun url(path:String) = checkNotNull(base).newBuilder().encodedPath(path).query(null).build()
    private fun request(path:String,body:JSONObject,auth:String?=null):JSONObject {
        val b=Request.Builder().url(url(path)).post(body.toString().toRequestBody("application/json".toMediaType()))
        if(auth!=null)b.header("Authorization","Bearer $auth")
        return client.newCall(b.build()).execute().use{r->check(r.isSuccessful);val text=r.body.string();check(text.length<=2_000_000);if(text.isBlank())JSONObject()else JSONObject(text)}
    }
    suspend fun join(server:String,partyCode:String,name:String,create:Boolean):Boolean = withContext(Dispatchers.IO){
        val u=server.trim().toHttpUrlOrNull()?:return@withContext false
        if(!u.isHttps||u.username.isNotEmpty()||u.password.isNotEmpty()||u.encodedPath!="/"||u.query!=null||u.fragment!=null)return@withContext false
        val normalized=partyCode.uppercase(java.util.Locale.ROOT).replace(" ","").replace('O','0').replace('I','1').replace('L','1')
        if(!create&&!normalized.matches(Regex("[A-Z0-9]{4,12}")))return@withContext false
        if(_state.value.phase!="idle")return@withContext false
        base=u;_state.value=View(phase="joining");val g=++generation
        try{
            val body=JSONObject().put("userId","bitprism-$device").put("deviceId",device).put("displayName",name.trim().take(40).ifBlank{"BitPrism"})
            val response=request(if(create)"/api/parties"else "/api/parties/$normalized/join",body)
            if(g!=generation)return@withContext false
            code=response.getString("code").also{check(it.matches(Regex("[A-Z0-9]{4,12}")))}
            token=response.getString("token").also{check(it.isNotBlank()&&it.length<=512&&it.none(Char::isWhitespace))}
            member=response.getJSONObject("you").getString("memberId")
            tries=0;sequence=-1;queueSequence=-1;applySnapshot(response.getJSONObject("party"));connect(g);true
        }catch(e:CancellationException){leave();throw e}catch(_:Exception){leave();_state.value=View(error=true);false}
    }
    @Synchronized private fun connect(g:Long){
        val auth=token?:return
        if(g!=generation)return
        val req=Request.Builder().url(url("/ws/parties/$code")).header("Authorization","Bearer $auth").build()
        socket=client.newWebSocket(req,object:WebSocketListener(){
            override fun onOpen(webSocket:WebSocket,response:Response){synchronized(this@BitChordParty){if(g!=generation){webSocket.close(1000,null);return};sequence=-1;queueSequence=-1;webSocket.send("{\"type\":\"sync\"}");webSocket.send("{\"type\":\"syncQueue\"}")}}
            override fun onMessage(webSocket:WebSocket,text:String){if(text.length>2_000_000)return;synchronized(this@BitChordParty){if(g!=generation||socket!==webSocket)return;try{val obj=JSONObject(text);when(obj.optString("type")){
                "welcome"->{tries=0;applySnapshot(obj.getJSONObject("party"));_state.value=_state.value.copy(phase="connected",error=false)}
                "state"->{tries=0;applyPlayback(obj.getJSONObject("playback"));_state.value=_state.value.copy(phase="connected",error=false);if(obj.getJSONObject("playback").optLong("queueSeq")>queueSequence)webSocket.send("{\"type\":\"syncQueue\"}")}
                "queue"->applyQueue(obj.getJSONObject("queue"))
                "members"->applyMembers(obj)
                "error"->_state.value=_state.value.copy(error=true)
                "bye"->leave()
            }}catch(_:Exception){_state.value=_state.value.copy(error=true)}}}
            override fun onFailure(webSocket:WebSocket,t:Throwable,response:Response?){retry(g,webSocket)}
            override fun onClosed(webSocket:WebSocket,code:Int,reason:String){retry(g,webSocket)}
        })
    }
    @Synchronized private fun retry(g:Long,s:WebSocket){
        if(g!=generation||socket!==s||token==null)return
        socket=null
        if(++tries>3){leave();_state.value=View(error=true);return}
        _state.value=_state.value.copy(phase="reconnecting",canControl=false)
        reconnect?.cancel();reconnect=scope.launch{delay(1500L*tries);connect(g)}
    }
    private fun applySnapshot(o:JSONObject){applyMembers(o);o.optJSONObject("queue")?.let(::applyQueue);o.optJSONObject("playback")?.let(::applyPlayback);_state.value=_state.value.copy(code=code)}
    private fun applyMembers(o:JSONObject){
        val a=o.optJSONArray("members")?:return
        val rows=(0 until minOf(a.length(),50)).mapNotNull{a.optJSONObject(it)}
        hostOnly=o.optBoolean("hostOnlyControl",hostOnly);isHost=rows.any{it.optString("memberId")==member&&it.optBoolean("isHost")}
        _state.value=_state.value.copy(members=rows.map{it.optString("displayName").take(80)},canControl=!hostOnly||isHost)
    }
    private fun applyPlayback(o:JSONObject){
        val seq=o.optLong("seq",-1);if(seq<=sequence)return;sequence=seq
        val t=o.optJSONObject("track");currentId=t?.optString("videoId");trackIndex=o.optInt("queueIndex",trackIndex);_state.value=_state.value.copy(title=t?.optString("title").orEmpty().take(160),artist=t?.optString("artist").orEmpty().take(160),playing=o.optBoolean("isPlaying"),position=o.optLong("effectivePositionMs",o.optLong("positionMs")).coerceAtLeast(0),canControl=!hostOnly||isHost)
    }
    private fun applyQueue(o:JSONObject){val seq=o.optLong("seq",-1);if(seq<=queueSequence)return;val a=o.optJSONArray("items")?:return;queueSequence=seq
        tracks=(0 until minOf(a.length(),1000)).mapNotNull{i->
            val t=a.optJSONObject(i)?:return@mapNotNull null
            val id=t.optString("videoId").takeIf{it.matches(Regex("[A-Za-z0-9_-]{11}"))}?:return@mapNotNull null
            com.prism.music.data.model.Song(id,t.optString("title").take(160),listOf(com.prism.music.data.model.ArtistRef(t.optString("artist").take(160))),durationSec=(t.optLong("durationMs",0)/1000).coerceIn(0,86400).toInt())
        }
        _state.value=_state.value.copy(queue=tracks.map{it.title})}
    @Synchronized fun control(action:String){if(_state.value.phase!="connected"||!_state.value.canControl||action !in setOf("play","pause","next","previous"))return;socket?.send(JSONObject().put("type","control").put("action",action).apply{if(action=="play"||action=="pause")put("positionMs",_state.value.position)}.toString())}
    /** Explicit copy, never overwrites the user's local queue merely by joining. */
    @Synchronized fun copyQueue(): Pair<List<com.prism.music.data.model.Song>,Int>? {
        if(_state.value.phase!="connected"||tracks.isEmpty())return null
        val at=tracks.indexOfFirst{it.id==currentId}.takeIf{it>=0}?:trackIndex.coerceIn(tracks.indices)
        return tracks.toList() to at
    }
    fun dispose(){leave();scope.launch{delay(30_000);scope.cancel()}}
    @Synchronized fun leave(){
        generation++;reconnect?.cancel();socket?.close(1000,null);socket=null
        val auth=token;val oldBase=base;val oldCode=code;token=null;tracks=emptyList();currentId=null;_state.value=View()
        if(auth!=null&&oldBase!=null)scope.launch{runCatching{client.newCall(Request.Builder().url(oldBase.newBuilder().encodedPath("/api/parties/$oldCode/leave").build()).header("Authorization","Bearer $auth").post("{}".toRequestBody("application/json".toMediaType())).build()).execute().close()}}
    }
}
