package ro.geovila.app;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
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
import org.json.JSONArray;

/** The solar inverter, read through its Wi-Fi stick while the phone is on the house's network. Only reading. */
@CapacitorPlugin(name = "GeovilaSolar")
public class SolarPlugin extends Plugin {
    private final ExecutorService work = Executors.newSingleThreadExecutor();   // the stick answers one question at a time

    private ConnectivityManager cm() { return (ConnectivityManager) getContext().getSystemService(Context.CONNECTIVITY_SERVICE); }

    private Network wifi() {
        for (Network n : cm().getAllNetworks()) {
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

    /** groups: [[first register, how many], ...] */
    @PluginMethod
    public void read(PluginCall call) {
        work.execute(() -> {
            try {
                String ip = call.getString("ip", ""), serial = call.getString("serial", "");
                JSONArray g = call.getArray("groups");
                if (!ip.matches("\\d{1,3}(\\.\\d{1,3}){3}") || !InetAddress.getByName(ip).isSiteLocalAddress() || !serial.matches("\\d{1,10}") || g == null) { call.reject("ARGS"); return; }
                int[][] groups = new int[g.length()][];
                for (int i = 0; i < groups.length; i++) groups[i] = new int[] { g.getJSONArray(i).getInt(0), Math.max(1, Math.min(120, g.getJSONArray(i).getInt(1))) };
                Network w = wifi();
                if (w == null) { call.reject("NO_WIFI"); return; }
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
    protected void handleOnDestroy() { work.shutdownNow(); }
}
