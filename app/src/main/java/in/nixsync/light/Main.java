package in.nixsync.light;
import android.app.*;
import android.content.*;
import android.os.*;
import android.media.projection.MediaProjectionManager;
import android.view.*;
import android.webkit.*;
import android.Manifest;
import org.json.*;
import java.io.*;
import java.util.*;

public class Main extends Activity {
    WebView web;
    Voice voice;
    SharedPreferences prefs;
    boolean pendingMic,pendingPreview,pendingScreen;
    static volatile boolean busy;
    static volatile int colour=0xa1ff42,light=65;
    static void load(SharedPreferences prefs){
        colour=prefs.getInt("colour",0xa1ff42);
        light=prefs.getInt("light",prefs.getInt("brightness",65));
    }
    static int steady(){return Signal.scale(colour,light/100.0);}
    static final java.util.concurrent.atomic.AtomicInteger revision=new java.util.concurrent.atomic.AtomicInteger();

    static volatile List<Discovery.Choice> choices=Collections.emptyList();
    final String btScan=Manifest.permission.BLUETOOTH_SCAN,btConnect=Manifest.permission.BLUETOOTH_CONNECT;
    final String record=Manifest.permission.RECORD_AUDIO,notifyPermission="android.permission.POST_NOTIFICATIONS";
    public void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getSharedPreferences("light",MODE_PRIVATE);
        voice=new Voice(this,b);
        load(prefs);
        if(!Music.running){
            Music.source=0;Music.speed=prefs.getInt("speed",50);Music.dominant=prefs.getBoolean("dominant",true);
            Music.mode=prefs.getInt("mode",0); Music.hue=prefs.getInt("hue",0);
            Music.gain=prefs.getInt("gain",50);Music.brightness=prefs.getInt("brightness",65);
            Link.compact=prefs.getBoolean("compact",false);
        }
        if(b!=null){pendingScreen=b.getBoolean("screen");pendingMic=b.getBoolean("room");pendingPreview=b.getBoolean("preview");}
        web=new WebView(this);web.setBackgroundColor(0xff0c0e12);
        android.widget.FrameLayout root=new android.widget.FrameLayout(this);root.addView(web);root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets x=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(x.left,x.top,x.right,x.bottom);return WindowInsets.CONSUMED;
        });
        getWindow().setDecorFitsSystemWindows(false);
        WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setBlockNetworkLoads(true);
        web.setWebViewClient(new WebViewClient(){
            public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
        });
        web.addJavascriptInterface(new Controls(),"Nix");
        setContentView(root);
        try(InputStream f=getAssets().open("panel.html");ByteArrayOutputStream o=new ByteArrayOutputStream()){
            byte[] chunk=new byte[4096];int n;while((n=f.read(chunk))!=-1)o.write(chunk,0,n);
            web.loadDataWithBaseURL("https://nixsync.invalid/",o.toString("UTF-8"),"text/html","UTF-8",null);
        }catch(IOException e){throw new IllegalStateException(e);}
    }
    public void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putBoolean("voicePending",voice.asking);b.putBoolean("screen",pendingScreen);b.putBoolean("room",pendingMic);b.putBoolean("preview",pendingPreview);
    }
    protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);voice.launch(intent);
    }
    public void onResume(){super.onResume();voice.resume();Link.visible=true;if(web!=null)web.onResume();}
    public void onPause(){voice.pause();Link.visible=false;if(web!=null)web.onPause();super.onPause();}
    public void onDestroy(){
        if(web!=null){web.removeJavascriptInterface("Nix");web.destroy();}
        if(isFinishing()&&!Music.running)Link.io.execute(()->{
            Link x=Link.current;
            if(x!=null&&!Music.running&&!Link.visible)x.close();
        });
        super.onDestroy();
    }
    boolean allowed(String perm){return checkSelfPermission(perm)==0;}
    void find(boolean bt){
        if(Music.running||busy)return;
        if(bt&&(!allowed(btConnect)||!allowed(btScan))){
            requestPermissions(new String[]{btConnect,btScan},51);return;
        }
        busy=true;choices=Collections.emptyList();Music.tip="";
        Link.status=bt?"Looking for nearby LED controllers…":"Looking for lights on your Wi-Fi or hotspot…";
        Context ctx=getApplicationContext();
        Link.io.execute(()->{
            try{
                List<Discovery.Choice> results=bt?Lamp.nearby(ctx):new Discovery().scan(ctx);
                Link group=Link.current;
                if(group!=null)results.removeIf(item->group.contains(item.address));
                choices=results;
                Link.status=choices.isEmpty()?(bt?"No new lights. Close the other lighting app and try nearby.":"No new lights. Try a local IP below."):"Tap a light to add it and apply your saved colour.";
            }catch(Exception e){Link.status=bt?"Check Bluetooth and Nearby devices permission.":"Check the local Wi-Fi or hotspot.";}
            finally{busy=false;}
        });
    }
    void connect(Discovery.Choice choice){
        if(busy||Music.running)return;
        String address=choice.address;
        if(choice.kind.ble?!android.bluetooth.BluetoothAdapter.checkBluetoothAddress(address):
            !Wire.local(address)||address.endsWith(".255")||address.endsWith(".0")){
            Link.status="Enter the light’s local IP, like 192.168.43.12.";return;
        }
        busy=true;Music.tip="";Link.status="Checking "+choice.kind.title+"…";
        Context ctx=getApplicationContext();
        Link.io.execute(()->{
            Link group=Link.current==null?new Link():Link.current;
            if(group.contains(address)){Link.status="This light is already connected.";busy=false;return;}
            if(group.lamps.size()>=Link.LIMIT){Link.status="Remove a light to add another.";busy=false;return;}
            Lamp lamp=new Lamp(group,choice);
            try{
                lamp.open(ctx);
                int colour=steady();
                lamp.initial(colour);
                // Pairing is transactional. A failed test leaves all existing lights alone.
                group.paint(colour,false);group.add(lamp);
                if(!choice.kind.ble)prefs.edit().putString("ip",address).putString("family",choice.kind.name()).apply();
                List<Discovery.Choice> remaining=new ArrayList<>(choices);
                remaining.removeIf(item->item.address.equals(address));choices=remaining;
                Link.status=lamp.title()+" linked. Check the colour, then add another or tap Done.";
            }catch(Exception e){
                lamp.close();
                if(choice.kind==Family.MAGIC&&e instanceof IOException&&e.getMessage()!=null)
                    Link.status=e.getMessage();
                else if(choice.kind.ble)Link.status="Bluetooth link failed. Close the other app and check the controller type.";
                else if(choice.kind==Family.YEELIGHT)Link.status="Yeelight needs LAN control and Music mode on the same network.";
                else Link.status="No compatible "+choice.kind.title+" response. Check local control, model and IP.";
            }finally{busy=false;}
        });
    }
    void begin(){
        if(!pendingPreview&&!Link.connected()){Music.tip="Connect a light or select Preview.";return;}
        List<String> perms=new ArrayList<>();
        if(!pendingScreen&&!allowed(record))perms.add(record);
        if(Build.VERSION.SDK_INT>=33&&!allowed(notifyPermission)&&!prefs.getBoolean("asked",false)){
            perms.add(notifyPermission);prefs.edit().putBoolean("asked",true).apply();
        }
        if(!perms.isEmpty()){requestPermissions(perms.toArray(new String[0]),52);return;}
        if(pendingMic)launch(null);
        else {
            try{startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),53);}
            catch(Exception e){Music.tip="Sharing unavailable. Keep NixSync open and retry.";}
        }
    }
    void launch(Intent result){
        Intent i=new Intent(this,Music.class).putExtra("screen",pendingScreen).putExtra("mic",pendingMic).putExtra("preview",pendingPreview);
        if(result!=null)i.putExtra("token",result);
        try{startForegroundService(i);}catch(Exception ex){Music.tip="Keep NixSync open and try again.";}
    }
    public void onRequestPermissionsResult(int code,String[] names,int[] results){
        super.onRequestPermissionsResult(code,names,results);
        if(code==51){
            if(allowed(btScan)&&allowed(btConnect))find(true);else Link.status="Allow Nearby devices to use Bluetooth.";
        }else if(code==52){
            if(pendingScreen||allowed(record))begin();else Music.tip="Allow audio access for music sync. Enable it in Settings.";
        }
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==Voice.REQUEST){voice.returned(result,data);return;}
        if(code==53){if(result==RESULT_OK&&data!=null)launch(data);else Music.tip="Sharing cancelled. Tap Start to try again.";}
    }
    public final class Controls {
        @JavascriptInterface public String state(){
            JSONObject j=new JSONObject();
            try{
                voice.state(j);
                Link l=Link.current;boolean ok=l!=null&&l.active();
                JSONArray list=new JSONArray(),items=new JSONArray();
                boolean retrying=false,lednet=false;
                if(l!=null)for(Lamp lamp:l.lamps){
                    list.put(new JSONObject().put("name",lamp.title()).put("address",lamp.address)
                        .put("ble",lamp.kind.ble).put("retry",lamp.retrying));
                    retrying|=lamp.retrying;lednet|=lamp.kind==Family.LEDNET;
                }
                for(Discovery.Choice item:choices)items.put(item.label);
                j.put("status",Link.status).put("items",items).put("busy",busy)
                    .put("retrying",retrying).put("connected",ok).put("lednet",lednet).put("lamps",list)
                    .put("nativeFades",ok&&l.nativeFades()).put("chase",ok&&l.chase())
                    .put("limit",Link.LIMIT).put("family",prefs.getString("family","MAGIC"))
                    .put("ip",prefs.getString("ip","")).put("compact",Link.compact)
                    .put("source",Music.source).put("speed",Music.speed).put("dominant",Music.dominant).put("playing",Music.running).put("mic",Music.mic).put("preview",Music.preview)
                    .put("note",Music.tip).put("meter",Music.meter).put("rgb",Music.liveRGB)
                    .put("colour",colour).put("light",light).put("scene",prefs.getInt("scene",0))
                    .put("other",prefs.getInt("other",0x005aff)).put("rate",prefs.getInt("rate",45))
                    .put("soft",prefs.getBoolean("soft",false)).put("mode",Music.mode).put("gain",Music.gain).put("hue",Music.hue).put("level",Music.brightness);
            }catch(JSONException ignored){}
            return j.toString();
        }
        @JavascriptInterface public void voiceControl(int id,boolean enabled){
            runOnUiThread(()->voice.configure(id,enabled));
        }
        @JavascriptInterface public void scan(boolean bluetooth){runOnUiThread(()->find(bluetooth));}
        @JavascriptInterface public void pick(int index,String ip,String profile){
            runOnUiThread(()->{
                List<Discovery.Choice> now=choices;
                if(index>=0&&index<now.size()&&now.get(index).label.equals(ip))connect(now.get(index));
                else if(index==-1){
                    for(Family kind:Family.values())if(!kind.ble&&kind.name().equals(profile)){
                        connect(new Discovery.Choice(kind,ip.trim(),""));return;
                    }
                }
            });
        }
        @JavascriptInterface public void remove(String address){
            runOnUiThread(()->{
                if(busy||Music.running)return;
                Link group=Link.current;if(group==null)return;
                busy=true;
                Link.io.execute(()->{try{group.remove(address);}finally{busy=false;}});
            });
        }
        @JavascriptInterface public void set(int m,int h,int gain,int light,boolean compact){
            if(m<0||m>9||h<0||h>=8||gain<0||gain>100||light<1||light>100)return;
            Music.mode=m;Music.hue=h;Music.gain=gain;Music.brightness=light;Link.compact=compact;
            prefs.edit().putInt("mode",m).putInt("hue",h).putInt("gain",gain).putInt("brightness",light).putBoolean("compact",compact).apply();
        }
        @JavascriptInterface public void manual(int rgb,int level,int fx,int speed,int other,boolean soft){
            if(rgb<0||rgb>0xffffff||other<0||other>0xffffff||level<1||level>100||fx< -1||fx>22||speed<1||speed>100||Music.running||busy)return;
            colour=rgb;light=level;
            SharedPreferences.Editor editor=prefs.edit().putInt("colour",rgb).putInt("light",level);
            if(fx>=0&&fx<22)editor.putInt("scene",fx).putInt("other",other).putBoolean("soft",soft).putInt("rate",speed);
            editor.apply();
            Link l=Link.current;int version=revision.incrementAndGet();
            if(l==null)return;
            Link.io.execute(()->{
                if(version!=revision.get()||l!=Link.current||Music.running||busy)return;
                if(fx==22){l.chase(Signal.scale(rgb,level/100.0),speed);}
                else if(fx<0){l.paint(Signal.scale(rgb,level/100.0),false);Link.status="Colour sent.";}
                else l.effect(new Scenes(fx,rgb,other,speed,level),soft);
            });
        }
        @JavascriptInterface public void action(int a){
            runOnUiThread(()->{
                if(busy)return;
                revision.incrementAndGet();
                if(Music.running){
                    if(a==2){Music.offOnStop=true;Music.tip="";stopService(new Intent(Main.this,Music.class));}
                    return;
                }
                Music.tip="";Link l=Link.current;
                if(l==null){Link.status="Connect your light first.";return;}
                busy=true;
                Link.io.execute(()->{
                    try{
                        if(a==3){l.close();Link.status="Disconnected.";}
                        else if(a==2){l.power(false);Link.status="Light off. Tap Light on or choose a colour to wake it.";}
                        else if(a==4){l.power(true);l.paint(steady(),false);Link.status="Light on. Saved colour sent.";}
                        else{
                            l.paint(a==0?0x007353:steady(),a==1);
                            Link.status=a==0?"Test sent. Did all the lights turn mint green?":"Solid colour sent.";
                        }
                    }finally{busy=false;}
                });
            });
        }
        @JavascriptInterface public void source(int src,int speed,boolean dominant){
            if(src<0||src>2||speed<0||speed>100)return;
            if(Music.running&&src!=Music.source)return;
            Music.source=src;Music.speed=speed;Music.dominant=dominant;
            prefs.edit().putInt("source",src).putInt("speed",speed).putBoolean("dominant",dominant).apply();
        }
        @JavascriptInterface public void start(int src,boolean preview){
            runOnUiThread(()->{
                if(Music.running||busy)return;
                if(src<0||src>2)return;
                pendingMic=src==1;pendingScreen=src==2;pendingPreview=preview;begin();
            });
        }
        @JavascriptInterface public void stop(){
            runOnUiThread(()->{Music.tip="";stopService(new Intent(Main.this,Music.class));});
        }
    }
}
