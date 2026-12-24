package in.nixsync.light;

import java.util.*;

/** Only locally approved controller addresses can be reused. Never take a host from speech or an intent. */
final class VoiceTargets {
    final Family family;
    final String address;
    VoiceTargets(Family family,String address){this.family=family;this.address=address;}
    static List<VoiceTargets> read(String saved){
        List<VoiceTargets> results=new ArrayList<>();
        if(saved==null||saved.length()>320)return results;
        Set<String> seen=new HashSet<>();
        for(String item:saved.split(",")){
            String[] parts=item.split("/",-1);
            if(parts.length!=2||results.size()>=8)continue;
            Family kind;
            try{kind=Family.valueOf(parts[0]);}catch(IllegalArgumentException bad){continue;}
            String addr=parts[1];
            if(kind.ble?!addr.matches("(?:[A-F0-9]{2}:){5}[A-F0-9]{2}"):
                !Wire.local(addr)||addr.endsWith(".0")||addr.endsWith(".255"))continue;
            if(seen.add(addr))results.add(new VoiceTargets(kind,addr));
        }
        return results;
    }
}
