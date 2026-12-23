package in.brecall;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.time.LocalDate;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Public and synthesized development audio only. Never starts the recording service or a microphone. */
public final class Panel40 {
    static long now(){return SystemClock.elapsedRealtime();}
    static String read(String path)throws IOException{return new String(Files.readAllBytes(Paths.get(path)),UTF_8);}
    public static void main(String[] args)throws Exception{
        try{check(args[0],args.length>1?args[1]:"full");}catch(Throwable t){t.printStackTrace(System.out);System.exit(1);}
    }
    static void check(String apk,String mode)throws Exception{
        for(String lib:new String[]{"onnxruntime","sherpa-onnx-c-api","speech","reason"})
            System.load(new File("lib"+lib+".so").getAbsolutePath());
        Engine e=new Engine(null);
        e.gemma=e.original=true;
        e.instructions=read("events.txt");e.grammar=read("events.gbnf");
        e.summaryPrompt=read("original.txt");
        Map<String,long[]> positions=new HashMap<>();
        for(String line:read("ranges.txt").split("\\n")){
            String[] parts=line.trim().split(" ");
            positions.put(parts[0],new long[]{Long.parseLong(parts[1]),Long.parseLong(parts[2])});
        }
        long start=now();
        try(Engine.Assets assets=new Engine.Assets(apk,p->{
            long[] pos=positions.get(p.substring("models/".length()));
            return new android.content.res.AssetFileDescriptor(ParcelFileDescriptor.open(
                new File(apk),ParcelFileDescriptor.MODE_READ_ONLY),pos[0],pos[1]);
        })){
            e.openPack(assets,"gemma.gguf");e.ready=true;
        }
        System.out.println("Streaming models loaded ms="+(now()-start));
        run(e,mode.equals("mixed"),new File("group.wav"),1);
        if(mode.equals("default")){
            run(e,true,new File("mixed.wav"),2);
            run(e,false,new File("solo.wav"),3);
        }
        e.close();
        System.out.println("PASS recovery and staged model reload");
    }
    static void run(Engine e,boolean mixed,File file,int id)throws Exception{
        int before=e.routedSegments;
        int[] routes=e.routeCounts.clone();
        long routing=e.languageMs;
        Journal j=new Journal(new File(id+".synthetic"),id,LocalDate.now());
        j.write("header",j.m.date.toString(),"Offline synthetic group");
        Session s=new Session(e,0,.70f,j,null,Microphone.PHONE);
        s.solo=id==3;
        if(s.solo)System.out.println("Solo replay");
        s.timing=(ms,draft)->{
            if(!draft)System.out.println("Route @"+j.recognized.get(j.recognized.size()-1).start+" "+s.activeRoute);
        };
        long begin=now();
        if(mixed)paced(s,file);
        else s.replay(file,()->false);
        Journal r=Journal.read(j.file);
        System.out.println("Recovery ms="+(now()-begin)+" audioMs="+j.duration+" segments="+j.m.lines.size()+
            " restored="+r.m.lines.size()+" windows="+r.originalSpeech().size()+" ASRms="+j.asrMs+" embeddingMs="+j.voiceMs+
            " GemmaMs="+(j.prefillMs+j.decodeMs)+" summaryMs="+j.summaryMs+" postStopMs="+j.finalMs+
            " maxQueue="+j.maxQueue+" sampledPSSMiB="+j.peakMB+" failures="+j.failures+" errors="+j.error);
        int total=e.routedSegments-before;
        System.out.println("Routes hi="+(e.routeCounts[0]-routes[0])+" en="+(e.routeCounts[1]-routes[1])+
            " mix="+(e.routeCounts[2]-routes[2])+" selected="+total+" finished="+(e.finishedSegments-before)+
            " filtered="+j.filtered+" LIDms="+(e.languageMs-routing)+" Gemma batches="+s.reasonedBatches+"/"+j.batches);
        if(total!=j.recognized.size()+j.filtered||e.finishedSegments!=e.routedSegments||
            !r.secondPass.isEmpty()||!r.romanPass.isEmpty())throw new AssertionError("Routing count or extra pass");
        if(s.reasonedBatches==0||s.reasonedBatches!=j.batches)throw new AssertionError("Reasoning failed");
        if(s.solo){
            if(r.m.lines.size()<3||r.voices()!=1||r.m.lines.stream().anyMatch(l->l.speaker!=1||l.mixed)||
                r.originalSpeech().stream().anyMatch(l->l.speaker!=1)||s.voices.size()!=0)
                throw new AssertionError("Solo speaker assignment failed");
            System.out.println("PASS solo speaker over "+r.m.lines.size()+" segments without clustering");
        }
        System.out.println("Citations="+r.sources+" supported="+new Briefing(r.m).supports(r.summary,r.sources));
        for(Memory.Line l:r.m.lines){
            System.out.println("Synthetic "+l.id+" @"+l.start+" S"+l.speaker+" "+l.text);
            System.out.println("Original-language view "+Original.language(l.text)+" "+Original.natural(l.text));
        }
        if(mixed){
            for(Transcript.Turn turn:Transcript.turns(r.m.lines,true))
                System.out.println("Saved turn "+r.m.speaker(turn.first.speaker)+" | "+Original.natural(turn.text));
            System.out.println("Exact intervals="+r.originalSpeech().size());
        }
        if(r.m.lines.isEmpty()||r.m.lines.size()!=j.m.lines.size()||!j.error.isEmpty())throw new AssertionError("Replay failed");
        e.resumeStream();
        if(e.stream==0||e.asr!=0||e.lm!=0)throw new AssertionError("Model release failed");
    }
    // Feed real-time PCM to the production queue without starting capture or
    // touching the app library. Keep only synthetic recognition in test output.
    static void paced(Session s,File input)throws Exception{
        s.replayInput=input;
        s.timing=(ms,draft)->{
            if(!draft){
                List<Memory.Line> lines=new ArrayList<>();
                System.out.println("Mixed route "+s.activeRoute);
                lines.addAll(s.journal.m.lines);
                for(Transcript.Turn turn:Transcript.turns(lines,true))
                    System.out.println("Live turn "+s.journal.m.speaker(turn.first.speaker)+" | "+Original.natural(turn.text));
            }
        };
        s.begin=now();s.startWorkers();
        try{
            AudioFile.frames(input,frame->{
                long delay=s.begin+s.captured-now();
                if(delay>0)SystemClock.sleep(delay);
                s.acceptFrame(frame);s.captured+=20;
                return s.recording;
            });
        }finally{
            s.end();s.finishInput();
            while(!s.done)SystemClock.sleep(100);
        }
        System.out.println("Nonempty previews="+s.journal.previews);
    }
}
