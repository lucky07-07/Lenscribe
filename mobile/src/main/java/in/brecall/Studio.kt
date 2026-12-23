@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package `in`.brecall

import android.Manifest
import android.app.Activity
import android.content.*
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.*
import java.util.*
import kotlin.math.*

class Studio : ComponentActivity(){
    private val desk by viewModels<Desk>()
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent { StudioRoot(desk) }
    }
    override fun onResume(){super.onResume();desk.foreground=true}
    override fun onPause(){desk.foreground=false;desk.setup.cancelled=true;desk.stopAudio();super.onPause()}
}
private val ink=Color(0xff141414)
private val accent=Color(0xffEB4736)
private val light=lightColorScheme(primary=ink,onPrimary=Color.White,background=Color.White,
    surface=Color(0xffF8F8F7),onSurface=ink,onBackground=ink,onSurfaceVariant=Color(0xff656565),
    surfaceVariant=Color(0xffF1F1EF),primaryContainer=Color(0xffEAEAE8),onPrimaryContainer=ink,
    outlineVariant=Color(0xffE6E6E4),secondary=Color(0xff137250),secondaryContainer=ink,onSecondaryContainer=Color.White)
private val night=darkColorScheme(primary=Color(0xffFAFAF8),onPrimary=ink,
    background=Color(0xff101010),surface=Color(0xff1B1B1B),surfaceVariant=Color(0xff262626),
    onSurface=Color(0xffF7F7F5),onBackground=Color(0xffF7F7F5),onSurfaceVariant=Color(0xffBABAB7),
    primaryContainer=Color(0xff303030),onPrimaryContainer=Color.White,
    outlineVariant=Color(0xff353535),secondary=Color(0xff82DCB3),secondaryContainer=Color.White,onSecondaryContainer=ink)
private val colors @Composable get()=MaterialTheme.colorScheme
private val rounded=RoundedCornerShape(18.dp)
private fun clock(ms:Long):String{
    val t=ms.coerceAtLeast(0)/1000
    return if(t>=3600)String.format(Locale.ROOT,"%d:%02d:%02d",t/3600,t/60%60,t%60)
        else String.format(Locale.ROOT,"%02d:%02d",t/60,t%60)
}
private fun date(ms:Long)=java.text.SimpleDateFormat("d MMM yyyy  ·  h:mm a",Locale.getDefault()).format(Date(ms))
@Composable private fun Section(text:String,mod:Modifier=Modifier){
    Text(text,mod,fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=colors.onSurfaceVariant)
}
@Composable private fun Caption(text:String,mod:Modifier=Modifier){
    Text(text,mod,color=colors.onSurfaceVariant,fontSize=13.sp,lineHeight=19.sp)
}
@Composable private fun Glyph(image:ImageVector,label:String,enabled:Boolean=true,action:()->Unit){
    IconButton(onClick=action,enabled=enabled){Icon(image,label)}
}
@Composable private fun Tag(label:String,fg:Color=colors.primary){
    Text(label,Modifier.background(fg.copy(alpha=.105f),CircleShape).padding(horizontal=11.dp,vertical=5.dp),
        fontWeight=FontWeight.Medium,fontSize=12.sp,color=fg,maxLines=1,overflow=TextOverflow.Ellipsis)
}
@Composable private fun Panel(mod:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){
    Column(mod.fillMaxWidth().background(colors.surface,rounded).padding(18.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
}
@Composable private fun Wave(values:List<Float>,tint:Color,mod:Modifier){
    Canvas(mod){
        val step=size.width/values.size
        values.forEachIndexed{i,v->
            val h=(size.height*.46f*v.coerceIn(0f,1f)).coerceAtLeast(step*.18f)
            drawLine(tint, Offset((i+.5f)*step,size.height/2-h),Offset((i+.5f)*step,size.height/2+h),
                strokeWidth=step*.51f,cap=StrokeCap.Round)
        }
    }
}
// Draw an original contour pattern once per size. The meter moves only the
// outer layer while recording. Library glyphs are artwork, not audio data.
@Composable private fun Orb(mod:Modifier,seed:Int=0,level:Float=0f){
    val palette=when(Math.floorMod(seed,4)){
        1->listOf(0xfffff7d6,0xffffb571,0xffef635d,0xff673358)
        2->listOf(0xffe4fff6,0xff86e4ce,0xff2e989e,0xff12294e)
        3->listOf(0xfff8eaff,0xffdbbaff,0xff926bdb,0xff382863)
        else->listOf(0xffefffff,0xff8fe0fb,0xff427efe,0xff172165)
    }.map{Color(it)}
    Box(mod.graphicsLayer{
        scaleX=1f+.08f*level;scaleY=scaleX
    }.drawWithCache{
        val w=size.minDimension
        val disk=Path().apply{addOval(Rect(Offset.Zero,Size(w,w)))}
        val fill=Brush.radialGradient(palette,Offset(.26f*w,.21f*w),.92f*w)
        val bands=Path()
        val count=if(w>180)46 else 23
        for(i in 0..count){
            val y=i.toFloat()/count
            val offset=.15f*sin((seed%13)*.46f+4.1f*y)
            bands.moveTo(-.07f*w,(y-.24f)*w)
            bands.cubicTo(.38f*w,(y+.48f+offset)*w,.46f*w,(y-.54f-offset)*w,1.1f*w,(y+.21f)*w)
        }
        val pen=Stroke(width=w/(count*2.25f))
        onDrawBehind{
            drawCircle(fill)
            clipPath(disk){drawPath(bands,Color.White.copy(.43f),style=pen)}
        }
    })
}
@Composable private fun Wordmark(){
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
        val shape=RoundedCornerShape(11.dp)
        Box(Modifier.size(36.dp).clip(shape).background(Brush.linearGradient(listOf(
            Color(0xff28272A),Color(0xff131315),Color(0xff070708))))
            .border(.6.dp,Color(0xffD6AD69).copy(alpha=.32f),shape),contentAlignment=Alignment.Center){
            Image(painterResource(R.drawable.mark),null,Modifier.fillMaxSize().scale(1.39f))
        }
        Text("Lenscribe",fontWeight=FontWeight.SemiBold,fontSize=21.sp,letterSpacing=(-.85).sp)
    }
}
@Composable private fun Choice(labels:List<String>,index:Int,enabled:Boolean=true,change:(Int)->Unit){
    Row(Modifier.heightIn(min=48.dp).background(colors.surfaceVariant,CircleShape).padding(3.dp),
        verticalAlignment=Alignment.CenterVertically){
        labels.forEachIndexed{i,label->
            val selected=i==index
            Box(Modifier.heightIn(min=42.dp).clip(CircleShape)
                .background(if(selected)colors.background else Color.Transparent)
                .semantics{this.selected=selected}
                .clickable(enabled=enabled,role=Role.Tab){change(i)}
                .padding(horizontal=13.dp,vertical=7.dp),contentAlignment=Alignment.Center){
                Text(label,fontWeight=if(selected)FontWeight.SemiBold else FontWeight.Normal,
                    fontSize=14.sp,color=if(selected)colors.primary else colors.onSurfaceVariant,maxLines=1)
            }
        }
    }
}
@Composable private fun Search(text:String,onValue:(String)->Unit,placeholder:String){
    Row(Modifier.fillMaxWidth().background(colors.surfaceVariant,RoundedCornerShape(17.dp)).padding(horizontal=14.dp)
        .heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Icon(Icons.Default.Search,null,tint=colors.onSurfaceVariant)
        BasicTextField(text,onValue,Modifier.weight(1f).semantics{contentDescription=placeholder},singleLine=true,
            textStyle=TextStyle(color=colors.onSurface,fontSize=16.sp),cursorBrush=SolidColor(colors.primary),
            decorationBox={input->if(text.isEmpty())Text(placeholder,color=colors.onSurfaceVariant);input()})
        if(text.isNotEmpty())Glyph(Icons.Default.Clear,"Clear"){onValue("")}
    }
}
@Composable private fun Confirm(title:String,body:String,ok:String,dismiss:()->Unit,accept:()->Unit){
    AlertDialog(onDismissRequest=dismiss,title={Text(title)},text={Text(body)},
        dismissButton={TextButton(onClick=dismiss){Text("Cancel")}},
        confirmButton={Button(onClick={dismiss();accept()}){Text(ok)}})
}
@Composable private fun Write(title:String,initial:String,limit:Int=80,dismiss:()->Unit,onSave:(String)->Unit){
    var input by remember{mutableStateOf(initial)}
    AlertDialog(onDismissRequest=dismiss,title={Text(title)},text={
        OutlinedTextField(input,{if(it.length<=limit)input=it},singleLine=limit<=80,maxLines=if(limit<=80)1 else 7,label={Text(title)})},
        confirmButton={Button(enabled=input.isNotBlank()||limit>4096,onClick={dismiss();onSave(input.trim())}){Text("Save")}},
        dismissButton={TextButton(onClick=dismiss){Text("Cancel")}})
}
@Composable internal fun StudioRoot(d:Desk){
    val dark=when(d.theme){1->false;2->true;else->isSystemInDarkTheme()}
    val ctx=LocalContext.current
    val activity=ctx as? ComponentActivity
    LaunchedEffect(dark){
        val style=if(dark)SystemBarStyle.dark(0) else SystemBarStyle.light(0,0)
        activity?.enableEdgeToEdge(style,style)
    }
    // A permission grant is never a recording command. Only a fresh positive
    // action in the foreground dialog can start capture. Never save this state.
    var pending by remember{mutableStateOf<String?>(null)}
    var confirmMic by remember{mutableStateOf<String?>(null)}
    DisposableEffect(activity){
        val observer=androidx.lifecycle.LifecycleEventObserver{_,event->
            if(event==Lifecycle.Event.ON_PAUSE)confirmMic=null
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose{activity?.lifecycle?.removeObserver(observer)}
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){result->
        val target=pending
        pending=null
        if(target!=null){
            if(result.isNotEmpty()&&result.values.all{it})confirmMic=target
            else d.alert="Allow microphone access and recording notifications in Android settings, then try again."
        }
    }
    fun request(name:String){
        if(pending!=null||confirmMic!=null||d.live!=null||d.busy||!d.foreground)return
        val list=mutableListOf(Manifest.permission.RECORD_AUDIO)
        if(name.isEmpty()&&Build.VERSION.SDK_INT>=33)list.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing=list.filter{ctx.checkSelfPermission(it)!=PackageManager.PERMISSION_GRANTED}
        if(missing.isEmpty())confirmMic=name
        else {pending=name;permission.launch(missing.toTypedArray())}
    }
    fun back(){d.stopAudio();d.selected=null;d.screen="library"}
    MaterialTheme(colorScheme=if(dark)night else light){
        BackHandler(d.screen!="library"||d.live!=null||d.sampling){
            if(d.sampling)d.setup.cancelled=true
            else if(d.live!=null)activity?.moveTaskToBack(true)
            else if(!d.busy)back()
        }
        Surface(Modifier.fillMaxSize(),color=colors.background,contentColor=colors.onBackground){
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal=18.dp)){
                if(d.busy&&d.progress.isNotEmpty()){
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Caption(d.progress,Modifier.padding(6.dp))
                }
                AnimatedContent(if(d.live!=null)"live" else d.screen,Modifier.fillMaxSize(),
                    transitionSpec={fadeIn(tween(200))+slideInHorizontally{it/14} togetherWith fadeOut(tween(130))},label="Page"){page->
                    when(page){
                        "live"->d.live?.let{Live(it)}
                        "detail"->d.selected?.let{Detail(d,it,::back)}
                        "settings"->Options(d,::back,::request)
                        else->Library(d){request("")}
                    }
                }
            }
        }
        confirmMic?.let{target->
            val profile=target.isNotEmpty()
            val label=if(profile)"Record $target?" else if(d.solo)"Start voice note?" else "Start meeting?"
            Confirm(label,if(profile)"With permission, record six seconds. Only the voice pattern is saved."
                else if(d.solo)"Use the microphone for one speaker." else "Use the microphone with everyone’s consent.",
                "Start microphone",{confirmMic=null}){
                if(d.foreground&&activity?.lifecycle?.currentState==Lifecycle.State.RESUMED&&!d.busy&&d.live==null){
                    if(profile)d.enroll(target) else d.record()
                }
            }
        }
        if(d.alert.isNotEmpty())AlertDialog(onDismissRequest={d.alert=""},title={Text("Lenscribe")},
            text={Text(d.alert)},confirmButton={TextButton(onClick={d.alert=""}){Text("OK")}})
    }
}

@Composable private fun Library(d:Desk,record:()->Unit){
    var searching by rememberSaveable{mutableStateOf(d.query.isNotBlank())}
    BackHandler(searching){d.search("");searching=false}
    Column(Modifier.fillMaxSize()){
        Row(Modifier.fillMaxWidth().padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
            Wordmark();Spacer(Modifier.weight(1f))
            Glyph(if(searching)Icons.Default.Close else Icons.Default.Search,if(searching)"Close search" else "Search notes"){
                if(searching)d.search("")
                searching=!searching
            }
            Glyph(Icons.Default.Settings,"Settings"){d.screen="settings"}
        }
        if(searching)Search(d.query,d::search,"Search notes and speakers")
        else Text("Your notes",Modifier.padding(top=17.dp,bottom=10.dp),
            fontSize=32.sp,letterSpacing=(-1.35).sp,fontWeight=FontWeight.SemiBold)
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(bottom=12.dp)){
            if(d.history.isEmpty())item{
                Column(Modifier.fillParentMaxHeight(.94f).fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.Center){
                    Orb(Modifier.size(98.dp))
                    Spacer(Modifier.height(23.dp))
                    Text(if(d.query.isBlank())"Ready when you are" else "No matches",
                        fontSize=21.sp,letterSpacing=(-.5).sp,fontWeight=FontWeight.Medium)
                }
            }
            items(d.history,key={it.id}){n->
                Row(Modifier.fillMaxWidth().clickable(enabled=!d.busy){d.open(n.id)}.padding(vertical=17.dp),
                    horizontalArrangement=Arrangement.spacedBy(13.dp),verticalAlignment=Alignment.CenterVertically){
                    Orb(Modifier.size(42.dp),(n.id xor (n.id ushr 16)).toInt())
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                        Text(n.title,fontSize=17.sp,fontWeight=FontWeight.Medium,lineHeight=23.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                        Caption(date(n.recorded))
                    }
                    if(n.starred)Icon(Icons.Default.Star,"Pinned",Modifier.size(16.dp))
                    if(n.incomplete)Icon(Icons.Default.Warning,"Needs review",Modifier.size(18.dp),tint=colors.error)
                    Caption(clock(n.duration))
                }
                HorizontalDivider(Modifier.padding(start=55.dp),color=colors.outlineVariant)
            }
        }
        RecorderDock(d,record)
    }
}

@Composable private fun PersonMark(group:Boolean,tint:Color){
    Canvas(Modifier.size(22.dp)){
        val unit=size.width/24
        val pen=Stroke(width=1.85f*unit,cap=StrokeCap.Round)
        val x=if(group)9f else 12f
        drawCircle(tint,3.45f*unit,Offset(unit*x,unit*7f),style=pen)
        val shoulders=Path().apply{
            moveTo((x-6.5f)*unit,20*unit)
            cubicTo((x-6.5f)*unit,11*unit,(x+6.5f)*unit,11*unit,(x+6.5f)*unit,20*unit)
        }
        drawPath(shoulders,tint,style=pen)
        if(group){
            drawArc(tint,-65f,130f,false,Offset(11.8f*unit,3.7f*unit),Size(7*unit,7*unit),style=pen)
            drawArc(tint,-71f,71f,false,Offset(9*unit,13.4f*unit),Size(12.7f*unit,13.2f*unit),style=pen)
        }
    }
}

@Composable private fun RecorderDock(d:Desk,record:()->Unit){
    val enabled=!d.busy&&d.jobs==0
    val offset by animateFloatAsState(if(d.solo)1f else 0f,tween(190),label="Speaker mode")
    Column(Modifier.fillMaxWidth().padding(top=10.dp,bottom=8.dp),horizontalAlignment=Alignment.CenterHorizontally){
        Column(Modifier.fillMaxWidth().background(colors.surfaceVariant,RoundedCornerShape(32.dp)).padding(7.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp)){
            BoxWithConstraints(Modifier.fillMaxWidth().height(50.dp)){
                val step=constraints.maxWidth/2f
                Box(Modifier.fillMaxWidth(.5f).fillMaxHeight().offset{IntOffset((step*offset).roundToInt(),0)}
                    .shadow(2.dp,CircleShape).background(colors.background,CircleShape))
                Row(Modifier.fillMaxSize().selectableGroup()){
                    listOf("Auto","Solo").forEachIndexed{i,label->
                        val active=d.solo==(i==1)
                        val fg=if(active)colors.primary else colors.onSurfaceVariant
                        val description=if(i==0)"Detect speakers" else "One speaker"
                        Row(Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                            .semantics{stateDescription=description}
                            .selectable(active,enabled=!d.busy,role=Role.RadioButton){
                                d.solo=i==1;d.preferences()
                            },
                            horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
                            PersonMark(i==0,fg)
                            Spacer(Modifier.width(8.dp))
                            Text(label,fontSize=16.sp,color=fg,fontWeight=if(active)FontWeight.SemiBold else FontWeight.Medium)
                            if(active){
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Default.Check,null,Modifier.size(16.dp),tint=fg)
                            }
                        }
                    }
                }
            }
            Button(onClick={if(d.ready)record() else d.load()},enabled=enabled,
                modifier=Modifier.fillMaxWidth().heightIn(min=60.dp),contentPadding=PaddingValues(12.dp)){
                Box(Modifier.size(24.dp).background(accent.copy(alpha=.23f),CircleShape),contentAlignment=Alignment.Center){
                    Box(Modifier.size(16.dp).background(accent,CircleShape))
                }
                Spacer(Modifier.width(10.dp))
                val label=when{
                    !d.ready->if(d.busy)"Loading" else "Retry"
                    d.solo->"Start voice note"
                    else->"Start meeting"
                }
                Text(label,fontSize=18.sp,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center)
            }
        }
        Row(Modifier.padding(top=7.dp),verticalAlignment=Alignment.CenterVertically){
            if(d.ready)Box(Modifier.size(6.dp).background(colors.secondary,CircleShape))
            Caption(if(!d.ready)d.status else if(d.solo)"  On device  ·  One speaker" else "  On device  ·  Get consent first")
        }
    }
}

@Composable private fun Live(s:Session){
    var samples by remember{mutableStateOf(List(45){0f})}
    var draft by remember(s){mutableStateOf("")}
    var lines by remember{mutableStateOf<List<Memory.Line>>(emptyList())}
    var tick by remember{mutableIntStateOf(0)}
    LaunchedEffect(s){
        while(isActive){
            samples=samples.drop(1)+if(s.paused||!s.recording)0f else s.detector.meter
            tick++
            draft=s.partial
            if(tick%4==1)lines=synchronized(s.journal.m){s.journal.m.lines.takeLast(6)}
            delay(65)
        }
    }
    val paused=remember(tick){s.paused}
    val active=s.recording
    val status=if(paused)"Paused" else s.stage
    val list=rememberLazyListState()
    val preview=remember(draft){Original.natural(draft)}
    val turns=remember(lines){Transcript.turns(lines,true,s.solo)}
    LaunchedEffect(lines.lastOrNull()?.id,preview){
        val last=turns.size-1+if(preview.isBlank())0 else 1
        if(last>=0)list.animateScrollToItem(last)
    }
    Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally){
        Spacer(Modifier.height(12.dp))
        Caption(if(active&&!paused&&s.solo)"Solo" else status)
        Spacer(Modifier.height(16.dp))
        Orb(Modifier.size(105.dp),level=if(active&&!paused)samples.last().coerceIn(0f,1f) else 0f)
        Text(clock(s.captured),Modifier.padding(top=12.dp),fontSize=42.sp,fontWeight=FontWeight.Medium,
            letterSpacing=(-1.6).sp,style=TextStyle(fontFeatureSettings="tnum"))
        Wave(samples,colors.primary,Modifier.fillMaxWidth().padding(vertical=13.dp).height(54.dp))
        if(!active)LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,verticalArrangement=Arrangement.spacedBy(14.dp),contentPadding=PaddingValues(vertical=12.dp)){
            items(turns,key={it.first.id}){turn->
                val l=turn.first
                Column{
                    Text(s.journal.m.speaker(l.speaker)+"  ·  "+clock(l.start),color=voiceColor(l.speaker),fontSize=13.sp)
                    Text(remember(turn){Original.natural(turn.text)},fontSize=18.sp,lineHeight=26.sp)
                }
            }
            if(preview.isNotBlank())item{Text(preview,color=colors.onSurfaceVariant,fontStyle=FontStyle.Italic)}
        }
        if(!active)Caption("Saving on device")
        Row(Modifier.fillMaxWidth().padding(vertical=16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)){
            if(active){
                OutlinedButton(onClick={s.pause(!paused)},modifier=Modifier.weight(1f).height(56.dp)){Text(if(paused)"Resume" else "Pause")}
                Button(onClick={s.end()},modifier=Modifier.weight(1f).height(56.dp)){
                    Box(Modifier.size(14.dp).background(accent,RoundedCornerShape(3.dp)))
                    Spacer(Modifier.width(9.dp));Text("Finish")
                }
            }
        }
    }
}
@Composable private fun voiceColor(id:Int):Color{
    if(id==0)return colors.onSurfaceVariant
    return when((id-1)%4){0->colors.primary;1->colors.secondary;2->if(colors==night)Color(0xffffa9a0) else Color(0xffAB3737)
        else->if(colors==night)Color(0xff8fc5ff) else Color(0xff205EA9)}
}
@Composable private fun Toggle(label:String,sub:String,on:Boolean,change:(Boolean)->Unit){
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Column(Modifier.weight(1f)){Text(label,fontWeight=FontWeight.Medium);Caption(sub)}
        Switch(checked=on,onCheckedChange=change)
    }
}
@Composable private fun Header(title:String,back:()->Unit,tools:@Composable RowScope.()->Unit={}){
    Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
        Glyph(Icons.AutoMirrored.Filled.ArrowBack,"Back",action=back)
        Text(title,Modifier.weight(1f),fontWeight=FontWeight.SemiBold,fontSize=19.sp)
        tools()
    }
}
@Composable private fun Options(d:Desk,back:()->Unit,record:(String)->Unit){
    var dialog by remember{mutableStateOf("")}
    var name by remember{mutableStateOf("")}
    var size by remember(d.generation,d.ready){mutableStateOf("Calculating storage…")}
    LaunchedEffect(d.generation,d.ready,d.busy){
        size=withContext(Dispatchers.IO){
            val mb=d.folder.listFiles()?.filter{it.name.endsWith(".wav")}?.sumOf{it.length()}?:0
            val cache=d.folder.listFiles()?.filter{it.extension in setOf("bin","gguf","onnx")}?.sumOf{it.length()}?:0
            val pack=runCatching{d.assets.open("profile").bufferedReader().useLines{rows->rows.sumOf{it.split(' ')[1].toLong()}}}.getOrDefault(0)
            "${pack/1048576} MiB bundled  ·  ${cache/1048576} MiB cache\n${mb/1048576} MiB audio  ·  ${d.folder.usableSpace/1048576} MiB free"
        }
    }
    Column{
        Header("Settings",back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=18.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
            Panel{
                Section("Appearance")
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    listOf("System","Light","Dark").forEachIndexed{i,t->
                        FilterChip(selected=i==d.theme,onClick={d.theme=i;d.preferences()},label={Text(t)})
                    }
                }
                Toggle("Roman Hindi","Show Hindi in Latin script.",d.roman){d.roman=it;d.preferences()}
                Toggle("Keep recordings","Keep audio for playback and recovery.",d.keep){d.keep=it;d.preferences()}
                Toggle("Stricter matching","May help separate similar voices. Verify labels.",d.strict){d.strict=it;d.preferences()}
            }
            Panel{
                Toggle("Recognize known voices","Uses saved profiles on this device only.",d.enrolled){d.enrolled=it;d.preferences()}
                d.profiles.forEach{n->
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text(n,Modifier.weight(1f));Glyph(Icons.Default.Delete,"Forget $n",!d.busy){name=n;dialog="forget"}
                    }
                }
                if(d.sampling)OutlinedButton(onClick={d.setup.cancelled=true}){Text("Cancel sample")}
                else OutlinedButton(enabled=d.ready&&!d.busy,onClick={dialog="name"}){Text("Add voice profile")}
                Caption("Enroll with consent.")
            }
            Panel{
                Section("Offline models")
                Text("Hindi  ·  Zipformer CTC\nEnglish  ·  Zipformer transducer\nHinglish  ·  Nemotron\nDecisions and notes  ·  Gemma 3 1B",lineHeight=24.sp)
                Caption("Silero language detection  ·  CAM++ voices")
                Caption(size)
                TextButton(enabled=!d.busy,onClick={d.verify()}){Text("Verify installed models")}
                TextButton(enabled=!d.busy,onClick={if(d.ready)d.free() else d.load()}){Text(if(d.ready)"Release model memory" else "Load speech models")}
                TextButton(enabled=!d.busy,onClick={d.clearCache()}){Text("Clear temporary model copies")}
            }
            Caption("Lenscribe 5.1.2  ·  On device")
        }
    }
    when(dialog){
        "name"->Write("First name or alias","",30,{dialog=""}){record(it)}
        "forget"->Confirm("Forget $name?","Permanently remove this voice profile from the phone.","Delete",{dialog=""}){d.forget(name)}
    }
}
private val tabs=listOf("Summary","Transcript","Speakers","Decisions","Actions","Deadlines","Highlights","Details")
private fun category(e:Memory.Event?)=when(e?.state){
    Memory.State.CONFIRMED->"Decision"
    Memory.State.PROPOSED,Memory.State.REVISION_PROPOSED->"Proposal"
    Memory.State.UNCERTAIN->"Needs review"
    Memory.State.ASSIGNED->"Commitment"
    Memory.State.OPEN->"Open task"
    Memory.State.COMPLETED->"Done"
    Memory.State.SUPERSEDED->"Replaced"
    Memory.State.REJECTED->"Rejected"
    Memory.State.CANCELLED->"Cancelled"
    Memory.State.QUESTION->"Question"
    else->""
}
private fun segments(j:Journal,tab:String,exact:Boolean):List<Memory.Line>{
    val m=j.m
    val key=Original.highlights(m,j.sources)
    return when(tab){
        "Summary"->key.take(3).map{m.lines[it-1]}
        "Highlights"->key.map{m.lines[it-1]}
        "Decisions"->m.lines.filter{m.byLine(it.id)?.state==Memory.State.CONFIRMED}
        "Actions"->m.lines.filter{m.byLine(it.id)?.let(j::task)==true}
        "Deadlines"->m.lines.filter{val e=m.byLine(it.id);Original.current(e)&&!e!!.due.isNullOrBlank()&&e.state in listOf(Memory.State.ASSIGNED,Memory.State.OPEN,Memory.State.CONFIRMED)}
        "Speakers"->m.lines.sortedBy{if(it.speaker==0)Int.MAX_VALUE else it.speaker}
        "Transcript"->if(exact)j.originalSpeech() else m.lines
        else->m.lines
    }
}
private val latin by lazy {android.icu.text.Transliterator.getInstance("Devanagari-Latin; NFD; [:Nonspacing Mark:] Remove; NFC")}
private fun spoken(l:Transcript.Turn,exact:Boolean,roman:Boolean):String{
    if(exact)return l.text
    val x=Original.natural(l.text)
    return if(roman&&Original.DEV.matcher(x).find())runCatching{synchronized(latin){latin.transliterate(x)}}.getOrDefault(x) else x
}
@Composable private fun Detail(d:Desk,j:Journal,back:()->Unit){
    val ctx=LocalContext.current
    var tab by rememberSaveable(j.created){mutableStateOf("Summary")}
    var exact by rememberSaveable(j.created){mutableStateOf(false)}
    val raw=tab=="Transcript"&&exact
    var menu by remember{mutableStateOf(false)}
    var views by remember{mutableStateOf(false)}
    var finding by rememberSaveable(j.created){mutableStateOf(false)}
    var dialog by remember{mutableStateOf("")}
    var selected by remember{mutableStateOf<Memory.Line?>(null)}
    var filter by rememberSaveable(j.created){mutableStateOf("")}
    val generation=d.generation
    val wav=remember(j,generation){j.audio().isFile}
    val title=remember(j){Original.heading(j.m,j.customTitle)}
    val lines by produceState<List<Transcript.Turn>?>(null,j,tab,raw,filter){
        value=null
        value=withContext(Dispatchers.Default){
            val source=segments(j,tab,raw)
            Transcript.turns(if(raw)source else j.displayed(source),tab=="Transcript"&&!raw,j.singleView).filter{
            filter.isBlank()||it.text.contains(filter,true)||Original.natural(it.text).contains(filter,true)|| (if(raw)j.m.speaker(it.first.speaker) else j.speakerLabel(it.first.speaker)).contains(filter,true)
        }}
    }
    val output=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")){uri->d.export(uri)}
    val state=rememberLazyListState()
    LaunchedEffect(tab,raw,filter){state.scrollToItem(0)}
    Column{
        Header("",back){
            if(wav)Glyph(if(d.playing==0L)Icons.Default.Close else Icons.Default.PlayArrow,
                if(d.playing==0L)"Stop audio" else "Play recording"){d.play(j,0)}
            Glyph(if(j.favourite)Icons.Default.Star else Icons.Default.FavoriteBorder,if(j.favourite)"Unpin" else "Pin",!d.busy){d.edit(j){it.star()}}
            Box{
                Glyph(Icons.Default.MoreVert,"Note options",!d.busy){menu=true}
                DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                    val actions=listOf("Edit title","Personal memo",if(j.singleView)"Restore speakers" else "One speaker","Copy","Share","Export text")+
                        (if(wav)listOf("Recover from audio","Delete audio") else emptyList())+"Delete note"
                    actions.forEach{action->DropdownMenuItem(text={Text(action)},onClick={menu=false;dialog=action})}
                }
            }
        }
        Text(title,fontSize=25.sp,fontWeight=FontWeight.Bold,lineHeight=31.sp,letterSpacing=(-.7).sp,maxLines=2,overflow=TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Caption(date(j.recorded)+"  ·  "+clock(j.duration),Modifier.weight(1f))
            val count=if(raw)j.originalSpeech().map{it.speaker}.filter{it>0}.distinct().size else j.voices()
            TextButton(enabled=!d.busy&&j.m.lines.isNotEmpty(),onClick={dialog=if(j.singleView)"Restore speakers" else "One speaker"},
                contentPadding=PaddingValues(horizontal=6.dp)){
                Text(when(count){0->"Speakers";1->"1 speaker";else->"$count speakers"},fontSize=13.sp)
                Icon(Icons.Default.KeyboardArrowDown,null,Modifier.size(16.dp))
            }
        }
        fun choose(label:String){tab=label;filter="";finding=false;views=false}
        val third=if(tab in listOf("Summary","Transcript"))"Actions" else tab
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            listOf("Summary","Transcript",third).forEach{label->
                val on=tab==label
                Column(Modifier.weight(1f).semantics{this.selected=on}.clickable(role=Role.Tab){choose(label)},
                    horizontalAlignment=Alignment.CenterHorizontally){
                    Box(Modifier.heightIn(min=46.dp),contentAlignment=Alignment.Center){
                        Text(label,fontSize=14.sp,color=if(on)colors.primary else colors.onSurfaceVariant,
                            fontWeight=if(on)FontWeight.SemiBold else FontWeight.Normal,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if(on)colors.primary else Color.Transparent))
                }
            }
            Box{
                Glyph(Icons.Default.KeyboardArrowDown,"All views"){views=true}
                DropdownMenu(expanded=views,onDismissRequest={views=false}){
                    tabs.filter{it !in listOf("Summary","Transcript")}.forEach{label->
                        DropdownMenuItem(text={Text(label)},onClick={choose(label)})
                    }
                }
            }
        }
        HorizontalDivider(color=colors.outlineVariant)
        if(tab=="Transcript"){
            Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically){
                Choice(listOf("Cleaned","Exact"),if(raw)1 else 0){exact=it==1}
                Spacer(Modifier.weight(1f))
                if(wav)Glyph(Icons.Default.Refresh,"Transcribe again",d.ready&&!d.busy){dialog="Recover from audio"}
                Glyph(if(finding)Icons.Default.Close else Icons.Default.Search,if(finding)"Close search" else "Find in transcript"){
                    finding=!finding;filter=""
                }
            }
            if(finding)Search(filter,{filter=it},"Find in transcript")
        }
        LazyColumn(Modifier.fillMaxSize(),state=state,contentPadding=PaddingValues(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            if(j.finalMs<0||j.error.isNotBlank()||!j.saved)item{
                Panel{
                    Text("Partial recording",color=colors.error,fontWeight=FontWeight.Bold)
                    Caption(j.error.ifBlank{"Your available transcript is saved."})
                    if(wav)OutlinedButton(onClick={dialog="Recover from audio"}){Text("Recover from audio")}
                }
            }
            if(tab=="Summary"){
                if(j.memo.isNotBlank())item{Panel{Section("Personal memo");Text(j.memo)}}
                if(j.failures>0||j.filtered>0)item{Caption("Some audio needs review.")}
            }
            if(lines==null)item{LinearProgressIndicator()}
            else if(lines!!.isEmpty())item{Panel{
                Text(when(tab){"Decisions"->"No confirmed decisions";"Actions"->"No open action items";"Deadlines"->"No verified deadlines";else->"No matching excerpts"})
                if(tab!="Transcript")TextButton(onClick={tab="Transcript"}){Text("Read transcript")}
            }}
            val rows=lines.orEmpty()
            itemsIndexed(rows,key={_,row->"${tab}-${raw}-${row.first.id}"}){idx,turn->
                val l=turn.first
                val grouped=turn.parts.size>1
                val speaker=if(raw)j.m.speaker(l.speaker) else j.speakerLabel(l.speaker)
                if(tab=="Speakers"&&(idx==0||rows[idx-1].first.speaker!=l.speaker)){
                    Section(speaker,Modifier.padding(vertical=8.dp))
                }
                val e=if(raw||grouped)null else j.m.byLine(l.id)
                val tag=category(e)
                val nameColor=voiceColor(l.speaker)
                var expanded by remember{mutableStateOf(false)}
                val words=remember(turn,d.roman,raw){spoken(turn,raw,d.roman)}
                Column(Modifier.fillMaxWidth().clickable{expanded=!expanded}.animateContentSize()
                    .padding(horizontal=3.dp,vertical=3.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Orb(Modifier.size(22.dp),l.speaker-1)
                        Text(speaker,Modifier.weight(1f),color=nameColor,fontWeight=FontWeight.SemiBold,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Caption(clock(l.start))
                        if(wav)Glyph(if(d.playing==l.start)Icons.Default.Close else Icons.Default.PlayArrow,
                            if(d.playing==l.start)"Stop playback" else "Play segment"){d.play(j,l.start)}
                    }
                    Text(words,fontSize=17.sp,lineHeight=26.sp,maxLines=if(expanded||grouped)Int.MAX_VALUE else 5,overflow=TextOverflow.Ellipsis)
                    if(expanded||tag.isNotBlank()&&tab in listOf("Decisions","Actions","Deadlines")||l.mixed||l.speaker==0){
                        Row(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically,
                            modifier=Modifier.horizontalScroll(rememberScrollState())){
                            if(expanded)Tag(Original.language(turn.text),nameColor)
                            if(tag.isNotBlank())Tag(tag)
                            if(l.mixed||l.speaker==0)Tag("Check voice",colors.error)
                            if(expanded&&!raw&&turn.parts.any{j.originals.containsKey(it.id)})Tag("Revised")
                        }
                    }
                    if(e!=null&&Original.current(e)){
                        if(e.due.isNotBlank())Text("Due  ·  "+e.due,fontWeight=FontWeight.Medium)
                        if(j.task(e)){
                            Row(verticalAlignment=Alignment.CenterVertically){
                                Caption("Owner  ·  "+(if(j.singleView&&e.ownerId>0)j.speakerLabel(e.ownerId) else j.m.owner(e)).ifBlank{"Unassigned"},Modifier.weight(1f))
                                Checkbox(!j.pending(e),{v->d.edit(j){copy->copy.m.byLine(l.id)?.let{item->copy.mark(item,v)}}})
                            }
                        }
                    }
                    if(expanded){
                        for(part in turn.parts){
                            HorizontalDivider()
                            if(grouped&&wav)TextButton(onClick={d.play(j,part.start)}){Text("Play source")}
                            Caption("Source  ·  "+clock(part.start)+" – "+clock(part.end))
                            if(!raw&&(grouped||j.raw(part).text!=words))Text(j.raw(part).text)
                            if(!raw){
                                j.secondPass[part.start]?.takeIf{it!=words}?.let{Caption("Whisper Small  ·  Check against audio");Text(it)}
                                if(d.roman)j.romanPass[part.start]?.let{Caption("Hinglish model  ·  Check against audio");Text(it)}
                                Row(Modifier.horizontalScroll(rememberScrollState())){
                                    TextButton(onClick={selected=j.m.lines[part.id-1];dialog="edit"}){Text("Correct segment")}
                                    if(!j.singleView&&part==turn.first&&part.speaker>0)TextButton(onClick={selected=part;dialog="rename"}){Text("Rename voice")}
                                }
                            }
                        }
                        if(!raw&&e!=null&&e.evidence.size>1)e.evidence.filter{it!=l.id&&it in 1..j.m.lines.size}.forEach{id->
                            val other=j.m.lines[id-1]
                            Caption(clock(other.start)+"  "+other.text)
                        }
                    }
                }
            }
            if(tab=="Details")item{
                Panel{
                    Caption("Saved locally  ·  ${j.m.lines.size} segments")
                    if(j.failures>0||j.filtered>0)Caption("Some audio or analysis needs review. Check the transcript.")
                    if(j.finalMs>=0)Caption("Finishing time  ·  ${j.finalMs} ms   /   Peak sample  ·  ${j.peakMB} MiB")
                }
            }
        }
    }
    val close={dialog=""}
    val l=selected
    when(dialog){
        "One speaker"->Confirm(dialog,"Show all segments as Speaker 1? Exact keeps the original labels.","Use one speaker",close){
            exact=false;filter="";d.edit(j){it.setSingleView(true)}
        }
        "Restore speakers"->Confirm(dialog,"Show each segment’s previous speaker label?","Restore",close){
            filter="";d.edit(j){it.setSingleView(false)}
        }
        "rename"->if(l!=null)Write("Speaker name",j.m.speaker(l.speaker),45,close){name->d.edit(j){it.rename(l.speaker,name)}}
        "Edit title"->Write("Title",title,120,close){v->d.edit(j){it.edit(v,it.memo)}}
        "Personal memo"->Write("Personal memo",j.memo,8000,close){v->d.edit(j){it.edit(it.customTitle,v)}}
        "edit"->if(l!=null){
            var body by remember{mutableStateOf(l.text)}
            var voice by remember{mutableIntStateOf(l.speaker)}
            val choices=(j.m.lines.map{it.speaker}+0).distinct().sorted()
            AlertDialog(onDismissRequest=close,title={Text("Correct segment")},text={
                Column(Modifier.verticalScroll(rememberScrollState())){
                    OutlinedTextField(body,{if(it.length<=4096)body=it},maxLines=7)
                    if(!j.singleView)Caption("Speaker",Modifier.padding(top=14.dp))
                    if(!j.singleView)Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        (choices+((choices.maxOrNull()?:0)+1)).filter{it<=999}.forEach{id->
                            FilterChip(id==voice,{voice=id},{Text(j.m.speaker(id))})
                        }
                    }
                    TextButton(onClick={body=j.raw(l).text;if(!j.singleView)voice=j.raw(l).speaker}){Text("Restore original")}
                }
            },confirmButton={Button(enabled=body.isNotBlank(),onClick={close();d.edit(j){it.correct(it.m.lines[l.id-1],body,voice)}}){Text("Save")}},
                dismissButton={TextButton(onClick=close){Text("Cancel")}})
        }
        "Delete audio"->Confirm(dialog,"Permanently remove this audio file? The transcript will stay.","Delete",close){d.erase(j,true)}
        "Delete note"->Confirm(dialog,"Permanently delete this recording, transcript and notes from the device?","Delete",close){d.erase(j,false)}
        "Recover from audio"->Confirm(dialog,"Transcribe the saved audio again using automatic language detection. This creates a new note and keeps the original with its edits. Keep Lenscribe open.","Recover",close){
            if(d.ready)d.recover(j) else d.alert="Load speech models in Settings first."
        }
        "Copy","Share","Export text"->{
            val action=dialog
            Confirm(action,"Use the current $tab view? Text can leave Lenscribe through the clipboard, destination app or selected file provider. Audio is excluded.",action,close){
                val content=buildString{
                    appendLine(title);appendLine(tab)
                    if(tab=="Summary"&&j.memo.isNotBlank())appendLine(j.memo)
                    for(row in lines.orEmpty()){
                        appendLine("[${clock(row.first.start)}] ${if(raw)j.m.speaker(row.first.speaker) else j.speakerLabel(row.first.speaker)}  ·  ${spoken(row,raw,d.roman)}")
                    }
                }
                try{
                    when(action){
                        "Copy"->{
                            val clip=ClipData.newPlainText("Lenscribe",content)
                            if(Build.VERSION.SDK_INT>=33)clip.description.extras=android.os.PersistableBundle().apply{putBoolean("android.content.extra.IS_SENSITIVE",true)}
                            ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(clip)
                        }
                        "Share"->ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,content),"Share text"))
                        else->{d.prepareExport(content);output.launch("Lenscribe-${j.created}.txt")}
                    }
                }catch(_:Exception){d.alert="Unable to send the text. Try exporting a file."}
            }
        }
    }
}
