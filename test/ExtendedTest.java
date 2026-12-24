package in.nixsync.light;
import java.net.*;
import java.io.*;
import java.util.concurrent.*;
import java.nio.ByteBuffer;

public class ExtendedTest {
    static void test(boolean ok){if(!ok)throw new AssertionError();}
    static byte[] state=Wire.packet(129,51,35,97,19,0,0,0,255,0,10,0,15);
    static int connections=0;
    static void screen(){
        Palette p=new Palette();
        ByteBuffer b=ByteBuffer.allocate(48*10);
        for(int y=0;y<10;y++)for(int x=0;x<10;x++){
            int pos=y*48+4*x;
            if(y!=0&&y!=9)b.put(pos+(x<7?0:2),(byte)255);
        }
        p.sample(b,10,10,48,4);test(p.dominant==0xff0000);test(p.average==0xb2004c);
        p.sample(ByteBuffer.allocate(400),10,10,40,4);test(p.dominant==0&&p.average==0);
        for(int x=0;x<100;x++)b.put(x/10*48+x%10*4,(byte)0).put(x/10*48+x%10*4+1,(byte)255).put(x/10*48+x%10*4+2,(byte)0);
        p.sample(b,10,10,48,4);test(p.dominant==0xff00&&p.average==0xff00);
        test(Palette.fade(0,0x345678,100)==0x345678);
        int c=0;
        for(int i=0;i<80;i++)c=Palette.fade(c,0xfabcde,0);
        test(c==0xfabcde);
        System.out.println("RGBA stride, bar exclusion, average, dominant, dark, transitions passed");
    }
    public static void main(String[] args)throws Exception{
        screen();
        for(int id=0;id<22;id++){
            Scenes scene=new Scenes(id,0x138bcd,0xec7652,65,60);
            if(id<=11){
                byte[] packet=Scenes.nativePattern(id,65,60);
                CoreTest.bytes(packet,56,id==11?36:37+id,11,60,56+(id==11?36:37+id)+11+60);
            }
            int changes=0,prev=-1;
            for(int j=0;j<140;j++){
                int c=scene.at(j*.14);
                test((c>>16)<=153&&((c>>8)&255)<=153&&(c&255)<=153);
                if(prev!=c)changes++;prev=c;
            }
            test(changes>10);
        }
        Signal sig=new Signal();
        short[] samples=new short[1920],down=new short[960];
        for(int i=0;i<960;i++){samples[2*i]=12000;samples[2*i+1]=-12000;}
        sig.stereo(samples,down);test(down[0]==12000);
        for(int i=0;i<960;i++)samples[2*i]=0;
        for(int i=0;i<12;i++)sig.stereo(samples,down);
        test(sig.balance>.85&&down[0]==-6000);
        System.out.println("22 patterns, brightness limits, stereo downmix and panning passed.");

        try(ServerSocket server=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){
            server.setSoTimeout(10000);
            FutureTask<Integer> task=new FutureTask<>(()->{
                int total=0;
                for(int i=0;i<3;i++)try(Socket s=server.accept()){
                    s.setSoTimeout(6000);DataInputStream in=new DataInputStream(s.getInputStream());
                    test(in.readInt()==0x818a8b96);
                    s.getOutputStream().write(state);
                    if(i==0){
                        // Ignore the idle query, then close the socket before the next click.
                        test(in.readInt()==0x818a8b96);
                        continue;
                    }
                    if(i==1){
                        test(in.readInt()==0x71240fa4);test(in.readInt()==0x71230fa3);
                    }
                    while(true){
                        int header=in.read();if(header<0)break;
                        test(header==65);
                        byte[] tail=new byte[7];in.readFully(tail);total++;
                        if(i==1&&total==76)break;
                    }
                }
                return total;
            });
            Thread th=new Thread(task);th.setDaemon(true);th.start();
            try(StripPort strip=new StripPort(()->{
                connections++;
                Socket sock=new Socket(server.getInetAddress(),server.getLocalPort());
                sock.setSoTimeout(1000);Wire.handshake(sock);return sock;
            })){
                Thread.sleep(2900);strip.maintain();Thread.sleep(150);
                strip.send(Wire.packet(113,36,15),true);
                strip.send(Wire.packet(113,35,15),true);
                for(int i=0;i<180;i++){
                    strip.send(Wire.wifi(i*1234,false),false);
                    Thread.sleep(115);
                    if(i%12==3)strip.maintain();
                }
            }
            int count=task.get(3,TimeUnit.SECONDS);
            test(count>=180&&connections==3);
            System.out.println("Passed idle timeout, on/off, ignored status query and forced drop after frame 76. Received "+count+" colour packets on "+connections+" sockets.");
        }
    }
}
