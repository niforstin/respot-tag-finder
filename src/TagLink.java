package app.tagfinder.ap864097;

import android.bluetooth.*;
import android.content.Context;
import android.os.*;
import java.util.UUID;

/**
 * One serialized GATT client. All state changes, including timeouts and callbacks,
 * run on the main thread. A watch and a ring share their link.
 */
final class TagLink {
    private static UUID uuid(String s){return UUID.fromString("0000"+s+"-0000-1000-8000-00805f9b34fb");}
    private static final UUID TAG=uuid("ffe0"),KEY=uuid("ffe1"), ALERT=uuid("1802"), LEVEL=uuid("2a06"),
        POWER=uuid("180f"),PERCENT=uuid("2a19"),CCC=uuid("2902");
    interface Events {
        void online();
        void offline(Radio.Outcome outcome);
        void signal(int value);
        void battery(int value);
        void keySupport(boolean available);
        void pressed(int value);
    }
    interface Tone {
        void started();
        void finished(Radio.Outcome outcome);
    }
    private enum Op { IDLE, POWER, BUTTON, LEVEL_ON, LEVEL_OFF, SIGNAL }
    private final Context app;
    private final String addr;
    private final boolean monitor;
    private final Events events;
    private final Handler h=new Handler(Looper.getMainLooper());
    private BluetoothGatt link;
    private BluetoothGattCharacteristic alert,key,battery;
    private BluetoothGattDescriptor ccc;
    private boolean connected,closed,retiring,keyReady,readBattery,subscribe,poll,sounding,stop,manual;
    private Tone tone;
    private Op op=Op.IDLE;
    private final Runnable timeout=()->fail(Radio.Outcome.TIMEOUT);
    private final Runnable endTone=()->silence(false);
    TagLink(Context context,String a,boolean monitored,Events delegate){
        app=context.getApplicationContext();addr=a;monitor=monitored;events=delegate;
    }
    private BluetoothDevice scanned;
    void scannedDevice(BluetoothDevice device){
        if(device!=null&&addr.equals(device.getAddress()))scanned=device;
    }
    void open(){
        if(closed||link!=null)return;
        try{
            BluetoothAdapter adapter=app.getSystemService(BluetoothManager.class).getAdapter();
            BluetoothDevice device=scanned;
            int type=new TagStore(app).addressType(addr);
            if(device==null&&Build.VERSION.SDK_INT>=33&&(type==0||type==1)){
                device=adapter.getRemoteLeDevice(addr,type);
            }
            if(device==null)device=adapter.getRemoteDevice(addr);
            link=device.connectGatt(app,false,callback,BluetoothDevice.TRANSPORT_LE);
            if(link==null){fail(Radio.Outcome.UNAVAILABLE);return;}
            h.postDelayed(timeout,19000);
        }catch(RuntimeException e){fail(Radio.Outcome.UNAVAILABLE);}
    }
    boolean isReady(){return connected&&!closed&&!retiring;}
    boolean busy(){return tone!=null;}
    void measure(){if(isReady()){poll=true;pump();}}
    void refreshBattery(){if(isReady()&&battery!=null){readBattery=true;pump();}}
    boolean ring(Tone t){
        if(!isReady()||busy())return false;
        tone=t;manual=false;stop=false;
        pump();return true;
    }
    void silence(boolean cancel){
        if(tone==null)return;
        manual|=cancel;stop=true;h.removeCallbacks(endTone);pump();
    }
    private void complete(Radio.Outcome out){
        Tone t=tone;tone=null;
        manual=false;stop=false;sounding=false;
        h.removeCallbacks(endTone);
        if(retiring)close();
        if(t!=null)t.finished(out);
    }
    private void fail(Radio.Outcome out){
        if(closed)return;
        Tone current=tone;
        close();
        if(!retiring)events.offline(out);
        if(current!=null)current.finished(out);
    }
    // Give the stop write its callback before releasing a link during navigation.
    void retire(){
        if(closed||retiring)return;
        retiring=true;
        if(tone!=null)silence(true);else close();
    }
    void close(){
        if(closed)return;
        closed=true;connected=false;
        h.removeCallbacksAndMessages(null);
        BluetoothGatt old=link;
        if(old!=null){
            if((sounding||op==Op.LEVEL_ON)&&alert!=null)try{level(0);}catch(RuntimeException ignored){}
            link=null;
            try{old.disconnect();}catch(RuntimeException ignored){}
            try{old.close();}catch(RuntimeException ignored){}
        }
        tone=null;
    }
    @SuppressWarnings("deprecation") private boolean level(int value){
        int kind=(alert.getProperties()&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)!=0?
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE:BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
        byte[] b={(byte)value};
        if(Build.VERSION.SDK_INT>=33)return link.writeCharacteristic(alert,b,kind)==0;
        alert.setWriteType(kind);alert.setValue(b);return link.writeCharacteristic(alert);
    }
    @SuppressWarnings("deprecation") private boolean listen(){
        if(ccc==null||!link.setCharacteristicNotification(key,true))return false;
        byte[] enable=(key.getProperties()&BluetoothGattCharacteristic.PROPERTY_NOTIFY)!=0 ?
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE:BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;
        if(Build.VERSION.SDK_INT>=33)return link.writeDescriptor(ccc,enable)==0;
        ccc.setValue(enable);return link.writeDescriptor(ccc);
    }
    private boolean begin(Op next,boolean ok){
        if(!ok)return false;
        op=next;h.postDelayed(timeout,5000);return true;
    }
    private void idle(){op=Op.IDLE;h.removeCallbacks(timeout);}
    private void pump(){
        if(closed||!connected||op!=Op.IDLE)return;
        try{
            if(tone!=null){
                if(stop){
                    if(!sounding){complete(Radio.Outcome.CANCEL);pump();return;}
                    if(!begin(Op.LEVEL_OFF,level(0)))fail(Radio.Outcome.WRITE);
                }else if(!sounding&&!begin(Op.LEVEL_ON,level(2)))fail(Radio.Outcome.WRITE);
                return;
            }
            if(subscribe){
                subscribe=false;
                if(listen()){begin(Op.BUTTON,true);return;}
                events.keySupport(false);
            }
            if(readBattery){
                readBattery=false;
                if(battery!=null&&begin(Op.POWER,link.readCharacteristic(battery)))return;
            }
            if(poll){
                poll=false;begin(Op.SIGNAL,link.readRemoteRssi());
            }
        }catch(RuntimeException e){fail(Radio.Outcome.UNAVAILABLE);}
    }
    private void discovered(BluetoothGatt g,int status){
        if(g!=link||closed||connected)return;
        try{
            BluetoothGattService svc=g.getService(ALERT),tag=g.getService(TAG),power=g.getService(POWER);
            if(status!=0||svc==null||tag==null||(key=tag.getCharacteristic(KEY))==null||
                (alert=svc.getCharacteristic(LEVEL))==null||
                (alert.getProperties()&(BluetoothGattCharacteristic.PROPERTY_WRITE|BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE))==0){
                fail(Radio.Outcome.SERVICE);return;
            }
            idle();connected=true;
            if(power!=null)battery=power.getCharacteristic(PERCENT);
            readBattery=battery!=null&&(battery.getProperties()&BluetoothGattCharacteristic.PROPERTY_READ)!=0;
            ccc=key.getDescriptor(CCC);
            subscribe=monitor&&ccc!=null&&(key.getProperties()&(BluetoothGattCharacteristic.PROPERTY_NOTIFY|BluetoothGattCharacteristic.PROPERTY_INDICATE))!=0;
            // Initial battery read may run before a one-shot ring.
            if(!monitor)pump();
            events.online();
            if(monitor&&!subscribe&&!keyReady&&op!=Op.BUTTON)events.keySupport(false);
            pump();
        }catch(RuntimeException e){fail(Radio.Outcome.SERVICE);}
    }
    private void read(BluetoothGatt g,BluetoothGattCharacteristic c,int code,byte[] bytes){
        int value=bytes==null||bytes.length!=1?-1:bytes[0]&255;
        h.post(()->{
            if(g!=link||op!=Op.POWER||!c.getUuid().equals(PERCENT))return;
            idle();if(code==0&&value>=0&&value<=100)events.battery(value);
            pump();
        });
    }
    private void changed(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] bytes){
        int value=bytes==null||bytes.length==0?-1:bytes[0]&255;
        h.post(()->{
            if(g==link&&keyReady&&c.getUuid().equals(KEY)&&value>0)events.pressed(value);
        });
    }
    private final BluetoothGattCallback callback=new BluetoothGattCallback(){
        @Override public void onConnectionStateChange(BluetoothGatt g,int code,int state){
            h.post(()->{
                if(g!=link)return;
                if(code!=0||state==BluetoothProfile.STATE_DISCONNECTED){fail(Radio.Outcome.CONNECTION);return;}
                try{if(state==BluetoothProfile.STATE_CONNECTED&&!g.discoverServices())fail(Radio.Outcome.SERVICE);}
                catch(RuntimeException e){fail(Radio.Outcome.UNAVAILABLE);}
            });
        }
        @Override public void onServicesDiscovered(BluetoothGatt g,int status){h.post(()->discovered(g,status));}
        @Override public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int code){
            h.post(()->{
                if(g!=link||op!=Op.BUTTON||!d.getUuid().equals(CCC))return;
                idle();keyReady=code==0;events.keySupport(keyReady);pump();
            });
        }
        @Override public void onReadRemoteRssi(BluetoothGatt g,int rssi,int code){
            h.post(()->{
                if(g!=link||op!=Op.SIGNAL)return;
                idle();if(code==0&&rssi<0&&rssi>=-127)events.signal(rssi);pump();
            });
        }
        @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] value,int code){read(g,c,code,value);}
        @SuppressWarnings("deprecation") @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,int code){read(g,c,code,c.getValue());}
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] value){changed(g,c,value);}
        @SuppressWarnings("deprecation") @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){changed(g,c,c.getValue());}
        @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int code){
            h.post(()->{
                if(g!=link||!c.getUuid().equals(LEVEL)||(op!=Op.LEVEL_ON&&op!=Op.LEVEL_OFF))return;
                if(code!=0){fail(Radio.Outcome.WRITE);return;}
                boolean start=op==Op.LEVEL_ON;idle();
                if(start){
                    sounding=true;
                    if(!stop){tone.started();h.postDelayed(endTone,1800);}
                }else complete(manual?Radio.Outcome.CANCEL:Radio.Outcome.SENT);
                pump();
            });
        }
    };
}
