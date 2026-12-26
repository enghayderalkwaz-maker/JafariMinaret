package iq.jafari.mathana;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

import iq.jafari.mathana.core.Hijri;

/**
 * سباق الخير بين الجوامع: ختمات الجوامع المشتركة والصلاة على محمد وآل محمد، لكل شهر هجري.
 * القاعدة:
 *   /race/{رمز الجامع} = {n: الاسم, c: المدينة, k: {شهر: ختمات}, s: {شهر: صلوات}}  (الجوامع المشاركة فقط)
 *   /salg/{شهر} = صلوات كل المستخدمين
 * المشاركة يفعّلها مسؤول الجامع (/mosques/{رمز}/race = true)، وإن أخفاها يختفي جامعه من الترتيب.
 * عدد الختمات تتحقق منه القاعدة بمطابقته مع /mk، والصلوات تُضاف بدفعات لا تتجاوز ٦٠٠.
 */
final class Race {
    private Race() { }

    static final int SAL_DAILY_CAP = 10_000;
    static final int SAL_CHUNK = 600;
    static final int HONOR_DAYS = 3;
    /** عدد الجوامع في كل قائمة من لوحة السباق */
    static final int TOP = 10;

    static final class Entry { String code = "", name = "", city = ""; int k; long s; }

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("race", Context.MODE_PRIVATE); }

    /** مفتاح الشهر الهجري الحالي "1448-6" (نفس مفاتيح ختمة الجامع) */
    static String mk(Context c) { return KhatmaActivity.monthKey(c); }

    static String prev(String mk) {
        String[] p = mk.split("-");
        int y = Integer.parseInt(p[0]), m = Integer.parseInt(p[1]);
        return m == 1 ? (y - 1) + "-12" : y + "-" + (m - 1);
    }

    static String monthName(String mk) {
        try { return Hijri.MONTHS_FULL[Integer.parseInt(mk.split("-")[1]) - 1]; } catch (Exception e) { return ""; }
    }

    /** يوم الشهر الهجري الحالي */
    static int hijriDay(Context c) {
        try { return Store.planner(c).hijri().of(LocalDate.now()).d; } catch (Exception e) { return 15; }
    }

    // ---------------------------------------------------------------- القراءة
    /**
     * لوحة السباق جاهزة الحساب: تبنيها مهمة GitHub كل ربع ساعة من بيانات Firebase وتنشرها على GitHub Pages،
     * فتقرؤها الشاشات والهواتف دون أي استهلاك لـ Firebase مهما كثرت.
     */
    static final String BOARD_URL = "https://enghayderalkwaz-maker.github.io/JafariMinaret/board.json";

    /** لوحة شهر واحد */
    static final class Board {
        int count, sk;
        long ss, salg;
        List<Entry> topK = new ArrayList<>(), topS = new ArrayList<>();
        /** كل الجوامع المشاركة، ومنها التي لم تبدأ بعد */
        List<Entry> all = new ArrayList<>();
        /** مرتبة كل جامع وأرقامه: {مرتبة الختمات, مرتبة الصلوات, ختمات, صلوات} */
        java.util.Map<String, long[]> rk = new java.util.HashMap<>();

        boolean empty() { return count == 0; }
    }

    static JSONObject fetchBoard() throws Exception {
        String s = Net.get(BOARD_URL + "?t=" + System.currentTimeMillis() / 300_000L);
        return new JSONObject(s);
    }

    /**
     * لوحة السباق مباشرة من Firebase (/race علنية القراءة) بنفس شكل board.json، للشهر الحالي والسابق.
     * تُستعمل حين تتأخر مهمة GitHub في تحديث اللوحة (قد تتأخر ساعات)، وفي الصفحات التي يفتحها المستخدم بنفسه.
     */
    static JSONObject liveRoot(Context c) throws Exception {
        String db = Counter.db(c);
        MosqueNews.Resp r = MosqueNews.http("GET", db + "/race.json", null);
        if (r.code != 200) throw new Exception("race " + r.code);
        String body = r.body == null ? "null" : r.body;
        String now = mk(c);
        JSONObject months = new JSONObject();
        for (String m : new String[]{now, prev(now)}) {
            List<Entry> byK = parse(body, m);
            List<Entry> byS = bySalawat(byK);
            long salg = 0;
            try {
                MosqueNews.Resp g = MosqueNews.http("GET", db + "/salg/" + m + ".json", null);
                if (g.code == 200 && g.body != null && !g.body.trim().equals("null")) salg = Long.parseLong(g.body.trim());
            } catch (Exception ignored) { }
            JSONObject o = new JSONObject();
            long sk = 0, ss = 0;
            org.json.JSONArray k = new org.json.JSONArray(), sa = new org.json.JSONArray(), all = new org.json.JSONArray();
            JSONObject rk = new JSONObject();
            java.util.Map<String, Integer> rs = new java.util.HashMap<>();
            for (int i = 0; i < byS.size(); i++) rs.put(byS.get(i).code, i + 1);
            for (int i = 0; i < byK.size(); i++) {
                Entry e = byK.get(i);
                sk += e.k; ss += e.s;
                org.json.JSONArray row = new org.json.JSONArray().put(e.code).put(e.name).put(e.city).put(e.k).put(e.s);
                if (e.k > 0 && k.length() < TOP) k.put(row);
                if (all.length() < 300) all.put(row);
                rk.put(e.code, new org.json.JSONArray().put(i + 1).put(rs.get(e.code)).put(e.k).put(e.s));
            }
            for (Entry e : byS) if (e.s > 0 && sa.length() < TOP)
                sa.put(new org.json.JSONArray().put(e.code).put(e.name).put(e.city).put(e.k).put(e.s));
            o.put("count", byK.size()).put("sk", sk).put("ss", ss).put("salg", salg).put("k", k).put("s", sa).put("rk", rk).put("p", all);
            months.put(m, o);
        }
        return new JSONObject().put("t", System.currentTimeMillis()).put("months", months).put("live", true);
    }

    private static volatile JSONObject liveCache;
    private static volatile long liveAt;

    /**
     * أحدث لوحة متاحة: ملف GitHub، وإن كان أقدم من ٤٥ دقيقة (تأخر المهمة المجدولة) فمن Firebase مباشرة،
     * مع ذاكرة ٢٠ دقيقة حتى لا تتكرر قراءة /race من الشاشات.
     */
    static JSONObject fetchBest(Context c) throws Exception {
        JSONObject gh = null;
        try { gh = fetchBoard(); } catch (Exception ignored) { }
        if (gh != null && System.currentTimeMillis() - gh.optLong("t") < 45 * 60_000L) return gh;
        if (liveCache != null && System.currentTimeMillis() - liveAt < 20 * 60_000L) return liveCache;
        try {
            liveCache = liveRoot(c);
            liveAt = System.currentTimeMillis();
            return liveCache;
        } catch (Exception e) {
            if (gh != null) return gh;
            throw e;
        }
    }

    private static List<Entry> rows(org.json.JSONArray a) {
        List<Entry> l = new ArrayList<>();
        if (a == null) return l;
        for (int i = 0; i < a.length(); i++) {
            org.json.JSONArray r = a.optJSONArray(i);
            if (r == null) continue;
            Entry e = new Entry();
            e.code = r.optString(0); e.name = r.optString(1); e.city = r.optString(2);
            e.k = r.optInt(3); e.s = r.optLong(4);
            l.add(e);
        }
        return l;
    }

    /** لوحة شهر من ملف اللوحة، أو null إن لم يكن له بيانات */
    static Board board(JSONObject root, String mk) {
        JSONObject ms = root == null ? null : root.optJSONObject("months");
        JSONObject m = ms == null ? null : ms.optJSONObject(mk);
        if (m == null) return null;
        Board b = new Board();
        b.count = m.optInt("count"); b.sk = m.optInt("sk"); b.ss = m.optLong("ss"); b.salg = m.optLong("salg");
        b.topK = rows(m.optJSONArray("k"));
        b.topS = rows(m.optJSONArray("s"));
        b.all = rows(m.optJSONArray("p"));
        JSONObject rk = m.optJSONObject("rk");
        if (rk != null) for (Iterator<String> it = rk.keys(); it.hasNext(); ) {
            String c = it.next();
            org.json.JSONArray x = rk.optJSONArray(c);
            if (x != null && x.length() >= 4) b.rk.put(c, new long[]{x.optLong(0), x.optLong(1), x.optLong(2), x.optLong(3)});
        }
        return b;
    }

    /** القائمة مع جامعنا إن لم يكن من العشرة: كل عنصر {مرتبة, Entry} */
    static List<Object[]> withMine(List<Entry> top, Board b, String myCode, String myName, String myCity, boolean byK) {
        List<Object[]> out = new ArrayList<>();
        boolean in = false;
        for (int i = 0; i < top.size() && i < TOP; i++) { out.add(new Object[]{i + 1, top.get(i)}); if (top.get(i).code.equals(myCode)) in = true; }
        long[] r = myCode == null ? null : b.rk.get(myCode);
        if (!in && r != null) {
            Entry e = new Entry();
            e.code = myCode; e.name = myName; e.city = myCity; e.k = (int) r[2]; e.s = r[3];
            out.add(new Object[]{(int) (byK ? r[0] : r[1]), e});
        }
        return out;
    }

    /** يُستعمل في الاختبار وحساب اللوحة محلياً: ترتيب بالختمات ثم الصلوات */
    static List<Entry> parse(String body, String mk) throws Exception {
        List<Entry> l = new ArrayList<>();
        if (body == null || "null".equals(body.trim())) return l;
        JSONObject j = new JSONObject(body);
        for (Iterator<String> it = j.keys(); it.hasNext(); ) {
            String code = it.next();
            JSONObject x = j.optJSONObject(code);
            if (x == null) continue;
            Entry e = new Entry();
            e.code = code; e.name = x.optString("n"); e.city = x.optString("c");
            JSONObject k = x.optJSONObject("k"), s = x.optJSONObject("s");
            e.k = k == null ? 0 : k.optInt(mk, 0);
            e.s = s == null ? 0 : s.optLong(mk, 0);
            l.add(e);
        }
        Collections.sort(l, (a, b) -> a.k != b.k ? Integer.compare(b.k, a.k) : Long.compare(b.s, a.s));
        return l;
    }

    /** ترتيب بالصلوات (ثم الختمات عند التساوي) */
    static List<Entry> bySalawat(List<Entry> l) {
        List<Entry> o = new ArrayList<>(l);
        Collections.sort(o, (a, b) -> a.s != b.s ? Long.compare(b.s, a.s) : Integer.compare(b.k, a.k));
        return o;
    }

    /** أول TOP من قائمة مرتبة، ويُلحق جامعنا بمرتبته الحقيقية إن لم يكن بينهم */
    static List<Object[]> topWithMine(List<Entry> sorted, String myCode) {
        List<Object[]> out = new ArrayList<>();
        for (int i = 0; i < sorted.size() && i < TOP; i++) out.add(new Object[]{i + 1, sorted.get(i)});
        for (int i = TOP; i < sorted.size(); i++)
            if (sorted.get(i).code.equals(myCode)) { out.add(new Object[]{i + 1, sorted.get(i)}); break; }
        return out;
    }

    /** هل يشارك الجامع في السباق (من /mosques)، مع حفظ النتيجة ١٥ دقيقة لتقليل الطلبات */
    static boolean enabled(Context c, String code) throws Exception {
        long at = sp(c).getLong("onAt_" + code, 0);
        if (System.currentTimeMillis() - at < 15 * 60_000L) return enabledCached(c, code);
        MosqueNews.Resp r = MosqueNews.http("GET", Counter.db(c) + "/mosques/" + code + "/race.json", null);
        if (r.code != 200) return enabledCached(c, code);
        boolean on = "true".equals(r.body.trim());
        sp(c).edit().putBoolean("on_" + code, on).putLong("onAt_" + code, System.currentTimeMillis()).apply();
        return on;
    }

    static boolean enabledCached(Context c, String code) { return sp(c).getBoolean("on_" + code, false); }

    // ---------------------------------------------------------------- مسؤول الجامع
    /** تفعيل المشاركة أو إخفاؤها. @return null عند النجاح أو رسالة خطأ */
    static String setEnabled(Context c, boolean on) {
        String code = MosqueNews.myCode(c);
        if (code.isEmpty()) return "سجّل جامعك أولاً من «جامعي» ← «إعلان للمصلّين».";
        try {
            String db = Counter.db(c), auth = "?auth=" + MosqueNews.token(c);
            MosqueNews.Resp r = MosqueNews.http("PUT", db + "/mosques/" + code + "/race.json" + auth, on ? "true" : "false");
            if (r.code != 200) return r.code == 401 || r.code == 403 ? "رفضت القاعدة. تأكد أن قواعد Firebase محدّثة (race)." : "خطأ " + r.code;
            if (on) {
                MosqueNews.Mosque m = MosqueNews.mosque(c, code);
                JSONObject j = new JSONObject();
                j.put("n", m == null ? "" : m.name);
                j.put("c", m == null ? "" : m.city);
                MosqueNews.Resp mo = MosqueNews.http("GET", db + "/mk/" + code + "/months.json", null);
                if (mo.code == 200 && !"null".equals(mo.body.trim())) j.put("k", new JSONObject(mo.body));
                r = MosqueNews.http("PATCH", db + "/race/" + code + ".json" + auth, j.toString());
            } else {
                r = MosqueNews.http("DELETE", db + "/race/" + code + ".json" + auth, null);
            }
            if (r.code != 200) return "خطأ " + r.code;
            sp(c).edit().putBoolean("on_" + code, on).putLong("onAt_" + code, System.currentTimeMillis()).apply();
            return null;
        } catch (Exception e) {
            return "تعذّر الاتصال. تحقق من الإنترنت.";
        }
    }

    /** مزامنة عدد ختمات الشهر في السباق مع ختمة الجامع (تتحقق منه القاعدة) */
    static void syncK(Context c, String code, GlobalKhatmaActivity.State st) {
        if (code == null || code.isEmpty() || st == null || st.raw == null || !enabledCached(c, code)) return;
        try {
            String mk = mk(c);
            int n = st.month(mk);
            if (n <= 0) return; // لا ختمات بعد هذا الشهر: لا شيء يُطابَق في القاعدة
            String key = "k_" + code + "_" + mk;
            if (sp(c).getInt(key, -1) == n) return;
            MosqueNews.Resp r = MosqueNews.http("PUT", Counter.db(c) + "/race/" + code + "/k/" + mk + ".json", String.valueOf(n));
            if (r.code == 200) sp(c).edit().putInt(key, n).apply();
        } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------------- الصلوات
    /** الجامع الذي تُحسب له صلوات هذا الهاتف */
    static String salMosque(Context c) {
        String s = sp(c).getString("salMosque", null);
        if (s != null) return s;
        String my = MosqueNews.myCode(c);
        if (!my.isEmpty()) return my;
        List<String> f = MosqueNews.followed(c);
        return f.isEmpty() ? "" : f.get(0);
    }

    static void setSalMosque(Context c, String code) { sp(c).edit().putString("salMosque", code).apply(); }

    private static String day() { return LocalDate.now().toString(); }

    static int today(Context c) { return day().equals(sp(c).getString("sday", "")) ? sp(c).getInt("stoday", 0) : 0; }

    static long myMonth(Context c) { return mk(c).equals(sp(c).getString("smk", "")) ? sp(c).getLong("smonth", 0) : 0; }

    static long myAll(Context c) { return sp(c).getLong("sall", 0); }

    /** صلاة واحدة. @return false إن بلغ الحد اليومي */
    static synchronized boolean addOne(Context c) {
        int t = today(c);
        if (t >= SAL_DAILY_CAP) return false;
        String mk = mk(c);
        sp(c).edit()
                .putString("sday", day()).putInt("stoday", t + 1)
                .putString("smk", mk).putLong("smonth", myMonth(c) + 1)
                .putLong("sall", myAll(c) + 1)
                .putInt("spend_" + mk, sp(c).getInt("spend_" + mk, 0) + 1)
                .putInt("mpend_" + mk, sp(c).getInt("mpend_" + mk, 0) + 1)
                .apply();
        return true;
    }

    private static final java.util.concurrent.atomic.AtomicBoolean flushing = new java.util.concurrent.atomic.AtomicBoolean();

    private static synchronized int pending(Context c, String key) { return sp(c).getInt(key, 0); }

    /** يُنقص المرسَل من المعلّق (والقفل لا يُمسك أثناء الاتصال حتى لا يتجمّد زر العدّ) */
    private static synchronized void sent(Context c, String key, int n) {
        int left = sp(c).getInt(key, 0) - n;
        if (left > 0) sp(c).edit().putInt(key, left).apply(); else sp(c).edit().remove(key).apply();
    }

    /**
     * إرسال ما لم يُرسَل بعد (يعمل بعد الاتصال).
     * المجموع العام (spend_) والجامع (mpend_) معلّقان منفصلان: لا يُعدّ نصيب الجامع مرسَلاً إلا إذا قبلته القاعدة،
     * فإن لم يكن الجامع مشاركاً بعدُ أو انقطع الاتصال بقيت صلوات الشهر محفوظة وتُضاف لجامعه متى شارك.
     */
    static void flush(Context c) {
        if (!flushing.compareAndSet(false, true)) return;
        try {
            String db = Counter.db(c);
            if (db.isEmpty()) return;
            migrate(c);
            String cur = mk(c);
            List<String> keys = new ArrayList<>();
            for (String k : sp(c).getAll().keySet()) if (k.startsWith("spend_")) keys.add(k);
            for (String k : keys) {
                String mk = k.substring(6);
                int pend;
                while ((pend = pending(c, k)) > 0) {
                    int n = Math.min(pend, SAL_CHUNK);
                    try {
                        MosqueNews.Resp g = MosqueNews.http("PUT", db + "/salg/" + mk + ".json", "{\".sv\":{\"increment\":" + n + "}}");
                        if (g.code != 200) return;
                    } catch (Exception e) { return; }
                    sent(c, k, n);
                }
            }
            // نصيب الجامع: الشهر الحالي فقط (الأشهر الماضية انتهى سباقها فتُحذف)
            for (String k : new ArrayList<>(sp(c).getAll().keySet()))
                if (k.startsWith("mpend_") && !k.equals("mpend_" + cur)) sp(c).edit().remove(k).apply();
            String code = salMosque(c);
            String mkey = "mpend_" + cur;
            if (code.isEmpty() || pending(c, mkey) <= 0) return;
            boolean on;
            try { on = enabled(c, code); } catch (Exception e) { on = enabledCached(c, code); }
            if (!on) return;
            int pend;
            while ((pend = pending(c, mkey)) > 0) {
                int n = Math.min(pend, SAL_CHUNK);
                try {
                    MosqueNews.Resp r = MosqueNews.http("PUT", db + "/race/" + code + "/s/" + cur + ".json", "{\".sv\":{\"increment\":" + n + "}}");
                    if (r.code != 200) return;
                } catch (Exception e) { return; }
                sent(c, mkey, n);
            }
        } finally {
            flushing.set(false);
        }
    }

    /**
     * مرة واحدة بعد التحديث: صلوات هذا الشهر التي أُرسلت للمجموع العام ولم تُحسب لأي جامع
     * (لأن الجامع لم يكن مشاركاً وقتها) تُضاف لنصيب الجامع.
     */
    private static synchronized void migrate(Context c) {
        if (sp(c).getBoolean("mig301", false)) return;
        String cur = mk(c);
        int already = sp(c).getInt("spend_" + cur, 0);
        long month = myMonth(c);
        sp(c).edit().putInt("mpend_" + cur, (int) Math.min(Integer.MAX_VALUE, Math.max(month, already))).putBoolean("mig301", true).apply();
    }
}
