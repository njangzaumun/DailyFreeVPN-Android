package com.dailyfreevpn.shop;
import static com.dailyfreevpn.shop.LinkMonitor.Transport.*;
import static com.dailyfreevpn.shop.LinkMonitor.Phase.*;

public final class LinkMonitorTest {
    static int n;
    static void expect(boolean ok){if(!ok)throw new AssertionError("check "+n); n++;}
    public static void main(String[] args){
        LinkMonitor m=new LinkMonitor();
        m.available(11,WIFI);
        long wifi=m.ticket(0);
        expect(!m.available(11,WIFI));
        expect(m.finish(wifi,true,820,0));
        expect(m.sample.phase==VERIFIED && m.sample.ms==820);
        expect(m.ticket(Long.MAX_VALUE)==-1);
        expect(m.request() && !m.request());
        long pending=m.ticket(100);
        expect(m.available(12,MOBILE));
        expect(!m.lost(11));
        expect(!m.finish(pending,true,2,104));
        expect(m.sample.phase==CHECKING && m.sample.ms==0);
        long mobile=m.ticket(104);
        expect(m.finish(mobile,false,0,106));
        expect(m.sample.phase==RETRY && m.ticket(109)==-1);
        expect(m.finish(m.ticket(1800),true,15,1900));
        expect(m.sample.network==MOBILE && m.sample.ms==15);
        expect(m.lost(12));
        expect(!m.request() && m.sample.phase==WAITING && m.ticket(20000)==-1);
        expect(!m.finish(mobile,true,8,20100));
        expect(m.available(13,MOBILE));
        for(int i=0;i<6;i++){
            long now=40000L*(i+1);
            expect(m.finish(m.ticket(now),false,20,now));
            expect(!m.startupFailed());
        }
        expect(m.sample.phase==FAILED && m.ticket(999999)==-1);
        expect(m.request());
        expect(m.finish(m.ticket(999999),true,8,999999));
        expect(m.sample.phase==VERIFIED);
        expect(m.available(14,WIFI));
        expect(m.available(15,WIFI));
        expect(m.sample.phase==CHECKING);
        LinkMonitor first=new LinkMonitor();
        expect(first.finish(first.ticket(0),false,40,42) && first.startupFailed());
        System.out.println(n+" network transition checks passed");
    }
}
