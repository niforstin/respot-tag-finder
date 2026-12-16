package app.tagfinder.ap864097;

import android.location.*;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.*;
import android.provider.Settings;
import java.util.*;

/** One location subscription shared by the connected tags that opted in.
 * Never imports a cached last-known fix. GNSS runs in short bursts only as a fallback. */
final class PhoneFixes {
    interface Listener {
        void fix(Place p,long measuredAt);
        void changed();
    }
    private final LocationManager manager;
    private final Context app;
    private final Listener client;
    private final Handler h=new Handler(Looper.getMainLooper());
    private boolean running;
    private boolean started;
    private long good;
    private final List<LocationListener> low=new ArrayList<>();
    private LocationListener gps;
    PhoneFixes(Context ctx,Listener listener){
        app=ctx.getApplicationContext();manager=app.getSystemService(LocationManager.class);
        client=listener;
    }
    static boolean allowed(Context c){
        return c.checkSelfPermission("android.permission.ACCESS_COARSE_LOCATION")==PackageManager.PERMISSION_GRANTED||
            c.checkSelfPermission("android.permission.ACCESS_FINE_LOCATION")==PackageManager.PERMISSION_GRANTED;
    }
    static boolean enabled(Context c){
        try{
            LocationManager m=c.getSystemService(LocationManager.class);
            if(m==null)return false;
            if(Build.VERSION.SDK_INT>=28)return m.isLocationEnabled();
            return Settings.Secure.getInt(c.getContentResolver(),Settings.Secure.LOCATION_MODE,0)!=0;
        }catch(RuntimeException e){return false;}
    }
    boolean receiving(){return running&&started;}
    void start(){
        if(running)return;
        if(!allowed(app)||!enabled(app))return;
        running=true;good=0;
        if(Build.VERSION.SDK_INT>=31)addLow(LocationManager.FUSED_PROVIDER);
        addLow(LocationManager.NETWORK_PROVIDER);
        addLow(LocationManager.PASSIVE_PROVIDER);
        h.postDelayed(backup,low.size()<=1?0:10000);
    }
    private void addLow(String name){
        LocationListener listener=watch();
        if(subscribe(name,listener,30000))low.add(listener);
    }
    private boolean subscribe(String provider,LocationListener listener,long interval){
        try{
            if(!manager.isProviderEnabled(provider))return false;
            if(Build.VERSION.SDK_INT>=31){
                int quality="gps".equals(provider)?LocationRequest.QUALITY_HIGH_ACCURACY:LocationRequest.QUALITY_BALANCED_POWER_ACCURACY;
                LocationRequest req=new LocationRequest.Builder(interval).setMinUpdateIntervalMillis(Math.min(interval,10000)).setQuality(quality).build();
                manager.requestLocationUpdates(provider,req,app.getMainExecutor(),listener);
            }else manager.requestLocationUpdates(provider,interval,0,listener,Looper.getMainLooper());
            started=true;return true;
        }catch(RuntimeException e){return false;}
    }
    private final Runnable backup=new Runnable(){
        public void run(){
            if(!running)return;
            long now=SystemClock.elapsedRealtime();
            if((good==0||now-good>70000)&&app.checkSelfPermission("android.permission.ACCESS_FINE_LOCATION")==0){
                endGps();
                LocationListener next=watch();
                if(subscribe(LocationManager.GPS_PROVIDER,next,5000)){
                    gps=next;h.postDelayed(PhoneFixes.this::endGps,26000);
                }
            }
            h.postDelayed(this,80000);
        }
    };
    private LocationListener watch(){
        return new LocationListener(){
            @Override public void onLocationChanged(Location l){
                if(!running||(!low.contains(this)&&gps!=this)||!l.hasAccuracy())return;
                long measured=l.getElapsedRealtimeNanos()/1000000L;
                long age=SystemClock.elapsedRealtime()-measured;
                Place p=new Place(l.getLatitude(),l.getLongitude(),l.getAccuracy(),System.currentTimeMillis()-age);
                if(!p.valid()||age>60000||age< -1000)return;
                client.fix(p,measured);
                if(p.accuracy<=60&&age<15000){good=measured;endGps();}
            }
            @Override public void onProviderDisabled(String provider){if(running)client.changed();}
            @Override public void onProviderEnabled(String provider){if(running)client.changed();}
            @Override public void onStatusChanged(String provider,int status,Bundle extras){}
        };
    }
    private void remove(LocationListener l){
        if(l!=null)try{manager.removeUpdates(l);}catch(RuntimeException ignored){}
    }
    private void endGps(){remove(gps);gps=null;}
    void stop(){
        running=false;started=false;
        h.removeCallbacksAndMessages(null);endGps();
        for(LocationListener l:low)remove(l);
        low.clear();
    }
}
