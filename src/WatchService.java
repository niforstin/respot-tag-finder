package app.tagfinder.ap864097;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.location.LocationManager;
import android.os.*;
import java.util.*;

/** Only started by an explicit in-app action. One foreground service owns all watched links. */
public final class WatchService extends Service implements PhoneFixes.Listener {
    static final String EXTRA="selectedTag",STOP_ALL="stop",HUSH="silent";
    private static final String START="enable";
    static final int LIMIT=4;
    private static WatchService running;
    interface Observer {
        void updated();
        boolean button(String tag,int value);
    }
    private static Observer observer;
    static void listen(Observer o){observer=o;}
    static void unlisten(Observer o){if(observer==o)observer=null;}
    private static void redraw(){if(observer!=null)observer.updated();}
    private static String lastFailure;
    static String takeFailure(){String msg=lastFailure;lastFailure=null;return msg;}
    static int count(){return running==null?0:running.sessions.size();}
    static boolean calling(){return running!=null&&running.alerts!=null&&running.alerts.calling();}
    static void hush(){if(running!=null)running.alerts.silence();}
    static void refresh(){if(running!=null){running.alerts.channels();running.update();}}
    static Session get(String a){return running==null?null:running.sessions.get(a);}
    static TagLink channel(String a){Session s=get(a);return s!=null&&s.connected()?s.link:null;}
    static boolean start(Context activity,String a){
        try{
            activity.startForegroundService(new Intent(activity,WatchService.class).setAction(START).putExtra(EXTRA,a));
            return true;
        }catch(RuntimeException e){return false;}
    }
    static void stop(String a){
        if(running==null)return;
        Session s=get(a);if(s!=null)running.remove(s);
    }
    private static long now(){return SystemClock.elapsedRealtime();}
    private final Map<String,Session> sessions=new LinkedHashMap<>();
    private final Handler h=new Handler(Looper.getMainLooper());
    private TagStore store;
    private Alerts alerts;
    private PhoneFixes locations;
    private boolean foreground,usingLocation;
    private String tr(String de,String en){return store.de()?de:en;}
    private final BroadcastReceiver changes=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(BluetoothAdapter.ACTION_STATE_CHANGED.equals(i.getAction())){
                int state=i.getIntExtra(BluetoothAdapter.EXTRA_STATE,-1);
                if(state==BluetoothAdapter.STATE_TURNING_OFF||state==BluetoothAdapter.STATE_OFF)end(true);
            }else if(LocationManager.MODE_CHANGED_ACTION.equals(i.getAction())){
                locations.stop();update();
            }
        }
    };
    @Override public void onCreate(){
        super.onCreate();
        store=new TagStore(this);alerts=new Alerts(this,store);locations=new PhoneFixes(this,this);running=this;
        IntentFilter filter=new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        filter.addAction(LocationManager.MODE_CHANGED_ACTION);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(changes,filter,Context.RECEIVER_EXPORTED);
        else registerReceiver(changes,filter);
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent==null){end(false);return START_NOT_STICKY;}
        String action=intent.getAction();
        if(STOP_ALL.equals(action)){end(false);return START_NOT_STICKY;}
        if(HUSH.equals(action)){alerts.silence();if(sessions.isEmpty())stopSelf();return START_NOT_STICKY;}
        String a=intent.getStringExtra(EXTRA);
        if(!START.equals(action)||!store.contains(a)||sessions.containsKey(a)||sessions.size()>=LIMIT){
            if(sessions.isEmpty())stopSelf();return START_NOT_STICKY;
        }
        if(!available()||!Alerts.permitted(this)){
            lastFailure=tr("Prüfe Bluetooth und die Berechtigungen für Mitteilungen und Geräte in der Nähe.","Check Bluetooth, Nearby devices and notification permissions.");
            if(sessions.isEmpty())stopSelf();redraw();return START_NOT_STICKY;
        }
        if(store.pin(a)&&(!PhoneFixes.allowed(this)||!PhoneFixes.enabled(this))){
            lastFailure=tr("Bitte aktiviere den Standort oder starte den Schutz ohne Standort.","Enable location or start monitoring without it.");
            if(sessions.isEmpty())stopSelf();redraw();return START_NOT_STICKY;
        }
        Session s=new Session(a);
        sessions.put(a,s);
        if(!promote()){
            sessions.remove(a);
            lastFailure=tr("Android konnte den Schutz nicht starten. Öffne die App und prüfe die Berechtigungen.","Android could not start monitoring. Open the app and check permissions.");
            if(sessions.isEmpty())stopSelf();redraw();return START_NOT_STICKY;
        }
        lastFailure=null;alerts.clear(a);store.conf.edit().putBoolean("active",true).apply();
        s.begin();
        update();
        return START_NOT_STICKY;
    }
    private boolean available(){
        try{
            if(Build.VERSION.SDK_INT>=31&&checkSelfPermission("android.permission.BLUETOOTH_CONNECT")!=0)return false;
            BluetoothAdapter adapter=getSystemService(BluetoothManager.class).getAdapter();
            return adapter!=null&&adapter.isEnabled();
        }catch(RuntimeException e){return false;}
    }
    private boolean wantsLocation(){
        for(Session s:sessions.values())if(s.pin)return true;
        return false;
    }
    private Notification status(){
        int n=0;
        boolean pinned=false;
        for(Session s:sessions.values())if(s.connected()){n++;pinned|=s.pin;}
        return alerts.status(sessions.size(),n,pinned&&PhoneFixes.enabled(this)&&PhoneFixes.allowed(this));
    }
    private boolean promote(){
        boolean want=wantsLocation();
        try{
            if(Build.VERSION.SDK_INT>=29){
                int types=ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE;
                if(want)types|=ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
                startForeground(Alerts.RUNNING,status(),types);
            }else startForeground(Alerts.RUNNING,status());
            foreground=true;usingLocation=want;return true;
        }catch(RuntimeException e){return false;}
    }
    private void update(){
        if(foreground&&!sessions.isEmpty()){
            alerts.update(status());syncLocation();
        }
        redraw();
    }
    private void syncLocation(){
        if(usingLocation&&PhoneFixes.allowed(this)&&PhoneFixes.enabled(this)){
            for(Session s:sessions.values())if(s.pin&&s.connected()){locations.start();return;}
        }
        locations.stop();
    }
    @Override public void changed(){update();}
    @Override public void fix(Place p,long measured){
        long time=now();
        for(Session s:sessions.values()){
            if(!s.pin||!s.connected()||measured<s.latestMeasured||!store.contains(s.addr))continue;
            if(p.accept(time,measured,s.state.since(),s.fix)){
                s.latestMeasured=measured;s.fix=p;store.savePlace(s.addr,p);
            }
        }
        redraw();
    }
    private void remove(Session s){
        if(sessions.remove(s.addr)==null)return;
        s.dispose();alerts.clear(s.addr);
        if(sessions.isEmpty()){end(false);return;}
        if(usingLocation&&!wantsLocation()){locations.stop();promote();}
        update();
    }
    private void end(boolean fault){
        ArrayList<Session> list=new ArrayList<>(sessions.values());
        sessions.clear();
        locations.stop();alerts.silence();
        for(Session s:list){s.dispose();alerts.clear(s.addr);}
        if(!list.isEmpty()&&fault){
            lastFailure=tr("Schutz beendet. Prüfe Bluetooth und Mitteilungen und starte den Schutz erneut.","Monitoring stopped. Check Bluetooth and notifications, then restart monitoring.");
            alerts.failed(list.get(0).addr,false);
        }
        stopForeground(STOP_FOREGROUND_REMOVE);foreground=false;usingLocation=false;
        store.conf.edit().remove("active").apply();
        stopSelf();redraw();
    }
    @Override public void onDestroy(){
        if(running==this)running=null;
        try{unregisterReceiver(changes);}catch(RuntimeException ignored){}
        h.removeCallbacksAndMessages(null);locations.stop();alerts.silence();
        for(Session s:sessions.values())s.dispose();
        sessions.clear();
        redraw();super.onDestroy();
    }
    final class Session implements TagLink.Events {
        final String addr;
        final boolean pin,findPhone;
        final WatchState state;
        private final Handler tasks=new Handler(Looper.getMainLooper());
        private PowerManager.WakeLock graceLock;
        private TagLink link;
        private long lastKey,lastPower,lastSeen,latestMeasured;
        private Place fix;
        int rssi;
        boolean buttons;
        boolean hasCurrentFix(){return fix!=null;}
        boolean connected(){return state.connected();}
        Session(String a){
            addr=a;pin=store.pin(a);findPhone=store.key(a);
            state=new WatchState(now(),store.delay(a));
        }
        private boolean current(){return sessions.get(addr)==this;}
        void begin(){
            schedule();connect();tasks.postDelayed(ticker,3500);
        }
        private void connect(){
            if(!current())return;
            if(!available()||!Alerts.permitted(WatchService.this)){end(true);return;}
            link=new TagLink(WatchService.this,addr,true,this);link.open();
        }
        private final Runnable ticker=new Runnable(){
            public void run(){
                if(!current())return;
                if(!available()||!Alerts.permitted(WatchService.this)){end(true);return;}
                if(connected()){
                    if(observer!=null&&link!=null)link.measure();
                    if(now()-lastPower>=900000&&link!=null){lastPower=now();link.refreshBattery();}
                    if(now()-lastSeen>=60000){lastSeen=now();store.seen(addr,System.currentTimeMillis());}
                }
                if(current())tasks.postDelayed(this,observer==null?30000:3500);
            }
        };
        @Override public void online(){
            if(!current())return;
            long time=now();
            WatchState.Event event=state.up(time);
            release();schedule();lastSeen=lastPower=time;
            store.seen(addr,System.currentTimeMillis());
            if(event==WatchState.Event.RETURNED)alerts.clear(addr);
            update();link.measure();
        }
        @Override public void offline(Radio.Outcome outcome){
            if(!current())return;
            link=null;buttons=false;rssi=0;
            if(!available()){end(true);return;}
            if(connected()){
                // Freeze the last good fix at the first disconnection, not at notification time.
                store.seen(addr,System.currentTimeMillis());fix=null;
                hold();
            }
            state.down(now());schedule();update();
            tasks.postDelayed(this::connect,state.retryDelay());
        }
        private void schedule(){
            tasks.removeCallbacks(check);
            if(state.due()!=Long.MAX_VALUE)tasks.postDelayed(check,Math.max(0,state.due()-now()));
        }
        private final Runnable check=()->evaluate();
        private void evaluate(){
            if(!current())return;
            WatchState.Event result=state.tick(now());
            if(result==WatchState.Event.FAILED){
                lastFailure=tr("Keine erste Verbindung. Lege den eingeschalteten Tag neben das Handy und starte den Schutz erneut.","Initial connection failed. Place the powered tag beside the phone and restart monitoring.");
                remove(this);alerts.failed(addr,true);return;
            }
            if(result==WatchState.Event.LOST){
                if(!available()){end(true);return;}
                alerts.loss(addr);release();update();
            }else schedule();
        }
        private void hold(){
            try{
                graceLock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"TagFinder:Confirm");
                graceLock.setReferenceCounted(false);graceLock.acquire(store.delay(addr)*1000L+4000);
            }catch(RuntimeException ignored){}
        }
        private void release(){
            if(graceLock!=null)try{if(graceLock.isHeld())graceLock.release();}catch(RuntimeException ignored){}
            graceLock=null;
        }
        @Override public void signal(int value){if(current()){rssi=value;redraw();}}
        @Override public void battery(int value){if(current()){store.battery(addr,value);redraw();}}
        @Override public void keySupport(boolean ready){if(current()){buttons=ready;redraw();}}
        @Override public void pressed(int value){
            if(!current()||!connected()||now()-lastKey<750)return;
            lastKey=now();
            if(observer!=null&&observer.button(addr,value))return;
            if(findPhone)alerts.call(addr,WatchService::redraw);
        }
        void dispose(){
            tasks.removeCallbacksAndMessages(null);
            if(connected())store.seen(addr,System.currentTimeMillis());
            state.stop();release();
            if(link!=null){link.retire();link=null;}
        }
    }
}
