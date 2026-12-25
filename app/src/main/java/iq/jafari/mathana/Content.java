package iq.jafari.mathana;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * المحتوى المكتوب داخل التطبيق:
 *  - الأدعية والزيارات والأعمال (assets/duas.json) تُقسَّم عند أول استخدام إلى ملفات صغيرة لكل نص.
 *  - المصحف (assets/quran-uthmani.txt — نص مشروع Tanzil بلا تعديل).
 *  - فهرس الأصوات (assets/catalog.json + نسخة محدَّثة من الإنترنت).
 */
public final class Content {
    private Content() {}

    private static final int DUA_DATA_VERSION = 1;

    public static final class Item {
        public String id, cat, title, titleEn;
        public List<String> days = new ArrayList<>();
    }

    /** [نوع, نص]: a = نص يُقرأ، h = عنوان قسم، n = ملاحظة عربية، e = ملاحظة إنجليزية */
    public static final class Block {
        public final char type;
        public final String text;
        /** رقم الآية لكتل القرآن (0 لغيرها) */
        public int ayah;
        /** رقم السورة لكتل القرآن (يفرّق بين آيات السور في قراءة الجزء/الحزب) */
        public int surah;
        Block(char t, String x) { type = t; text = x; }
    }

    public static final class Surah {
        public int n, ayahs, firstLine;
        public String name;
    }

    public static final class CatalogEntry {
        public String id, name, url, ref, kind; // kind: muezzin | audio
    }

    private static List<Item> items;
    private static Map<String, String> catNames;
    private static List<Surah> surahs;
    private static String[] quranLines;

    // ================================================================ الأدعية والزيارات
    public static synchronized List<Item> items(Context c) throws Exception {
        if (items != null) return items;
        File dir = new File(c.getFilesDir(), "duas");
        File index = new File(dir, "index.json");
        // يُعاد التقسيم مع كل تحديث للتطبيق، فيصل أي تعديل في نصوص الأدعية دون نسيان رفع رقم البيانات
        if (!index.exists() || Store.state(c).getInt("duaDataVersion", 0) != DUA_DATA_VERSION
                || Store.state(c).getInt("duaDataApp", 0) != BuildConfig.VERSION_CODE) explode(c, dir);
        JSONObject o = new JSONObject(readFile(index));
        catNames = new LinkedHashMap<>();
        JSONObject cats = o.getJSONObject("cats");
        Iterator<String> it = cats.keys();
        while (it.hasNext()) { String k = it.next(); catNames.put(k, cats.getString(k)); }
        JSONArray arr = o.getJSONArray("items");
        List<Item> l = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject j = arr.getJSONObject(i);
            Item x = new Item();
            x.id = j.getString("id"); x.cat = j.getString("c"); x.title = j.getString("t"); x.titleEn = j.optString("te");
            JSONArray d = j.optJSONArray("d");
            if (d != null) for (int k = 0; k < d.length(); k++) x.days.add(d.getString(k));
            l.add(x);
        }
        items = l;
        return items;
    }

    public static Map<String, String> categories(Context c) throws Exception {
        items(c);
        return catNames;
    }

    public static Item item(Context c, String id) throws Exception {
        for (Item x : items(c)) if (x.id.equals(id)) return x;
        return null;
    }

    public static List<Block> blocks(Context c, String id) throws Exception {
        File f = new File(new File(c.getFilesDir(), "duas"), safe(id) + ".json");
        JSONArray arr = new JSONArray(readFile(f));
        List<Block> l = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONArray b = arr.getJSONArray(i);
            String t = b.getString(0);
            l.add(new Block(t.isEmpty() ? 'a' : t.charAt(0), clean(b.getString(1))));
        }
        return l;
    }

    /** تقسيم الملف الكبير مرة واحدة إلى فهرس + ملف لكل نص */
    private static void explode(Context c, File dir) throws Exception {
        dir.mkdirs();
        String all;
        try (InputStream in = c.getAssets().open("duas.json")) { all = Store.readAll(in); }
        JSONObject o = new JSONObject(all);
        JSONArray arr = o.getJSONArray("items");
        JSONArray idx = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject j = arr.getJSONObject(i);
            writeFile(new File(dir, safe(j.getString("id")) + ".json"), j.getJSONArray("b").toString());
            j.remove("b");
            idx.put(j);
        }
        JSONObject index = new JSONObject();
        index.put("cats", o.getJSONObject("cats"));
        index.put("source", o.optString("source"));
        index.put("items", idx);
        writeFile(new File(dir, "index.json"), index.toString());
        Store.state(c).edit().putInt("duaDataVersion", DUA_DATA_VERSION).putInt("duaDataApp", BuildConfig.VERSION_CODE).apply();
    }

    private static String safe(String id) { return id.replaceAll("[^A-Za-z0-9._-]", "_"); }

    // ================================================================ القرآن
    public static synchronized List<Surah> surahs(Context c) throws Exception {
        if (surahs != null) return surahs;
        String s;
        try (InputStream in = c.getAssets().open("surahs.json")) { s = Store.readAll(in); }
        JSONArray a = new JSONArray(s);
        List<Surah> l = new ArrayList<>();
        int line = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.getJSONObject(i);
            Surah x = new Surah();
            x.n = j.getInt("n"); x.name = j.getString("name"); x.ayahs = j.getInt("ayahs"); x.firstLine = line;
            line += x.ayahs;
            l.add(x);
        }
        surahs = l;
        return surahs;
    }

    public static synchronized String[] quran(Context c) throws Exception {
        if (quranLines != null) return quranLines;
        String s;
        try (InputStream in = c.getAssets().open("quran-uthmani.txt")) { s = Store.readAll(in); }
        String[] all = s.split("\n");
        String[] out = new String[6236];
        int k = 0;
        for (String l : all) {
            if (k >= out.length) break;
            if (l.trim().isEmpty() || l.startsWith("#")) continue;
            out[k++] = l.trim();
        }
        quranLines = out;
        return quranLines;
    }

    public static String[] surahAyat(Context c, int n) throws Exception {
        Surah s = surahs(c).get(n - 1);
        String[] q = quran(c);
        String[] r = new String[s.ayahs];
        System.arraycopy(q, s.firstLine, r, 0, s.ayahs);
        return r;
    }

    public static String tanzilNotice(Context c) {
        try (InputStream in = c.getAssets().open("quran-uthmani.txt")) {
            String s = Store.readAll(in);
            int i = s.indexOf("#=====");
            return i >= 0 ? s.substring(i) : "";
        } catch (Exception e) { return ""; }
    }

    // ================================================================ فهرس الأصوات
    public static List<CatalogEntry> catalog(Context c) {
        List<CatalogEntry> l = new ArrayList<>();
        String s = null;
        File f = new File(c.getFilesDir(), "catalog.json");
        try {
            // نأخذ الأحدث (أكبر v) بين النسخة المحمّلة من الإنترنت والنسخة المدمجة في التطبيق،
            // حتى لا تغطي نسخة قديمة محفوظة على فهرس أحدث جاء مع تحديث التطبيق.
            String asset;
            try (InputStream in = c.getAssets().open("catalog.json")) { asset = Store.readAll(in); }
            s = asset;
            if (f.exists()) {
                String local = readFile(f);
                try { if (new JSONObject(local).optInt("v", 0) >= new JSONObject(asset).optInt("v", 0)) s = local; }
                catch (Exception ignored) { }
            }
            JSONObject o = new JSONObject(s);
            add(l, o.optJSONArray("muezzins"), "muezzin");
            add(l, o.optJSONArray("audio"), "audio");
        } catch (Exception ignored) { }
        return l;
    }

    private static void add(List<CatalogEntry> l, JSONArray a, String kind) {
        if (a == null) return;
        for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.optJSONObject(i);
            if (j == null) continue;
            String url = j.optString("url", "");
            if (!url.startsWith("http") && !url.startsWith("ia:")) continue;
            CatalogEntry e = new CatalogEntry();
            e.kind = kind; e.url = url;
            e.id = j.optString("id", Integer.toString(url.hashCode()));
            e.name = j.optString("name", "");
            e.ref = j.optString("ref", "");
            l.add(e);
        }
    }

    public static void saveCatalog(Context c, String json) throws Exception {
        new JSONObject(json); // تحقق من الصيغة قبل الحفظ
        writeFile(new File(c.getFilesDir(), "catalog.json"), json);
    }

    // ================================================================ أدوات
    static String readFile(File f) throws Exception {
        try (InputStream in = new FileInputStream(f)) { return Store.readAll(in); }
    }

    static void writeFile(File f, String s) throws Exception {
        File tmp = new File(f.getPath() + ".tmp");
        try (OutputStream o = new FileOutputStream(tmp)) { o.write(s.getBytes(StandardCharsets.UTF_8)); }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
    }

    // ---------------------------------------------------------------- روابط داخل النصوص
    /*
     * بعض ملاحظات الأدعية تحوي روابط بصيغة [النص](المعرّف)، مثل [سورة الفاتحة](A5).
     * المعرّف A<n> (n ≥ 5) يعني السورة رقم n − 4، وA<n>#L<m> الآية m منها، وA4 آية الكرسي.
     * تُعرض هذه الروابط نصاً نظيفاً قابلاً للنقر بدل الرموز.
     */
    private static final java.util.regex.Pattern LINK = java.util.regex.Pattern.compile("\\[([^\\]]+)\\]\\(([^)\\s]+)\\)");

    /** النص بلا رموز الروابط */
    public static String plain(String t) {
        if (t == null || t.indexOf("](") < 0) return t;
        return LINK.matcher(t).replaceAll("$1");
    }

    /** النص مع روابط قابلة للنقر (تفتح السورة أو الدعاء المقصود) */
    // ---------------------------------------------------------------- لفظ الجلالة
    private static final String DIA = "[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]*";
    private static final String LET = "\\u0621-\\u064A\\u0671-\\u06D3";
    /** الله، لله، بالله، تالله، فلله، آلله، اللهمّ… مع حركات الرسم العثماني، ولا يدخل فيه «اللهو» ونحوه */
    static final java.util.regex.Pattern JALALA = java.util.regex.Pattern.compile(
            "(?<![" + LET + "][\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]{0,6})"
                    + "(?:[\\u0648\\u0641\\u0628\\u062A\\u0643\\u0644\\u0623\\u0621]" + DIA + "){0,2}"
                    + "(?:[\\u0627\\u0671\\u0623\\u0622]" + DIA + ")?\\u0644" + DIA + "\\u0644\\u0651" + DIA + "\\u0647" + DIA
                    + "(?:\\u0645" + DIA + ")?(?![" + LET + "])");

    /** يلوّن لفظ الجلالة في نص القرآن */
    public static CharSequence jalala(CharSequence t, int color) {
        if (t == null) return null;
        android.text.SpannableStringBuilder sb = t instanceof android.text.SpannableStringBuilder ? (android.text.SpannableStringBuilder) t : new android.text.SpannableStringBuilder(t);
        java.util.regex.Matcher m = JALALA.matcher(sb.toString());
        while (m.find()) sb.setSpan(new android.text.style.ForegroundColorSpan(color), m.start(), m.end(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    public static CharSequence linked(android.app.Activity a, String t, int color) {
        if (t == null || t.indexOf("](") < 0) return t;
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        java.util.regex.Matcher m = LINK.matcher(t);
        int last = 0;
        while (m.find()) {
            sb.append(t, last, m.start());
            String label = m.group(1), id = m.group(2);
            int st = sb.length();
            sb.append(label);
            android.content.Intent in = target(a, id);
            if (in != null) {
                final android.content.Intent go = in;
                sb.setSpan(new android.text.style.ClickableSpan() {
                    @Override public void onClick(android.view.View v) { try { a.startActivity(go); } catch (Exception ignored) { } }
                    @Override public void updateDrawState(android.text.TextPaint ds) { ds.setColor(color); ds.setUnderlineText(false); ds.setFakeBoldText(true); }
                }, st, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            last = m.end();
        }
        sb.append(t, last, t.length());
        return sb;
    }

    private static android.content.Intent target(android.content.Context c, String id) {
        try {
            java.util.regex.Matcher q = java.util.regex.Pattern.compile("A(\\d+)(?:#L(\\d+))?").matcher(id);
            if (q.matches()) {
                int n = Integer.parseInt(q.group(1));
                if (n == 4) return new android.content.Intent(c, ReaderActivity.class).putExtra("surah", 2).putExtra("ayah", 255);
                if (n >= 5 && n - 4 <= 114) {
                    android.content.Intent in = new android.content.Intent(c, ReaderActivity.class).putExtra("surah", n - 4);
                    if (q.group(2) != null) in.putExtra("ayah", Integer.parseInt(q.group(2)));
                    return in;
                }
                return null;
            }
            if (item(c, id) != null) return new android.content.Intent(c, ReaderActivity.class).putExtra("id", id);
        } catch (Exception ignored) { }
        return null;
    }

    private static final java.util.regex.Pattern AYA_MARK = java.util.regex.Pattern.compile("[\\uE000-\\uF8FF]\\u200F?\\(?(\\d+)\\)?");

    /** تنظيف رموز المصدر: علامة نهاية الآية الخاصة ← ﴿رقم﴾، وحذف أي رمز خاص لا يظهر */
    static String clean(String t) {
        if (t == null) return null;
        boolean pua = false;
        for (int i = 0; i < t.length(); i++) { char ch = t.charAt(i); if (ch >= '\uE000' && ch <= '\uF8FF') { pua = true; break; } }
        if (!pua) return t;
        java.util.regex.Matcher m = AYA_MARK.matcher(t);
        StringBuffer sb = new StringBuffer();
        while (m.find()) m.appendReplacement(sb, " ﴿" + MosqueTvActivity.ar(m.group(1)) + "﴾");
        m.appendTail(sb);
        return sb.toString().replaceAll("[\\uE000-\\uF8FF]", "");
    }
}
