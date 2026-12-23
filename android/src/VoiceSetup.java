package in.brecall;

import java.util.*;

/** Foreground, explicit, single-participant sample. No PCM or vectors are written. */
final class VoiceSetup {
    private final List<String> labels=new ArrayList<>();
    private final List<float[]> seeds=new ArrayList<>();
    volatile boolean cancelled;
    volatile int frames;
    int size(){return seeds.size();}
    String participants(){return String.join("  ·  ",labels);}
    void forget(){
        for(float[] v:seeds)Arrays.fill(v,0);
        seeds.clear();labels.clear();
    }
    boolean used(String name){for(String s:labels)if(s.equalsIgnoreCase(name))return true;return false;}
    void add(String name,float[] x){
        if(x==null||cancelled||used(name))throw new IllegalArgumentException();
        for(float[] seed:seeds)if(Voices.cos(seed,x)>.72f)throw new IllegalArgumentException();
        seeds.add(x);labels.add(name);
    }
    void transfer(Session session){
        for(int i=0;i<seeds.size();i++){
            int id=session.voices.enroll(seeds.get(i));
            session.journal.rename(id,labels.get(i));
        }
        forget();
    }
    float[] collect(Engine engine,Microphone.Source input){
        short[] frame=new short[Detector.FRAME];
        float[] audio=new float[16000*6];
        int[] samples={0},voiced={0};
        Detector gate=new Detector((pcm,start,ms,partial)->{
            if(partial)return;
            int n=Math.min(pcm.length,audio.length-samples[0]);
            System.arraycopy(pcm,0,audio,samples[0],n);
            samples[0]+=n;voiced[0]+=ms;
        });
        try{
            if(cancelled)return null;
            try(Microphone mic=Microphone.open(engine.context,input)){
                for(int i=0;i<300&&!cancelled;i++){
                    mic.fill(frame);
                    gate.accept(frame,false,300);frames=i+1;
                }
            }
            gate.flush();
            int n=samples[0];
            if(cancelled||voiced[0]<2200||n<35200)return null;
            float[] a=Voices.unit(Engine.embed(engine.voice,audio,0,n/2));
            float[] b=Voices.unit(Engine.embed(engine.voice,audio,n/2,n/2));
            if(cancelled||Voices.cos(a,b)<.35f)return null;
            return Voices.unit(Engine.embed(engine.voice,audio,0,n));
        }finally{Arrays.fill(frame,(short)0);Arrays.fill(audio,0);}
    }
}
