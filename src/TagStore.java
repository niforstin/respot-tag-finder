package app.tagfinder.ap864097;

import android.content.Context;
import android.content.SharedPreferences;
import android.bluetooth.BluetoothAdapter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

final class TagStore {
    final SharedPreferences names,conf;
    private final SharedPreferences data;
    TagStore(Context c){
        names=c.getSharedPreferences("tags",0);
        conf=c.getSharedPreferences("config",0);
        data=c.getSharedPreferences("local",0);
    }
    boolean de(){return conf.getBoolean("de",Locale.getDefault().getLanguage().equals("de"));}
    boolean contains(String a){return a!=null&&BluetoothAdapter.checkBluetoothAddress(a)&&names.contains(a);}
    static String suffix(String a){return a.substring(9);}
    String label(String a){return names.getString(a,"Tag "+suffix(a));}
    ArrayList<String> tags(){
        ArrayList<String> list=new ArrayList<>();
        for(String a:names.getAll().keySet())if(contains(a))list.add(a);
        Collections.sort(list,(x,y)->label(x).compareToIgnoreCase(label(y)));
        return list;
    }
    int addressType(String a){return data.getInt(a+".type",-1);}
    void rememberType(String a,int type){
        if(contains(a)&&(type==0||type==1)&&addressType(a)!=type)data.edit().putInt(a+".type",type).apply();
    }
    long last(String a){return data.getLong(a+".last",0);}
    void seen(String a,long now){
        if(contains(a))data.edit().putLong(a+".last",now).apply();
    }
    int battery(String a){return data.getInt(a+".battery",-1);}
    long batteryTime(String a){return data.getLong(a+".bt",0);}
    void battery(String a,int value){
        if(contains(a)&&value>=0&&value<=100)
            data.edit().putInt(a+".battery",value).putLong(a+".bt",System.currentTimeMillis()).apply();
    }
    Place place(String a){return Place.decode(data.getString(a+".place",null));}
    void savePlace(String a,Place p){
        if(contains(a)&&p!=null&&p.valid())data.edit().putString(a+".place",p.encode()).apply();
    }
    void clearPlace(String a){data.edit().remove(a+".place").apply();}
    int delay(String a){return WatchState.validDelay(data.getInt(a+".delay",20));}
    boolean key(String a){return data.getBoolean(a+".key",true);}
    boolean pin(String a){return data.getBoolean(a+".pin",false);}
    void settings(String a,boolean pin,boolean key,int delay){
        if(!contains(a))return;
        data.edit().putBoolean(a+".pin",pin).putBoolean(a+".key",key).putInt(a+".delay",WatchState.validDelay(delay)).apply();
    }
    void remove(String a){
        names.edit().remove(a).apply();
        SharedPreferences.Editor e=data.edit();
        for(String key:data.getAll().keySet())if(key.startsWith(a+"."))e.remove(key);
        e.apply();
    }
}
