package iq.jafari.mathana;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * عدّاد التنصيبات العام (يظهر للجميع في نهاية «الضبط»).
 * - رابط قاعدة Firebase Realtime Database يُقرأ من app-config.json في مستودع GitHub نفسه
 *   (بجانب hijri.json)، فيمكن ضبطه أو تغييره دون إصدار جديد. إن كان فارغاً يختفي الحقل.
 * - عند أول فتح بعد التنصيب يرسل الجهاز إشارة واحدة مجهولة: زيادة العدد ١ (ServerValue.increment).
 *   لا يُرسل أي معرّف أو معلومة شخصية.
 * - القراءة: GET stats/installs.json ويُضاف إليه رقم ابتدائي اختياري "base".
 */
final class Counter {
    private Counter() {}

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("counter", Context.MODE_PRIVATE); }

    static String configUrl(Context c) {
        String h = Net.hijriUrl(Store.get(c));
        if (h == null || h.isEmpty()) return "";
        int i = h.lastIndexOf('/');
        return i > 0 ? h.substring(0, i + 1) + "app-config.json" : "";
    }

    /** يجلب الإعداد مرة كل ٦ ساعات على الأكثر، أو كل ٥ دقائق ما دام مفتاح apiKey ناقصاً */
    static void refreshConfig(Context c) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) return; // لا شبكة على خيط الواجهة
        long age = System.currentTimeMillis() - sp(c).getLong("cfgAt", 0);
        boolean hasKey = !sp(c).getString("apiKey", "").isEmpty();
        if (sp(c).contains("db") && age < (hasKey ? 6 * 3600_000L : 5 * 60_000L)) return;
        String u = configUrl(c);
        if (u.isEmpty()) return;
        try {
            JSONObject j = new JSONObject(Net.get(u + "?t=" + System.currentTimeMillis() / 600000));
            String db = j.optString("counterUrl", "").trim();
            while (db.endsWith("/")) db = db.substring(0, db.length() - 1);
            sp(c).edit().putString("db", db).putString("apiKey", j.optString("apiKey", "").trim()).putString("istifta", j.optString("istiftaWhatsapp", "").trim()).putLong("base", j.optLong("counterBase", 0)).putLong("cfgAt", System.currentTimeMillis()).apply();
        } catch (Exception ignored) { }
    }

    /** رابط قاعدة Firebase (فارغ إن لم تُضبط) */
    static String db(Context c) { return sp(c).getString("db", ""); }

    /** مفتاح Web API لـ Firebase (لدخول المشرف) */
    static String apiKey(Context c) { return sp(c).getString("apiKey", ""); }

    /** رقم واتساب قسم الاستفتاءات (فارغ = الإرسال عبر الموقع الرسمي) */
    static String istiftaPhone(Context c) { return sp(c).getString("istifta", ""); }

    static boolean enabled(Context c) { return !sp(c).getString("db", "").isEmpty(); }

    /** يسجّل هذا التنصيب مرة واحدة فقط (يُستدعى على خيط خلفي) */
    static void registerOnce(Context c) {
        refreshConfig(c);
        if (sp(c).getBoolean("registered", false) || !enabled(c)) return;
        try {
            HttpURLConnection con = (HttpURLConnection) new URL(sp(c).getString("db", "") + "/stats/installs.json").openConnection();
            con.setRequestMethod("PUT");
            con.setDoOutput(true);
            con.setConnectTimeout(15000);
            con.setReadTimeout(20000);
            con.setRequestProperty("Content-Type", "application/json");
            try (OutputStream o = con.getOutputStream()) { o.write("{\".sv\":{\"increment\":1}}".getBytes(StandardCharsets.UTF_8)); }
            int code = con.getResponseCode();
            con.disconnect();
            if (code == 200) sp(c).edit().putBoolean("registered", true).apply();
        } catch (Exception ignored) { }
    }

    /** العدد الحالي، أو -1 إن تعذّر (يُستدعى على خيط خلفي) */
    static long read(Context c) {
        refreshConfig(c);
        if (!enabled(c)) return -1;
        try {
            String s = Net.get(sp(c).getString("db", "") + "/stats/installs.json").trim();
            long n = "null".equals(s) ? 0 : Long.parseLong(s.replaceAll("[^0-9]", ""));
            long v = n + sp(c).getLong("base", 0);
            sp(c).edit().putLong("last", v).apply();
            return v;
        } catch (Exception e) { return -1; }
    }

    static long lastKnown(Context c) { return sp(c).getLong("last", -1); }
}
