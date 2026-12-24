package in.nixsync.light;

import android.content.Context;
import android.net.Network;
import android.net.nsd.*;
import org.json.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** Only manufacturer discovery requests. A response is a candidate, not consent to set a colour. */
final class Discovery {
    static final class Choice {
        final Family kind;
        final String address,label;
        Choice(Family kind,String address,String hint){
            this.kind=kind;this.address=address;
            label=kind.title+(hint.isEmpty()?"":" · "+hint)+" · "+address;
        }
        public String toString(){return label;}
    }
    private final Map<String,Choice> hits=new ConcurrentHashMap<>();
    private void found(Family kind,String ip,String label){
        if(Wire.local(ip)&&hits.size()<96)hits.put(kind.name()+"/"+ip,new Choice(kind,ip,label));
    }
    private void listen(Network network,Family kind){
        boolean gov=kind==Family.GOVEE,yee=kind==Family.YEELIGHT;
        int source=ThreadLocalRandom.current().nextInt(2,Integer.MAX_VALUE);
        int port=gov?4001:yee?1982:kind==Family.LIFX?56700:38899;
        byte[] ask=kind==Family.LIFX?Frames.lifx(source,1,null,2,0):
            LanLamp.bytes(gov?Frames.GOVEE_SCAN:yee?Frames.YEELIGHT_SCAN:Frames.WIZ_QUERY);
        Set<String> destinations=new LinkedHashSet<>();
        if(gov||yee)destinations.add("239.255.255.250");
        else{
            destinations.add("255.255.255.255");
            try{
                for(NetworkInterface net:Collections.list(NetworkInterface.getNetworkInterfaces())){
                    if(!net.isUp()||net.isLoopback()||net.isPointToPoint())continue;
                    for(InterfaceAddress a:net.getInterfaceAddresses())
                        if(a.getBroadcast()!=null&&Wire.local(a.getAddress().getHostAddress()))
                            destinations.add(a.getBroadcast().getHostAddress());
                }
            }catch(Exception ignored){}
        }
        try(DatagramSocket socket=new DatagramSocket(gov?4002:0)){
            if(network!=null)network.bindSocket(socket);
            socket.setBroadcast(true);socket.setSoTimeout(160);
            byte[] buf=new byte[4096];
            for(int round=0;round<2;round++){
                for(String dst:destinations)try{
                    socket.send(new DatagramPacket(ask,ask.length,InetAddress.getByName(dst),port));
                }catch(Exception ignored){}
                long end=System.nanoTime()+900000000L;
                while(System.nanoTime()<end&&!Thread.currentThread().isInterrupted()){
                    DatagramPacket p=new DatagramPacket(buf,buf.length);
                    try{socket.receive(p);}catch(SocketTimeoutException timeout){continue;}
                    String ip=p.getAddress().getHostAddress();
                    if(!Wire.local(ip))continue;
                    if(kind==Family.LIFX){
                        if(Frames.target(Arrays.copyOf(buf,p.getLength()),source,1,3)!=null)found(kind,ip,"");
                        continue;
                    }
                    String raw=new String(buf,0,p.getLength(),StandardCharsets.UTF_8);
                    if(yee){
                        String reply=raw.toLowerCase(Locale.ROOT);
                        if(reply.contains("yeelight://"+ip+":55443")&&reply.contains("set_rgb"))
                            found(kind,ip,"");
                    }else try{
                        JSONObject obj=new JSONObject(raw);
                        if(gov?LanLamp.govee(obj,true):LanLamp.wiz(obj))found(kind,ip,"");
                    }catch(JSONException ignored){}
                }
            }
        }catch(Exception ignored){} // A busy local port must not hide results for other families.
    }
    private final BlockingQueue<NsdServiceInfo> names=new LinkedBlockingQueue<>(64);
    private final NsdManager.DiscoveryListener listener=new NsdManager.DiscoveryListener(){
        public void onDiscoveryStarted(String type){}
        public void onDiscoveryStopped(String type){}
        public void onStartDiscoveryFailed(String type,int code){}
        public void onStopDiscoveryFailed(String type,int code){}
        public void onServiceLost(NsdServiceInfo item){}
        public void onServiceFound(NsdServiceInfo item){names.offer(item);}
    };
    private void wled(Context ctx){
        NsdManager nsd=ctx.getSystemService(NsdManager.class);
        if(nsd==null)return;
        try{
            nsd.discoverServices("_wled._tcp.",NsdManager.PROTOCOL_DNS_SD,listener);
            long end=System.nanoTime()+2400000000L;
            while(System.nanoTime()<end){
                NsdServiceInfo info=names.poll(180,TimeUnit.MILLISECONDS);
                if(info==null)continue;
                CountDownLatch resolved=new CountDownLatch(1);
                nsd.resolveService(info,new NsdManager.ResolveListener(){
                    public void onResolveFailed(NsdServiceInfo i,int code){resolved.countDown();}
                    public void onServiceResolved(NsdServiceInfo i){
                        if(i.getHost()!=null&&i.getPort()==80)found(Family.WLED,i.getHost().getHostAddress(),"");
                        resolved.countDown();
                    }
                });
                resolved.await(550,TimeUnit.MILLISECONDS);
            }
        }catch(Exception ignored){}finally{try{nsd.stopServiceDiscovery(listener);}catch(Exception ignored){}}
    }
    List<Choice> scan(Context ctx)throws InterruptedException{
        List<Network> nets=WifiPath.networks(ctx,null);
        Network path=nets.isEmpty()?null:nets.get(0);
        ExecutorService scans=Executors.newFixedThreadPool(6);
        try{
            scans.submit(()->{
                try{
                    for(String item:WifiPath.discover(ctx)){
                        String[] parts=item.split(" · ");
                        if(parts.length==2)found(Family.MAGIC,parts[1],parts[0]);
                    }
                }catch(Exception ignored){}
            });
            scans.submit(()->wled(ctx));
            for(Family kind:new Family[]{Family.WIZ,Family.GOVEE,Family.LIFX,Family.YEELIGHT})
                scans.submit(()->{
                    if(kind==Family.GOVEE){synchronized(LanLamp.GOVEE_PORT){listen(path,kind);}}
                    else listen(path,kind);
                });
            scans.shutdown();scans.awaitTermination(4700,TimeUnit.MILLISECONDS);
        }finally{scans.shutdownNow();}
        List<Choice> list=new ArrayList<>(hits.values());
        list.sort(Comparator.comparing((Choice c)->c.kind).thenComparing(c->c.address));
        return list;
    }
}
