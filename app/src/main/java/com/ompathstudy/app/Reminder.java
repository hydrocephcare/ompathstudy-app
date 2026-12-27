package com.ompathstudy.app;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import java.util.Calendar;

/** The daily "five questions" reminder. It is off until the student picks a time in the Me tab, and comes back after a restart. */
public class Reminder extends BroadcastReceiver {
    static final String CHANNEL = "daily";
    private static final String RING = "com.ompathstudy.app.RING";

    static SharedPreferences store(Context c) { return c.getSharedPreferences("app", Context.MODE_PRIVATE); }
    static String time(Context c) { return store(c).getString("reminder", ""); }

    static void set(Context c, String time) {
        store(c).edit().putString("reminder", time).apply();
        AlarmManager alarms = c.getSystemService(AlarmManager.class);
        PendingIntent ring = PendingIntent.getBroadcast(c, 1, new Intent(c, Reminder.class).setAction(RING), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarms.cancel(ring);
        if (!time.matches("([01]\\d|2[0-3]):[0-5]\\d")) return;
        Calendar at = Calendar.getInstance();
        at.set(Calendar.HOUR_OF_DAY, Integer.parseInt(time.substring(0, 2)));
        at.set(Calendar.MINUTE, Integer.parseInt(time.substring(3)));
        at.set(Calendar.SECOND, 0);
        if (at.getTimeInMillis() <= System.currentTimeMillis()) at.add(Calendar.DATE, 1);
        // Once at a time, set again when it rings: a repeating alarm drifts and is dropped by some phones.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.getTimeInMillis(), ring);
    }

    @Override public void onReceive(Context c, Intent intent) {
        String time = time(c);
        if (time.isEmpty()) return;
        set(c, time);
        if (!RING.equals(intent.getAction())) return;
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        Intent open = new Intent(c, MainActivity.class).putExtra("path", "/daily").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        NotificationManagerCompat.from(c).notify(1, new NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.tab_practice)
            .setColor(c.getColor(R.color.brand))
            .setContentTitle(c.getString(R.string.daily_title))
            .setContentText(c.getString(R.string.daily_text))
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(c, 2, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
            .build());
    }
}
