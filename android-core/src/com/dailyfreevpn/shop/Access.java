package com.dailyfreevpn.shop;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONObject;

// Profile decoding excerpt. Only the stored record fields, constructor and reader are included.
final class Access {
    final String source,raw;
    final Profile profile;
    final long expires,limit,left;
    private final String end,planTitle;
    Access(String source, JSONObject data) throws Exception {
        this.source=source;
        planTitle=data.optString("planTitle","");
        raw=data.getString("access");
        profile=Profile.parse(raw);
        expires=data.optLong("expiresAt",0);
        limit=data.optLong("limitBytes",-1);
        left=data.optLong("remainingBytes",-1);
        SimpleDateFormat f=new SimpleDateFormat("dd/MM/yyyy  HH:mm",Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("GMT+06:30"));
        end=expires>0?f.format(new Date(expires))+" MMT":"";
    }
    static Access read(String saved) throws Exception {
        if(saved==null || !saved.startsWith("{"))return null;
        JSONObject data=new JSONObject(saved);
        return new Access(data.getString("source"),data);
    }
}
