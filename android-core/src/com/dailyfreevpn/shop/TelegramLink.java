package com.dailyfreevpn.shop;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Accept only the exact HTTPS link or the package-targeted browser handoff. */
final class TelegramLink {
    static final String PAGE="https://dailyfreevpn.com/android-key.html";
    static final String PREFIX=PAGE+"#dfv1.";
    static final String HANDOFF="dailyfreevpn://import/";
    static final String EXTRA="dfvkey";

    // Navigation only. Never consume a trial or import a profile from a free link.
    static boolean freePage(String uri) {
        String url=Links.HOME+"free.html";
        return "dailyfreevpn://free/".equals(uri)||url.equals(uri)||(url+"#daily").equals(uri)||
                (url+"#trial").equals(uri)||(url+"#install").equals(uri)||
                (uri!=null && uri.startsWith(url+"#tg/") && uri.length()==url.length()+68 &&
                    uri.substring(url.length()+4).matches("[a-f0-9]{64}"));
    }
    static String read(String uri,String extra) {
        try {
            String encoded;
            if(HANDOFF.equals(uri)) encoded=extra;
            else if(uri!=null&&uri.startsWith(PREFIX)&&extra==null)encoded=uri.substring(PREFIX.length());
            else return null;
            if(encoded==null||encoded.length()<16||encoded.length()>1850||
                    !encoded.matches("[A-Za-z0-9_-]+"))return null;
            byte[] bytes=Base64.getUrlDecoder().decode(encoded);
            if(!Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).equals(encoded))return null;
            String raw=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if(!raw.startsWith("ss://")&&!raw.startsWith("vless://"))return null;
            for(int i=0;i<raw.length();i++)if(Character.isISOControl(raw.charAt(i)))return null;
            Profile.parse(raw);
            return raw;
        }catch(Exception invalid){
            // Parser exceptions may contain an access key. Do not log or display them.
            return null;
        }
    }
    private TelegramLink(){}
}
