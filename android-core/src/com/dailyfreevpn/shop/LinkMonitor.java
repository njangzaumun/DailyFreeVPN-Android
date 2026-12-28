package com.dailyfreevpn.shop;

/** One generation per active network. Results from a previous link are never reused. */
final class LinkMonitor {
    enum Transport { WIFI, MOBILE, ETHERNET, OTHER, OFFLINE }
    enum Phase { CHECKING, VERIFIED, WAITING, RETRY, FAILED }
    static final class Sample {
        final Transport network;
        final Phase phase;
        final long ms;
        Sample(Transport network, Phase phase, long ms){
            this.network=network;
            this.phase=phase;
            this.ms=ms;
        }
        String label(){
            switch(network){
                case WIFI:return "Wi-Fi";
                case MOBILE:return "Mobile data";
                case ETHERNET:return "Ethernet";
                case OFFLINE:return "Offline";
                default:return "Network";
            }
        }
    }
    private static final long[] DELAY={1500,3500,8000,16000,30000};
    private long id=-1, generation, due;
    private int failures;
    private boolean verifiedOnce;
    volatile Sample sample=new Sample(Transport.OTHER,Phase.CHECKING,0);

    synchronized boolean available(long newId,Transport type){
        if(id==newId && sample.network==type)return false;
        id=newId;
        generation++;
        failures=0;
        due=0;
        sample=new Sample(type,type==Transport.OFFLINE?Phase.WAITING:Phase.CHECKING,0);
        notifyAll();
        return true;
    }
    synchronized boolean lost(long oldId){
        return id==oldId && available(-1,Transport.OFFLINE);
    }
    synchronized boolean request(){
        if(sample.phase==Phase.CHECKING || sample.phase==Phase.WAITING)return false;
        generation++;
        failures=0;
        due=0;
        sample=new Sample(sample.network,Phase.CHECKING,0);
        notifyAll();
        return true;
    }
    synchronized long ticket(long now){
        if(sample.phase==Phase.RETRY && now>=due)
            sample=new Sample(sample.network,Phase.CHECKING,0);
        return sample.phase==Phase.CHECKING?generation:-1;
    }
    synchronized boolean current(long token){return token==generation;}
    synchronized boolean finish(long token,boolean ok,long elapsed,long now){
        if(token!=generation || sample.phase!=Phase.CHECKING)return false;
        if(ok){
            verifiedOnce=true;
            failures=0;
            sample=new Sample(sample.network,Phase.VERIFIED,Math.max(1,elapsed));
        }else if(verifiedOnce && failures<DELAY.length){
            due=now+DELAY[failures++];
            sample=new Sample(sample.network,Phase.RETRY,0);
        }else{
            sample=new Sample(sample.network,Phase.FAILED,0);
        }
        return true;
    }
    synchronized boolean startupFailed(){return !verifiedOnce && sample.phase==Phase.FAILED;}
    synchronized void awaitRequest() throws InterruptedException {
        if(sample.phase!=Phase.CHECKING)wait(sample.phase==Phase.RETRY?500:4000);
    }
}
