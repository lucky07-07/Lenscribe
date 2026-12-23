package in.brecall;

/** Fill exactly one detector frame. Never reuse a partial frame on read failure. */
interface FrameReader {
    int read(short[] target,int offset,int length);
    default void fill(short[] frame){
        int used=0;
        while(used<frame.length){
            int n=read(frame,used,frame.length-used);
            if(n<=0||n>frame.length-used)throw new IllegalStateException("Audio input interrupted");
            used+=n;
        }
    }
}
