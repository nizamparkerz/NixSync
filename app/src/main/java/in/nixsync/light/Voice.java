package in.nixsync.light;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.speech.RecognizerIntent;
import java.util.*;
import org.json.*;

/** Voice settings and the optional speech prompt. No background mic or public text commands. */
final class Voice {
    static final int REQUEST=64;
    static final String AUTO="voiceLaunch",ICONS="voiceIcons";
    /** Launcher icon component and the fixed command it runs. */
    static final String[][] ALIASES={{".NixOn","on"},{".NixOff","off"},{".NixDim","dimmer"},{".NixBright","brighter"}};
    private final Main owner;
    private final SharedPreferences prefs;
    private final Commands commands;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private Intent pending;
    private boolean resumed;
    volatile boolean asking;
    private final Runnable openAction=this::handleLaunch;

    Voice(Main owner,Bundle saved){
        this.owner=owner;prefs=owner.prefs;commands=new Commands(owner,false,()->{});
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
    private void handleLaunch(){
        Intent intent=pending;pending=null;
        if(!resumed||owner.isFinishing()||owner.isDestroyed()||intent==null||asking)return;
        ComponentName name=intent.getComponent();
        if(name==null||!owner.getPackageName().equals(name.getPackageName()))return;
        if(name.getClassName().equals(Main.class.getName())&&prefs.getBoolean(AUTO,false))listen();
    }
    private void say(String message){commands.say(message);}
    void listen(){
        pending=null;
        if(asking||!resumed||Main.busy)return;
        if(!Commands.unlocked(owner)){say("Unlock the phone to use voice control.");return;}
        if(Music.running&&Music.mic){say("Stop Room mic before using speech input.");return;}
        if(!Link.connected()&&saved().isEmpty()){say("Connect your lights first.");return;}
        Intent speech=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE,Locale.getDefault().getLanguage().equals("en")?
                Locale.getDefault().toLanguageTag():"en-IN")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,5)
            .putExtra(RecognizerIntent.EXTRA_PROMPT,"NixSync  •  Say “lights off” or “blue at 40 percent”");
        try{asking=true;owner.startActivityForResult(speech,REQUEST);}
        catch(RuntimeException e){asking=false;say("No speech service available. Use the On and Off buttons.");}
    }
    void returned(int code,Intent data){
        if(!asking)return;
        asking=false;pending=null;
        if(code!=Activity.RESULT_OK||data==null){Commands.result="Voice prompt closed. No change.";return;}
        ArrayList<String> list;
        try{list=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);}
        catch(RuntimeException invalid){list=null;}
        VoiceCommand cmd=VoiceCommand.first(list,Main.light);
        if(cmd==null){say("Try “lights off”, “blue at 40 percent” or “sunset”.");return;}
        commands.run(cmd);
    }
    private List<VoiceTargets> saved(){return Commands.saved(prefs);}
    private boolean icons(boolean enable){
        PackageManager pm=owner.getPackageManager();
        int state=enable?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
        String pkg=owner.getPackageName();
        try{
            for(String[] alias:ALIASES)
                pm.setComponentEnabledSetting(new ComponentName(pkg,pkg+alias[0]),state,PackageManager.DONT_KILL_APP);
            prefs.edit().putBoolean(ICONS,enable).apply();return true;
        }catch(RuntimeException error){
            prefs.edit().putBoolean(ICONS,false).apply();
            say("This launcher could not change the voice icons.");return false;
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
            prefs.edit().putString(Commands.TARGETS,approved.toString()).apply();
            if(icons(true))Commands.result="Saved. Try “Hey Google, open Glow Off”.";
        }else if(action==2){
            if(enabled&&saved().isEmpty())return;
            prefs.edit().putBoolean(AUTO,enabled).apply();
            Commands.result=enabled?"One speech prompt when you open NixSync.":"The mic stays off when you open NixSync.";
        }else if(action==3){
            if(enabled&&saved().isEmpty())return;
            if(icons(enabled))Commands.result=enabled?"Glow icons enabled. Check your app drawer.":"Glow icons disabled.";
        }else if(action==4){
            prefs.edit().remove(Commands.TARGETS).putBoolean(AUTO,false).apply();
            if(prefs.getBoolean(ICONS,false))icons(false);
            Commands.result="Saved voice group cleared.";
        }
    }
    void state(JSONObject j)throws JSONException{
        j.put("voiceCount",saved().size()).put("voiceAuto",prefs.getBoolean(AUTO,false))
            .put("voiceIcons",prefs.getBoolean(ICONS,false)).put("voiceMessage",Commands.result)
            .put("voiceEvent",Commands.event).put("voiceView",Commands.view).put("voiceAsking",asking);
    }
}
