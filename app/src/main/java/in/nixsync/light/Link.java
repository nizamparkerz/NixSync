package in.nixsync.light;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** One stable group identity throughout an audio/screen capture session. */
final class Link implements Closeable {
    static final ScheduledExecutorService io=Executors.newSingleThreadScheduledExecutor();
    static final int LIMIT=8;
    static volatile Link current;
    static volatile boolean visible,compact;
    static volatile String status="";
    final CopyOnWriteArrayList<Lamp> lamps=new CopyOnWriteArrayList<>();
    private ScheduledFuture<?> motion;

    static boolean connected(){Link g=current;return g!=null&&g.active();}
    boolean active(){for(Lamp l:lamps)if(l.active())return true;return false;}
    boolean contains(String address){
        for(Lamp l:lamps)if(l.address.equals(address))return true;
        return false;
    }
    boolean hasRadio(){for(Lamp l:lamps)if(l.kind.ble)return true;return false;}
    boolean nativeFades(){Lamp[] a=lamps.toArray(new Lamp[0]);return a.length==1&&a[0].nativeFades();}
    boolean chase(){if(lamps.isEmpty())return false;for(Lamp l:lamps)if(!l.chase())return false;return true;}
    void add(Lamp lamp){
        cancelScene();lamps.add(lamp);current=this;lamp.start();
    }
    void lost(Lamp lamp){
        if(!lamps.remove(lamp))return;
        lamp.close();
        status=lamp.title()+" disconnected. "+(lamps.isEmpty()?"Tap Connect lights to retry.":"Other lights remain linked.");
        if(lamps.isEmpty())close();
    }
    void remove(String address){
        for(Lamp lamp:lamps)if(lamp.address.equals(address)){
            lamps.remove(lamp);lamp.close();
            if(lamps.isEmpty())close();
            status=lamp.title()+" disconnected.";return;
        }
    }
    void cancelScene(){
        if(motion!=null)motion.cancel(false);
        motion=null;
    }
    void effect(Scenes scene,boolean software){
        cancelScene();
        if(nativeFades()&&!software&&scene.which<12){
            lamps.get(0).pattern(scene);status="Effect sent to the controller.";return;
        }
        status="Phone effect active. Keep NixSync open.";
        motion=io.scheduleWithFixedDelay(()->{
            if(current!=this||Music.running){cancelScene();return;}
            if(!visible)return;
            int c=scene.at((System.nanoTime()-scene.start)/1e9);
            for(Lamp lamp:lamps)lamp.send(c,false,true,-1);
        },0,130,TimeUnit.MILLISECONDS);
    }
    void chase(int rgb,int rate){
        if(!chase())return;
        cancelScene();
        for(Lamp l:lamps)l.chase(rgb,rate);
        status="Chase sent to WLED.";
    }
    void power(boolean on){
        cancelScene();for(Lamp lamp:lamps)lamp.power(on);
    }
    void paint(int c,boolean solid){
        cancelScene();for(Lamp lamp:lamps)lamp.send(c,solid,false,-1);
    }
    /** Waits for queued output. Returns how many lights took it. Call from the io thread. */
    int settle(long millis)throws InterruptedException{
        Lamp[] all=lamps.toArray(new Lamp[0]);
        CountDownLatch flushed=new CountDownLatch(all.length);
        Set<Lamp> done=ConcurrentHashMap.newKeySet();
        for(Lamp lamp:all)lamp.lane.after(()->{done.add(lamp);flushed.countDown();});
        flushed.await(millis,TimeUnit.MILLISECONDS);
        int reached=0;
        for(Lamp lamp:all)if(done.contains(lamp)&&lamp.active()&&!lamp.retrying)reached++;
        return reached;
    }
    void stream(int c,int session){
        if(current!=this||session!=Music.session||!Music.running)return;
        for(Lamp lamp:lamps)lamp.send(c,false,true,session);
    }
    public void close(){
        cancelScene();
        for(Lamp lamp:lamps)lamp.close();
        lamps.clear();if(current==this)current=null;
    }
}
