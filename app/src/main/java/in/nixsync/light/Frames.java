package in.nixsync.light;

import java.nio.*;
import java.util.Arrays;

/** Wire formats use numbers from the colour engine only. Black maps to darkness. */
final class Frames {
    static final String WIZ_QUERY="{\"method\":\"getSystemConfig\",\"params\":{}}";
    static final String GOVEE_SCAN=govee("scan","\"account_topic\":\"reserve\"");
    static final String GOVEE_QUERY=govee("devStatus","");
    static final String YEELIGHT_SCAN="M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1982\r\n"+
        "MAN: \"ssdp:discover\"\r\nST: wifi_bulb\r\n\r\n";

    final int red,green,blue,peak,level,rgb;
    Frames(int c){
        int r=(c>>16)&255,g=(c>>8)&255,b=c&255;
        peak=Math.max(r,Math.max(g,b));
        int m=Math.max(1,peak);
        red=(255*r+m/2)/m;green=(255*g+m/2)/m;blue=(255*b+m/2)/m;
        level=Math.max(1,(100*peak+127)/255);
        rgb=(red<<16)|(green<<8)|blue;
    }
    String channels(){return "\"r\":"+red+",\"g\":"+green+",\"b\":"+blue;}
    String wiz(){
        return "{\"method\":\"setPilot\",\"params\":{\"state\":"+(peak!=0)+
            (peak==0?"":","+channels()+",\"dimming\":"+Math.max(10,level))+"}}";
    }
    static String govee(String cmd,String data){
        return "{\"msg\":{\"cmd\":\""+cmd+"\",\"data\":{"+data+"}}}";
    }
    static String goveeValue(String cmd,int value){
        return govee(cmd,"\"value\":"+value);
    }
    String goveeColor(){return govee("colorwc","\"color\":{"+channels()+"},\"colorTemInKelvin\":0");}
    String shelly(){
        if(peak==0)return "/color/0?turn=off";
        return "/color/0?turn=on&effect=0&red="+red+"&green="+green+"&blue="+blue+"&white=0&gain="+level+"&transition=0";
    }
    String wled(boolean chase,int speed){
        // Suppress WLED's UDP notification for this request to avoid lighting unselected peers.
        if(peak==0)return "{\"on\":false,\"tt\":0,\"udpn\":{\"nn\":true}}";
        return "{\"on\":true,\"bri\":"+peak+",\"tt\":0,\"udpn\":{\"nn\":true},"+
            "\"seg\":{\"on\":true,\"bri\":255,\"fx\":"+(chase?"28,\"sx\":"+(speed*255/100):"0")+
            ",\"col\":[["+red+","+green+","+blue+",0]"+(chase?",[0,0,0,0]":"")+"]}}";
    }
    static String yee(int id,String method,String args){
        return "{\"id\":"+id+",\"method\":\""+method+"\",\"params\":["+args+"]}\r\n";
    }
    String yeelight(int id){
        return peak==0?yee(id,"set_power","\"off\",\"sudden\",0"):yee(id,"set_scene","\"color\","+rgb+","+level);
    }

    static ByteBuffer le(byte[] data){return ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);}
    static byte[] lifx(int source,int seq,byte[] target,int type,int payload){
        byte[] out=new byte[36+payload];
        ByteBuffer b=le(out);
        b.putShort((short)out.length).putShort((short)(target==null?0x3400:0x1400)).putInt(source);
        if(target!=null)b.put(target,0,8);
        out[22]=(byte)((type==2||type==101)?1:0);
        out[23]=(byte)seq;b.putShort(32,(short)type);
        return out;
    }
    static byte[] target(byte[] data,int source,int seq,int type){
        if(data.length<(type==3?41:88))return null;
        ByteBuffer b=le(data);
        if((b.getShort(0)&65535)!=data.length||(b.getShort(2)&4095)!=1024||b.getInt(4)!=source||
            (data[23]&255)!=(seq&255)||b.getShort(32)!=type)return null;
        if(type==3&&(data[36]!=1||b.getInt(37)!=56700))return null;
        for(int i=8;i<14;i++)if(data[i]!=0)return Arrays.copyOfRange(data,8,16);
        return null;
    }
    static byte[] lifxPower(int source,int seq,byte[] mac,boolean on){
        byte[] out=lifx(source,seq,mac,117,6);
        if(on)out[36]=out[37]=-1;
        return out;
    }
    byte[] lifxColor(int source,int seq,byte[] mac){
        byte[] out=lifx(source,seq,mac,102,13);
        int min=Math.min(red,Math.min(green,blue)),delta=255-min;
        double h=delta==0?0:red==255?(green-blue)/(double)delta:
            green==255?2+(blue-red)/(double)delta:4+(red-green)/(double)delta;
        if(h<0)h+=6;
        le(out).putShort(37,(short)Math.round(65535*h/6)).putShort(39,(short)(peak==0?0:delta*257))
            .putShort(41,(short)(peak*257)).putShort(43,(short)3500);
        return out;
    }
}
