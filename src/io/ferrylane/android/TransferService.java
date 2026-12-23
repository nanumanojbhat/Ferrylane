package io.ferrylane.android;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.SoftApConfiguration;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.text.format.Formatter;
import io.ferrylane.core.Hub;
import io.ferrylane.core.Server;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class TransferService extends Service {
    static final String WIFI = "wifi", HOTSPOT = "hotspot", STOP = "stop", GRANT = "grant";
    private static final int PORT = 47110;

    static final Hub HUB = new Hub();
    static volatile String url;
    static volatile String wifiQr;
    static volatile String status = "";
    static volatile String band = "";
    static volatile String mode;
    static volatile long startedAt;
    static volatile boolean connected, showLink, advanced;
    private int seenDelivered, seenArrivals;

    private final Handler main = new Handler(Looper.getMainLooper());
    private Server server;
    private WifiManager.LocalOnlyHotspotReservation hotspot;
    private PowerManager.WakeLock wake;
    private WifiManager.WifiLock wifiLock;
    private boolean secure;
    private int generation;
    private long idleMs, activity;
    private String address, network;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? STOP : intent.getAction();
        if (GRANT.equals(action)) {
            if (mode == null) stopSelf(startId);
            return START_NOT_STICKY;
        }
        if (STOP.equals(action)) {
            end(Feedback.Cue.STOP, "");
            return START_NOT_STICKY;
        }
        try {
            startForeground(1, notification("Starting"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        } catch (RuntimeException e) {
            status = "Could not start: " + e.getMessage();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!WIFI.equals(action) && !HOTSPOT.equals(action)) { if (mode == null) stopSelf(startId); return START_NOT_STICKY; }
        if (action.equals(mode)) return START_NOT_STICKY;
        shutdown("Starting");
        secure = intent.getBooleanExtra("secure", false);
        Prefs prefs = new Prefs(this);
        HUB.deviceName = prefs.name();
        HUB.accent = String.format("#%06X", prefs.accent() & 0xFFFFFF);
        HUB.allowReceive = prefs.receive();
        HUB.app = new java.io.File(getApplicationInfo().sourceDir);
        idleMs = prefs.idleMinutes() * 60_000L;
        activity = System.currentTimeMillis();
        mode = action;
        wake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ferrylane:xfer");
        wake.setReferenceCounted(false);
        wake.acquire(2 * 60 * 60 * 1000L);
        wifiLock = getSystemService(WifiManager.class)
                .createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "ferrylane:xfer");
        if (!HOTSPOT.equals(action)) wifiLock.acquire();
        if (HOTSPOT.equals(action)) startHotspot(); else startWifi();
        main.post(ticker);
        return START_NOT_STICKY;
    }

    private void startWifi() {
        String ip = wifiAddress();
        if (ip == null) {
            ip = tetherAddress();
            if (ip != null) status = "Your phone's hotspot";
        }
        if (ip == null) { fail("Not connected to Wi-Fi. Join a network or use Hotspot."); return; }
        serve(ip);
    }

    private void startHotspot() {
        final int gen = generation;
        final List<String> before = addresses();
        final boolean[] fast = {Build.VERSION.SDK_INT >= 36};
        final WifiManager.LocalOnlyHotspotCallback[] cb = new WifiManager.LocalOnlyHotspotCallback[1];
        cb[0] = new WifiManager.LocalOnlyHotspotCallback() {
                @Override public void onStarted(WifiManager.LocalOnlyHotspotReservation r) {
                    if (gen != generation) { r.close(); return; }
                    hotspot = r;
                    SoftApConfiguration c = r.getSoftApConfiguration();
                    String ssid = c.getWifiSsid() != null ? c.getWifiSsid().toString() : "";
                    if (ssid.length() > 1 && ssid.startsWith("\"") && ssid.endsWith("\"")) {
                        ssid = ssid.substring(1, ssid.length() - 1);
                    }
                    String pass = c.getPassphrase() == null ? "" : c.getPassphrase();
                    boolean open = c.getSecurityType() == SoftApConfiguration.SECURITY_TYPE_OPEN;
                    if (Build.VERSION.SDK_INT >= 36) {
                        android.util.SparseIntArray ch = c.getChannels();
                        band = ch != null && ch.indexOfKey(SoftApConfiguration.BAND_5GHZ) >= 0 ? "5 GHz"
                                : ch != null && ch.indexOfKey(SoftApConfiguration.BAND_6GHZ) >= 0 ? "6 GHz" : "";
                    }
                    wifiQr = "WIFI:T:" + (open ? "nopass" : c.getSecurityType() == SoftApConfiguration.SECURITY_TYPE_WPA3_SAE ? "SAE" : "WPA") + ";S:" + escape(ssid)
                            + ";P:" + escape(pass) + ";;";
                    status = "Hotspot: " + ssid + "\nPassword: " + pass;
                    awaitHotspotAddress(gen, before, status, 0);
                }

                @Override public void onFailed(int reason) {
                    if (gen == generation && fast[0]) {
                        fast[0] = false;
                        try {
                            getSystemService(WifiManager.class).startLocalOnlyHotspot(cb[0], main);
                            return;
                        } catch (RuntimeException e) {
                            fail("Hotspot not allowed: " + e.getMessage());
                            return;
                        }
                    }
                    if (gen == generation) {
                        fail(reason == WifiManager.LocalOnlyHotspotCallback.ERROR_INCOMPATIBLE_MODE
                                ? "Turn off your normal hotspot or Wi-Fi sharing, then retry."
                                : reason == WifiManager.LocalOnlyHotspotCallback.ERROR_TETHERING_DISALLOWED
                                ? "Hotspot is blocked on this device."
                                : "Hotspot failed (code " + reason + "). Retry.");
                    }
                }

                @Override public void onStopped() {
                    if (gen == generation) fail("Android stopped the hotspot.");
                }
        };
        try {
            WifiManager wm = getSystemService(WifiManager.class);
            main.postDelayed(() -> { if (gen == generation && hotspot == null && url == null) fail("Hotspot did not start. Retry."); }, 25_000);
            if (fast[0]) {
                try {
                    SoftApConfiguration want = new SoftApConfiguration.Builder().setBand(SoftApConfiguration.BAND_5GHZ).build();
                    wm.startLocalOnlyHotspotWithConfiguration(want, getMainExecutor(), cb[0]);
                    return;
                } catch (RuntimeException e) {
                    fast[0] = false;
                }
            }
            wm.startLocalOnlyHotspot(cb[0], main);
        } catch (RuntimeException e) {
            fail("Hotspot not allowed: " + e.getMessage());
        }
    }

    private void awaitHotspotAddress(int gen, List<String> before, String info, int tries) {
        if (gen != generation) return;
        String ip = hotspotAddress(before, tries >= 10);
        if (ip != null) {
            status = info;
            serve(ip);
        } else if (tries < 20) {
            main.postDelayed(() -> awaitHotspotAddress(gen, before, info, tries + 1), 300);
        } else {
            fail("Hotspot started but no address appeared. Retry.");
        }
    }

    private void serve(String ip) {
        try (InputStream in = getAssets().open("index.html")) {
            Prefs prefs = new Prefs(this);
            String saved = prefs.keepLink() ? prefs.token() : "";
            HUB.token = saved.length() == 32 ? saved : Hub.newToken();
            if (prefs.keepLink()) prefs.set("token", HUB.token);
            android.content.Context app = getApplicationContext();
            HUB.sent.set(0);
            HUB.received.set(0);
            HUB.log = (sent, name, size) -> History.add(app, sent, name, size);
            ServerSocket socket = secure ? Tls.serverSocket() : new ServerSocket();
            try { server = new Server(HUB, new DownloadsSink(getContentResolver()), in.readAllBytes(), socket, PORT); }
            catch (IOException | RuntimeException e) { socket.close(); throw e; }
            url = (secure ? "https://" : "http://") + ip + ":" + server.port() + "/t/" + HUB.token + "/";
            if (status.startsWith("Starting")) status = "Same Wi-Fi";
            address = ip;
            network = status;
            startedAt = System.currentTimeMillis();
            connected = false;
            showLink = wifiQr == null;
            advanced = false;
            seenDelivered = HUB.delivered.get();
            seenArrivals = HUB.arrivals.get();
            for (io.ferrylane.core.Item item : HUB.items) { item.done = 0; item.fetched = false; }
            new Feedback(this).play(Feedback.Cue.START);
        } catch (Exception e) {
            fail("Server failed: " + e.getMessage());
        }
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (mode == null) return;
            if (HUB.active.get() > 0) activity = System.currentTimeMillis();
            activity = Math.max(activity, HUB.lastAction);
            if (wifiQr != null && !showLink && !advanced && url != null
                    && (joinedHotspot() || System.currentTimeMillis() - startedAt > 20_000)) {
                showLink = advanced = true;
                new Feedback(TransferService.this).play(Feedback.Cue.CONNECT);
            }
            if (!connected && url != null && HUB.lastSeen > startedAt) {
                connected = showLink = true;
                new Feedback(TransferService.this).play(Feedback.Cue.CONNECT);
            }
            if (HUB.delivered.get() != seenDelivered || HUB.arrivals.get() != seenArrivals) {
                seenDelivered = HUB.delivered.get();
                seenArrivals = HUB.arrivals.get();
                new Feedback(TransferService.this).play(Feedback.Cue.SUCCESS);
            }
            if (idleMs > 0 && System.currentTimeMillis() - activity > idleMs) {
                end(Feedback.Cue.STOP, "Stopped after being idle");
                return;
            }
            followNetwork();
            if (HUB.active.get() > 0 || idleMs == 0) wake.acquire(2 * 60 * 60 * 1000L);
            String text = HUB.active.get() > 0 ? "Transferring" : "Ready";
            text += " · sent " + Formatter.formatShortFileSize(TransferService.this, HUB.sent.get())
                    + " · received " + Formatter.formatShortFileSize(TransferService.this, HUB.received.get());
            getSystemService(NotificationManager.class).notify(1, notification(text));
            main.postDelayed(this, 1000);
        }
    };

    private boolean joinedHotspot() {
        try {
            return neighbour(java.nio.file.Files.readAllLines(java.nio.file.Paths.get("/proc/net/arp")), address);
        } catch (Exception e) {
            return false;
        }
    }

    static boolean neighbour(List<String> arp, String self) {
        if (self == null || self.lastIndexOf('.') < 0) return false;
        String net = self.substring(0, self.lastIndexOf('.') + 1);
        for (int i = 1; i < arp.size(); i++) {
            String[] f = arp.get(i).trim().split("\\s+");
            if (f.length >= 4 && f[0].startsWith(net) && !f[0].equals(self) && f[2].equals("0x2")
                    && !f[3].equals("00:00:00:00:00:00")) return true;
        }
        return false;
    }

    private void followNetwork() {
        if (!WIFI.equals(mode) || url == null) return;
        String now = wifiAddress();
        if (!address.equals(now) && !assigned(address)) {
            if (now == null) now = tetherAddress();
            if (now == null) {
                status = "Wi-Fi lost. Join a network again.";
                return;
            }
            url = url.replace("//" + address + ":", "//" + now + ":");
            address = now;
            network = "Network changed. Scan the new code.";
            connected = false;
            showLink = true;
            startedAt = System.currentTimeMillis();
        }
        status = network;
    }

    private static boolean assigned(String ip) {
        try {
            return NetworkInterface.getByInetAddress(InetAddress.getByName(ip)) != null;
        } catch (IOException e) {
            return false;
        }
    }

    private Notification notification(String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("xfer", "Transfers", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, TransferService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "xfer")
                .setSmallIcon(R.drawable.notify).setColor(new Prefs(this).accent()).setContentTitle("Ferrylane").setContentText(text)
                .setOnlyAlertOnce(true).setOngoing(true).setContentIntent(open)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .addAction(new Notification.Action.Builder(null, "Stop", stop).build())
                .build();
    }

    private void fail(String message) {
        end(Feedback.Cue.ERROR, message);
    }

    private void end(Feedback.Cue cue, String message) {
        boolean ran = url != null;
        if (ran && new Prefs(this).clearOnStop()) {
            HUB.items.clear();
            HUB.outTexts.clear();
        }
        shutdown(message);
        if (ran || cue == Feedback.Cue.ERROR) new Feedback(this).play(cue);
        stopSelf();
    }

    private void shutdown(String message) {
        generation++;
        main.removeCallbacks(ticker);
        if (server != null) server.close();
        server = null;
        if (hotspot != null) hotspot.close();
        hotspot = null;
        if (wake != null && wake.isHeld()) wake.release();
        if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
        url = null;
        wifiQr = null;
        band = "";
        mode = null;
        HUB.room = false;
        HUB.heartedBy.clear();
        HUB.roomBytes.set(0);
        HUB.hearts.clear();
        status = message;
    }

    @Override public void onDestroy() {
        if (mode != null) shutdown("");
        super.onDestroy();
    }

    static boolean onWifi(android.content.Context c) {
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(n);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    && !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true;
        }
        return false;
    }

    private String wifiAddress() {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        Network active = cm.getActiveNetwork();
        List<Network> order = new java.util.ArrayList<>();
        if (active != null) order.add(active);
        for (Network n : cm.getAllNetworks()) if (!n.equals(active)) order.add(n);
        for (Network n : order) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(n);
            if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
            LinkProperties link = cm.getLinkProperties(n);
            if (link == null) continue;
            for (android.net.LinkAddress a : link.getLinkAddresses()) {
                if (a.getAddress() instanceof Inet4Address) return a.getAddress().getHostAddress();
            }
        }
        return null;
    }

    private static String tetherAddress() {
        try {
            for (NetworkInterface i : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!i.isUp() || !i.getName().matches("(wlan|swlan|softap|ap|rndis|ncm|usb)[\\w-]*")) continue;
                for (InetAddress a : Collections.list(i.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
                }
            }
        } catch (java.net.SocketException ignored) {
            return null;
        }
        return null;
    }

    private String hotspotAddress(List<String> before, boolean relaxed) {
        List<String> now = addresses();
        String station = wifiAddress();
        String fallback = null;
        try {
            for (NetworkInterface i : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                boolean ap = i.getName().matches("(ap|swlan|softap|wlan[1-9])[\\w-]*");
                boolean wlan = i.getName().startsWith("wlan");
                for (InetAddress a : Collections.list(i.getInetAddresses())) {
                    String ip = a.getHostAddress();
                    if (!now.contains(ip) || ip.equals(station)) continue;
                    if (!before.contains(ip)) {
                        if (ap || wlan) return ip;
                        fallback = ip;
                    } else if (relaxed && ap) {
                        return ip;
                    }
                }
            }
        } catch (IOException ignored) {
        }
        return relaxed ? fallback : null;
    }

    private static List<String> addresses() {
        List<String> out = new ArrayList<>();
        try {
            for (NetworkInterface i : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                String name = i.getName();
                if (!i.isUp() || name.startsWith("rmnet") || name.startsWith("tun") || name.startsWith("ccmni")) continue;
                for (InetAddress a : Collections.list(i.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) out.add(a.getHostAddress());
                }
            }
        } catch (IOException ignored) {
        }
        return out;
    }

    private static String escape(String s) {
        StringBuilder out = new StringBuilder();
        for (char c : s.toCharArray()) {
            if ("\\;,:\"".indexOf(c) >= 0) out.append('\\');
            out.append(c);
        }
        return out.toString();
    }
}
