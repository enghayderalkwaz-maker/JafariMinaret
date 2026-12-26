package iq.jafari.mathana;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * دخول المشرف (Firebase Authentication عبر REST، بلا مكتبات).
 * - المشرف حساب بريد/كلمة سر يُنشأ من Firebase Console، ومعرّفه (UID) مسجّل في /admins/UID = true.
 * - اسم المستخدم بلا @ يُكمَّل تلقائياً بـ DOMAIN (مثلاً admin ← admin@jafari-minaret.app).
 * - مفتاح Web API يُقرأ من app-config.json (الحقل apiKey) — ليس سراً، والحماية في قواعد القاعدة.
 * يجب استدعاء الدوال الشبكية من خيط خلفي.
 */
final class Admin {
    private Admin() {}

    static final String DOMAIN = "@jafari-minaret.app";

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("admin", Context.MODE_PRIVATE); }

    static boolean loggedIn(Context c) { return sp(c).getBoolean("ok", false); }

    static void logout(Context c) { sp(c).edit().clear().apply(); }

    /** معرّف حساب المشرف */
    static String uid(Context c) { return sp(c).getString("uid", ""); }

    private static JSONObject post(String url, String body, String type) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setRequestMethod("POST");
        con.setConnectTimeout(15000);
        con.setReadTimeout(20000);
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", type);
        try (OutputStream o = con.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
        int code = con.getResponseCode();
        String s = "";
        try (InputStream in = code < 400 ? con.getInputStream() : con.getErrorStream()) { if (in != null) s = Store.readAll(in); }
        con.disconnect();
        JSONObject j = s.isEmpty() ? new JSONObject() : new JSONObject(s);
        if (code != 200) {
            String m = j.optJSONObject("error") != null ? j.getJSONObject("error").optString("message") : "HTTP " + code;
            throw new Exception(m);
        }
        return j;
    }

    /** @return null عند النجاح، أو رسالة خطأ بالعربي */
    static String login(Context c, String user, String password) {
        Counter.refreshConfig(c);
        String key = Counter.apiKey(c), db = Counter.db(c);
        if (key.isEmpty() || db.isEmpty()) return "دخول المشرف غير مهيأ بعد (مفتاح apiKey غير موجود في app-config.json).";
        String email = user.trim().toLowerCase();
        if (!email.contains("@")) email += DOMAIN;
        try {
            JSONObject j = post("https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=" + key,
                    new JSONObject().put("email", email).put("password", password).put("returnSecureToken", true).toString(),
                    "application/json; charset=utf-8");
            String uid = j.optString("localId"), tok = j.optString("idToken");
            String isAdmin = Net.get(db + "/admins/" + uid + ".json?auth=" + tok).trim();
            if (!"true".equals(isAdmin)) return "هذا الحساب ليس مشرفاً.";
            sp(c).edit().putBoolean("ok", true).putString("uid", uid).putString("tok", tok)
                    .putString("rt", j.optString("refreshToken"))
                    .putLong("exp", System.currentTimeMillis() + (j.optLong("expiresIn", 3600) - 120) * 1000L).apply();
            return null;
        } catch (Exception e) {
            String m = String.valueOf(e.getMessage());
            if (m.contains("INVALID") || m.contains("EMAIL_NOT_FOUND") || m.contains("PASSWORD")) return "اسم المستخدم أو الرقم السري غير صحيح.";
            if (m.contains("TOO_MANY")) return "محاولات كثيرة. انتظر قليلاً ثم حاول.";
            return "تعذّر الاتصال. تحقق من الإنترنت.";
        }
    }

    /** رمز صالح للدخول (يُجدَّد تلقائياً كل ساعة) */
    static String token(Context c) throws Exception {
        if (!loggedIn(c)) throw new Exception("notadmin");
        if (System.currentTimeMillis() < sp(c).getLong("exp", 0)) return sp(c).getString("tok", "");
        JSONObject j = post("https://securetoken.googleapis.com/v1/token?key=" + Counter.apiKey(c),
                "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(sp(c).getString("rt", ""), "UTF-8"),
                "application/x-www-form-urlencoded");
        String tok = j.optString("id_token");
        sp(c).edit().putString("tok", tok).putString("rt", j.optString("refresh_token", sp(c).getString("rt", "")))
                .putLong("exp", System.currentTimeMillis() + (j.optLong("expires_in", 3600) - 120) * 1000L).apply();
        return tok;
    }

    /** مسح البلاغات عن هدف (بعد حذفه أو قرار إبقائه) */
    static boolean clearReports(Context c, String target) throws Exception {
        return delete(c, "/gkr/" + target);
    }

    /** حذف أي مسار في القاعدة بصلاحية المشرف (مثل إعلان جامع) */
    static boolean deletePath(Context c, String path) throws Exception { return delete(c, path); }

    private static boolean delete(Context c, String path) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(Counter.db(c) + path + ".json?auth=" + token(c)).openConnection();
        con.setRequestMethod("DELETE");
        con.setConnectTimeout(15000);
        con.setReadTimeout(20000);
        int code = con.getResponseCode();
        con.disconnect();
        return code == 200;
    }

    /** حذف اسم مرحوم من القائمة العامة */
    static boolean deleteName(Context c, String key) throws Exception {
        String url = Counter.db(c) + "/gkn/" + key + ".json?auth=" + token(c);
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setRequestMethod("DELETE");
        con.setConnectTimeout(15000);
        con.setReadTimeout(20000);
        int code = con.getResponseCode();
        con.disconnect();
        return code == 200;
    }
}
