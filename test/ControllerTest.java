package in.nixsync.light;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public class ControllerTest {
    static void test(boolean v){if(!v)throw new AssertionError();}
    private static void ble()throws Exception{
        String mac="AA:BB:CC:11:22:33";
        test(Family.bluetooth("ELK-BLEDOM",mac)==Family.ELK);
        test(Family.bluetooth("Triones:112233",mac)==Family.TRIONES);
        test(Family.bluetooth("LEDnetWF-112233",mac)==Family.LEDNET);
        test(Family.bluetooth("Headphones",mac)==null);
        test(!Family.ELK.channel(0xffd5,0xffd9)&&Family.ELK.channel(0xfff0,0xfff3));
        test(Family.TRIONES.channel(0xffd5,0xffd9)&&!Family.TRIONES.channel(0xfff0,0xfff3));
        CoreTest.bytes(Family.ELK.blePower(true),126,4,4,240,0,1,255,0,239);
        CoreTest.bytes(Family.ELK.blePower(false),126,4,4,0,0,0,255,0,239);
        CoreTest.bytes(Family.ELK.bleRgb(0x123456,false),126,7,5,3,18,52,86,16,239);
        CoreTest.bytes(Family.TRIONES.blePower(false),204,36,51);
        CoreTest.bytes(Family.TRIONES.bleRgb(0xff0181,false),86,255,1,129,0,240,170);
        test(Arrays.equals(Family.LEDNET.bleRgb(0x123456,false),Wire.btColor(0x123456,false)));
    }
    private static void magic()throws IOException{
        for(int model:new int[]{0x04,0x06,0x07,0x08,0x25,0x33}){
            Wire.verify(Wire.packet(129,model,35,97,19,0,0,0,255,0,10,0,15));
            byte[] command=Wire.magic(model,0xff00aa,false);
            test(command.length==((model==7||model==0x25)?9:8));
            test((command[command.length-3]&255)==((model==6||model==7)?240:0));
            test(Arrays.equals(Wire.transientCommand(Wire.magic(model,0xff00aa,true)),command));
        }
        test(Arrays.equals(Wire.magic(51,0x123456,false),Wire.wifi(0x123456,false)));
        try{Wire.verify(Wire.packet(129,0x21,35,97,19,0,0,0,255,0,10,0,15));throw new AssertionError();}
        catch(Wire.WrongModel ok){}
    }
    static void formats(){
        Frames rgb=new Frames(0x804000);
        test(rgb.peak==128&&rgb.red==255&&rgb.green==128&&rgb.blue==0&&rgb.level==50);
        test(rgb.wiz().equals("{\"method\":\"setPilot\",\"params\":{\"state\":true,\"r\":255,\"g\":128,\"b\":0,\"dimming\":50}}"));
        test(rgb.goveeColor().equals("{\"msg\":{\"cmd\":\"colorwc\",\"data\":{\"color\":{\"r\":255,\"g\":128,\"b\":0},\"colorTemInKelvin\":0}}}"));
        test(Frames.goveeValue("turn",0).equals("{\"msg\":{\"cmd\":\"turn\",\"data\":{\"value\":0}}}"));
        test(rgb.yeelight(3).equals("{\"id\":3,\"method\":\"set_scene\",\"params\":[\"color\",16744448,50]}\r\n"));
        test(rgb.shelly().equals("/color/0?turn=on&effect=0&red=255&green=128&blue=0&white=0&gain=50&transition=0"));
        test(rgb.wled(false,0).contains("\"fx\":0,\"col\":[[255,128,0,0]]"));
        test(rgb.wled(true,100).contains("\"fx\":28,\"sx\":255"));
        Frames black=new Frames(0);
        test(black.wiz().contains("\"state\":false")&&black.wled(false,0).contains("\"on\":false"));
        test(black.shelly().endsWith("turn=off")&&black.yeelight(4).contains("\"off\""));
        byte[] mac={1,2,3,4,5,6,0,0},packet=new Frames(0x00ff00).lifxColor(96,9,mac);
        test(packet.length==49&&packet[3]==0x14&&packet[23]==9&&packet[32]==102);
        test(Frames.le(packet).getShort(37)==21845&&Frames.le(packet).getShort(39)==-1&&
             Frames.le(packet).getShort(41)==-1&&Frames.le(packet).getShort(43)==3500);
        byte[] service=Frames.lifx(96,45,mac,3,5);
        service[36]=1;Frames.le(service).putInt(37,56700);
        test(Arrays.equals(mac,Frames.target(service,96,45,3)));
        test(Frames.target(service,96,46,3)==null&&Frames.target(service,99,45,3)==null);
        test(Frames.target(Arrays.copyOf(service,29),96,45,3)==null);
        test(Frames.lifxPower(96,46,mac,false)[36]==0);
    }
    static void http(String body,String response,String expected)throws Exception{
        try(ServerSocket server=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){
            server.setSoTimeout(2500);
            FutureTask<Boolean> fake=new FutureTask<>(()->{
                try(Socket s=server.accept();DataInputStream in=new DataInputStream(s.getInputStream())){
                    s.setSoTimeout(2000);
                    String h=LocalHttp.line(in,1024);
                    test(h.equals(body==null?"GET /json/info HTTP/1.1":"POST /json/state HTTP/1.1"));
                    int size=0;
                    while(!(h=LocalHttp.line(in,1024)).isEmpty()){
                        if(h.startsWith("Content-Length: "))size=Integer.parseInt(h.substring(16));
                    }
                    byte[] data=new byte[size];in.readFully(data);
                    test(Objects.equals(new String(data,StandardCharsets.UTF_8),body==null?"":body));
                    s.getOutputStream().write(response.getBytes(StandardCharsets.UTF_8));
                }
                return true;
            });
            new Thread(fake).start();
            try(Socket client=new Socket(server.getInetAddress(),server.getLocalPort())){
                client.setSoTimeout(2500);
                String result=LocalHttp.exchange(client,body==null?"/json/info":"/json/state",body);
                test(expected!=null&&result.equals(expected));
            }catch(IOException e){if(expected!=null)throw e;}
            test(fake.get(3,TimeUnit.SECONDS));
        }
    }
    static void lanes()throws Exception{
        List<Integer> actions=Collections.synchronizedList(new ArrayList<>());
        CountDownLatch release=new CountDownLatch(1),responded=new CountDownLatch(7);
        Lane[] lights=new Lane[8];
        for(int i=0;i<lights.length;i++)lights[i]=new Lane();
        lights[0].command(()->{try{release.await(3,TimeUnit.SECONDS);}catch(InterruptedException e){throw new AssertionError();}});
        for(int i=1;i<8;i++)lights[i].frame(responded::countDown);
        for(int i=0;i<2000;i++)lights[0].frame(()->actions.add(-1));
        lights[0].command(()->actions.add(0)); // Off cancels stale colours.
        lights[0].command(()->actions.add(1));
        for(int i=2;i<=2000;i++){final int c=i;lights[0].frame(()->actions.add(c));}
        test(responded.await(1500,TimeUnit.MILLISECONDS));test(actions.isEmpty());
        release.countDown();
        lights[0].worker.submit(()->{}).get(2,TimeUnit.SECONDS);
        // Waiting for a lane must not cancel the colour queued before it, even if the lane then closes.
        CountDownLatch hold=new CountDownLatch(1),flushed=new CountDownLatch(1);
        lights[0].command(()->{try{hold.await(3,TimeUnit.SECONDS);}catch(InterruptedException e){throw new AssertionError();}});
        lights[0].frame(()->actions.add(3000));lights[0].after(flushed::countDown);
        test(flushed.getCount()==1);hold.countDown();
        test(flushed.await(2,TimeUnit.SECONDS));
        test(actions.equals(Arrays.asList(0,1,2000,3000)));
        for(Lane lane:lights){lane.close(()->{});lane.frame(()->actions.add(-2));}
        CountDownLatch late=new CountDownLatch(1);lights[0].after(late::countDown);test(late.getCount()==0);
        test(actions.equals(Arrays.asList(0,1,2000,3000)));
    }
    public static void main(String[] args)throws Exception{
        ble();magic();formats();lanes();
        String ok="HTTP/1.1 200 OK\r\n";
        http(null,ok+"Content-Length: 2\r\n\r\n{}","{}");
        http(new Frames(0x804000).wled(true,88),ok+"Transfer-Encoding: chunked\r\n\r\n5\r\n{\"suc\r\nb\r\ncess\":true}\r\n0\r\n\r\n","{\"success\":true}");
        http(null,"HTTP/1.1 302 Redirect\r\nLocation: https://example.com/\r\n\r\n",null);
        http(null,ok+"Content-Length: 99999999\r\n\r\n",null);
        System.out.println("Passed Magic Home variants, BLE profiles, LAN formats, HTTP loopback, invalid replies and 8 independent output queues.");
    }
}
