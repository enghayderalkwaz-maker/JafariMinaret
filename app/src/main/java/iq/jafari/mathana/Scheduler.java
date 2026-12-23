package iq.jafari.mathana;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import iq.jafari.mathana.core.Planner;

/**
 * يضبط منبّه نظام واحداً لأقرب حدث (أذان أو برنامج).
 * يُستخدم setAlarmClock لأنه يعمل حتى في وضع توفير الطاقة العميق (Doze) ولا يؤخّره النظام.
 */
public final class Scheduler {
    public static final String ACTION_FIRE = "iq.jafari.mathana.FIRE";
    private Scheduler() {}

    public static void scheduleNext(Context c) {
        try { Notify.scheduleAll(c); } catch (Exception ignored) { }
        // تعديل البرنامج اليومي يصل لشاشة الجامع (إن كان المسؤول قد ربطها) — في الخلفية ولا يُرسل إلا عند التغيير
        try {
            if (Store.state(c).getLong("tvPubAt", 0) != 0) {
                Context app = c.getApplicationContext();
                new Thread(() -> TvLink.autoPublish(app)).start();
            }
        } catch (Exception ignored) { }
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_FIRE);
        PendingIntent pi = PendingIntent.getBroadcast(c, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Planner.Slot next;
        try {
            next = Store.planner(c).next(System.currentTimeMillis(), Store.played(c));
        } catch (Exception e) {
            e.printStackTrace();
            next = null;
        }
        if (next == null) {
            am.cancel(pi);
            Store.state(c).edit().putLong("nextAt", 0).putString("nextTitle", "").apply();
            return;
        }
        PendingIntent show = PendingIntent.getActivity(c, 2, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        try {
            if (exact) am.setAlarmClock(new AlarmManager.AlarmClockInfo(next.start, show), pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.start, pi);
        } catch (SecurityException se) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.start, pi);
        }
        Store.state(c).edit().putLong("nextAt", next.start).putString("nextTitle", next.title).apply();
    }
}
