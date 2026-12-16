package app.tagfinder.ap864097;
import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.location.LocationManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

public final class FinderActivity extends Screen implements Radio.Events,WatchService.Observer {
    private static final String SCAN="android.permission.BLUETOOTH_SCAN", CONNECT="android.permission.BLUETOOTH_CONNECT",
        FINE="android.permission.ACCESS_FINE_LOCATION",COARSE="android.permission.ACCESS_COARSE_LOCATION",
        NOTIFY="android.permission.POST_NOTIFICATIONS";
    private final Map<String,Button> choices=new LinkedHashMap<>();
    private final Map<String,Integer> seen=new LinkedHashMap<>();
    private SharedPreferences prefs;
    private LinearLayout results;
    private TextView status;
    private Radio radio;
    private String selected;
    private boolean confirm,scanPage,signals;
    private Runnable pending;
    private Button cancel;
    private ProgressBar progress;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ArrayList<Runnable> live=new ArrayList<>();
    private boolean refreshPending;
    private Runnable allowGuard;
    private String configTag;
    private String detailsTag;
    private boolean detailsRunning;

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);prefs=store.names;radio=new Radio(this,this);
        new Alerts(this,store);
        route(getIntent());
    }
    private void route(Intent i){
        String tag=i.getStringExtra(WatchService.EXTRA);
        i.removeExtra(WatchService.EXTRA);
        if(store.contains(tag))shield(tag);
        else if(WatchService.count()==0&&store.conf.getBoolean("active",false)){
            store.conf.edit().remove("active").apply();
            home(tr("Schutz unterbrochen. Starte ihn für deine Tags erneut.","Monitoring was interrupted. Start it again for your tags."));
        }else home("");
    }
    @Override public void onNewIntent(Intent i){
        super.onNewIntent(i);radio.clear();keep(false);setIntent(i);route(i);
    }
    @Override protected void onStart(){
        super.onStart();WatchService.listen(this);refreshPending=false;updated();
    }
    @Override protected void onResume(){super.onResume();updated();}
    @Override public void updated(){
        if(refreshPending)return;
        refreshPending=true;
        ui.post(()->{
            refreshPending=false;
            if(isDestroyed()||isFinishing())return;
            showHush();
            String warning=WatchService.takeFailure();
            if(warning!=null){
                if(!radio.busy()&&!radio.scanning()){home(warning);return;}
                else Toast.makeText(this,warning,Toast.LENGTH_LONG).show();
            }
            if(detailsTag!=null&&(WatchService.get(detailsTag)!=null)!=detailsRunning){
                shield(detailsTag);return;
            }
            for(Runnable r:new ArrayList<>(live))r.run();
            if(scanPage&&signals&&radio.scanning())for(String a:store.tags()){
                WatchService.Session s=WatchService.get(a);
                if(s!=null&&s.connected()&&s.rssi!=0)found(a,s.rssi);
            }
        });
    }
    @Override public boolean button(String tag,int value){return false;}
    private void dynamic(Runnable r){live.add(r);r.run();}
    private void back(){action(tr("Zurück","Back"),0,this::goBack);}
    private void page(String title){page(title,()->home(""));}
    private void page(String title,Runnable prev){
        live.clear();scanPage=false;detailsTag=null;
        frame(title,prev,radio.busy()?null:()->{radio.endScan();keep(false);help();});
    }
    @Override void goBack(){
        if(radio.busy()){radio.silence(true);return;}
        radio.endScan();keep(false);
        super.goBack();
    }
    private void remote(String a,boolean camera){
        WatchService.hush();
        // Local playback, deletion and manual capture work without a Bluetooth link.
        Intent i=new Intent(this,RemoteActivity.class);
        i.putExtra(WatchService.EXTRA,a).putExtra("photo",camera);startActivity(i);
    }
    private String when(long time){
        if(time==0)return tr("Noch kein Kontakt","Not seen yet");
        return new java.text.SimpleDateFormat("dd.MM.yyyy  ·  HH:mm",de?Locale.GERMANY:Locale.UK).format(new Date(time));
    }
    private String power(String addr){
        int n=store.battery(addr);
        return n<0?"":(tr("Batterie ","Battery ")+n+" %");
    }
    private String state(String a){
        WatchService.Session s=WatchService.get(a);
        if(s==null)return tr("Schutz aus","Monitoring off");
        switch(s.state.phase()){
            case STARTING:return tr("Verbindet …","Connecting …");
            case CHECKING:return tr("Prüfe Verbindung …","Checking link …");
            case MISSING:return tr("Getrennt · Suche läuft","Disconnected · Searching");
            case CONNECTED:return tr("Verbunden","Connected");
            default:return tr("Schutz aus","Monitoring off");
        }
    }
    private String signal(int value){
        if(value>=-53)return tr("Sehr stark","Very strong");
        if(value>=-67)return tr("Stark","Strong");
        if(value>=-80)return tr("Mittel","Medium");
        return tr("Schwach","Weak");
    }
    private int stateColor(String a){
        WatchService.Session s=WatchService.get(a);
        return s==null?MUTED:s.connected()?OK:RUST;
    }
    private void tagCard(String a){
        LinearLayout c=box(col,FAINT,14,14);
        LinearLayout header=row(c,0);
        glyph(header,Mark.TAG,RUST,WHITE,44,26,null,null);
        LinearLayout title=box(header,0,0,0);title.setLayoutParams(flex(11));
        TextView name=text(title,label(a),18,INK,0,true);
        name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);
        title.setOnClickListener(v->manage(a));
        title.setContentDescription(tr("Verwalten · ","Manage · ")+label(a));
        LinearLayout connection=row(title,4);
        TextView info=text(connection,"",13,MUTED,0,false);info.setLayoutParams(lp(AUTO,AUTO,0));
        TextView power=text(connection,"",13,MUTED,0,false);power.setLayoutParams(lp(AUTO,AUTO,0));
        power.setCompoundDrawablePadding(dp(4));power.setPadding(dp(9),0,0,0);
        glyph(header,Mark.DOTS,INK,0,48,22,tr("Verwalten · ","Manage · ")+label(a),()->manage(a));
        LinearLayout acts=row(c,12);
        Button ring=half(acts,tr("Klingeln","Ring"),RED,Mark.BELL,0,()->ready(false,()->beginRing(a,false)));
        ring.setContentDescription(label(a)+tr(" klingeln lassen"," ring"));
        Button guard=half(acts,tr("Schutz","Protect"),WHITE,Mark.SHIELD,9,()->shield(a));
        Button geo=item(c,Mark.PIN,tr("Letzter Standort","Last location"),()->where(a,()->home("")));
        dynamic(()->{
            WatchService.Session s=WatchService.get(a);
            String detail=state(a);
            boolean displayBattery=store.battery(a)>=0&&(s==null||s.connected());
            boolean large=getResources().getConfiguration().fontScale>=1.35f||getResources().getConfiguration().screenWidthDp<350;
            connection.setOrientation(large?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
            power.setPadding(large?0:dp(9),large?dp(3):0,0,0);
            info.setText(detail);info.setTextColor(stateColor(a));
            power.setVisibility(displayBattery?View.VISIBLE:View.GONE);
            if(displayBattery){
                power.setText(store.battery(a)+" %");power.setContentDescription(power(a));
                power.setCompoundDrawablesRelative(new Mark(Mark.BATTERY,store.battery(a)<=15?RUST:MUTED,dp(18)),null,null,null);
            }
            guard.setText(s==null?tr("Schutz","Protect"):tr("Details","Details"));
            guard.setContentDescription(guard.getText()+" · "+label(a));
            geo.setVisibility(store.place(a)!=null?View.VISIBLE:View.GONE);
            boolean canRing=s==null||s.connected();
            ring.setEnabled(canRing);ring.setAlpha(canRing?1:.48f);
        });
    }
    private void home(String msg){
        ArrayList<String> tags=store.tags();
        page(tags.isEmpty()?tr("Deinen Tag verbinden","Connect your tag"):tr("Meine Tags","My tags"),null);
        configTag=null;
        if(!msg.isEmpty())notice(msg);
        if(tags.isEmpty()){
            LinearLayout card=box(col,FAINT,17,17);
            glyph(card,Mark.TAG,RUST,WHITE,52,32,null,null);
            text(card,tr("1   Einschalten","1   Power on"),18,INK,15,true);
            text(card,tr("Taste 3 Sekunden halten. Zwei kurze Töne bedeuten ein, ein langer Ton bedeutet aus.","Hold the button for 3 seconds. Two short beeps mean on. One long beep means off."),15,MUTED,6,false);
            text(card,tr("2   Danebenlegen","2   Place it nearby"),18,INK,17,true);
            text(card,tr("Nur deinen Tag einschalten. Bluetooth auf zuvor verbundenen Handys kurz ausschalten.","Switch on only your tag. Temporarily turn off Bluetooth on phones previously connected to it."),15,MUTED,6,false);
        }
        for(String addr:tags)tagCard(addr);
        if(!tags.isEmpty()){
            LinearLayout links=box(col,0,2,12);
            item(links,Mark.WAVE,tr("Signal prüfen","Check signal"),()->ready(true,()->search(true)));
            divider(links,0);
            item(links,Mark.PHOTO,tr("Foto & Sprachnotizen","Camera & voice memos"),this::extras);
        }
        icon(action(tags.isEmpty()?tr("Tag suchen","Find a tag"):tr("Tag hinzufügen","Add a tag"),tags.isEmpty()?RED:DARK,()->ready(true,()->search(false))),Mark.ADD);
        action(tr("Code eingeben","Enter a code"),0,this::enterCode);
        if(tags.isEmpty())tip(tr("Für Respot AP864097. Klingeln funktioniert in Bluetooth-Reichweite, auch ohne Internet.","For Respot AP864097. Ring within Bluetooth range, even without internet."));
    }
    private void extras(){
        page(tr("Fernbedienung","Remote control"));
        tip(tr("Wähle deinen Tag. Die Taste funktioniert nur, solange die jeweilige Ansicht geöffnet ist.","Choose a tag. Its button controls the camera or recorder only while that screen is open."));
        for(String a:store.tags()){
            LinearLayout card=box(col,FAINT,15,14);
            text(card,label(a),18,INK,0,true);
            item(card,Mark.PHOTO,tr("Kamera auslösen","Camera remote"),()->remote(a,true));
            divider(card,0);
            item(card,Mark.MIC,tr("Sprachnotizen","Voice memos"),()->remote(a,false));
        }
        back();
    }
    private void help(){
        page(tr("Hilfe und Datenschutz","Help and privacy"));
        action(tr("Switch to English","Auf Deutsch wechseln"),PALE,()->{
            de=!de;store.conf.edit().putBoolean("de",de).apply();WatchService.refresh();home("");
        });
        section(tr("Kein Treffer?","No results?"));
        tip(tr("Lege den eingeschalteten Tag neben das Handy. Beende andere Such-Apps und trenne andere Handys vom Tag. Suche in Tag Finder, nicht im Bluetooth-Menü.","Place the powered tag beside the phone. Close other finder apps and disconnect other phones. Search in Tag Finder, not in Bluetooth settings."));
        tip(Radio.passive()?tr("Dein Handy unterstützt die passive Suche. Wähle nur deinen Tag und bestätige den Testton.","This phone supports passive scanning. Select only your tag and confirm the test sound."):
            tr("Falls die Standardsuche scheitert, speichere den Tag auf einem kompatiblen Handy. Unter „…“ findest du dort den privaten Übernahmecode.","If standard scanning fails, save the tag on a compatible phone. Tap “…” there to find its private transfer code."));
        section(tr("Schutz unterwegs","When you leave"));
        tip(tr("Starte den Schutz in der App. Die laufende Mitteilung zeigt, dass er aktiv ist. Nach einem Neustart, einem erzwungenen Stopp oder ausgeschaltetem Bluetooth musst du ihn neu starten. Stromsparmodi können Warnungen verzögern.","Start protection in the app. An ongoing notification shows that it is active. Restart it after reboot, force stop or turning Bluetooth off. Power saving can delay warnings."));
        tip(tr("Drücke bei aktivem „Handy finden“ zweimal kurz auf die Taste. Lautstärke, Lautlosmodus und „Nicht stören“ gelten weiterhin.","With Find my phone enabled, quickly press the button twice. Volume, silent mode and Do Not Disturb still apply."));
        section(tr("Deine Daten","Your data"));
        tip(tr("Namen, Bluetooth-Adressen, Batterie und letzter Kontakt bleiben auf dem Handy. Der optionale Standort ist der jeweils letzte Messpunkt des Handys bei bestehender Verbindung. Der Tag hat kein GPS. Beim Öffnen der Karte erhält OpenStreetMap deine IP-Adresse und den angezeigten Kartenausschnitt. Den genauen Punkt zeichnet Tag Finder auf deinem Handy.","Names, Bluetooth addresses, battery and last contact stay on your phone. The optional saved location is the last phone fix while connected. The tag has no GPS. Opening the map sends your IP address and the requested map area to OpenStreetMap. Tag Finder draws your exact pin locally."));
        tip(tr("Sprachnotizen bleiben in der App. Fotos werden separat gespeichert. Unter „…“ kannst du den Tag mit Standort und Notizen entfernen. Ein Code ist kein Eigentumsnachweis. Halte ihn privat.","Voice memos stay in the app. Photos are saved separately. Use “…” to remove a tag, its location and memos. Keep transfer codes private. They do not prove ownership."));
        tip(tr("Keine Werbung oder Analyse. Nur die Kartenansicht braucht Internet. Bereits angezeigte Kartenausschnitte können im lokalen Zwischenspeicher bleiben.","No ads or analytics. Only the map needs internet access. Previously viewed map areas can remain in the local cache."));
        action(tr("Karten-Cache leeren","Clear map cache"),FAINT,()->{Tiles.purge(this);Toast.makeText(this,tr("Karten-Cache wird geleert.","Clearing map cache."),Toast.LENGTH_SHORT).show();});
        action(tr("App-Einstellungen","App settings"),FAINT,this::appSettings);
        tip("Tag Finder   ·   "+Brand.VERSION+"   ·   AP864097");
        back();
    }
    private void appSettings(){
        settings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
    }
    private Switch option(LinearLayout card,String title,String desc,boolean checked){
        Switch sw=new Switch(this);
        sw.setText(title);sw.setTextSize(16);sw.setTextColor(INK);sw.setTypeface(semibold);
        sw.setSwitchPadding(dp(10));sw.setMinHeight(dp(48));sw.setChecked(checked);
        card.addView(sw,lp(FILL,AUTO,0));text(card,desc,14,MUTED,1,false);
        return sw;
    }
    private void shield(String a){
        if(!store.contains(a)){home("");return;}
        WatchService.Session s=WatchService.get(a);
        page(s==null?tr("Schutz einrichten","Set up protection"):tr("Schutz und Standort","Protection and location"));
        detailsTag=a;detailsRunning=s!=null;configTag=a;
        LinearLayout c=box(col,FAINT,16,15);
        LinearLayout top=row(c,0);
        glyph(top,Mark.SHIELD,RUST,WHITE,46,26,null,null);
        LinearLayout info=box(top,0,0,0);info.setLayoutParams(flex(12));
        text(info,label(a),18,INK,0,true);
        TextView current=text(info,"",14,MUTED,4,true);
        TextView details=text(c,"",14,MUTED,10,false);
        dynamic(()->{
            current.setText(state(a));current.setTextColor(stateColor(a));
            WatchService.Session active=WatchService.get(a);
            boolean connected=active!=null&&active.connected();
            String summary=connected?(active.rssi!=0?signal(active.rssi)+"  ·  "+active.rssi+" dBm":""):
                store.last(a)==0?"":tr("Letzter Kontakt  ·  ","Last contact  ·  ")+when(store.last(a));
            if(!power(a).isEmpty())summary+=(summary.isEmpty()?"":"\n")+power(a)+(connected?"":"  ·  "+when(store.batteryTime(a)));
            details.setText(summary);details.setVisibility(summary.isEmpty()?View.GONE:View.VISIBLE);
        });
        if(s==null){
            if(store.place(a)!=null)item(c,Mark.PIN,tr("Letzter Standort","Last location"),()->where(a,()->shield(a)));
            section(tr("Bei Verbindungsverlust","If the connection drops"));
            tip(tr("Nach dieser Wartezeit warnt dich dein Handy und sucht weiter.","Your phone alerts you if the tag stays disconnected for this long, then keeps trying to reconnect."));
            LinearLayout options=row(col,12);
            int[] choice={store.delay(a)};
            Button[] tabs=new Button[3];
            int[] delays={10,20,45};
            Runnable updateTabs=()->{
                for(int i=0;i<tabs.length;i++){
                    boolean on=choice[0]==delays[i];
                    tabs[i].setSelected(on);decorate(tabs[i],on?DARK:FAINT);
                }
            };
            for(int i=0;i<delays.length;i++){
                final int d=delays[i];
                Button pick=button(options,d+" s",FAINT,()->{choice[0]=d;updateTabs.run();});
                tabs[i]=pick;pick.setLayoutParams(flex(i==0?0:8));
                pick.setContentDescription(d+tr(" Sekunden"," seconds"));
            }
            updateTabs.run();
            LinearLayout advanced=box(col,FAINT,14,15);
            Switch pin=option(advanced,tr("Standort merken","Save last location"),
                tr("Speichert nur den letzten Ort des Handys bei Verbindung. Der Tag hat kein GPS.","Only your phone’s last location while connected is stored locally. No live tag tracking."),store.pin(a));
            divider(advanced,13);
            Switch phone=option(advanced,tr("Handy finden","Find my phone"),
                tr("Zweimal kurz die Tag-Taste drücken. Der Lautlosmodus bleibt aktiv.","While connected, quickly press the tag twice. Your phone’s sound and silent settings apply."),store.key(a));
            icon(action(tr("Schutz starten","Start monitoring"),RED,()->{
                store.settings(a,pin.isChecked(),phone.isChecked(),choice[0]);
                enable(a);
            }),Mark.SHIELD);
            tip(tr("Die laufende Mitteilung bleibt sichtbar, auch bei gesperrtem Handy. Bluetooth und Standort können mehr Akku verbrauchen.","An ongoing notification stays visible, even with the screen locked. Bluetooth and location can use more battery."));
        }else{
            TextView detail=tip("");
            dynamic(()->{
                String line;
                if(s.connected())line=tr("Bei einer Unterbrechung warnen wir dich nach ","You’ll be alerted after ")+store.delay(a)+tr(" Sekunden."," seconds disconnected.");
                else if(s.state.phase()==WatchState.Phase.STARTING)line=tr("Halte den eingeschalteten Tag in der Nähe. Der Schutz beginnt nach der ersten Verbindung.","Keep the powered tag nearby. Alerts start after the first connection.");
                else line=tr("Wir versuchen automatisch, deinen Tag wieder zu verbinden.","We’re trying to reconnect to your tag automatically.");
                detail.setText(line);
            });
            LinearLayout location=box(col,FAINT,15,14);
            text(location,tr("Letzter Standort","Last location"),17,INK,0,true);
            TextView line=text(location,"",14,MUTED,8,false);
            Button map=item(location,Mark.PIN,tr("Standort ansehen","View location"),()->where(a,()->shield(a)));
            Button settings=item(location,Mark.GEAR,tr("Standort aktivieren","Enable location"),()->settings(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
            dynamic(()->{
                Place place=store.place(a);
                boolean pending=s.pin&&s.connected()&&!s.hasCurrentFix();
                boolean disabled=s.pin&&!PhoneFixes.enabled(this);
                String sub="";
                if(!s.pin)sub=tr("Speichern ist aus.","Saving is off.");
                else if(!PhoneFixes.allowed(this))sub=tr("Standortzugriff fehlt. Starte den Schutz erneut.","Location permission missing. Restart monitoring.");
                else if(disabled)sub=tr("Standort ist am Handy ausgeschaltet.","Phone location is off.");
                else if(pending)sub=tr("Warte auf einen neuen Messpunkt. Am Fenster oder draußen ist der Empfang oft besser.","Waiting for a new fix. Try near a window or outside.");
                else if(place==null)sub=tr("Noch kein Messpunkt verfügbar.","No location available yet.");
                if(place!=null)sub+=(sub.isEmpty()?"":"\n")+when(place.time)+"  ·  ±"+Math.max(1,Math.round(place.accuracy))+" m";
                line.setText(sub);map.setVisibility(place!=null?View.VISIBLE:View.GONE);
                settings.setVisibility(disabled?View.VISIBLE:View.GONE);
            });
            if(s.findPhone){
                TextView keyText=tip("");
                dynamic(()->keyText.setText(!s.connected()?tr("Handy finden benötigt eine Verbindung.","Find my phone requires a connection."):
                    s.buttons?tr("Handy finden ist aktiv. Drücke die Taste am Tag zweimal kurz.","Find my phone is on. Quickly press the tag button twice."):
                    tr("Keine Verbindung zur Tag-Taste.","The tag button isn’t connected.")));
            }
            Button ring=icon(action(tr("Klingeln","Ring"),RED,()->ready(false,()->beginRing(a,false))),Mark.BELL);
            dynamic(()->ring.setVisibility(s.connected()?View.VISIBLE:View.GONE));
            icon(action(tr("Schutz beenden","Stop monitoring"),DARK,()->{
                WatchService.stop(a);home(tr("Schutz für diesen Tag beendet.","Monitoring stopped for this tag."));
            }),Mark.STOP);
            tip(tr("Zum Ändern der Optionen den Schutz beenden und neu starten. Nach einem Handy-Neustart ist er aus.","To change options, stop and restart monitoring. It stops when the phone restarts."));
        }
        back();
    }
    private void enable(String a){
        if(!store.contains(a)||WatchService.get(a)!=null){home("");return;}
        if(WatchService.count()>=WatchService.LIMIT){
            home(tr("Bis zu vier Tags gleichzeitig. Beende zuerst einen anderen Schutz.","Up to four tags at once. Stop monitoring another tag first."));return;
        }
        configTag=a;ready(false,()->{
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(NOTIFY)!=0){
                allowGuard=()->enable(a);requestPermissions(new String[]{NOTIFY},21);return;
            }
            if(!Alerts.permitted(this)){explain(a,true);return;}
            if(store.pin(a)&&!PhoneFixes.allowed(this)){
                allowGuard=()->enable(a);requestPermissions(new String[]{COARSE,FINE},22);return;
            }
            if(store.pin(a)&&!PhoneFixes.enabled(this)){explain(a,false);return;}
            if(!WatchService.start(this,a)){
                home(tr("Schutz konnte nicht starten. Versuche es mit geöffneter App erneut.","Could not start monitoring. Try again with the app open."));return;
            }
            page(tr("Schutz wird gestartet …","Starting monitoring …"));
            detailsTag=a;detailsRunning=false;
            ui.postDelayed(()->{if(a.equals(detailsTag)&&!detailsRunning)shield(a);},2200);
            updated();
        });
    }
    private void explain(String a,boolean notification){
        page(notification?tr("Mitteilungen erlauben","Allow notifications"):tr("Standort ist optional","Location is optional"),()->shield(a));
        if(notification){
            tip(tr("Ohne Mitteilungen kann das Handy dich bei Verbindungsverlust nicht zuverlässig warnen. Erlaube die Mitteilungen für Tag Finder und beide Schutzkanäle.","To warn you when a tag disconnects, enable notifications for Tag Finder and both protection channels."));
            action(tr("Mitteilungen öffnen","Open notifications"),RED,()->settings(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));
        }else{
            tip(tr("Zum Speichern eines neuen Standorts braucht die App während der Nutzung Zugriff auf den Standort. Ohne ihn kannst du dich weiterhin bei Verbindungsverlust warnen lassen.","Saving a new location requires location access while using the app. You can still receive separation alerts without it."));
            action(tr("Ohne Standort starten","Start without location"),RED,()->{store.settings(a,false,store.key(a),store.delay(a));enable(a);});
            if(!PhoneFixes.enabled(this))action(tr("Standort aktivieren","Enable location"),FAINT,()->settings(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
            else action(tr("App-Einstellungen","App settings"),FAINT,this::appSettings);
        }
        action(tr("Erneut versuchen","Try again"),FAINT,()->enable(a));back();
    }
    private void where(String addr,Runnable backTo){
        Place p=store.place(addr);if(p==null){shield(addr);return;}
        page(tr("Letzter Standort","Last location"),backTo);
        LinearLayout card=box(col,FAINT,18,16);
        glyph(card,Mark.PIN,WHITE,RED,44,25,null,null);
        text(card,label(addr),20,INK,15,true);
        text(card,when(p.time),16,DARK,10,true);
        text(card,tr("Genauigkeit ca. ±","Accuracy about ±")+Math.max(1,Math.round(p.accuracy))+" m",15,MUTED,7,false);
        tip(tr("Hier war dein Handy, als der Tag verbunden war. Der Anhänger hat kein GPS. Nach einer Trennung kann er sich weiterbewegen.","Your phone was here while the tag was connected. The tag has no GPS and may have moved since."));
        if(Math.abs(p.lat)<=Slippy.MAX){
            icon(action(tr("Auf Karte zeigen","Show on map"),RED,()->startActivity(new Intent(this,MapActivity.class)
                .putExtra(WatchService.EXTRA,addr).putExtra("point",p.encode()))),Mark.PIN);
        }else tip(tr("Dieser Ort liegt außerhalb des Kartenbereichs.","This location lies outside the map area."));
        tip(tr("Die Karte öffnet sich in Tag Finder. OpenStreetMap erhält deine IP-Adresse und den Kartenausschnitt. Die Markierung bleibt lokal.","The map opens in Tag Finder. OpenStreetMap receives your IP address and the visible area. The pin is drawn on your phone."));
        TextView coords=text(col,p.coordinates(),15,DARK,13,true);coords.setTextIsSelectable(true);
        action(tr("Standort löschen","Delete location"),FAINT,()->{
            WatchService.Session active=WatchService.get(addr);
            boolean stop=active!=null&&active.pin;
            new AlertDialog.Builder(this).setTitle(tr("Standort löschen?","Delete location?"))
                .setMessage(stop?tr("Der Schutz für diesen Tag wird dabei beendet. Du kannst ihn ohne Standort neu starten.","This stops monitoring for this tag. You can restart without location."):
                    tr("Der gespeicherte Messpunkt wird gelöscht.","The saved location will be deleted."))
                .setNegativeButton(tr("Abbrechen","Cancel"),null).setPositiveButton(tr("Löschen","Delete"),(d,w)->{
                    if(stop)WatchService.stop(addr);
                    store.settings(addr,false,store.key(addr),store.delay(addr));store.clearPlace(addr);Tiles.purge(this);
                    home(tr("Standort gelöscht.","Location deleted."));
                }).show();
        }).setTextColor(RUST);back();
    }
    private boolean legacy(){return Build.VERSION.SDK_INT<31;}
    private boolean locOn(){
        if(Build.VERSION.SDK_INT>=28)return getSystemService(LocationManager.class).isLocationEnabled();
        return Settings.Secure.getInt(getContentResolver(),Settings.Secure.LOCATION_MODE,0)!=0;
    }
    private void permissions(Runnable run,String... perms){
        pending=run;requestPermissions(perms,20);
    }
    private void ready(boolean scan,Runnable r){
        if(!radio.exists()){home(tr("Bluetooth LE ist auf diesem Gerät nicht verfügbar.","Bluetooth LE is unavailable on this device."));return;}
        if(legacy()&&scan&&checkSelfPermission(FINE)!=0){
            page(tr("Bluetooth-Suche","Bluetooth scan"));
            tip(tr("Android 8 bis 11 verlangt für die Bluetooth-Suche Zugriff auf den Standort. Für die Suche wird kein Standort gespeichert. Erlaube den Zugriff nur bei der Nutzung oder verwende einen Code.","Android 8–11 requires location access to scan for Bluetooth devices. A scan does not save your location. Allow access only while using the app, or enter a code."));
            action(tr("Weiter","Continue"),RED,()->permissions(()->ready(true,r),COARSE,FINE));back();return;
        }
        if(!legacy()&&((scan&&checkSelfPermission(SCAN)!=0)||checkSelfPermission(CONNECT)!=0)){
            permissions(()->ready(scan,r),SCAN,CONNECT);return;
        }
        if(!radio.on()){
            home(tr("Schalte Bluetooth ein und versuche es erneut.","Turn on Bluetooth and try again."));
            action(tr("Bluetooth öffnen","Bluetooth settings"),PALE,()->settings(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));return;
        }
        if(legacy()&&scan&&!locOn()){
            home(tr("Aktiviere für die Suche den Standort in den Einstellungen.","Enable Location in Settings to scan."));
            action(tr("Standort öffnen","Location settings"),PALE,()->settings(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));return;
        }
        r.run();
    }
    private void settings(Intent i){try{startActivity(i);}catch(ActivityNotFoundException e){home(tr("Bitte öffne die Einstellungen.","Please open Settings."));}}
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] a){
        if(code==21||code==22){
            Runnable resume=allowGuard;allowGuard=null;
            boolean ok=code==21?Alerts.permitted(this):PhoneFixes.allowed(this);
            if(ok&&resume!=null){resume.run();return;}
            if(configTag!=null&&store.contains(configTag)){
                String tag=configTag;
                explain(tag,code==21);
            }else home("");
            return;
        }
        if(code!=20)return;
        Runnable r=pending;pending=null;
        if((legacy()?checkSelfPermission(FINE)==0:(checkSelfPermission(SCAN)==0 && checkSelfPermission(CONNECT)==0))&&r!=null){r.run();return;}
        home(legacy()?tr("Die Suche benötigt auf diesem Handy die Standortberechtigung.","Scanning on this phone needs location permission."):
            tr("Bitte erlaube den Zugriff auf Geräte in der Nähe.","Please allow Nearby devices access."));
        action(tr("App-Einstellungen","App settings"),PALE,()->settings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));
    }
    private EditText input(String hint,int width){
        EditText ed=new EditText(this);ed.setTypeface(regular);ed.setSingleLine(true);ed.setHint(hint);ed.setHintTextColor(MUTED);ed.setTextColor(INK);
        ed.setFilters(new InputFilter[]{new InputFilter.LengthFilter(width)});ed.setMinHeight(dp(54));
        ed.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        col.addView(ed,lp(FILL,AUTO,13));return ed;
    }
    private void enterCode(){
        page(tr("Code eingeben","Enter a code"));
        tip(tr("Speichere deinen Tag zuerst in Tag Finder auf einem kompatiblen Handy. Tippe dort auf „…“ neben dem Tag. Der Code erscheint in der App, nicht auf der Verpackung.","First save your tag in Tag Finder on a compatible phone. Tap “…” beside the tag. The code comes from the app. You won’t find it on the packaging."));
        EditText ed=input("XXXX-XXXX-XXXX-XX",24);
        ed.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        action(tr("Code prüfen","Check code"),RED,()->{
            String a=Identity.decode(ed.getText().toString());
            if(a==null){ed.setError(tr("Prüfe den Code und die letzten beiden Zeichen.","Check the code, including its last two characters."));return;}
            if(prefs.contains(a)){home(tr("Dieser Tag ist bereits gespeichert.","This tag is already saved."));return;}
            check(a);
        });
        tip(tr("Verwende nur den Code deines eigenen Tags. Schalte Bluetooth auf dem anderen Handy kurz aus.","Use your own tag’s code only. Temporarily turn off Bluetooth on the other phone."));
        back();
    }
    private void manage(String a){
        page(tr("Tag verwalten","Manage tag"));
        EditText name=input(tr("Name","Name"),24);name.setText(label(a));name.selectAll();
        action(tr("Namen speichern","Save name"),RED,()->save(a,name));
        LinearLayout main=box(col,FAINT,12,16);
        item(main,Mark.SHIELD,tr("Schutz und Standort","Protection and location"),()->shield(a));
        item(main,Mark.PHOTO,tr("Kamera auslösen","Camera remote"),()->remote(a,true));
        item(main,Mark.MIC,tr("Sprachnotizen","Voice memos"),()->remote(a,false));
        LinearLayout card=box(col,FAINT,17,18);text(card,tr("Code für ein zweites Handy","Code for a second phone"),16,MUTED,0,true);
        TextView code=text(card,Identity.code(a),18,DARK,8,true);
        code.setTextIsSelectable(true);code.setTypeface(Typeface.MONOSPACE);
        text(card,tr("Auf dem zweiten Handy in Tag Finder „Code eingeben“ wählen. Der Code enthält die Bluetooth-Adresse. Halte ihn privat.","Select Enter a code in Tag Finder on the other phone. This code contains the tag’s Bluetooth address. Keep it private."),15,MUTED,8,false);
        action(tr("Tag entfernen","Remove tag"),FAINT,()->new AlertDialog.Builder(this).setTitle(tr("Tag entfernen?","Remove tag?"))
            .setMessage(tr("Auch der gespeicherte Standort und die Sprachnotizen zu diesem Tag werden gelöscht.","The saved location and voice memos for this tag will also be deleted."))
            .setNegativeButton(tr("Abbrechen","Cancel"),null).setPositiveButton(tr("Entfernen","Remove"),(d,w)->{
                WatchService.stop(a);new Alerts(this,store).clear(a);RemoteActivity.eraseMemos(this,a);store.remove(a);Tiles.purge(this);home(tr("Tag entfernt.","Tag removed."));
            }).show()).setTextColor(RUST);
        back();
    }
    private void save(String a,EditText field){
        String name=field.getText().toString().trim();
        if(name.isEmpty()){field.setError(tr("Bitte einen Namen eingeben.","Please enter a name."));return;}
        boolean fresh=!store.contains(a);
        prefs.edit().putString(a,name).apply();
        if(fresh){radio.rememberType(a);store.battery(a,radio.battery());store.seen(a,System.currentTimeMillis());}
        WatchService.refresh();home(tr("Gespeichert.","Saved."));
    }
    private void search(boolean signal){
        radio.endScan();seen.clear();choices.clear();signals=signal;
        page(signal?tr("Signal prüfen","Check signal"):tr("Tag suchen","Find a tag"));scanPage=true;
        tip(signal?tr("Gehe langsam durch den Raum. Ein stärkeres Signal kann bedeuten, dass der Tag näher ist. Wände beeinflussen den Empfang.","Move slowly. A stronger signal can mean you are getting closer. Walls and obstacles affect reception."):
            tr("Tippe auf deinen Tag. Bei mehreren Treffern prüfe durch Aus- und Einschalten und eine neue Suche, welcher dir gehört.","Tap your tag. If you see several, turn yours off and on and search again to identify it."));
        status=text(col,tr("Suche läuft · 20 Sekunden","Scanning · 20 seconds"),17,RED,17,true);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);
        col.addView(progress,lp(FILL,dp(9),10));
        results=box(col,0,0,6);action(tr("Zurück","Back"),0,()->{radio.endScan();keep(false);home("");});
        keep(true);
        if(signals)for(String a:store.tags()){
            WatchService.Session active=WatchService.get(a);
            if(active!=null&&active.connected()&&active.rssi!=0)found(a,active.rssi);
        }
        radio.scan();
    }
    @Override public void found(String a,int rssi){
        if(!scanPage||signals&&!prefs.contains(a))return;
        if(!seen.containsKey(a)&&seen.size()>=30)return;
        seen.put(a,rssi);
        boolean saved=prefs.contains(a);
        if(!choices.containsKey(a)){
            Button row=button(results,"",saved?PALE:RED,()->{
                radio.endScan();keep(false);
                if(prefs.contains(a))home(tr("Dieser Tag ist bereits gespeichert.","This tag is already saved."));else check(a);
            });
            if(signals)row.setClickable(false);
            choices.put(a,row);
        }
        String id=saved?label(a)+(signals?"":tr(" · gespeichert"," · saved")):"Tag "+suffix(a);
        choices.get(a).setText(id+(signals?"\n"+signal(rssi)+"  ·  ":"     ")+rssi+" dBm");
        status.setText(tr("Gefunden · ","Found · ")+seen.size()+tr("     Suche läuft","     Scanning"));
    }
    @Override public void scanDone(int code){
        if(!scanPage)return;
        keep(false);progress.setVisibility(View.GONE);
        if(code!=0)status.setText(tr("Suche fehlgeschlagen. Prüfe Bluetooth und warte 30 Sekunden.","Scan failed. Check Bluetooth and wait 30 seconds."));
        else if(seen.isEmpty())status.setText(tr("Kein passender Tag gefunden. Prüfe den Einschaltton und versuche es erneut.","No matching tag found. Check the power-on beeps and try again."));
        else status.setText(tr("Suche beendet · ","Scan complete · ")+seen.size()+tr(" gefunden"," found"));
        button(results,tr("Erneut suchen","Search again"),DARK,()->ready(true,()->search(signals)));
        if(seen.isEmpty()&&!Radio.passive())button(results,tr("Code eingeben","Enter a code"),PALE,this::enterCode);
    }
    private void check(String a){
        page(tr("Tag prüfen","Test tag"));notice(tr("Ausgewählt  ·  ","Selected  ·  ")+suffix(a));
        tip(tr("Teste nur deinen eigenen Tag. Er klingelt kurz. Halte ihn dabei von deinen Ohren fern.","Only test your own tag. It will ring briefly. Keep it away from your ears."));
        action(tr("Klingeltest","Test ring"),RED,()->ready(false,()->beginRing(a,true)));
        back();
    }
    private void heard(String a){
        page(tr("Hat dein Tag geklingelt?","Did your tag ring?"));
        tip(tr("Speichere den Tag nur, wenn du den Ton an deinem Anhänger gehört hast.","Only save the tag if you heard your own tag ring."));
        text(col,tr("Name des Tags","Tag name"),15,MUTED,18,true);
        EditText name=input(tr("z. B. Schlüssel","e.g. Keys"),24);name.setText("Tag "+suffix(a));name.setSelectAllOnFocus(true);
        action(tr("Ja, speichern","Yes, save"),RED,()->save(a,name));
        action(tr("Nein, verwerfen","No, discard"),0,()->home(tr("Kein Tag hinzugefügt.","No tag added.")));
    }
    private void beginRing(String a,boolean adding){
        selected=a;confirm=adding;
        radio.ring(a);if(!radio.busy())return;
        page(label(a));status=text(col,tr("Verbindung läuft …","Connecting …"),19,RED,16,true);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);
        col.addView(progress,lp(FILL,dp(9),12));
        cancel=action(tr("Stopp","Stop"),RUST,()->{confirm=false;radio.silence(true);});keep(true);
    }
    @Override public void soundStarted(){status.setText(tr("Klingelbefehl gesendet","Ring command sent"));}
    @Override public void done(Radio.Outcome outcome){
        keep(false);
        switch(outcome){
            case SENT: if(confirm)heard(selected);else{
                store.battery(selected,radio.battery());store.seen(selected,System.currentTimeMillis());
                home(tr("Klingel- und Stoppbefehl gesendet.","Ring and stop commands sent."));
            }break;
            case CANCEL:home(tr("Abgebrochen.","Cancelled."));break;
            case WRITE:home(tr("Übertragung fehlgeschlagen. Prüfe den Tag.","Command failed. Please check the tag."));break;
            case SERVICE:home(tr("Dieses Gerät unterstützt den Klingeltest nicht.","This device does not support the ring test."));break;
            default:home(tr("Keine Verbindung. Prüfe, ob der Tag eingeschaltet, in der Nähe und frei ist.","Couldn’t connect. Check that the tag is on, nearby and disconnected from other phones."));
        }
    }
    @Override protected void onStop(){
        WatchService.unlisten(this);ui.removeCallbacksAndMessages(null);
        if(radio.scanning()||radio.busy()){radio.clear();keep(false);home(tr("Vorgang beendet.","Operation ended."));}
        super.onStop();
    }
    @Override protected void onDestroy(){radio.clear();super.onDestroy();}
}
