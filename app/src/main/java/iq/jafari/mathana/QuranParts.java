package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;

/**
 * أجزاء القرآن وأحزابه: الحدود، والنص، وتكوين صوت الجزء أو الحزب من ملفات الآيات (everyayah.com)
 * بالقارئ المختار، في ملف واحد يُحفظ في المكتبة ويُستعمل في البرامج والختمة المسموعة.
 */
final class QuranParts {
    private QuranParts() {}

    static final char JUZ = 'J', HIZB = 'H';

    /** بداية كل حزب (60) — الحزب الفردي يبدأ مع الجزء */
    static final int[][] HIZBS = {
            {1, 1}, {2, 75}, {2, 142}, {2, 203}, {2, 253}, {3, 15}, {3, 93}, {3, 171}, {4, 24}, {4, 88},
            {4, 148}, {5, 27}, {5, 82}, {6, 36}, {6, 111}, {7, 1}, {7, 88}, {7, 171}, {8, 41}, {9, 34},
            {9, 93}, {10, 26}, {11, 6}, {11, 84}, {12, 53}, {13, 19}, {15, 1}, {16, 51}, {17, 1}, {17, 99},
            {18, 75}, {20, 1}, {21, 1}, {22, 1}, {23, 1}, {24, 21}, {25, 21}, {26, 111}, {27, 56}, {28, 51},
            {29, 46}, {31, 22}, {33, 31}, {34, 24}, {36, 28}, {37, 145}, {39, 32}, {40, 41}, {41, 47}, {43, 24},
            {46, 1}, {48, 18}, {51, 31}, {55, 1}, {58, 1}, {62, 1}, {67, 1}, {72, 1}, {78, 1}, {87, 1}};

    static int count(char kind) { return kind == HIZB ? 60 : 30; }
    static int[][] starts(char kind) { return kind == HIZB ? HIZBS : KhatmaActivity.JUZ; }
    static String kindName(char kind) { return kind == HIZB ? "الحزب" : "الجزء"; }

    /** آيات الجزء/الحزب رقم n (يبدأ من 1): قائمة {سورة، آية} */
    static List<int[]> ayahs(Context c, char kind, int n) throws Exception {
        int[][] st = starts(kind);
        int[] from = st[n - 1];
        int[] to = n < st.length ? st[n] : new int[]{115, 1};
        List<Content.Surah> ss = Content.surahs(c);
        List<int[]> out = new ArrayList<>();
        int s = from[0], a = from[1];
        while (s < to[0] || (s == to[0] && a < to[1])) {
            if (s > 114) break;
            out.add(new int[]{s, a});
            a++;
            if (a > ss.get(s - 1).ayahs) { s++; a = 1; }
        }
        return out;
    }

    /** «من البقرة ٢٥٣ إلى آل عمران ٩٢» */
    static String range(Context c, char kind, int n) {
        try {
            List<int[]> l = ayahs(c, kind, n);
            List<Content.Surah> ss = Content.surahs(c);
            int[] f = l.get(0), t = l.get(l.size() - 1);
            return "من " + ss.get(f[0] - 1).name + " " + f[1] + " إلى " + ss.get(t[0] - 1).name + " " + t[1] + " · " + l.size() + " آية";
        } catch (Exception e) { return ""; }
    }

    static String ref(String folder, char kind, int n) { return kind + ":" + folder + ":" + n; }

    static AudioItem audioFor(Config c, String folder, char kind, int n) {
        String r = ref(folder, kind, n);
        for (AudioItem a : c.library) if (r.equals(a.ref) && new File(a.file).exists()) return a;
        return null;
    }

    // ---------------------------------------------------------------- التنزيل
    interface Progress { void on(int done, int total, String msg); }

    /** يحذف وسوم ID3 من بداية ملف MP3 ونهايته ليُدمج الملفات بلا تشويش */
    static byte[] stripId3(byte[] b) {
        int s = 0, e = b.length;
        if (e > 10 && b[0] == 'I' && b[1] == 'D' && b[2] == '3') {
            int size = ((b[6] & 0x7f) << 21) | ((b[7] & 0x7f) << 14) | ((b[8] & 0x7f) << 7) | (b[9] & 0x7f);
            s = Math.min(e, 10 + size + ((b[5] & 0x10) != 0 ? 10 : 0));
        }
        if (e - s > 128 && b[e - 128] == 'T' && b[e - 127] == 'A' && b[e - 126] == 'G') e -= 128;
        byte[] o = new byte[Math.max(0, e - s)];
        System.arraycopy(b, s, o, 0, o.length);
        return o;
    }

    static byte[] fetch(String url) throws Exception {
        Exception last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            HttpURLConnection h = null;
            try {
                h = (HttpURLConnection) new URL(url).openConnection();
                h.setConnectTimeout(15000);
                h.setReadTimeout(30000);
                h.setRequestProperty("User-Agent", "JafariMinaret");
                if (h.getResponseCode() != 200) throw new Exception("HTTP " + h.getResponseCode());
                try (InputStream in = h.getInputStream()) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[32 * 1024];
                    int r;
                    while ((r = in.read(buf)) > 0) bo.write(buf, 0, r);
                    return bo.toByteArray();
                }
            } catch (Exception ex) {
                last = ex;
                Thread.sleep(800L * (attempt + 1));
            } finally {
                if (h != null) h.disconnect();
            }
        }
        throw last;
    }

    /** يكوّن ملف الجزء/الحزب (يعمل في خيط خلفي). يعيد العنصر المضاف أو يرمي خطأ */
    static AudioItem build(Context ctx, int reciter, char kind, int n, Progress pr, boolean[] cancel) throws Exception {
        String folder = QuranTools.RECITERS[reciter][0];
        Config c = Store.get(ctx);
        AudioItem have = audioFor(c, folder, kind, n);
        if (have != null) return have;
        List<int[]> l = ayahs(ctx, kind, n);
        File dir = new File(ctx.getFilesDir(), "audio");
        dir.mkdirs();
        File tmp = new File(dir, "part_" + kind + n + "_" + reciter + ".tmp");
        File out = new File(dir, String.format(Locale.US, "quran_%s_%c%02d.mp3", folder, kind, n));
        String base = "https://everyayah.com/data/" + folder + "/";
        byte[] basmala = null;
        List<Integer> seg = new ArrayList<>();   // حجم كل مقطع بترتيب أسطر النص (البسملة سطر مستقل)
        List<Double> dur = new ArrayList<>();    // مدة كل مقطع من عدّ إطاراته (الأدق)
        try (OutputStream os = new FileOutputStream(tmp)) {
            for (int i = 0; i < l.size(); i++) {
                if (cancel != null && cancel[0]) throw new InterruptedException("أُلغي");
                int s = l.get(i)[0], a = l.get(i)[1];
                if (a == 1 && s != 1 && s != 9) {
                    if (basmala == null) basmala = stripId3(fetch(base + "001001.mp3"));
                    os.write(basmala);
                    seg.add(basmala.length);
                    dur.add(Mp3Seg.duration(basmala));
                }
                byte[] ab = stripId3(fetch(base + String.format(Locale.US, "%03d%03d.mp3", s, a)));
                os.write(ab);
                seg.add(ab.length);
                dur.add(Mp3Seg.duration(ab));
                if (pr != null) pr.on(i + 1, l.size(), "");
            }
        } catch (Exception e) {
            tmp.delete();
            throw e;
        }
        if (out.exists()) out.delete();
        if (!tmp.renameTo(out)) throw new Exception("تعذّر حفظ الملف");
        AudioItem it = new AudioItem();
        it.title = kindName(kind) + " " + n + " — " + QuranTools.RECITERS[reciter][1];
        it.category = 1;
        it.file = out.getAbsolutePath();
        it.ref = ref(folder, kind, n);
        it.durationMs = Media.probe(out);
        exactTiming(ctx, it, folder, seg, dur);
        synchronized (Store.class) {
            Config cc = Store.get(ctx);
            cc.library.add(it);
            Store.save(ctx);
        }
        return it;
    }

    /**
     * توقيت دقيق لأسطر الجزء/الحزب على الشاشة: كل آية ملف مستقل بمعدّل ثابت (مثل 128kbps)،
     * فبداية كل آية = مجموع أحجام ما قبلها ÷ المعدّل. يُحفظ في ذاكرة التوقيت بدل التقدير من علوّ الصوت.
     */
    static void exactTiming(Context ctx, AudioItem it, String folder, List<Integer> seg, List<Double> dur) {
        try {
            String tx0 = TvProgram.textKey(it.ref, false);
            // الأدق دائماً: مدة كل آية من عدّ إطارات ملفها نفسه، فبداية كل آية = مجموع مدد ما قبلها
            boolean ok = dur != null && dur.size() == seg.size() && !tx0.isEmpty()
                    && TvSyncAudio.weights(ctx, tx0).length == seg.size();
            for (int i = 0; ok && i < dur.size(); i++) if (dur.get(i) <= 0) ok = false;
            if (ok) {
                TvSync.Result r = new TvSync.Result();
                r.starts = new double[seg.size()];
                double t = 0;
                for (int i = 0; i < seg.size(); i++) { r.starts[i] = t; t += dur.get(i); }
                r.end = t;
                TvSyncAudio.store(ctx, it, tx0, seg.size(), TvSync.encode(r));
                return;
            }
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)kbps").matcher(folder);
            if (!m.find()) return;
            double bytesPerSec = Integer.parseInt(m.group(1)) * 1000 / 8.0;
            String tx = TvProgram.textKey(it.ref, false);
            if (tx.isEmpty() || TvSyncAudio.weights(ctx, tx).length != seg.size()) return;
            // الأدق: حدود الآيات من إطارات المعلومات في الملف نفسه
            String exact = TvSyncAudio.exactParts(it, seg.size());
            if (!exact.isEmpty()) { TvSyncAudio.store(ctx, it, tx, seg.size(), exact); return; }
            double total = 0;
            for (int b : seg) total += b;
            // تصحيح بسيط بمدة الملف الفعلية إن عُرفت (رؤوس الإطارات وما شابه)
            double scale = it.durationMs > 0 && total > 0 ? (it.durationMs / 1000.0) / (total / bytesPerSec) : 1;
            if (scale < 0.8 || scale > 1.25) scale = 1;
            TvSync.Result r = new TvSync.Result();
            r.starts = new double[seg.size()];
            double t = 0;
            for (int i = 0; i < seg.size(); i++) { r.starts[i] = t; t += seg.get(i) / bytesPerSec * scale; }
            r.end = t;
            TvSyncAudio.store(ctx, it, tx, seg.size(), TvSync.encode(r));
        } catch (Throwable ignored) { }
    }

    /** تنزيل عدة أجزاء/أحزاب بنافذة تقدّم وإلغاء */
    static void download(Activity a, int reciter, char kind, List<Integer> parts, Consumer<Integer> done) {
        if (Media.wifiOnly(a) && !Media.onWifi(a)) {
            Ui.info(a, "التنزيل عبر Wi-Fi فقط", "أنت غير متصل بشبكة Wi-Fi. اتصل بها أو أطفئ الخيار من «إدارة التنزيلات».");
            return;
        }
        LinearLayout v = Ui.vbox(a);
        int p = Ui.dp(a, 18);
        v.setPadding(p, p, p, p);
        TextView msg = Ui.text(a, "جارٍ التحضير…", 15, false, Ui.INK);
        ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        v.addView(msg);
        v.addView(bar);
        boolean[] cancel = {false};
        AlertDialog d = new AlertDialog.Builder(a).setTitle("تنزيل التلاوة — " + QuranTools.RECITERS[reciter][1])
                .setView(v).setCancelable(false)
                .setNegativeButton("إلغاء", (x, w) -> cancel[0] = true).show();
        new Thread(() -> {
            int ok = 0;
            String err = null;
            for (int k = 0; k < parts.size() && !cancel[0]; k++) {
                final int idx = k, n = parts.get(k);
                try {
                    build(a, reciter, kind, n, (dn, tot, m) -> a.runOnUiThread(() -> {
                        msg.setText(kindName(kind) + " " + n + "  (" + (idx + 1) + " من " + parts.size() + ")\nالآية " + dn + " من " + tot);
                        bar.setProgress((int) (1000L * (idx * tot + dn) / ((long) parts.size() * tot)));
                    }), cancel);
                    ok++;
                } catch (Exception e) {
                    if (!cancel[0]) err = e.getMessage();
                    break;
                }
            }
            final int fok = ok;
            final String ferr = err;
            a.runOnUiThread(() -> {
                try { d.dismiss(); } catch (Exception ignored) { }
                Scheduler.scheduleNext(a);
                if (ferr != null) Ui.info(a, "توقّف التنزيل", "اكتمل " + fok + " من " + parts.size() + ".\nالسبب: " + ferr + "\nتحقق من الإنترنت ثم أعد المحاولة؛ ما اكتمل محفوظ.");
                else if (cancel[0]) Ui.info(a, "أُلغي التنزيل", "اكتمل " + fok + " من " + parts.size() + "، وما اكتمل محفوظ.");
                if (done != null) done.accept(fok);
            });
        }).start();
    }
}
