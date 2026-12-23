package in.brecall;

import android.content.Context;
import android.media.*;
import java.util.*;

/** Same local, consented audio path for enrollment and meetings. */
final class Microphone implements FrameReader,AutoCloseable {
    static final class Source {
        final int type,id;
        final String label;
        private Source(int type,int id,String label){this.type=type;this.id=id;this.label=label;}
        boolean wireless(){return type==AudioDeviceInfo.TYPE_BLUETOOTH_SCO||type==AudioDeviceInfo.TYPE_BLE_HEADSET;}
        boolean matches(AudioDeviceInfo d){
            return d!=null&&d.isSource()&&d.getType()==type&&(this==PHONE||d.getId()==id);
        }
    }
    static final Source PHONE=new Source(AudioDeviceInfo.TYPE_BUILTIN_MIC,-1,"Phone microphone");
    static AudioDeviceInfo[] inputs(Context context){
        return context.getSystemService(AudioManager.class).getDevices(AudioManager.GET_DEVICES_INPUTS);
    }
    static List<Source> choices(Context context){
        List<Source> choices=new ArrayList<>();
        choices.add(PHONE);
        for(AudioDeviceInfo device:inputs(context)){
            int type=device.getType();
            if(!device.isSource())continue;
            String name;
            if(type==AudioDeviceInfo.TYPE_WIRED_HEADSET)name="Wired headset";
            else if(type==AudioDeviceInfo.TYPE_USB_DEVICE||type==AudioDeviceInfo.TYPE_USB_HEADSET)name="USB input";
            else if(android.os.Build.VERSION.SDK_INT>=31&&
                (type==AudioDeviceInfo.TYPE_BLUETOOTH_SCO||type==AudioDeviceInfo.TYPE_BLE_HEADSET))
                name=type==AudioDeviceInfo.TYPE_BLUETOOTH_SCO?"Bluetooth headset":"Bluetooth LE";
            else continue;
            choices.add(new Source(type,device.getId(),name+" "+choices.size()));
        }
        return choices;
    }
    private AudioManager manager;
    private int previousMode;
    private void bluetooth(Context context,AudioDeviceInfo target){
        if(android.os.Build.VERSION.SDK_INT<31)throw new IllegalStateException("Android 12 required");
        AudioManager audio=context.getSystemService(AudioManager.class);
        List<AudioDeviceInfo> options=new ArrayList<>();
        for(AudioDeviceInfo d:audio.getAvailableCommunicationDevices())if(d.getType()==target.getType())options.add(d);
        AudioDeviceInfo route=options.size()==1?options.get(0):null;
        for(AudioDeviceInfo d:options)if(!target.getAddress().isEmpty()&&target.getAddress().equals(d.getAddress()))route=d;
        if(route==null)throw new IllegalStateException("No unambiguous Bluetooth route");
        previousMode=audio.getMode();
        if(previousMode!=AudioManager.MODE_NORMAL)throw new IllegalStateException("Call in progress");
        manager=audio;
        audio.setMode(AudioManager.MODE_IN_COMMUNICATION);
        if(!audio.setCommunicationDevice(route))throw new IllegalStateException("Route unavailable");
        for(int i=0;i<40;i++){
            AudioDeviceInfo current=audio.getCommunicationDevice();
            if(current!=null&&current.getId()==route.getId())return;
            android.os.SystemClock.sleep(50);
        }
        throw new IllegalStateException("Bluetooth route timed out");
    }
    private final Source source;
    private final AudioRecord recorder;
    private volatile boolean checkRoute=true;
    private final AudioRouting.OnRoutingChangedListener changed=router->checkRoute=true;
    private Microphone(AudioRecord recorder,Source source){this.recorder=recorder;this.source=source;}

    static Microphone open(Context context,Source source){
        AudioDeviceInfo target=null;
        for(AudioDeviceInfo d:inputs(context))if(source.matches(d)){target=d;break;}
        if(target==null)throw new IllegalStateException("Input unavailable");
        int channel=AudioFormat.CHANNEL_IN_MONO,pcm=AudioFormat.ENCODING_PCM_16BIT;
        int min=AudioRecord.getMinBufferSize(16000,channel,pcm);
        if(min<=0)throw new IllegalStateException("Unsupported audio format");
        AudioRecord record=new AudioRecord(source.wireless()?MediaRecorder.AudioSource.VOICE_COMMUNICATION:MediaRecorder.AudioSource.VOICE_RECOGNITION,
            16000,channel,pcm,Math.max(64000,3*min));
        Microphone mic=new Microphone(record,source);
        try{
            if(record.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException("Audio unavailable");
            if(source.wireless())mic.bluetooth(context,target);
            if(!record.setPreferredDevice(target)&&source!=PHONE)throw new IllegalStateException("Route refused");
            record.addOnRoutingChangedListener(mic.changed,new android.os.Handler(context.getMainLooper()));
            record.startRecording();
            if(record.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Microphone did not start");
            return mic;
        }catch(RuntimeException ex){mic.close();throw ex;}
    }
    public int read(short[] target,int offset,int length){
        int n=recorder.read(target,offset,length,AudioRecord.READ_BLOCKING);
        // The preferred device is a request. Check the active route after capture starts.
        if(checkRoute){
            checkRoute=false;
            if(!source.matches(recorder.getRoutedDevice()))throw new IllegalStateException("Audio route changed");
        }
        return n;
    }
    public void close(){
        try{
            recorder.removeOnRoutingChangedListener(changed);
            if(recorder.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING)recorder.stop();
        }finally{
            recorder.release();
            if(manager!=null&&android.os.Build.VERSION.SDK_INT>=31){
                try{manager.clearCommunicationDevice();}finally{manager.setMode(previousMode);}
            }
        }
    }
}
