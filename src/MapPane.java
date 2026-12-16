package app.tagfinder.ap864097;

import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import java.util.*;

/** A native tile layer and a local accuracy circle. No scripts, embedded browser or geocoder. */
final class MapPane extends View {
    interface State {void mapState(boolean waiting,boolean error,boolean cooling,boolean showPlus,boolean showMinus);}
    private static final double LOW=2,HIGH=19;
    private double centerX,centerY,zoom;
    private long loadAt;
    private final double pinX,pinY;
    private final int startZoom;
    private final Place pin;
    private final State state;
    private final float density,unit;
    private final boolean de;
    private final Paint image=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect=new RectF();
    private final Path marker=new Path();
    private final ScaleGestureDetector scale;
    private final GestureDetector drag;
    private Tiles tiles;
    private boolean multi;
    private int priorState=-1;
    private final Runnable tick=this::invalidate;
    MapPane(Context ctx,Place point,boolean german,State listener){
        super(ctx);pin=point;state=listener;de=german;
        density=getResources().getDisplayMetrics().density;
        unit=256*density;
        pinX=Slippy.x(point.lon);pinY=Slippy.y(point.lat);
        startZoom=Slippy.initial(point.lat,point.accuracy);
        centerX=pinX;centerY=pinY;zoom=startZoom;
        marker.moveTo(0,0);marker.cubicTo(-2,-6,-16,-15,-16,-26);
        marker.cubicTo(-16,-47,16,-47,16,-26);marker.cubicTo(16,-15,2,-6,0,0);marker.close();
        scale=new ScaleGestureDetector(ctx,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){
                double factor=d.getScaleFactor();
                if(Double.isFinite(factor)&&factor>0)zoom(zoom+Math.log(factor)/Math.log(2),d.getFocusX(),d.getFocusY());
                return true;
            }
        });
        scale.setQuickScaleEnabled(false);
        drag=new GestureDetector(ctx,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy){
                if(!multi&&!scale.isInProgress()&&b.getPointerCount()==1){
                    double pixels=world();
                    centerX=Slippy.wrap(centerX+dx/pixels);
                    centerY=Slippy.clamp(centerY+dy/pixels,0,1);defer();
                }
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e){
                zoom(zoom+1,e.getX(),e.getY());return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e){performClick();return true;}
        });
        setBackgroundColor(0xffeeefeb);
        setContentDescription(de?"OpenStreetMap mit dem zuletzt gespeicherten Standort":"OpenStreetMap with the last saved location");
        setFocusable(true);
    }
    void start(){
        if(tiles!=null)return;
        tiles=new Tiles(getContext(),this::invalidate);
        priorState=-1;loadAt=0;invalidate();
    }
    void stop(){
        if(tiles!=null){tiles.close();tiles=null;}
        removeCallbacks(tick);
    }
    void retry(){if(tiles!=null)tiles.retry();}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN)multi=false;
        if(e.getPointerCount()>1)multi=true;
        scale.onTouchEvent(e);drag.onTouchEvent(e);
        if(e.getActionMasked()==MotionEvent.ACTION_UP)defer();
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    private double world(){return unit*Math.pow(2,zoom);}
    private void defer(){
        loadAt=SystemClock.uptimeMillis()+170;removeCallbacks(tick);postDelayed(tick,180);invalidate();
    }
    private void zoom(double desired,float x,float y){
        double old=world();
        zoom=Slippy.clamp(desired,LOW,HIGH);
        double delta=1/old-1/world();
        centerX=Slippy.wrap(centerX+(x-getWidth()*.5)*delta);
        centerY=Slippy.clamp(centerY+(y-getHeight()*.5)*delta,0,1);
        defer();
    }
    void home(){centerX=pinX;centerY=pinY;zoom=startZoom;defer();}
    void change(int step){zoom(Math.rint(zoom)+step,getWidth()/2f,getHeight()/2f);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        if(tiles==null||getWidth()==0||getHeight()==0)return;
        int w=getWidth(),h=getHeight(),z=(int)Math.round(zoom),span=1<<z;
        double pixels=world(),tile=pixels/span,left=centerX*pixels-w*.5,top=centerY*pixels-h*.5;
        int x0=(int)Math.floor(left/tile),x1=(int)Math.ceil((left+w)/tile);
        int y0=Math.max(0,(int)Math.floor(top/tile)),y1=Math.min(span,(int)Math.ceil((top+h)/tile));
        boolean fail=false,pending=false;
        Set<String> needed=new LinkedHashSet<>();
        if(y1>y0)needed.add(Slippy.id(z,(int)Math.floor(centerX*span),Math.min(y1-1,(int)Math.floor(centerY*span))));
        for(int j=y0;j<y1;j++)for(int i=x0;i<x1;i++){
            int l=(int)Math.round(i*tile-left),t=(int)Math.round(j*tile-top);
            int r=(int)Math.round((i+1)*tile-left),b=(int)Math.round((j+1)*tile-top);
            rect.set(l,t,r,b);
            String key=Slippy.id(z,i,j);needed.add(key);
            Bitmap bmp=tiles.get(key);
            if(bmp!=null)c.drawBitmap(bmp,null,rect,image);
            else{
                if(tiles.failed(key)||tiles.cooling())fail=true;else pending=true;
                Bitmap parent=z>2?tiles.get(Slippy.id(z,i>>1,j>>1)):null;
                if(parent!=null){
                    int xx=(i&1)*128,yy=(j&1)*128;
                    c.drawBitmap(parent,new Rect(xx,yy,xx+128,yy+128),rect,image);
                }else{
                    paint.setColor(((i+j)&1)==0?0xffefefea:0xffe6e8e4);paint.setStyle(Paint.Style.FILL);c.drawRect(rect,paint);
                }
            }
        }
        if(SystemClock.uptimeMillis()>=loadAt)tiles.display(needed);
        float x=(float)(w*.5+Slippy.offset(pinX,centerX)*pixels),y=(float)(h*.5+(pinY-centerY)*pixels);
        float radius=(float)(pin.accuracy/Slippy.metres(pin.lat,pixels));
        paint.setStyle(Paint.Style.FILL);
        if(Math.abs(x-w*.5)<radius+w&&Math.abs(y-h*.5)<radius+h){
            paint.setColor((Screen.RED&0xffffff)|0x20000000);c.drawCircle(x,y,radius,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setColor((Screen.RUST&0xffffff)|0xb4000000);paint.setStrokeWidth(1.3f*density);
            c.drawCircle(x,y,radius,paint);
        }
        if(x>=-18*density&&x<w+18*density&&y>=0&&y<h+44*density){
            c.save();c.translate(x,y);c.scale(density,density);
            paint.setStyle(Paint.Style.FILL);paint.setColor(0x36000000);c.drawOval(-7,-2,7,3,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(4);paint.setColor(Color.WHITE);
            paint.setStrokeJoin(Paint.Join.ROUND);c.drawPath(marker,paint);
            paint.setStyle(Paint.Style.FILL);paint.setColor(Screen.RED);c.drawPath(marker,paint);
            paint.setColor(Color.WHITE);c.drawCircle(0,-26,6,paint);c.restore();
        }
        scaleBar(c,Slippy.metres(Slippy.lat(centerY),pixels));
        int code=(pending?1:0)+(fail?2:0)+(zoom<HIGH?4:0)+(zoom>LOW?8:0)+(tiles.cooling()?16:0);
        if(priorState!=code){
            priorState=code;final boolean loading=pending,error=fail;
            post(()->{if(tiles!=null&&code==priorState)state.mapState(loading,error,tiles.cooling(),zoom<HIGH,zoom>LOW);});
        }
    }
    private void scaleBar(Canvas c,double metresPerPixel){
        double target=metresPerPixel*84*density;
        double power=Math.pow(10,Math.floor(Math.log10(target)));
        int distance=(int)Math.round(power*(target>=power*5?5:target>=power*2?2:1));
        String text=distance>=1000?(distance/1000)+" km":distance+" m";
        float length=(float)(distance/metresPerPixel/density);
        c.save();c.translate(11*density,getHeight()-71*density);c.scale(density,density);
        paint.setColor(0xeaffffff);paint.setStyle(Paint.Style.FILL);
        c.drawRoundRect(0,0,Math.max(58,length+14),28,5,5,paint);
        paint.setColor(Screen.INK);paint.setTextSize(11);paint.setTypeface(Typeface.DEFAULT_BOLD);
        c.drawText(text,7,14,paint);paint.setStrokeWidth(1.35f);
        c.drawLine(7,22,7+length,22,paint);c.drawLine(7,18,7,22,paint);
        c.drawLine(7+length,18,7+length,22,paint);c.restore();
    }
}
