package in.nixsync.light;

import android.app.Activity;
import android.content.*;
import android.os.Bundle;
import android.view.WindowManager;

/** Runs the command named by a launcher icon without showing the app, so “open Glow Off” is a single step. */
public class Quick extends Activity {
    private Intent pending;
    private boolean running;

    public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        if(b==null)pending=getIntent();
        else if(!Main.busy)finish();
    }
    protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);pending=intent;}
    public void onResume(){super.onResume();next();}

    private void next(){
        if(running||isFinishing())return;
        Intent intent=pending;pending=null;
        SharedPreferences prefs=getSharedPreferences("light",MODE_PRIVATE);
        String words=intent==null?null:words(intent.getComponent());
        // The icons are opt-in. Ignore a stale launch after they were switched off.
        if(words==null||!prefs.getBoolean(Voice.ICONS,false)){finish();return;}
        Main.load(prefs);
        running=true;
        new Commands(this,true,()->{
            running=false;
            if(pending!=null)next();else finish();
        }).run(VoiceCommand.parse(words,Main.light));
    }
    private static String words(ComponentName name){
        if(name==null)return null;
        String alias=name.getClassName();
        for(String[] icon:Voice.ALIASES)if(alias.endsWith(icon[0]))return icon[1];
        return null;
    }
}
