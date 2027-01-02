package ro.geovila.app;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.RouteInfo;
import android.net.wifi.WifiNetworkSpecifier;
import android.os.Build;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;

/** The solar inverter, read through its Wi-Fi stick: on the house's network, or on the stick's own Wi-Fi next to it. Only reading. */
@CapacitorPlugin(name = "GeovilaSolar")
public class SolarPlugin extends Plugin {
    private final ExecutorService work = Executors.newSingleThreadExecutor();   // the stick answers one question at a time

    private volatile Network stick;                                            // the stick's own Wi-Fi, once join() has it
    private volatile ConnectivityManager.NetworkCallback hold;

    private ConnectivityManager cm() { return (ConnectivityManager) getContext().getSystemService(Context.CONNECTIVITY_SERVICE); }

    private Network wifi() {
        for (Network n : cm().getAllNetworks()) {
            if (n.equals(stick)) continue;
            NetworkCapabilities c = cm().getNetworkCapabilities(n);
            if (c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return n;
        }
        return null;
    }

    @PluginMethod
    public void find(PluginCall call) {
        work.execute(() -> {
            try (DatagramSocket s = new DatagramSocket()) {
                Network w = wifi();
                if (w == null) { call.reject("NO_WIFI"); return; }
                w.bindSocket(s);
                Set<InetAddress> to = new LinkedHashSet<>(), each = new LinkedHashSet<>();
                to.add(InetAddress.getByName("255.255.255.255"));
                LinkProperties lp = cm().getLinkProperties(w);
                if (lp != null) for (LinkAddress a : lp.getLinkAddresses()) {
                    if (!(a.getAddress() instanceof Inet4Address) || a.getPrefixLength() < 8 || a.getPrefixLength() > 30) continue;
                    byte[] b = a.getAddress().getAddress();
                    int host = (int) ((1L << (32 - a.getPrefixLength())) - 1), me = ByteBuffer.wrap(b).getInt();
                    if (host <= 1023 && a.getAddress().isSiteLocalAddress()) for (int i = 1; i < host; i++) if (((me & ~host) | i) != me) each.add(InetAddress.getByAddress(ByteBuffer.allocate(4).putInt((me & ~host) | i).array()));
                    for (int i = 0; i < 4; i++) b[i] |= (byte) (host >> (8 * (3 - i)));
                    to.add(InetAddress.getByAddress(b));
                }
                JSArray out = new JSArray();
                for (Map.Entry<String, String> e : SolarLink.find(s, to, each, 3600).entrySet()) out.put(new JSObject().put("serial", e.getKey()).put("ip", e.getValue()));
                call.resolve(new JSObject().put("sticks", out));
            } catch (Exception e) { call.reject(String.valueOf(e.getMessage())); }
        });
    }

    /** The stick has a Wi-Fi of its own, for a house whose signal does not reach it. Android asks the person and keeps that connection for this app alone. */
    @PluginMethod
    public void join(PluginCall call) {
        if (Build.VERSION.SDK_INT < 29) { call.reject("OLD_ANDROID"); return; }
        String serial = call.getString("serial", ""), pass = call.getString("pass", "");
        if (!serial.matches("\\d{8,10}") || !pass.matches("[\\x20-\\x7E]{8,63}")) { call.reject("ARGS"); return; }
        leave();
        AtomicBoolean said = new AtomicBoolean();
        ConnectivityManager.NetworkCallback cb = new ConnectivityManager.NetworkCallback() {
            @Override public void onLinkPropertiesChanged(Network n, LinkProperties lp) {
                if (hold != this) return;
                stick = n;
                Set<String> ips = new LinkedHashSet<>();
                for (RouteInfo r : lp.getRoutes()) if (r.getGateway() instanceof Inet4Address && !r.getGateway().isAnyLocalAddress()) ips.add(r.getGateway().getHostAddress());
                if (Build.VERSION.SDK_INT >= 30 && lp.getDhcpServerAddress() != null) ips.add(lp.getDhcpServerAddress().getHostAddress());
                ips.add("10.10.100.254");
                if (said.compareAndSet(false, true)) call.resolve(new JSObject().put("ips", new JSArray(ips)));
            }
            @Override public void onUnavailable() { if (hold == this) hold = null; if (said.compareAndSet(false, true)) call.reject("NO_JOIN"); }
            @Override public void onLost(Network n) { if (n.equals(stick)) stick = null; }
        };
        hold = cb;
        try {
            cm().requestNetwork(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .setNetworkSpecifier(new WifiNetworkSpecifier.Builder().setSsid("AP_" + serial).setWpa2Passphrase(pass).build()).build(), cb, 90000);
        } catch (RuntimeException e) { hold = null; if (said.compareAndSet(false, true)) call.reject(String.valueOf(e.getMessage())); }
    }

    private void leave() {
        ConnectivityManager.NetworkCallback h = hold;
        hold = null; stick = null;
        if (h != null) try { cm().unregisterNetworkCallback(h); } catch (RuntimeException e) { /* already gone */ }
    }

    /** groups: [[first register, how many], ...]; near: on the stick's own Wi-Fi. */
    @PluginMethod
    public void read(PluginCall call) {
        work.execute(() -> {
            try {
                String ip = call.getString("ip", ""), serial = call.getString("serial", "");
                JSONArray g = call.getArray("groups");
                if (!ip.matches("\\d{1,3}(\\.\\d{1,3}){3}") || !InetAddress.getByName(ip).isSiteLocalAddress() || !serial.matches("\\d{1,10}") || g == null) { call.reject("ARGS"); return; }
                int[][] groups = new int[g.length()][];
                for (int i = 0; i < groups.length; i++) groups[i] = new int[] { g.getJSONArray(i).getInt(0), Math.max(1, Math.min(120, g.getJSONArray(i).getInt(1))) };
                boolean near = Boolean.TRUE.equals(call.getBoolean("near", false));
                Network w = near ? stick : wifi();
                if (w == null) { call.reject(near ? "NO_STICK" : "NO_WIFI"); return; }
                JSObject out = new JSObject();                              // through Wi-Fi even when the phone prefers mobile data
                for (Map.Entry<Integer, int[]> e : SolarLink.read(w.getSocketFactory().createSocket(), InetAddress.getByName(ip), Long.parseLong(serial), groups).entrySet()) {
                    if (e.getValue() == null) continue;
                    JSONArray a = new JSONArray();
                    for (int v : e.getValue()) a.put(v);
                    out.put(String.valueOf(e.getKey()), a);
                }
                call.resolve(new JSObject().put("regs", out));
            } catch (Exception e) { call.reject(e.getClass().getSimpleName() + ": " + e.getMessage()); }
        });
    }

    @Override
    protected void handleOnDestroy() { leave(); work.shutdownNow(); }
}
