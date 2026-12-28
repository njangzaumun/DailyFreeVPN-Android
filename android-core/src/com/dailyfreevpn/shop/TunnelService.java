package com.dailyfreevpn.shop;

import static com.dailyfreevpn.shop.Language.tr;

import android.app.*;
import android.content.Intent;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.net.VpnService;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;

import java.io.*;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

public final class TunnelService extends VpnService {
    enum State { IDLE, STARTING, CONNECTED, STOPPING, ERROR }
    static volatile State state=State.IDLE;
    static volatile long since;
    static final String START="com.dailyfreevpn.shop.CONNECT", STOP="com.dailyfreevpn.shop.DISCONNECT";
    private static final String CHANNEL="dfv.vpn";
    private static final int ID=410;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private volatile boolean cancelled;
    private volatile java.lang.Process core;
    private volatile Socket check;
    private Thread worker;
    private NotificationManager manager;
    private ConnectivityManager connectivity;
    private ConnectivityManager.NetworkCallback callback;
    private static volatile LinkMonitor active;
    private static volatile LinkMonitor.Sample last;

    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener languageListener=(p,k)->{
        if(Language.PREF.equals(k)&&manager!=null&&!cancelled&&
                (state==State.CONNECTED||state==State.STARTING)){
            try{manager.notify(ID,notification(state==State.CONNECTED));}catch(RuntimeException ignored){}
        }
    };
    @Override public void onCreate(){
        super.onCreate();
        getSharedPreferences("preferences",0).registerOnSharedPreferenceChangeListener(languageListener);
    }
    private Notification notification(boolean ready) {
        int flags=PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),flags);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,TunnelService.class).setAction(STOP),flags);
        LinkMonitor.Sample sample=result();
        String summary=ready?tr(R.string.notification_connected):tr(R.string.notification_connecting);
        if(!ready && sample!=null){
            switch(sample.phase){
                case WAITING:summary=tr(R.string.notification_waiting);break;
                case RETRY:summary=tr(R.string.checking_connection);break;
                case FAILED:summary=tr(R.string.notification_check);break;
                default:break;
            }
        }
        Notification.Builder b=new Notification.Builder(this,CHANNEL)
                .setSmallIcon(R.drawable.ic_vpn).setContentTitle("Daily Free VPN")
                .setContentText(summary)
                .setColor(0xff3ce7ff).setOngoing(true).setOnlyAlertOnce(true)
                .setContentIntent(open).setCategory(Notification.CATEGORY_SERVICE)
                .addAction(new Notification.Action.Builder(null,tr(R.string.disconnect),stop).build());
        if(ready) b.setUsesChronometer(true).setWhen(System.currentTimeMillis()-(SystemClock.elapsedRealtime()-since));
        return b.build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        if(intent==null || !START.equals(intent.getAction())) {
            stopTunnel();
            return START_NOT_STICKY;
        }
        if(worker!=null) return START_NOT_STICKY;
        try {
            if(prepare(this)!=null) throw new SecurityException();
            manager=getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,"VPN",NotificationManager.IMPORTANCE_LOW));
            last=null;
            since=0;
            startForeground(ID,notification(false));
            cancelled=false;
            state=State.STARTING;
            LinkMonitor link=new LinkMonitor();
            active=link;
            watch(link);
            worker=new Thread(()->runTunnel(link),"DailyFreeVPN");
            worker.start();
        } catch(RuntimeException denied) {
            unwatch();
            active=null;
            state=State.ERROR;
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void runTunnel(LinkMonitor link) {
        java.lang.Process proc=null;
        ParcelFileDescriptor tun=null;
        try {
            Profile profile=Vault.load(this);
            if(profile==null || cancelled) return;
            int port;
            try(ServerSocket r=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))) {
                port=r.getLocalPort();
            }
            // The core has the app UID. Excluding that UID prevents outbound routing loops.
            tun=new Builder().setSession("Daily Free VPN").setMtu(1400)
                    .addAddress("172.19.0.2",30).addAddress("fd35:7b0a:1f62::2",120)
                    .addRoute("0.0.0.0",0).addRoute("::",0)
                    .addDnsServer("1.1.1.1").addDnsServer("1.0.0.1")
                    .addDisallowedApplication(getPackageName()).setBlocking(false).establish();
            if(tun==null || cancelled) return;
            String endpoint="dfv-"+UUID.randomUUID();
            String dir=getApplicationInfo().nativeLibraryDir;
            proc=new ProcessBuilder(dir+"/libdfvlaunch.so",endpoint,dir+"/libdfvcore.so")
                    .redirectErrorStream(true).redirectOutput(new File("/dev/null")).start();
            core=proc;
            transfer(tun,endpoint,proc);
            try(OutputStream out=proc.getOutputStream()){
                out.write(profile.config(port).getBytes(StandardCharsets.UTF_8));
            }
            supervise(port,proc,link);
        } catch(Exception failed) {
            // Never log configuration, URLs, process output or exception messages.
        } finally {
            core=null;
            if(proc!=null) {
                proc.destroyForcibly();
                try {proc.waitFor(2,TimeUnit.SECONDS);} catch(InterruptedException ignored) {}
            }
            close(tun);
            ui.post(()->{
                unwatch();
                worker=null;
                if(active!=link)return;
                last=!cancelled && link.sample.phase==LinkMonitor.Phase.FAILED?link.sample:null;
                active=null;
                state=cancelled?State.IDLE:State.ERROR;
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            });
        }
    }
    private static LinkMonitor.Transport transport(NetworkCapabilities caps){
        if(caps==null)return LinkMonitor.Transport.OTHER;
        if(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))return LinkMonitor.Transport.WIFI;
        if(caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))return LinkMonitor.Transport.MOBILE;
        if(caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))return LinkMonitor.Transport.ETHERNET;
        return LinkMonitor.Transport.OTHER;
    }

    // A default callback can report the VPN itself even for an excluded UID.
    // Watch the Internet-capable physical networks too. Never request a second
    // mobile connection or force the system to prefer a metered route.
    private final java.util.Map<Network,NetworkCapabilities> upstreams=new java.util.LinkedHashMap<>();
    private ConnectivityManager.NetworkCallback routeCallback;
    private Runnable settle;
    private void watch(LinkMonitor link){
        connectivity=getSystemService(ConnectivityManager.class);
        if(connectivity==null)return;
        settle=()->{
            if(active!=link || cancelled || callback==null)return;
            Network chosen=null;
            LinkMonitor.Transport hint=LinkMonitor.Transport.OTHER;
            try{
                Network n=connectivity.getActiveNetwork();
                if(upstreams.containsKey(n))chosen=n;
                else if(n!=null)hint=transport(connectivity.getNetworkCapabilities(n));
            }catch(RuntimeException ignored){}
            if(chosen==null && upstreams.size()==1)chosen=upstreams.keySet().iterator().next();
            if(chosen==null && !upstreams.isEmpty()){
                int score=-1;
                for(java.util.Map.Entry<Network,NetworkCapabilities> e:upstreams.entrySet()){
                    NetworkCapabilities caps=e.getValue();
                    int value=(hint!=LinkMonitor.Transport.OTHER && transport(caps)==hint?4:0)
                            +(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)?2:0)
                            +(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?1:0);
                    if(value>score){score=value;chosen=e.getKey();}
                }
            }
            boolean updated=chosen==null?link.available(-1,LinkMonitor.Transport.OFFLINE):
                    link.available(chosen.getNetworkHandle(),transport(upstreams.get(chosen)));
            if(updated)changed(link);
        };
        ConnectivityManager.NetworkCallback physical=new ConnectivityManager.NetworkCallback(){
            @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities caps){
                if(callback!=this || active!=link || cancelled)return;
                upstreams.put(n,caps);
                scheduleRefresh();
            }
            @Override public void onLost(Network n){
                if(callback!=this || active!=link || cancelled)return;
                upstreams.remove(n);
                if(link.lost(n.getNetworkHandle()))changed(link);
                scheduleRefresh();
            }
        };
        try{
            Network initial=connectivity.getActiveNetwork();
            if(initial==null)link.available(-1,LinkMonitor.Transport.OFFLINE);
            else link.available(initial.getNetworkHandle(),transport(connectivity.getNetworkCapabilities(initial)));
            android.net.NetworkRequest request=new android.net.NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build();
            connectivity.registerNetworkCallback(request,physical,ui);
            callback=physical;
        }catch(RuntimeException unsupported){
            link.available(-1,LinkMonitor.Transport.OTHER);
            return;
        }
        ConnectivityManager.NetworkCallback route=new ConnectivityManager.NetworkCallback(){
            @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities caps){
                if(routeCallback==this && !upstreams.isEmpty())scheduleRefresh();
            }
        };
        try{connectivity.registerDefaultNetworkCallback(route,ui);routeCallback=route;}
        catch(RuntimeException ignored){}
    }
    private void scheduleRefresh(){
        ui.removeCallbacks(settle);
        ui.postDelayed(settle,350);
    }
    private void unwatch(){
        if(settle!=null)ui.removeCallbacks(settle);
        if(callback!=null)try{connectivity.unregisterNetworkCallback(callback);}catch(RuntimeException ignored){}
        if(routeCallback!=null)try{connectivity.unregisterNetworkCallback(routeCallback);}catch(RuntimeException ignored){}
        callback=null;
        routeCallback=null;
        settle=null;
        upstreams.clear();
    }
    private void changed(LinkMonitor link){
        close(check);
        display(link);
    }
    private void display(LinkMonitor link){
        if(cancelled || active!=link || state==State.STOPPING)return;
        boolean ready=link.sample.phase==LinkMonitor.Phase.VERIFIED;
        if(ready && since==0)since=SystemClock.elapsedRealtime();
        state=ready?State.CONNECTED:State.STARTING;
        try{manager.notify(ID,notification(ready));}catch(RuntimeException ignored){}
    }
    static LinkMonitor.Sample result(){
        LinkMonitor link=active;
        return link==null?last:link.sample;
    }
    static boolean recheck(){
        LinkMonitor link=active;
        return link!=null && (state==State.CONNECTED || state==State.STARTING) && link.request();
    }
    // Preserve the TUN interface and both default routes during a handoff.
    // New outbound sockets follow Android's new default network. No direct fallback.
    private void supervise(int port,java.lang.Process proc,LinkMonitor link)throws InterruptedException {
        while(!cancelled && proc.isAlive()){
            long start=SystemClock.elapsedRealtime();
            long ticket=link.ticket(start);
            if(ticket<0){
                link.awaitRequest();
                continue;
            }
            ui.post(()->display(link));
            boolean ok=false;
            try{verify(port,proc,link,ticket);ok=true;}
            catch(IOException failed){ /* Do not log credentials or socket details. */ }
            long now=SystemClock.elapsedRealtime();
            if(cancelled || !proc.isAlive())return;
            if(!link.finish(ticket,ok,now-start,now))continue;
            if(link.startupFailed())return;
            ui.post(()->display(link));
        }
    }
    private void transfer(ParcelFileDescriptor tun,String name,java.lang.Process p) throws Exception {
        LocalSocketAddress address=new LocalSocketAddress(name,LocalSocketAddress.Namespace.ABSTRACT);
        for(int i=0;i<90 && p.isAlive() && !cancelled;i++) {
            try(LocalSocket s=new LocalSocket()) {
                try {s.connect(address);} catch(IOException wait) {Thread.sleep(45);continue;}
                if(s.getPeerCredentials().getUid()!=android.os.Process.myUid()) throw new SecurityException();
                s.setFileDescriptorsForSend(new FileDescriptor[]{tun.getFileDescriptor()});
                s.getOutputStream().write('T');
                s.getOutputStream().flush();
                return;
            }
        }
        throw new IOException();
    }
    // The local listener only forwards to this fixed TLS destination, through the same outbound.
    private void verify(int port,java.lang.Process p,LinkMonitor link,long ticket) throws IOException,InterruptedException {
        int attempts=0;
        for(int i=0;i<90 && attempts<3 && p.isAlive() && !cancelled && link.current(ticket);i++) {
            try(Socket socket=new Socket()) {
                check=socket;
                if(cancelled || !link.current(ticket))throw new IOException();
                socket.connect(new InetSocketAddress("127.0.0.1",port),500);
                attempts++;
                try(SSLSocket tls=(SSLSocket)((SSLSocketFactory)SSLSocketFactory.getDefault())
                        .createSocket(socket,Links.SITE,443,true)) {
                    tls.setSoTimeout(5500);
                    SSLParameters params=tls.getSSLParameters();
                    params.setEndpointIdentificationAlgorithm("HTTPS");
                    tls.setSSLParameters(params);
                    tls.startHandshake();
                    // Only a fixed first-party path. No key, device data, cookies or redirects.
                    tls.getOutputStream().write(("HEAD /android-key.html HTTP/1.1\r\nHost: "+Links.SITE+
                            "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    byte[] prefix=new byte[13];
                    new DataInputStream(tls.getInputStream()).readFully(prefix);
                    String line=new String(prefix,StandardCharsets.US_ASCII);
                    if(!line.equals("HTTP/1.1 200 ") && !line.equals("HTTP/1.0 200 "))throw new IOException();
                    return;
                }
            } catch(IOException wait) {Thread.sleep(attempts==0?70:350);}
            finally {check=null;}
        }
        throw new IOException();
    }
    private static void close(Closeable item) {
        if(item!=null) try {item.close();} catch(IOException ignored) {}
    }
    private void stopTunnel() {
        if(worker==null) {stopSelf();return;}
        state=State.STOPPING;
        cancelWorker();
    }
    private void cancelWorker(){
        cancelled=true;
        close(check);
        java.lang.Process p=core;
        if(p!=null) p.destroyForcibly();
        if(worker!=null) worker.interrupt();
    }
    @Override public void onRevoke() {ui.post(this::stopTunnel);}
    @Override public void onDestroy() {
        getSharedPreferences("preferences",0).unregisterOnSharedPreferenceChangeListener(languageListener);
        unwatch();
        if(worker!=null) cancelWorker();
        super.onDestroy();
    }
}
