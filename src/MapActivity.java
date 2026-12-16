package app.tagfinder.ap864097;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** The point is a snapshot from the detail screen. The map never asks for a phone fix. */
public final class MapActivity extends Screen {
    private MapPane map;
    private Button status,plus,minus;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        String tag=getIntent().getStringExtra(WatchService.EXTRA);
        Place point=Place.decode(getIntent().getStringExtra("point"));
        if(!store.contains(tag)||store.place(tag)==null||point==null||Math.abs(point.lat)>Slippy.MAX){finish();return;}
        LinearLayout wrap=new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);wrap.setBackgroundColor(WHITE);
        setContentView(wrap);
        if(Build.VERSION.SDK_INT>=30)wrap.setOnApplyWindowInsetsListener((v,i)->{
            Insets insets=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(insets.left,insets.top,insets.right,insets.bottom);return i;
        });
        LinearLayout header=row(wrap,0);header.setPadding(dp(4),dp(6),dp(12),dp(6));
        glyph(header,Mark.BACK,INK,0,48,22,tr("Zurück","Back"),this::finish);
        TextView title=text(header,tr("Letzter Standort","Last location"),17,INK,0,true);
        title.setLayoutParams(flex(3));
        logo(header,78);
        FrameLayout pane=new FrameLayout(this);
        wrap.addView(pane,new LinearLayout.LayoutParams(FILL,0,1));
        map=new MapPane(this,point,de,this::report);pane.addView(map,new FrameLayout.LayoutParams(FILL,FILL));
        LinearLayout controls=new LinearLayout(this);controls.setOrientation(LinearLayout.VERTICAL);
        controls.setBackground(shape(WHITE,13));controls.setElevation(dp(4));controls.setClipToOutline(true);
        FrameLayout.LayoutParams stack=new FrameLayout.LayoutParams(dp(48),AUTO,Gravity.END|Gravity.CENTER_VERTICAL);
        stack.rightMargin=dp(12);stack.bottomMargin=dp(16);pane.addView(controls,stack);
        plus=zoomButton(controls,"+",tr("Vergrößern","Zoom in"),1);
        divider(controls,0);
        minus=zoomButton(controls,"−",tr("Verkleinern","Zoom out"),-1);
        divider(controls,0);
        glyph(controls,Mark.PIN,RUST,WHITE,48,24,tr("Zum gespeicherten Punkt","Center on saved location"),map::home);
        TextView credits=new TextView(this);
        credits.setText("© OpenStreetMap contributors");credits.setTypeface(semibold);
        credits.setTextColor(0xff13486a);credits.setTextSize(11.5f);
        credits.setPaintFlags(credits.getPaintFlags()|Paint.UNDERLINE_TEXT_FLAG);
        credits.setBackgroundColor(0xfaffffff);credits.setPadding(dp(9),dp(6),dp(9),dp(6));credits.setGravity(Gravity.CENTER);
        credits.setOnClickListener(v->attribution());
        pane.addView(credits,new FrameLayout.LayoutParams(AUTO,AUTO,Gravity.BOTTOM|Gravity.END));
        status=new Button(this);
        status.setTypeface(semibold);status.setAllCaps(false);status.setTextSize(13);
        status.setMinHeight(dp(38));status.setMinimumHeight(dp(38));status.setElevation(dp(2));
        status.setPadding(dp(11),dp(6),dp(11),dp(6));status.setBackground(shape(WHITE,10));
        status.setOnClickListener(v->map.retry());
        status.setVisibility(View.GONE);
        FrameLayout.LayoutParams alert=new FrameLayout.LayoutParams(AUTO,AUTO,Gravity.TOP|Gravity.START);
        alert.setMargins(dp(10),dp(10),dp(72),0);pane.addView(status,alert);
        LinearLayout footer=box(wrap,0,14,0);
        TextView name=text(footer,store.label(tag),17,INK,0,true);name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        String time=new java.text.SimpleDateFormat("dd.MM.yyyy  ·  HH:mm",Locale.ROOT).format(new Date(point.time));
        text(footer,time+"    ±"+Math.max(1,Math.round(point.accuracy))+" m",14,MUTED,4,false);
        wrap.addOnLayoutChangeListener((v,l,t,r,bt,oldL,oldT,oldR,oldB)->{
            boolean compact=bt-t<dp(450);
            if(compact!=(footer.getVisibility()==View.GONE))footer.setVisibility(compact?View.GONE:View.VISIBLE);
            title.setText(compact?store.label(tag):tr("Letzter Standort","Last location"));title.setMaxLines(compact?1:2);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        });
    }
    private Button zoomButton(LinearLayout box,String symbol,String desc,int step){
        Button b=button(box,symbol,WHITE,()->map.change(step));
        b.setTextSize(21);b.setPadding(0,0,0,0);b.setContentDescription(desc);
        b.setLayoutParams(lp(dp(48),dp(48),0));return b;
    }
    private void report(boolean loading,boolean failed,boolean pause,boolean more,boolean less){
        plus.setEnabled(more);plus.setAlpha(more?1:.4f);minus.setEnabled(less);minus.setAlpha(less?1:.4f);
        status.setVisibility(failed||loading?View.VISIBLE:View.GONE);status.setEnabled(failed&&!pause);
        status.setTextColor(failed?RUST:DARK);
        status.setText(pause?tr("Karte vorübergehend nicht verfügbar","Map temporarily unavailable"):
            failed?tr("Keine Kartendaten für diesen Bereich · Erneut laden","Some tiles unavailable · Retry"):tr("Karte lädt …","Loading map …"));
    }
    private void attribution(){
        new AlertDialog.Builder(this).setTitle("© OpenStreetMap contributors")
            .setMessage(tr("Kartendaten unter der Open Database License (ODbL). Die Links öffnen den Browser.","Map data under the Open Database License (ODbL). Links open your browser."))
            .setNegativeButton(tr("Schließen","Close"),null)
            .setPositiveButton(tr("Lizenz","Licence"),(d,w)->link("copyright"))
            .setNeutralButton(tr("Fehler melden","Report an issue"),(d,w)->link("fixthemap")).show();
    }
    private void link(String path){
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.openstreetmap.org/"+path)));}
        catch(RuntimeException e){Toast.makeText(this,"www.openstreetmap.org/"+path,Toast.LENGTH_LONG).show();}
    }
    @Override protected void onResume(){super.onResume();if(map!=null)map.start();}
    @Override protected void onPause(){if(map!=null)map.stop();super.onPause();}
}
