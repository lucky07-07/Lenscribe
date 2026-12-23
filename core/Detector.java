package in.brecall;

import java.util.Arrays;

/** Fixed 20 ms frames. Timeline always counts input samples, including silence. */
final class Detector {
    interface Sink {void take(float[] samples,long startMs,int voicedMs,boolean partial);}
    static final int FRAME=320;
    final Sink sink;
    private final short[] pre=new short[FRAME*11], audio=new short[FRAME*460];
    private int cursor,used,quiet,loud,voiced,nextPreview,buffered;
    private long frames,start;
    private double floor=.001;
    private float prev;
    volatile float meter;
    boolean streaming,hindiLed,routed;
    java.util.function.Predicate<short[]> voiceGate;
    Detector(Sink sink){this.sink=sink;}
    static double rms(short[] data){
        double energy=0;
        for(short x:data)energy+=(double)x*x;
        return Math.sqrt(energy/data.length)/32768;
    }
    // Explicit room check before a meeting. Never learn the floor from a
    // conversation, or constant high energy could erase a quiet participant.
    static double roomLevel(FrameReader reader){
        double[] levels=new double[40];
        short[] frame=new short[FRAME];
        for(int i=0;i<levels.length;i++){
            reader.fill(frame);
            levels[i]=rms(frame);
        }
        Arrays.fill(frame,(short)0);
        Arrays.sort(levels);
        return Math.max(.00018,Math.min(.03,levels[19]));
    }
    void calibrate(double level){
        if(frames!=0||!Double.isFinite(level)||level<=0)throw new IllegalArgumentException();
        floor=level;
    }
    void accept(short[] data,boolean preview,int maxFrames){
        double sum=0;
        float high=0;
        for(int i=0;i<FRAME;i++){
            float x=data[i]/32768f;
            sum+=x*x;
            high+=Math.abs(x-prev);
            prev=x;
        }
        double rms=Math.sqrt(sum/FRAME);
        meter=(float)Math.min(1,Math.sqrt(10*rms));
        // Keep the onset conservative relative to background. Retain softer
        // syllables once a turn starts without retriggering on every pause.
        double gate=used==0?Math.max(.00055,floor*2.45):Math.max(.00038,floor*1.75);
        boolean talk=rms>gate && high/FRAME>.000045;
        if(voiceGate!=null)talk=voiceGate.test(data)&&(talk||used>0);
        frames++;
        if(used==0){
            if(!talk)floor+=(Math.min(.03,rms)-floor)*(rms<floor?.12:.035);
            System.arraycopy(data,0,pre,cursor,FRAME);
            buffered=Math.min(pre.length/FRAME,buffered+1);
            cursor=(cursor+FRAME)%pre.length;
            loud=talk?loud+1:0;
            if(loud<3)return;
            // A partly filled ring must not shift timestamps into the prior turn.
            used=buffered*FRAME;
            int offset=(cursor+pre.length-used)%pre.length;
            int first=Math.min(used,pre.length-offset);
            System.arraycopy(pre,offset,audio,0,first);
            System.arraycopy(pre,0,audio,first,used-first);
            start=(frames-buffered)*20;
            voiced=3; quiet=0; nextPreview=routed?89:streaming?33:82;
        }else{
            System.arraycopy(data,0,audio,used,FRAME);
            used+=FRAME;
            if(talk){voiced++;quiet=0;} else quiet++;
        }
        // CTC loses context on brief mid-sentence pauses. Keep a hard cap
        // and still cut promptly on an ordinary end-of-turn pause.
        // One routed decoding stream per utterance. Brief pauses between words
        // in different languages should not cut off their acoustic context.
        boolean boundary=routed?quiet>=21:quiet>=16||(quiet>=(hindiLed?11:7)&&used>=FRAME*(hindiLed?240:145));
        if(boundary||used>=FRAME*Math.min(460,maxFrames)){
            flush();
        }else if(preview && voiced>=10 && used/FRAME>=nextPreview && quiet==0){
            emit(true);
            nextPreview=used/FRAME+(streaming?28:96);
        }
    }
    void flush(){
        if(used>0 && voiced>=10)emit(false);
        loud=used=voiced=cursor=quiet=buffered=0;
        Arrays.fill(pre,(short)0);
    }
    private void emit(boolean partial){
        int peak=1;
        for(int i=0;i<used;i++)peak=Math.max(peak,Math.abs((int)audio[i]));
        float gain=Math.min(8f,27000f/peak);
        float[] pcm=new float[used];
        for(int i=0;i<used;i++)pcm[i]=audio[i]*gain/32768f;
        sink.take(pcm,start,voiced*20,partial);
    }
}
