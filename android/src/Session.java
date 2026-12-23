package in.brecall;
import android.os.Debug;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import java.util.*;
import java.util.concurrent.*;
import static in.brecall.Memory.*;

final class Session {
    private final Engine engine;
    final Journal journal;
    private final Memory m;
    final Detector detector;
    private final PowerManager power;
    final int language;
    final Microphone.Source input;
    volatile boolean paused,discard,keepAudio;
    java.io.File replayInput;
    final Map<Integer,float[]> undecided=new LinkedHashMap<>();
    volatile long captured,pausedMs;
    volatile boolean routed;
    synchronized void pause(boolean value){
        if(recording)paused=value;
    }
    void startFailed(String message){
        fail(message);journal.finish();done=true;
    }
    final Voices voices;
    // Set by the user before capture, never inferred from the transcript.
    boolean solo;
    volatile boolean recording=true,draining,done;
    volatile String partial="",stage="Starting microphone";
    volatile String activeRoute="";
    int reasonedBatches;
    volatile long begin,stop;
    private long cpuStart;
    private volatile boolean ended,asrDone;
    private volatile long lastSpeech;
    private long firstDraft=-1;
    interface Timing {void ready(long ms,boolean draft);}
    Timing timing;
    private final ArrayBlockingQueue<Clip> queue=new ArrayBlockingQueue<>(90);
    static class Clip {
        float[] pcm;long start;int voiced;boolean preview;
        Clip(float[] x,long s,int v,boolean p){pcm=x;start=s;voiced=v;preview=p;}
    }
    static long now(){return SystemClock.elapsedRealtime();}
    Session(Engine e,int language,float threshold,Microphone.Source input){
        this(e,language,threshold,Journal.start(e.context,e.profile+" · "+input.label),e.context.getSystemService(PowerManager.class),input);
    }
    Session(Engine e,int language,float threshold,Journal store,PowerManager monitor,Microphone.Source input){
        this.input=input;
        engine=e;this.language=language;voices=new Voices(threshold);
        e.cancelled=false;e.recording=true;e.backlog=0;
        power=monitor;
        journal=store;
        m=journal.m;
        detector=new Detector((pcm,start,voiced,preview)->{
            if(preview && (!queue.isEmpty()||engine.speaking||engine.hot))return;
            if(!preview)queue.removeIf(c->c.preview);
            if(!queue.offer(new Clip(pcm,start,voiced,preview))){
                fail("Speech backlog full. Recording stopped. Check the final turn.");
            }
            engine.backlog=queue.size();
            journal.maxQueue=Math.max(journal.maxQueue,queue.size());
        });
        if(e.gate!=0){
            Engine.detect(e.gate,null);
            detector.voiceGate=samples->Engine.detect(e.gate,samples);
        }
        detector.streaming=engine.stream!=0;
        detector.routed=engine.original;
        detector.hindiLed=engine.hinglish;
    }
    // Recovery does not enter capture(), request permissions or initialize a microphone.
    void replay(java.io.File audio,java.util.function.BooleanSupplier cancel){
        replayInput=audio;startWorkers();begin=now();
        try{
            AudioFile.frames(audio,frame->{
                while(recording&&queue.size()>4&&!cancel.getAsBoolean())SystemClock.sleep(30);
                if(!recording||cancel.getAsBoolean())return false;
                detector.accept(frame,false,engine.original?460:300);captured+=20;
                return journal.saved;
            });
            if(cancel.getAsBoolean())fail("Recovery interrupted. Original audio preserved.");
            else if(!journal.saved)fail("Storage full. Original audio preserved.");
        }catch(java.io.IOException|RuntimeException ex){fail("Could not read the retained recording.");}
        finally{
            end();finishInput();
            while(!done)SystemClock.sleep(100);
        }
    }
    void launch(){
        startWorkers();
        new Thread(this::capture,"capture").start();
    }
    void startWorkers(){
        cpuStart=Process.getElapsedCpuTime();
        new Thread(this::reason,"notes").start();
        new Thread(this::speech,"transcribe").start();
    }
    synchronized void end(){
        if(!recording)return;
        stop=now();draining=true;recording=false;engine.recording=false;
        stage="Finishing transcript";
    }
    void fail(String message){
        synchronized(m){if(journal.error.isEmpty())journal.error=message;}
        end();
    }
    void capture(){
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
        try(AudioFile audio=new AudioFile(journal.audio())){
            short[] frame=new short[Detector.FRAME];
            begin=now();
            while(recording){
                if(paused){long t=now();SystemClock.sleep(50);pausedMs+=now()-t;continue;}
                try(Microphone mic=Microphone.open(engine.context,input)){
                    while(recording&&!paused){
                        mic.fill(frame);
                        if(!recording||paused)break;
                        if(!routed){routed=true;stage="Listening";}
                        audio.append(frame);
                        acceptFrame(frame);
                        captured+=20;
                        if(!journal.saved)fail("Storage full. Check your saved transcript.");
                    }
                }
                routed=false;
                detector.flush();
                if(engine.gate!=0)Engine.detect(engine.gate,null);
                detector.meter=0;
            }
        }catch(java.io.IOException ex){fail("Audio storage interrupted. Check free space.");}
        catch(RuntimeException ex){fail("Microphone disconnected or unavailable. Select the phone microphone and try again.");}
        finally{finishInput();}
    }
    void acceptFrame(short[] frame){
        detector.accept(frame,!engine.hot&&(!engine.lowRam||engine.stream!=0)&&engine.backlog==0,engine.original?460:engine.hinglish?400:engine.backlog>1?320:engine.turbo?390:engine.stream==0?215:300);
    }
    void finishInput(){
        detector.flush();
        journal.duration=captured>0?captured:begin==0?0:Math.max(0,stop-begin);
        ended=true;
    }
    void speech(){
        try{
            while(!ended||!queue.isEmpty()){
                Clip c=queue.poll(100,TimeUnit.MILLISECONDS);
                if(c==null||discard&&engine.stream==0)continue;
                if(c.preview&&(!recording||!queue.isEmpty()))continue;
                engine.backlog=queue.size();engine.speaking=true;
                long t=now();
                if(!recording)stage="Finalizing transcription";
                Engine.Caption result=engine.stream!=0?engine.streaming(c.pcm,language,c.preview):engine.caption(c.pcm,language,!c.preview);
                if(result.selected!=null)activeRoute=result.selected.name();
                long duration=c.pcm.length/16;
                if(c.preview){
                    synchronized(m){journal.asrMs+=now()-t;}
                    if(!result.text.isEmpty()){
                        partial=result.text;
                        if(firstDraft!=c.start){
                            firstDraft=c.start;
                            synchronized(m){
                                long elapsed=Math.max(0,now()-begin-pausedMs-c.start);
                                journal.previewMs+=elapsed;journal.previews++;
                                if(timing!=null)timing.ready(elapsed,true);
                            }
                        }
                    }
                    engine.speaking=false;continue;
                }
                long decoded=now();
                if(!recording&&!solo)stage="Identifying speakers";
                Voices.Match match=solo?new Voices.Match(1,Float.NaN,false):engine.match(c.pcm,c.voiced,voices);
                long ready=now();
                float[] revisit=null;
                if(engine.original&&match.id==0&&!match.mixed&&c.voiced>=760&&undecided.size()<512)
                    revisit=Voices.unit(Engine.embed(engine.voice,c.pcm,0,c.pcm.length));
                synchronized(m){
                    journal.asrMs+=decoded-t;journal.audioMs+=duration;journal.voiceMs+=ready-decoded;
                    if(!result.text.isEmpty()){
                        if(revisit!=null)undecided.put(m.lines.size()+1,revisit);
                        journal.recognition(c.start,c.start+duration,match.id,result.text,match.mixed);
                        // Keep the exact source interval when several sentences share one ASR window.
                        String[] sentences=Topics.sentences(result.text);
                        for(String sentence:sentences)
                            journal.line(new Line(m.lines.size()+1,c.start,c.start+duration,match.id,
                                sentence,result.p,match.similarity,match.mixed));
                        journal.lagMs+=Math.max(0,ready-begin-pausedMs-c.start-duration);
                        if(timing!=null)timing.ready(Math.max(0,ready-begin-pausedMs-c.start),false);
                        lastSpeech=ready;
                    }else journal.filtered++;
                }
                partial="";engine.speaking=false;engine.backlog=queue.size();
            }
        }catch(Exception|LinkageError err){fail("Transcription interrupted. Some audio could not be processed.");}
        finally{engine.speaking=false;engine.backlog=0;partial="";asrDone=true;}
    }
    void sample(){
        int thermal=power==null?-1:power.getCurrentThermalStatus();
        engine.hot=thermal>=PowerManager.THERMAL_STATUS_MODERATE;
        journal.thermal=Math.max(journal.thermal,thermal);
        journal.peakMB=Math.max(journal.peakMB,(int)(Debug.getPss()/1024));
    }
    void reason(){
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
        long nextSample=0;
        try{
            if(engine.original){
                while(!asrDone||!ended){sample();SystemClock.sleep(300);}
                if(!discard){
                    stage="Checking speakers";
                    synchronized(m){
                        for(Map.Entry<Integer,float[]> x:undecided.entrySet()){
                            int id=voices.stable(x.getValue());
                            if(id>0&&x.getKey()<=m.lines.size()){
                                Line l=m.lines.get(x.getKey()-1);
                                if(l.speaker==0&&!l.mixed)journal.refineVoice(l,id);
                            }
                        }
                    }
                    undecided.clear();
                    engine.pauseStream();
                }
            }
            while(true){
                if(now()>=nextSample){sample();nextSample=now()+2500;}
                int from,to;String prompt;List<Line> snapshot;
                if(discard)break;
                boolean finished=asrDone;
                synchronized(m){
                    from=journal.processed+1;
                    int limit=journal.decodeMs>0&&journal.tokens*1000L/journal.decodeMs<8?9:6;
                    to=Math.min(m.lines.size(),from+limit-1);
                    if(finished&&to<from)break;
                    int n=to-from+1;
                    if(!finished&&(engine.backlog>0||engine.speaking||engine.hot||engine.lowRam||
                          (n<limit&&now()-lastSpeech<1600)))to=from-1;
                    int chars=0;
                    for(int i=from;i<=to;i++){
                        chars+=m.lines.get(i-1).text.length();
                        if(chars>660&&i>from){to=i-1;break;}
                    }
                    prompt=to<from||engine.gemma&&!engine.original?"":engine.prompt(m,from,to);
                    snapshot=to<from?Collections.emptyList():new ArrayList<>(m.lines.subList(from-1,to));
                }
                if(to<from){Thread.sleep(160);continue;}
                stage=recording?"Listening  ·  Updating notes":"Understanding multilingual conversation";
                int[] stats=new int[4];String result="";boolean failed=false;
                EnglishPass pass=null;
                try{
                    if(engine.original){
                        stage="Gemma · Finding decisions and tasks";
                        result=engine.classify(prompt,from,to,stats);
                        reasonedBatches++;
                    }else if(engine.gemma){
                        boolean full=!engine.lowRam&&!engine.hot&&engine.backlog==0;
                        boolean hasMixed=snapshot.stream().anyMatch(l->Minutes.mixed(l.text));
                        if(!recording&&hasMixed)stage="Generating English notes";
                        pass=engine.english(snapshot,full);
                        result=pass.labels;stats=pass.metrics;failed=pass.failed>0;
                    }else result=engine.classify(prompt,from,to,stats);
                }catch(IllegalStateException|LinkageError|OutOfMemoryError failure){
                    failed=true;
                    if(engine.original)synchronized(m){result=Minutes.factRows(m,from,to);}
                }
                if(!recording)stage="Extracting decisions and action items";
                synchronized(m){
                    if(pass!=null)for(Map.Entry<Integer,String> item:pass.values.entrySet())
                        journal.translate(item.getKey(),item.getValue());
                    journal.batch(from,to,result,stats,failed);
                }
                if(recording)stage="Listening";
            }
            if(!discard&&journal.batches>0){
                stage="Gemma · Choosing highlights";int[] metrics=new int[4];
                long started=now();
                try{
                    journal.summary=engine.summarize(m,metrics,journal.sources);
                    if(!journal.summary.isEmpty())journal.summaryMs=now()-started;
                    journal.update(metrics);
                }
                catch(IllegalStateException|LinkageError error){journal.failures++;}
            }
        }catch(Exception|LinkageError|OutOfMemoryError e){fail("Analysis interrupted. Review the saved transcript.");}
        finally{
            while(!asrDone||!ended)SystemClock.sleep(100);
            try{
                sample();
                journal.cpuMs=Process.getElapsedCpuTime()-cpuStart;
                stage="Saving meeting intelligence";
                if(!discard&&!engine.original)journal.prepare();
                journal.finalMs=Math.max(0,now()-stop);
                journal.finish();
                // Never release the recovery WAV before a durable, verified transcript.
                if(!discard&&!keepAudio&&journal.audio().exists()&&!journal.reviewNeeded()&&
                    !journal.audio().delete())journal.error="Audio retained. Remove it in Transcript.";
            }catch(RuntimeException|OutOfMemoryError problem){
                journal.saved=false;journal.error="Finalization failed. Reopen the partial meeting.";
            }finally{
                if(discard&&!journal.remove())journal.error="Could not fully delete the recording.";
                if(engine.original)engine.unloadPlanner();
                done=true;
            }
        }
    }
}

