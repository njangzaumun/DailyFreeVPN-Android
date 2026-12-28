package com.dailyfreevpn.shop;
import static com.dailyfreevpn.shop.TelegramLink.*;
import java.util.Base64;
import java.nio.charset.StandardCharsets;
public final class TelegramLinkTest {
    static int count;
    private static void check(boolean ok){count++;if(!ok)throw new AssertionError("Link test "+count);}
    private static String encode(String raw){return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));}
    public static void main(String[] args) {
        String ss="ss://"+encode("chacha20-ietf-poly1305:test-only")+"@example.org:8888/?outline=1#မြန်မာ";
        String v="vless://12345678-abcd-4000-bbbb-123456789abc@example.org:8443?security=reality&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&type=tcp&sni=example.org&flow=xtls-rprx-vision&sid=aabb#Demo";
        for(String key:new String[]{ss,v}){
            String b=encode(key);
            check(key.equals(read(PREFIX+b,null)));
            check(key.equals(read(HANDOFF,b)));
            for(String bad:new String[]{"http://dailyfreevpn.com/android-key.html#dfv1.","https://dailyfreevpn.com.invalid/android-key.html#dfv1.",
                "https://not.example@dailyfreevpn.com/android-key.html#dfv1.",PAGE+"?key=",PAGE+"#other.",PAGE+"%23dfv1.",
                "https://dailyfreevpn.com/other#dfv1.",HANDOFF})check(read(bad+b,null)==null);
            check(read(PREFIX+b,b)==null);
            check(read(PREFIX+b+"=",null)==null);
            check(read(HANDOFF+"?key=invalid",b)==null);
            check(read(PREFIX+encode(key+"\n"),null)==null);
        }
        for(String invalid:new String[]{"",null,"!test","A","aaaaaaaaaa","a+b#",encode("file:///tmp/local"),encode("ss://none:pass@bad.example:1"),
            encode("vless://invalid"),new String(new char[2000]).replace('\0','A')}){
            check(read(PREFIX+invalid,null)==null);
            check(read(HANDOFF,invalid)==null);
        }
        check(read(null,null)==null);
        String free="https://dailyfreevpn.com/free.html";
        String ticket=new String(new char[64]).replace((char)0,'a');
        for(String link:new String[]{free,free+"#daily",free+"#trial",free+"#tg/"+ticket,"dailyfreevpn://free/",free+"#install"}){
            check(freePage(link));check(read(link,null)==null);
        }
        for(String bad:new String[]{null,free+"?claim=1",free+"#tg/invalid",free+"#trial&claim",HANDOFF,
                "https://dailyfreevpn.com.evil.example/free.html","http://dailyfreevpn.com/free.html",
                free+"#tg/"+ticket+"a","dailyfreevpn://free/?claim=trial"})check(!freePage(bad));
        System.out.println(count+" Telegram link checks passed");
    }
}
