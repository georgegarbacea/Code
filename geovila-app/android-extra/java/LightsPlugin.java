package ro.geovila.app;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import ro.geovila.lightstudio.GeoVilaBridge;

/** The Light Studio that lives inside this app: what it does now, one command, or one of its pages. */
@CapacitorPlugin(name = "GeovilaLights")
public class LightsPlugin extends Plugin {

    @PluginMethod
    public void status(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            try { call.resolve(new JSObject(GeoVilaBridge.status(getContext()))); } catch (Exception e) { call.reject(String.valueOf(e.getMessage())); }
        });
    }

    /** The wall as it is lit now; asked many times a second, so it is answered at once, off the main thread. */
    @PluginMethod
    public void frame(PluginCall call) {
        try { call.resolve(new JSObject(GeoVilaBridge.frame())); } catch (Exception e) { call.reject(String.valueOf(e.getMessage())); }
    }

    /** ok = false: Android has to ask something first, which only the page of the lights can do (open it with start). */
    @PluginMethod
    public void run(PluginCall call) {
        String what = call.getString("what", ""), value = call.getString("value", "");
        getActivity().runOnUiThread(() -> {
            try { call.resolve(new JSObject().put("ok", GeoVilaBridge.run(getContext(), what, value))); } catch (Exception e) { call.reject(String.valueOf(e.getMessage())); }
        });
    }

    @PluginMethod
    public void open(PluginCall call) {
        boolean start = Boolean.TRUE.equals(call.getBoolean("start", false));
        getActivity().startActivity(GeoVilaBridge.intent(getActivity(), call.getString("page", "lights"), start));
        call.resolve();
    }
}
