package iq.jafari.mathana;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;

import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Planner;
import iq.jafari.mathana.core.PrayerCalc;

/**
 * الربط اللاسلكي لشاشة الجامع عبر الإنترنت.
 * هاتف مسؤول الجامع يرسل إلى القاعدة (/tv/رمز الجامع): الاسم والإعلان ودقائق الإقامة ومواقيت ٤٥ يوماً والتاريخ الهجري.
 * فتعرضها أي شاشة مربوطة بالرمز: صفحة الويب في متصفح التلفاز الذكي، أو التطبيق على جهاز أندرويد TV.
 */
final class TvLink {
    private TvLink() { }

    static final int DAYS = 45;
    /** صفحة الشاشة لمتصفح التلفاز */
    static final String WEB = "https://enghayderalkwaz-maker.github.io/JafariMinaret/tv/";

    static String webLink(String code) { return WEB + "?m=" + code; }

    /** صفحة الانضمام: اسم التطبيق وتنزيله ومتابعة الجامع (يفتحها رمز QR على الشاشة) */
    static final String JOIN = "https://enghayderalkwaz-maker.github.io/JafariMinaret/m/";
    static String joinLink(String code) { return JOIN + "?c=" + code; }

    /** صورة رمز QR لرابط (مربعات داكنة على خلفية فاتحة مع هامش) */
    static android.graphics.Bitmap qr(String text, int px) {
        io.nayuki.qrcodegen.QrCode q = io.nayuki.qrcodegen.QrCode.encodeText(text, io.nayuki.qrcodegen.QrCode.Ecc.MEDIUM);
        int n = q.size, border = 2, cells = n + border * 2, scale = Math.max(1, px / cells);
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(cells * scale, cells * scale, android.graphics.Bitmap.Config.ARGB_8888);
        b.eraseColor(android.graphics.Color.WHITE);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++)
            if (q.getModule(x, y)) for (int dy = 0; dy < scale; dy++) for (int dx = 0; dx < scale; dx++)
                b.setPixel((x + border) * scale + dx, (y + border) * scale + dy, android.graphics.Color.parseColor("#0B2418"));
        return b;
    }

    /** بيانات الشاشة كما يراها هذا الهاتف */
    static JSONObject build(Context c) throws Exception {
        Config cfg = Store.get(c);
        Planner pl = Store.planner(c);
        JSONObject j = new JSONObject();
        String nm = MosqueTvActivity.mosqueName(c);
        j.put("name", nm.isEmpty() ? MosqueNews.cachedName(c, MosqueNews.myCode(c)) : nm);
        j.put("city", cfg.city == null ? "" : cfg.city);
        j.put("announce", MosqueTvActivity.announce(c));
        j.put("h24", cfg.use24h);
        JSONObject iq = new JSONObject();
        for (int k : MosqueTvActivity.PRAYERS) iq.put(String.valueOf(k), MosqueTvActivity.iqama(c, k));
        j.put("iqama", iq);
        JSONObject days = new JSONObject();
        LocalDate d0 = LocalDate.now().minusDays(1);
        for (int i = 0; i < DAYS; i++) {
            LocalDate d = d0.plusDays(i);
            int[] tm = pl.dayTimes(d);
            JSONArray a = new JSONArray();
            for (int k = 0; k < PrayerCalc.COUNT; k++) a.put(tm[k]);
            iq.jafari.mathana.core.Hijri.HDate h = pl.hijri().of(d);
            days.put(d.toString(), new JSONObject().put("t", a).put("h", h.toString()).put("k", h.y + "-" + h.m).put("d", h.d));
        }
        j.put("days", days);
        // النعي الفعّال (لشاشة متصفح التلفاز) ومشاركة الجامع في سباق الخير
        JSONArray na = new JSONArray();
        for (Naei n : Naei.all(c)) {
            if (!n.onTv || n.ended() || na.length() >= 10) continue;
            na.put(new JSONObject().put("t", cut(n.title(), 80)).put("f", n.female).put("p", cut(n.place, 80)).put("w", cut(n.when, 60)).put("s", n.start).put("n", Math.max(1, Math.min(40, n.days))));
        }
        if (na.length() > 0) j.put("naei", na);
        String my = MosqueNews.myCode(c);
        j.put("race", !my.isEmpty() && Race.enabledCached(c, my));
        j.put("show", TvShow.json(c));   // ما يظهر على الشاشة (اختيار المسؤول)
        // بطاقات المصمّم (دعوة مجلس بالقارئ والرادود، أو بطاقة نعي) المختارة للعرض على الشاشة
        JSONArray cards = new JSONArray();
        for (Poster p : Poster.forTvUpcoming(c)) { try { cards.put(p.tvJson()); } catch (Exception ignored) { } }
        if (cards.length() > 0) j.put("cards", cards);
        // البرنامج اليومي (الأذان والأدعية والقرآن) لعرضه وتشغيله على الشاشة
        int pm = TvProgram.mode(c);
        j.put("pm", pm);
        if (pm != TvProgram.OFF) {
            JSONArray pg = TvProgram.build(c, android.os.Looper.myLooper() != android.os.Looper.getMainLooper());
            if (pg.length() > 0) j.put("prog", pg);
        }
        j.put("upd", new JSONObject().put(".sv", "timestamp"));
        return j;
    }

    private static String cut(String s, int n) { return s == null ? "" : s.length() <= n ? s : s.substring(0, n); }

    /** الشاشة مفعّلة تلقائياً لكل جامع مسجّل: بياناته تُرسل وحدها دون زر «إرسال» */
    static boolean on(Context c) { return !MosqueNews.myCode(c).isEmpty(); }

    /** إرسال البيانات (لمسؤول الجامع فقط). @return null عند النجاح أو رسالة خطأ */
    static String publish(Context c) {
        String code = MosqueNews.myCode(c);
        if (code.isEmpty()) return "سجّل جامعك أولاً من «جامعي» ← «إعلان للمصلّين» حتى يكون له رقم.";
        try {
            JSONObject j = build(c);
            String sig = j.toString().replaceAll("\"upd\":\\{[^}]*\\}", "");
            String url = Counter.db(c) + "/tv/" + code + ".json?auth=" + MosqueNews.token(c);
            MosqueNews.Resp r = MosqueNews.http("PUT", url, j.toString());
            if ((r.code == 401 || r.code == 403) && j.has("prog")) {
                // قواعد أقدم لا تعرف توقيت الأسطر: نرسل البرنامج دونه أولاً
                JSONArray pg = j.optJSONArray("prog");
                for (int i = 0; pg != null && i < pg.length(); i++) {
                    JSONArray it = pg.optJSONObject(i).optJSONArray("a");
                    for (int k = 0; it != null && k < it.length(); k++) { it.optJSONObject(k).remove("ts"); it.optJSONObject(k).remove("tn"); }
                }
                r = MosqueNews.http("PUT", url, j.toString());
            }
            if ((r.code == 401 || r.code == 403) && (j.has("prog") || j.has("pm") || j.has("cards"))) {
                // قواعد القاعدة القديمة لا تعرف البرنامج اليومي والبطاقات: نرسل الباقي حتى لا تتوقف الشاشة
                j.remove("prog"); j.remove("pm"); j.remove("cards");
                r = MosqueNews.http("PUT", url, j.toString());
            }
            if (r.code != 200) return r.code == 401 || r.code == 403
                    ? "رفضت القاعدة الإرسال. تأكد أن قواعد Firebase محدّثة (مسار tv) وأنك مسؤول هذا الجامع."
                    : "خطأ " + r.code;
            Store.state(c).edit().putLong("tvPubAt", System.currentTimeMillis()).putString("tvPubSig", sig.hashCode() + "").apply();
            return null;
        } catch (Exception e) {
            return "تعذّر الاتصال. تحقق من الإنترنت.";
        }
    }

    /** إرسال تلقائي في الخلفية: إن تغيّرت الإعدادات أو البرنامج أو مضى يوم (لتبقى المواقيت ممتدة أمام الشاشة) */
    private static final java.util.concurrent.atomic.AtomicBoolean busy = new java.util.concurrent.atomic.AtomicBoolean();

    static void autoPublish(Context c) {
        if (MosqueNews.myCode(c).isEmpty()) return;
        if (!busy.compareAndSet(false, true)) return;
        try {
            long at = Store.state(c).getLong("tvPubAt", 0);
            String sig = build(c).toString().replaceAll("\"upd\":\\{[^}]*\\}", "");
            boolean changed = !(sig.hashCode() + "").equals(Store.state(c).getString("tvPubSig", ""));
            if (changed || System.currentTimeMillis() - at > 24 * 3600_000L) publish(c);
        } catch (Exception ignored) {
        } finally { busy.set(false); }
    }

    // ---------------------------------------------------------------- جهة الشاشة (أندرويد TV)
    static String linked(Context c) { return Store.state(c).getString("tvLinked", ""); }

    static void setLinked(Context c, String code) { Store.state(c).edit().putString("tvLinked", code == null ? "" : code).apply(); }

    /** يجلب بيانات الجامع المربوط (أو null) */
    static JSONObject fetch(Context c, String code) {
        try {
            String s = Net.get(Counter.db(c) + "/tv/" + code + ".json").trim();
            if (s.isEmpty() || "null".equals(s)) return null;
            return new JSONObject(s);
        } catch (Exception e) {
            return null;
        }
    }

    /** وقت آخر إرسال من هاتف المسؤول (رقم صغير يُفحص بدل تنزيل البيانات كلها)، أو 0 */
    static long upd(Context c, String code) {
        try {
            String s = Net.get(Counter.db(c) + "/tv/" + code + "/upd.json").trim();
            return s.isEmpty() || "null".equals(s) ? 0 : (long) Double.parseDouble(s);
        } catch (Exception e) {
            return 0;
        }
    }

    /** مواقيت يوم من البيانات المرسلة، أو null إن لم تكن فيها */
    static int[] times(JSONObject j, LocalDate d) {
        if (j == null) return null;
        JSONObject days = j.optJSONObject("days");
        JSONObject x = days == null ? null : days.optJSONObject(d.toString());
        JSONArray a = x == null ? null : x.optJSONArray("t");
        if (a == null || a.length() < PrayerCalc.COUNT) return null;
        int[] t = new int[PrayerCalc.COUNT];
        for (int i = 0; i < t.length; i++) t[i] = a.optInt(i);
        return t;
    }

    static String hijri(JSONObject j, LocalDate d) {
        JSONObject days = j == null ? null : j.optJSONObject("days");
        JSONObject x = days == null ? null : days.optJSONObject(d.toString());
        return x == null ? null : x.optString("h", null);
    }
}
