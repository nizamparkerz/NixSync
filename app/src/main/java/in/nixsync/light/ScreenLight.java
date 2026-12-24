package in.nixsync.light;
import android.graphics.PixelFormat;
import android.util.DisplayMetrics;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.os.*;


// Lifecycle and small frame callbacks run on the main looper. LED I/O is queued separately.
final class ScreenLight {
    private final Music owner;
    private final Link strip;
    private final int session;
    private final Palette palette=new Palette();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private VirtualDisplay display;
    private ImageReader reader;
    private int density,colour=-1,previous=-1,dark,ticks;
    private boolean ready,closed;
    ScreenLight(Music owner,Link strip,int id){this.owner=owner;this.strip=strip;session=id;}
    void start(MediaProjection projection){
        density=owner.getResources().getConfiguration().densityDpi;
        DisplayMetrics bounds=owner.getResources().getDisplayMetrics();
        resize(bounds.widthPixels,bounds.heightPixels);
        display=projection.createVirtualDisplay("NixSync colours",reader.getWidth(),reader.getHeight(),density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,handler);
        if(display==null)throw new IllegalStateException();
        handler.post(tick);
    }
    void resize(int w,int h){
        if(closed||w<1||h<1)return;
        double scale=192.0/Math.max(w,h);
        int width=2*Math.max(1,(int)Math.round(w*scale/2));
        int height=2*Math.max(1,(int)Math.round(h*scale/2));
        if(reader!=null&&reader.getWidth()==width&&reader.getHeight()==height)return;
        ImageReader next=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,3);
        try{
            next.setOnImageAvailableListener(this::frame,handler);
            if(display!=null){
                display.resize(width,height,density);
                display.setSurface(next.getSurface());
            }
        }catch(RuntimeException e){next.close();throw e;}
        if(reader!=null)reader.close();
        reader=next;
    }
    private void frame(ImageReader src){
        if(closed||src!=reader)return;
        try(Image image=src.acquireLatestImage()){
            if(image==null)return;
            Image.Plane plane=image.getPlanes()[0];
            palette.sample(plane.getBuffer(),image.getWidth(),image.getHeight(),plane.getRowStride(),plane.getPixelStride());
            ready=true;
        }catch(RuntimeException e){Music.tip="Screen frame unavailable. Restart sharing.";owner.stopSelf();}
    }
    private final Runnable tick=new Runnable(){
        public void run(){
            if(closed||!Music.running||session!=Music.session)return;
            if(!Music.preview&&(strip==null||!strip.active()||Link.current!=strip)){
                Music.tip="Lights disconnected. Reconnect to resume.";owner.stopSelf();return;
            }
            ticks++;
            if(ready){
                int target=Music.dominant?palette.dominant:palette.average;
                dark=target==0?dark+1:0;
                colour=colour<0?target:Palette.fade(colour,target,Music.speed);
                int rgb=Signal.scale(colour,Music.brightness/100.0);
                Music.liveRGB=rgb;
                Music.meter=(int)(Math.max(rgb>>16,Math.max((rgb>>8)&255,rgb&255))*100.0/255);
                Music.tip=dark>=16?"Dark frame. Protected video may appear black.":Music.preview?"Screen preview • no strip connected":"Following screen colours";
                if(strip!=null&&(previous!=rgb||ticks%16==0)){
                    strip.stream(rgb,session);previous=rgb;
                }
            }else if(ticks>24)Music.tip="Waiting for the shared app. Open it to start.";
            handler.postDelayed(this,125);
        }
    };
    void close(){
        closed=true;handler.removeCallbacksAndMessages(null);
        if(display!=null)display.release();
        if(reader!=null)reader.close();
    }
}
