package in.nixsync.light;

import java.util.*;

final class VoiceTest {
    private static void match(String s,String expect){
        VoiceCommand c=VoiceCommand.parse(s,65);
        String actual=c==null?"":c.action+"/"+c.colour+"/"+c.brightness+"/"+c.scene;
        if(!actual.equals(expect))throw new AssertionError(s+" -> "+actual+" expected "+expect);
    }
    public static void main(String[] args){
        for(String s:new String[]{"off","Switch off the lights","lights off","turn the lights off","turn off my bedroom lights","set brightness to 0%","zero percent","Turn off all the lights."})match(s,"OFF/-1/-1/-1");
        for(String s:new String[]{"ON","Please turn on the lights.","Turn the light on","turn LED lights on","switch on the strips","power on"})match(s,"ON/-1/-1/-1");
        for(int i=1;i<=100;i++){
            match("set the brightness to "+i+"%","SET/-1/"+i+"/-1");
            match("make the lights blue at "+i+" percent","SET/23295/"+i+"/-1");
        }
        match("blue at forty percent","SET/23295/40/-1");
        match("turn the lights blue","SET/23295/-1/-1");
        match("warm white","SET/16765853/-1/-1");
        match("dim the lights to twenty-five percent","SET/-1/25/-1");
        match("dim to twenty-five percent","SET/-1/25/-1");
        match("brighter","SET/-1/80/-1");
        match("dimmer","SET/-1/50/-1");
        match("fifty five percent","SET/-1/55/-1");
        match("one hundred percent","SET/-1/100/-1");
        match("set the lights to red at 50%","SET/16711680/50/-1");
        match("stop sync","STOP/-1/-1/-1");
        match("play the sunset effect","EFFECT/-1/-1/15");
        match("candle","EFFECT/-1/-1/12");
        match("rainbow","EFFECT/-1/-1/0");
        match("northern lights","EFFECT/-1/-1/16");
        match("resume","ON/-1/-1/-1");
        match("resume the lights","");
        for(String[] icon:new String[][]{{"on","ON/-1/-1/-1"},{"off","OFF/-1/-1/-1"},{"dimmer","SET/-1/50/-1"},{"brighter","SET/-1/80/-1"}})match(icon[0],icon[1]);
        if(VoiceCommand.first(Arrays.asList("nights of","lights off"),65).action!=VoiceCommand.Action.OFF)throw new AssertionError();
        for(String no:new String[]{"don't turn off","dont turn off","do not turn off","never turn off"})
            if(VoiceCommand.first(Arrays.asList(no,"turn off"),65)!=null||VoiceCommand.first(Arrays.asList("turn off",no),65)!=null)throw new AssertionError(no);
        if(VoiceCommand.first(null,65)!=null||VoiceCommand.first(new ArrayList<>(),65)!=null)throw new AssertionError();
        for(String bad:new String[]{"","do not switch the lights on","don't turn off","never off","on and off","-20%","brightness 101%","blue -50","red 120%","don't set it to red","maybe later","192.168.1.1","open url","red and blue","off in 5 minutes","blue or red","hello","45.6 percent"})match(bad,"");
        String saved="MAGIC/10.0.0.1,ELK/AA:BB:CC:11:22:33,MAGIC/10.0.0.1,BAD/10.0.0.6,WLED/8.8.8.8,WLED/notlocal,ELK/10.0.0.8";
        List<VoiceTargets> list=VoiceTargets.read(saved);
        if(list.size()!=2||list.get(0).family!=Family.MAGIC||list.get(1).family!=Family.ELK)throw new AssertionError();
        StringBuilder many=new StringBuilder();
        for(int i=1;i<=10;i++)many.append("WLED/10.0.0.").append(i).append(',');
        if(VoiceTargets.read(many.toString()).size()!=8)throw new AssertionError();
        System.out.println("Voice parsing, 1–100% brightness, colours, effects, invalid and negative commands, voice group limits and address checks passed.");
    }
}
