package app.tagfinder.ap864097;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Compact, scalable pictograms drawn on a common 24-unit grid. */
final class Mark extends Drawable {
    static final int TAG=1,BELL=2,SHIELD=3,PIN=4,ADD=5,DOTS=6,BACK=7,PHOTO=8,MIC=9,
        WAVE=10,PHONE=11,CODE=12,NEXT=13,DONE=14,GEAR=15,STOP=16,SWAP=17,PLAY=18,HELP=19,BATTERY=20;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int kind,size;
    Mark(int symbol,int color,int pixels){
        kind=symbol;size=pixels;p.setColor(color);p.setStrokeWidth(1.85f);p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        setBounds(0,0,size,size);
    }
    private void line(Canvas c,float... xy){
        Path a=new Path();a.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2)a.lineTo(xy[i],xy[i+1]);
        c.drawPath(a,p);
    }
    @Override public void draw(Canvas c){
        c.save();Rect b=getBounds();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);
        Path path=new Path();
        switch(kind){
            case TAG:
                c.rotate(30,12,12);
                path.moveTo(6,7);path.cubicTo(7,-.2f,17,-.2f,18,7);path.lineTo(19.2f,14);
                path.cubicTo(20,25,4,25,4.8f,14);path.close();c.drawPath(path,p);
                c.drawCircle(12,14.7f,3.8f,p);p.setStyle(Paint.Style.FILL);c.drawCircle(12,6,1.3f,p);break;
            case BELL:
                path.moveTo(4,17);path.quadTo(6,15,6,10);path.cubicTo(6,.5f,18,.5f,18,10);
                path.quadTo(18,15,20,17);path.close();c.drawPath(path,p);c.drawArc(9,16,15,21,35,110,false,p);
                line(c,12,2,12,3);c.drawArc(2,2,22,22,197,28,false,p);c.drawArc(2,2,22,22,315,28,false,p);break;
            case SHIELD:
                path.moveTo(4,5);path.lineTo(12,2);path.lineTo(20,5);path.lineTo(20,11);
                path.quadTo(20,18,12,22);path.quadTo(4,18,4,11);path.close();c.drawPath(path,p);line(c,8.5f,11.5f,11,14,15.7f,9.3f);break;
            case PIN:
                path.moveTo(12,22);path.cubicTo(10,20,4,14,4,10);path.cubicTo(4,-.7f,20,-.7f,20,10);path.cubicTo(20,14,14,20,12,22);c.drawPath(path,p);c.drawCircle(12,10,2.7f,p);break;
            case ADD:line(c,4,12,20,12);line(c,12,4,12,20);break;
            case DOTS:p.setStyle(Paint.Style.FILL);for(int i=5;i<21;i+=7)c.drawCircle(i,12,1.7f,p);break;
            case BACK:line(c,20,12,4,12);line(c,11,5,4,12,11,19);break;
            case NEXT:line(c,9,5,16,12,9,19);break;
            case PHOTO:
                path.moveTo(3,7);path.lineTo(7,7);path.lineTo(9,4);path.lineTo(15,4);path.lineTo(17,7);
                path.lineTo(21,7);path.quadTo(22,7,22,9);path.lineTo(22,18);path.quadTo(22,20,20,20);
                path.lineTo(4,20);path.quadTo(2,20,2,18);path.lineTo(2,9);path.quadTo(2,7,3,7);c.drawPath(path,p);
                c.drawCircle(12,13,3.8f,p);break;
            case MIC:c.drawRoundRect(9,2,15,15,3,3,p);c.drawArc(5,4,19,18,0,180,false,p);line(c,12,18,12,22);line(c,8.5f,22,15.5f,22);break;
            case WAVE:for(int i=0;i<4;i++)line(c,4+i*5,19,4+i*5,16-i*4);break;
            case PHONE:c.drawRoundRect(6,2,18,22,2,2,p);line(c,11,19,13,19);break;
            case CODE:line(c,7,6,2,12,7,18);line(c,17,6,22,12,17,18);line(c,14,4,10,20);break;
            case DONE:line(c,4,12,10,18,20,6);break;
            case GEAR:
                line(c,3,7,6,7);line(c,12,7,21,7);line(c,3,17,12,17);line(c,18,17,21,17);
                c.drawCircle(9,7,3,p);c.drawCircle(15,17,3,p);break;
            case STOP:p.setStyle(Paint.Style.FILL);c.drawRoundRect(5,5,19,19,3,3,p);break;
            case SWAP:line(c,3,8,21,8,16,3);line(c,21,16,3,16,8,21);break;
            case PLAY:p.setStyle(Paint.Style.FILL);line(c,7,3,21,12,7,21,7,3);break;
            case BATTERY:
                c.drawRoundRect(2,6,20,18,2.4f,2.4f,p);line(c,22,10,22,14);
                line(c,12,8.5f,9.5f,12,12.5f,12,10,15.5f);break;
            case HELP:
                c.drawCircle(12,12,9.5f,p);path.moveTo(9,9);path.cubicTo(9,5,15,5,15,9);
                path.cubicTo(15,12,12,11,12,14);c.drawPath(path,p);p.setStyle(Paint.Style.FILL);c.drawCircle(12,17.4f,1,p);break;
        }
        p.setStyle(Paint.Style.STROKE);c.restore();
    }
    @Override public int getIntrinsicWidth(){return size;}
    @Override public int getIntrinsicHeight(){return size;}
    @Override public void setAlpha(int a){p.setAlpha(a);}
    @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
