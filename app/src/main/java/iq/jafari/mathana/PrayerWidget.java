package iq.jafari.mathana;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import java.time.LocalDate;

import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Planner;
import iq.jafari.mathana.core.PrayerCalc;

/** ودجت الشاشة الرئيسية: الصلاة القادمة، ومواقيت اليوم، والتاريخ الهجري */
public class PrayerWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        render(c, m, ids);
        Notify.scheduleAll(c);
    }

    static void updateAll(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] ids = m.getAppWidgetIds(new ComponentName(c, PrayerWidget.class));
            if (ids != null && ids.length > 0) render(c, m, ids);
        } catch (Exception ignored) { }
    }

    static final String K_ON = "widgetOn";
    private static final int[] FIVE = {PrayerCalc.FAJR, PrayerCalc.DHUHR, PrayerCalc.ASR, PrayerCalc.MAGHRIB, PrayerCalc.ISHA};

    /** الودجت مفعّل؟ (يظهر في قائمة الودجات) */
    static boolean enabled(Context c) { return Store.state(c).getBoolean(K_ON, true); }

    /** تفعيل الودجت أو إيقافه: إيقافه يخفيه من قائمة الودجات ويزيله من الشاشة الرئيسية */
    static void setEnabled(Context c, boolean on) {
        Store.state(c).edit().putBoolean(K_ON, on).apply();
        c.getPackageManager().setComponentEnabledSetting(new ComponentName(c, PrayerWidget.class),
                on ? android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        : android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                android.content.pm.PackageManager.DONT_KILL_APP);
        if (on) updateAll(c);
    }

    private static void render(Context c, AppWidgetManager m, int[] ids) {
        Config cfg = Store.get(c);
        Planner pl = Store.planner(c);
        LocalDate today = LocalDate.now();
        long now = System.currentTimeMillis();
        String next = "";
        long nextAt = 0;
        int nextP = -1;
        boolean tomorrow = false;
        for (int k = 0; k < 2 && nextAt == 0; k++) {
            LocalDate d = today.plusDays(k);
            int[] t = pl.dayTimes(d);
            for (int p : FIVE) {
                long at = pl.at(d, t[p]);
                if (at > now) {
                    next = PrayerCalc.NAMES[p] + "  " + Ui.time(at, cfg.use24h);
                    nextAt = at; nextP = p; tomorrow = k > 0;
                    break;
                }
            }
        }
        int[] tm = pl.dayTimes(tomorrow ? today.plusDays(1) : today);
        PendingIntent pi = PendingIntent.getActivity(c, 900, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        int[] cellIds = {R.id.w_c0, R.id.w_c1, R.id.w_c2, R.id.w_c3, R.id.w_c4};
        int[] nIds = {R.id.w_n0, R.id.w_n1, R.id.w_n2, R.id.w_n3, R.id.w_n4};
        int[] tIds = {R.id.w_t0, R.id.w_t1, R.id.w_t2, R.id.w_t3, R.id.w_t4};
        for (int id : ids) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_prayer);
            v.setTextViewText(R.id.w_next, next.isEmpty() ? "المئذنة الجعفرية" : next);
            v.setTextViewText(R.id.w_hijri, HomeUi.ar(pl.hijri().of(today).toString()));
            // عدّ تنازلي حيّ حتى الصلاة القادمة (يعمل دون تحديث الودجت)
            if (nextAt > 0) {
                long base = android.os.SystemClock.elapsedRealtime() + (nextAt - now);
                v.setChronometer(R.id.w_cd, base, null, true);
                v.setChronometerCountDown(R.id.w_cd, true);
                v.setTextViewText(R.id.w_left, tomorrow ? "غداً · بعد " : "بعد ");
            }
            for (int i = 0; i < FIVE.length; i++) {
                boolean on = FIVE[i] == nextP;
                v.setTextViewText(tIds[i], HomeUi.ar(Ui.hm(tm[FIVE[i]], cfg.use24h).replace(" ص", "").replace(" م", "")));
                v.setInt(cellIds[i], "setBackgroundResource", on ? R.drawable.widget_cell_next : R.drawable.widget_cell);
                v.setTextColor(nIds[i], on ? 0xFF13261C : 0xFFF3DC9A);
                v.setTextColor(tIds[i], on ? 0xFF13261C : 0xFFFFFFFF);
            }
            v.setOnClickPendingIntent(R.id.w_root, pi);
            m.updateAppWidget(id, v);
        }
        scheduleNext(c, nextAt);
    }

    /** يُحدَّث الودجت عند حلول الصلاة القادمة (لينتقل التظليل والعدّ إلى التي بعدها) وبعد منتصف الليل */
    private static void scheduleNext(Context c, long nextAt) {
        try {
            android.app.AlarmManager am = (android.app.AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            Intent i = new Intent(c, PrayerWidget.class).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, PrayerWidget.class)));
            PendingIntent p = PendingIntent.getBroadcast(c, 901, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            long midnight = LocalDate.now().plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() + 60_000L;
            long at = nextAt > 0 ? Math.min(nextAt + 1000, midnight) : midnight;
            am.set(android.app.AlarmManager.RTC, at, p);
        } catch (Exception ignored) { }
    }
}
