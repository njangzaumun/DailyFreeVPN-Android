package com.dailyfreevpn.shop;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class ProfileTest {
    private static void check(boolean ok) { if(!ok) throw new AssertionError(); }
    private static String b64(String s){return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));}
    public static void main(String[] args){
        String ss="ss://"+b64("chacha20-ietf-poly1305:test-pwd")+"@test.example:2345/?outline=1#Office";
        String old="ss://"+b64("aes-256-gcm:pass:word@192.0.2.1:3333")+"#Label";
        String v="vless://00000000-1111-4222-8333-444444444444@test.example:8443?security=reality&flow=xtls-rprx-vision&fp=chrome&pbk=1234567890123456789012345678901234567890123&sni=site.example&sid=0012&type=tcp&spx=%2F#%20";
        check(Profile.parse(ss).address.equals("test.example"));
        check(Profile.parse(old).config(14100).contains("pass:word"));
        check(Profile.parse(v).config(14100).contains("xtls-rprx-vision"));
        check(Profile.parse(ss.replace("test.example","[2001:db8::1]")).address.equals("2001:db8::1"));
        for(String invalid:new String[]{"",null,"ss://none:xyz@host:123","ss://abcd@host:7","https://test.example/",ss.replace("2345","99999"),
                v.replace("reality","none"),v.replace("0012","zzz"),v.replace("tcp","ws"),ss.replace("outline","plugin"),
                v.replace("pbk","x"),v.replace("tcp","tls"),ss.replace("2345","0"),v.replace("8443","")}) {
            try{Profile.parse(invalid);throw new AssertionError("Expected rejection");} catch(IllegalArgumentException ok){}
        }
        if(args.length==1){System.out.println(Profile.parse(args[0].equals("vless")?v:ss).config(17453));}
        else System.out.println("Profile checks passed");
    }
}
