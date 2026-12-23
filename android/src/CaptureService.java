package in.brecall;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;

/** One user-initiated recording per process. Never restart a microphone after process death. */
public final class CaptureService extends Service {
    private static final String CHANNEL="capture";
    private static final int ID=41;
    static volatile Session current;
    static Engine shared;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private Session running;
    private String displayed="";
    public IBinder onBind(Intent intent){return null;}

    private PendingIntent control(String command){
        Intent action=new Intent(this,CaptureService.class).setAction(command)
            .putExtra("session",running.journal.created);
        return PendingIntent.getService(this,command.hashCode(),action,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification notice(String state){
        Notification.Builder b=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Lenscribe  ·  "+state)
            .setContentText(running.input.label+"  ·  On device")
            .setOnlyAlertOnce(true).setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(PendingIntent.getActivity(this,0,
                getPackageManager().getLaunchIntentForPackage(getPackageName()).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE));
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        if(running.recording){
            String action=running.paused?"Resume":"Pause";
            b.addAction(new Notification.Action.Builder(null,action,control(action)).build());
            b.addAction(new Notification.Action.Builder(null,"Finish",control("Finish")).build());
        }
        return b.build();
    }
    public int onStartCommand(Intent intent,int flags,int id){
        Session next=current;
        if(next==null||next.done||intent==null){stopSelf();return START_NOT_STICKY;}
        if(intent.getLongExtra("session",-1)!=next.journal.created)return START_NOT_STICKY;
        String command=intent.getAction();
        if(running!=next){
            if(!"Start".equals(command)){stopSelf();return START_NOT_STICKY;}
            running=next;
            try{
                NotificationManager nm=getSystemService(NotificationManager.class);
                nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Voice recording",NotificationManager.IMPORTANCE_LOW));
                if(!nm.areNotificationsEnabled()||nm.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE)
                    throw new IllegalStateException("Hidden notification");
                startForeground(ID,notice("Starting"),ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
                next.launch();
            }catch(RuntimeException ex){
                next.startFailed("Allow recording notifications and microphone access in Settings.");
                stopSelf();
                return START_NOT_STICKY;
            }
        }else if("Finish".equals(command))running.end();
        else if("Pause".equals(command)||"Resume".equals(command))running.pause("Pause".equals(command));
        ui.removeCallbacksAndMessages(null);
        update();
        return START_NOT_STICKY;
    }
    void update(){
        if(running.done){stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();return;}
        String state=!running.recording?"Saving notes":running.paused?"Paused":"Recording";
        if(!displayed.equals(state)){
            displayed=state;
            getSystemService(NotificationManager.class).notify(ID,notice(state));
        }
        ui.postDelayed(this::update,350);
    }
    public void onDestroy(){
        ui.removeCallbacksAndMessages(null);
        if(running!=null&&running.recording)running.fail("Recording service stopped. Review the last turn.");
        super.onDestroy();
    }
}
