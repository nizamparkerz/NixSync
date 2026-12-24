package in.nixsync.light;

import java.net.*;
import java.io.*;

/** Serialised on Link.io. Status is mandatory on initial connection and reconnect only. */
final class StripPort implements Closeable {
    interface Dial { Socket open() throws IOException; }
    private final Dial dial;
    private Socket socket;
    private long lastWrite;
    private byte[] lastCommand;
    private final byte[] drain=new byte[1024];
    StripPort(Dial dial)throws IOException{this.dial=dial;open();}
    private void open()throws IOException{
        socket=dial.open();
        lastWrite=System.nanoTime();
        try{socket.setKeepAlive(true);}catch(SocketException ignored){}
    }
    private void check()throws IOException{
        // Drain pushes. Silence is normal. EOF and resets require a fresh socket.
        if(socket==null||socket.isClosed())throw new EOFException();
        InputStream in=socket.getInputStream();
        socket.setSoTimeout(4);
        try{
            for(int n=0;n<8;n++){
                if(in.read(drain)<0)throw new EOFException();
                if(in.available()==0)break;
            }
        }catch(SocketTimeoutException quiet){}
    }
    private void write(byte[] packet)throws IOException{
        socket.getOutputStream().write(packet);
        lastWrite=System.nanoTime();
    }
    private void recover()throws IOException{
        close();
        open();
    }
    void send(byte[] packet,boolean manual)throws IOException{
        try{
            if(socket==null||manual||System.nanoTime()-lastWrite>1000000000L)check();
            write(packet);
        }catch(IOException broken){
            recover();
            write(packet);
        }
        lastCommand=packet;
    }
    void maintain()throws IOException{
        try{
            check();
            if(System.nanoTime()-lastWrite>=2700000000L)write(Wire.packet(129,138,139));
        }catch(IOException broken){
            recover();
            // Never repeat a persistent colour write on recovery.
            if(lastCommand!=null){
                if(lastCommand[0]==0x31){
                    int rgb=(lastCommand[1]&255)<<16|(lastCommand[2]&255)<<8|(lastCommand[3]&255);
                    write(Wire.wifi(rgb,false));
                }else write(lastCommand);
            }
        }
    }
    public void close(){
        if(socket!=null)try{socket.close();}catch(IOException ignored){}
        socket=null;
    }
}
