package app.tagfinder.ap864097;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.media.*;
import android.os.*;
import java.util.*;

final class Alerts {
    static final String STATUS="monitorStatus", LOSS="separation", PHONE="findPhone";
    static final int RUNNING=310, FINDING=311, LOST=312;
    private final Context app;
    private final NotificationManager nm;
    private final TagStore store;
    private final Handler h=new Handler(Looper.getMainLooper());
    private Ringtone ringtone;
    private Vibrator vibrator;
    private String calling;
    private Runnable onChange;
    Alerts(Context c,TagStore s){
        app=c.getApplicationContext();nm=app.getSystemService(NotificationManager.class);
        store=s;channels();
    }
    private String t(String de,String en){return store.de()?de:en;}
    void channels(){
        NotificationChannel channel=new NotificationChannel(STATUS,t("Aktiver Schutz","Active monitoring"),NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null,null);channel.setShowBadge(false);
        nm.createNotificationChannel(channel);
        NotificationChannel alarm=new NotificationChannel(LOSS,t("Trennungswarnung","Separation alerts"),NotificationManager.IMPORTANCE_HIGH);
        alarm.enableVibration(true);
        alarm.setDescription(t("Wenn die Verbindung zum Tag abbricht.","When a tag loses its connection."));
        nm.createNotificationChannel(alarm);
        NotificationChannel phone=new NotificationChannel(PHONE,t("Handy finden","Find my phone"),NotificationManager.IMPORTANCE_HIGH);
        phone.setSound(null,null);phone.setShowBadge(false);nm.createNotificationChannel(phone);
    }
    static boolean permitted(Context c){
        NotificationManager m=c.getSystemService(NotificationManager.class);
        return (Build.VERSION.SDK_INT<33||c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")==0)
            &&m.areNotificationsEnabled()&&enabled(c,LOSS)&&enabled(c,STATUS);
    }
    static boolean enabled(Context c,String key){
        NotificationChannel ch=c.getSystemService(NotificationManager.class).getNotificationChannel(key);
        return ch==null||ch.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    private PendingIntent open(String tag,int request){
        Intent i=new Intent(app,FinderActivity.class).setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if(tag!=null)i.putExtra(WatchService.EXTRA,tag);
        return PendingIntent.getActivity(app,request,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private Notification.Action control(String title,String action,int rc){
        Intent i=new Intent(app,WatchService.class).setAction(action);
        PendingIntent stop=PendingIntent.getService(app,rc,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(null,title,stop).build();
    }
    private Notification.Builder card(String ch,String title,String txt){
        return new Notification.Builder(app,ch).setSmallIcon(R.drawable.ic_status).setColor(Screen.RED)
            .setContentTitle(title).setContentText(txt).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setStyle(new Notification.BigTextStyle().bigText(txt)).setLocalOnly(true);
    }
    private void post(String tag,int id,Notification n){
        try{nm.notify(tag,id,n);}catch(RuntimeException ignored){}
    }
    Notification status(int count,int connected,boolean locations){
        String title=connected==count?t("Schutz aktiv","Monitoring active"):
            connected==0?t("Schutz · Verbindung wird geprüft","Monitoring · Checking connection"):t("Schutz · Teilweise verbunden","Monitoring · Some tags connected");
        String detail=connected+" / "+count+t(" verbunden"," connected");
        if(locations)detail+=t(" · Standort an"," · Location on");
        Notification.Builder b=card(STATUS,title,detail)
            .setContentIntent(open(null,RUNNING)).setOnlyAlertOnce(true).setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE).setShowWhen(false)
            .addAction(control(t("Alle stoppen","Stop all"),WatchService.STOP_ALL,12));
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }
    void update(Notification n){post(null,RUNNING,n);}
    void clear(String a){nm.cancel(a,LOST);if(a.equals(calling))silence();}
    void loss(String a){
        String title=store.label(a)+t(" · Verbindung verloren"," · Connection lost");
        String txt=t("Prüfe, ob dein Tag noch in der Nähe ist. Die App versucht, ihn erneut zu verbinden.","Check if your tag is still nearby. Tag Finder will keep trying to reconnect.");
        if(store.place(a)!=null)txt+=t(" Tippe für den letzten Standort."," Tap for the last location.");
        post(a,LOST,card(LOSS,title,txt).setCategory(Notification.CATEGORY_EVENT)
            .setContentIntent(open(a,a.hashCode())).setAutoCancel(true).build());
    }
    void failed(String a,boolean first){
        String title=t("Schutz beendet","Monitoring stopped");
        String body=first?store.label(a)+t(" konnte nicht verbunden werden. Prüfe den Tag und starte den Schutz erneut."," could not connect. Check the tag and start monitoring again."):
            t("Prüfe Bluetooth und die Berechtigungen. Starte den Schutz danach neu.","Check Bluetooth and permissions, then restart monitoring.");
        post(a,LOST,card(LOSS,title,body).setContentIntent(open(a,a.hashCode())).setAutoCancel(true).build());
    }
    boolean calling(){return calling!=null;}
    void call(String a,Runnable onChanged){
        if(calling!=null){silence();return;}
        if(!enabled(app,PHONE))return;
        calling=a;onChange=onChanged;
        post(null,FINDING,card(PHONE,t("Hier ist dein Handy","Here is your phone"),store.label(a))
            .setContentIntent(open(null,FINDING)).setOngoing(true)
            .addAction(control(t("Stopp","Stop"),WatchService.HUSH,13)).setTimeoutAfter(16000).build());
        try{
            AudioManager audio=app.getSystemService(AudioManager.class);
            if(audio.getRingerMode()==AudioManager.RINGER_MODE_NORMAL&&audio.getStreamVolume(AudioManager.STREAM_RING)>0){
                ringtone=RingtoneManager.getRingtone(app,RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE));
                if(ringtone!=null){
                    ringtone.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build());
                    if(Build.VERSION.SDK_INT>=28)ringtone.setLooping(true);
                    ringtone.play();
                }
            }
            if(audio.getRingerMode()==AudioManager.RINGER_MODE_VIBRATE){
                vibrator=app.getSystemService(Vibrator.class);
                if(vibrator!=null)vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0,450,700},0),
                    new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build());
            }
        }catch(RuntimeException ignored){}
        h.postDelayed(this::silence,15000);
        onChanged.run();
    }
    void silence(){
        if(calling==null)return;
        calling=null;h.removeCallbacksAndMessages(null);nm.cancel(FINDING);
        if(ringtone!=null)try{ringtone.stop();}catch(RuntimeException ignored){}
        if(vibrator!=null)try{vibrator.cancel();}catch(RuntimeException ignored){}
        vibrator=null;ringtone=null;
        if(onChange!=null){Runnable r=onChange;onChange=null;r.run();}
    }
}
