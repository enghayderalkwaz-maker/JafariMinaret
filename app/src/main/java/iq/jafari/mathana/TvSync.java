package iq.jafari.mathana;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * مطابقة النص المعروض على الشاشة مع صوت القارئ نفسه، بأي سرعة قراءة.
 *
 * الفكرة: يُحسب منحنى علوّ الصوت كل ٥٠ ملي ثانية، وتُستخرج منه «الوقفات» (حيث يتنفس القارئ أو المؤذن
 * بين الجمل والآيات والفصول) مع قوّة كل وقفة (طولها وعمقها). ثم تُختار لكل سطر وقفةُ بدايته بالبرمجة
 * الديناميكية: مدة كل سطر تقارب طوله النسبي (بنسبة لا بفرق، فلا تهم سرعة القارئ)، والوقفات العميقة
 * مفضّلة. مرور ثانٍ يعيد الحساب بسرعة القارئ المحلية (تأنٍّ في موضع وإسراع في آخر).
 * ويُسمح بمقدمة أو خاتمة في التسجيل لا يقابلها نص (كدعاء بعد الأذان).
 *
 * هذا الصنف خالص (بلا أندرويد) حتى يُختبر على الحاسبة؛ فكّ ترميز الصوت في {@link TvSyncAudio}.
 */
final class TvSync {
    private TvSync() { }

    static final double FR = 0.05;   // ثانية لكل إطار

    /** وقفة: وقت نهايتها (بداية الكلام بعدها) وقوّتها */
    static final class Pause {
        final double t, s;
        Pause(double t, double s) { this.t = t; this.s = s; }
    }

    static final class Result {
        double[] starts;   // بداية كل سطر (ثانية)
        double end;        // نهاية آخر سطر
    }

    static double percentile(float[] e, double p) {
        float[] c = e.clone();
        Arrays.sort(c);
        int i = (int) Math.round(p / 100.0 * (c.length - 1));
        return c[Math.max(0, Math.min(c.length - 1, i))];
    }

    /** الوقفات وبداية الكلام ونهايته. يُعيد null إن كان التسجيل صامتاً أو قصيراً جداً */
    static List<Pause> pauses(float[] e, double[] span) {
        if (e.length < 40) return null;
        double lo = percentile(e, 10), hi = percentile(e, 75);
        if (hi - lo < 4) return null;   // لا تباين كافٍ بين الكلام والسكوت
        double thr = lo + 0.40 * (hi - lo);
        int s0 = -1, s1 = -1;
        for (int i = 0; i < e.length; i++) if (e[i] >= thr) { if (s0 < 0) s0 = i; s1 = i; }
        if (s0 < 0 || s1 - s0 < 40) return null;
        span[0] = s0 * FR;
        span[1] = s1 * FR;
        List<Pause> out = new ArrayList<>();
        int i = s0;
        while (i < s1) {
            if (e[i] < thr) {
                int j = i;
                float mn = e[i];
                while (j < s1 && e[j] < thr) { mn = Math.min(mn, e[j]); j++; }
                double len = (j - i) * FR;
                if (len >= 0.2) {
                    double depth = (hi - mn) / (hi - lo);
                    double d = Math.max(0.2, Math.min(1.5, depth));
                    out.add(new Pause(j * FR, Math.min(3.0, len / 0.4) * d * d));
                }
                i = j;
            } else i++;
        }
        return out;
    }

    /**
     * المطابقة بمرورين. w: الوزن النسبي لكل سطر.
     * freeStart/freeEnd: كلفة ما لا يقابله نص في أول التسجيل (مقدمة) وآخره (خاتمة)، لكل «مدة سطر متوسطة».
     * المقدمة أغلى من الخاتمة لأن أغلب التسجيلات تبدأ بالنص مباشرة.
     */
    static Result align(double[] w, float[] env, double freeStart, double freeEnd) {
        double[] span = new double[2];
        List<Pause> ps = pauses(env, span);
        if (ps == null || w.length == 0) return null;
        Result r1 = dp(w, span[0], span[1], ps, freeStart, freeEnd, null);
        if (r1 == null) return null;
        double[] exp = localExp(w, r1);
        Result r2 = dp(w, span[0], span[1], ps, freeStart, freeEnd, exp);
        return r2 != null ? r2 : r1;
    }

    private static double[] localExp(double[] w, Result r) {
        int n = w.length;
        double[] rate = new double[n];
        for (int i = 0; i < n; i++) {
            double e = i + 1 < n ? r.starts[i + 1] : r.end;
            rate[i] = Math.max(0.01, e - r.starts[i]) / w[i];
        }
        double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 4), b = Math.min(n, i + 5);
            double[] s = Arrays.copyOfRange(rate, a, b);
            Arrays.sort(s);
            out[i] = w[i] * s[s.length / 2];
        }
        return out;
    }

    private static Result dp(double[] w, double start, double end, List<Pause> ps, double freeStart, double free, double[] exp) {
        final double A = 4.0, B = 1.0, INF = 1e18;
        int n = w.length, m = ps.size() + 2;
        double[] T = new double[m], S = new double[m];
        T[0] = start;
        for (int k = 0; k < ps.size(); k++) { T[k + 1] = ps.get(k).t; S[k + 1] = ps.get(k).s; }
        T[m - 1] = end;
        double sumW = 0;
        for (double x : w) sumW += x;
        double mean = (end - start) / n;
        if (exp == null) { exp = new double[n]; for (int i = 0; i < n; i++) exp[i] = w[i] * (end - start) / sumW; }
        double[] prev = new double[m], cur = new double[m];
        int[][] bk = new int[n + 1][];
        // البداية: من أول الكلام، أو بعد مقدمة لا نص لها (بكلفة)
        Arrays.fill(prev, INF);
        prev[0] = 0;
        if (freeStart > 0) for (int k = 1; k < m - 1; k++) prev[k] = freeStart * (T[k] - start) / mean;
        for (int i = 1; i <= n; i++) {
            Arrays.fill(cur, INF);
            int[] b = new int[m];
            double e = exp[i - 1];
            for (int j = 1; j < m; j++) {
                if (i < n && j == m - 1) continue;
                if (i == n && free <= 0 && j != m - 1) continue;
                double best = INF;
                int bj = -1;
                for (int k = j - 1; k >= 0; k--) {
                    double d = T[j] - T[k];
                    if (d > 4 * e + 3) break;
                    if (d < 0.25 * e || prev[k] >= INF) continue;
                    double lg = Math.log(d / e);
                    double c = prev[k] + A * lg * lg - B * S[j];
                    if (c < best) { best = c; bj = k; }
                }
                cur[j] = best;
                b[j] = bj;
            }
            bk[i] = b;
            double[] t = prev; prev = cur; cur = t;
        }
        int j = m - 1;
        if (free > 0) {
            double best = INF;
            for (int k = 1; k < m; k++) {
                if (prev[k] >= INF) continue;
                double c = prev[k] + free * (end - T[k]) / mean;
                if (c < best) { best = c; j = k; }
            }
        }
        if (prev[j] >= INF) return null;
        Result r = new Result();
        r.end = T[j];
        double[] ends = new double[n];
        for (int i = n; i >= 1; i--) {
            ends[i - 1] = T[j];
            j = bk[i][j];
            if (j < 0) return null;
        }
        r.starts = new double[n];
        r.starts[0] = T[j];   // بعد التراجع: نقطة بداية أول سطر (أول الكلام أو بعد المقدمة)
        for (int i = 1; i < n; i++) r.starts[i] = ends[i - 1];
        return r;
    }

    // ---------------------------------------------------------------- الترميز للإرسال
    /** بدايات الأسطر ثم نهاية الأخير، بأعشار الثانية، فروقاً متتالية مفصولة بفواصل */
    static String encode(Result r) {
        StringBuilder b = new StringBuilder();
        long last = 0;
        for (double s : r.starts) {
            long v = Math.round(s * 10);
            b.append(v - last).append(',');
            last = v;
        }
        b.append(Math.round(r.end * 10) - last);
        return b.toString();
    }

    /** فكّ الترميز: مصفوفة طولها عدد الأسطر + ١ (الأخير نهاية آخر سطر)، بالملي ثانية */
    static long[] decode(String s) {
        if (s == null || s.isEmpty()) return null;
        String[] p = s.split(",");
        long[] out = new long[p.length];
        long acc = 0;
        try {
            for (int i = 0; i < p.length; i++) { acc += Long.parseLong(p[i].trim()); out[i] = acc * 100; }
        } catch (Exception e) { return null; }
        return out;
    }

    /** السطر الذي يُقرأ عند الموضع pos (ملي ثانية) حسب التوقيت المحسوب */
    static int lineAt(long[] ts, long pos) {
        int n = ts.length - 1, r = 0;
        for (int i = 0; i < n; i++) if (ts[i] <= pos) r = i; else break;
        return r;
    }

    /** أوزان فصول الأذان مكررةً (الله أكبر ×٤ …): وحدة لكل تكرار، بوزن الجذر التربيعي لعدد الحروف */
    static double[] adhanUnits() {
        int total = 0;
        for (int r : TvProgram.ADHAN_REP) total += r;
        double[] w = new double[total];
        int k = 0;
        for (int i = 0; i < TvProgram.ADHAN.length; i++)
            for (int r = 0; r < TvProgram.ADHAN_REP[i]; r++) w[k++] = Math.sqrt(TvProgram.weight(TvProgram.ADHAN[i]));
        return w;
    }

    /** رقم الفصل من رقم الوحدة (التكرار) */
    static int adhanPhrase(int unit) {
        int acc = 0;
        for (int i = 0; i < TvProgram.ADHAN_REP.length; i++) { acc += TvProgram.ADHAN_REP[i]; if (unit < acc) return i; }
        return TvProgram.ADHAN.length - 1;
    }
}
