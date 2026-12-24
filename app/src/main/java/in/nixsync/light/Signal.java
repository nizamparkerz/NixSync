package in.nixsync.light;

// A 20 ms mono frame at 48 kHz. Separate low end and broadband envelopes.
final class Signal {
    static final int[] COLORS={0xa1ff42,0x00e7cc,0x279aff,0x8b51ff,0xff3989,0xff5129,0xffb327,0xffe4bf};
    double balance,body,treble,air,dc,lo,lo2,avg=.03,avgBass=.02,env,bass,phase;
    int hold,index,silent;
    static double clamp(double x){ return Math.max(0,Math.min(1,x)); }
    static int scale(int c,double f){
        f=clamp(f);
        return (int)(((c>>16)&255)*f)<<16 | (int)(((c>>8)&255)*f)<<8 | (int)((c&255)*f);
    }
    static int mix(int a,int b,double f){
        return scale(a,1-f)+scale(b,f);
    }
    static int cycle(double phase){
        double x=(phase%1)*7; int k=(int)x;
        return mix(COLORS[k],COLORS[(k+1)%7], x-k);
    }
    // Preserve the louder side when stereo channels cancel in a mono mix.
    void stereo(short[] interleaved,short[] mono){
        double left=0,right=0;
        for(int i=0;i<mono.length;i++){
            int l=interleaved[2*i],r=interleaved[2*i+1];
            left+=l*l;right+=r*r;
            mono[i]=(short)(l*r<0?(Math.abs(l)>=Math.abs(r)?l:r):((l+r)/2));
        }
        balance=balance*.8+.2*(right-left)/(left+right+1);
    }
    int frame(short[] samples,int mode,int hue,int gain,int level,boolean mic){
        double sum=0,low=0,high=0;
        for(short sample:samples){
            double x=sample/32768.0;
            dc+=.003*(x-dc);
            x-=dc;
            lo+=.024*(x-lo);
            lo2+=.024*(lo-lo2);
            body+=.29*(x-body);high+=(x-body)*(x-body);
            sum+=x*x; low+=lo2*lo2;
        }
        double rms=Math.sqrt(sum/samples.length), bottom=Math.sqrt(low/samples.length);
        double sens=Math.pow(2,(gain-50)/32.0);
        double gate=(mic?.002:.00022)/sens;
        if(rms<gate){silent++;rms=bottom=0;}else silent=0;
        avg=Math.max(gate*4,avg*.978+.022*rms);
        avgBass=Math.max(gate*3,avgBass*.975+.025*bottom);
        double volume=clamp(.5*sens*rms/(avg+.0008));
        double kick=clamp(.45*sens*bottom/(avgBass+.0006));
        treble=Math.sqrt(high/samples.length);
        air=.77*air+.23*clamp(treble/(rms+.0006)*1.8)*volume;
        env=Math.max(env*.89,volume);bass=Math.max(bass*.85,kick);
        if(--hold<=0 && rms>gate && (bottom>1.48*avgBass || rms>1.6*avg) && volume>.18){
            hold=16; index=(index+1)%7;
        }
        phase=(phase+.001+.004*env)%1;
        int rgb=COLORS[hue];double factor=.08+.92*env;
        if(mode==0)factor=.08+.92*bass;
        if(mode==1){rgb=COLORS[(index+hue)%7];factor=.19+.81*env;}
        if(mode==2){rgb=cycle(phase+hue/7.0);factor=.24+.76*env;}
        if(mode==3){rgb=mix(rgb,0xffdbb6,bass*.7);factor=.14+.86*env;}
        if(mode==4){rgb=mix(0x003bff,0xff035a,bass);factor=.16+.84*env;}
        if(mode==5){rgb=mix(0x00ffc5,0x7900ff,.5+.5*Math.sin(phase*13));factor=.24+.76*env;}
        if(mode==6){rgb=mix(0xdd1400,0xffb31f,env);factor=.09+.91*bass;}
        if(mode==7){rgb=mix(0x2700ff,0x64faff,clamp(air*2));factor=.12+.88*air;}
        if(mode==8){rgb=mix(COLORS[hue],COLORS[(hue+3)%7],clamp(.5+balance));factor=.15+.85*env;}
        if(mode==9){rgb=cycle((1.0+index/7.0+phase*.33+air*.15)%1);factor=.10+.9*Math.sqrt(env);}
        return scale(rgb,level/100.0*factor);
    }
}
