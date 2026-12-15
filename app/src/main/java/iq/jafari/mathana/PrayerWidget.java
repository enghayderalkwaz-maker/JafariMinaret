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

    private static void render(Context c, AppWidgetManager m, int[] ids) {
        Config cfg = Store.get(c);
        Planner pl = Store.planner(c);
        LocalDate today = LocalDate.now();
        int[] tm = pl.dayTimes(today);
        long now = System.currentTimeMillis();
        String next = "", left = "";
        for (int k = 0; k < 2 && next.isEmpty(); k++) {
            LocalDate d = today.plusDays(k);
            int[] t = pl.dayTimes(d);
            for (int p : MosqueTvActivity.PRAYERS) {
                long at = pl.at(d, t[p]);
                if (at > now) {
                    next = PrayerCalc.NAMES[p] + "  " + Ui.time(at, cfg.use24h);
                    long min = (at - now) / 60_000L;
                    left = k == 0 ? "بعد " + (min >= 60 ? (min / 60) + " ساعة و" + (min % 60) + " دقيقة" : min + " دقيقة") : "غداً";
                    break;
                }
            }
        }
        StringBuilder b = new StringBuilder();
        for (int p : new int[]{PrayerCalc.FAJR, PrayerCalc.DHUHR, PrayerCalc.ASR, PrayerCalc.MAGHRIB, PrayerCalc.ISHA}) {
            if (b.length() > 0) b.append("   ");
            b.append(PrayerCalc.NAMES[p]).append(' ').append(Ui.hm(tm[p], cfg.use24h).replace(" ص", "").replace(" م", ""));
        }
        PendingIntent pi = PendingIntent.getActivity(c, 900, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        for (int id : ids) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_prayer);
            v.setTextViewText(R.id.w_next, next);
            v.setTextViewText(R.id.w_left, left);
            v.setTextViewText(R.id.w_hijri, pl.hijri().of(today).toString());
            v.setTextViewText(R.id.w_times, b.toString());
            v.setOnClickPendingIntent(R.id.w_root, pi);
            m.updateAppWidget(id, v);
        }
    }
}
