package iq.jafari.mathana;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * إعلانات الجوامع:
 * - مسؤول الجامع يسجّل جامعه فيحصل على رمز من ٦ أرقام، وينشر إعلانات (فاتحة، مجلس، تغيير موعد…).
 *   هويته حساب Firebase مجهول (Anonymous) يُنشأ على هاتفه تلقائياً، بلا بريد ولا رقم.
 * - المصلّي يتابع الجامع بالرمز، فيفحص التطبيق الإعلانات الجديدة كل ١٥ دقيقة تقريباً عند توفر الإنترنت ويُظهر إشعاراً.
 * القاعدة: /mosques/{code} = {name, city, owner, t}   /ann/{code}/{pushId} = {txt, t}
 * وهو أيضاً JobService للفحص الدوري في الخلفية.
 */
public class MosqueNews extends JobService {
    private static final int JOB_ID = 43;
    /** الفحص الدوري: ١٥ دقيقة، وهي أقل مدة يسمح بها أندرويد */
    static final long PERIOD = 15 * 60 * 1000L;

    static SharedPreferences sp(Context c) { return c.getSharedPreferences("mnews", Context.MODE_PRIVATE); }

    private static String db(Context c) { Counter.refreshConfig(c); return Counter.db(c); }

    // ================================================================ الشبكة
    static final class Resp { int code; String body = ""; }

    static Resp http(String method, String url, String body) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        if ("PATCH".equals(method)) {
            // HttpURLConnection لا يدعم PATCH؛ وFirebase يقبله عبر هذا الترويس
            con.setRequestMethod("POST");
            con.setRequestProperty("X-HTTP-Method-Override", "PATCH");
        } else con.setRequestMethod(method);
        con.setConnectTimeout(15000);
        con.setReadTimeout(20000);
        con.setUseCaches(false);
        if (body != null) {
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream o = con.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
        }
        Resp r = new Resp();
        r.code = con.getResponseCode();
        try (InputStream in = r.code < 400 ? con.getInputStream() : con.getErrorStream()) { if (in != null) r.body = Store.readAll(in); }
        catch (Exception ignored) { }
        con.disconnect();
        return r;
    }

    // ---------------------------------------------------------------- هوية مسؤول الجامع (حساب مجهول)
    static String token(Context c) throws Exception {
        Counter.refreshConfig(c);
        String key = Counter.apiKey(c);
        if (key.isEmpty()) throw new Exception("noconfig");
        SharedPreferences p = sp(c);
        if (!p.getString("rt", "").isEmpty() && System.currentTimeMillis() < p.getLong("exp", 0)) return p.getString("tok", "");
        JSONObject j;
        if (p.getString("rt", "").isEmpty()) {
            Resp r = http("POST", "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=" + key, "{\"returnSecureToken\":true}");
            if (r.code != 200) throw new Exception("auth " + r.code);
            j = new JSONObject(r.body);
            p.edit().putString("uid", j.optString("localId")).putString("rt", j.optString("refreshToken")).apply();
            p.edit().putString("tok", j.optString("idToken")).putLong("exp", System.currentTimeMillis() + (j.optLong("expiresIn", 3600) - 120) * 1000L).apply();
            return j.optString("idToken");
        }
        HttpURLConnection con = (HttpURLConnection) new URL("https://securetoken.googleapis.com/v1/token?key=" + key).openConnection();
        con.setRequestMethod("POST");
        con.setDoOutput(true);
        con.setConnectTimeout(15000);
        con.setReadTimeout(20000);
        con.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        try (OutputStream o = con.getOutputStream()) {
            o.write(("grant_type=refresh_token&refresh_token=" + URLEncoder.encode(p.getString("rt", ""), "UTF-8")).getBytes(StandardCharsets.UTF_8));
        }
        int code = con.getResponseCode();
        String s;
        try (InputStream in = code < 400 ? con.getInputStream() : con.getErrorStream()) { s = Store.readAll(in); }
        con.disconnect();
        if (code != 200) throw new Exception("refresh " + code);
        j = new JSONObject(s);
        p.edit().putString("tok", j.optString("id_token")).putString("rt", j.optString("refresh_token", p.getString("rt", "")))
                .putLong("exp", System.currentTimeMillis() + (j.optLong("expires_in", 3600) - 120) * 1000L).apply();
        return j.optString("id_token");
    }

    static String myCode(Context c) { return sp(c).getString("my", ""); }

    /** تسجيل جامع جديد. @return الرمز، أو يرمي استثناءً */
    static String register(Context c, String name, String city) throws Exception {
        String tok = token(c), uid = sp(c).getString("uid", "");
        SecureRandom rnd = new SecureRandom();
        for (int i = 0; i < 8; i++) {
            String code = String.valueOf(100000 + rnd.nextInt(900000));
            Resp ex = http("GET", db(c) + "/mosques/" + code + ".json", null);
            if (ex.code == 200 && !"null".equals(ex.body.trim())) continue; // مستعمل
            String body = new JSONObject().put("name", name).put("city", city).put("owner", uid)
                    .put("t", new JSONObject().put(".sv", "timestamp")).toString();
            Resp w = http("PUT", db(c) + "/mosques/" + code + ".json?auth=" + tok, body);
            if (w.code == 200) {
                sp(c).edit().putString("my", code).apply();
                follow(c, code);
                try { makeRecoveryKey(c); } catch (Exception ignored) { } // يمكن إنشاؤه لاحقاً من شاشة الجامع
                return code;
            }
            if (w.code != 401 && w.code != 403) throw new Exception("HTTP " + w.code);
        }
        throw new Exception("busy");
    }

    // ---------------------------------------------------------------- رمز الاسترجاع
    private static final String KEY_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // بلا أحرف متشابهة (O/0, I/1)

    static String recoveryKey(Context c) { return sp(c).getString("rk", ""); }

    /** يُظهر الرمز بشكل مقروء: XXXXX-XXXXX */
    static String pretty(String k) { return k.length() == 10 ? k.substring(0, 5) + "-" + k.substring(5) : k; }

    /** إنشاء رمز استرجاع سري للجامع (مرة واحدة). يُحفظ في /mkeys/{code} ولا يقرؤه أحد */
    static String makeRecoveryKey(Context c) throws Exception {
        String code = myCode(c);
        if (code.isEmpty()) throw new Exception("nomosque");
        if (!recoveryKey(c).isEmpty()) return recoveryKey(c);
        SecureRandom rnd = new SecureRandom();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 10; i++) b.append(KEY_CHARS.charAt(rnd.nextInt(KEY_CHARS.length())));
        String key = b.toString();
        Resp w = http("PUT", db(c) + "/mkeys/" + code + ".json?auth=" + token(c), JSONObject.quote(key));
        if (w.code != 200) throw new Exception(w.code == 401 || w.code == 403 ? "exists" : "HTTP " + w.code);
        sp(c).edit().putString("rk", key).apply();
        return key;
    }

    /** نقل الجامع إلى هذا الهاتف برمز الجامع ورمز الاسترجاع. @return null عند النجاح، أو رسالة خطأ */
    static String recover(Context c, String code, String keyIn) {
        String key = keyIn.toUpperCase(java.util.Locale.US).replaceAll("[^A-Z0-9]", "");
        if (!code.matches("\\d{6}") || key.length() != 10) return "تأكد من رمز الجامع (٦ أرقام) ورمز الاسترجاع (١٠ أحرف).";
        try {
            Mosque m = mosque(c, code);
            if (m == null) return "لا يوجد جامع بهذا الرمز.";
            String tok = token(c), uid = sp(c).getString("uid", "");
            // ١) إثبات معرفة الرمز: القواعد لا تقبل الكتابة إلا إن طابق الرمز المحفوظ
            Resp claim = http("PUT", db(c) + "/mclaim/" + code + "/" + uid + ".json?auth=" + tok, JSONObject.quote(key));
            if (claim.code == 401 || claim.code == 403) return "رمز الاسترجاع غير صحيح.";
            if (claim.code != 200) return "تعذّر الاتصال. حاول مرة أخرى.";
            // ٢) نقل ملكية الجامع إلى هذا الهاتف
            Resp cur = http("GET", db(c) + "/mosques/" + code + ".json", null);
            JSONObject j = new JSONObject(cur.body);
            j.put("owner", uid);
            Resp w = http("PUT", db(c) + "/mosques/" + code + ".json?auth=" + tok, j.toString());
            if (w.code != 200) return "تعذّر نقل الجامع. حاول مرة أخرى.";
            sp(c).edit().putString("my", code).putString("rk", key).putString("name_" + code, m.name).apply();
            follow(c, code);
            return null;
        } catch (Exception e) {
            return "noconfig".equals(e.getMessage()) ? "الخدمة غير مهيأة بعد." : "تعذّر الاتصال. تحقق من الإنترنت.";
        }
    }

    static boolean publish(Context c, String text) throws Exception {
        String code = myCode(c);
        String body = new JSONObject().put("txt", text).put("t", new JSONObject().put(".sv", "timestamp")).toString();
        return http("POST", db(c) + "/ann/" + code + ".json?auth=" + token(c), body).code == 200;
    }

    static boolean deleteOwn(Context c, String id) throws Exception {
        return http("DELETE", db(c) + "/ann/" + myCode(c) + "/" + id + ".json?auth=" + token(c), null).code == 200;
    }

    // ---------------------------------------------------------------- المتابعة
    static List<String> followed(Context c) {
        List<String> l = new ArrayList<>();
        try { JSONArray a = new JSONArray(sp(c).getString("follow", "[]")); for (int i = 0; i < a.length(); i++) l.add(a.getString(i)); }
        catch (Exception ignored) { }
        return l;
    }

    static void follow(Context c, String code) {
        List<String> l = followed(c);
        if (!l.contains(code)) l.add(code);
        sp(c).edit().putString("follow", new JSONArray(l).toString()).putLong("seen_" + code, System.currentTimeMillis()).apply();
        schedule(c);
    }

    static void unfollow(Context c, String code) {
        List<String> l = followed(c);
        l.remove(code);
        sp(c).edit().putString("follow", new JSONArray(l).toString()).apply();
    }

    static final class Mosque { String code = "", name = "", city = ""; }
    static final class Ann { String code = "", id = "", txt = ""; long t; int[] rc = new int[REACTIONS.length]; boolean[] mine = new boolean[REACTIONS.length]; }

    /** عبارات الرد الثابتة على الإعلانات */
    static final String[] REACTIONS = {"🤲 تقبّل الله", "🌹 رحم الله والديك", "✋ سأحضر إن شاء الله", "💚 جزاك الله خيراً"};

    /** يملأ عدد كل رد، وردودي أنا: /annr/{code}/{annId}/{رقم الرد}/{معرّف الجهاز} = true */
    static void loadReactions(Context c, String code, List<Ann> l) {
        try {
            Resp r = http("GET", db(c) + "/annr/" + code + ".json", null);
            if (r.code != 200 || "null".equals(r.body.trim())) return;
            parseReactions(new JSONObject(r.body), GlobalKhatmaActivity.me(c), l);
        } catch (Exception ignored) { }
    }

    /** يملأ العدد وردودي من بيانات /annr/{code} */
    static void parseReactions(JSONObject j, String me, List<Ann> l) {
        for (Ann a : l) {
                // تنبيه: مفاتيح الردود أرقام (0..3)، فـ Firebase يعيدها أحياناً مصفوفة [..] لا كائناً {..}
                Object x = j.opt(a.id);
                for (int i = 0; i < REACTIONS.length; i++) {
                    Object w = x instanceof JSONObject ? ((JSONObject) x).opt(String.valueOf(i))
                            : x instanceof org.json.JSONArray ? ((org.json.JSONArray) x).opt(i) : null;
                    if (!(w instanceof JSONObject)) continue;
                    JSONObject who = (JSONObject) w;
                    a.rc[i] = who.length();
                    a.mine[i] = who.has(me);
                }
        }
    }

    /** إضافة ردّي أو إلغاؤه */
    static boolean react(Context c, Ann a, int i, boolean on) throws Exception {
        String url = db(c) + "/annr/" + a.code + "/" + a.id + "/" + i + "/" + GlobalKhatmaActivity.me(c) + ".json";
        return http(on ? "PUT" : "DELETE", url, on ? "true" : null).code == 200;
    }

    /** ملخص الردود التي وصلت فعلاً (لمسؤول الجامع): "🤲 تقبّل الله ٣ · ✋ سأحضر ١" أو "" */
    static String summary(Ann a) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < REACTIONS.length; i++) if (a.rc[i] > 0) {
            if (b.length() > 0) b.append("  ·  ");
            b.append(REACTIONS[i]).append(" ").append(MosqueTvActivity.ar(String.valueOf(a.rc[i])));
        }
        return b.toString();
    }

    /** معلومات الجامع، أو null إن لم يوجد */
    static Mosque mosque(Context c, String code) throws Exception {
        Resp r = http("GET", db(c) + "/mosques/" + code + ".json", null);
        if (r.code != 200) throw new Exception("HTTP " + r.code);
        if ("null".equals(r.body.trim())) return null;
        JSONObject j = new JSONObject(r.body);
        Mosque m = new Mosque();
        m.code = code; m.name = j.optString("name"); m.city = j.optString("city");
        sp(c).edit().putString("name_" + code, m.name).apply();
        return m;
    }

    static String cachedName(Context c, String code) { return sp(c).getString("name_" + code, "جامع " + code); }

    /** آخر الإعلانات (الأحدث أولاً) */
    static List<Ann> anns(Context c, String code, int max) throws Exception {
        Resp r = http("GET", db(c) + "/ann/" + code + ".json?orderBy=%22t%22&limitToLast=" + max, null);
        List<Ann> out = new ArrayList<>();
        if (r.code != 200 || "null".equals(r.body.trim())) return out;
        JSONObject j = new JSONObject(r.body);
        for (Iterator<String> it = j.keys(); it.hasNext(); ) {
            String k = it.next();
            JSONObject e = j.optJSONObject(k);
            if (e == null) continue;
            Ann a = new Ann();
            a.code = code; a.id = k; a.txt = e.optString("txt"); a.t = e.optLong("t");
            out.add(a);
        }
        Collections.sort(out, (a, b) -> Long.compare(b.t, a.t));
        loadReactions(c, code, out);
        return out;
    }

    static void markSeen(Context c, String code) { sp(c).edit().putLong("seen_" + code, System.currentTimeMillis()).apply(); }

    // ---------------------------------------------------------------- الفحص الدوري والإشعار
    static void poll(Context c) {
        if (!Notify.on(c, "n_mnews")) return;
        pollMyReplies(c);
        for (String code : followed(c)) {
            try {
                long seen = sp(c).getLong("seen_" + code, 0);
                List<Ann> l = anns(c, code, 5);
                List<Ann> fresh = new ArrayList<>();
                for (Ann a : l) if (a.t > seen && !code.equals(myCode(c))) fresh.add(a);
                if (fresh.isEmpty()) continue;
                String name = cachedName(c, code);
                String text = fresh.get(0).txt + (fresh.size() > 1 ? "\n(+" + (fresh.size() - 1) + " إعلانات أخرى)" : "");
                Notify.post(c, 600 + Math.abs(code.hashCode() % 300), "📢 " + name, text,
                        new Intent(c, MosqueNewsActivity.class), false);
                sp(c).edit().putLong("seen_" + code, fresh.get(0).t).apply();
            } catch (Exception ignored) { }
        }
    }

    /** لمسؤول الجامع: إشعار عند وصول ردود جديدة من المصلين على إعلاناته */
    static void pollMyReplies(Context c) {
        String code = myCode(c);
        if (code.isEmpty()) return;
        try {
            List<Ann> l = anns(c, code, 5);
            int total = 0;
            for (Ann a : l) for (int n : a.rc) total += n;
            int seen = sp(c).getInt("rcSeen_" + code, -1);
            sp(c).edit().putInt("rcSeen_" + code, total).apply();
            if (seen < 0 || total <= seen || l.isEmpty()) return;
            Ann top = null;
            for (Ann a : l) if (!summary(a).isEmpty()) { top = a; break; }
            if (top == null) return;
            String t = top.txt.length() > 40 ? top.txt.substring(0, 40) + "…" : top.txt;
            Notify.post(c, 590, "💬 ردود المصلين على إعلانك", summary(top) + "\n«" + t + "»",
                    new Intent(c, MosqueNewsActivity.class), false);
        } catch (Exception ignored) { }
    }

    static void schedule(Context c) {
        if (followed(c).isEmpty() && myCode(c).isEmpty()) return;
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js == null) return;
        JobInfo old = js.getPendingJob(JOB_ID);
        if (old != null && old.getIntervalMillis() == PERIOD) return;
        JobInfo ji = new JobInfo.Builder(JOB_ID, new ComponentName(c, MosqueNews.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(PERIOD)
                .setPersisted(true)
                .build();
        try { js.schedule(ji); } catch (Exception e) { e.printStackTrace(); }
    }

    @Override public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            try { poll(getApplicationContext()); } finally { jobFinished(params, false); }
        }).start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) { return true; }
}
