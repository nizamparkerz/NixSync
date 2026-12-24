package in.nixsync.light;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** One local controller. Each instance runs on its own serial worker after pairing. */
final class LanLamp implements Closeable {
    // All Govee replies use the same destination port, even for unicast queries.
    static final Object GOVEE_PORT=new Object();
    private final Family family;
    private final Route route;
    private final int source=ThreadLocalRandom.current().nextInt(2,Integer.MAX_VALUE);
    private int seq,brightness=-1;
    private DatagramSocket udp;
    private Socket control,music;
    private byte[] target;
    private boolean lit;
    private long previous;
    boolean chase;

    LanLamp(Route route,Family family){this.route=route;this.family=family;}

    private JSONObject http(String path,String body)throws Exception{
        return new JSONObject(LocalHttp.exchange(route.tcp(80),path,body));
    }
    static boolean wiz(JSONObject obj){
        JSONObject r=obj.optJSONObject("result");
        return "getSystemConfig".equals(obj.optString("method"))&&r!=null&&
            r.optString("mac").matches("(?i)[0-9a-f]{12}")&&
            r.optString("moduleName").toUpperCase(Locale.ROOT).contains("RGB");
    }
    static boolean govee(JSONObject obj,boolean scan){
        JSONObject msg=obj.optJSONObject("msg");
        if(msg==null||!(scan?"scan":"devStatus").equals(msg.optString("cmd")))return false;
        JSONObject data=msg.optJSONObject("data");
        return data!=null&&(scan?data.has("sku")&&data.has("device"):data.has("onOff")&&data.has("color"));
    }
    void open()throws Exception{
        switch(family){
        case WLED:
            JSONObject info=http("/json/info",null);
            if(!info.has("ver")||info.getJSONObject("leds").optInt("count",0)<1)
                throw new IOException("No WLED LEDs reported.");
            chase=info.getJSONObject("leds").optInt("count",0)>1&&info.optInt("fxcount",0)>28;
            break;
        case SHELLY:
            JSONObject state=http("/color/0",null);
            if(!state.has("red")||!state.has("green")||!state.has("blue")||!state.has("gain")||
                !state.has("ison")||!"color".equals(state.optString("mode","color")))
                throw new IOException("Set Shelly RGBW2 to Color mode first.");
            break;
        case YEELIGHT:yeelight();break;
        case GOVEE:case WIZ:case LIFX:
            udp=route.datagram(0);
            if(family==Family.LIFX)target=query(2);
            probe();break;
        default:throw new IllegalArgumentException();
        }
    }
    void probe()throws Exception{
        if(family==Family.LIFX)query(101);
        else if(family==Family.GOVEE){synchronized(GOVEE_PORT){query(0);}}
        else if(family==Family.WIZ)query(0);
        else if(family==Family.YEELIGHT){
            music.setSoTimeout(5);
            try{if(music.getInputStream().read()<0)throw new EOFException();}
            catch(SocketTimeoutException quiet){}
        }else open();
    }
    private void yeelight()throws Exception{
        control=route.tcp(55443);
        write(control,Frames.yee(++seq,"get_prop","\"power\",\"rgb\""));
        BufferedInputStream input=new BufferedInputStream(control.getInputStream());
        JSONArray props=null;
        for(int i=0;i<6;i++){
            JSONObject j=new JSONObject(LocalHttp.line(input,4096));
            if(j.optInt("id")==seq){props=j.optJSONArray("result");break;}
        }
        if(props==null||props.length()<2||!props.optString(1).matches("[0-9]{1,8}"))
            throw new IOException("Use an RGB Yeelight with LAN control.");
        // Music mode removes the ordinary command quota. Only accept the selected bulb.
        InetAddress here=control.getLocalAddress();
        try(ServerSocket listener=new ServerSocket(0,1,here)){
            listener.setSoTimeout(2500);
            write(control,Frames.yee(++seq,"set_music","1,\""+here.getHostAddress()+"\","+listener.getLocalPort()));
            music=listener.accept();
            if(!control.getInetAddress().equals(music.getInetAddress()))throw new IOException("Unexpected peer.");
            music.setTcpNoDelay(true);
        }
    }
    private static void write(Socket socket,String msg)throws IOException{
        socket.getOutputStream().write(msg.getBytes(StandardCharsets.UTF_8));
    }
    static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    private void send(byte[] data,int port)throws IOException{
        udp.send(new DatagramPacket(data,data.length,InetAddress.getByName(route.ip),port));
    }
    private byte[] query(int type)throws Exception{
        boolean gov=family==Family.GOVEE,life=family==Family.LIFX;
        DatagramSocket receiver=gov?route.datagram(4002):udp;
        try{
            for(int pass=0;pass<2;pass++){
                if(life)send(Frames.lifx(source,++seq,target,type,0),56700);
                else if(gov)send(bytes(Frames.GOVEE_QUERY),4003);
                else send(bytes(Frames.WIZ_QUERY),38899);
                long until=System.nanoTime()+540000000L;
                receiver.setSoTimeout(180);
                byte[] buf=new byte[4096];
                while(System.nanoTime()<until){
                    DatagramPacket p=new DatagramPacket(buf,buf.length);
                    try{receiver.receive(p);}catch(SocketTimeoutException timeout){continue;}
                    if(!route.ip.equals(p.getAddress().getHostAddress()))continue;
                    if(life){
                        byte[] mac=Frames.target(Arrays.copyOf(buf,p.getLength()),source,seq,type==2?3:107);
                        if(mac!=null&&(target==null||Arrays.equals(mac,target)))return mac;
                    }else try{
                        JSONObject obj=new JSONObject(new String(buf,0,p.getLength(),StandardCharsets.UTF_8));
                        if(gov?govee(obj,false):wiz(obj))return null;
                    }catch(JSONException ignored){}
                }
            }
            throw new SocketTimeoutException("No RGB status from "+family.title+".");
        }finally{if(gov)receiver.close();}
    }
    private void gap(int ms)throws InterruptedException{
        long left=TimeUnit.MILLISECONDS.toNanos(ms)-(System.nanoTime()-previous);
        if(left>0)TimeUnit.NANOSECONDS.sleep(left);
        previous=System.nanoTime();
    }
    private void goveeSend(String msg)throws Exception{
        gap(85);send(bytes(msg),4003);
    }
    void power(boolean on)throws Exception{
        // All other profiles include power in the next colour command.
        if(family==Family.GOVEE){
            goveeSend(Frames.goveeValue("turn",on?1:0));brightness=-1;
        }else if(family==Family.LIFX){
            gap(55);send(Frames.lifxPower(source,++seq,target,on),56700);
        }else if(!on)paint(0,false,0);
        lit=on;
    }
    void paint(int value,boolean runChase,int speed)throws Exception{
        Frames f=new Frames(value);
        switch(family){
        case WLED:
            gap(160);
            if(!http("/json/state",f.wled(runChase,speed)).optBoolean("success",false))
                throw new IOException("WLED rejected the change.");
            break;
        case SHELLY:
            gap(210);
            if(!http(f.shelly(),null).has("ison"))throw new IOException("Shelly rejected the change.");
            break;
        case WIZ:
            gap(180);send(bytes(f.wiz()),38899);break;
        case GOVEE:
            if(value==0){if(lit)power(false);return;}
            if(!lit)power(true);
            if(brightness!=f.level){
                goveeSend(Frames.goveeValue("brightness",f.level));brightness=f.level;
            }
            goveeSend(f.goveeColor());break;
        case LIFX:
            gap(70);send(f.lifxColor(source,++seq,target),56700);break;
        case YEELIGHT:
            gap(90);write(music,f.yeelight(++seq));break;
        default:throw new IllegalArgumentException();
        }
    }
    public void close(){
        if(udp!=null)udp.close();
        if(music!=null)try{music.close();}catch(IOException ignored){}
        if(control!=null)try{control.close();}catch(IOException ignored){}
    }
}
