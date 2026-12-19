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
 * - المصلّي يتابع الجامع بالرمز، فيفحص التطبيق الإعلانات الجديدة كل ساعة تقريباً عند توفر الإنترنت ويُظهر إشعاراً.
 * القاعدة: /mosques/{code} = {name, city, owner, t}   /ann/{code}/{pushId} = {txt, t}
 * وهو أيضاً JobService للفحص الدوري في الخلفية.
 */
public class MosqueNews extends JobService {
    private static final int JOB_ID = 43;

    static SharedPreferences sp(Context c) { return c.getSharedPreferences("mnews", Context.MODE_PRIVATE); }

    private static String db(Context c) { Counter.refreshConfig(c); return Counter.db(c); }

    // ================================================================ الشبكة
    static final class Resp { int code; String body = ""; }

    static Resp http(String method, String url, String body) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setRequestMethod(method);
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
            if (w.code == 200) { sp(c).edit().putString("my", code).apply(); follow(c, code); return code; }
            if (w.code != 401 && w.code != 403) throw new Exception("HTTP " + w.code);
        }
        throw new Exception("busy");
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
    static final class Ann { String code = "", id = "", txt = ""; long t; }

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
        return out;
    }

    static void markSeen(Context c, String code) { sp(c).edit().putLong("seen_" + code, System.currentTimeMillis()).apply(); }

    // ---------------------------------------------------------------- الفحص الدوري والإشعار
    static void poll(Context c) {
        if (!Notify.on(c, "n_mnews")) return;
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

    static void schedule(Context c) {
        if (followed(c).isEmpty()) return;
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js == null || js.getPendingJob(JOB_ID) != null) return;
        JobInfo ji = new JobInfo.Builder(JOB_ID, new ComponentName(c, MosqueNews.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(60 * 60 * 1000L)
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
