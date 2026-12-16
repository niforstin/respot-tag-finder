package app.tagfinder.ap864097;

import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import android.os.*;
import java.util.UUID;

/** Foreground only. One scan or one explicit short alert at a time. */
final class Radio {
    private static UUID uuid(String s){return UUID.fromString("0000"+s+"-0000-1000-8000-00805f9b34fb");}
    private static final UUID TAG=uuid("ffe0");
    private static final ParcelUuid PRODUCT=new ParcelUuid(TAG);
    interface Events {
        void found(String addr,int rssi);
        void scanDone(int error);
        void soundStarted();
        void done(Outcome status);
    }
    enum Outcome { SENT, CANCEL, UNAVAILABLE, TIMEOUT, SERVICE, CONNECTION, WRITE }
    private final Context context;
    private final BluetoothAdapter adapter;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final Events app;
    private BluetoothLeScanner scanner;
    private ScanCallback session;
    private final java.util.Map<String,BluetoothDevice> candidates=new java.util.HashMap<>();
    private TagLink activeLink;
    void rememberType(String addr){
        BluetoothDevice device=candidates.get(addr);
        if(device!=null&&Build.VERSION.SDK_INT>=35){
            try{new TagStore(context).rememberType(addr,device.getAddressType());}catch(RuntimeException ignored){}
        }
    }
    private String target;
    private boolean owned;
    private boolean sounded;
    private int attempts;
    private long deadline;
    private int pendingBattery=-1;
    int battery(){return pendingBattery;}
    static boolean passive(){
        return Build.VERSION.SDK_INT>=36 && Build.VERSION.SDK_INT_FULL>=Build.VERSION_CODES_FULL.BAKLAVA_1;
    }
    Radio(Context c,Events listener){
        context=c;app=listener;
        BluetoothManager mgr=c.getSystemService(BluetoothManager.class);
        adapter=mgr==null?null:mgr.getAdapter();
    }
    boolean exists(){return adapter!=null;}
    boolean on(){try{return adapter!=null&&adapter.isEnabled();}catch(SecurityException ex){return false;}}
    boolean busy(){return target!=null;}
    boolean scanning(){return session!=null;}
    void scan(){
        clear();candidates.clear();
        try{
            scanner=adapter.getBluetoothLeScanner();
            if(scanner==null){app.scanDone(-1);return;}
            session=new ScanCallback(){
                @Override public void onScanFailed(int code){
                    if(session!=this)return;
                    endScan();app.scanDone(code);
                }
                @Override public void onScanResult(int type,ScanResult r){
                    if(session!=this||!r.isConnectable())return;
                    ScanRecord rec=r.getScanRecord();if(rec==null)return;
                    try{
                        String a=r.getDevice().getAddress();
                        boolean service=rec.getServiceUuids()!=null && rec.getServiceUuids().contains(PRODUCT);
                        if(Identity.matches(a,service,rec.getManufacturerSpecificData(0x105))){
                            if(!candidates.containsKey(a)&&candidates.size()<64){
                                candidates.put(a,r.getDevice());rememberType(a);
                            }
                            app.found(a,r.getRssi());
                        }
                    }catch(SecurityException e){endScan();app.scanDone(-1);}
                }
            };
            ScanSettings.Builder set=new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY);
            if(passive())set.setScanType(ScanSettings.SCAN_TYPE_PASSIVE);
            scanner.startScan(null,set.build(),session);
            timer.postDelayed(()->{endScan();app.scanDone(0);},20000);
        }catch(RuntimeException|NoSuchMethodError e){endScan();app.scanDone(-1);}
    }
    void endScan(){
        ScanCallback old=session;session=null;
        if(old!=null){
            timer.removeCallbacksAndMessages(null);
            try{scanner.stopScan(old);}catch(RuntimeException ignored){}
        }
        scanner=null;
    }
    void ring(String addr){
        clear();target=addr;attempts=0;sounded=false;pendingBattery=-1;
        deadline=SystemClock.elapsedRealtime()+23000;
        TagLink shared=WatchService.channel(addr);
        if(shared!=null){
            activeLink=shared;owned=false;
            if(!shared.ring(tone(shared)))finish(Outcome.UNAVAILABLE);
        }else if(WatchService.get(addr)!=null){
            finish(Outcome.CONNECTION);
        }else open();
    }
    private TagLink.Tone tone(final TagLink l){
        return new TagLink.Tone(){
            public void started(){
                if(l!=activeLink)return;
                sounded=true;timer.removeCallbacksAndMessages(null);app.soundStarted();
            }
            public void finished(Outcome o){if(l==activeLink)finish(o);}
        };
    }
    private void open(){
        attempts++;owned=true;
        activeLink=new TagLink(context,target,false,new TagLink.Events(){
            public void online(){
                if(!activeLink.ring(tone(activeLink)))finish(Outcome.CONNECTION);
            }
            public void offline(Outcome o){
                if(!sounded&&o==Outcome.CONNECTION&&attempts<2&&on()&&SystemClock.elapsedRealtime()<deadline-5000){
                    activeLink=null;timer.removeCallbacksAndMessages(null);
                    timer.postDelayed(()->open(),900);
                }else finish(o);
            }
            public void battery(int v){pendingBattery=v;}
            public void signal(int v){}
            public void keySupport(boolean ready){}
            public void pressed(int value){}
        });
        timer.postDelayed(()->finish(Outcome.TIMEOUT),Math.max(1000,deadline-SystemClock.elapsedRealtime()));
        activeLink.scannedDevice(candidates.get(target));activeLink.open();
    }
    void silence(boolean manual){
        if(!busy())return;
        if(activeLink==null||!activeLink.busy()){finish(Outcome.CANCEL);return;}
        activeLink.silence(manual);
    }
    void clear(){
        timer.removeCallbacksAndMessages(null);endScan();
        TagLink last=activeLink;activeLink=null;
        if(last!=null){
            if(owned)last.retire();
            else if(last.busy())last.silence(true);
        }
        target=null;
    }
    private void finish(Outcome x){clear();app.done(x);}
}
