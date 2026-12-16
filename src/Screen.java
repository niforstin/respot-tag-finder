package app.tagfinder.ap864097;
import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

abstract class Screen extends Activity {
    static final int RED=Brand.ACCENT,DARK=Brand.STRONG,INK=Brand.INK,MUTED=Brand.MUTED,
        PALE=Brand.PALE,PAPER=0xffffffff,WHITE=0xffffffff,RUST=Brand.PRESSED,FAINT=Brand.FAINT,
        LINE=0xffe5e3e3,OK=0xff11654c,MINT=0xffe3f3eb;
    static final int FILL=-1,AUTO=-2;
    Typeface regular,semibold,display;
    TagStore store;
    boolean de;
    LinearLayout col;
    ScrollView scroll;
    Runnable previous;
    private Button hush;
    private int aL,aR,aT,aB;
    private boolean registered;
    String tr(String german,String english){return de?german:english;}
    String suffix(String s){return TagStore.suffix(s);}
    String label(String addr){return store.label(addr);}
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    LinearLayout.LayoutParams lp(int w,int h,int top){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w,h);p.topMargin=dp(top);return p;
    }
    LinearLayout.LayoutParams flex(int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,AUTO,1);p.setMarginStart(dp(margin));return p;
    }
    GradientDrawable shape(int color,int radius){
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(dp(radius));return bg;
    }
    LinearLayout box(LinearLayout parent,int bg,int inset,int margin){
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
        if(bg!=0)card.setBackground(shape(bg,14));
        card.setPadding(dp(inset),dp(inset),dp(inset),dp(inset));parent.addView(card,lp(FILL,AUTO,margin));return card;
    }
    LinearLayout row(LinearLayout p,int gap){
        LinearLayout r=box(p,0,0,gap);r.setGravity(Gravity.CENTER_VERTICAL);r.setOrientation(LinearLayout.HORIZONTAL);return r;
    }
    void divider(LinearLayout p,int gap){
        View line=new View(this);line.setBackgroundColor(LINE);p.addView(line,lp(FILL,Math.max(1,dp(1)),gap));
    }
    TextView text(LinearLayout parent,String s,int size,int color,int top,boolean heavy){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setLineSpacing(dp(2),1);
        t.setIncludeFontPadding(false);t.setTypeface(heavy?semibold:regular);
        t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_LTR);
        parent.addView(t,lp(FILL,AUTO,top));return t;
    }
    TextView tip(String s){return text(col,s,15,MUTED,11,false);}
    TextView section(String s){return text(col,s,18,INK,20,true);}
    void notice(String s){
        LinearLayout box=box(col,PALE,14,14);TextView t=text(box,s,15,DARK,0,true);t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    }
    void decorate(Button b,int bg){
        b.setTextColor(bg==0?RUST:bg==WHITE||bg==PALE||bg==FAINT||bg==MINT?DARK:WHITE);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf((RUST&0xffffff)|0x20000000),shape(bg,10),shape(WHITE,10)));
    }
    Button button(LinearLayout p,String title,int bg,Runnable run){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(16);
        b.setTypeface(semibold);b.setMinHeight(dp(50));b.setMinimumHeight(dp(50));b.setMinWidth(0);b.setMinimumWidth(0);
        b.setPadding(dp(13),dp(10),dp(13),dp(10));b.setStateListAnimator(null);
        decorate(b,bg);
        p.addView(b,lp(FILL,AUTO,bg==0?2:11));b.setOnClickListener(v->run.run());return b;
    }
    Button action(String s,int bg,Runnable r){return button(col,s,bg,r);}
    Button icon(Button b,int type){
        b.setCompoundDrawablesRelative(new Mark(type,b.getCurrentTextColor(),dp(20)),null,null,null);
        b.setCompoundDrawablePadding(dp(7));return b;
    }
    Button half(LinearLayout p,String label,int bg,int type,int gap,Runnable r){
        Button b=button(p,label,bg,r);b.setLayoutParams(flex(gap));b.setTextSize(15);
        b.setPadding(dp(10),dp(9),dp(10),dp(9));
        if(getResources().getConfiguration().fontScale<1.17f&&getResources().getConfiguration().screenWidthDp>=350)icon(b,type);
        return b;
    }
    View glyph(LinearLayout p,int type,int fg,int bg,int size,int pixels,String description,Runnable click){
        ImageView v=new ImageView(this);v.setImageDrawable(new Mark(type,fg,dp(pixels)));
        v.setScaleType(ImageView.ScaleType.CENTER);v.setContentDescription(description);
        if(click!=null){
            v.setBackground(new RippleDrawable(ColorStateList.valueOf((RUST&0xffffff)|0x20000000),shape(bg,size/2),shape(WHITE,size/2)));
            v.setFocusable(true);v.setOnClickListener(view->click.run());
        }else if(bg!=0)v.setBackground(shape(bg,size/2));
        p.addView(v,lp(dp(size),dp(size),0));return v;
    }
    Button item(LinearLayout parent,int type,String label,Runnable run){
        Button b=button(parent,label,0,run);
        b.setTextColor(DARK);b.setTextSize(15);b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        b.setPadding(dp(3),dp(10),dp(4),dp(10));
        b.setCompoundDrawablesRelative(new Mark(type,RUST,dp(21)),null,new Mark(Mark.NEXT,MUTED,dp(16)),null);
        b.setCompoundDrawablePadding(dp(10));return b;
    }
    void logo(LinearLayout bar,int width){
        ImageView mark=new ImageView(this);
        mark.setImageResource(Brand.LOGO);mark.setContentDescription(Brand.LABEL);mark.setAdjustViewBounds(true);
        bar.addView(mark,lp(dp(Brand.SQUARE?38:width),Brand.SQUARE?dp(38):AUTO,0));
    }
    void frame(String title,Runnable back,Runnable guide){
        previous=back;
        InputMethodManager k=getSystemService(InputMethodManager.class);
        if(k!=null)k.hideSoftInputFromWindow(scroll.getWindowToken(),0);
        col.removeAllViews();scroll.scrollTo(0,0);
        LinearLayout bar=row(col,0);
        if(back!=null)glyph(bar,Mark.BACK,INK,0,48,22,tr("Zurück","Back"),this::goBack);
        TextView brand=text(bar,"Tag Finder",17,INK,0,true);brand.setLayoutParams(flex(0));
        brand.setMaxLines(1);brand.setEllipsize(TextUtils.TruncateAt.END);
        brand.setMinWidth(dp(1));
        if(guide!=null)glyph(bar,Mark.HELP,RUST,0,48,21,tr("Hilfe","Help"),guide);
        logo(bar,getResources().getConfiguration().screenWidthDp<350?84:101);
        divider(col,9);
        hush=icon(action(tr("Handy stummschalten","Stop phone sound"),DARK,WatchService::hush),Mark.STOP);
        showHush();
        if(title!=null){
            TextView t=text(col,title,28,INK,19,true);t.setTypeface(display);
            if(Build.VERSION.SDK_INT>=28)t.setAccessibilityHeading(true);
        }
        scroll.post(()->{if(!isFinishing())scroll.scrollTo(0,0);});
    }
    void showHush(){if(hush!=null)hush.setVisibility(WatchService.calling()?View.VISIBLE:View.GONE);}
    void keep(boolean on){
        if(on)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private void adjust(int w,int left,int top,int right,int bottom){
        int space=Math.max(dp(18),(w-left-right-dp(510))/2);
        scroll.setPadding(left,top,right,bottom);
        scroll.setClipToPadding(true);
        col.setPadding(space,dp(8),space,dp(26));
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        regular=getResources().getFont(R.font.inter400);
        semibold=getResources().getFont(R.font.inter600);
        display=getResources().getFont(R.font.lora500);
        store=new TagStore(this);de=store.de();
        scroll=new ScrollView(this);scroll.setBackgroundColor(PAPER);
        col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(col);setContentView(scroll);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            scroll.setOnApplyWindowInsetsListener((v,i)->{
                Insets s=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                aL=s.left;aR=s.right;aT=s.top;aB=s.bottom;adjust(v.getWidth(),aL,aT,aR,aB);return i;
            });
        }
        scroll.addOnLayoutChangeListener((v,l,t,r,bt,ol,ot,orr,ob)->{if(r-l!=orr-ol)adjust(r-l,aL,aT,aR,aB);});
        adjust(getResources().getDisplayMetrics().widthPixels,0,0,0,0);
    }
    @Override protected void onResume(){
        super.onResume();
        if(Build.VERSION.SDK_INT>=33&&!registered){
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,this::goBack);
            registered=true;
        }
    }
    @Override public void onBackPressed(){goBack();}
    void goBack(){if(previous!=null)previous.run();else finish();}
}
