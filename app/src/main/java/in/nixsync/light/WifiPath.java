package in.nixsync.light;
import android.content.Context;
import android.net.*;
import java.io.*;
import java.net.*;
import java.util.*;

// Bind just our sockets. The controller's access point can be local-only while
// Android keeps cellular as the default for internet traffic.
final class WifiPath {
    static List<Network> networks(Context ctx, String target){
        List<Network> matches=new ArrayList<>();
        ConnectivityManager cm=ctx.getSystemService(ConnectivityManager.class);
        if(cm==null)return matches;
        try{
            // Take a fresh snapshot on each user-initiated operation.
            for(Network n:cm.getAllNetworks()){
                NetworkCapabilities caps=cm.getNetworkCapabilities(n);
                if(caps==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    ||caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
                if(target==null){matches.add(n);continue;}
                LinkProperties props=cm.getLinkProperties(n);
                if(props==null)continue;
                for(LinkAddress addr:props.getLinkAddresses()){
                    if(Wire.sameLan(addr.getAddress(),addr.getPrefixLength(),target)){
                        matches.add(n);break;
                    }
                }
            }
        }catch(RuntimeException ignored){}
        return matches;
    }
    static List<String> discover(Context ctx)throws IOException{
        for(Network n:networks(ctx,null)){
            try(DatagramSocket d=new DatagramSocket()){
                n.bindSocket(d);
                List<String> found=Wire.discover(d,2);
                if(!found.isEmpty())return found;
            }catch(IOException|SecurityException ignored){}
        }
        // A phone hosting a hotspot may expose only the ordinary local route.
        try(DatagramSocket d=new DatagramSocket()){return Wire.discover(d,3);}
    }
    static Socket connect(Context ctx,String ip)throws IOException{
        if(!Wire.local(ip))throw new IOException("Enter a private IPv4 address.");
        List<Network> paths=networks(ctx,ip);
        IOException last=null;
        for(int pass=0;pass<2;pass++){
            Socket s=new Socket();
            boolean bound=false,opened=false,keep=false;
            try{
                if(!paths.isEmpty()){
                    try{
                        paths.get(pass%paths.size()).bindSocket(s);
                        bound=true;
                    }catch(IOException|SecurityException ex){
                        s.close();s=new Socket();
                    }
                }
                if(!bound){
                    InetAddress local=Wire.source(ip);
                    if(local!=null && pass==0)s.bind(new InetSocketAddress(local,0));
                }
                String path=bound?"Wi-Fi":"local network";
                Link.status=(pass==0?"Connecting":"Retrying")+" via "+path+" · "+ip;
                s.connect(new InetSocketAddress(ip,5577),3000);
                opened=true;
                s.setTcpNoDelay(true);
                s.setSoTimeout(1800);
                Link.status="Connected via "+path+". Checking RGB status…";
                Wire.handshake(s);
                keep=true;
                return s;
            }catch(Wire.WrongModel e){throw e;}
            catch(IOException e){
                String reason=Wire.failure(e,opened,bound,ip);
                last=new IOException(reason,e);
                if(pass==0){
                    try{Thread.sleep(300);}catch(InterruptedException ie){Thread.currentThread().interrupt();throw last;}
                }
            }finally{if(!keep)try{s.close();}catch(IOException ignored){}}
        }
        throw last;
    }
}
