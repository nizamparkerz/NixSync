package in.nixsync.light;

import java.util.Locale;

/** A protocol profile, never an arbitrary service, URL or command supplied by a peer. */
enum Family {
    MAGIC("Magic Home"), WLED("WLED"), WIZ("WiZ"), GOVEE("Govee"),
    LIFX("LIFX"), YEELIGHT("Yeelight"), SHELLY("Shelly RGBW2"),
    LEDNET("LEDnetWF", true), ELK("ELK-BLEDOM", true), TRIONES("Triones", true);

    final String title;
    final boolean ble;
    Family(String title){this(title,false);}
    Family(String title,boolean ble){this.title=title;this.ble=ble;}

    static Family bluetooth(String name,String mac){
        if(name==null)return null;
        String id=mac.replace(":","").substring(6).toUpperCase(Locale.ROOT);
        String n=name.toUpperCase(Locale.ROOT);
        if(n.startsWith("LEDNET")||n.startsWith("IOTWF")||n.startsWith("MAGIC")||
                n.startsWith("CONTROLLER")&&n.endsWith(id))return LEDNET;
        if(n.startsWith("ELK-BLEDOM")||n.startsWith("ELK_BLEDOM"))return ELK;
        if(n.startsWith("TRIONES")||n.startsWith("LEDBLE-")||n.startsWith("LEDBLUE-")||
                n.startsWith("QHM-")||n.startsWith("DREAM~")||n.startsWith("BRGLIGHT"))return TRIONES;
        return null;
    }
    boolean channel(int service,int characteristic){
        switch(this){
        case LEDNET:return characteristic==0xff01;
        case TRIONES:return service==0xffd5&&characteristic==0xffd9;
        case ELK:return service==0xfff0&&characteristic==0xfff3||service==0xffe5&&characteristic==0xffe9;
        default:return false;
        }
    }
    byte[] blePower(boolean on){
        switch(this){
        case LEDNET:return Wire.packet(113,on?35:36,15);
        case TRIONES:return new byte[]{(byte)0xcc,(byte)(on?35:36),51};
        case ELK:return new byte[]{126,4,4,(byte)(on?240:0),0,(byte)(on?1:0),-1,0,(byte)239};
        default:throw new IllegalArgumentException();
        }
    }
    byte[] bleRgb(int c,boolean compact){
        byte r=(byte)(c>>16),g=(byte)(c>>8),b=(byte)c;
        switch(this){
        case LEDNET:return Wire.btColor(c,compact);
        case TRIONES:return new byte[]{86,r,g,b,0,(byte)240,(byte)170};
        case ELK:return new byte[]{126,7,5,3,r,g,b,16,(byte)239};
        default:throw new IllegalArgumentException();
        }
    }
}
