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
                if (!tk.isEmpty()) {
                    int[] n = new int[2];
                    String ts = TvSyncAudio.timing(c, it, tk, false, n);
                    if (!ts.isEmpty() && ts.length() <= 8000) x.put("ts", ts).put("tn", n[0]);
                }
                JSONObject j = new JSONObject().put("s", startMs).put("e", startMs + d).put("k", kind)
                        .put("t", cut(title, 80)).put("a", new JSONArray().put(x));
                if (adhan && prayer >= 0) j.put("p", prayer);
                local = j;
                String code = MosqueNews.myCode(c);
                if (code.isEmpty() || !TvLink.linked(c).isEmpty()) return;
                MosqueNews.Resp r = MosqueNews.http("PUT", Counter.db(c) + "/tvlive/" + code + ".json?auth=" + MosqueNews.token(c), j.toString());
                if (r.code == 200) sent = true;
            } catch (Exception ignored) { }
        });
    }

    /** يُستدعى عند توقف التشغيل: تعود الشاشة إلى المواقيت */
    static void stopped(Context ctx) {
        if (local == null && !sent) return;
        final Context c = ctx.getApplicationContext();
        EX.execute(() -> {
            local = null;
            if (!sent) return;
            try {
                String code = MosqueNews.myCode(c);
                if (code.isEmpty()) return;
                MosqueNews.Resp r = MosqueNews.http("DELETE", Counter.db(c) + "/tvlive/" + code + ".json?auth=" + MosqueNews.token(c), null);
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
