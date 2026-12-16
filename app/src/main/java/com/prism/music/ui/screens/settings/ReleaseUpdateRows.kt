package com.prism.music.ui.screens.settings

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.prism.music.R
import com.prism.music.tr
import com.prism.music.data.update.PublishedApk
import com.prism.music.data.update.ReleaseUpdate
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

@Composable
internal fun ReleaseUpdateRows(){
    val context=LocalContext.current
    val updater=remember(context){ReleaseUpdate(context.applicationContext)}
    val scope=rememberCoroutineScope()
    var pre by remember{mutableStateOf(updater.prefs.getBoolean("prerelease",false))}
    var auto by remember{mutableStateOf(updater.prefs.getBoolean("auto",false))}
    var candidate by remember{mutableStateOf<PublishedApk?>(null)}
    var downloaded by remember{mutableStateOf<File?>(null)}
    var progress by remember{mutableStateOf(0f)}
    var busy by remember{mutableStateOf(false)}
    var checked by remember{mutableStateOf(updater.prefs.getLong("checked",0))}
    var status by remember{mutableStateOf<Int?>(null)}
    var job by remember{mutableStateOf<Job?>(null)}
    SwitchRow(tr(R.string.bp_update_prerelease),pre,enabled=!busy){pre=it;updater.prefs.edit().putBoolean("prerelease",it).apply();candidate=null;downloaded=null}
    SwitchRow(tr(R.string.bp_update_auto),auto,info=tr(R.string.bp_update_auto_detail)){auto=it;updater.schedule(it)}
    LinkRow(tr(R.string.bp_update_check),value=if(busy)tr(R.string.bp_update_working)else checked.takeIf{it>0}?.let{java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))},info=status?.let{tr(it)},enabled=!busy,action=true){
        busy=true;status=null;downloaded=null;candidate=null
        job=scope.launch{try{candidate=updater.checkForUpdate(pre);checked=updater.prefs.getLong("checked",0);if(candidate==null)status=R.string.bp_update_none}catch(e:CancellationException){throw e}catch(_:Exception){status=R.string.bp_update_failed}finally{busy=false}}
    }
    candidate?.let{release->
        LinkRow(tr(R.string.bp_update_download),value=if(busy)"${(progress*100).toInt()}%" else tr(R.string.bp_update_size, release.tag, release.bytes / 1_000_000),info="${release.date}\n${release.notes}",enabled=!busy,action=true){
            busy=true;status=null;progress=0f;downloaded=null
            job=scope.launch{try{downloaded=updater.download(release){progress=it};status=R.string.bp_update_verified}catch(e:CancellationException){throw e}catch(_:Exception){status=R.string.bp_update_rejected}finally{busy=false}}
        }
    }
    if(busy)LinkRow(tr(R.string.cancel),action=true){job?.cancel()}
    downloaded?.let{file->LinkRow(tr(R.string.bp_update_install),action=true){try{if(!updater.install(file))status=R.string.bp_update_permission}catch(_:Exception){status=R.string.bp_update_rejected}}}
}
