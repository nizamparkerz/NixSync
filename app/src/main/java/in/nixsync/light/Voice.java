package in.nixsync.light;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.speech.RecognizerIntent;
import android.widget.Toast;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** One visible recognition request per launch, after explicit setup. No background mic or public text commands. */
final class Voice {
    static final int REQUEST=64;
    private static final String TARGETS="voiceTargets",AUTO="voiceLaunch",ICONS="voiceIcons";
    private final Main owner;
    private final SharedPreferences prefs;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private Intent pending;
    private boolean resumed;
    volatile boolean asking;
    private static volatile String result="";
    private static volatile int event,view;
    private final Runnable openAction=this::handleLaunch;

    Voice(Main owner,Bundle saved){
        this.owner=owner;prefs=owner.prefs;
        if(saved!=null)asking=saved.getBoolean("voicePending");
        else launch(owner.getIntent());
    }
    void launch(Intent intent){
        if(intent==null||!Intent.ACTION_MAIN.equals(intent.getAction())||
            (intent.getFlags()&Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)!=0)return;
        pending=intent;
        if(resumed)resume();
    }
    void resume(){
        resumed=true;
        ui.removeCallbacks(openAction);
        if(pending!=null)ui.postDelayed(openAction,430);
    }
    void pause(){
        resumed=false;ui.removeCallbacks(openAction);
    }
    private boolean unlocked(){
        KeyguardManager lock=owner.getSystemService(KeyguardManager.class);
        return lock!=null&&!lock.isKeyguardLocked();
    }
    private void handleLaunch(){
        Intent intent=pending;pending=null;
        if(!resumed||owner.isFinishing()||owner.isDestroyed()||intent==null||asking)return;
        ComponentName name=intent.getComponent();
        if(name==null||!owner.getPackageName().equals(name.getPackageName()))return;
        String component=name.getClassName();
        boolean on=component.equals(owner.getPackageName()+".NixOn");
        if(on||component.equals(owner.getPackageName()+".NixOff")){
            if(prefs.getBoolean(ICONS,false))run(VoiceCommand.parse(on?"on":"off",Main.light));
        }else if(component.equals(Main.class.getName())&&prefs.getBoolean(AUTO,false))listen();
    }
    private void say(String message){
        result=message;
        if(!owner.isDestroyed()&&!owner.isFinishing())Toast.makeText(owner,message,Toast.LENGTH_SHORT).show();
    }
    void listen(){
        pending=null;
        if(asking||!resumed||Main.busy)return;
        if(!unlocked()){say("Unlock the phone to use voice control.");return;}
        if(Music.running&&Music.mic){say("Stop Room mic before using speech input.");return;}
        if(!Link.connected()&&saved().isEmpty()){say("Connect your lights first.");return;}
        Intent speech=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE,Locale.getDefault().getLanguage().equals("en")?
                Locale.getDefault().toLanguageTag():"en-IN")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1)
            .putExtra(RecognizerIntent.EXTRA_PROMPT,"NixSync  •  Say “lights off” or “blue at 40 percent”");
        try{asking=true;owner.startActivityForResult(speech,REQUEST);}
        catch(RuntimeException e){asking=false;say("No speech service available. Use the On and Off buttons.");}
    }
    void returned(int code,Intent data){
        if(!asking)return;
        asking=false;pending=null;
        if(code!=Activity.RESULT_OK||data==null){result="Voice prompt closed. No change.";return;}
        ArrayList<String> list;
        try{list=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);}
        catch(RuntimeException invalid){list=null;}
        VoiceCommand cmd=list==null||list.isEmpty()?null:VoiceCommand.parse(list.get(0),Main.light);
        if(cmd==null){say("Try “lights off”, “blue at 40 percent” or “sunset”.");return;}
        run(cmd);
    }
    private List<VoiceTargets> saved(){return VoiceTargets.read(prefs.getString(TARGETS,""));}
    private boolean icons(boolean enable){
        PackageManager pm=owner.getPackageManager();
        int state=enable?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
        String pkg=owner.getPackageName();
        try{
            for(String alias:new String[]{".NixOn",".NixOff"})
                pm.setComponentEnabledSetting(new ComponentName(pkg,pkg+alias),state,PackageManager.DONT_KILL_APP);
            prefs.edit().putBoolean(ICONS,enable).apply();return true;
        }catch(RuntimeException error){
            prefs.edit().putBoolean(ICONS,false).apply();
            say("This launcher could not change the power icons.");return false;
        }
    }
    void configure(int action,boolean enabled){
        if(Main.busy||asking)return;
        pending=null;
        if(action==0){listen();return;}
        if(action==1){
            Link group=Link.current;
            if(group==null||!group.active()){say("Connect your lights first.");return;}
            StringJoiner approved=new StringJoiner(",");
            for(Lamp lamp:group.lamps)if(lamp.active())approved.add(lamp.kind.name()+"/"+lamp.address);
            if(approved.length()==0)return;
            prefs.edit().putString(TARGETS,approved.toString()).putBoolean(AUTO,true).apply();
            result="Saved. Next time, say “Hey Google, open NixSync” and wait for the prompt.";
        }else if(action==2){
            if(enabled&&saved().isEmpty())return;
            prefs.edit().putBoolean(AUTO,enabled).apply();
            result=enabled?"One speech prompt when you open NixSync.":"Voice stays available from this panel.";
        }else if(action==3){
            if(enabled&&saved().isEmpty())return;
            if(icons(enabled))result=enabled?"Nix On and Nix Off enabled. Check your app drawer.":"Power icons disabled.";
        }else if(action==4){
            prefs.edit().remove(TARGETS).putBoolean(AUTO,false).apply();
            if(prefs.getBoolean(ICONS,false))icons(false);
            result="Saved voice group cleared.";
        }
    }
    void state(JSONObject j)throws JSONException{
        j.put("voiceCount",saved().size()).put("voiceAuto",prefs.getBoolean(AUTO,false))
            .put("voiceIcons",prefs.getBoolean(ICONS,false)).put("voiceMessage",result)
            .put("voiceEvent",event).put("voiceView",view).put("voiceAsking",asking);
    }
    private void run(VoiceCommand cmd){
        if(Main.busy||asking){say("Wait for the current connection to finish.");return;}
        if(!unlocked()){say("Unlock the phone to control lights.");return;}
        if(cmd.action==VoiceCommand.Action.STOP&&Music.running){
            owner.stopService(new Intent(owner,Music.class));say("Stopping sync.");return;
        }
        if(!Link.connected()&&(saved().isEmpty()||cmd.action==VoiceCommand.Action.STOP)){
            say("Connect your lights first.");return;
        }
        if(Music.running&&cmd.action==VoiceCommand.Action.OFF&&!Music.preview){
            Music.offOnStop=true;owner.stopService(new Intent(owner,Music.class));say("Stopping sync and turning lights off.");return;
        }
        Main.busy=true;Main.revision.incrementAndGet();Music.tip="";
        if(Music.running){
            // Suppress the old steady colour while the requested command takes over.
            Music.voiceOverride=true;
            owner.stopService(new Intent(owner,Music.class));
            awaitStopped(cmd,30);
        }else queue(cmd);
    }
    private void awaitStopped(VoiceCommand cmd,int attempts){
        if(!Music.running){Music.voiceOverride=false;queue(cmd);return;}
        if(attempts<=0){Music.voiceOverride=false;Main.busy=false;say("Stop sync, then try again.");return;}
        ui.postDelayed(()->awaitStopped(cmd,attempts-1),70);
    }
    private Lamp reconnect(Link group,VoiceTargets target){
        if(target.family.ble&&!owner.allowed(owner.btConnect))return null;
        Lamp lamp=new Lamp(group,new Discovery.Choice(target.family,target.address,""));
        try{
            lamp.open(owner.getApplicationContext());
            if(lamp.active())return lamp;
        }catch(Exception unavailable){}
        lamp.close();return null;
    }
    private int restore(Link group,List<VoiceTargets> targets)throws Exception{
        if(targets.isEmpty())return 0;
        // Open without sending the saved colour. "Off" must never turn the lights on first.
        ExecutorService pool=Executors.newFixedThreadPool(Math.min(4,targets.size()));
        try{
            List<Future<Lamp>> devices=new ArrayList<>();
            for(VoiceTargets target:targets)devices.add(pool.submit(()->reconnect(group,target)));
            for(Future<Lamp> task:devices){
                Lamp lamp=task.get();
                if(lamp!=null){
                    if(lamp.active()&&unlocked()&&!owner.isFinishing())group.add(lamp);
                    else lamp.close();
                }
            }
        }finally{pool.shutdown();}
        return targets.size()-group.lamps.size();
    }
    private void queue(VoiceCommand cmd){
        result=Link.connected()?"Applying command…":"Reconnecting saved lights…";
        Link.io.execute(()->{
            try{
                Link group=Link.current;
                int missing=0;
                if(group==null||!group.active()){
                    if(group!=null)group.close();
                    group=new Link();
                    missing=restore(group,saved());
                }
                if(!group.active())throw new IllegalStateException();
                if(!unlocked()||owner.isFinishing()||Music.running){
                    result="No change. Keep NixSync open and unlock the phone.";return;
                }
                SharedPreferences.Editor edit=prefs.edit();
                if(cmd.colour>=0){Main.colour=cmd.colour;edit.putInt("colour",cmd.colour);}
                if(cmd.brightness>0){Main.light=cmd.brightness;edit.putInt("light",cmd.brightness);}
                view=0;
                switch(cmd.action){
                case OFF:group.power(false);break;
                case EFFECT:
                    view=1;edit.putInt("scene",cmd.scene);
                    group.effect(new Scenes(cmd.scene,Main.colour,prefs.getInt("other",0x005aff),
                        prefs.getInt("rate",45),Main.light),prefs.getBoolean("soft",false));break;
                case SET:case ON:case STOP:
                    if(cmd.action==VoiceCommand.Action.ON)group.power(true);
                    group.paint(Main.steady(),false);break;
                }
                edit.apply();
                result=cmd.label+" · sent to "+group.lamps.size()+(group.lamps.size()==1?" light":" lights")+
                    (missing==0?"":". "+missing+" unavailable.");
                Link.status=result;event++;
            }catch(Exception e){
                result="Couldn’t reach the saved lights. Reconnect and save them again.";
            }finally{
                String message=result;Main.busy=false;
                ui.post(()->{if(!owner.isFinishing()&&!owner.isDestroyed())Toast.makeText(owner,message,Toast.LENGTH_SHORT).show();});
            }
        });
    }
}
