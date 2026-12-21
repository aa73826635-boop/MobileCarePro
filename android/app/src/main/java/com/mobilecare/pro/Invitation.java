package com.mobilecare.pro;

import java.net.URL;
import java.util.Locale;

/** Internal connection data. The only invitation entered by the user is the
 * seven-digit code; the address and certificate are discovered separately. */
final class Invitation {
    final String address;
    final String fingerprint;
    final String code;

    private Invitation(String address, String fingerprint, String code) {
        this.address = address; this.fingerprint = fingerprint; this.code = code;
    }
    String serialize(){return "MC2|"+address+"|"+fingerprint+"|"+code;}
    String verification(){String x=fingerprint.substring(0,16).toUpperCase(Locale.ROOT);return x.substring(0,4)+"-"+x.substring(4,8)+"-"+x.substring(8,12)+"-"+x.substring(12,16);}
    static String normalizeCode(String raw) throws Exception {
        String value=raw.trim();StringBuilder normalized=new StringBuilder();
        if(value.length()!=7)throw new IllegalArgumentException("أدخل 7 أرقام");
        for(int i=0;i<value.length();i++){int n=Character.digit(value.charAt(i),10);if(n<0)throw new IllegalArgumentException("أدخل 7 أرقام");normalized.append(n);}
        return normalized.toString();
    }
    static boolean localAddress(String host) {
        if(!host.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))return false;
        String[] pieces=host.split("\\.");int[] octets=new int[4];
        for(int i=0;i<4;i++){
            if(pieces[i].length()>1 && pieces[i].startsWith("0"))return false;
            octets[i]=Integer.parseInt(pieces[i]);if(octets[i]>255)return false;
        }
        return octets[0]==10 || (octets[0]==172 && octets[1]>=16 && octets[1]<=31) ||
                (octets[0]==192 && octets[1]==168) || (octets[0]==169 && octets[1]==254);
    }
    static Invitation parse(String input) throws Exception {
        String[] p=input.trim().split("\\|",-1);
        if(p.length!=4||!p[0].equals("MC2")||!p[2].matches("[a-fA-F0-9]{64}")||!p[3].matches("[0-9]{7}"))throw new IllegalArgumentException("دعوة اتصال غير صالحة");
        if(!p[1].matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}:[0-9]{1,5}"))throw new IllegalArgumentException("عنوان الكمبيوتر غير صالح");
        URL u=new URL("https://"+p[1]);
        if(!localAddress(u.getHost())||u.getPort()<1||u.getPort()>65535)throw new IllegalArgumentException("استخدم عنوان Wi-Fi محليًا");
        return new Invitation(p[1],p[2].toLowerCase(Locale.ROOT),p[3]);
    }
}
