package in.nixsync.light;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import java.io.*;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

final class Link implements Closeable {
    static final ScheduledExecutorService io=Executors.newSingleThreadScheduledExecutor();
    static volatile boolean visible;
    private ScheduledFuture<?> motion;
    private Scenes scene;
    void cancelScene(){
        if(motion!=null)motion.cancel(false);
        motion=null;scene=null;
    }
    void effect(Scenes next,boolean software)throws Exception{
        cancelScene();
        if(off){power(true);Thread.sleep(95);}
        if(!radio&&!software&&next.which<12){
            send(Scenes.nativePattern(next.which,next.speed,next.level),true);
            status="Effect sent to the strip.";
            return;
        }
        scene=next;
        status="Phone effect active. Keep NixSync open.";
        motion=io.scheduleWithFixedDelay(()->{
            if(current!=this||Music.running||scene!=next){cancelScene();return;}
            if(!visible)return;
            try{send(radio?Wire.btColor(next.at((System.nanoTime()-next.start)/1e9),compact):
                      Wire.wifi(next.at((System.nanoTime()-next.start)/1e9),false),false);}
            catch(Exception e){problem(e);}
        },0,130,TimeUnit.MILLISECONDS);
    }
    static {
        io.scheduleWithFixedDelay(()->{
            Link l=Link.current;
            if(l==null||l.radio||!l.active()||(!visible&&!Music.running))return;
            try{l.port.maintain();l.restored();}
            catch(Exception e){l.problem(e);}
        },1500,1500,TimeUnit.MILLISECONDS);
    }
    static volatile Link current;
    static volatile String status="Choose a connection to find your strip.";
    static volatile boolean compact=false;
    private static final UUID WRITE=UUID.fromString("0000ff01-0000-1000-8000-00805f9b34fb");
    final String address;
    final boolean radio;
    private volatile BluetoothGatt gatt;
    private BluetoothGattCharacteristic write;
    private volatile StripPort port;
    private boolean off=true;
    private int failures;
    volatile boolean retrying;
    private volatile boolean closed;
    private final CountDownLatch ready=new CountDownLatch(1);
    private volatile CountDownLatch sent;
    private volatile boolean success;
    private int seq;
    private final AtomicBoolean pending=new AtomicBoolean();
    Link(String addr){address=addr;radio=addr.contains(":");}
    boolean active(){return !closed && (radio?write!=null:port!=null);}
    static boolean connected(){Link l=Link.current;return l!=null&&l.active();}
    static BluetoothAdapter adapter(Context ctx)throws IOException{
        BluetoothManager bm=ctx.getSystemService(BluetoothManager.class);
        BluetoothAdapter a=bm==null?null:bm.getAdapter();
        if(a==null||!a.isEnabled())throw new IOException("Turn on Bluetooth, then try again.");
        return a;
    }
    static List<String> nearby(Context ctx)throws Exception{
        BluetoothLeScanner scan=adapter(ctx).getBluetoothLeScanner();
        if(scan==null)throw new IOException("Bluetooth scan unavailable.");
        Map<String,String> devices=new ConcurrentHashMap<>();
        AtomicInteger error=new AtomicInteger();
        ScanCallback cb=new ScanCallback(){
            public void onScanFailed(int code){error.set(code);}
            public void onScanResult(int type,ScanResult r){
                if(!r.isConnectable())return;
                String name=r.getScanRecord()==null?null:r.getScanRecord().getDeviceName();
                String mac=r.getDevice().getAddress();
                String id=mac.replace(":","").substring(6);
                String label=name==null?"":name.toUpperCase(Locale.ROOT);
                if(label.startsWith("LEDNET")||label.startsWith("IOTWF")||label.startsWith("MAGIC")||
                    label.endsWith("A92CF8")||id.equals("A92CF8")){
                    devices.put(mac,(name==null?"RGB controller":name)+" · "+mac);
                }
            }
        };
        scan.startScan(null,new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),cb);
        try{Thread.sleep(5400);}finally{scan.stopScan(cb);}
        if(error.get()!=0)throw new IOException("Scan failed. Wait 30 seconds and retry.");
        return new ArrayList<>(devices.values());
    }
    final BluetoothGattCallback callback=new BluetoothGattCallback(){
        public void onConnectionStateChange(BluetoothGatt g,int code,int state){
            if(closed)return;
            if(code==0&&state==BluetoothProfile.STATE_CONNECTED){
                try{if(g.discoverServices())return;}catch(Exception ignored){}
            }
            closed=true;ready.countDown();
            CountDownLatch w=sent;if(w!=null)w.countDown();
            if(current==Link.this){status="Bluetooth disconnected. Find your strip again.";close();}
        }
        public void onServicesDiscovered(BluetoothGatt g,int code){
            if(!closed && code==0)for(BluetoothGattService s:g.getServices()){
                BluetoothGattCharacteristic c=s.getCharacteristic(WRITE);
                if(c!=null && (c.getProperties()&12)!=0){write=c;break;}
            }
            ready.countDown();
        }
        public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int code){
            CountDownLatch w=sent;success=code==0;if(w!=null)w.countDown();
        }
    };
    void open(Context ctx)throws Exception{
        if(radio){
            BluetoothDevice dev=adapter(ctx).getRemoteDevice(address);
            gatt=dev.connectGatt(ctx,false,callback,BluetoothDevice.TRANSPORT_LE);
            if(gatt==null||!ready.await(9,TimeUnit.SECONDS)||!active())
                throw new IOException("No compatible Bluetooth channel. Close Magic Home or use Wi-Fi.");
        }else port=new StripPort(()->{
            if(port!=null){retrying=true;status="Reconnecting to "+address+"…";}
            return WifiPath.connect(ctx,address);
        });
    }
    void send(byte[] raw,boolean manual)throws Exception{
        if(!active())throw new IOException("Connect to your controller first.");
        if(!radio){
            port.send(raw,manual);
            restored();
        }else{
            byte[] data=Wire.bluetooth(++seq,raw);
            int type=(write.getProperties()&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)!=0?
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE:BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
            success=false;CountDownLatch w=new CountDownLatch(1);sent=w;
            boolean ok;
            if(android.os.Build.VERSION.SDK_INT>=33)ok=gatt.writeCharacteristic(write,data,type)==0;
            else {write.setWriteType(type);write.setValue(data);ok=gatt.writeCharacteristic(write);}
            if(!ok||!w.await(1500,TimeUnit.MILLISECONDS)||!success)throw new IOException("Bluetooth write failed.");
            sent=null;
        }
    }
    void restored(){
        if(retrying)status="Wi-Fi restored · "+address;
        retrying=false;failures=0;
    }
    void problem(Exception e){
        if(radio||e instanceof Wire.WrongModel||++failures>=4){fail();return;}
        retrying=true;
        status="Connection interrupted. Retrying "+address+"…";
    }
    void power(boolean on)throws Exception{
        cancelScene();
        send(Wire.packet(113,on?35:36,15),true);off=!on;
    }
    void paint(int c,boolean solid)throws Exception{
        cancelScene();
        if(off){power(true);Thread.sleep(95);}
        send(radio?Wire.btColor(c,compact):Wire.wifi(c,solid),!Music.running);
    }
    void stream(int rgb,int session){
        if(!pending.compareAndSet(false,true))return;
        io.execute(()->{
            try{if(current==this&&session==Music.session&&Music.running)paint(rgb,false);}
            catch(Exception e){problem(e);}
            finally{pending.set(false);}
        });
    }
    void fail(){
        if(current==this)status="Link lost. Reconnect your strip and try again.";
        close();
    }
    public void close(){
        closed=true;cancelScene();
        if(port!=null)port.close();
        try{if(gatt!=null)gatt.close();}catch(Exception ignored){}
        if(current==this)current=null;
    }
}
