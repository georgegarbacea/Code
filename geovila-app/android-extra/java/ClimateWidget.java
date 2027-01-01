package ro.geovila.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.View;
import android.widget.RemoteViews;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Home-screen widget: outside temperature and the four zones.
 * Shows the last saved readings at once, then fetches fresh ones from the Salus cloud
 * (and Open-Meteo for outside) every 30 minutes, when tapped on the refresh symbol,
 * and whenever the app itself refreshes.
 */
public class ClimateWidget extends AppWidgetProvider {
    static final String PREFS = "geovila_widget";
    static final String ACTION_REFRESH = "ro.geovila.app.WIDGET_REFRESH";
    private static final String CLIENT_ID = "4pk5efh3v84g5dav43imsv4fbj";
    private static final String COGNITO = "https://cognito-idp.eu-central-1.amazonaws.com/";
    private static final String SHADOWS = "https://service-api.eu.premium.salusconnect.io/api/v1/devices/device_shadows";
    private static final String WEATHER = "https://api.open-meteo.com/v1/forecast?latitude=45.4433&longitude=25.3304&elevation=1100&current=temperature_2m";
    private static final String P = "ep9:sIT600TH:";

    private static final int[] CELL = { R.id.gw_z0, R.id.gw_z1, R.id.gw_z2, R.id.gw_z3 };
    private static final int[] NAME = { R.id.gw_z0_name, R.id.gw_z1_name, R.id.gw_z2_name, R.id.gw_z3_name };
    private static final int[] TEMP = { R.id.gw_z0_temp, R.id.gw_z1_temp, R.id.gw_z2_temp, R.id.gw_z3_temp };
    private static final int[] SET = { R.id.gw_z0_set, R.id.gw_z1_set, R.id.gw_z2_set, R.id.gw_z3_set };

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        renderAll(context);
        refreshAsync(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ACTION_REFRESH.equals(intent.getAction())) {
            SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            sp.edit().putBoolean("busy", true).apply();
            renderAll(context);
            refreshAsync(context);
            return;
        }
        super.onReceive(context, intent);
    }

    private void refreshAsync(Context context) {
        final PendingResult pending = goAsync();
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                fetch(app);
            } catch (Exception ignored) {
                // keep showing the last readings
            } finally {
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("busy", false).apply();
                renderAll(app);
                pending.finish();
            }
        }).start();
    }

    // ---------- network ----------
    static String http(String method, String url, String body, String[][] headers) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        for (String[] h : headers) c.setRequestProperty(h[0], h[1]);
        if (body != null) {
            c.setDoOutput(true);
            try (OutputStream o = c.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
        }
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (in != null) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
        }
        c.disconnect();
        if (code >= 400) throw new Exception("HTTP " + code);
        return out.toString("UTF-8");
    }

    static String idToken(SharedPreferences sp) throws Exception {
        JSONObject params = new JSONObject().put("REFRESH_TOKEN", sp.getString("refresh", ""));
        String dk = sp.getString("deviceKey", null);
        if (dk != null && !dk.isEmpty()) params.put("DEVICE_KEY", dk);
        JSONObject auth = new JSONObject().put("AuthFlow", "REFRESH_TOKEN_AUTH").put("ClientId", CLIENT_ID).put("AuthParameters", params);
        JSONObject r = new JSONObject(http("POST", COGNITO, auth.toString(), new String[][] {
            { "Content-Type", "application/x-amz-json-1.1" },
            { "X-Amz-Target", "AWSCognitoIdentityProviderService.InitiateAuth" } }));
        return r.getJSONObject("AuthenticationResult").getString("IdToken");
    }

    private static void fetch(Context context) throws Exception {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONObject snap = new JSONObject(sp.getString("snapshot", "{}"));

        // outside temperature (works even without a Salus session)
        try {
            JSONObject w = new JSONObject(http("GET", WEATHER, null, new String[0][]));
            snap.put("outside", w.getJSONObject("current").getDouble("temperature_2m"));
        } catch (Exception ignored) { }

        String refresh = sp.getString("refresh", null);
        JSONArray zones = new JSONArray(sp.getString("zones", "[]"));
        if (refresh != null && zones.length() > 0) {
            String idToken = idToken(sp);

            JSONArray codes = new JSONArray();
            for (int i = 0; i < zones.length(); i++) codes.put(zones.getJSONObject(i).getString("code"));
            JSONObject res = new JSONObject(http("POST", SHADOWS, new JSONObject().put("device_codes", codes).toString(), new String[][] {
                { "Authorization", idToken }, { "x-company-code", "salus-eu" },
                { "Content-Type", "application/json" }, { "Accept", "application/json" } }));
            JSONArray list = res.getJSONObject("data").getJSONArray("success_list");

            JSONArray out = new JSONArray();
            for (int i = 0; i < zones.length(); i++) {
                JSONObject z = zones.getJSONObject(i);
                JSONObject row = new JSONObject().put("label", z.optString("label"));
                for (int j = 0; j < list.length(); j++) {
                    JSONObject s = list.getJSONObject(j);
                    if (!z.getString("code").equals(s.optString("device_code"))) continue;
                    JSONObject state = new JSONObject(s.getString("payload")).getJSONObject("state").getJSONObject("reported");
                    JSONObject pr = state.getJSONObject("11").getJSONObject("properties");
                    if (pr.has(P + "LocalTemperature_x100")) row.put("temp", pr.getDouble(P + "LocalTemperature_x100") / 100.0);
                    if (pr.has(P + "HeatingSetpoint_x100")) row.put("setp", pr.getDouble(P + "HeatingSetpoint_x100") / 100.0);
                    row.put("run", pr.optInt(P + "RunningState", 0) == 1);
                    row.put("online", pr.optInt("ep9:sZDOInfo:OnlineStatus_i", 1) == 1 && !"false".equals(state.optString("connected")));
                }
                out.put(row);
            }
            snap.put("zones", out);
            snap.put("at", System.currentTimeMillis());
        }
        sp.edit().putString("snapshot", snap.toString()).apply();
    }

    // ---------- drawing ----------
    static void renderAll(Context context) {
        AppWidgetManager m = AppWidgetManager.getInstance(context);
        int[] ids = m.getAppWidgetIds(new ComponentName(context, ClimateWidget.class));
        if (ids == null || ids.length == 0) return;
        RemoteViews v = build(context);
        for (int id : ids) m.updateAppWidget(id, v);
    }

    private static String fmt(double t) {
        double r = Math.round(t * 10) / 10.0;
        if (Math.abs(r - Math.rint(r)) < 0.05) return String.valueOf((long) Math.rint(r));
        return String.format(Locale.US, "%.1f", r).replace('.', ',');
    }

    private static int mix(int a, int b, double k) {
        k = Math.max(0, Math.min(1, k));
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * k),
            (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * k),
            (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k));
    }

    // Room temperature colours, as on the zone cards in the app.
    private static int roomColor(double t) {
        double[] at = { 12, 16, 17.5, 19, 22, 22.5, 24, 25.5, 27 };
        int[] col = { 0xFF4080FF, 0xFF4FC3F7, 0xFFBFE3F2, 0xFFF5C85A, 0xFFF5C85A, 0xFFFF8C3C, 0xFFFF6E32, 0xFFEB3732, 0xFFD21928 };
        if (t <= at[0]) return col[0];
        for (int i = 1; i < at.length; i++) if (t <= at[i]) return mix(col[i - 1], col[i], (t - at[i - 1]) / (at[i] - at[i - 1]));
        return col[col.length - 1];
    }

    private static int outsideColor(double t) {
        if (t <= 0) return 0xFFBFE6FF;
        if (t < 10) return 0xFFCFE8FF;
        if (t < 22) return 0xFFFFFFFF;
        return t < 28 ? 0xFFFFB45C : 0xFFFF7A3D;
    }

    static RemoteViews build(Context context) {
        RemoteViews v = new RemoteViews(context.getPackageName(), R.layout.climate_widget);
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        Intent open = new Intent(context, MainActivity.class);
        v.setOnClickPendingIntent(R.id.gw_root, PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        Intent refresh = new Intent(context, ClimateWidget.class).setAction(ACTION_REFRESH);
        v.setOnClickPendingIntent(R.id.gw_refresh, PendingIntent.getBroadcast(context, 1, refresh, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        v.setTextViewText(R.id.gw_refresh, sp.getBoolean("busy", false) ? "…" : "⟳");

        JSONObject snap;
        try { snap = new JSONObject(sp.getString("snapshot", "{}")); } catch (Exception e) { snap = new JSONObject(); }

        if (snap.has("outside")) {
            double o = snap.optDouble("outside");
            long r = Math.round(o);
            v.setTextViewText(R.id.gw_out, (r < 0 ? "−" + (-r) : String.valueOf(r)) + "°");
            v.setTextColor(R.id.gw_out, outsideColor(r));
        } else {
            v.setTextViewText(R.id.gw_out, "–");
        }

        JSONArray zones = snap.optJSONArray("zones");
        boolean connected = sp.getString("refresh", null) != null;
        int heating = 0;
        for (int i = 0; i < CELL.length; i++) {
            JSONObject z = zones != null ? zones.optJSONObject(i) : null;
            if (z == null) { v.setViewVisibility(CELL[i], i == 0 ? View.VISIBLE : View.INVISIBLE); if (i == 0) {
                v.setTextViewText(NAME[0], "GeoVila");
                v.setTextViewText(TEMP[0], "–");
                v.setTextViewText(SET[0], connected ? "se încarcă…" : "deschide aplicația");
                v.setInt(CELL[0], "setBackgroundResource", R.drawable.gw_cell);
            } continue; }
            v.setViewVisibility(CELL[i], View.VISIBLE);
            boolean run = z.optBoolean("run");
            boolean online = z.optBoolean("online", true);
            if (run) heating++;
            v.setTextViewText(NAME[i], z.optString("label"));
            if (z.has("temp")) {
                v.setTextViewText(TEMP[i], fmt(z.optDouble("temp")) + "°");
                v.setTextColor(TEMP[i], run ? 0xFFFFFFFF : roomColor(z.optDouble("temp")));
            } else v.setTextViewText(TEMP[i], "–");
            String set = z.has("setp") ? "setat " + fmt(z.optDouble("setp")) + "°" : "";
            String st = !online ? "fără semnal" : run ? "încălzește" : "repaus";
            v.setTextViewText(SET[i], set + " · " + st);
            v.setTextColor(SET[i], !online ? 0xFFFFC46B : run ? 0xFFFFC28A : 0xFF8A97AD);
            v.setInt(CELL[i], "setBackgroundResource", run ? R.drawable.gw_cell_heat : R.drawable.gw_cell);
        }

        long at = snap.optLong("at", 0);
        String when = at > 0 ? new SimpleDateFormat("HH:mm", new Locale("ro")).format(new Date(at)) : "";
        String boiler = zones == null ? "" : heating > 0 ? "Centrala pornită" : "Centrala în repaus";
        v.setTextViewText(R.id.gw_sub, boiler + (when.isEmpty() ? "" : " · " + when));
        v.setTextColor(R.id.gw_sub, heating > 0 ? 0xFFFFB86B : 0xFF95A2B8);
        v.setViewVisibility(R.id.gw_flame, heating > 0 ? View.VISIBLE : View.GONE);
        return v;
    }
}
