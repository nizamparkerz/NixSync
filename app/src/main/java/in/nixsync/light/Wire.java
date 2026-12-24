package in.nixsync.light;
import java.io.*;
import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

// Magic Home RGB controllers. Each command affects the entire strip.
final class Wire {
    static byte[] packet(int... bytes){
        byte[] data=new byte[bytes.length+1];int check=0;
        for(int i=0;i<bytes.length;i++){data[i]=(byte)bytes[i];check+=bytes[i];}
        data[bytes.length]=(byte)check;return data;
    }
    static byte[] wifi(int c,boolean steady){
        return packet(steady?0x31:0x41,c>>16,c>>8&255,c&255,0,0,15);
    }
    static byte[] magic(int model,int c,boolean steady){
        int op=steady?0x31:0x41,r=c>>16,g=c>>8&255,b=c&255;
        switch(model){
        case 0x33:case 0x04:case 0x08:return wifi(c,steady);
        case 0x06:return packet(op,r,g,b,0,240,15);
        case 0x07:return packet(op,r,g,b,0,0,240,15);
        case 0x25:return packet(op,r,g,b,0,0,0,15);
        default:throw new IllegalArgumentException();
        }
    }
    static byte[] transientCommand(byte[] saved){
        if(saved[0]!=0x31)return saved;
        byte[] cmd=saved.clone();
        cmd[0]=0x41;cmd[cmd.length-1]+=16;
        return cmd;
    }
    static byte[] bluetooth(int seq,byte[] data){
        byte[] out=new byte[data.length+8];
        out[1]=(byte)seq;out[2]=(byte)128;out[5]=(byte)data.length;out[6]=(byte)(data.length+1);out[7]=11;
        System.arraycopy(data,0,out,8,data.length);return out;
    }
    static byte[] btColor(int c,boolean compact){
        return compact?wifi(c,true):packet(0x31,c>>16,c>>8&255,c&255,0,0,240,15);
    }
    static boolean local(String s){
        if(s==null||!s.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))return false;
        String[] a=s.split("\\.");
        for(String x:a)if(Integer.parseInt(x)>255||x.length()>1&&x.startsWith("0"))return false;
        int b=Integer.parseInt(a[1]);
        return a[0].equals("10")||a[0].equals("172")&&b>=16&&b<=31||a[0].equals("192")&&b==168;
    }
    static boolean sameLan(InetAddress addr,int bits,String ip){
        if(!(addr instanceof Inet4Address)||bits<1||bits>32||!local(ip))return false;
        String[] parts=ip.split("\\.");
        byte[] a=addr.getAddress();
        for(int i=0;i<4&&bits>0;i++,bits-=8){
            int shift=8-Math.min(8,bits);
            if(((a[i]&255)>>shift)!=(Integer.parseInt(parts[i])>>shift))return false;
        }
        return true;
    }
    static InetAddress source(String ip){
        try{
            for(NetworkInterface it:Collections.list(NetworkInterface.getNetworkInterfaces())){
                if(!it.isUp()||it.isLoopback()||it.isPointToPoint())continue;
                String name=it.getName();
                if(!(name.startsWith("wlan")||name.startsWith("ap")||name.startsWith("swlan")||name.startsWith("wifi")))continue;
                for(InterfaceAddress a:it.getInterfaceAddresses())
                    if(sameLan(a.getAddress(),a.getNetworkPrefixLength(),ip))return a.getAddress();
            }
        }catch(Exception ignored){}
        return null;
    }
    static List<String> discover(DatagramSocket d,int attempts) throws IOException {
        Set<String> found=new LinkedHashSet<>(), targets=new LinkedHashSet<>();
        targets.add("255.255.255.255");
        try{
            for(NetworkInterface it:Collections.list(NetworkInterface.getNetworkInterfaces())){
                if(!it.isUp()||it.isLoopback()||it.isPointToPoint())continue;
                for(InterfaceAddress a:it.getInterfaceAddresses())
                    if(a.getBroadcast()!=null && local(a.getAddress().getHostAddress()))
                        targets.add(a.getBroadcast().getHostAddress());
            }
        }catch(Exception ignored){}
        {
            d.setBroadcast(true);d.setSoTimeout(240);
            byte[] ask="HF-A11ASSISTHREAD".getBytes(StandardCharsets.US_ASCII);
            for(int n=0;n<attempts;n++){
                for(String host:targets)try{
                    d.send(new DatagramPacket(ask,ask.length,InetAddress.getByName(host),48899));
                }catch(IOException ignored){}
                long until=System.nanoTime()+720000000L;
                while(System.nanoTime()<until){
                    DatagramPacket p=new DatagramPacket(new byte[256],256);
                    try{d.receive(p);}catch(SocketTimeoutException ex){continue;}
                    String[] fields=new String(p.getData(),0,p.getLength(),StandardCharsets.US_ASCII).trim().split(",");
                    String ip=p.getAddress().getHostAddress();
                    if(fields.length>=3&&fields[0].equals(ip)&&local(ip)&&fields[1].matches("(?i)[a-f0-9]{12}"))
                        found.add(fields[1].substring(6)+" · "+ip);
                }
                if(!found.isEmpty())break;
            }
        }
        return new ArrayList<>(found);
    }
    static final class WrongModel extends IOException{
        private static final long serialVersionUID=1L;
        WrongModel(int model){super("Magic Home model 0x"+Integer.toHexString(model)+" is not supported.");}
    }
    static String failure(IOException e,boolean opened,boolean bound,String ip){
        String who=(bound?"Wi-Fi":"Local")+" · "+ip+" · ";
        if(opened){
            if(e instanceof SocketTimeoutException)return who+"Port 5577 opened, but the RGB status timed out. Close Magic Home and tap the strip again.";
            if(e instanceof EOFException||e instanceof SocketException)return who+"Controller closed the link. Close Magic Home and retry.";
            return who+"No valid RGB status. Reconnect to the strip’s Wi-Fi and retry.";
        }
        if(e instanceof SocketTimeoutException)return who+"Port 5577 timed out. Stay on the strip’s Wi-Fi, switch mobile data off briefly and retry.";
        if(e instanceof ConnectException)return who+"Port 5577 refused the connection. Close Magic Home, power the controller off and on once, then retry.";
        return who+"No route to the controller. Check your Wi-Fi or hotspot and retry.";
    }
    static int handshake(Socket s)throws IOException{
        s.getOutputStream().write(packet(129,138,139));
        InputStream in=s.getInputStream();
        byte[] frame=new byte[14];int n=0;
        int timeout=s.getSoTimeout();
        long limit=System.nanoTime()+1000000L*(timeout>0?timeout:1800);
        try{
            // Power notifications or a partial push can precede a full status.
            for(int i=0;i<512;i++){
                long left=(limit-System.nanoTime())/1000000L;
                if(left<=0)throw new SocketTimeoutException();
                s.setSoTimeout((int)left);
                int b=in.read();if(b<0)throw new EOFException();
                if(n==0&&b!=129)continue;
                frame[n++]=(byte)b;
                if(n==14){
                    try{verify(frame);return frame[1]&255;}
                    catch(WrongModel e){throw e;}
                    catch(IOException bad){
                        int j=1;while(j<14&&(frame[j]&255)!=129)j++;
                        System.arraycopy(frame,j,frame,0,14-j);n=14-j;
                    }
                }
            }
            throw new IOException("No valid status frame.");
        }finally{s.setSoTimeout(timeout);}
    }
    static void verify(byte[] state)throws IOException{
        if(state.length!=14||(state[0]&255)!=129)throw new IOException("Unexpected controller response.");
        int sum=0;for(int i=0;i<13;i++)sum+=state[i];
        if((byte)sum!=state[13])throw new IOException("Incomplete status. Reconnect.");
        try{magic(state[1]&255,0,false);}catch(IllegalArgumentException e){throw new WrongModel(state[1]&255);}
    }
}
