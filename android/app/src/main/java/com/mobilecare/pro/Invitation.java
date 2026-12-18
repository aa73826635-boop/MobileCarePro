package com.mobilecare.pro;

import java.net.URL;
import java.util.Locale;

final class Invitation {
    final String address;
    final String fingerprint;
    final String code;

    private Invitation(String address, String fingerprint, String code) {
        this.address = address; this.fingerprint = fingerprint; this.code = code;
    }

    static Invitation parse(String input) throws Exception {
        String[] p = input.trim().split("\\|", -1);
        if (p.length != 4 || !p[0].equals("MC1") || !p[2].matches("[a-fA-F0-9]{64}") || !p[3].matches("[a-fA-F0-9]{32}"))
            throw new IllegalArgumentException("دعوة اتصال غير صالحة");
        if (!p[1].matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}:[0-9]{1,5}"))
            throw new IllegalArgumentException("عنوان الكمبيوتر غير صالح");
        URL u = new URL("https://" + p[1]);
        String[] pieces = u.getHost().split("\\.");
        int[] octets = new int[4];
        for (int i=0; i<4;i++) {
            if (pieces[i].length()>1 && pieces[i].startsWith("0")) throw new IllegalArgumentException("عنوان غير صالح");
            octets[i]=Integer.parseInt(pieces[i]);
            if(octets[i]>255) throw new IllegalArgumentException("عنوان غير صالح");
        }
        boolean local = octets[0]==10 || (octets[0]==172 && octets[1]>=16 && octets[1]<=31) ||
                (octets[0]==192 && octets[1]==168) || (octets[0]==169 && octets[1]==254);
        if(!local || u.getPort()<1 || u.getPort()>65535) throw new IllegalArgumentException("استخدم عنوان Wi-Fi محليًا");
        return new Invitation(p[1],p[2].toLowerCase(Locale.ROOT),p[3].toLowerCase(Locale.ROOT));
    }
}
