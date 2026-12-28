package in.nixsync.light;

import java.util.concurrent.*;

/** Collapse a run of colour requests to its latest frame. Power commands are ordering barriers. */
final class Lane {
    final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private final class Slot implements Runnable {
        Runnable newest;
        public void run(){
            Runnable task;
            synchronized(Lane.this){
                if(pending!=this||closed)return;
                task=newest;pending=null;
            }
            task.run();
        }
    }
    private Slot pending;
    private boolean closed;
    synchronized void frame(Runnable newest){
        if(closed)return;
        if(pending==null){pending=new Slot();worker.execute(pending);}
        pending.newest=newest;
    }
    synchronized void command(Runnable action){
        if(closed)return;
        pending=null;
        worker.execute(action);
    }
    /** Runs once everything already queued has finished, without cancelling a waiting colour. */
    synchronized void after(Runnable done){
        if(closed)done.run();else worker.execute(done);
    }
    synchronized void close(Runnable release){
        if(closed)return;
        closed=true;pending=null;
        worker.execute(release);
        worker.shutdown();
    }
}
