package iq.jafari.mathana;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * أسماء الإهداء العامة: يكتبها مشرف التطبيق مرة واحدة (/gded في القاعدة، سطر لكل اسم)،
 * فتظهر أولاً في إهداء كل الختمات: ختمات الجوامع المشتركة والمحلية والختمة الجماعية وشاشات الجوامع.
 */
final class GlobalDeds {
    private GlobalDeds() { }

    private static volatile List<String> cache;

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("gded", Context.MODE_PRIVATE); }

    static List<String> parse(String s) {
        List<String> l = new ArrayList<>();
        if (s == null) return l;
        for (String x : s.split("\n")) { x = x.replaceAll("\\s+", " ").trim(); if (!x.isEmpty()) l.add(x); }
        return l;
    }

    /** الأسماء المحفوظة على الهاتف (تتحدّث من الإنترنت بـ refresh) */
    static List<String> get(Context c) {
        List<String> l = cache;
        if (l == null) { l = Collections.unmodifiableList(parse(sp(c).getString("text", ""))); cache = l; }
        return l;
    }

    /** للأماكن التي لا يتوفر فيها Context: آخر ما حُمّل في هذه الجلسة */
    static List<String> cached() { List<String> l = cache; return l == null ? Collections.emptyList() : l; }

    /** الأسماء العامة أولاً ثم أسماء هذه الختمة (دون تكرار) */
    static List<String> with(Context c, List<String> local) { return merge(get(c), local); }

    static List<String> merge(List<String> global, List<String> local) {
        List<String> out = new ArrayList<>(global);
        for (String x : local) if (!out.contains(x)) out.add(x);
        return out;
    }

    /** جلب الأسماء إن مضت ساعة على آخر جلب (لتقليل الطلبات). @return true إن تغيّرت */
    static boolean refreshIfStale(Context c) {
        long at = sp(c).getLong("at", 0);
        if (System.currentTimeMillis() - at < 3600_000L) { get(c); return false; }
        sp(c).edit().putLong("at", System.currentTimeMillis()).apply();
        return refresh(c);
    }

    /** جلب الأسماء من القاعدة. @return true إن تغيّرت */
    static boolean refresh(Context c) {
        String db = Counter.db(c);
        if (db.isEmpty()) return false;
        try {
            String s = Net.get(db + "/gded.json").trim();
            String txt = s.isEmpty() || "null".equals(s) ? "" : new JSONObject("{\"v\":" + s + "}").optString("v", "");
            if (txt.equals(sp(c).getString("text", ""))) { get(c); return false; }
            sp(c).edit().putString("text", txt).apply();
            cache = Collections.unmodifiableList(parse(txt));
            return true;
        } catch (Exception e) {
            get(c);
            return false;
        }
    }

    /** المشرف: حفظ الأسماء لكل المستخدمين. @return null عند النجاح أو رسالة خطأ */
    static String save(Context c, List<String> names) {
        String txt = String.join("\n", names);
        if (txt.length() > 3000) return "الأسماء طويلة جداً (الحد ٣٠٠٠ حرف).";
        try {
            HttpURLConnection con = (HttpURLConnection) new URL(Counter.db(c) + "/gded.json?auth=" + Admin.token(c)).openConnection();
            con.setRequestMethod(txt.isEmpty() ? "DELETE" : "PUT");
            con.setConnectTimeout(15000);
            con.setReadTimeout(20000);
            if (!txt.isEmpty()) {
                con.setDoOutput(true);
                con.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream o = con.getOutputStream()) { o.write(JSONObject.quote(txt).getBytes(StandardCharsets.UTF_8)); }
            }
            int code = con.getResponseCode();
            con.disconnect();
            if (code != 200) return code == 401 || code == 403
                    ? "رفضت القاعدة الحفظ. تأكد أن قواعد Firebase محدّثة (مسار gded) وأنك مسجّل كمشرف." : "خطأ " + code;
            sp(c).edit().putString("text", txt).apply();
            cache = Collections.unmodifiableList(parse(txt));
            return null;
        } catch (Exception e) {
            return "notadmin".equals(e.getMessage()) ? "سجّل دخول المشرف أولاً." : "تعذّر الاتصال. تحقق من الإنترنت.";
        }
    }
}
