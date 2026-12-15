package ro.geovila.termo;

import android.content.Context;
import android.content.SharedPreferences;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/** Lets the web app hand the Salus session, the zones and its latest readings to the home-screen widget. */
@CapacitorPlugin(name = "GeovilaWidget")
public class WidgetBridge extends Plugin {

    @PluginMethod
    public void save(PluginCall call) {
        SharedPreferences.Editor e = getContext().getSharedPreferences(ClimateWidget.PREFS, Context.MODE_PRIVATE).edit();
        String refresh = call.getString("refreshToken");
        if (refresh != null) e.putString("refresh", refresh);
        String deviceKey = call.getString("deviceKey");
        if (deviceKey != null) e.putString("deviceKey", deviceKey);
        if (call.getArray("zones") != null) e.putString("zones", call.getArray("zones").toString());
        JSObject snap = call.getObject("snapshot");
        if (snap != null) e.putString("snapshot", snap.toString());
        e.apply();
        ClimateWidget.renderAll(getContext());
        call.resolve();
    }

    @PluginMethod
    public void clear(PluginCall call) {
        getContext().getSharedPreferences(ClimateWidget.PREFS, Context.MODE_PRIVATE).edit().clear().apply();
        ClimateWidget.renderAll(getContext());
        call.resolve();
    }
}
