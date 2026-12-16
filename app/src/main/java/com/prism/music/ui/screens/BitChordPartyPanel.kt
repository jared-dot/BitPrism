package com.prism.music.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.prism.music.R
import com.prism.music.tr
import com.prism.music.playback.together.BitChordParty
import com.prism.music.ui.components.PrismButton
import kotlinx.coroutines.launch

/** Explicit server session, not LAN discovery or local playback replacement. */
@Composable internal fun BitChordPartyPanel(){
    val c=com.prism.music.ui.theme.LocalContainer.current
    val client=remember{BitChordParty()};val state by client.state.collectAsState();val scope=rememberCoroutineScope()
    var server by remember{mutableStateOf("https://bitchord-listen-together.onrender.com")}
    var code by remember{mutableStateOf("")};var name by remember{mutableStateOf(tr(R.string.app_name))}
    var expanded by remember{mutableStateOf(false)}
    DisposableEffect(client){onDispose{client.dispose()}}
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)){
        PrismButton(onClick={expanded=!expanded}){Text(tr(R.string.bp_party_title))}
        if(expanded){
            Text(tr(R.string.bp_party_detail),style=MaterialTheme.typography.bodySmall)
            if(state.phase=="idle"){
                OutlinedTextField(server,{server=it},label={Text(tr(R.string.bp_party_server))},singleLine=true,modifier=Modifier.fillMaxWidth())
                OutlinedTextField(name,{name=it},label={Text(tr(R.string.bp_party_name))},singleLine=true,modifier=Modifier.fillMaxWidth())
                OutlinedTextField(code,{code=it},label={Text(tr(R.string.bp_party_code))},singleLine=true,modifier=Modifier.fillMaxWidth())
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    PrismButton(onClick={scope.launch{client.join(server,code,name,false)}}){Text(tr(R.string.bp_party_join))}
                    PrismButton(onClick={scope.launch{client.join(server,"",name,true)}}){Text(tr(R.string.bp_party_create))}
                }
            }else{
                Text(state.code,style=MaterialTheme.typography.titleLarge)
                Text(state.title,style=MaterialTheme.typography.titleMedium);Text(state.artist)
                Text(state.members.joinToString(" · "))
                if(state.phase=="connected"&&state.canControl){Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    PrismButton(onClick={client.control("previous")}){Text("◀◀")}
                    PrismButton(onClick={client.control(if(state.playing)"pause"else "play")}){Text(if(state.playing)"Ⅱ"else "▶")}
                    PrismButton(onClick={client.control("next")}){Text("▶▶")}
                }}
                if(state.phase=="connected"&&state.queue.isNotEmpty())PrismButton(onClick={client.copyQueue()?.let{(songs,index)->
                    c.player.playQueue(songs,index,com.prism.music.playback.QueueSource(com.prism.music.playback.QueueKind.OTHER,tr(R.string.bp_party_title)))
                }}){Text(tr(R.string.bp_party_copy))}
                state.queue.take(20).forEach{Text(it,style=MaterialTheme.typography.bodyMedium,maxLines=1)}
                PrismButton(onClick={client.leave()}){Text(tr(R.string.bp_party_leave))}
            }
            if(state.error)Text(tr(R.string.bp_party_error),color=MaterialTheme.colorScheme.error)
        }
    }
}
