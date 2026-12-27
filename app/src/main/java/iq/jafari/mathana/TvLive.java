package iq.jafari.mathana;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Planner;

/**
 * «يُقرأ الآن»: ما يشغّله هاتف المئذنة فعلاً في هذه اللحظة (مجدولاً أو يدوياً) يُرسل إلى شاشة الجامع،
 * بالشكل نفسه الذي يُرسل به البرنامج اليومي، مع وقت بدء التشغيل الحقيقي، فيسير النص مع القارئ.
 * - الشاشة على الجهاز نفسه (كيبل HDMI) تقرؤه مباشرة من الذاكرة فيظهر في اللحظة نفسها.
 * - الشاشات الأخرى (بوكس أو متصفح التلفاز) تقرؤه من /tvlive/{رقم الجامع} كل دقيقة.
 */
final class TvLive {
    private TvLive() { }

    /** ما يُشغَّل الآن على هذا الجهاز (null إن لم يكن شيء) */
    static volatile JSONObject local;
    private static volatile boolean sent;
    private static final ExecutorService EX = Executors.newSingleThreadExecutor();
    /** حساب توقيت الأسطر من صوت القارئ (قد يستغرق ثواني) في خيط منفصل حتى لا يؤخّر الإرسال أو الإيقاف */
    private static final ExecutorService SYNC = Executors.newSingleThreadExecutor();

    // ---------------------------------------------------------------- التصحيح اليدوي
    /** خطوة التصحيح بالملي ثانية لكل ضغطة */
    static final long NUDGE_MS = 2000, NUDGE_MAX = 10 * 60_000L;
    private static volatile String curKey;
    private static volatile long curStart;

    private static android.content.SharedPreferences adj(Context c) { return c.getSharedPreferences("tvadj", Context.MODE_PRIVATE); }

    private static String key(AudioItem it, String tk) { return Integer.toHexString((it.file + "|" + tk + "|v2").hashCode()); }

    /**
     * المسؤول يرى الكتابة على الشاشة متأخرة (delta موجب) أو متقدمة (سالب) عن صوت القارئ:
     * يُزاح وقت البدء المعلن فتتقدّم الكتابة أو تتأخر فوراً على كل الشاشات، ويُحفظ التصحيح لهذا التسجيل.
     */
    /** توقيت المقطع الحالي دقيق: تُخفى أزرار تصحيح النص عند المسؤول */
    static volatile boolean exact;

    static void nudge(Context ctx, long delta) {
        final Context c = ctx.getApplicationContext();
        EX.execute(() -> {
            try {
                JSONObject j = local;
                String k = curKey;
                if (j == null || k == null) return;
                long a = Math.max(-NUDGE_MAX, Math.min(NUDGE_MAX, adj(c).getLong(k, 0) + delta));
                adj(c).edit().putLong(k, a).apply();
                JSONObject n = new JSONObject(j.toString()).put("s", curStart - a);
                local = n;
                send(c, n);
            } catch (Exception ignored) { }
        });
    }

    /** يُستدعى عند بدء تشغيل مقطع في هاتف المئذنة */
    static void started(Context ctx, Planner.Slot slot, AudioItem it, long startMs, long durMs) {
        if (slot == null || it == null) return;
        final Context c = ctx.getApplicationContext();
        final boolean adhan = slot.kind == Planner.ADHAN;
        final int prayer = slot.prayer, kind = slot.kind;
        final String title = slot.title == null ? "" : slot.title;
        EX.execute(() -> {
            try {
                long d = Math.max(1000, durMs > 0 ? durMs : it.durationMs);
                String tk = TvProgram.textKey(it.ref, adhan);
                JSONObject x = new JSONObject().put("t", cut(it.title, 80)).put("d", d).put("tx", tk);
                boolean needSync = false;
                String first = "";
                if (!tk.isEmpty()) {
                    int[] n = new int[2];
                    String ts = TvSyncAudio.timing(c, it, tk, false, n);
                    if (!ts.isEmpty() && ts.length() <= 8000) { x.put("ts", ts).put("tn", n[0]); pre(c, x, it, tk); }
                    else if (n[0] > 1) needSync = true;   // لم يُحسب التوقيت لهذا التسجيل بعد
                    if (TvSyncAudio.mayImprove(c, it, tk)) needSync = true;   // قد يتوفر الآن توقيت دقيق بدل التقدير
                    first = ts;
                }
                exact = TvSyncAudio.isExact(c, it, tk);
                curKey = key(it, tk);
                curStart = startMs;
                long a = exact ? 0 : adj(c).getLong(curKey, 0);   // تصحيح محفوظ لهذا التسجيل (لا يلزم مع التوقيت الدقيق)
                JSONObject j = new JSONObject().put("s", startMs - a).put("e", startMs + d).put("k", kind)
                        .put("t", cut(title, 80)).put("a", new JSONArray().put(x));
                if (adhan && prayer >= 0) j.put("p", prayer);
                local = j;
                send(c, j);
                if (needSync) {
                    // يُحسب التوقيت الآن من التسجيل نفسه، ثم يُرسل ثانية فيتطابق النص مع القارئ من تلك اللحظة
                    final JSONObject fj = j;
                    final String f0 = first;
                    SYNC.execute(() -> {
                        try {
                            int[] n = new int[2];
                            String ts = TvSyncAudio.timing(c, it, tk, true, n);
                            if (ts.isEmpty() || ts.length() > 8000 || ts.equals(f0)) return;
                            EX.execute(() -> {
                                try {
                                    JSONObject cur = local;
                                    if (cur == null || !fj.optString("t").equals(cur.optString("t")) || fj.optLong("e") != cur.optLong("e")) return;   // توقف أو بدأ مقطع آخر
                                    JSONObject nj = new JSONObject(cur.toString());   // يحفظ أي تصحيح يدوي حصل أثناء الحساب
                                    JSONObject nx = nj.getJSONArray("a").getJSONObject(0);
                                    nx.put("ts", ts).put("tn", n[0]);
                                    pre(c, nx, it, tk);
                                    if (TvSyncAudio.isExact(c, it, tk)) { exact = true; nj.put("s", curStart); }   // التوقيت الدقيق يلغي التصحيح اليدوي
                                    local = nj;
                                    send(c, nj);
                                } catch (Exception ignored) { }
                            });
                        } catch (Exception ignored) { }
                    });
                }
            } catch (Exception ignored) { }
        });
    }

    /** مقدمة الأذان المكشوفة (الصلاة على محمد وآل محمد، آية …) بتوقيتها، لتظهر على الشاشة قبل فصول الأذان */
    static void pre(Context c, JSONObject x, AudioItem it, String tk) {
        try {
            String pa = TvSyncAudio.preamble(c, it, tk);
            if (!pa.isEmpty() && pa.length() <= 800) x.put("pa", pa);
        } catch (Exception ignored) { }
    }

    private static void send(Context c, JSONObject j) {
        try {
            String code = MosqueNews.myCode(c);
            if (code.isEmpty() || !TvLink.linked(c).isEmpty()) return;
            MosqueNews.Resp r = MosqueNews.http("PUT", Counter.db(c) + "/tvlive/" + code + ".json?auth=" + MosqueNews.token(c), j.toString());
            if (r.code == 200) sent = true;
        } catch (Exception ignored) { }
    }

    /** يُستدعى عند توقف التشغيل: تعود الشاشة إلى المواقيت */
    static void stopped(Context ctx) {
        if ((local == null || local.has("x")) && !sent) return;
        final Context c = ctx.getApplicationContext();
        EX.execute(() -> {
            // علامة إيقاف (x = وقت الإيقاف) بدل الحذف: تُخفي الشاشات المقطع فوراً، ولا تكمل عرض البرنامج المجدول الذي أُوقف
            JSONObject stop = new JSONObject();
            try { stop.put("x", System.currentTimeMillis()); } catch (Exception ignored) { }
            local = stop;
            curKey = null;
            if (!sent) return;
            try {
                String code = MosqueNews.myCode(c);
                if (code.isEmpty() || !TvLink.linked(c).isEmpty()) return;
                MosqueNews.Resp r = MosqueNews.http("PUT", Counter.db(c) + "/tvlive/" + code + ".json?auth=" + MosqueNews.token(c), stop.toString());
                if (r.code == 200) sent = false;
            } catch (Exception ignored) { }
        });
    }

    /** للشاشة المربوطة برقم جامع: ما يُقرأ الآن في هاتف مئذنته (null إن لم يكن شيء) */
    static JSONObject fetch(Context c, String code) {
        try {
            MosqueNews.Resp r = MosqueNews.http("GET", Counter.db(c) + "/tvlive/" + code + ".json", null);
            if (r.code != 200 || r.body == null || r.body.trim().equals("null")) return null;
            return new JSONObject(r.body);
        } catch (Exception e) {
            return null;
        }
    }

    private static String cut(String s, int n) { return s == null ? "" : s.length() <= n ? s : s.substring(0, n); }
}
