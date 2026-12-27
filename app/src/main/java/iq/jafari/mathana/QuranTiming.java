package iq.jafari.mathana;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import iq.jafari.mathana.core.Models.AudioItem;

/**
 * توقيت آيات السورة الدقيق لتلاوات mp3quran.net: الموقع ينشر لمئات القرّاء وقتَ بداية كل آية ونهايتها
 * في ملف السورة نفسه (ayat_timing)، فتتطابق الكتابة على الشاشة مع صوت القارئ آيةً بآية بلا تقدير.
 * يُعاد "" إن لم يكن القارئ من القرّاء الذين لهم توقيت، أو تعذّر الاتصال (فيُستعمل التقدير من الوقفات).
 */
final class QuranTiming {
    private QuranTiming() { }

    private static final String API = "https://www.mp3quran.net/api/v3/ayat_timing";

    /** هل التسجيل من mp3quran.net (فيُجرَّب له التوقيت الدقيق) */
    static boolean supported(AudioItem a) {
        return a != null && a.src != null && a.src.contains("mp3quran.net/") && a.src.toLowerCase().endsWith(".mp3");
    }

    /**
     * @param surah رقم السورة
     * @param lines عدد أسطر الشاشة (الآيات، وسطر للبسملة في أول كل سورة عدا الفاتحة والتوبة)
     */
    static String timing(Context c, AudioItem a, int surah, int lines, int ayat) {
        if (!supported(a)) return "";
        SharedPreferences sp = c.getSharedPreferences("tvsync", Context.MODE_PRIVATE);
        String miss = "qmiss_" + a.src;
        if (System.currentTimeMillis() - sp.getLong(miss, 0) < 6 * 3600_000L) return "";
        try {
            int read = readId(c, folder(a.src));
            if (read <= 0) { sp.edit().putLong(miss, System.currentTimeMillis()).apply(); return ""; }
            JSONArray t = new JSONArray(get(API + "?surah=" + surah + "&read=" + read));
            long[] st = new long[ayat + 1], en = new long[ayat + 1];
            java.util.Arrays.fill(st, -1);
            long bas = -1, last = 0;
            for (int i = 0; i < t.length(); i++) {
                JSONObject o = t.getJSONObject(i);
                int k = o.optInt("ayah", -1);
                long s = o.optLong("start_time", -1), e = o.optLong("end_time", -1);
                if (k == 0) { bas = s; continue; }
                if (k < 1 || k > ayat || s < 0) continue;
                st[k] = s;
                en[k] = e;
                last = Math.max(last, e);
            }
            for (int k = 1; k <= ayat; k++) if (st[k] < 0) { sp.edit().putLong(miss, System.currentTimeMillis()).apply(); return ""; }
            boolean hasBas = surah != 1 && surah != 9;
            if (lines != ayat + (hasBas ? 1 : 0)) return "";
            TvSync.Result r = new TvSync.Result();
            r.starts = new double[lines];
            int j = 0;
            if (hasBas) {
                // البسملة داخل وقت الآية الأولى في هذه البيانات (إلا إن جاءت منفصلة برقم ٠):
                // تُقسم المدة بنسبة عدد الحروف مع ميل للبسملة لأن القرّاء يتأنّون فيها
                long s1 = st[1], e1 = en[1] > s1 ? en[1] : (ayat > 1 ? st[2] : s1 + 8000);
                if (bas >= 0 && bas < s1) {
                    r.starts[j++] = bas / 1000.0;
                } else {
                    String[] ay = Content.surahAyat(c, surah);
                    String b = Content.quran(c)[0];
                    String first = ay[0].startsWith(b) ? ay[0].substring(b.length()) : ay[0];
                    double wb = TvProgram.weight(b) * 1.3, wa = Math.max(1, TvProgram.weight(first));
                    double split = s1 + (e1 - s1) * wb / (wb + wa);
                    r.starts[j++] = s1 / 1000.0;
                    st[1] = Math.round(split);
                }
            }
            for (int k = 1; k <= ayat; k++) r.starts[j++] = st[k] / 1000.0;
            r.end = (last > 0 ? last : (a.durationMs > 0 ? a.durationMs : st[ayat] + 8000)) / 1000.0;
            if (r.end <= r.starts[lines - 1]) r.end = r.starts[lines - 1] + 5;
            return TvSync.encode(r);
        } catch (Exception e) {
            return "";
        }
    }

    /** مجلد التلاوة على الخادم، مثل https://server7.mp3quran.net/basit */
    static String folder(String src) {
        String s = src.replace("http://", "https://");
        int k = s.lastIndexOf('/');
        return k > 0 ? s.substring(0, k) : s;
    }

    /** رقم القارئ في واجهة التوقيت حسب مجلد تلاوته، من قائمة تُحفظ أسبوعاً */
    private static synchronized int readId(Context c, String folder) throws Exception {
        File f = new File(c.getFilesDir(), "mp3quran_timing_reads.json");
        String body = null;
        if (f.isFile() && System.currentTimeMillis() - f.lastModified() < 7 * 86_400_000L)
            body = new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        if (body == null) {
            body = get(API + "/reads");
            try (FileOutputStream o = new FileOutputStream(f)) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
        }
        JSONArray l = new JSONArray(body);
        String want = norm(folder);
        for (int i = 0; i < l.length(); i++) {
            JSONObject o = l.getJSONObject(i);
            if (norm(o.optString("folder_url")).equals(want)) return o.optInt("id");
        }
        return 0;
    }

    private static String norm(String u) {
        u = u.trim().toLowerCase().replace("http://", "https://");
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u;
    }

    private static String get(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(20000);
        h.setRequestProperty("User-Agent", "JafariMinaret");
        if (h.getResponseCode() != 200) throw new java.io.IOException("HTTP " + h.getResponseCode());
        try (InputStream in = h.getInputStream()) { return Store.readAll(in); }
    }
}
