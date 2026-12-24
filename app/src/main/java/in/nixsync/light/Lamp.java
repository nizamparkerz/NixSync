package in.nixsync.light;

import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

final class Lamp implements Closeable {
    final Link owner;
    final Family kind;
    final String address;
    final Lane lane=new Lane();
    private volatile BluetoothGatt gatt;
    private volatile BluetoothGattCharacteristic write;
    private final CountDownLatch ready=new CountDownLatch(1);
    private volatile CountDownLatch sent;
    private volatile boolean success,disconnected,closed;
    private StripPort port;
    private LanLamp lan;
    private boolean off=true;
    private int seq,failures,model;
    volatile boolean retrying;
    private int lastColour;
    private boolean wasChase;
    private int chaseRate;
    private boolean haveColour;

    Lamp(Link group,Discovery.Choice choice){
        owner=group;kind=choice.kind;address=choice.address;
    }
    boolean active(){return !closed&&!disconnected;}
    boolean nativeFades(){return kind==Family.MAGIC&&model==0x33;}
    boolean chase(){return kind==Family.WLED&&lan!=null&&lan.chase;}
    String title(){return kind==Family.MAGIC?kind.title+String.format(Locale.ROOT," %02X",model):kind.title;}
    private static int shortId(UUID uuid){
        String str=uuid.toString();
        if(!str.startsWith("0000")||!str.endsWith("-0000-1000-8000-00805f9b34fb"))return -1;
        return Integer.parseInt(str.substring(4,8),16);
    }
    static BluetoothAdapter adapter(Context ctx)throws IOException{
        BluetoothManager bm=ctx.getSystemService(BluetoothManager.class);
        BluetoothAdapter a=bm==null?null:bm.getAdapter();
        if(a==null||!a.isEnabled())throw new IOException("Turn on Bluetooth, then try again.");
        return a;
    }
    static List<Discovery.Choice> nearby(Context ctx)throws Exception{
        BluetoothLeScanner scan=adapter(ctx).getBluetoothLeScanner();
        if(scan==null)throw new IOException("Bluetooth scan unavailable.");
        Map<String,Discovery.Choice> devices=new ConcurrentHashMap<>();
        AtomicInteger error=new AtomicInteger();
        ScanCallback cb=new ScanCallback(){
            public void onScanFailed(int code){error.set(code);}
            public void onScanResult(int type,ScanResult r){
                if(!r.isConnectable())return;
                String name=r.getScanRecord()==null?null:r.getScanRecord().getDeviceName();
                String mac=r.getDevice().getAddress();
                Family kind=Family.bluetooth(name,mac);
                if(kind!=null)devices.put(mac,new Discovery.Choice(kind,mac,""));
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
            disconnected=true;ready.countDown();
            CountDownLatch w=sent;if(w!=null)w.countDown();
            Link.io.execute(()->owner.lost(Lamp.this));
        }
        public void onServicesDiscovered(BluetoothGatt g,int code){
            if(!closed && code==0)for(BluetoothGattService s:g.getServices()){
                for(BluetoothGattCharacteristic c:s.getCharacteristics()){
                    if(kind.channel(shortId(s.getUuid()),shortId(c.getUuid()))&&(c.getProperties()&12)!=0){
                        write=c;break;
                    }
                }
                if(write!=null)break;
            }
            ready.countDown();
        }
        public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int code){
            CountDownLatch w=sent;success=code==0;if(w!=null)w.countDown();
        }
    };
    void open(Context ctx)throws Exception{
        if(kind.ble){
            BluetoothDevice dev=adapter(ctx).getRemoteDevice(address);
            gatt=dev.connectGatt(ctx,false,callback,BluetoothDevice.TRANSPORT_LE);
            if(gatt==null||!ready.await(9,TimeUnit.SECONDS)||!active()||write==null)
                throw new IOException("No compatible Bluetooth channel. Close the other lighting app and try again.");
        }else if(kind==Family.MAGIC){
            port=new StripPort(()->WifiPath.connect(ctx,address,detected->{
                if(model!=0&&detected!=model)throw new IllegalStateException("Light changed.");
                model=detected;
            }));
        }else{
            lan=new LanLamp(new Route(ctx,address),kind);lan.open();
        }
    }
    void start(){
        if(kind.ble)return;
        int interval=port!=null?1500:kind==Family.YEELIGHT?4500:18000;
        lane.worker.scheduleWithFixedDelay(()->{
            if(!active()||(!Link.visible&&!Music.running))return;
            try{
                if(port!=null)port.maintain();else lan.probe();
                if(retrying&&lan!=null){
                    if(off)lan.power(false);
                    else if(haveColour){lan.power(true);lan.paint(lastColour,wasChase,chaseRate);}
                }
                restored();
            }catch(Exception e){error(e);}
        },interval,interval,TimeUnit.MILLISECONDS);
    }
    private void bluetooth(byte[] raw)throws Exception{
        byte[] data=kind==Family.LEDNET?Wire.bluetooth(++seq,raw):raw;
        int type=(write.getProperties()&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)!=0?
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE:BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
        success=false;CountDownLatch w=new CountDownLatch(1);sent=w;
        boolean ok;
        if(android.os.Build.VERSION.SDK_INT>=33)ok=gatt.writeCharacteristic(write,data,type)==0;
        else {write.setWriteType(type);write.setValue(data);ok=gatt.writeCharacteristic(write);}
        if(!ok||!w.await(1500,TimeUnit.MILLISECONDS)||!success)throw new IOException("Bluetooth write failed.");
        sent=null;
    }
    private void setPower(boolean on)throws Exception{
        if(kind.ble)bluetooth(kind.blePower(on));
        else if(port!=null)port.send(Wire.packet(113,on?35:36,15),true);
        else lan.power(on);
        off=!on;
        if(on&&(kind.ble||port!=null))Thread.sleep(95);
    }
    private void colour(int rgb,boolean solid,boolean streaming,boolean chase,int speed)throws Exception{
        lastColour=rgb;wasChase=chase;chaseRate=speed;haveColour=true;
        if(off)setPower(true);
        if(kind.ble)bluetooth(kind.bleRgb(rgb,Link.compact));
        else if(port!=null)port.send(Wire.magic(model,rgb,solid),!streaming);
        else lan.paint(rgb,chase,speed);
    }
    void initial(int rgb)throws Exception{
        colour(rgb,false,false,false,0);
        if(!active())throw new IOException("Disconnected during the colour test.");
    }
    void send(int rgb,boolean solid,boolean streaming,int session){
        lane.frame(()->{
            if(!active()||session>=0&&(!Music.running||session!=Music.session))return;
            try{colour(rgb,solid,streaming,false,0);restored();}
            catch(Exception e){error(e);}
        });
    }
    void power(boolean on){
        lane.command(()->{
            if(!active())return;
            try{setPower(on);restored();}catch(Exception e){error(e);}
        });
    }
    void pattern(Scenes scene){
        lane.command(()->{
            if(!active())return;
            try{
                if(off)setPower(true);
                port.send(Scenes.nativePattern(scene.which,scene.speed,scene.level),true);restored();
            }catch(Exception e){error(e);}
        });
    }
    void chase(int rgb,int rate){
        lane.frame(()->{
            if(!active())return;
            try{colour(rgb,false,false,true,rate);restored();}catch(Exception e){error(e);}
        });
    }
    private void restored(){
        if(retrying&&!closed)Link.status=title()+" is responding again.";
        failures=0;retrying=false;
    }
    private void error(Exception e){
        if(closed)return;
        if(kind.ble||e instanceof Wire.WrongModel||++failures>=4){
            disconnected=true;Link.io.execute(()->owner.lost(this));return;
        }
        retrying=true;Link.status=title()+" stopped responding. Retrying…";
    }
    public void close(){
        if(closed)return;
        closed=true;
        lane.close(()->{
            if(port!=null)port.close();
            if(lan!=null)lan.close();
            try{if(gatt!=null){gatt.disconnect();gatt.close();}}catch(Exception ignored){}
        });
    }
}
