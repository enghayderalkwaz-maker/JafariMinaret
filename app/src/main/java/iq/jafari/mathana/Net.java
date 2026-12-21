package iq.jafari.mathana;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import iq.jafari.mathana.core.HijriSync;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Planner;
import iq.jafari.mathana.core.PrayerCalc;

/**
 * كل ما يخص الإنترنت. اختياري بالكامل: إن لم يتوفر الاتصال يعمل التطبيق بما لديه.
 * يجب استدعاء هذه الدوال من خيط خلفي (ليس خيط الواجهة).
 */
public final class Net {
    private Net() {}

    public static String get(String link) throws Exception {
        URL u = new URL(link);
        for (int i = 0; i < 6; i++) {
            HttpURLConnection con = (HttpURLConnection) u.openConnection();
            con.setInstanceFollowRedirects(false);
            con.setConnectTimeout(15000);
            con.setReadTimeout(20000);
            con.setUseCaches(false);
            con.setRequestProperty("User-Agent", "JafariMinaret/1.0 (Android)");
            con.setRequestProperty("Cache-Control", "no-cache");
            int code = con.getResponseCode();
            if (code >= 300 && code < 400) {
                u = new URL(u, con.getHeaderField("Location"));
                con.disconnect();
                continue;
            }
            if (code != 200) { con.disconnect(); throw new Exception("HTTP " + code); }
            try (InputStream in = con.getInputStream()) {
                return Store.readAll(in);
            } finally {
                con.disconnect();
            }
        }
        throw new Exception("تحويلات كثيرة");
    }

    // ---------------------------------------------------------------- الموقع التقريبي من عنوان الإنترنت
    /** @return {lat, lng, city} أو null. دقته على مستوى المدينة وقد يُظهر مدينة مزوّد الخدمة. */
    public static Object[] ipLocation() {
        try {
            JSONObject j = new JSONObject(get("https://ipwho.is/?lang=ar"));
            if (j.optBoolean("success", false))
                return new Object[]{j.optDouble("latitude", 0), j.optDouble("longitude", 0), j.optString("city", "")};
        } catch (Exception ignored) { }
        try {
            JSONObject j = new JSONObject(get("https://ipapi.co/json/"));
            if (j.has("latitude") && !j.optBoolean("error", false))
                return new Object[]{j.optDouble("latitude", 0), j.optDouble("longitude", 0), j.optString("city", "")};
        } catch (Exception ignored) { }
        return null;
    }

    // ---------------------------------------------------------------- التحقق من المواقيت
    public static final class TimesCheck {
        public int[] ours = new int[PrayerCalc.COUNT];
        public int[] theirs = new int[PrayerCalc.COUNT];
        public boolean[] has = new boolean[PrayerCalc.COUNT];
        public String zone = "";
        public boolean zoneMismatch;
    }

    /**
     * يقارن مواقيت التطبيق بخدمة AlAdhan بنفس الزوايا الجعفرية (فجر/مغرب/عشاء) ومنتصف الليل الجعفري.
     * الفائدة: كشف خطأ الإحداثيات أو المنطقة الزمنية للهاتف.
     */
    public static TimesCheck checkTimes(Context ctx) throws Exception {
        Config c = Store.get(ctx);
        Planner pl = Store.planner(ctx);
        LocalDate d = LocalDate.now();
        iq.jafari.mathana.core.CalcMethod m = c.calcMethod();
        String mg = m.maghribByAngle ? num(m.maghribAngle) : m.maghribMinutes + "%20min";
        String is = m.ishaMinutes > 0 ? m.ishaMinutes + "%20min" : num(m.ishaAngle);
        String url = String.format(Locale.US,
                "https://api.aladhan.com/v1/timings/%02d-%02d-%d?latitude=%.5f&longitude=%.5f&method=99&methodSettings=%s,%s,%s&midnightMode=%d&school=%d",
                d.getDayOfMonth(), d.getMonthValue(), d.getYear(), c.lat, c.lng, num(m.fajrAngle), mg, is,
                m.jafariMidnight ? 1 : 0, c.asrFactor == 2 ? 1 : 0);
        JSONObject data = new JSONObject(get(url)).getJSONObject("data");
        JSONObject t = data.getJSONObject("timings");
        String[] names = {"Fajr", "Sunrise", "Dhuhr", "Asr", "Sunset", "Maghrib", "Isha", "Midnight"};
        TimesCheck r = new TimesCheck();
        int[] ours = pl.dayTimes(d);
        for (int k = 0; k < names.length; k++) {
            r.ours[k] = ours[k] - c.offsets[k]; // المقارنة بالحساب الخام قبل الاحتياط اليدوي
            String s = t.optString(names[k], "");
            if (s.length() >= 5) {
                int mins = Integer.parseInt(s.substring(0, 2)) * 60 + Integer.parseInt(s.substring(3, 5));
                if (k == PrayerCalc.MIDNIGHT && mins < 12 * 60) mins += 1440;
                r.theirs[k] = mins;
                r.has[k] = true;
            }
        }
        JSONObject meta = data.optJSONObject("meta");
        if (meta != null) {
            r.zone = meta.optString("timezone", "");
            try {
                ZoneId z = ZoneId.of(r.zone);
                long now = System.currentTimeMillis();
                java.time.Instant in = java.time.Instant.ofEpochMilli(now);
                r.zoneMismatch = !z.getRules().getOffset(in).equals(ZoneId.systemDefault().getRules().getOffset(in));
            } catch (Exception ignored) { }
        }
        return r;
    }

    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    // ---------------------------------------------------------------- مزامنة بدايات الأشهر
    /** فهرس الأصوات (catalog.json) من نفس مستودع ملف التقويم */
    public static String catalogUrl(Config c) {
        String h = hijriUrl(c);
        if (h == null || h.isEmpty()) return "";
        int i = h.lastIndexOf('/');
        return i > 0 ? h.substring(0, i + 1) + "catalog.json" : "";
    }

    public static String syncCatalog(Context ctx) {
        String url = catalogUrl(Store.get(ctx));
        if (url.isEmpty()) return "لا يوجد رابط للفهرس";
        try {
            String json = get(url + "?t=" + System.currentTimeMillis() / 60000);
            Content.saveCatalog(ctx.getApplicationContext(), json);
            return "تم تحديث فهرس الأصوات";
        } catch (Exception e) {
            return "تعذّر تحديث فهرس الأصوات: " + e.getMessage();
        }
    }

    public static String hijriUrl(Config c) {
        if (c.hijriUrl != null && !c.hijriUrl.trim().isEmpty()) return c.hijriUrl.trim();
        return BuildConfig.HIJRI_URL;
    }

    /**
     * يجلب ملف بدايات الأشهر ويطبّقه (على خيط الواجهة لتجنّب التعارض)، ثم يحفظ ويعيد الجدولة.
     * @return رسالة نتيجة بالعربية
     */
    public static String syncHijri(Context ctx) {
        Context app = ctx.getApplicationContext();
        Config c = Store.get(app);
        String url = hijriUrl(c);
        if (url == null || url.isEmpty()) return "لم يُحدَّد رابط ملف التقويم.";
        try {
            JSONObject j;
            Exception fileErr = null;
            try { j = new JSONObject(get(url + (url.contains("?") ? "&" : "?") + "t=" + System.currentTimeMillis() / 60000)); }
            catch (Exception fe) { j = new JSONObject(); fileErr = fe; }
            JSONObject months = j.optJSONObject("months");
            Map<String, String> map = new TreeMap<>();
            if (months != null) {
                Iterator<String> it = months.keys();
                while (it.hasNext()) { String k = it.next(); map.put(k, months.optString(k, "")); }
            }
            // إعلانات المشرف الفورية (من بيان مكتب المرجع) لها الأولوية على الملف
            Map<String, String> live = HijriLive.fetch(app);
            if (fileErr != null && live.isEmpty()) throw fileErr;
            map.putAll(live);
            final int[] changed = {0};
            CountDownLatch latch = new CountDownLatch(1);
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    changed[0] = HijriSync.apply(Store.get(app), map);
                    if (changed[0] > 0) Store.save(app);
                } finally {
                    latch.countDown();
                }
            });
            latch.await(10, TimeUnit.SECONDS);
            String msg = j.optString("message", "");
            Store.state(app).edit()
                    .putLong("lastSync", System.currentTimeMillis())
                    .putString("syncMsg", msg)
                    .putString("syncUpdated", j.optString("updated", ""))
                    .apply();
            String res = changed[0] > 0 ? "تم تحديث بداية " + changed[0] + " شهر حسب الرؤية." : "التقويم محدَّث، لا تغييرات جديدة.";
            return msg.isEmpty() ? res : res + "\n" + msg;
        } catch (Exception e) {
            return "تعذّرت المزامنة: " + e.getMessage();
        }
    }
}
