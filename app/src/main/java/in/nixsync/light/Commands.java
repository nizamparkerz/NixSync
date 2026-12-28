package in.nixsync.light;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.Toast;
import java.util.*;
import java.util.concurrent.*;

/** Applies one parsed command to the connected lights, or to the group saved on this phone. */
final class Commands {
    static final String TARGETS="voiceTargets";
    static volatile String result="";
    static volatile int event,view;
    private final Activity owner;
    private final SharedPreferences prefs;
    private final boolean oneShot;
    private final Runnable finished;
    private final Handler ui=new Handler(Looper.getMainLooper());

    /** A one-shot owner has no screen of its own, so it releases any connection it opened. */
    Commands(Activity owner,boolean oneShot,Runnable finished){
        this.owner=owner;this.oneShot=oneShot;this.finished=finished;
        prefs=owner.getSharedPreferences("light",Context.MODE_PRIVATE);
    }
    static List<VoiceTargets> saved(SharedPreferences prefs){return VoiceTargets.read(prefs.getString(TARGETS,""));}
    static boolean unlocked(Context ctx){
        KeyguardManager lock=ctx.getSystemService(KeyguardManager.class);
        return lock!=null&&!lock.isKeyguardLocked();
    }
    private boolean gone(){return owner.isFinishing()||owner.isDestroyed();}
    void say(String message){
        result=message;
        Toast.makeText(owner.getApplicationContext(),message,Toast.LENGTH_SHORT).show();
    }
    private void end(String message){say(message);finished.run();}

    void run(VoiceCommand cmd){
        if(cmd==null){end("NixSync did not recognise that command.");return;}
        if(Main.busy){end("Wait for the current connection to finish.");return;}
        if(!unlocked(owner)){end("Unlock the phone to control lights.");return;}
        if(cmd.action==VoiceCommand.Action.STOP&&Music.running){
            owner.stopService(new Intent(owner,Music.class));end("Stopping sync.");return;
        }
        if(!Link.connected()&&(saved(prefs).isEmpty()||cmd.action==VoiceCommand.Action.STOP)){
            end("Open NixSync and connect your lights first.");return;
        }
        if(Music.running&&cmd.action==VoiceCommand.Action.OFF&&!Music.preview){
            Music.offOnStop=true;owner.stopService(new Intent(owner,Music.class));
            end("Stopping sync and turning lights off.");return;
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
        if(attempts<=0){Music.voiceOverride=false;Main.busy=false;end("Stop sync, then try again.");return;}
        ui.postDelayed(()->awaitStopped(cmd,attempts-1),70);
    }
    private Lamp reconnect(Link group,VoiceTargets target){
        if(target.family.ble&&owner.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)!=0)return null;
        Lamp lamp=new Lamp(group,new Discovery.Choice(target.family,target.address,""));
        try{
            lamp.open(owner.getApplicationContext());
            if(lamp.active())return lamp;
        }catch(Exception unavailable){}
        lamp.close();return null;
    }
    /** Opens without sending the saved colour. "Off" must never turn the lights on first. */
    private Link restore(List<VoiceTargets> targets)throws Exception{
        Link group=new Link();
        if(targets.isEmpty())return group;
        ExecutorService pool=Executors.newFixedThreadPool(Math.min(4,targets.size()));
        try{
            List<Future<Lamp>> devices=new ArrayList<>();
            for(VoiceTargets target:targets)devices.add(pool.submit(()->reconnect(group,target)));
            for(Future<Lamp> task:devices){
                Lamp lamp=task.get();
                if(lamp==null)continue;
                if(lamp.active()&&unlocked(owner)&&!gone())group.add(lamp);
                else lamp.close();
            }
        }finally{pool.shutdown();}
        return group;
    }
    private void apply(Link group,VoiceCommand cmd){
        switch(cmd.action){
        case OFF:group.power(false);break;
        case EFFECT:
            group.effect(new Scenes(cmd.scene,Main.colour,prefs.getInt("other",0x005aff),
                prefs.getInt("rate",45),Main.light),prefs.getBoolean("soft",false));break;
        case SET:case ON:case STOP:
            if(cmd.action==VoiceCommand.Action.ON)group.power(true);
            group.paint(Main.steady(),false);break;
        }
    }
    private void remember(VoiceCommand cmd){
        SharedPreferences.Editor edit=prefs.edit();
        if(cmd.colour>=0){Main.colour=cmd.colour;edit.putInt("colour",cmd.colour);}
        if(cmd.brightness>0){Main.light=cmd.brightness;edit.putInt("light",cmd.brightness);}
        if(cmd.action==VoiceCommand.Action.EFFECT)edit.putInt("scene",cmd.scene);
        edit.apply();
    }
    private void queue(VoiceCommand cmd){
        result=Link.connected()?"Applying command…":"Reconnecting saved lights…";
        Link.io.execute(()->{
            Link opened=null;
            try{
                List<VoiceTargets> targets=saved(prefs);
                Link group=Link.current;
                int reached=0,total=0;
                boolean remembered=false;
                // A link left idle in the background can be dead. Reopen the saved group once.
                for(int pass=0;pass<2&&reached==0;pass++){
                    if(pass>0||group==null||!group.active()){
                        if(opened!=null||targets.isEmpty())break;
                        if(group!=null)group.close();
                        group=opened=restore(targets);
                        total=targets.size();
                    }else total=group.lamps.size();
                    if(!group.active())break;
                    if(!unlocked(owner)||gone()||Music.running){
                        result="No change. Unlock the phone and try again.";return;
                    }
                    if(!remembered){remember(cmd);remembered=true;}
                    apply(group,cmd);
                    reached=group.settle(8000);
                }
                if(reached==0)throw new IllegalStateException();
                view=cmd.action==VoiceCommand.Action.EFFECT?1:0;
                int missing=Math.max(0,total-reached);
                result=cmd.label+" · "+reached+(reached==1?" light":" lights")+
                    (missing==0?"":". "+missing+" unavailable.");
                Link.status=result;event++;
            }catch(Exception e){
                result="Couldn’t reach the lights. Check the phone is on the same Wi-Fi, then reconnect and save them again.";
            }finally{
                if(oneShot&&opened!=null&&!Link.visible)opened.close();
                String message=result;Main.busy=false;
                ui.post(()->end(message));
            }
        });
    }
}
