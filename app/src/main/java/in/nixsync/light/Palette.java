package in.nixsync.light;
import java.nio.ByteBuffer;
import java.util.Arrays;

// Sample a small RGBA plane without allocating a bitmap or retaining pixels.
final class Palette {
    private final long[] weights=new long[13],red=new long[13],green=new long[13],blue=new long[13];
    private int previous=-1;
    int average,dominant;
    private static int rgb(long r,long g,long b,long w){
        return w==0?0:((int)(r/w)<<16)|((int)(g/w)<<8)|(int)(b/w);
    }
    void sample(ByteBuffer plane,int width,int height,int row,int pixel){
        Arrays.fill(weights,0);Arrays.fill(red,0);Arrays.fill(green,0);Arrays.fill(blue,0);
        long rs=0,gs=0,bs=0,total=0;
        int skip=Math.max(1,Math.max(width,height)/70);
        int count=0,used=0;
        for(int y=height/20;y<height-height/20;y+=skip){
            for(int x=width/24;x<width-width/24;x+=skip){
                int k=plane.position()+y*row+x*pixel;
                if(k+2>=plane.limit())break;
                count++;
                int r=plane.get(k)&255,g=plane.get(k+1)&255,b=plane.get(k+2)&255;
                int max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b)),delta=max-min;
                if(max<14)continue; // black bars and blank frames
                used++;
                rs+=r;gs+=g;bs+=b;total++;
                int bin=12;
                if(delta>max*.15){
                    double hue=max==r?(g-b)/(double)delta:max==g?2+(b-r)/(double)delta:4+(r-g)/(double)delta;
                    bin=(int)Math.floor(12.5+2*hue)%12;
                }
                int w=28+max/3+delta*2;
                weights[bin]+=w;red[bin]+=w*r;green[bin]+=w*g;blue[bin]+=w*b;
            }
        }
        if(used==0||used*40<count){average=dominant=0;previous=-1;return;}
        int best=0;
        for(int i=1;i<13;i++)if(weights[i]>weights[best])best=i;
        if(previous>=0&&weights[previous]*1.14>=weights[best])best=previous;
        previous=best;
        average=rgb(rs,gs,bs,total);
        dominant=rgb(red[best],green[best],blue[best],weights[best]);
    }
    static int fade(int from,int to,int speed){
        double f=.12+.88*speed/100.0;
        int c=0;
        for(int k=0;k<=16;k+=8){
            int a=(from>>k)&255,b=(to>>k)&255;
            int step=(int)Math.ceil(Math.abs(b-a)*f);
            c|=(a+Integer.signum(b-a)*step)<<k;
        }
        return c;
    }
}
