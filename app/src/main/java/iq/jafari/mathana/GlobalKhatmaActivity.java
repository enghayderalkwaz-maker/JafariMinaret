package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * الختمة الجماعية العامة: ختمة واحدة جارية يشترك فيها كل مستخدمي التطبيق.
 * يستلم المستخدم جزءاً (أول جزء متاح)، يقرؤه، ثم يؤكد الإكمال. الجزء غير المكتمل
 * يرجع متاحاً بعد ٢٤ ساعة. عند اكتمال الثلاثين تبدأ ختمة جديدة ويزيد عدّاد الختمات.
 * ثوابها لأرواح المؤمنين والمؤمنات ومن لم يذكرهم ذاكر، ولمن يكتب المستخدمون أسماءهم.
 *
 * التخزين: نفس قاعدة Firebase Realtime Database لعدّاد التنصيبات (عبر REST، بلا مكتبات).
 *   /gk  = {id, count, start, juz:{j1..j30:{s,n,u,t}}}   s: 1 قيد القراءة، 2 منجز
 *   /gkn = {pushId:{n, t}}   أسماء المرحومين
 * الكتابة على /gk شرطية (ETag) حتى لا يستلم شخصان الجزء نفسه.
 */
public class GlobalKhatmaActivity extends Activity {
    static final long HOLD_MS = 24 * 3600_000L;
    static final String GENERAL_DEDICATION = "إلى أرواح جميع المؤمنين والمؤمنات، ومن لم يذكرهم ذاكر من شيعة أمير المؤمنين عليه السلام";

    // ================================================================ الشبكة
    static final class Resp { int code; String body = ""; String etag; long date; }

    private static String db(Context c) { Counter.refreshConfig(c); return Counter.db(c); }

    private static Resp http(String method, String url, String body, String ifMatch, boolean wantEtag) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setRequestMethod(method);
        con.setConnectTimeout(15000);
        con.setReadTimeout(20000);
        con.setUseCaches(false);
        if (wantEtag) con.setRequestProperty("X-Firebase-ETag", "true");
        if (ifMatch != null) con.setRequestProperty("if-match", ifMatch);
        if (body != null) {
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream o = con.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
        }
        Resp r = new Resp();
        r.code = con.getResponseCode();
        r.etag = con.getHeaderField("ETag");
        r.date = con.getDate();
        try (InputStream in = r.code < 400 ? con.getInputStream() : con.getErrorStream()) {
            if (in != null) r.body = Store.readAll(in);
        } catch (Exception ignored) { }
        con.disconnect();
        return r;
    }

    static SharedPreferences sp(Context c) { return c.getSharedPreferences("gkhatma", Context.MODE_PRIVATE); }

    /** معرّف عشوائي للجهاز (لا يحمل أي معلومة شخصية) ليعرف التطبيق جزءه */
    static String me(Context c) {
        String u = sp(c).getString("uid", "");
        if (u.isEmpty()) { u = UUID.randomUUID().toString().substring(0, 18); sp(c).edit().putString("uid", u).apply(); }
        return u;
    }

    private static void clock(Context c, Resp r) {
        if (r.date > 0) sp(c).edit().putLong("skew", r.date - System.currentTimeMillis()).apply();
    }

    static long serverNow(Context c) { return System.currentTimeMillis() + sp(c).getLong("skew", 0); }

    /** حالة الختمة كما تُعرض */
    static final class State {
        int id = 1, count = 0;
        /** ختمات كل شهر هجري «سنة-شهر» */
        java.util.Map<String, Integer> months = new java.util.HashMap<>();
        int month(String key) { Integer n = months.get(key); return n == null ? 0 : n; }
        int[] s = new int[30];
        String[] n = new String[30];
        String[] u = new String[30];
        long[] t = new long[30];
        JSONObject raw;
        String etag;
        State() { for (int i = 0; i < 30; i++) { n[i] = ""; u[i] = ""; } }
        int done() { int k = 0; for (int v : s) if (v == 2) k++; return k; }
        int reading() { int k = 0; for (int v : s) if (v == 1) k++; return k; }
        int mine(String me) { for (int i = 0; i < 30; i++) if (s[i] == 1 && me.equals(u[i])) return i; return -1; }
    }

    private static State parse(Context c, Resp r) throws Exception {
        State st = new State();
        st.etag = r.etag;
        String b = r.body.trim();
        JSONObject j = b.isEmpty() || "null".equals(b) ? new JSONObject() : new JSONObject(b);
        st.raw = j;
        st.id = j.optInt("id", 1);
        st.count = j.optInt("count", 0);
        JSONObject mo = j.optJSONObject("months");
        if (mo != null) for (Iterator<String> it = mo.keys(); it.hasNext(); ) { String k = it.next(); st.months.put(k, mo.optInt(k)); }
        long now = serverNow(c);
        JSONObject juz = j.optJSONObject("juz");
        if (juz != null) for (int i = 0; i < 30; i++) {
            JSONObject e = juz.optJSONObject("j" + (i + 1));
            if (e == null) continue;
            int s = e.optInt("s");
            long t = e.optLong("t");
            if (s == 1 && now - t > HOLD_MS) continue; // انتهت المهلة: يرجع متاحاً
            st.s[i] = s; st.n[i] = e.optString("n"); st.u[i] = e.optString("u"); st.t[i] = t;
        }
        return st;
    }

    static final String GK = "/gk";

    static State load(Context c) throws Exception { return load(c, GK); }

    /** @param path مسار الختمة في القاعدة: /gk للجماعية، /mk/{رمز الجامع} لختمة الجامع */
    static State load(Context c, String path) throws Exception {
        String base = db(c);
        if (base.isEmpty()) throw new Exception("noconfig");
        Resp r = http("GET", base + path + ".json", null, null, true);
        if (r.code != 200) throw new Exception("HTTP " + r.code);
        clock(c, r);
        return parse(c, r);
    }

    private static JSONObject sv() throws Exception { return new JSONObject().put(".sv", "timestamp"); }

    /** نتيجة عملية على الختمة */
    static final class Result { State st; int juz = -1; boolean whole; String msg; }

    /** تحديث شرطي: يعيد المحاولة إن غيّر غيرك الختمة في نفس اللحظة */
    interface Edit { String apply(State st, JSONObject next, Result res) throws Exception; }

    private static Result transact(Context c, Edit edit) throws Exception { return transact(c, GK, edit); }

    static Result transact(Context c, String path, Edit edit) throws Exception {
        String base = db(c);
        if (base.isEmpty()) throw new Exception("noconfig");
        for (int attempt = 0; attempt < 6; attempt++) {
            State st = load(c, path);
            JSONObject next = new JSONObject(st.raw.toString());
            if (!next.has("id")) { next.put("id", 1); next.put("count", 0); next.put("start", sv()); }
            if (!next.has("juz")) next.put("juz", new JSONObject());
            // تنظيف الحجوزات المنتهية
            JSONObject juz = next.getJSONObject("juz");
            for (int i = 0; i < 30; i++) if (st.s[i] == 0) juz.remove("j" + (i + 1));
            Result res = new Result();
            String err = edit.apply(st, next, res);
            if (err != null) { res.msg = err; res.st = st; return res; }
            // ختمة الجامع: رقم تغيير صغير تفحصه الشاشات بدل تنزيل الجدول كله كل مرة
            if (path.startsWith("/mk/")) next.put("v", sv());
            Resp w = http("PUT", base + path + ".json", next.toString(), st.etag == null ? "null_etag" : st.etag, false);
            if (w.code == 200) { res.st = load(c, path); return res; }
            if (w.code != 412) throw new Exception("HTTP " + w.code);
            Thread.sleep(300L + attempt * 250L);
        }
        throw new Exception("busy");
    }

    static Result claim(Context c, String name) throws Exception { return claim(c, GK, name, -1); }

    /** استلام جزء: want = رقم الجزء المطلوب (0..29)، أو -1 لأول جزء متاح */
    static Result claim(Context c, String path, String name, int want) throws Exception {
        String me = me(c);
        return transact(c, path, (st, next, res) -> {
            int m = st.mine(me);
            if (m >= 0) { res.juz = m; return m == want || want < 0 ? null : "عندك الجزء " + MosqueTvActivity.ar(String.valueOf(m + 1)) + " قيد القراءة. أكمله أو أرجعه أولاً."; }
            int free = -1;
            if (want >= 0) {
                if (st.s[want] != 0) return "استلم غيرك هذا الجزء قبل لحظات. اختر جزءاً آخر.";
                free = want;
            }
            for (int i = 0; i < 30 && free < 0; i++) if (st.s[i] == 0) free = i;
            if (free < 0) return "كل الأجزاء المتبقية قيد القراءة الآن. حاول بعد قليل، وجزاك الله خيراً.";
            next.getJSONObject("juz").put("j" + (free + 1), new JSONObject().put("s", 1).put("n", name).put("u", me).put("t", sv()));
            res.juz = free;
            return null;
        });
    }

    static Result complete(Context c, int juzIndex, int khatmaId, String name) throws Exception {
        return complete(c, GK, juzIndex, khatmaId, name);
    }

    static Result complete(Context c, String path, int juzIndex, int khatmaId, String name) throws Exception {
        String me = me(c);
        return transact(c, path, (st, next, res) -> {
            JSONObject juz = next.getJSONObject("juz");
            JSONObject e = st.raw.optJSONObject("juz") == null ? null : st.raw.getJSONObject("juz").optJSONObject("j" + (juzIndex + 1));
            boolean stillMine = st.id == khatmaId && e != null && me.equals(e.optString("u")) && e.optInt("s") == 1;
            boolean freeNow = st.id == khatmaId && st.s[juzIndex] == 0;
            if (!stillMine && !freeNow)
                return "انتهت مهلة هذا الجزء واستلمه قارئ آخر، أو اكتملت الختمة. قراءتك مقبولة إن شاء الله، ويمكنك استلام جزء جديد.";
            juz.put("j" + (juzIndex + 1), new JSONObject().put("s", 2).put("n", name).put("u", me).put("t", sv()));
            int done = 0;
            for (int i = 0; i < 30; i++) { JSONObject x = juz.optJSONObject("j" + (i + 1)); if (x != null && x.optInt("s") == 2) done++; }
            res.juz = juzIndex;
            if (done == 30) {
                res.whole = true;
                next.put("id", st.id + 1);
                next.put("count", st.count + 1);
                String mk = KhatmaActivity.monthKey(c); // تُحسب للشهر الهجري الذي اكتملت فيه
                JSONObject mo = next.optJSONObject("months");
                if (mo == null) { mo = new JSONObject(); next.put("months", mo); }
                mo.put(mk, st.month(mk) + 1);
                next.put("start", sv());
                next.put("juz", new JSONObject());
                next.put("last", new JSONObject().put("id", st.id).put("at", sv()));
            }
            return null;
        });
    }

    /** المشرف: مسح اسم القارئ من جزء (يبقى الجزء على حاله) */
    static Result clearReader(Context c, int juzIndex) throws Exception {
        return transact(c, (st, next, res) -> {
            JSONObject e = next.getJSONObject("juz").optJSONObject("j" + (juzIndex + 1));
            if (e != null) e.put("n", "");
            return null;
        });
    }

    static Result release(Context c, int juzIndex) throws Exception { return release(c, GK, juzIndex); }

    static Result release(Context c, String path, int juzIndex) throws Exception {
        String me = me(c);
        return transact(c, path, (st, next, res) -> {
            if (st.s[juzIndex] == 1 && me.equals(st.u[juzIndex])) next.getJSONObject("juz").remove("j" + (juzIndex + 1));
            return null;
        });
    }

    // ---------------------------------------------------------------- أسماء المرحومين
    /** @return قائمة {المفتاح، الاسم} الأحدث أولاً */
    static List<String[]> names(Context c) throws Exception {
        String base = db(c);
        Resp r = http("GET", base + "/gkn.json?orderBy=%22t%22&limitToLast=300", null, null, false);
        if (r.code != 200) throw new Exception("HTTP " + r.code);
        List<String[]> out = new ArrayList<>();
        String b = r.body.trim();
        if (b.isEmpty() || "null".equals(b)) return out;
        JSONObject j = new JSONObject(b);
        List<Object[]> rows = new ArrayList<>();
        for (Iterator<String> it = j.keys(); it.hasNext(); ) {
            String key = it.next();
            JSONObject e = j.optJSONObject(key);
            if (e != null && !e.optString("n").isEmpty()) rows.add(new Object[]{e.optLong("t"), e.optString("n"), key});
        }
        Collections.sort(rows, (a, x) -> Long.compare((Long) x[0], (Long) a[0])); // الأحدث أولاً
        for (Object[] row : rows) out.add(new String[]{(String) row[2], (String) row[1]});
        return out;
    }

    static boolean addName(Context c, String name) throws Exception {
        String base = db(c);
        String body = new JSONObject().put("n", name).put("t", sv()).toString();
        return http("POST", base + "/gkn.json", body, null, false).code == 200;
    }

    // ---------------------------------------------------------------- البلاغات
    /** عدد البلاغات الذي يُخفى عنده الاسم عن العموم حتى يراجعه المشرف */
    static final int HIDE_AT = 2;

    /** /gkr/{الهدف}/{pushId} = {t}. الهدف: مفتاح اسم المرحوم، أو r{رقم الختمة}j{رقم الجزء} لاسم القارئ */
    static java.util.Map<String, Integer> reports(Context c) throws Exception {
        java.util.Map<String, Integer> m = new java.util.HashMap<>();
        Resp r = http("GET", db(c) + "/gkr.json", null, null, false);
        if (r.code != 200) return m;
        String b = r.body.trim();
        if (b.isEmpty() || "null".equals(b)) return m;
        JSONObject j = new JSONObject(b);
        for (Iterator<String> it = j.keys(); it.hasNext(); ) {
            String k = it.next();
            JSONObject e = j.optJSONObject(k);
            if (e != null) m.put(k, e.length());
        }
        return m;
    }

    static boolean report(Context c, String target) throws Exception {
        String body = new JSONObject().put("t", sv()).toString();
        boolean ok = http("POST", db(c) + "/gkr/" + target + ".json", body, null, false).code == 200;
        if (ok) sp(c).edit().putBoolean("rep_" + target, true).apply();
        return ok;
    }

    static boolean reported(Context c, String target) { return sp(c).getBoolean("rep_" + target, false); }

    static String readerKey(int khatmaId, int juzIndex) { return "r" + khatmaId + "j" + (juzIndex + 1); }

    static String clean(String s, int max) {
        String t = s.replaceAll("[\\r\\n\\t]+", " ").replaceAll("\\s{2,}", " ").trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    // ================================================================ الواجهة
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout box;
    private State st;
    private List<String[]> deceased;
    private java.util.Map<String, Integer> reps = new java.util.HashMap<>();

    private int repCount(String k) { Integer n = reps.get(k); return n == null ? 0 : n; }

    /** اسم القارئ كما يظهر للعموم (يُخفى إن كثرت البلاغات عليه) */
    private String readerName(int i) {
        if (st.n[i].isEmpty()) return "";
        if (!Admin.loggedIn(this) && repCount(readerKey(st.id, i)) >= HIDE_AT) return "";
        return st.n[i];
    }
    private String error;
    private boolean busy;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.header(this, "الختمة الجماعية", true);
        root.addView(top);
        ScrollView sc = new ScrollView(this);
        box = Ui.vbox(this);
        int p = Ui.dp(this, 12);
        box.setPadding(p, p, p, p);
        sc.addView(box);
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        Ui.fitSystemBars(root, top, sc);
        render();
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    private void refresh() {
        if (busy) return;
        busy = true;
        render();
        Context app = getApplicationContext();
        new Thread(() -> {
            State s = null; List<String[]> d = null; java.util.Map<String, Integer> rp = null; String err = null;
            GlobalDeds.refreshIfStale(app);
            try { s = load(app); d = names(app); try { rp = reports(app); } catch (Exception ignored) { } }
            catch (Exception e) { err = "noconfig".equals(e.getMessage()) ? "الختمة الجماعية غير مهيأة بعد." : "تعذّر الاتصال. الختمة الجماعية تحتاج إنترنت."; }
            State fs = s; List<String[]> fd = d; String fe = err;
            java.util.Map<String, Integer> frp = rp;
            ui.post(() -> { busy = false; if (fs != null) { st = fs; deceased = fd; if (frp != null) reps = frp; } error = fe; if (!isFinishing()) render(); });
        }).start();
    }

    /** تشغيل عملية على خيط خلفي ثم عرض نتيجتها */
    private void run(String waitMsg, ThrowingSupplier<Result> job, Consumer<Result> after) {
        if (busy) return;
        busy = true;
        AlertDialog wait = new AlertDialog.Builder(this).setMessage(waitMsg).setCancelable(false).show();
        new Thread(() -> {
            Result r = null; String err = null;
            try { r = job.get(); } catch (Exception e) { err = "busy".equals(e.getMessage()) ? "الضغط كبير الآن، حاول مرة أخرى." : "تعذّر الاتصال بالإنترنت."; }
            Result fr = r; String fe = err;
            ui.post(() -> {
                busy = false;
                try { wait.dismiss(); } catch (Exception ignored) { }
                if (isFinishing()) return;
                if (fe != null) { Ui.info(this, "الختمة الجماعية", fe); return; }
                if (fr.st != null) st = fr.st;
                render();
                if (fr.msg != null) Ui.info(this, "الختمة الجماعية", fr.msg);
                else if (after != null) after.accept(fr);
            });
        }).start();
    }

    interface ThrowingSupplier<T> { T get() throws Exception; }

    private void render() {
        box.removeAllViews();
        if (st == null) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, error != null ? error : "جارٍ التحميل…", 16, false, error != null ? Ui.RED : Ui.MUTED));
            if (error != null) c.addView(Ui.primary(this, "إعادة المحاولة", v -> refresh()));
            box.addView(c);
            return;
        }
        String me = me(this);

        // ---- رأس الختمة والإهداء
        LinearLayout head = Ui.card(this);
        head.addView(Ui.text(this, "الختمة رقم " + MosqueTvActivity.ar(String.valueOf(st.id)), 19, true, Ui.GREEN));
        head.addView(Ui.text(this, "يُهدى ثوابها " + GENERAL_DEDICATION + "، وإلى أرواح المرحومين المذكورة أسماؤهم أدناه.", 15, false, Ui.INK));
        head.addView(Ui.text(this, "أُنجز " + MosqueTvActivity.ar(String.valueOf(st.done())) + " من ٣٠ · قيد القراءة "
                + MosqueTvActivity.ar(String.valueOf(st.reading())) + " · متاح " + MosqueTvActivity.ar(String.valueOf(30 - st.done() - st.reading())), 14, true, Ui.GREEN));
        head.addView(progress(st.done()));
        String mk = KhatmaActivity.monthKey(this);
        String mName = KhatmaActivity.monthTitle(mk).replace(" هـ", "").replaceAll(" [٠-٩]+$", "");
        head.addView(Ui.text(this, "ختمات شهر " + mName + " المكتملة: " + MosqueTvActivity.ar(String.valueOf(st.month(mk))), 15, true, Ui.GOLD));
        head.addView(Ui.text(this, "مجموع الختمات المكتملة بفضل الله: " + MosqueTvActivity.ar(String.valueOf(st.count)), 13, false, Ui.MUTED));
        box.addView(head);

        // ---- جزئي
        LinearLayout mine = Ui.card(this);
        int m = st.mine(me);
        if (m >= 0) {
            long left = Math.max(0, HOLD_MS - (serverNow(this) - st.t[m]));
            mine.addView(Ui.text(this, "جزؤك: الجزء " + MosqueTvActivity.ar(String.valueOf(m + 1)), 18, true, Ui.GREEN));
            mine.addView(Ui.text(this, "المهلة المتبقية: " + hours(left) + ". إذا لم تؤكد الإكمال خلالها يرجع الجزء متاحاً لغيرك.", 13, false, Ui.MUTED));
            int id = st.id;
            mine.addView(Ui.primary(this, "اقرأ الجزء الآن", v -> read(m)));
            mine.addView(Ui.primary(this, "✓ أكملت قراءة الجزء", v -> Ui.confirm(this, "هل أكملت قراءة الجزء " + MosqueTvActivity.ar(String.valueOf(m + 1)) + " كاملاً؟", () ->
                    run("جارٍ التسجيل…", () -> complete(getApplicationContext(), m, id, st.n[m]), r -> {
                        int total = sp(this).getInt("doneCount", 0) + 1;
                        sp(this).edit().putInt("doneCount", total).apply();
                        if (r.whole) wholeDone(id);
                        else Ui.info(this, "تقبّل الله", "سُجّل إكمال الجزء " + MosqueTvActivity.ar(String.valueOf(m + 1)) + ". جزاك الله خيراً وجعل ثوابه في ميزان حسناتك.");
                    }))));
            mine.addView(Ui.button(this, "إرجاع الجزء (لا أستطيع قراءته)", v -> Ui.confirm(this, "إرجاع الجزء ليستلمه غيرك؟", () ->
                    run("جارٍ الإرجاع…", () -> release(getApplicationContext(), m), null))));
        } else if (st.done() + st.reading() >= 30) {
            mine.addView(Ui.text(this, "كل الأجزاء المتبقية قيد القراءة الآن. عد بعد قليل لتستلم جزءاً، أو ادعُ لإتمام الختمة.", 15, false, Ui.MUTED));
        } else {
            mine.addView(Ui.text(this, "اشترك في الختمة: استلم جزءاً واقرأه خلال ٢٤ ساعة، ثم أكّد الإكمال.", 15, false, Ui.INK));
            mine.addView(Ui.primary(this, "استلم جزءاً", v -> askName()));
        }
        int mineTotal = sp(this).getInt("doneCount", 0);
        if (mineTotal > 0) mine.addView(Ui.text(this, "الأجزاء التي أكملتها: " + MosqueTvActivity.ar(String.valueOf(mineTotal)), 13, false, Ui.GOLD));
        box.addView(mine);

        // ---- شبكة الأجزاء
        LinearLayout grid = Ui.card(this);
        grid.addView(Ui.text(this, "أجزاء الختمة", 15, true, Ui.INK));
        for (int r = 0; r < 6; r++) {
            LinearLayout row = Ui.hbox(this);
            for (int c = 0; c < 5; c++) row.addView(cell(r * 5 + c, me), cellLp());
            grid.addView(row);
        }
        box.addView(grid);

        // ---- أسماء المرحومين
        LinearLayout dead = Ui.card(this);
        TextView deadTitle = Ui.text(this, "أسماء المرحومين المهدى إليهم", 16, true, Ui.GREEN);
        deadTitle.setOnLongClickListener(v -> { adminMenu(); return true; });
        dead.addView(deadTitle);
        boolean admin = Admin.loggedIn(this);
        // أسماء الإهداء العامة (من المشرف) تُهدى إليها كل الختمات في كل الجوامع
        List<String> gd = GlobalDeds.get(this);
        if (!gd.isEmpty() || admin) {
            LinearLayout gbox = Ui.vbox(this);
            gbox.setBackgroundColor(Color.parseColor("#FBF3DC"));
            int gp = Ui.dp(this, 10);
            gbox.setPadding(gp, gp, gp, gp);
            gbox.addView(Ui.text(this, "🌐 يُهدى إليهم ثواب كل الختمات في كل الجوامع:", 14, true, Ui.GOLD));
            for (int i = 0; i < gd.size(); i++)
                gbox.addView(Ui.text(this, MosqueTvActivity.ar(String.valueOf(i + 1)) + "- " + gd.get(i), 15, false, Ui.INK));
            if (gd.isEmpty()) gbox.addView(Ui.text(this, "لا توجد أسماء عامة بعد.", 13, false, Ui.MUTED));
            if (admin) gbox.addView(Ui.button(this, "🛡 تعديل أسماء الإهداء العامة", v -> editGlobalDeds()));
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            glp.setMargins(0, Ui.dp(this, 6), 0, Ui.dp(this, 8));
            dead.addView(gbox, glp);
        }
        if (admin) {
            LinearLayout ab = Ui.hbox(this);
            ab.addView(Ui.text(this, "🛡 أنت مسجّل كمشرف — اضغط على أي اسم لحذفه أو إبقائه. الأسماء المُبلّغ عنها تظهر أولاً.", 13, true, Ui.RED), Ui.weight(1));
            ab.addView(Ui.button(this, "خروج", v -> { Admin.logout(this); render(); }));
            dead.addView(ab);
            dead.addView(Ui.button(this, "📊 حالة الخادم والاستهلاك", v -> startActivity(new android.content.Intent(this, AdminStatsActivity.class))));
            dead.addView(Ui.button(this, "🕌 الجوامع المسجّلة", v -> startActivity(new android.content.Intent(this, AdminMosquesActivity.class))));
            dead.addView(Ui.button(this, "📱 طلبات توثيق الجوامع", v -> startActivity(new android.content.Intent(this, AdminVerifyActivity.class))));
        }
        dead.addView(Ui.text(this, "اكتب اسم فقيدك ليُهدى إليه ثواب الختمات، ويظهر اسمه لكل المشتركين فيدعون له.", 13, false, Ui.MUTED));
        dead.addView(Ui.primary(this, "أضف اسم مرحوم", v -> askDeceased()));
        if (deceased == null || deceased.isEmpty()) dead.addView(Ui.text(this, "لا توجد أسماء بعد.", 14, false, Ui.MUTED));
        else if (admin) {
            List<String[]> sorted = new ArrayList<>(deceased);
            Collections.sort(sorted, (a, x) -> Integer.compare(repCount(x[0]), repCount(a[0])));
            for (String[] n : sorted) {
                int rc = repCount(n[0]);
                TextView t = Ui.text(this, (rc > 0 ? "⚠ " + MosqueTvActivity.ar(String.valueOf(rc)) + " بلاغ — " : "") + n[1], 15, rc > 0, rc > 0 ? Ui.RED : Ui.INK);
                t.setPadding(0, Ui.dp(this, 7), 0, Ui.dp(this, 7));
                t.setOnClickListener(v -> adminNameMenu(n, rc));
                dead.addView(t);
            }
            // إعلانات الجوامع المُبلّغ عنها
            for (java.util.Map.Entry<String, Integer> en : reps.entrySet()) {
                String k = en.getKey();
                if (!k.startsWith("a") || k.indexOf('_') < 2) continue;
                String code = k.substring(1, k.indexOf('_')), aid = k.substring(k.indexOf('_') + 1);
                TextView t = Ui.text(this, "⚠ " + MosqueTvActivity.ar(String.valueOf(en.getValue())) + " بلاغ — إعلان من جامع رقمه " + code + " (اضغط للمراجعة)", 14, true, Ui.RED);
                t.setPadding(0, Ui.dp(this, 7), 0, Ui.dp(this, 7));
                t.setOnClickListener(v -> reviewAnn(k, code, aid));
                dead.addView(t);
            }
            // أسماء القراء المُبلّغ عنها في الختمة الحالية
            for (int i = 0; i < 30; i++) {
                int rc = repCount(readerKey(st.id, i));
                if (rc == 0 || st.n[i].isEmpty()) continue;
                int fi = i, kid = st.id;
                TextView t = Ui.text(this, "⚠ " + MosqueTvActivity.ar(String.valueOf(rc)) + " بلاغ — اسم قارئ الجزء " + MosqueTvActivity.ar(String.valueOf(i + 1)) + ": " + st.n[i], 14, true, Ui.RED);
                t.setPadding(0, Ui.dp(this, 7), 0, Ui.dp(this, 7));
                t.setOnClickListener(v -> Ui.confirm(this, "مسح اسم القارئ «" + st.n[fi] + "»؟", () ->
                        run("جارٍ المسح…", () -> { Result r = clearReader(getApplicationContext(), fi); Admin.clearReports(getApplicationContext(), readerKey(kid, fi)); return r; }, null)));
                dead.addView(t);
            }
        } else {
            dead.addView(Ui.text(this, "للإبلاغ عن اسم غير لائق اضغط عليه.", 12, false, Ui.MUTED));
            for (String[] n : deceased) {
                if (repCount(n[0]) >= HIDE_AT) continue; // مخفي حتى يراجعه المشرف
                TextView t = Ui.text(this, "• " + n[1], 15, false, Ui.INK);
                t.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
                t.setOnClickListener(v -> askReport(n[0], "اسم المرحوم «" + n[1] + "»"));
                dead.addView(t);
            }
        }
        box.addView(dead);

        LinearLayout btns = Ui.hbox(this);
        btns.addView(Ui.button(this, busy ? "جارٍ التحديث…" : "تحديث", v -> refresh()), Ui.weight(1));
        btns.addView(Ui.button(this, "دعوة للمشاركة", v -> MosqueReport.sendWhatsApp(this, inviteText())), Ui.weight(1));
        box.addView(btns);
        if (error != null) box.addView(Ui.text(this, error, 13, false, Ui.RED));
    }

    private String inviteText() {
        return "📖 الختمة الجماعية في تطبيق «المئذنة الجعفرية» — الختمة رقم " + st.id + "\n"
                + "أُنجز " + st.done() + " من ٣٠ جزءاً.\n"
                + "يُهدى ثوابها " + GENERAL_DEDICATION + "، ويمكنك إضافة اسم فقيدك.\n"
                + "استلم جزءاً واقرأه خلال ٢٤ ساعة:\nhttps://play.google.com/store/apps/details?id=iq.jafari.mathana";
    }

    private void askName() {
        String last = sp(this).getString("name", "");
        Ui.input(this, "اسمك (اختياري — اتركه فارغاً ليظهر «قارئ»)", last, false, s -> {
            String n = clean(s, 30);
            sp(this).edit().putString("name", n).apply();
            run("جارٍ استلام جزء…", () -> claim(getApplicationContext(), n), r ->
                    new AlertDialog.Builder(this).setTitle("استلمت الجزء " + MosqueTvActivity.ar(String.valueOf(r.juz + 1)))
                            .setMessage("اقرأه خلال ٢٤ ساعة، ثم ارجع واضغط «أكملت قراءة الجزء». تقبّل الله.")
                            .setPositiveButton("اقرأ الآن", (d, w) -> read(r.juz))
                            .setNegativeButton("لاحقاً", null).show());
        });
    }

    private void askDeceased() {
        long last = sp(this).getLong("nameAt", 0);
        if (System.currentTimeMillis() - last < 60_000L) { Ui.info(this, "أسماء المرحومين", "انتظر دقيقة قبل إضافة اسم آخر."); return; }
        Ui.input(this, "اسم المرحوم (مثال: المرحوم الحاج فلان بن فلان)", "", false, s -> {
            String n = clean(s, 60);
            if (n.length() < 3) { Ui.info(this, "أسماء المرحومين", "اكتب الاسم كاملاً."); return; }
            Ui.confirm(this, "سيظهر هذا الاسم لكل المشتركين:\n" + n + "\n\nهل تريد الإضافة؟", () -> {
                sp(this).edit().putLong("nameAt", System.currentTimeMillis()).apply();
                Context app = getApplicationContext();
                new Thread(() -> {
                    boolean ok;
                    try { ok = addName(app, n); } catch (Exception e) { ok = false; }
                    boolean fok = ok;
                    ui.post(() -> {
                        if (isFinishing()) return;
                        if (fok) { Ui.info(this, "رحمه الله", "أُضيف الاسم، وسيُهدى إليه ثواب الختمات إن شاء الله."); refresh(); }
                        else Ui.info(this, "أسماء المرحومين", "تعذّرت الإضافة. تحقق من الإنترنت وحاول مرة أخرى.");
                    });
                }).start();
            });
        });
    }

    // ---------------------------------------------------------------- المشرف
    /** المشرف: أسماء تُهدى إليها كل الختمات (سطر لكل اسم) */
    private void editGlobalDeds() {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setText(String.join("\n", GlobalDeds.get(this)));
        e.setHint("سطر لكل اسم، بالترتيب\nمثال: روح المرحوم الحاج فلان");
        e.setMinLines(5);
        e.setGravity(Gravity.TOP | Gravity.START);
        LinearLayout f = Ui.vbox(this);
        int p = Ui.dp(this, 20);
        f.setPadding(p, Ui.dp(this, 8), p, 0);
        f.addView(Ui.text(this, "تظهر هذه الأسماء أولاً في إهداء كل الختمات: ختمات الجوامع والختمة الجماعية وشاشات الجوامع، لكل المستخدمين.", 13, false, Ui.MUTED));
        f.addView(e);
        new AlertDialog.Builder(this).setTitle("أسماء الإهداء العامة").setView(f)
                .setPositiveButton("حفظ للجميع", (d, w) -> {
                    List<String> names = GlobalDeds.parse(e.getText().toString());
                    Context app = getApplicationContext();
                    new Thread(() -> {
                        String err = GlobalDeds.save(app, names);
                        ui.post(() -> { if (isFinishing()) return; Ui.info(this, "أسماء الإهداء العامة", err == null ? "تم الحفظ، وستظهر لكل المستخدمين." : err); render(); });
                    }).start();
                })
                .setNegativeButton("إلغاء", null).show();
    }

    private void adminMenu() {
        if (Admin.loggedIn(this)) {
            Ui.confirm(this, "أنت مسجّل كمشرف. تسجيل الخروج من هذا الهاتف؟", () -> { Admin.logout(this); render(); });
            return;
        }
        android.widget.EditText user = new android.widget.EditText(this);
        user.setHint("اسم المستخدم");
        user.setSingleLine(true);
        android.widget.EditText pass = new android.widget.EditText(this);
        pass.setHint("الرقم السري");
        pass.setSingleLine(true);
        pass.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout f = Ui.vbox(this);
        int p = Ui.dp(this, 20);
        f.setPadding(p, Ui.dp(this, 8), p, 0);
        f.addView(user);
        f.addView(pass);
        new AlertDialog.Builder(this).setTitle("دخول المشرف").setView(f)
                .setPositiveButton("دخول", (d, w) -> {
                    String u = user.getText().toString().trim(), pw = pass.getText().toString();
                    if (u.isEmpty() || pw.isEmpty()) return;
                    AlertDialog wait = new AlertDialog.Builder(this).setMessage("جارٍ التحقق…").setCancelable(false).show();
                    Context app = getApplicationContext();
                    new Thread(() -> {
                        String err = Admin.login(app, u, pw);
                        ui.post(() -> {
                            try { wait.dismiss(); } catch (Exception ignored) { }
                            if (isFinishing()) return;
                            if (err != null) Ui.info(this, "دخول المشرف", err);
                            else { Ui.info(this, "دخول المشرف", "تم الدخول. اضغط على أي اسم مرحوم لحذفه، أو على جزء لمسح اسم قارئه."); render(); }
                        });
                    }).start();
                })
                .setNegativeButton("إلغاء", null).show();
    }

    private void askReport(String target, String what) {
        if (reported(this, target)) { Ui.info(this, "إبلاغ", "سبق أن أبلغت عن هذا الاسم. شكراً لك، سيراجعه المشرف."); return; }
        Ui.confirm(this, "هل تريد الإبلاغ عن " + what + " لأنه غير لائق؟\nيُخفى الاسم عند تكرار البلاغات حتى يراجعه المشرف.", () -> {
            Context app = getApplicationContext();
            new Thread(() -> {
                boolean ok;
                try { ok = report(app, target); } catch (Exception e) { ok = false; }
                boolean fok = ok;
                ui.post(() -> {
                    if (isFinishing()) return;
                    Ui.info(this, "إبلاغ", fok ? "وصل البلاغ، جزاك الله خيراً. سيراجعه المشرف." : "تعذّر الإرسال. تحقق من الإنترنت.");
                    if (fok) refresh();
                });
            }).start();
        });
    }

    /** المشرف: مراجعة إعلان جامع مُبلّغ عنه */
    private void reviewAnn(String key, String code, String aid) {
        Context app = getApplicationContext();
        new Thread(() -> {
            String txt;
            try {
                MosqueNews.Resp r = MosqueNews.http("GET", Counter.db(app) + "/ann/" + code + "/" + aid + "/txt.json", null);
                txt = r.code == 200 && !"null".equals(r.body.trim()) ? new org.json.JSONArray("[" + r.body + "]").getString(0) : "(الإعلان محذوف)";
            } catch (Exception e) { txt = "(تعذّر التحميل)"; }
            String ft = txt;
            ui.post(() -> {
                if (isFinishing()) return;
                new AlertDialog.Builder(this).setTitle("إعلان جامع " + code).setMessage(ft)
                        .setPositiveButton("حذف الإعلان", (d, w) -> new Thread(() -> {
                            try { Admin.deletePath(app, "/ann/" + code + "/" + aid); Admin.clearReports(app, key); } catch (Exception ignored) { }
                            ui.post(this::refresh);
                        }).start())
                        .setNeutralButton("إبقاؤه", (d, w) -> new Thread(() -> {
                            try { Admin.clearReports(app, key); } catch (Exception ignored) { }
                            ui.post(this::refresh);
                        }).start())
                        .setNegativeButton("إغلاق", null).show();
            });
        }).start();
    }

    private void adminNameMenu(String[] n, int rc) {
        String[] items = rc > 0 ? new String[]{"حذف الاسم", "إبقاء الاسم ومسح البلاغات"} : new String[]{"حذف الاسم"};
        new AlertDialog.Builder(this).setTitle(n[1]).setItems(items, (d, w) -> {
            if (w == 0) deleteName(n);
            else {
                Context app = getApplicationContext();
                new Thread(() -> {
                    boolean ok;
                    try { ok = Admin.clearReports(app, n[0]); } catch (Exception e) { ok = false; }
                    boolean fok = ok;
                    ui.post(() -> { if (!isFinishing()) { if (!fok) Ui.info(this, "المشرف", "تعذّر مسح البلاغات."); refresh(); } });
                }).start();
            }
        }).setNegativeButton("إغلاق", null).show();
    }

    private void deleteName(String[] n) {
        Ui.confirm(this, "حذف هذا الاسم نهائياً؟\n" + n[1], () -> {
            Context app = getApplicationContext();
            new Thread(() -> {
                String msg;
                try {
                    msg = Admin.deleteName(app, n[0]) ? null : "لم يُحذف. تأكد أن الحساب مشرف وأن القواعد محدّثة.";
                    if (msg == null) try { Admin.clearReports(app, n[0]); } catch (Exception ignored) { }
                }
                catch (Exception e) { msg = "تعذّر الحذف: تحقق من الإنترنت، أو سجّل الدخول من جديد."; }
                String fm = msg;
                ui.post(() -> {
                    if (isFinishing()) return;
                    if (fm != null) Ui.info(this, "المشرف", fm); else refresh();
                });
            }).start();
        });
    }

    private void read(int i) {
        startActivity(ReaderActivity.range(this, "الجزء " + MosqueTvActivity.ar(String.valueOf(i + 1)), KhatmaActivity.JUZ, i));
    }

    private void wholeDone(int id) {
        new AlertDialog.Builder(this).setTitle("تمّت الختمة رقم " + MosqueTvActivity.ar(String.valueOf(id)) + " ✦")
                .setMessage("بجزئك اكتملت الأجزاء الثلاثون. يُهدى ثوابها " + GENERAL_DEDICATION
                        + "، وإلى أرواح المرحومين المذكورين. وبدأت ختمة جديدة. تقبّل الله.")
                .setPositiveButton("دعاء ختم القرآن", (d, w) -> startActivity(new Intent(this, ReaderActivity.class).putExtra("id", "AS42")))
                .setNegativeButton("إغلاق", null).show();
    }

    private View progress(int done) {
        LinearLayout bar = Ui.hbox(this);
        GradientDrawable bg = new GradientDrawable(); bg.setColor(Color.parseColor("#ECE6D6")); bg.setCornerRadius(Ui.dp(this, 4));
        bar.setBackground(bg);
        View fill = new View(this);
        GradientDrawable fg = new GradientDrawable(); fg.setColor(Ui.GREEN); fg.setCornerRadius(Ui.dp(this, 4));
        fill.setBackground(fg);
        bar.addView(fill, new LinearLayout.LayoutParams(0, Ui.dp(this, 8), Math.max(0.001f, done)));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, Ui.dp(this, 8), Math.max(0.001f, 30 - done)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 8));
        lp.setMargins(0, Ui.dp(this, 8), 0, Ui.dp(this, 6));
        bar.setLayoutParams(lp);
        return bar;
    }

    private LinearLayout.LayoutParams cellLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 62), 1);
        int m = Ui.dp(this, 3);
        lp.setMargins(m, m, m, m);
        return lp;
    }

    private View cell(int i, String me) {
        LinearLayout v = Ui.vbox(this);
        v.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(Ui.dp(this, 12));
        int s = st.s[i];
        boolean mine = s == 1 && me.equals(st.u[i]);
        int fg;
        if (s == 2) { g.setColor(Ui.GREEN); fg = Color.WHITE; }
        else if (s == 1) { g.setColor(Color.parseColor("#FBF3DC")); g.setStroke(Ui.dp(this, mine ? 2 : 1), mine ? Ui.GOLD : Color.parseColor("#EBD9A4")); fg = Color.parseColor("#5C4410"); }
        else { g.setColor(Color.WHITE); g.setStroke(Ui.dp(this, 1), Color.parseColor("#C9BFA5")); fg = Color.BLACK; }
        v.setBackground(g);
        TextView n = Ui.text(this, MosqueTvActivity.ar(String.valueOf(i + 1)), 17, true, fg);
        n.setGravity(Gravity.CENTER);
        String rn = readerName(i);
        String who = rn.isEmpty() ? "قارئ" : first(rn);
        String sub = s == 2 ? "✓ " + who : s == 1 ? (mine ? "جزؤك" : "يُقرأ") : "متاح";
        TextView t = Ui.text(this, sub, 11, false, fg);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        v.addView(n); v.addView(t);
        v.setOnClickListener(x -> {
            if (Admin.loggedIn(this) && s != 0 && !st.n[i].isEmpty()) {
                Ui.confirm(this, "المشرف: مسح اسم القارئ «" + st.n[i] + "» من الجزء " + MosqueTvActivity.ar(String.valueOf(i + 1)) + "؟", () ->
                        run("جارٍ المسح…", () -> clearReader(getApplicationContext(), i), null));
                return;
            }
            if (s == 2) {
                AlertDialog.Builder d = new AlertDialog.Builder(this).setTitle("الجزء " + MosqueTvActivity.ar(String.valueOf(i + 1)))
                        .setMessage("قرأه: " + (rn.isEmpty() ? "قارئ" : rn) + "\nتقبّل الله منه.").setPositiveButton("حسناً", null);
                if (!rn.isEmpty()) d.setNeutralButton("إبلاغ عن الاسم", (dd, w) -> askReport(readerKey(st.id, i), "اسم القارئ «" + rn + "»"));
                d.show();
            }
            else if (mine) read(i);
            else if (s == 0) Ui.info(this, "الجزء " + MosqueTvActivity.ar(String.valueOf(i + 1)), "هذا الجزء متاح. اضغط «استلم جزءاً» في الأعلى ليُعطى لك أول جزء متاح.");
            else Ui.info(this, "الجزء " + MosqueTvActivity.ar(String.valueOf(i + 1)), "يقرؤه الآن قارئ آخر.");
        });
        return v;
    }

    private static String first(String name) {
        String t = name.trim();
        int sp = t.indexOf(' ');
        return sp > 0 ? t.substring(0, sp) : t;
    }

    private static String hours(long ms) {
        long h = ms / 3600_000L, m = (ms / 60_000L) % 60;
        return Ui.hoursMinutes(h * 60 + m);
    }
}
