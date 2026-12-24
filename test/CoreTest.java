package in.nixsync.light;
import java.io.*;
import java.util.*;
import java.net.*;
public final class CoreTest {
    static void check(boolean a){if(!a)throw new AssertionError();}
    static void bytes(byte[] x,int... b){
        check(x.length==b.length);
        for(int i=0;i<x.length;i++)check((x[i]&255)==b[i]);
    }
    static double tone(int hz){
        Signal s=new Signal();
        short[] buf=new short[960];
        for(int i=0;i<100;i++){
            for(int j=0;j<buf.length;j++)buf[j]=(short)(8500*Math.sin(2*Math.PI*hz*(i*960+j)/48000));
            s.frame(buf,0,1,50,80,false);
        }
        return s.avgBass;
    }
    public static void main(String[] args)throws Exception{
        check(Wire.local("192.168.1.255")&&Wire.local("172.30.11.1")&&Wire.local("10.11.0.1"));
        for(String bad:new String[]{"256.1.2.3","8.8.8.8","127.0.0.1","172.32.0.1","192.168.033.1","example.com"})check(!Wire.local(bad));
        bytes(Wire.packet(129,138,139),0x81,0x8a,0x8b,0x96);
        bytes(Wire.wifi(0xff0000,false),65,255,0,0,0,0,15,79);
        bytes(Wire.bluetooth(7,Wire.btColor(0xff0000,false)),0,7,128,0,0,9,10,11,49,255,0,0,0,0,240,15,47);
        byte[] state=Wire.packet(129,51,35,97,19,0,0,0,255,0,10,0,15);
        Wire.verify(state);state[3]++;
        try{Wire.verify(state);throw new AssertionError();}catch(IOException ok){}
        state[3]--;
        try{Wire.verify(Wire.packet(129,11,35,97,19,0,0,0,255,0,10,0,15));throw new AssertionError();}catch(IOException ok){}
        String target="10.10.123.3";
        InetAddress wifi=InetAddress.getByName("10.10.123.104");
        check(Wire.sameLan(wifi,24,target));
        check(!Wire.sameLan(wifi,24,"10.10.124.3"));
        check(!Wire.sameLan(wifi,0,target));
        check(!Wire.sameLan(wifi,25,"10.10.123.150"));
        check(Wire.sameLan(wifi,23,"10.10.122.3"));
        check(!Wire.sameLan(InetAddress.getByName("::1"),24,target));
        check(Wire.failure(new SocketTimeoutException(),false,true,target).contains("5577 timed out"));
        check(Wire.failure(new SocketTimeoutException(),true,true,target).contains("status timed out"));
        check(Wire.failure(new ConnectException(),false,false,target).contains("refused"));
        check(tone(70)>tone(5000)*12);
        Random r=new Random(17);
        for(int mode=0;mode<10;mode++){
            Signal s=new Signal();short[] data=new short[960];
            for(int i=0;i<500;i++){
                for(int k=0;k<960;k++)data[k]=(short)r.nextInt();
                int rgb=s.frame(data,mode,i%8,75,60,false);
                check((rgb>>16)<=153&&((rgb>>8)&255)<=153&&(rgb&255)<=153);
            }
            Arrays.fill(data,(short)0);
            for(int i=0;i<200;i++)s.frame(data,mode,4,50,60,true);
            check(s.silent>145&&s.env<.01);
        }
        try(ServerSocket server=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){
            Thread fake=new Thread(()->{
                try(Socket sock=server.accept()){
                    DataInputStream in=new DataInputStream(sock.getInputStream());
                    check(in.readInt()==0x818a8b96);
                    sock.getOutputStream().write(new byte[]{(byte)0xf0,0x71,0x23,(byte)0x84});
                    byte[] bad=state.clone();bad[4]++;
                    sock.getOutputStream().write(bad);
                    sock.getOutputStream().write(state,0,6);
                    Thread.sleep(25);
                    sock.getOutputStream().write(state,6,8);
                    byte[] cmd=new byte[8];in.readFully(cmd);
                    bytes(cmd,0x41,0,115,83,0,0,15,22);
                    sock.getOutputStream().write(1);
                }catch(Exception ex){throw new RuntimeException(ex);}
            });fake.start();
            try(Socket client=new Socket(server.getInetAddress(),server.getLocalPort())){
                client.setSoTimeout(2500);Wire.handshake(client);
                check(client.getSoTimeout()==2500);
                client.getOutputStream().write(Wire.wifi(0x007353,false));
                check(client.getInputStream().read()==1);
            }fake.join();
        }
        System.out.println("Subnet selection, error messages, partial and mixed packets, RGB frames, state verification, local IP checks, TCP handshake, BLE framing, bass detection, silence and all ten modes passed.");
    }
}
