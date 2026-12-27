package iq.jafari.mathana;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Planner;

/**
 * البرنامج اليومي على شاشة الجامع (صوت وصورة).
 * هاتف المسؤول يرسل مع المواقيت جدول البرنامج لثلاثة أيام: وقت كل أذان وبرنامج، ومقاطعه بمددها،
 * ونوع النص المرافق (أذان، دعاء، سورة، جزء، حزب)، ورابط المقطع المباشر إن كان من مكتبة التطبيق.
 * فتعرف الشاشة بنفسها ما يُشغَّل الآن دون أي اتصال إضافي، وتعرض نصّه يسير مع القراءة،
 * وإن اختار المسؤول «الصوت من الشاشة» تشغّل الشاشة الصوت ويسكت الهاتف عن هذه المقاطع.
 */
final class TvProgram {
    private TvProgram() { }

    /** 0 = لا يُعرض البرنامج، 1 = يُعرض والصوت من الهاتف (المئذنة)، 2 = يُعرض والصوت من الشاشة */
    static final int OFF = 0, SHOW = 1, SCREEN = 2;
    static final String K_MODE = "tvProgMode";
    static final String[] MODES = {
            "لا يُعرض البرنامج على الشاشة",
            "يُعرض على الشاشة والصوت من الهاتف (المئذنة)",
            "يُعرض على الشاشة والصوت من الشاشة 🔊 (يتوقف الهاتف عن تشغيله)"};
    static final int DAYS = 3;

    /** الصوت دائماً من الهاتف (أو المكبّر الموصول به)، والشاشة تعرض النص فقط */
    static int mode(Context c) { return SHOW; }
    static void setMode(Context c, int m) { Store.state(c).edit().putInt(K_MODE, m).apply(); }

    // ================================================================ فصول الأذان
    static final String[] ADHAN = {"الله أكبر", "أشهد أن لا إله إلا الله", "أشهد أن محمداً رسول الله", "أشهد أن علياً وليّ الله",
            "حيّ على الصلاة", "حيّ على الفلاح", "حيّ على خير العمل", "الله أكبر", "لا إله إلا الله"};
    static final int[] ADHAN_REP = {4, 2, 2, 2, 2, 2, 2, 2, 2};

    // ================================================================ منطق خالص (يُختبر خارج أندرويد)
    /** نوع النص المرافق من ربط المقطع: D:دعاء، Q:سورة، J:جزء، H:حزب، A:أذان */
    static String textKey(String ref, boolean adhan) {
        if (adhan) return "A";
        if (ref == null) return "";
        if (ref.startsWith("M:")) return "A";
        if (ref.startsWith("D:") || ref.startsWith("Q:")) return ref;
        if (ref.startsWith("J:") || ref.startsWith("H:")) {
            String n = ref.substring(ref.lastIndexOf(':') + 1);
            return n.matches("\\d+") ? ref.charAt(0) + ":" + n : "";
        }
        return "";
    }

    /** وزن السطر = عدد حروفه دون الحركات والمسافات (تقريب لزمن قراءته) */
    static int weight(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.isWhitespace(ch)) continue;
            if ((ch >= '\u064B' && ch <= '\u065F') || ch == '\u0670' || (ch >= '\u06D6' && ch <= '\u06ED')) continue;
            n++;
        }
        return Math.max(1, n);
    }

    /** السطر الذي يُقرأ عند نسبة frac (0..1) من مدة المقطع */
    static int lineAt(int[] w, double frac) {
        if (w.length == 0) return -1;
        long total = 0;
        for (int x : w) total += x;
        double target = Math.max(0, Math.min(1, frac)) * total;
        long acc = 0;
        for (int i = 0; i < w.length; i++) {
            acc += w[i];
            if (target < acc) return i;
        }
        return w.length - 1;
    }

    static int[] weights(List<String> lines) {
        int[] w = new int[lines.size()];
        for (int i = 0; i < w.length; i++) w[i] = weight(lines.get(i));
        return w;
    }

    static int[] adhanWeights() {
        int[] w = new int[ADHAN.length];
        for (int i = 0; i < w.length; i++) w[i] = weight(ADHAN[i]) * ADHAN_REP[i];
        return w;
    }

    /** ما يُشغَّل الآن */
    static final class Now {
        JSONObject slot;
        int file;          // رقم المقطع داخل البرنامج
        long offset;       // الموضع داخل المقطع (ملي ثانية)
        long fileDur;      // مدة المقطع
        long elapsed, total;
        String key() { return slot.optLong("s") + "#" + file; }
        JSONObject item() { JSONArray a = slot.optJSONArray("a"); return a == null ? null : a.optJSONObject(file); }
    }

    /** يبحث في الجدول عن البرنامج القائم في اللحظة now */
    static Now current(JSONArray prog, long now) {
        if (prog == null) return null;
        for (int i = 0; i < prog.length(); i++) {
            JSONObject s = prog.optJSONObject(i);
            if (s == null) continue;
            long st = s.optLong("s"), en = s.optLong("e");
            if (now < st || now >= en) continue;
            Now n = new Now();
            n.slot = s;
            n.elapsed = now - st;
            n.total = en - st;
            JSONArray a = s.optJSONArray("a");
            long t = n.elapsed;
            n.file = 0;
            if (a != null) for (int k = 0; k < a.length(); k++) {
                long d = Math.max(1, a.optJSONObject(k).optLong("d"));
                if (t < d || k == a.length() - 1) { n.file = k; n.offset = Math.min(t, d); n.fileDur = d; break; }
                t -= d;
            }
            return n;
        }
        return null;
    }

    // ================================================================ جهة الهاتف: بناء الجدول
    /** نهاية البرنامج الفعلية كما يحسبها مشغّل الهاتف: لا يتجاوز مدته ولا يقترب من الأذان التالي */
    static long end(Config c, Planner pl, Planner.Slot s) {
        long natural = s.start + s.durMs;
        if (s.kind == Planner.ADHAN) return natural;
        long stop = s.stopAt;
        long na = pl.nextAdhanAfter(s.start + 1);
        if (na != Long.MAX_VALUE) {
            long lim = na - c.guardMin * 60_000L;
            if (stop == 0 || lim < stop) stop = lim;
        }
        return stop > 0 ? Math.min(stop, natural) : natural;
    }

    /** جدول البرنامج لثلاثة أيام. net=true يسمح بالبحث عن الروابط المباشرة عبر الإنترنت (في الخلفية فقط) */
    static JSONArray build(Context c, boolean net) {
        JSONArray out = new JSONArray();
        try {
            Config cfg = Store.get(c);
            Planner pl = Store.planner(c);
            long from = pl.at(LocalDate.now(), 0) - 6 * 3_600_000L, to = from + DAYS * 86_400_000L;
            int budget = net ? 6 : 0;   // عدد التسجيلات الجديدة التي تُحلَّل في هذا الإرسال (الباقي في الإرسال التالي)
            for (Planner.Slot s : pl.range(from, to)) {
                if (s.skipped) continue;
                long e = end(cfg, pl, s);
                if (e <= s.start + 5000) continue;
                JSONArray a = new JSONArray();
                boolean all = true;
                for (String id : s.audio) {
                    AudioItem it = cfg.audio(id);
                    if (it == null || a.length() >= 40) continue;
                    String u = url(c, it, net);
                    if (!u.startsWith("https://") || u.length() > 600) u = "";   // القاعدة تقبل الروابط الآمنة فقط
                    if (u.isEmpty()) all = false;
                    String tk = textKey(it.ref, s.kind == Planner.ADHAN);
                    JSONObject x = new JSONObject().put("t", cut(it.title, 80)).put("d", Math.max(1000, it.durationMs)).put("tx", tk);
                    if (!u.isEmpty()) x.put("u", u);
                    // توقيت الأسطر من صوت القارئ نفسه (يُحسب مرة لكل تسجيل ويُحفظ)
                    if (!tk.isEmpty()) {
                        int[] n = new int[2];
                        String ts = TvSyncAudio.timing(c, it, tk, budget > 0, n);
                        if (n[1] == 1) budget--;
                        if (!ts.isEmpty() && ts.length() <= 8000) { x.put("ts", ts).put("tn", n[0]); TvLive.pre(c, x, it, tk); }
                    }
                    a.put(x);
                }
                if (a.length() == 0) continue;
                JSONObject j = new JSONObject().put("s", s.start).put("e", e).put("k", s.kind).put("t", cut(s.title, 80)).put("a", a);
                if (s.kind == Planner.ADHAN) j.put("p", s.prayer);
                if (all) j.put("sc", true);
                out.put(j);
                if (out.length() >= 60) break;
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static String cut(String s, int n) { return s == null ? "" : s.length() <= n ? s : s.substring(0, n); }

    /** رابط المقطع المباشر: من مصدر تنزيله، أو من فهرس مكتبة التطبيق حسب ربطه. فارغ للملفات الشخصية */
    static String url(Context c, AudioItem a, boolean net) {
        String link = a.src == null ? "" : a.src;
        if (link.isEmpty()) link = catalogLink(c, a);
        if (link.isEmpty()) return "";
        if (link.startsWith("http")) return link;
        if (!link.startsWith("ia:")) return "";
        String key = "u:" + link;
        String cached = Store.state(c).getString(key, "");
        if (!cached.isEmpty() || !net) return cached;
        try {
            String u = Media.resolve(c, link);
            if (u != null && u.startsWith("http")) {
                Store.state(c).edit().putString(key, u).apply();
                return u;
            }
        } catch (Exception ignored) { }
        return "";
    }

    private static String catalogLink(Context c, AudioItem a) {
        if (a.ref == null || a.ref.isEmpty()) return "";
        String byRef = null;
        int n = 0;
        for (Content.CatalogEntry e : Content.catalog(c)) {
            boolean match = "muezzin".equals(e.kind) ? a.ref.equals("M:" + e.id) : a.ref.equals(e.ref);
            if (!match) continue;
            if (e.name != null && e.name.equals(a.title)) return e.url;
            byRef = e.url;
            n++;
        }
        return n == 1 ? byRef : "";
    }

    /**
     * هل يسكت هاتف المسؤول عن هذا البرنامج لأن الشاشة تشغّله؟
     * فقط إن اختار «الصوت من الشاشة» وأرسل البيانات للشاشة، وكانت كل مقاطع البرنامج لها روابط،
     * ولم تكن شاشة الجامع مفتوحة على هذا الجهاز نفسه (فيبقى هو المشغّل).
     */
    static boolean screenPlays(Context c, Planner.Slot s) {
        if (s == null || mode(c) != SCREEN || MosqueTvActivity.active) return false; // لم يعد مستخدماً: الصوت من الهاتف دائماً
        if (Store.state(c).getLong("tvPubAt", 0) == 0 || MosqueNews.myCode(c).isEmpty()) return false;
        Config cfg = Store.get(c);
        int n = 0;
        for (String id : s.audio) {
            AudioItem it = cfg.audio(id);
            if (it == null) continue;
            String u = url(c, it, false);
            if (!u.startsWith("https://") || u.length() > 600) return false;
            n++;
        }
        return n > 0;
    }

    // ================================================================ النصوص المرافقة (أندرويد)

    /** أسطر النص المرافق لمفتاح النص (فارغة إن لم يوجد) */
    static List<String> lines(Context c, String tx) {
        List<String> l = new ArrayList<>();
        if (tx == null || tx.isEmpty() || "A".equals(tx)) return l;
        try {
            if (tx.startsWith("D:")) {
                for (Content.Block b : Content.blocks(c, tx.substring(2))) if (b.type == 'a' && !b.text.trim().isEmpty()) l.add(b.text.trim());
            } else if (tx.startsWith("Q:")) {
                int n = Integer.parseInt(tx.substring(2));
                String[] ay = Content.surahAyat(c, n);
                String bas = Content.quran(c)[0];
                for (int i = 0; i < ay.length; i++) ayah(l, n, i + 1, ay[i], bas);
            } else if (tx.startsWith("J:") || tx.startsWith("H:")) {
                int n = Integer.parseInt(tx.substring(2));
                String[] q = Content.quran(c);
                List<Content.Surah> ss = Content.surahs(c);
                for (int[] sa : QuranParts.ayahs(c, tx.charAt(0), n)) ayah(l, sa[0], sa[1], q[ss.get(sa[0] - 1).firstLine + sa[1] - 1], q[0]);
            }
        } catch (Exception ignored) { }
        return l;
    }

    /** يضيف أسطر آية، ويفصل البسملة في أول السورة (نص Tanzil يضعها في أول الآية الأولى) */
    static void ayah(List<String> l, int surah, int a, String t, String basmala) {
        String num = " ﴿" + MosqueTvActivity.ar(String.valueOf(a)) + "﴾";
        if (a != 1 || surah == 1 || surah == 9) { l.add(t + num); return; }
        l.add(basmala);
        String rest = t.startsWith(basmala) ? t.substring(basmala.length()).trim() : t;
        l.add(rest + num);
    }

    /** وصف قصير لنوع البرنامج */
    static String icon(String tx, int kind) {
        if (kind == Planner.ADHAN || "A".equals(tx)) return "📢";
        if (tx.startsWith("Q:") || tx.startsWith("J:") || tx.startsWith("H:")) return "📖";
        if (tx.startsWith("D:")) return "🤲";
        return "🔊";
    }
}
