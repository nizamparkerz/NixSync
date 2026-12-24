package in.nixsync.light;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.media.projection.*;
import android.os.*;

// Audio never leaves this process. The controller receives RGB values only.
public class Music extends Service {
    static volatile boolean running,mic,preview,offOnStop,voiceOverride,dominant=true;
    static volatile int source,speed=50;
    private ScreenLight display;
    static volatile int mode=0,hue=0,gain=50,brightness=65,session=0,liveRGB,meter;
    static volatile String tip="";
    private MediaProjection projection;
    private volatile boolean done;
    private Thread worker;
    public IBinder onBind(Intent i){return null;}
    private final MediaProjection.Callback stopCallback=new MediaProjection.Callback(){
        public void onStop(){if(!done){tip="Android ended sharing.";stopSelf();}}
        public void onCapturedContentResize(int w,int h){
            if(display!=null&&!done)try{display.resize(w,h);}
            catch(RuntimeException e){tip="Screen changed. Restart sharing.";stopSelf();}
        }
    };
    public int onStartCommand(Intent i,int flags,int startId){
        if(i==null||"stop".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
        if(running)return START_NOT_STICKY;
        boolean screen=i.getBooleanExtra("screen",false);
        boolean room=!screen&&i.getBooleanExtra("mic",false);
        try{
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("music","Light sync",NotificationManager.IMPORTANCE_LOW));
            PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE);
            PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,Music.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
            Notification n=new Notification.Builder(this,"music").setSmallIcon(R.drawable.wave).setContentTitle(screen?"NixSync • Screen colours":"NixSync is listening")
                .setContentText(screen?"Sharing screen colours • tap to adjust":room?"Room microphone • tap to adjust":"Device audio • tap to adjust")
                .setOngoing(true).setContentIntent(open).addAction(new Notification.Action.Builder(null,"Stop",stop).build()).build();
            startForeground(41,n,room?ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE:ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            if(!room){
                Intent token=i.getParcelableExtra("token");
                projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,token);
                if(projection==null)throw new IllegalStateException();
                projection.registerCallback(stopCallback,new Handler(Looper.getMainLooper()));
            }
            source=screen?2:room?1:0;
            voiceOverride=false;offOnStop=false;liveRGB=meter=0;mic=room;preview=i.getBooleanExtra("preview",false);tip=screen?"Waiting for screen colours…":"Listening…";
            int id=++session;running=true;
            Link device=preview?null:Link.current;
            if(screen){
                display=new ScreenLight(this,device,id);
                display.start(projection);
                return START_NOT_STICKY;
            }
            worker=new Thread(()->listen(room,device,id),"NixSync-Audio");
            worker.start();
        }catch(Exception e){tip="Capture could not start. Check permissions and retry.";stopSelf();}
        return START_NOT_STICKY;
    }
    AudioRecord record(boolean room,boolean stereo){
        int channels=stereo?AudioFormat.CHANNEL_IN_STEREO:AudioFormat.CHANNEL_IN_MONO;
        AudioFormat fmt=new AudioFormat.Builder().setSampleRate(48000).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(channels).build();
        int min=AudioRecord.getMinBufferSize(48000,channels,AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord.Builder b=new AudioRecord.Builder().setAudioFormat(fmt).setBufferSizeInBytes(Math.max(stereo?30720:15360,2*min));
        if(room)b.setAudioSource(MediaRecorder.AudioSource.MIC);
        else b.setAudioPlaybackCaptureConfig(new AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA).addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build());
        AudioRecord result=b.build();
        try{
            result.startRecording();
            if(result.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException();
            return result;
        }catch(RuntimeException ex){result.release();throw ex;}
    }
    void listen(boolean room,Link device,int id){
        AudioRecord rec=null;
        try{
            boolean stereo=!room;
            try{rec=record(room,stereo);}
            catch(RuntimeException e){
                if(room)throw e;
                stereo=false;rec=record(false,false);
            }
            if(done)return;
            if(rec.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException();
            Signal engine=new Signal();short[] data=new short[960],input=stereo?new short[1920]:data;
            int frames=0,prev=-1;
            while(!done&&session==id){
                if(!preview&&(device==null||!device.active()||device!=Link.current)){
                    tip="Lights disconnected. Reconnect to resume.";break;
                }
                int p=0;while(p<input.length&&!done){
                    int count=rec.read(input,p,input.length-p,AudioRecord.READ_BLOCKING);
                    if(count<=0)throw new IllegalStateException();p+=count;
                }
                if(done||id!=session)break;
                if(stereo)engine.stereo(input,data);
                liveRGB=engine.frame(data,mode,hue,gain,brightness,room);
                meter=(int)(100*engine.env);
                if(engine.silent>145)tip=room?"Quiet room. Play music on speakers or raise sensitivity.":"No shared audio. Play a track or try another player.";
                else if(engine.silent==0)tip=preview?"Preview only • no light connected":room?"Following the room mic":"Following device audio";
                if(device!=null && ++frames%(device.hasRadio()?8:7)==0 && (liveRGB!=prev||frames%112==0)){
                    device.stream(liveRGB,id);prev=liveRGB;
                }
            }
        }catch(Exception ex){if(!done&&session==id)tip="Audio unavailable. Stop other recordings and retry.";}
        finally{
            if(rec!=null){try{rec.stop();}catch(Exception ignored){}rec.release();}
            if(!done&&session==id)stopSelf();
        }
    }
    public void onDestroy(){
        done=true;
        if(running){
            running=false;session++;meter=0;
            if(!preview&&!voiceOverride&&Link.connected()){
                Link l=Link.current;boolean turnOff=offOnStop;
                Link.io.execute(()->{if(l!=null&&l==Link.current&&!running){
                    if(turnOff){l.power(false);Link.status="Light off.";}
                    else {l.paint(Main.steady(),false);Link.status="Saved colour restored.";}
                }});
            }
        }
        if(display!=null){display.close();display=null;}
        if(projection!=null){projection.unregisterCallback(stopCallback);projection.stop();}
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
