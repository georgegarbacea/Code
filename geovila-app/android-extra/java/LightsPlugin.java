package ro.geovila.app;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import ro.geovila.lightstudio.GeoVilaBridge;

/** The Light Studio that lives inside this app: open it, see whether the lights run, switch them off. */
@CapacitorPlugin(name = "GeovilaLights")
public class LightsPlugin extends Plugin {

    @PluginMethod
    public void status(PluginCall call) {
        JSObject o = new JSObject().put("live", GeoVilaBridge.live());
        String other = GeoVilaBridge.other();
        if (other != null) o.put("other", other);
        call.resolve(o);
    }

    @PluginMethod
    public void open(PluginCall call) {
        getActivity().startActivity(GeoVilaBridge.intent(getActivity()));
        call.resolve();
    }

    @PluginMethod
    public void stop(PluginCall call) {
        getActivity().runOnUiThread(() -> { GeoVilaBridge.stop(getContext()); call.resolve(); });
    }
}
