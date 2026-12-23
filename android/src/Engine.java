package in.brecall;

import android.content.Context;
import android.os.*;
import java.io.*;
import java.util.*;
import java.security.MessageDigest;
import static java.nio.charset.StandardCharsets.UTF_8;
import static in.brecall.Memory.*;

final class Engine {
    static native long openGate(byte[] path);
    static native boolean detect(long handle,short[] frame);
    static native void closeGate(long handle);
    long gate;
    boolean original;
    private long hindiStream,englishStream,languageModel;
    private LanguageRouter.Route route;
    private int routedSamples;
    // Counters contain no speech. A segment gets one route and one finalization.
    final int[] routeCounts=new int[LanguageRouter.Route.values().length];
    int routedSegments,finishedSegments;
    long languageMs;
    static native long loadLanguage(byte[] path);
    static native void closeLanguage(long handle);
    static native float[] identify(long handle,float[] pcm,int from,int count);
    static native long openHindiFiles(byte[] model,byte[] tokens);
    interface ModelFile {byte[] path(String name)throws Exception;}
    private void openRoutes(ModelFile files)throws Exception{
        try{
            languageModel=loadLanguage(files.path("lang95.onnx"));
            hindiStream=openHindiFiles(files.path("phase3.onnx"),files.path("phase3.txt"));
            englishStream=openStreamingFiles(files.path("en-encoder.onnx"),files.path("en-decoder.onnx"),
                files.path("en-joiner.onnx"),files.path("en-tokens.txt"),2);
            if(languageModel==0||hindiStream==0||englishStream==0)throw new IOException("Missing speech route");
        }catch(Exception|LinkageError|OutOfMemoryError error){
            pauseStream();throw error;
        }
    }
    private byte[] privateFile(String name){return new File(context.getNoBackupFilesDir(),name).getAbsolutePath().getBytes(UTF_8);}
    String[] configuration;
    synchronized void unloadPlanner(){
        if(lm!=0)freeReason(lm);
        lm=0;plannerReady=false;
    }
    synchronized void resumeStream()throws Exception{
        if(!original||stream!=0)return;
        unloadPlanner();
        if(mappedReason)try(Assets models=mappedAssets()){models.openSpeechOnly(this);}
        else {
            stream=openStreaming(context.getNoBackupFilesDir().getAbsolutePath().getBytes(UTF_8),3);
            openRoutes(this::privateFile);
        }
        if(stream==0)throw new IllegalStateException("Speech unavailable");
    }
    synchronized void pauseStream(){
        if(stream!=0)closeStreaming(stream);
        if(hindiStream!=0)closeStreaming(hindiStream);
        if(englishStream!=0)closeStreaming(englishStream);
        if(languageModel!=0)closeLanguage(languageModel);
        stream=hindiStream=englishStream=languageModel=0;
        consumed=routedSamples=0;route=null;
    }
    static native long loadSpeech(byte[] path);
    static native long openStreaming(byte[] path,int workers);
    static native long openStreamingFiles(byte[] encoder,byte[] decoder,byte[] joiner,byte[] tokens,int workers);
    static native long openZip(byte[] dir);
    static native byte[] acceptStreaming(long handle,float[] audio,int language,boolean finish);
    static native void closeStreaming(long handle);
    static native long loadVoice(byte[] path);
    static native long loadReason(byte[] path);
    static native long loadReasonAsset(byte[] apk,long offset,long length);
    static native void freeSpeech(long handle);
    static native void freeVoice(long handle);
    static native void freeReason(long handle);
    private static native byte[] decode(long handle,float[] pcm,int lang,int threads,boolean full,float[] info);
    static native float[] embed(long handle,float[] pcm,int off,int len);
    private static native byte[] run(long handle,byte[] input,byte[] grammar,int cap,int[] stats,Engine priority);

    long asr,voice,lm,stream;
    final Context context;
    String instructions,grammar,summaryPrompt,profile="";
    volatile boolean cancelled,speaking,recording,hot,recovering;
    volatile String recoveryFile="";
    volatile int backlog;
    volatile String status="Preparing private models";
    volatile boolean ready;
    volatile long speechReadyMs,reasonReadyMs;
    volatile boolean plannerReady;
    private String reasonItem;
    private boolean mappedReason;
    private Assets mapped;
    Assets mappedAssets()throws IOException{
        if(mapped==null)mapped=new Assets(context);
        return mapped;
    }
    // The installed app and isolated replay share the same staged, read-only asset loader.
    void openPack(Assets source,String reason)throws Exception{
        mapped=source;reasonItem=reason;mappedReason=true;
        try(Assets models=mappedAssets()){
            models.openSpeech(this);
            gate=openGate(models.memory("silero.onnx"));
        }
        if(stream==0||voice==0||gate==0)throw new IllegalStateException("Invalid speech pack");
    }
    synchronized void ensurePlanner(){
        if(lm!=0){plannerReady=true;return;}
        if(!ready||reasonItem==null)throw new IllegalStateException("Model unavailable");
        long started=SystemClock.elapsedRealtime();
        try{
            if(mappedReason){
                try(Assets assets=mappedAssets()){lm=assets.openReason(reasonItem.split(" ")[0]);}
            }else lm=loadReason(install(reasonItem));
            if(lm==0)throw new IllegalStateException("Gemma unavailable");
            reasonReadyMs=SystemClock.elapsedRealtime()-started;
            plannerReady=true;status="Offline AI ready";
        }catch(Exception|LinkageError|OutOfMemoryError error){
            status="Speech ready · Retry English notes";
            throw new IllegalStateException("Could not open local model",error);
        }
    }
    boolean hasHinglish,hinglish,gemma,turbo,lowRam;
    Engine(Context c){context=c==null?null:c.getApplicationContext();}
    // Invoked via JNI between prefill batches and every generated token.
    public int threads(){return cancelled?0:(speaking||backlog>0||hot?1:recording?2:4);}
    private String asset(String name)throws IOException{
        try(InputStream in=context.getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[8192];
            for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);
            return new String(out.toByteArray(),UTF_8);
        }
    }
    private byte[] install(String item)throws Exception{
        String[] info=item.split(" ");
        File file=new File(context.getNoBackupFilesDir(),info[0]);
        if(file.length()!=Long.parseLong(info[1])){
            status="Installing "+info[0]+" locally";
            File tmp=new File(file+".tmp");
            MessageDigest sha=MessageDigest.getInstance("SHA-256");
            try(InputStream in=context.getAssets().open("models/"+info[0]);
                FileOutputStream out=new FileOutputStream(tmp)){
                byte[] buffer=new byte[1024*512];
                for(int n;(n=in.read(buffer))!=-1;){sha.update(buffer,0,n);out.write(buffer,0,n);}
                out.getFD().sync();
            }
            StringBuilder hex=new StringBuilder();
            for(byte b:sha.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
            if(!hex.toString().equals(info[2])||!tmp.renameTo(file))throw new IOException("Model integrity check failed");
        }
        return file.getAbsolutePath().getBytes(UTF_8);
    }
    synchronized void init()throws Exception{
        if(ready)return;
        long started=SystemClock.elapsedRealtime();
        System.loadLibrary("speech");
        System.loadLibrary("reason");
        String[] cfg=asset("profile").trim().split("\n");
        instructions=asset("events.txt"); grammar=asset("events.gbnf"); summaryPrompt=asset("summary.txt");
        configuration=cfg;
        original=Arrays.stream(cfg).anyMatch(row->row.startsWith("silero.onnx "));
        if(original)summaryPrompt=asset("original.txt");
        boolean online=cfg[0].startsWith("encoder.");
        gemma=cfg[2].startsWith("gemma.");
        turbo=cfg[0].startsWith("turbo.");
        android.app.ActivityManager am=context.getSystemService(android.app.ActivityManager.class);
        android.app.ActivityManager.MemoryInfo mem=new android.app.ActivityManager.MemoryInfo();
        am.getMemoryInfo(mem);
        lowRam=am.isLowRamDevice()||mem.totalMem<5500L*1024*1024||mem.availMem<1800L*1024*1024;
        String lmName=gemma?"Gemma 3 1B IT · Q4_0":cfg[2].startsWith("q15")?"Qwen 1.5B":"Qwen 0.5B";
        profile=(turbo?"Whisper Large v3 Turbo · Q5_0":online?"Nemotron 3.5":cfg[0].split(" ")[0])+" · CAM++ · "+lmName;
        reasonItem=cfg[2];mappedReason=(online&&(cfg.length==6||original)||turbo)&&Build.VERSION.SDK_INT>=31;
        if(mappedReason&&original){
            openPack(mappedAssets(),cfg[2]);
        }else if(mappedReason){
            status="Loading speech and voices";
            try(Assets models=mappedAssets()){
                if(turbo){
                    try{asr=loadSpeech(models.memory("turbo.bin"));}finally{models.release();}
                    try{voice=loadVoice(models.memory("camp.onnx"));}finally{models.release();}
                }else models.openSpeech(this);
            }
        }else{
            byte[] a=install(cfg[0]),v=install(cfg[1]);
            for(int i=3;i<cfg.length;i++)if(!cfg[i].contains(".bin "))install(cfg[i]);
            hasHinglish=online&&Arrays.stream(cfg).anyMatch(row->row.startsWith("phase3.onnx "));
            status="Loading speech and voices";
            if(online)stream=openStreaming(context.getNoBackupFilesDir().getAbsolutePath().getBytes(UTF_8),3);
            else asr=loadSpeech(a);
            voice=loadVoice(v);

        }
        if((stream==0&&asr==0)||voice==0)throw new IllegalStateException("Speech unavailable");
        if(original){
            profile="Hindi Zipformer · English Zipformer · Hinglish Nemotron · Gemma 3";
            if(!mappedReason)openRoutes(this::privateFile);
            if(!mappedReason)for(String row:cfg)if(row.startsWith("silero.onnx "))gate=openGate(install(row));
            if(gate==0)throw new IllegalStateException("Detector unavailable");
        }
        speechReadyMs=SystemClock.elapsedRealtime()-started;
        status=original?"Offline speech ready":lowRam?"Speech ready · Gemma on demand":"Speech ready · Preparing Gemma";
        ready=true;
    }
    // Filename-based sherpa keeps its own initialized sessions. Feed it
    // short-lived RAM files, then close every descriptor before loading the planner.
    static final class Assets implements Closeable {
        static final String[] LEGACY={"encoder.int8.onnx","decoder.int8.onnx","joiner.int8.onnx",
            "tokens.txt","camp.onnx","phase3.onnx","phase3.txt","q05.gguf","q15.gguf","q05q5.gguf","q15q5.gguf"};
        final String apk;
        interface Source { android.content.res.AssetFileDescriptor open(String path)throws IOException; }
        final Source source;
        final List<ParcelFileDescriptor> tmp=new ArrayList<>();
        Assets(Context context)throws IOException{
            this(context.getApplicationInfo().sourceDir,context.getAssets()::openFd);
        }
        Assets(String path,Source open){
            apk=path;
            source=open;
        }
        long openReason(String name)throws IOException{
            try(android.content.res.AssetFileDescriptor model=source.open("models/"+name)){
                return loadReasonAsset(apk.getBytes(UTF_8),model.getStartOffset(),model.getLength());
            }
        }
        byte[] memory(String name)throws Exception{
            FileDescriptor fd=android.system.Os.memfd_create(name,android.system.OsConstants.MFD_CLOEXEC);
            ParcelFileDescriptor hold;
            try{hold=ParcelFileDescriptor.dup(fd);}
            finally{android.system.Os.close(fd);}
            tmp.add(hold);
            try(android.content.res.AssetFileDescriptor model=source.open("models/"+name)){
                long left=model.getLength();
                if(left<=0)throw new IOException("Missing speech model");
                android.system.Int64Ref pos=new android.system.Int64Ref(model.getStartOffset());
                while(left>0){
                    long n=android.system.Os.sendfile(hold.getFileDescriptor(),model.getFileDescriptor(),pos,left);
                    if(n<=0)throw new IOException("Model copy failed");
                    left-=n;
                }
            }
            return ("/proc/self/fd/"+hold.getFd()).getBytes(UTF_8);
        }
        void openSpeechOnly(Engine e)throws Exception{
            try{
                e.stream=openStreamingFiles(memory("encoder.int8.onnx"),memory("decoder.int8.onnx"),
                    memory("joiner.int8.onnx"),memory("tokens.txt"),3);
            }finally{release();}
            if(e.original)try{e.openRoutes(this::memory);}finally{release();}
        }
        void openSpeech(Engine e)throws Exception{
            openSpeechOnly(e);
            try{e.voice=loadVoice(memory("camp.onnx"));}
            finally{release();}
        }
        void release(){
            for(ParcelFileDescriptor p:tmp)try{p.close();}catch(IOException ignored){}
            tmp.clear();
        }
        public void close(){release();}
    }
    // Called on the loader thread while Start and Voice setup are disabled.
    // Keep the old recognizer until the replacement opens successfully.
    synchronized void switchSpeech(boolean hindiLed,byte[] dir){
        if(stream==0||recording||speaking||consumed!=0)throw new IllegalStateException("Speech busy");
        if(hinglish==hindiLed)return;
        long replacement=hindiLed?openZip(dir):openStreaming(dir,3);
        if(replacement==0)throw new IllegalStateException("Speech model unavailable");
        closeStreaming(stream);
        stream=replacement;
        hinglish=hindiLed;
        profile=(hinglish?"Zipformer Phase 3":"Nemotron 3.5")+profile.substring(profile.indexOf(" · "));
    }
    synchronized void close(){
        ready=false;plannerReady=false;mapped=null;
        if(gate!=0)closeGate(gate);
        gate=0;
        if(asr!=0)freeSpeech(asr);
        pauseStream();
        if(voice!=0)freeVoice(voice);
        if(lm!=0)freeReason(lm);
        asr=voice=lm=0;
    }
    static class Caption {
        String text;float p;float silence;
        LanguageRouter.Route selected;
        final int detectedLanguage; // whisper_full_lang_id, -1 for streaming
        Caption(byte[] b,float[] q){
            text=new String(b,UTF_8).trim().replaceAll("\\s+"," ");
            p=q[0];silence=q[1];detectedLanguage=(int)q[2];
            if(text.length()>16&&text.matches("(?isu).*(.{2,16})\\1{7,}.*"))text="";
            if(silence>.72f&&p<.65f || text.matches("(?iu)\\s*[\\[(].*[\\])]\\s*")||
               text.matches("(?iu)^(.{3,32})\\1{3,}.*"))text="";
        }
    }
    Caption caption(float[] pcm,int language,boolean full){
        float[] q=new float[3];
        return new Caption(decode(asr,pcm,language,hot||lowRam?2:4,full,q),q);
    }
    private int consumed;
    Caption streaming(float[] audio,int language,boolean preview){
        if(!original){
            float[] tail=Arrays.copyOfRange(audio,consumed,audio.length);
            byte[] text=acceptStreaming(stream,tail,hinglish?0:language,!preview);
            consumed=preview?audio.length:0;
            return new Caption(text,new float[]{Float.NaN,0,-1});
        }
        if(route==null){
            if(preview&&audio.length<LanguageRouter.WINDOW)
                return new Caption(new byte[0],new float[]{Float.NaN,0,-1});
            long start=SystemClock.elapsedRealtime();
            int length=Math.min(audio.length,LanguageRouter.WINDOW);
            float[] first=length>=LanguageRouter.FIRST?identify(languageModel,audio,0,LanguageRouter.FIRST):null;
            float[] whole=length>=LanguageRouter.FIRST+3200?identify(languageModel,audio,0,length):null;
            route=LanguageRouter.choose(first,whole);
            languageMs+=SystemClock.elapsedRealtime()-start;
            routeCounts[route.ordinal()]++;routedSegments++;
        }
        long handle=route==LanguageRouter.Route.ENGLISH?englishStream:
            route==LanguageRouter.Route.HINDI?hindiStream:stream;
        if(handle==0||routedSamples>audio.length)throw new IllegalStateException("Invalid speech stream");
        // Cumulative previews feed only new samples into the selected decoder.
        // Quiet context at the two ends never changes recorded PCM or timestamps.
        boolean mixed=route==LanguageRouter.Route.HINGLISH;
        int lead=route!=LanguageRouter.Route.HINDI&&routedSamples==0?4800:0;
        int end=mixed&&!preview?6400:0;
        float[] chunk=new float[lead+audio.length-routedSamples+end];
        System.arraycopy(audio,routedSamples,chunk,lead,audio.length-routedSamples);
        byte[] text=acceptStreaming(handle,chunk,0,!preview);
        Caption out=new Caption(text,new float[]{Float.NaN,0,-1});
        out.selected=route;
        if(preview)routedSamples=audio.length;
        else {routedSamples=0;finishedSegments++;route=null;}
        return out;
    }
    Voices.Match match(float[] samples,int voicedMs,Voices clusters){
        int n=samples.length;
        boolean mixed=false;
        if(voicedMs>=2400&&n>=44800&&backlog<2){
            int span=Math.min(28800,n/2);
            float[] a=Voices.unit(embed(voice,samples,0,span));
            float[] b=Voices.unit(embed(voice,samples,n-span,span));
            mixed=clusters.transition(a,b);
        }
        return clusters.assign(mixed||voicedMs<480?null:embed(voice,samples,0,n),voicedMs,mixed);
    }
    synchronized String generate(String system,String data,String rules,int cap,int[] stats){
        if(!ready)throw new IllegalStateException("Model unavailable");
        ensurePlanner();
        String input=gemma?"<bos><start_of_turn>user\n"+system.trim()+"\n\n"+data.trim()+"<end_of_turn>\n<start_of_turn>model\n":"<|im_start|>system\n"+system+"<|im_end|>\n<|im_start|>user\n"+
            data+"<|im_end|>\n<|im_start|>assistant\n";
        return new String(run(lm,input.getBytes(UTF_8),rules.getBytes(UTF_8),cap,stats,this),UTF_8).trim();
    }
    String classify(String input,int from,int to,int[] stats){
        StringBuilder rules=new StringBuilder("root ::= label");
        for(int i=from;i<to;i++)rules.append(" \"\\n\" label");
        rules.append('\n').append(grammar);
        String[] tags=generate(instructions,input,rules.toString(),(to-from+1)*7+2,stats).split("\n");
        if(tags.length!=to-from+1)throw new IllegalStateException("Incomplete classification");
        StringBuilder rows=new StringBuilder();
        for(int i=0;i<tags.length;i++){
            if(tags[i].equals("SKIP"))continue;
            rows.append(from+i).append('|').append(tags[i]).append("|0|-|-|-\n");
        }
        return rows.length()==0?"NONE":rows.toString();
    }
    String prompt(Memory m,int from,int to){
        StringBuilder b=new StringBuilder("Prior context only:\n");
        for(Event e:m.graph.recent(3)){
            b.append(e.evidence.get(0)).append(' ').append(e.state).append(' ').append(clip(safe(e.task),64)).append('\n');
        }
        b.append("NEW speech:\n");
        for(int i=from;i<=to;i++){
            Line l=m.lines.get(i-1);
            b.append(i).append(" S").append(l.speaker).append(": ").append(clip(safe(l.text),240)).append('\n');
        }
        return b.toString();
    }
    // Only copies of immutable lines cross the inference boundary.
    EnglishPass english(List<Line> chunk,boolean force){
        EnglishPass pass=new EnglishPass();
        pass.run(chunk,this::generate,force);
        return pass;
    }
    // The model ranks outcomes within each group. Only source-bound choices can be rendered.
    String summarize(Memory m,int[] stats,List<Integer> sources){
        Briefing brief;
        synchronized(m){brief=new Briefing(m);}
        if(brief.groups.isEmpty())return "";
        return brief.render(generate(summaryPrompt,brief.input.toString(),brief.rules+"\n",16,stats),sources);
    }
}
