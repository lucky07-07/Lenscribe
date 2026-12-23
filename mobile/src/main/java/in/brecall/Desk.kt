package `in`.brecall

import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.*
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale

internal class Desk(private val app: Application) : AndroidViewModel(app) {
    private val prefs=app.getSharedPreferences("studio4",0)
    val db by lazy { StudioDb.get(app) }
    val engine=CaptureService.shared ?: Engine(app).also { CaptureService.shared=it }
    var selected by mutableStateOf<Journal?>(null)
    var live by mutableStateOf<Session?>(CaptureService.current)
    var history by mutableStateOf<List<StudioDb.Entry>>(emptyList())
    var query by mutableStateOf("")
    var screen by mutableStateOf("library")
    var status by mutableStateOf("Opening local models")
    var alert by mutableStateOf("")
    var busy by mutableStateOf(false)
    var profiles by mutableStateOf<List<String>>(emptyList())
    var ready by mutableStateOf(false)
    var theme by mutableIntStateOf(prefs.getInt("theme",0))
    var roman by mutableStateOf(prefs.getBoolean("roman",false))
    var solo by mutableStateOf(prefs.getBoolean("solo51",false))
    var strict by mutableStateOf(prefs.getBoolean("strict",true))
    var keep by mutableStateOf(prefs.getBoolean("keep",true))
    var enrolled by mutableStateOf(prefs.getBoolean("voices",false))
    var sampling by mutableStateOf(false)
    var generation by mutableIntStateOf(0)
    var progress by mutableStateOf("")
    var playing by mutableLongStateOf(-1)
    var jobs by mutableIntStateOf(0)
    private var searchJob: Job?=null
    private var player: MediaPlayer?=null
    val setup=VoiceSetup()
    val folder get()=app.noBackupFilesDir
    val assets get()=app.assets
    private var foregroundEpoch=0L
    var foreground=false
        set(value){
            if(field&&!value)foregroundEpoch++
            field=value
        }
    private var exportData:String?=null
    val threshold get()=if(strict) .70f else .48f

    init {
        load()
        viewModelScope.launch {
            try {
                val damaged=withContext(Dispatchers.IO){
                    db.refresh(folder, CaptureService.current?.journal?.created ?: -1)
                }
                if(damaged>0)alert="Some journals need review. Their files are still on this device."
                search("")
                loadProfiles()
            }catch(_:Exception){alert="Unable to open the note index. Check free space and reopen."}
        }
        viewModelScope.launch {
            while(isActive){
                val s=live
                if(s!=null && s.done){
                    if(CaptureService.current===s)CaptureService.current=null
                    live=null
                    if(!s.discard){
                        selected=s.journal
                        screen="detail"
                        if(!s.journal.saved)alert="Writing was interrupted. Keep the recording for recovery."
                        else if(s.journal.error.isNotEmpty())alert=s.journal.error
                        saveIndex(s.journal)
                    }
                }
                delay(280)
            }
        }
    }
    fun load(){
        if(busy||ready)return
        busy=true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.Default){engine.init()}
                status="On device";ready=true
                android.util.Log.i("Lenscribe4","Speech ready in "+engine.speechReadyMs+" ms")
            }catch(e:Throwable){
                withContext(Dispatchers.Default){engine.close()}
                status="Retry model setup"
                alert="Speech models could not open. Check available memory and storage, then retry."
                android.util.Log.e("Lenscribe4","Setup failed "+e.javaClass.simpleName)
            }finally{busy=false}
        }
    }
    fun preferences(){
        prefs.edit().putBoolean("roman",roman).putInt("theme",theme).putBoolean("keep",keep)
            .putBoolean("solo51",solo).putBoolean("strict",strict).putBoolean("voices",enrolled).apply()
    }
    fun search(value:String){
        query=value;searchJob?.cancel()
        searchJob=viewModelScope.launch{
            if(value.isNotEmpty())delay(120)
            try{history=withContext(Dispatchers.IO){db.notes().find(value.trim().lowercase(Locale.ROOT))}}
            catch(_:CancellationException){return@launch}
            catch(_:Exception){alert="Search unavailable. Reopen the library."}
        }
    }
    private fun saveIndex(j:Journal){
        jobs++
        viewModelScope.launch{
            try{withContext(Dispatchers.IO){db.index(j)};search(query)}
            catch(_:Exception){alert="Saved journal. Search index needs rebuilding."}
            finally{jobs--}
        }
    }
    fun task(label:String, work:suspend ()->Unit){
        if(busy||live!=null||jobs>0)return
        busy=true;progress=label
        viewModelScope.launch{
            try{work()}
            catch(e:CancellationException){throw e}
            catch(_:OutOfMemoryError){alert="Not enough memory. Close other apps and retry."}
            catch(_:Exception){alert="Could not finish. Check storage and permissions, then retry."}
            finally{busy=false;progress=""}
        }
    }
    fun open(id:Long)=task("Opening note"){
        selected=withContext(Dispatchers.IO){Journal.read(File(folder,"$id.meeting"))}
        screen="detail"
    }
    fun edit(j:Journal, change:(Journal)->Unit)=task("Saving"){
        val next=withContext(Dispatchers.IO){
            val copy=Journal.read(j.file)
            change(copy)
            check(copy.saved)
            db.index(copy)
            copy
        }
        selected=next;generation++;search(query)
    }
    fun erase(j:Journal,audioOnly:Boolean)=task("Deleting"){
        stopAudio()
        withContext(Dispatchers.IO){
            if(audioOnly){check(!j.audio().exists()||j.audio().delete())}
            else {db.drop(j.created);check(j.remove())}
        }
        if(!audioOnly){selected=null;screen="library";search(query)}
        generation++
    }
    suspend fun loadProfiles(){profiles=withContext(Dispatchers.IO){db.notes().voices().map{it.name}}}
    fun forget(name:String)=task("Removing profile"){
        withContext(Dispatchers.IO){db.notes().forget(name)}
        loadProfiles()
    }
    private fun unpack(bytes:ByteArray):FloatArray {
        val buf=ByteBuffer.wrap(bytes).asFloatBuffer()
        return FloatArray(buf.remaining()).also{buf.get(it)}
    }
    fun enroll(name:String)=task("Recording a six-second introduction"){
        setup.cancelled=false;setup.frames=0;sampling=true
        try{
            if(!foreground)return@task
            val ok=withContext(Dispatchers.IO){
                val x=setup.collect(engine,Microphone.PHONE) ?: return@withContext false
                try{
                    if(setup.cancelled||db.notes().voices().any{it.name.equals(name,true)||Voices.cos(unpack(it.vector),x)>.72f})return@withContext false
                    val p=StudioDb.Voice();p.name=name
                    val buf=ByteBuffer.allocate(x.size*4);buf.asFloatBuffer().put(x)
                    p.vector=buf.array();db.notes().enroll(p);p.vector.fill(0)
                    true
                }finally{x.fill(0f)}
            }
            if(!ok&&!setup.cancelled)alert="No profile saved. Use a unique name and speak clearly, alone."
            if(ok){enrolled=true;preferences();loadProfiles()}
        }finally{sampling=false}
    }
    fun record()=task("Preparing microphone"){
        if(!ready||!foreground||CaptureService.current!=null)return@task
        stopAudio()
        if(!app.getSystemService(NotificationManager::class.java).areNotificationsEnabled()){
            alert="Enable recording notifications in Android settings.";return@task
        }
        val grantedIn=foregroundEpoch
        val oneVoice=solo
        val voices=withContext(Dispatchers.IO){
            check(folder.usableSpace>64L*1024*1024)
            engine.resumeStream()
            if(enrolled&&!oneVoice)db.notes().voices() else emptyList()
        }
        if(grantedIn!=foregroundEpoch||!foreground||app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)return@task
        val s=Session(engine,0,threshold,Microphone.PHONE)
        s.solo=oneVoice
        s.keepAudio=keep
        if(!s.journal.saved){s.startFailed("Storage unavailable");alert="Unable to save a recording.";return@task}
        for(p in voices){
            val vector=unpack(p.vector)
            val id=s.voices.enroll(vector)
            vector.fill(0f);p.vector.fill(0)
            if(id>0)s.journal.rename(id,p.name)
        }
        live=s;CaptureService.current=s
        try{
            app.startForegroundService(Intent(app,CaptureService::class.java).setAction("Start")
                .putExtra("session",s.journal.created))
        }catch(_:Exception){s.startFailed("Could not start the recording service.")}
    }
    fun recover(j:Journal)=task("Preparing recovery"){
        stopAudio()
        engine.recovering=true
        try{
            val result=withContext(Dispatchers.Default){
                engine.resumeStream()
                val target=Journal.recovered(app,j,engine.profile)
                val s=Session(engine,0,threshold,target,app.getSystemService(PowerManager::class.java),Microphone.PHONE)
                s.solo=j.singleView
                s.replay(j.audio()){false}
                check(s.journal.saved)
                db.index(target)
                target
            }
            selected=result;generation++;search(query)
            alert=if(result.error.isEmpty())"Recovered a new note. Original audio kept with the previous entry." else result.error
        }finally{engine.recovering=false}
    }
    fun free(){
        task("Releasing memory"){
            withContext(Dispatchers.IO){engine.close()}
            ready=false;status="Load speech models"
        }
    }
    fun clearCache()=task("Removing temporary model copies"){
        withContext(Dispatchers.IO){
            engine.close()
            val names=assets.open("profile").bufferedReader().useLines{it.map{row->row.substringBefore(" ")}.toList()}
            for(name in names+Engine.Assets.LEGACY){
                require(name.matches(Regex("[a-zA-Z0-9._-]+"))&&!name.contains(".."))
                for(s in listOf(name,"$name.tmp"))File(folder,s).let{if(it.isFile)check(it.delete())}
            }
        }
        ready=false;status="Load speech models"
    }
    fun verify()=task("Checking local model files"){
        withContext(Dispatchers.IO){
            val rows=assets.open("profile").bufferedReader().use{it.readLines()}
            val buf=ByteArray(524288)
            for(line in rows){
                val (name,size,hash)=line.split(' ')
                val sha=java.security.MessageDigest.getInstance("SHA-256")
                var count=0L
                assets.open("models/$name").use{input->
                    while(true){val n=input.read(buf);if(n<0)break;sha.update(buf,0,n);count+=n}
                }
                check(count==size.toLong()&&sha.digest().joinToString(""){"%02x".format(it)}==hash)
            }
        }
        alert="All packaged models match the signed inventory."
    }
    fun stopAudio(){player?.release();player=null;playing=-1}
    fun play(j:Journal,ms:Long){
        val stop=playing==ms
        stopAudio()
        if(stop)return
        try{
            if(j.finalMs<0)java.io.RandomAccessFile(j.audio(),"rw").use{AudioFile.header(it)}
            val p=MediaPlayer();player=p;playing=ms
            p.setDataSource(j.audio().absolutePath)
            p.setOnPreparedListener{if(it===player){it.seekTo(ms,MediaPlayer.SEEK_CLOSEST);it.start()}}
            p.setOnCompletionListener{stopAudio()}
            p.setOnErrorListener{_,_,_->stopAudio();alert="Playback unavailable.";true}
            p.prepareAsync()
        }catch(_:Exception){stopAudio();alert="Audio unavailable."}
    }
    fun prepareExport(text:String){exportData=text}
    fun export(uri:Uri?){
        val data=exportData ?: return
        exportData=null
        if(uri!=null)task("Saving file"){
            withContext(Dispatchers.IO){
                checkNotNull(app.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use{it.write(data)}
            }
            alert="Text file saved."
        }
    }
    override fun onCleared(){stopAudio();setup.cancelled=true;super.onCleared()}
}
