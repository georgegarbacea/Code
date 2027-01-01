package ro.geovila.app;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import androidx.core.app.NotificationManagerCompat;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

/** Hands the Salus session and the latest readings to the home-screen widget, and switches the alerts on and off. */
@CapacitorPlugin(name = "GeovilaWidget", permissions = @Permission(alias = "notif", strings = { Manifest.permission.POST_NOTIFICATIONS }))
public class WidgetBridge extends Plugin {

    private SharedPreferences prefs() { return getContext().getSharedPreferences(ClimateWidget.PREFS, Context.MODE_PRIVATE); }

    @PluginMethod
    public void save(PluginCall call) {
        SharedPreferences.Editor e = prefs().edit();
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
        prefs().edit().clear().apply();
        AlertWorker.stop(getContext());
        ClimateWidget.renderAll(getContext());
        call.resolve();
    }

    @PluginMethod
    public void alertsState(PluginCall call) { answer(call, false); }

    @PluginMethod
    public void alerts(PluginCall call) {
        if (!Boolean.TRUE.equals(call.getBoolean("on"))) {
            prefs().edit().putBoolean("alerts", false).apply();
            AlertWorker.stop(getContext());
            answer(call, false);
        } else if (Build.VERSION.SDK_INT >= 33 && getPermissionState("notif") != PermissionState.GRANTED) {
            requestPermissionForAlias("notif", call, "notifAnswered");
        } else enable(call);
    }

    @PermissionCallback
    public void notifAnswered(PluginCall call) { enable(call); }

    private void enable(PluginCall call) {
        boolean allowed = NotificationManagerCompat.from(getContext()).areNotificationsEnabled();
        if (allowed) {
            prefs().edit().putBoolean("alerts", true).apply();
            AlertWorker.start(getContext());
        }
        answer(call, !allowed);
    }

    private void answer(PluginCall call, boolean denied) {
        boolean on = prefs().getBoolean("alerts", false) && NotificationManagerCompat.from(getContext()).areNotificationsEnabled();
        call.resolve(new JSObject().put("on", on).put("denied", denied));
    }
}
