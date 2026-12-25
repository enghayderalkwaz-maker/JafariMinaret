package iq.jafari.mathana;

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

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import iq.jafari.mathana.core.Hijri;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Planner;
import iq.jafari.mathana.core.PrayerCalc;

/**
 * الإشعارات اليومية: دعاء اليوم، آية اليوم، تنبيه الإمساك في رمضان، تذكير ذكرى الأحباب،
 * والإشعار الثابت بالصلاة القادمة (مع تحديث الودجت عند كل وقت صلاة).
 */
public class Notify extends BroadcastReceiver {
    static final String A_DAILY = "iq.jafari.mathana.N_DAILY", A_IMSAK = "iq.jafari.mathana.N_IMSAK",
            A_AHIBBA = "iq.jafari.mathana.N_AHIBBA", A_REFRESH = "iq.jafari.mathana.N_REFRESH",
            A_AYAT = "iq.jafari.mathana.N_AYAT";
    static final String CH_DAILY = "daily", CH_ONGOING = "ongoing";
    static final int ID_DAILY_DUA = 501, ID_DAILY_AYAH = 502, ID_IMSAK = 503, ID_AHIBBA = 504, ID_ONGOING = 505, ID_AYAT = 506;
    /** أدعية الأيام بترتيب الأحد..السبت */
    static final String[] DAY_DUA = {"L1", "M1", "N1", "O1", "Q1", "J4", "K1"};

    // ---------------------------------------------------------------- الإعدادات
    static SharedPreferences sp(Context c) { return Store.state(c); }
    static boolean on(Context c, String key) {
        boolean def = key.equals("n_imsak") || key.equals("n_ahibba") || key.equals("n_ayat") || key.equals("n_mnews");
        return sp(c).getBoolean(key, def);
    }
    static int dailyMin(Context c) { return sp(c).getInt("n_time", 7 * 60 + 30); }

    // ---------------------------------------------------------------- الاستقبال
    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        try {
            if (A_DAILY.equals(a)) {
                if (on(c, "n_dua")) postDua(c);
                if (on(c, "n_ayah")) postAyah(c);
                sp(c).edit().putString("n_dailyDone", LocalDate.now().toString()).apply();
            } else if (A_IMSAK.equals(a)) {
                if (on(c, "n_imsak")) post(c, ID_IMSAK, "حان وقت الإمساك", "الفجر بعد " + Ui.minutes(ImsakiyaActivity.imsakMin(c)) + " — تقبّل الله صيامكم",
                        new Intent(c, ImsakiyaActivity.class), false);
                sp(c).edit().putString("n_imsakDone", LocalDate.now().toString()).apply();
            } else if (A_AHIBBA.equals(a)) {
                postAhibba(c);
            } else if (A_AYAT.equals(a)) {
                if (on(c, "n_ayat")) AyatActivity.alert(c, i.getIntExtra("idx", -1), i.getIntExtra("stage", 0));
                sp(c).edit().putLong("n_ayatDone", i.getLongExtra("at", 0)).apply();
            }
        } catch (Exception e) { e.printStackTrace(); }
        refreshOngoing(c);
        PrayerWidget.updateAll(c);
        scheduleAll(c);
    }

    // ---------------------------------------------------------------- الجدولة
    static void scheduleAll(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Planner pl = Store.planner(c);
            long now = System.currentTimeMillis();
            LocalDate today = LocalDate.now();

            // دعاء/آية اليوم
            long tDaily = 0;
            if (on(c, "n_dua") || on(c, "n_ayah")) {
                LocalDate d = today.toString().equals(sp(c).getString("n_dailyDone", "")) ? today.plusDays(1) : today;
                tDaily = pl.at(d, dailyMin(c));
                if (tDaily <= now - 60 * 60_000L) tDaily = pl.at(d.plusDays(1), dailyMin(c));
                if (tDaily < now) tDaily = now + 5_000;
            }
            set(am, c, A_DAILY, 101, tDaily);

            // الإمساك (اليوم أو غداً إن كان من شهر رمضان)
            long tImsak = 0;
            if (on(c, "n_imsak")) {
                Hijri h = pl.hijri();
                for (int k = 0; k < 2 && tImsak == 0; k++) {
                    LocalDate d = today.plusDays(k);
                    if (h.of(d).m != 9 || d.toString().equals(sp(c).getString("n_imsakDone", ""))) continue;
                    long t = pl.at(d, pl.dayTimes(d)[PrayerCalc.FAJR] - ImsakiyaActivity.imsakMin(c));
                    if (t > now) tImsak = t;
                }
            }
            set(am, c, A_IMSAK, 102, tImsak);

            // ذكرى الأحباب: ليلة الجمعة بعد المغرب، أو صباح الذكرى السنوية
            long tAh = 0;
            if (on(c, "n_ahibba") && !AhibbaActivity.all(c).isEmpty()) {
                for (int k = 0; k < 8 && tAh == 0; k++) {
                    LocalDate d = today.plusDays(k);
                    String done = sp(c).getString("n_ahibbaDone", "");
                    if (d.toString().equals(done)) continue;
                    long morning = pl.at(d, 8 * 60);
                    if (morning > now && anniversaryOn(c, pl, d) != null) { tAh = morning; break; }
                    if (d.getDayOfWeek() == DayOfWeek.THURSDAY) {
                        long t = pl.at(d, pl.dayTimes(d)[PrayerCalc.MAGHRIB] + 20);
                        if (t > now) tAh = t;
                    }
                }
            }
            set(am, c, A_AHIBBA, 103, tAh);

            // تحديث الإشعار الثابت والودجت عند الصلاة القادمة
            long tRef = 0;
            for (int k = 0; k < 2 && tRef == 0; k++) {
                LocalDate d = today.plusDays(k);
                int[] tm = pl.dayTimes(d);
                for (int p : new int[]{PrayerCalc.FAJR, PrayerCalc.SUNRISE, PrayerCalc.DHUHR, PrayerCalc.ASR, PrayerCalc.MAGHRIB, PrayerCalc.ISHA}) {
                    long t = pl.at(d, tm[p]) + 1000;
                    if (t > now) { tRef = t; break; }
                }
            }
            set(am, c, A_REFRESH, 104, tRef);

            // صلاة الآيات: قبل الكسوف/الخسوف بيوم وعند بدايته
            long tAy = 0; int ayIdx = -1, ayStage = 0;
            if (on(c, "n_ayat")) {
                long[] n = AyatActivity.nextAlert(c);
                if (n != null && n[0] != sp(c).getLong("n_ayatDone", 0)) { tAy = n[0]; ayIdx = (int) n[1]; ayStage = (int) n[2]; }
            }
            PendingIntent pa = PendingIntent.getBroadcast(c, 105, new Intent(c, Notify.class).setAction(A_AYAT)
                    .putExtra("idx", ayIdx).putExtra("stage", ayStage).putExtra("at", tAy),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            if (tAy <= 0) am.cancel(pa);
            else setPi(am, tAy, pa);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void set(AlarmManager am, Context c, String action, int req, long at) {
        PendingIntent pi = PendingIntent.getBroadcast(c, req, new Intent(c, Notify.class).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (at <= 0) { am.cancel(pi); return; }
        setPi(am, at, pi);
    }

    private static void setPi(AlarmManager am, long at, PendingIntent pi) {
        boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    static AhibbaActivity.Person anniversaryOn(Context c, Planner pl, LocalDate d) {
        Hijri.HDate x = pl.hijri().of(d);
        for (AhibbaActivity.Person p : AhibbaActivity.all(c))
            if (p.hm == x.m && p.hd > 0 && pl.hijri().dayMatches(p.hd, x)) return p;
        return null;
    }

    // ---------------------------------------------------------------- الإشعارات
    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel a = new NotificationChannel(CH_DAILY, "دعاء اليوم والتذكيرات", NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(a);
        NotificationChannel b = new NotificationChannel(CH_ONGOING, "الصلاة القادمة (إشعار ثابت)", NotificationManager.IMPORTANCE_LOW);
        b.setShowBadge(false);
        nm.createNotificationChannel(b);
    }

    static void post(Context c, int id, String title, String text, Intent open, boolean ongoing) {
        channels(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        PendingIntent pi = PendingIntent.getActivity(c, id, open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, ongoing ? CH_ONGOING : CH_DAILY)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(!ongoing)
                .setOngoing(ongoing);
        try { nm.notify(id, b.build()); } catch (SecurityException ignored) { }
    }

    private static void postDua(Context c) throws Exception {
        int dow = LocalDate.now().getDayOfWeek().getValue() % 7; // الأحد = 0
        String id = DAY_DUA[dow];
        Content.Item it = Content.item(c, id);
        String title = it != null ? it.title : "دعاء اليوم";
        String first = "";
        for (Content.Block b : Content.blocks(c, id)) if (b.type == 'a') { first = b.text; break; }
        post(c, ID_DAILY_DUA, "🤲 " + title, first.isEmpty() ? "اضغط لقراءة دعاء اليوم" : first + " …",
                new Intent(c, ReaderActivity.class).putExtra("id", id), false);
    }

    private static void postAyah(Context c) throws Exception {
        List<Content.Surah> ss = Content.surahs(c);
        int total = 0;
        for (Content.Surah s : ss) total += s.ayahs;
        long day = LocalDate.now().toEpochDay();
        int idx = (int) ((day * 7919L) % total);
        for (Content.Surah s : ss) {
            if (idx < s.ayahs) {
                String[] ar = Content.surahAyat(c, s.n);
                String text = ar[idx];
                if (idx == 0 && s.n != 1 && s.n != 9 && text.contains("سْمِ")) {
                    String[] w = text.split(" ", 5);
                    if (w.length == 5) text = w[4];
                }
                post(c, ID_DAILY_AYAH, "📖 آية اليوم — سورة " + s.name + " " + (idx + 1), text,
                        new Intent(c, ReaderActivity.class).putExtra("surah", s.n).putExtra("ayah", idx + 1), false);
                return;
            }
            idx -= s.ayahs;
        }
    }

    private static void postAhibba(Context c) {
        if (!on(c, "n_ahibba")) return;
        Planner pl = Store.planner(c);
        LocalDate d = LocalDate.now();
        AhibbaActivity.Person p = anniversaryOn(c, pl, d);
        String title, text;
        if (p != null && java.time.LocalTime.now().getHour() < 12) {
            title = "🕊 ذكرى " + AhibbaActivity.label(p);
            text = "اليوم ذكرى وفاته — اقرأ له سورة الفاتحة وأهدِ له ثوابها";
        } else {
            title = "🕊 ليلة الجمعة";
            List<AhibbaActivity.Person> l = AhibbaActivity.all(c);
            StringBuilder b = new StringBuilder("أهدِ الفاتحة إلى ");
            for (int i = 0; i < Math.min(3, l.size()); i++) b.append(i > 0 ? "، " : "").append(l.get(i).name);
            if (l.size() > 3) b.append(" وغيرهم");
            text = b.toString();
        }
        post(c, ID_AHIBBA, title, text, new Intent(c, AhibbaActivity.class), false);
        sp(c).edit().putString("n_ahibbaDone", d.toString()).apply();
    }

    /** الإشعار الثابت: الصلاة القادمة مع عدّ تنازلي حيّ */
    static void refreshOngoing(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        if (!on(c, "n_ongoing")) { nm.cancel(ID_ONGOING); return; }
        channels(c);
        Planner pl = Store.planner(c);
        Config cfg = Store.get(c);
        long now = System.currentTimeMillis();
        String name = ""; long at = 0;
        for (int k = 0; k < 2 && at == 0; k++) {
            LocalDate d = LocalDate.now().plusDays(k);
            int[] tm = pl.dayTimes(d);
            for (int p : MosqueTvActivity.PRAYERS) {
                long t = pl.at(d, tm[p]);
                if (t > now) { at = t; name = PrayerCalc.NAMES[p]; break; }
            }
        }
        if (at == 0) return;
        PendingIntent pi = PendingIntent.getActivity(c, ID_ONGOING, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, CH_ONGOING)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(name + " " + Ui.time(at, cfg.use24h))
                .setContentText(pl.hijri().of(LocalDate.now()) + " — " + cfg.city)
                .setWhen(at)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi);
        try { nm.notify(ID_ONGOING, b.build()); } catch (SecurityException ignored) { }
    }
}
