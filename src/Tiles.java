package app.tagfinder.ap864097;
import android.content.Context;
import android.graphics.*;
import android.net.http.HttpResponseCache;
import android.os.*;
import android.util.LruCache;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;

/** HTTPS, bounded workers, no identifiers or coordinates other than visible z/x/y tiles. */
final class Tiles {
    private static final String AGENT="phase4-TagFinder/"+Brand.VERSION+" ("+Brand.ID+", https://www.phase4.cc/, office@phase4.cc)";
    private static final String PATH="osm-tiles-v1";
    private static final Object CACHE=new Object();
    private static volatile long retryAfter;
    private static final ExecutorService cleaners=Executors.newSingleThreadExecutor();
    private final ExecutorService pool=Executors.newFixedThreadPool(2);
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Set<String> requested=new HashSet<>();
    private final Map<String,Long> failures=new HashMap<>();
    private final Set<HttpsURLConnection> open=Collections.synchronizedSet(new HashSet<>());
    private final LruCache<String,Bitmap> bitmaps=new LruCache<String,Bitmap>(12*1024*1024){
        @Override protected int sizeOf(String key,Bitmap bmp){return bmp.getAllocationByteCount();}
    };
    private final Context app;
    private final File cacheDir;
    private final Runnable changed;
    private volatile Set<String> visible=Collections.emptySet();
    private volatile boolean closed;
    Tiles(Context c,Runnable redraw){
        app=c.getApplicationContext();cacheDir=new File(app.getCacheDir(),PATH);changed=redraw;
    }
    static void purge(Context c){
        File folder=new File(c.getCacheDir(),PATH);
        cleaners.execute(()->{
            synchronized(CACHE){
                HttpResponseCache cache=HttpResponseCache.getInstalled();
                if(cache!=null)try{cache.delete();}catch(IOException ignored){}
                File[] files=folder.listFiles();
                if(files!=null)for(File file:files)if(file.isFile())file.delete();
            }
        });
    }
    Bitmap get(String key){return bitmaps.get(key);}
    boolean failed(String key){return failures.containsKey(key);}
    boolean cooling(){return SystemClock.elapsedRealtime()<retryAfter;}
    void retry(){
        if(!cooling())failures.clear();
        changed.run();
    }
    void display(Set<String> keys){
        if(closed)return;
        if(!keys.equals(visible)){
            visible=Collections.unmodifiableSet(new LinkedHashSet<>(keys));failures.keySet().retainAll(keys);
        }
        if(cooling())return;
        for(String k:keys){
            if(requested.size()>=2)break;
            if(get(k)!=null||requested.contains(k)||failures.containsKey(k))continue;
            requested.add(k);
            pool.execute(()->{
                Bitmap result=load(k);
                ui.post(()->{
                    if(closed)return;
                    requested.remove(k);
                    if(result!=null)bitmaps.put(k,result);
                    else if(visible.contains(k))failures.put(k,SystemClock.elapsedRealtime());
                    changed.run();
                });
            });
        }
    }
    private Bitmap load(String key){
        if(closed||!visible.contains(key)||cooling())return null;
        HttpsURLConnection http=null;
        try{
            synchronized(CACHE){
                if(HttpResponseCache.getInstalled()==null)HttpResponseCache.install(cacheDir,24L*1024*1024);
            }
            if(closed||!visible.contains(key))return null;
            URL url=new URL(app.getString(R.string.tile_base)+key+".png");
            http=(HttpsURLConnection)url.openConnection();
            http.setInstanceFollowRedirects(false);
            http.setUseCaches(true);
            http.setConnectTimeout(7000);http.setReadTimeout(9500);
            http.setRequestProperty("User-Agent",AGENT);
            http.setRequestProperty("Accept","image/png");
            open.add(http);
            if(closed)return null;
            int code=http.getResponseCode();
            if(code==429||code==503||code==403){
                long delay=code==403?3600:120;
                try{delay=Math.max(delay,Long.parseLong(http.getHeaderField("Retry-After")));}catch(RuntimeException ignored){}
                retryAfter=SystemClock.elapsedRealtime()+Math.min(delay,86400)*1000L;
                return null;
            }
            if(code!=200||http.getContentLengthLong()>1024*1024)return null;
            String mime=http.getContentType();
            if(mime==null||!mime.toLowerCase(Locale.ROOT).startsWith("image/png"))return null;
            try(InputStream in=http.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream(65536)){
                byte[] chunk=new byte[8192];
                for(int n;(n=in.read(chunk))!=-1;){
                    if(closed||data.size()+n>1024*1024)return null;
                    data.write(chunk,0,n);
                }
                byte[] bytes=data.toByteArray();
                BitmapFactory.Options opts=new BitmapFactory.Options();
                opts.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
                if(opts.outWidth!=256||opts.outHeight!=256)return null;
                opts.inJustDecodeBounds=false;
                return BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
            }
        }catch(IOException|RuntimeException e){return null;}
        finally{if(http!=null){open.remove(http);http.disconnect();}}
    }
    void close(){
        closed=true;visible=Collections.emptySet();
        ui.removeCallbacksAndMessages(null);pool.shutdownNow();bitmaps.evictAll();
        List<HttpsURLConnection> pending;
        synchronized(open){pending=new ArrayList<>(open);}
        cleaners.execute(()->{
            for(HttpsURLConnection c:pending)try{c.disconnect();}catch(RuntimeException ignored){}
            synchronized(CACHE){
                HttpResponseCache cache=HttpResponseCache.getInstalled();
                if(cache!=null)try{cache.flush();}catch(RuntimeException ignored){}
            }
        });
    }
}
