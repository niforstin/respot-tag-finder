package app.tagfinder.ap864097;

import android.content.*;
import android.graphics.*;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Size;
import android.view.*;
import java.util.*;
import java.io.*;

/** Camera2 preview, an explicit still capture and a gallery entry without storage permissions. */
final class CameraPanel implements TextureView.SurfaceTextureListener {
    interface Events {
        void ready(boolean canSwitch);
        void saved(boolean ok);
        void choose(byte[] data,String name);
        void error();
    }
    private final RemoteActivity owner;
    private final TextureView view;
    private final Events events;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final CameraManager manager;
    private final boolean preferredFront;
    private CameraDevice device;
    private CameraCaptureSession session;
    private ImageReader still;
    private Surface surface;
    private Size size;
    private boolean closed,canSwitch,front,shooting,autoFocus;
    private int orientation;
    private final Runnable timeout=this::error;
    CameraPanel(RemoteActivity owner,TextureView v,boolean selfie,Events events){
        this.owner=owner;view=v;preferredFront=selfie;this.events=events;
        manager=owner.getSystemService(CameraManager.class);
    }
    void start(){
        ui.postDelayed(timeout,12000);
        view.setSurfaceTextureListener(this);
        if(view.isAvailable())open();
    }
    public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){open();}
    public void onSurfaceTextureUpdated(SurfaceTexture t){}
    public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){layout();}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture t){if(!closed)error();return true;}
    private static long area(Size s){return (long)s.getWidth()*s.getHeight();}
    private static Size select(Size[] sizes,int max,float ratio){
        Size best=null;double score=Double.MAX_VALUE;
        if(sizes==null)return null;
        for(Size s:sizes){
            double aspect=(double)s.getWidth()/s.getHeight();
            double q=Math.abs(aspect-ratio)*10+(area(s)>max?4+(double)area(s)/max:1-(double)area(s)/max);
            if(q<score){best=s;score=q;}
        }
        return best;
    }
    private void open(){
        if(closed)return;
        try{
            String selfie=null,back=null;
            for(String id:manager.getCameraIdList()){
                Integer lens=manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
                if(lens!=null&&lens==CameraCharacteristics.LENS_FACING_FRONT){if(selfie==null)selfie=id;}
                else if(back==null)back=id;
            }
            canSwitch=selfie!=null&&back!=null;
            front=back==null||preferredFront&&selfie!=null;
            String id=front?selfie:back;
            if(id==null){error();return;}
            CameraCharacteristics meta=manager.getCameraCharacteristics(id);
            StreamConfigurationMap caps=meta.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if(caps==null){error();return;}
            Integer sensor=meta.get(CameraCharacteristics.SENSOR_ORIENTATION);
            orientation=sensor==null?90:sensor;
            int[] modes=meta.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
            if(modes!=null)for(int mode:modes)if(mode==CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE)autoFocus=true;
            Size picture=select(caps.getOutputSizes(ImageFormat.JPEG),13000000,4f/3);
            if(picture==null){error();return;}
            size=select(caps.getOutputSizes(SurfaceTexture.class),1920*1080,(float)picture.getWidth()/picture.getHeight());
            if(size==null){error();return;}
            SurfaceTexture texture=view.getSurfaceTexture();
            if(texture==null){error();return;}
            texture.setDefaultBufferSize(size.getWidth(),size.getHeight());surface=new Surface(texture);
            still=ImageReader.newInstance(picture.getWidth(),picture.getHeight(),ImageFormat.JPEG,2);
            still.setOnImageAvailableListener(this::read,ui);
            layout();
            manager.openCamera(id,new CameraDevice.StateCallback(){
                public void onOpened(CameraDevice d){
                    if(closed){d.close();return;}
                    device=d;configure();
                }
                public void onDisconnected(CameraDevice d){d.close();error();}
                public void onError(CameraDevice d,int code){d.close();error();}
            },ui);
        }catch(CameraAccessException|RuntimeException e){error();}
    }
    private int rotation(){
        Display d=view.getDisplay();return d==null?0:d.getRotation()*90;
    }
    private void layout(){
        if(closed||size==null)return;
        int w=view.getWidth(),h=view.getHeight();if(w<=0||h<=0)return;
        int r=rotation();boolean swap=(orientation-r+360)%180!=0;
        float bw=swap?size.getHeight():size.getWidth(),bh=swap?size.getWidth():size.getHeight();
        float fill=Math.max(w/bw,h/bh);
        Matrix m=new Matrix();
        if(r==90||r==270)m.setScale(bh*fill/w,bw*fill/h,w/2f,h/2f);
        else m.setScale(bw*fill/w,bh*fill/h,w/2f,h/2f);
        m.postRotate(-r,w/2f,h/2f);view.setTransform(m);
    }
    private CaptureRequest request(boolean picture)throws CameraAccessException{
        CaptureRequest.Builder b=device.createCaptureRequest(picture?CameraDevice.TEMPLATE_STILL_CAPTURE:CameraDevice.TEMPLATE_PREVIEW);
        b.addTarget(picture?still.getSurface():surface);
        if(autoFocus)b.set(CaptureRequest.CONTROL_AF_MODE,CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
        if(picture){
            b.set(CaptureRequest.JPEG_ORIENTATION,(orientation+(front?rotation():-rotation())+360)%360);
            b.set(CaptureRequest.JPEG_QUALITY,(byte)92);
        }
        return b.build();
    }
    @SuppressWarnings("deprecation") private void configure(){
        try{
            device.createCaptureSession(Arrays.asList(surface,still.getSurface()),new CameraCaptureSession.StateCallback(){
                @Override public void onConfigured(CameraCaptureSession s){
                    if(closed){s.close();return;}
                    session=s;
                    try{
                        s.setRepeatingRequest(request(false),null,ui);
                        ui.removeCallbacks(timeout);events.ready(canSwitch);
                    }catch(RuntimeException|CameraAccessException e){error();}
                }
                @Override public void onConfigureFailed(CameraCaptureSession s){error();}
            },ui);
        }catch(CameraAccessException|RuntimeException e){error();}
    }
    void shoot(){
        if(closed||session==null||shooting)return;
        try{
            shooting=true;ui.postDelayed(timeout,12000);
            session.capture(request(true),new CameraCaptureSession.CaptureCallback(){
                @Override public void onCaptureFailed(CameraCaptureSession s,CaptureRequest req,CaptureFailure f){error();}
            },ui);
        }catch(CameraAccessException|RuntimeException e){error();}
    }
    private void read(ImageReader reader){
        if(closed)return;
        try(Image img=reader.acquireLatestImage()){
            if(img==null||!shooting)return;
            ui.removeCallbacks(timeout);shooting=false;
            java.nio.ByteBuffer buf=img.getPlanes()[0].getBuffer();
            byte[] data=new byte[buf.remaining()];buf.get(data);
            String filename="TagFinder_"+new java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.ROOT).format(new Date())+".jpg";
            if(Build.VERSION.SDK_INT<29){events.choose(data,filename);return;}
            ContentResolver resolver=owner.getApplicationContext().getContentResolver();
            new Thread(()->{
                boolean ok=publish(resolver,data,filename);
                ui.post(()->{if(!closed)events.saved(ok);});
            },"TagFinderPhoto").start();
        }catch(RuntimeException e){error();}
    }
    private static boolean publish(ContentResolver resolver,byte[] data,String name){
        ContentValues meta=new ContentValues();
        meta.put(MediaStore.Images.Media.DISPLAY_NAME,name);
        meta.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
        meta.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/Tag Finder");
        meta.put(MediaStore.Images.Media.IS_PENDING,1);
        Uri uri=null;
        try{
            uri=resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,meta);
            if(uri==null)return false;
            try(OutputStream out=resolver.openOutputStream(uri)){if(out==null)throw new IOException();out.write(data);}
            meta.clear();meta.put(MediaStore.Images.Media.IS_PENDING,0);
            if(resolver.update(uri,meta,null,null)==0)throw new IOException();
            return true;
        }catch(IOException|RuntimeException e){
            if(uri!=null)try{resolver.delete(uri,null,null);}catch(RuntimeException ignored){}
            return false;
        }
    }
    private void error(){if(!closed){close();events.error();}}
    void close(){
        if(closed)return;
        closed=true;ui.removeCallbacks(timeout);view.setSurfaceTextureListener(null);
        if(session!=null)try{session.close();}catch(RuntimeException ignored){}
        if(device!=null)try{device.close();}catch(RuntimeException ignored){}
        if(still!=null)still.close();
        if(surface!=null)surface.release();
    }
}
