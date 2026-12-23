package dev.qawalah.sunlighn;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.Calendar;

/**
 * 6.40: the quiet notifications, apart from the reminders you set yourself ({@link Reminders}): how a shoot came out, the
 * light back at a guide you saved, what happened in People. None makes a sound, each has its switch (Settings,
 * People), and of the first two together there is never more than one a day. Their alarms never wake the phone: they come
 * when it is next used.
 */
public final class Notes extends BroadcastReceiver {
    static final String AFTER = "after", LIGHT = "light", PEOPLE = "people";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sunlighn", Context.MODE_PRIVATE); }

    /** Works out again what is due next. On a worker thread. */
    static void plan(Context c) {
        long now = System.currentTimeMillis();
        AfterShoot.plan(c, now);
        LightBack.plan(c, now);
    }

    static void planLater(Context c) {
        Context app = c.getApplicationContext();
        new Thread(() -> {
            try {
                plan(app);
            } catch (RuntimeException e) {
                CrashLog.caught(app, "notices", e);
            }
        }).start();
    }

    static void alarm(Context c, String kind, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(c, kind.hashCode(), new Intent(c, Notes.class).setAction("dev.qawalah.sunlighn.NOTE." + kind)
                .putExtra("kind", kind), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (at <= 0) am.cancel(pi);
        else am.set(AlarmManager.RTC, at, pi);
    }

    @Override public void onReceive(Context c, Intent intent) {
        final String kind = intent.getStringExtra("kind");
        if (kind == null) return;
        final PendingResult wait = goAsync();
        Context app = c.getApplicationContext();
        new Thread(() -> {
            try {
                fire(app, kind, System.currentTimeMillis());
            } catch (RuntimeException e) {                       // a notice missed must never close the app
                CrashLog.caught(app, "notice", e);
            } finally {
                if (wait != null) wait.finish();
            }
        }).start();
    }

    static void fire(Context c, String kind, long now) {
        if (AFTER.equals(kind)) AfterShoot.fire(c, now);
        else if (LIGHT.equals(kind)) LightBack.fire(c, now);
        plan(c);
    }

    /** The day in the phone's own calendar, as a number. */
    static long day(long ms) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(ms);
        return k.get(Calendar.YEAR) * 1000L + k.get(Calendar.DAY_OF_YEAR);
    }

    /** Was one of the shoot and light kinds told today already? */
    static boolean toldToday(Context c, long now) { return prefs(c).getLong("note_day", 0) == day(now); }

    static void told(Context c, long now) { prefs(c).edit().putLong("note_day", day(now)).apply(); }

    static boolean may(Context c) {
        return Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    /** {@code go} and {@code id}: where its tap opens the app ({@link MainActivity#openFrom}). */
    @SuppressWarnings("deprecation")
    static void show(Context c, String kind, String title, String text, String go, String id) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            String name = AFTER.equals(kind) ? "Ask how it came out" : LIGHT.equals(kind) ? "Light at guides you saved" : "Likes and comments";
            nm.createNotificationChannel(new NotificationChannel("note_" + kind, name, NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(c, "note_" + kind);
        } else b = new Notification.Builder(c).setPriority(Notification.PRIORITY_LOW);
        b.setSmallIcon(R.drawable.ic_notify).setContentTitle(title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open(c, go, id)).setAutoCancel(true);
        nm.notify(kind.hashCode(), b.build());
    }

    /** Opens the app at a place in it. */
    static PendingIntent open(Context c, String go, String id) {
        return PendingIntent.getActivity(c, (go + id).hashCode(), new Intent(c, MainActivity.class)
                .setAction("dev.qawalah.sunlighn.OPEN." + go + "." + id).putExtra("go", go).putExtra("id", id)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
