package ro.geovila.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import androidx.core.app.NotificationCompat;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;

/** Every 15 minutes or so (Android decides) asks the GeoVila service for alerts and shows each new one once. */
public class AlertWorker extends Worker {
    private static final String WORK = "geovila-alerts";
    private static final String URL_ALERTS = "https://geovila-climate.george-garbacea.workers.dev/alerts";

    public AlertWorker(Context context, WorkerParameters params) { super(context, params); }

    static void start(Context context) {
        PeriodicWorkRequest r = new PeriodicWorkRequest.Builder(AlertWorker.class, 15, TimeUnit.MINUTES)
            .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, r);
    }

    static void stop(Context context) { WorkManager.getInstance(context).cancelUniqueWork(WORK); }

    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        SharedPreferences sp = c.getSharedPreferences(ClimateWidget.PREFS, Context.MODE_PRIVATE);
        if (!sp.getBoolean("alerts", false) || sp.getString("refresh", null) == null) return Result.success();
        try {
            String body = ClimateWidget.http("GET", URL_ALERTS, null, new String[][] { { "Authorization", ClimateWidget.idToken(sp) }, { "Accept", "application/json" } });
            JSONArray list = new JSONObject(body).getJSONArray("alerts");
            JSONArray seen = new JSONArray(sp.getString("alertsSeen", "[]"));
            String known = seen.toString();
            for (int i = 0; i < list.length(); i++) {
                JSONObject a = list.getJSONObject(i);
                String id = a.getString("id");
                if (known.contains(JSONObject.quote(id))) continue;
                show(c, id, a.optString("title"), a.optString("text"), "bad".equals(a.optString("level")));
                seen.put(id);
            }
            JSONArray keep = new JSONArray();
            for (int i = Math.max(0, seen.length() - 200); i < seen.length(); i++) keep.put(seen.get(i));
            sp.edit().putString("alertsSeen", keep.toString()).apply();
        } catch (Exception ignored) { /* no internet or Salus away: next time */ }
        return Result.success();
    }

    private static void show(Context c, String id, String title, String text, boolean urgent) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        String channel = urgent ? "urgent" : "vila";
        nm.createNotificationChannel(new NotificationChannel("urgent", "Urgent: îngheț, pană, suprapuneri", NotificationManager.IMPORTANCE_HIGH));
        nm.createNotificationChannel(new NotificationChannel("vila", "Sosiri, cereri și altele", NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open = PendingIntent.getActivity(c, 7, new Intent(c, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new NotificationCompat.Builder(c, channel).setSmallIcon(R.drawable.gv_stat).setColor(0xFFF59A45)
            .setContentTitle(title).setContentText(text).setStyle(new NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build();
        nm.notify(id, 100, n);
    }
}
