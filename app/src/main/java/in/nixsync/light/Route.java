package in.nixsync.light;

import android.content.Context;
import android.net.Network;
import java.io.*;
import java.net.*;
import java.util.List;

/** Bind to the local Wi-Fi network when Android still has mobile data as default. */
final class Route {
    final String ip;
    final Network net;
    final InetAddress local;
    Route(Context ctx,String address)throws IOException{
        if(!Wire.local(address)||address.endsWith(".255")||address.endsWith(".0"))
            throw new IOException("Enter the light’s private IPv4 address.");
        ip=address;
        List<Network> paths=WifiPath.networks(ctx,ip);
        net=paths.isEmpty()?null:paths.get(0);
        local=net==null?Wire.source(ip):null;
    }
    Socket tcp(int port)throws IOException{
        Socket s=new Socket();
        try{
            if(net!=null)net.bindSocket(s);
            else if(local!=null)s.bind(new InetSocketAddress(local,0));
            s.connect(new InetSocketAddress(ip,port),1800);
            s.setSoTimeout(1500);s.setTcpNoDelay(true);
            return s;
        }catch(IOException|RuntimeException ex){s.close();throw ex;}
    }
    DatagramSocket datagram(int listen)throws IOException{
        DatagramSocket s=new DatagramSocket(null);
        try{
            if(net!=null)net.bindSocket(s);
            s.bind(new InetSocketAddress(local,listen));
            return s;
        }catch(IOException|RuntimeException ex){s.close();throw ex;}
    }
}
