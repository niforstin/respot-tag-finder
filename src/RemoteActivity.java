package app.tagfinder.ap864097;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;

/** Camera and memo modes are local to this screen. Losing the foreground releases both sensors. */
public final class RemoteActivity extends Screen implements WatchService.Observer {
    private static final String MIC="android.permission.RECORD_AUDIO",CAM="android.permission.CAMERA";
    private final Handler ui=new Handler(Looper.getMainLooper());
    private String tag;
    private boolean photo,front,resumed,keyReady,rejected;
    private TagLink temporary;
    private TextView linkStatus,message;
    private Button retry,main,flip;
    private TextureView preview;
    private LinearLayout cover;
    private CameraPanel camera;
    private LinearLayout recordings;
    private MediaRecorder recorder;
    private MediaPlayer player;
    private File writing,playing;
    private long started,lastPress;
    private boolean accepting;
    private byte[] pendingPhoto;
    
    private final Runnable clock=new Runnable(){
        public void run(){
            if(recorder==null)return;
            int seconds=(int)((SystemClock.elapsedRealtime()-started)/1000);
            if(seconds>=120){endMemo();return;}
            message.setText(tr("Aufnahme   ","Recording   ")+String.format(Locale.ROOT,"%02d:%02d  /  02:00",seconds/60,seconds%60));
            ui.postDelayed(this,250);
        }
    };
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        tag=getIntent().getStringExtra(WatchService.EXTRA);photo=getIntent().getBooleanExtra("photo",false);
        if(!store.contains(tag)){finish();return;}
        frame(photo?tr("Kamera auslösen","Camera remote"):tr("Sprachnotizen","Voice memos"),this::finish,null);
        LinearLayout connection=row(col,10);
        linkStatus=text(connection,"",14,MUTED,0,true);linkStatus.setLayoutParams(flex(0));
        retry=button(connection,tr("Verbinden","Connect"),0,this::connect);
        retry.setLayoutParams(lp(AUTO,AUTO,0));retry.setVisibility(View.GONE);
        if(photo)cameraUi();else memoUi();
        action(tr("Zurück","Back"),0,this::finish);
    }
    private void cameraUi(){
        preview=new TextureView(this);
        int width=Math.min(getResources().getDisplayMetrics().widthPixels-dp(36),dp(510));
        int height=Math.round(Math.min(width*1.25f,getResources().getDisplayMetrics().heightPixels*.44f));
        FrameLayout pane=new FrameLayout(this);
        pane.setBackground(shape(DARK,14));pane.setClipToOutline(true);
        col.addView(pane,lp(FILL,Math.max(dp(148),height),9));
        pane.addView(preview,new FrameLayout.LayoutParams(FILL,FILL));
        cover=new LinearLayout(this);cover.setGravity(Gravity.CENTER);
        cover.setBackground(shape(FAINT,14));cover.setOrientation(LinearLayout.VERTICAL);
        glyph(cover,Mark.PHOTO,RUST,WHITE,80,40,null,null);
        TextView prompt=text(cover,tr("Vorschau","Preview"),18,MUTED,12,true);prompt.setGravity(Gravity.CENTER);
        pane.addView(cover,new FrameLayout.LayoutParams(FILL,FILL));
        message=text(col,tr("Öffne die Kamera für die Vorschau.","Open the camera for a preview."),15,MUTED,13,true);
        main=icon(action(tr("Kamera öffnen","Open camera"),RED,()->{
            if(camera==null)authorize();else shoot();
        }),Mark.PHOTO);
        flip=icon(action(tr("Kamera wechseln","Switch camera"),FAINT,()->{front=!front;openCamera();}),Mark.SWAP);
        flip.setVisibility(View.GONE);
        tip(tr("Drücke die Tag-Taste kurz oder tippe auf „Foto aufnehmen“. Nur die offene Kamera reagiert. Fotos werden separat gespeichert und bleiben beim Entfernen des Tags erhalten.",
            "Press the tag button or tap Take photo. Only the open camera responds. Photos are saved separately and remain when the tag is removed."));
    }
    private void memoUi(){
        LinearLayout panel=box(col,FAINT,16,13);
        glyph(panel,Mark.MIC,RUST,WHITE,48,25,null,null);
        message=text(panel,tr("Bereit für eine neue Notiz","Ready for a new memo"),17,INK,12,true);
        main=icon(action(tr("Aufnehmen","Record"),RED,()->{
            if(recorder!=null)endMemo();else authorize();
        }),Mark.MIC);
        tip(tr("Nach Freigabe des Mikrofons startet und stoppt die Tag-Taste die Aufnahme hier. Maximal 2 Minuten. Beim Verlassen wird die Aufnahme beendet. Nimm nur mit Zustimmung aller Beteiligten auf.",
            "After you allow the microphone, press the tag button here to start or stop recording. Limit 2 minutes. Leaving stops recording. Only record with everyone’s consent."));
        section(tr("Auf diesem Handy","On this phone"));
        recordings=box(col,0,0,4);listMemos();
    }
    private void authorize(){
        if(!resumed)return;
        String permission=photo?CAM:MIC;
        if(checkSelfPermission(permission)==0){if(photo)openCamera();else startMemo();return;}
        if(rejected&&!shouldShowRequestPermissionRationale(permission)){
            try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
            catch(RuntimeException e){tell(tr("Bitte öffne die App-Einstellungen.","Open app settings."));}
        }else requestPermissions(new String[]{permission},31);
    }
    private boolean permittedAction;
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] result){
        if(code!=31)return;
        if(result.length==1&&result[0]==0){
            permittedAction=true;if(resumed)afterGrant();
        }else{
            rejected=true;tell(tr("Keine Freigabe. Die Schlüsselsuche funktioniert weiterhin.","Permission denied. Key finding still works."));
        }
    }
    private void afterGrant(){
        if(!permittedAction)return;
        permittedAction=false;
        if(photo)openCamera();else startMemo();
    }
    @Override protected void onResume(){
        super.onResume();if(isFinishing()||!store.contains(tag))return;
        resumed=true;WatchService.listen(this);WatchService.hush();
        connect();if(!photo)listMemos();afterGrant();updated();
    }
    @Override protected void onPause(){
        resumed=false;WatchService.unlisten(this);
        permittedAction=false;
        releaseCamera();endMemo();stopPlay();releaseLink();
        keep(false);super.onPause();
    }
    @Override protected void onDestroy(){
        ui.removeCallbacksAndMessages(null);pendingPhoto=null;super.onDestroy();
    }
    private void releaseLink(){
        if(temporary!=null){temporary.close();temporary=null;}
        keyReady=false;
    }
    private void connect(){
        if(!resumed)return;
        releaseLink();
        if(WatchService.get(tag)!=null){updated();return;}
        if(Build.VERSION.SDK_INT>=31&&checkSelfPermission("android.permission.BLUETOOTH_CONNECT")!=0){
            updated();
            linkStatus.setText(tr("Tag-Taste benötigt „Geräte in der Nähe“.","The tag button needs Nearby devices access."));return;
        }
        try{
            android.bluetooth.BluetoothManager manager=getSystemService(android.bluetooth.BluetoothManager.class);
            if(manager==null||manager.getAdapter()==null||!manager.getAdapter().isEnabled()){
                updated();linkStatus.setText(tr("Bluetooth ist aus.","Bluetooth is off."));return;
            }
        }catch(RuntimeException e){updated();return;}
        temporary=new TagLink(this,tag,true,new TagLink.Events(){
            public void online(){store.seen(tag,System.currentTimeMillis());updated();}
            public void offline(Radio.Outcome outcome){temporary=null;keyReady=false;updated();}
            public void signal(int rssi){}
            public void battery(int value){store.battery(tag,value);}
            public void keySupport(boolean ready){keyReady=ready;updated();}
            public void pressed(int value){button(tag,value);}
        });
        updated();temporary.open();
    }
    @Override public void updated(){
        if(!resumed)return;showHush();
        WatchService.Session active=WatchService.get(tag);
        boolean connected=active!=null?active.connected():temporary!=null&&temporary.isReady();
        boolean buttons=active!=null?active.buttons:keyReady;
        String text=connected&&buttons?tr("Taste bereit","Button ready"):
            connected?tr("Taste nicht aktiv","Button unavailable"):
            active!=null||temporary!=null?tr("Verbindet …","Connecting …"):tr("Getrennt","Disconnected");
        linkStatus.setText(label(tag)+"  ·  "+text);linkStatus.setTextColor(connected&&buttons?OK:MUTED);
        retry.setVisibility(active==null&&temporary==null?View.VISIBLE:View.GONE);
    }
    @Override public boolean button(String a,int value){
        if(!a.equals(tag)||!resumed)return false;
        long now=SystemClock.elapsedRealtime();
        if(now-lastPress<900||!hasWindowFocus())return true;
        lastPress=now;
        if(photo){
            if(camera!=null)shoot();else tell(tr("Öffne zuerst die Kamera.","Open the camera first."));
        }else if(recorder!=null)endMemo();
        else if(checkSelfPermission(MIC)==0&&player==null)startMemo();
        else tell(tr("Tippe zum Start auf „Aufnehmen“.","Tap Record to start."));
        return true;
    }
    private void tell(String text){if(message!=null){message.setText(text);message.setTextColor(INK);}}
    private void openCamera(){
        if(!resumed)return;releaseCamera();keep(true);
        main.setText(tr("Foto aufnehmen","Take photo"));main.setEnabled(false);main.setAlpha(.55f);
        tell(tr("Kamera startet …","Starting camera …"));
        camera=new CameraPanel(this,preview,front,new CameraPanel.Events(){
            public void ready(boolean canSwitch){
                cover.setVisibility(View.GONE);
                main.setEnabled(true);main.setAlpha(1);flip.setVisibility(canSwitch?View.VISIBLE:View.GONE);
                tell(tr("Bereit zum Auslösen","Ready to shoot"));
            }
            public void saved(boolean ok){
                accepting=false;main.setEnabled(true);main.setAlpha(1);
                tell(ok?tr("Foto in der Galerie gespeichert.","Photo saved to gallery."):tr("Foto konnte nicht gespeichert werden.","Could not save photo."));
            }
            public void choose(byte[] data,String name){
                pendingPhoto=data;
                try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("image/jpeg").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,name),51);}
                catch(RuntimeException e){pendingPhoto=null;saved(false);}
            }
            public void error(){
                releaseCamera();tell(tr("Kamera nicht verfügbar. Schließe andere Kamera-Apps und versuche es erneut.","Camera unavailable. Close other camera apps and try again."));
            }
        });
        camera.start();
    }
    private void shoot(){
        if(camera!=null&&resumed&&!accepting&&main.isEnabled()){
            accepting=true;main.setEnabled(false);main.setAlpha(.6f);
            tell(tr("Foto wird aufgenommen …","Capturing photo …"));camera.shoot();
        }
    }
    private void releaseCamera(){
        if(camera!=null){
            camera.close();camera=null;accepting=false;cover.setVisibility(View.VISIBLE);keep(false);
            main.setText(tr("Kamera öffnen","Open camera"));main.setEnabled(true);main.setAlpha(1);
            flip.setVisibility(View.GONE);
            tell(tr("Kamera geschlossen","Camera closed"));
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent i){
        super.onActivityResult(request,result,i);
        if(request!=51||pendingPhoto==null)return;
        byte[] bytes=pendingPhoto;pendingPhoto=null;
        if(result!=RESULT_OK||i==null||i.getData()==null){tell(tr("Abgebrochen","Cancelled"));return;}
        Uri u=i.getData();
        new Thread(()->{
            try(OutputStream out=getContentResolver().openOutputStream(u)){
                out.write(bytes);ui.post(()->tell(tr("Foto gespeichert.","Photo saved.")));
            }catch(IOException|RuntimeException e){ui.post(()->tell(tr("Speichern fehlgeschlagen.","Save failed.")));}
        },"SavePhoto").start();
    }
    private static File dir(Context c,String tag){return new File(c.getNoBackupFilesDir(),"notes-"+tag.replace(":",""));}
    static void eraseMemos(Context c,String tag){
        File folder=dir(c,tag);File[] files=folder.listFiles();
        if(files!=null)for(File f:files)if(f.isFile())f.delete();
        folder.delete();
    }
    private void startMemo(){
        if(!resumed||recorder!=null)return;
        stopPlay();File folder=dir(this,tag);
        if(!folder.isDirectory()&&!folder.mkdirs()){tell(tr("Kein Speicher verfügbar.","Storage unavailable."));return;}
        try{
            writing=new File(folder,"memo-"+System.currentTimeMillis()+".part");
            recorder=Build.VERSION.SDK_INT>=31?new MediaRecorder(this):new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioSamplingRate(44100);recorder.setAudioEncodingBitRate(96000);
            recorder.setMaxDuration(120000);
            recorder.setOutputFile(writing.getPath());
            recorder.setOnInfoListener((r,k,e)->{if(recorder==r&&k==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED)endMemo();});
            recorder.setOnErrorListener((r,k,e)->{if(recorder==r)endMemo();});
            recorder.prepare();recorder.start();started=SystemClock.elapsedRealtime();
            keep(true);main.setText(tr("Aufnahme stoppen","Stop recording"));icon(main,Mark.STOP);
            message.setTextColor(RUST);clock.run();recordings.setVisibility(View.GONE);
        }catch(IOException|RuntimeException e){
            discard();tell(tr("Mikrofon nicht verfügbar. Prüfe den Zugriff.","Microphone unavailable. Check access."));
        }
    }
    private void discard(){
        if(recorder!=null)try{recorder.release();}catch(RuntimeException ignored){}
        recorder=null;
        if(writing!=null){writing.delete();writing=null;}
        keep(false);ui.removeCallbacks(clock);
    }
    private void endMemo(){
        if(recorder==null)return;
        boolean ok=false;
        try{
            recorder.stop();
            if(writing!=null&&writing.length()>256){
                File out=new File(writing.getParentFile(),writing.getName().replace(".part",".m4a"));
                ok=writing.renameTo(out);
                if(ok)writing=null;
            }
        }catch(RuntimeException ignored){}finally{discard();}
        main.setText(tr("Aufnehmen","Record"));icon(main,Mark.MIC);
        tell(ok?tr("Notiz gespeichert.","Memo saved."):tr("Keine Aufnahme gespeichert. Bitte sprich etwas länger.","No recording saved. Try speaking a little longer."));
        listMemos();recordings.setVisibility(View.VISIBLE);
    }
    private void stopPlay(){
        if(player!=null)try{player.release();}catch(RuntimeException ignored){}
        player=null;playing=null;
    }
    private void play(File file){
        if(recorder!=null)return;
        boolean was=file.equals(playing);
        stopPlay();
        if(was){listMemos();return;}
        try{
            player=new MediaPlayer();playing=file;
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            player.setDataSource(file.getPath());
            player.setOnPreparedListener(p->{if(player==p&&resumed)p.start();});
            player.setOnCompletionListener(p->{if(p==player){stopPlay();listMemos();}});
            player.setOnErrorListener((p,w,e)->{if(p==player){stopPlay();listMemos();}return true;});
            player.prepareAsync();
        }catch(IOException|RuntimeException ex){stopPlay();tell(tr("Wiedergabe nicht möglich.","Could not play memo."));}
        listMemos();
    }
    private void listMemos(){
        recordings.removeAllViews();
        File[] files=dir(this,tag).listFiles();
        if(files==null)files=new File[0];
        Arrays.sort(files,(a,b)->b.getName().compareTo(a.getName()));
        int count=0;
        for(File f:files){
            if(f.getName().endsWith(".part")&&!f.equals(writing))f.delete();
            if(!f.getName().endsWith(".m4a"))continue;
            count++;
            String stamp=new java.text.SimpleDateFormat("dd.MM.yyyy  ·  HH:mm:ss",Locale.ROOT).format(new Date(f.lastModified()));
            LinearLayout panel=box(recordings,FAINT,12,10);
            text(panel,stamp,14,INK,0,true);
            LinearLayout r=row(panel,9);boolean on=f.equals(playing);
            half(r,on?tr("Stopp","Stop"):tr("Anhören","Play"),WHITE,on?Mark.STOP:Mark.PLAY,0,()->play(f));
            half(r,tr("Löschen","Delete"),0,Mark.STOP,7,()->{
                new AlertDialog.Builder(this).setTitle(tr("Notiz löschen?","Delete memo?")).setMessage(stamp)
                    .setNegativeButton(tr("Abbrechen","Cancel"),null).setPositiveButton(tr("Löschen","Delete"),(d,w)->{
                        if(f.equals(playing))stopPlay();
                        if(!f.delete())tell(tr("Löschen fehlgeschlagen.","Delete failed."));
                        listMemos();
                    }).show();
            }).setCompoundDrawables(null,null,null,null);
        }
        if(count==0)text(recordings,tr("Noch keine Sprachnotizen.","No voice memos yet."),15,MUTED,8,false);
    }
}
