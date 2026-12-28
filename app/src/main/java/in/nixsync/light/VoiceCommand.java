package in.nixsync.light;

import java.util.*;
import java.util.regex.*;

/** Parse the entire phrase. Ignore unsupported or ambiguous requests, including negation. */
final class VoiceCommand {
    enum Action { ON, OFF, SET, EFFECT, STOP }
    final Action action;
    final int colour,brightness,scene;
    final String label;
    private VoiceCommand(Action a,int c,int b,int fx,String label){
        action=a;colour=c;brightness=b;scene=fx;this.label=label;
    }

    private static final Map<String,Integer> COLOURS=new LinkedHashMap<>();
    private static final String[] EFFECTS={
        "seven colour fade","red fade","green fade","blue fade","yellow fade","cyan fade","purple fade",
        "white fade","red green","red blue","green blue","rgb fade","candle","custom fade","deep ocean",
        "sunset","northern lights","neon city","lava","forest","pastel sky","moonlight"
    };
    private static final Map<String,Integer> NUMBERS=new HashMap<>();
    private static final Pattern LEVEL=Pattern.compile(
        "(?:^| )([0-9]{1,3}|[a-z]+(?: [a-z]+)?)(?: ?%)?$");
    static {
        String[] names={"red","orange","yellow","green","blue","pink","warm white","white",
            "purple","violet","cyan","aqua","turquoise","teal","magenta","lime","mint","amber",
            "warm","cool white","gold","sky blue","deep blue","hot pink","lavender"};
        int[] values={0xff0000,0xff8300,0xffff00,0x00ff00,0x005aff,0xff009d,0xffd39d,0xffffff,
            0x9700ff,0x8000ff,0x00ffff,0x00ffff,0x00ffbd,0x00bda2,0xff00ff,0xa1ff42,0x00ffba,0xff7700,
            0xffd39d,0xd5e9ff,0xffb000,0x45c6ff,0x0000ff,0xff007f,0xba89ff};
        for(int i=0;i<names.length;i++)COLOURS.put(names[i],values[i]);
        String[] small="zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ");
        String[] tens="twenty thirty forty fifty sixty seventy eighty ninety".split(" ");
        for(int i=0;i<20;i++)NUMBERS.put(small[i],i);
        for(int i=0;i<tens.length;i++)for(int j=0;j<10;j++)
            NUMBERS.put(tens[i]+(j==0?"":" "+small[j]),(i+2)*10+j);
        NUMBERS.put("one hundred",100);NUMBERS.put("a hundred",100);NUMBERS.put("hundred",100);
    }
    private static String subject(String s){
        return s.replaceFirst("^(?:(?:the|my|these|all|all the) )?(?:(?:room|bedroom|led|strip|smart) )?(?:lights?|leds?|strips?|bulbs?|lamps?)(?: |$)","").trim();
    }
    private static int effect(String s){
        if(s.equals("candlelight")||s.equals("candle light"))return 12;
        if(s.equals("rainbow")||s.equals("rainbow fade")||s.equals("7 colour fade"))return 0;
        for(int i=0;i<EFFECTS.length;i++)if(s.equals(EFFECTS[i]))return i;
        return -1;
    }
    private static VoiceCommand power(boolean on){
        return new VoiceCommand(on?Action.ON:Action.OFF,-1,-1,-1,on?"Lights on":"Lights off");
    }
    private static final Pattern NEGATIVE=Pattern.compile("\\b(?:not|never|no|cancel|(?:do|wo|ca)n['’]?t)\\b",Pattern.CASE_INSENSITIVE);
    /** The recogniser ranks its guesses. Take the best command, unless any guess says not to. */
    static VoiceCommand first(List<String> guesses,int current){
        if(guesses==null)return null;
        for(String guess:guesses)if(guess!=null&&NEGATIVE.matcher(guess).find())return null;
        for(String guess:guesses){
            VoiceCommand cmd=parse(guess,current);
            if(cmd!=null)return cmd;
        }
        return null;
    }
    static VoiceCommand parse(String raw,int current){
        if(raw==null||raw.length()>128)return null;
        String s=raw.toLowerCase(Locale.ROOT).trim().replaceAll("[.?!]+$","")
            .replaceAll("(?<=[a-z])-(?=[a-z])"," ").replaceAll("[,\\s]+"," ").trim()
            .replaceFirst("^please ","").replaceFirst(" please$","").replace("color","colour");
        if(s.matches("stop( the)? (sync|music sync|screen sync|effect|effects|synchronization)"))
            return new VoiceCommand(Action.STOP,-1,-1,-1,"Sync stopped");
        s=s.replaceFirst("^(?:switch|turn|power) ","");
        if(s.startsWith("on ")||s.startsWith("off ")){
            int i=s.indexOf(' ');
            if(subject(s.substring(i+1)).isEmpty())return power(i==2);
        }
        if(s.startsWith("dim ")){
            String target=subject(s.substring(4));
            if(target.isEmpty())s="dim";
            else if(target.startsWith("to "))s=target;
        }
        s=subject(s.replaceFirst("^(?:make|set|change|show|run|play|start) ",""));
        if(s.equals("resume"))return power(true);
        if(s.equals("off")||s.equals("on"))return power(s.equals("on"));
        if(s.equals("dim")||s.equals("dimmer")||s.equals("brightness down")||
           s.equals("brighter")||s.equals("brightness up")){
            int level=Math.min(100,Math.max(1,current+((s.equals("brighter")||s.endsWith(" up"))?15:-15)));
            return new VoiceCommand(Action.SET,-1,level,-1,"Brightness "+level+"%");
        }
        if(s.equals("full brightness")||s.equals("maximum brightness"))s="100%";
        if(s.equals("half brightness"))s="50%";
        s=s.replaceFirst("^(?:the )?(?:colour |effect |scene |mode )?(?:to )?(?:the )?","")
            .replaceFirst(" (?:effect|scene|mode)$","");
        int fx=effect(s);
        if(fx>=0)return new VoiceCommand(Action.EFFECT,-1,-1,fx,EFFECTS[fx]);
        s=s.replaceFirst("^(?:dim |brightness |the brightness |at )?(?:to )?","")
            .replaceFirst(" brightness$","").replaceFirst(" (?:percent|per cent)$","%");
        int level=-1;
        // Match the longest spoken percentage at the end of the phrase.
        int start=0;
        while(start<s.length()){
            Matcher matcher=LEVEL.matcher(s);
            if(!matcher.find(start))break;
            String n=matcher.group(1);
            Integer number=NUMBERS.get(n);
            if(n.matches("[0-9]{1,3}"))number=Integer.parseInt(n);
            if(number!=null){
                if(number>100)return null;
                level=number;
                s=s.substring(0,matcher.start(1)).trim()
                    .replaceFirst(" (?:at|to|with|on|and|and brightness|with brightness)$","");
                break;
            }
            start=matcher.start(1)+1;
        }
        if(s.isEmpty()&&level<0)return null;
        Integer c=COLOURS.get(s);
        if(c==null&&!s.isEmpty())return null;
        if(level==0)return power(false);
        String label=s.isEmpty()?"Brightness":s.substring(0,1).toUpperCase(Locale.ROOT)+s.substring(1);
        if(level>0)label+=" "+level+"%";
        return new VoiceCommand(Action.SET,c==null?-1:c,level,-1,label);
    }
}
