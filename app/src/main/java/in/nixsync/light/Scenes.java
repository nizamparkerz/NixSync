package in.nixsync.light;

// Index 0: seven colours, 1–7: gradual, 8–10: pairs, 11: RGB, 12: candle, 13: custom.
final class Scenes {
    static final int[] SEVEN={0xff0000,0x00ff00,0x0000ff,0xffff00,0x00ffff,0xff00ff,0xffffff};
    static final int[][] MOODS={
        {0x031d8b,0x005fff,0x00ecdb,0x004392},
        {0xff5600,0xf81450,0x720db2,0x330351},
        {0x00bf72,0x03f6ef,0x5400ff,0x09055c},
        {0xff0080,0x7f00fa,0x073cff,0x00a0ff},
        {0x690400,0xf11101,0xff7d00,0xb72502},
        {0x031603,0x127b26,0x8dd631,0x07563e},
        {0xff85ae,0xffd9ad,0xad93ff,0x7ad7ff},
        {0x0d0b37,0x2e1a87,0x4155ce,0xb3caff,0x34287c}
    };
    static final int[] WARM={0xff7318,0xcf4206,0xff6610,0xff831d,0xe65a0a,0xff7418,0xba3905,0xf35c09};
    static byte[] nativePattern(int which,int speed,int level){
        if(which<0||which>11||speed<1||speed>100||level<1||level>100)throw new IllegalArgumentException();
        return Wire.packet(0x38,which==11?0x24:0x25+which,1+(100-speed)*30/100,level);
    }
    final int[] colors;
    final int which,level,speed;
    final long start;
    Scenes(int which,int a,int b,int speed,int level){
        this.which=which;this.level=level;this.speed=speed;start=System.nanoTime();
        if(which==0)colors=SEVEN;
        else if(which<=7)colors=new int[]{SEVEN[which-1],0};
        else if(which==8)colors=new int[]{SEVEN[0],SEVEN[1]};
        else if(which==9)colors=new int[]{SEVEN[0],SEVEN[2]};
        else if(which==10)colors=new int[]{SEVEN[1],SEVEN[2]};
        else if(which==11)colors=new int[]{SEVEN[0],SEVEN[1],SEVEN[2]};
        else if(which==12)colors=WARM;
        else if(which==13)colors=new int[]{a,b};
        else colors=MOODS[which-14];
    }
    int at(double seconds){
        double period=which==12?.58-.0045*speed:6.7-.062*speed;
        double phase=seconds/period;
        int i=(int)(phase%colors.length);
        double f=.5-.5*Math.cos(Math.PI*(phase-Math.floor(phase)));
        return Signal.scale(Signal.mix(colors[i],colors[(i+1)%colors.length],f),level/100.0);
    }
}
