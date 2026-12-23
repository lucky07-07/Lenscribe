package in.brecall;

import java.io.*;
import java.nio.*;

/** App-private PCM. Rebuild the header from the file length after an interruption. */
final class AudioFile implements AutoCloseable {
    final RandomAccessFile file;
    private final ByteBuffer buf=ByteBuffer.allocate(Detector.FRAME*2).order(ByteOrder.LITTLE_ENDIAN);
    AudioFile(File path)throws IOException{
        file=new RandomAccessFile(path,"rw");
        file.seek(44);
    }
    void append(short[] frame)throws IOException{
        buf.clear();
        buf.asShortBuffer().put(frame);
        file.write(buf.array());
    }
    static void header(RandomAccessFile f)throws IOException{
        int size=(int)Math.max(0,f.length()-44);
        ByteBuffer b=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x46464952).putInt(36+size).putInt(0x45564157).putInt(0x20746d66)
         .putInt(16).putShort((short)1).putShort((short)1).putInt(16000).putInt(32000)
         .putShort((short)2).putShort((short)16).putInt(0x61746164).putInt(size);
        f.seek(0);f.write(b.array());
    }
    // A power interruption may leave stale RIFF sizes. Only accept our own private PCM layout.
    static long frames(File source,java.util.function.Predicate<short[]> consume)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(source)))){
            long count=Math.max(0,source.length()-44)/(Detector.FRAME*2),used=0;
            if(in.skipBytes(44)!=44||count==0)throw new IOException("Empty audio");
            byte[] raw=new byte[Detector.FRAME*2];short[] samples=new short[Detector.FRAME];
            ShortBuffer view=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            while(used<count){
                in.readFully(raw);view.position(0);view.get(samples);
                if(!consume.test(samples))break;
                used++;
            }
            return used;
        }
    }
    public void close()throws IOException{
        try{header(file);file.getFD().sync();}finally{file.close();}
    }
}
