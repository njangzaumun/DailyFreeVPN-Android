package com.dailyfreevpn.shop;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.HashMap;
import java.util.Locale;

/** Generate a fixed routing policy. Imported keys cannot supply arbitrary core options. */
final class Profile {
    final String address, kind;
    private final String outbound;

    private Profile(String host, String type, String config) {
        address = host;
        kind = type;
        outbound = config;
    }
    private static void require(boolean pass) {
        if (!pass) throw new IllegalArgumentException("Unsupported access key");
    }
    private static String decode(String v) throws Exception {
        return URLDecoder.decode(v.replace("+","%2B"),"UTF-8");
    }
    private static String b64(String s) {
        return new String(Base64.getDecoder().decode(s.replace('-','+').replace('_','/')),StandardCharsets.UTF_8);
    }
    private static String quote(String s) {
        require(s != null && !s.isEmpty() && s.length() <= 2048);
        for (int i=0;i<s.length();i++) require(!Character.isISOControl(s.charAt(i)) && s.charAt(i) != 0xfffd);
        return "\"" + s.replace("\\","\\\\").replace("\"","\\\"") + "\"";
    }
    private static String host(URI u) {
        String h=u.getHost();
        require(h!=null && !h.isEmpty() && !h.contains("%") && u.getPort()>0 && u.getPort()<=65535);
        return h.startsWith("[") ? h.substring(1,h.length()-1) : h;
    }
    static Profile parse(String raw) {
        try {
            require(raw!=null && raw.length()<=8192);
            String s=raw.trim().split("#",2)[0];
            require(!s.contains("\\") && !s.contains("\n") && !s.contains("\r"));
            String[] parts=s.split("\\?",2);
            Map<String,String> params=new HashMap<>();
            if (parts.length==2) for(String kv:parts[1].split("&")){
                int at=kv.indexOf('=');
                if(at>0){
                    String key=decode(kv.substring(0,at));
                    require(params.put(key,decode(kv.substring(at+1)))==null);
                }
            }
            if(parts[0].startsWith("ss://")){
                require(!params.containsKey("plugin") && !params.containsKey("prefix"));
                String body=parts[0].substring(5);
                boolean legacy=!body.contains("@");
                if(legacy) body=b64(decode(body));
                int sep=body.lastIndexOf('@');
                require(sep>0);
                URI server=new URI("ss://"+body.substring(sep+1));
                require(server.getUserInfo()==null && (server.getPath().isEmpty() || "/".equals(server.getPath())));
                String h=host(server);
                String auth=legacy?body.substring(0,sep):decode(body.substring(0,sep));
                if(!auth.contains(":")) auth=b64(auth);
                int colon=auth.indexOf(':');
                require(colon>0);
                String method=auth.substring(0,colon).toLowerCase(Locale.ROOT);
                require(method.matches("aes-(128|256)-gcm|chacha20-ietf-poly1305|chacha20-poly1305"));
                String secret=auth.substring(colon+1);
                return new Profile(h,"Outline", "{\"protocol\":\"shadowsocks\",\"settings\":{\"address\":"+quote(h)+
                    ",\"port\":"+server.getPort()+",\"method\":"+quote(method)+",\"password\":"+quote(secret)+"}}");
            }
            require(parts[0].startsWith("vless://"));
            URI u=new URI(parts[0]);
            String h=host(u),id=u.getUserInfo();
            require(id!=null && id.matches("(?i)[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}"));
            require(u.getPath().isEmpty() || "/".equals(u.getPath()));
            String sec=params.get("security"),flow=params.getOrDefault("flow","");
            boolean reality="reality".equals(sec);
            require(reality || "tls".equals(sec));
            require(params.getOrDefault("type","tcp").matches("tcp|raw"));
            require("none".equals(params.getOrDefault("encryption","none")));
            require(flow.isEmpty() || "xtls-rprx-vision".equals(flow));
            String sni=params.getOrDefault("sni",h);
            require(sni.length()<=253 && sni.matches("[a-zA-Z0-9.-]+"));
            String fingerprint=params.getOrDefault("fp","chrome");
            require(fingerprint.matches("chrome|firefox|safari|edge|ios|android|random|randomized"));
            String tls="\"serverName\":"+quote(sni)+",\"fingerprint\":"+quote(fingerprint);
            if(reality){
                String publicKey=params.getOrDefault("pbk",""),sid=params.getOrDefault("sid","");
                require(publicKey.matches("[A-Za-z0-9_-]{43}") && sid.matches("([a-fA-F0-9]{2}){0,8}"));
                tls+=",\"password\":"+quote(publicKey)+",\"shortId\":\""+sid+"\"";
                if(!params.getOrDefault("spx","").isEmpty()) tls+=",\"spiderX\":"+quote(params.get("spx"));
            }
            return new Profile(h,reality?"VLESS · REALITY":"VLESS · TLS",
                    "{\"protocol\":\"vless\",\"settings\":{\"address\":"+quote(h)+",\"port\":"+u.getPort()+
                    ",\"id\":"+quote(id)+",\"encryption\":\"none\",\"flow\":\""+flow+"\"},"+
                    "\"streamSettings\":{\"network\":\"tcp\",\"security\":"+quote(sec)+",\""+sec+"Settings\":{"+tls+"}}}");
        } catch(Exception rejected) {
            // URI parser failures can include the original secret. Never propagate those details.
            throw new IllegalArgumentException("Unsupported access key");
        }
    }

    String config(int port) {
        require(port>=1024&&port<=65535);
        return "{\"log\":{\"loglevel\":\"none\"},\"inbounds\":["+
                "{\"tag\":\"vpn\",\"protocol\":\"tun\",\"settings\":{\"name\":\"tun0\",\"mtu\":1400}},"+
                "{\"tag\":\"verify\",\"protocol\":\"dokodemo-door\",\"listen\":\"127.0.0.1\",\"port\":"+port+
                ",\"settings\":{\"address\":\"dailyfreevpn.com\",\"port\":443,\"network\":\"tcp\"}}],"+
                "\"outbounds\":["+outbound+"]}";
    }
}
