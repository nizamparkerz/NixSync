package in.nixsync.light;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Single fixed-address HTTP exchange with bounded responses. No proxies, cookies or redirects. */
final class LocalHttp {
    private static final int LIMIT=32768;
    static String line(InputStream in,int max)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        for(int i=0;i<max;i++){
            int c=in.read();
            if(c<0)throw new EOFException();
            if(c=='\n')return bytes.toString("UTF-8").trim();
            bytes.write(c);
        }
        throw new IOException("Reply line too long.");
    }
    static int size(String value,int radix)throws IOException{
        try{
            int n=Integer.parseInt(value.trim(),radix);
            if(n>=0&&n<=LIMIT)return n;
        }catch(NumberFormatException ignored){}
        throw new IOException("Invalid response length.");
    }
    static String exchange(Socket socket,String path,String json)throws IOException{
        try(Socket s=socket){
            String host=s.getInetAddress().getHostAddress();
            byte[] body=json==null?new byte[0]:json.getBytes(StandardCharsets.UTF_8);
            String header=(json==null?"GET ":"POST ")+path+" HTTP/1.1\r\nHost: "+host+
                "\r\nAccept: application/json\r\nConnection: close\r\n"+
                (json==null?"":"Content-Type: application/json\r\nContent-Length: "+body.length+"\r\n")+"\r\n";
            OutputStream out=s.getOutputStream();
            out.write(header.getBytes(StandardCharsets.US_ASCII));out.write(body);out.flush();
            DataInputStream in=new DataInputStream(new BufferedInputStream(s.getInputStream()));
            if(!line(in,512).matches("HTTP/1\\.[01] 200( .*)?"))throw new IOException("The light refused local HTTP control.");
            int length=-1;boolean chunked=false;
            for(int n=0;;n++){
                if(n>=64)throw new IOException("Too many headers.");
                String h=line(in,2048).toLowerCase(Locale.ROOT);
                if(h.isEmpty())break;
                if(h.startsWith("content-length:"))length=size(h.substring(15),10);
                if(h.startsWith("transfer-encoding:")&&h.contains("chunked"))chunked=true;
            }
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            if(chunked){
                for(int i=0;;i++){
                    if(i>=512)throw new IOException("Too many chunks.");
                    int len=size(line(in,128).split(";",2)[0],16);
                    if(len==0)break;
                    if(len+bytes.size()>LIMIT)throw new IOException("Response too long.");
                    byte[] chunk=new byte[len];in.readFully(chunk);bytes.write(chunk);
                    if(!line(in,3).isEmpty())throw new IOException("Invalid chunk.");
                }
            }else if(length>=0){
                byte[] chunk=new byte[length];in.readFully(chunk);bytes.write(chunk);
            }else{
                byte[] buf=new byte[2048];int read;
                while((read=in.read(buf))>=0){
                    if(bytes.size()+read>LIMIT)throw new IOException("Response too long.");
                    bytes.write(buf,0,read);
                }
            }
            return bytes.toString("UTF-8");
        }
    }
}
