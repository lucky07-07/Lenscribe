package in.brecall;

/** 1500 Hz tone in a 20 ms, 16 kHz frame. Ignore speech until the test marker. */
final class SyncTone {
    static boolean detect(short[] pcm){
        double energy=0,sin=0,cos=0;
        for(int i=0;i<pcm.length;i++){
            double phase=2*Math.PI*1500*i/16000;
            energy+=(double)pcm[i]*pcm[i];
            sin+=pcm[i]*Math.sin(phase);cos+=pcm[i]*Math.cos(phase);
        }
        return energy>64*pcm.length&&2*(sin*sin+cos*cos)>.52*energy*pcm.length;
    }
}
