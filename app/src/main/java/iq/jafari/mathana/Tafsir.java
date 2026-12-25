package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.text.Html;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * التفاسير: قائمة الكتب من tafsir-index.json (إصدار tafsir على GitHub)، وتنزيل قاعدة البيانات (SQLite مضغوطة gz)
 * مرة واحدة إلى الهاتف، ثم القراءة بلا إنترنت. بنية الجداول تُكتشف تلقائياً.
 */
final class Tafsir {
    private Tafsir() { }

    static final class Book {
        String id, name, author, asset, source, license;
        long size;
    }

    // ---------------------------------------------------------------- القائمة
    static List<Book> books(Context c, boolean force) throws Exception {
        String url = BuildConfig.TAFSIR_INDEX_URL;
        File f = new File(c.getFilesDir(), "tafsir_index.json");
        String js = null;
        // القائمة صغيرة: تُحدَّث من الإنترنت كل ساعة على الأكثر (ومع كل تحديث للتطبيق)، وتُستعمل المحفوظة دون اتصال
        boolean fresh = f.exists() && System.currentTimeMillis() - f.lastModified() < 3600L * 1000
                && f.lastModified() > c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime;
        if (!force && fresh) js = Content.readFile(f);
        if (js == null) {
            try {
                if (url == null || url.isEmpty()) throw new Exception("no url");
                js = Net.get(url);
                Content.writeFile(f, js);
            } catch (Exception e) {
                if (f.exists()) js = Content.readFile(f);
                else throw new Exception("تعذّر تحميل قائمة التفاسير. تأكد من الاتصال بالإنترنت.");
            }
        }
        JSONObject o = new JSONObject(js);
        String base = o.optString("base", "");
        List<Book> out = new ArrayList<>();
        JSONArray a = o.optJSONArray("books");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.getJSONObject(i);
            Book b = new Book();
            b.id = j.getString("id");
            b.name = j.optString("name", b.id);
            b.author = j.optString("author", "");
            b.asset = base + j.optString("asset");
            b.size = j.optLong("size");
            b.source = j.optString("source", "");
            b.license = j.optString("license", "");
            out.add(b);
        }
        return out;
    }

    static File dbFile(Context c, String id) {
        File d = new File(c.getFilesDir(), "tafsir");
        d.mkdirs();
        return new File(d, id.replaceAll("[^A-Za-z0-9_-]", "_") + ".db");
    }

    static boolean installed(Context c, String id) { return dbFile(c, id).length() > 0; }

    static void delete(Context c, String id) {
        dbFile(c, id).delete();
        MAP.remove(id);
    }

    // ---------------------------------------------------------------- التنزيل
    static void download(Activity a, Book b, Runnable done) {
        TextView msg = new TextView(a);
        int p = Ui.dp(a, 20);
        msg.setPadding(p, p, p, p);
        msg.setText("جاري تنزيل " + b.name + "…");
        final boolean[] cancel = {false};
        AlertDialog d = new AlertDialog.Builder(a).setTitle("تنزيل التفسير").setView(msg).setCancelable(false)
                .setNegativeButton("إلغاء", (x, y) -> cancel[0] = true).show();
        new Thread(() -> {
            String err = null;
            File out = dbFile(a, b.id);
            File tmp = new File(out.getPath() + ".part");
            try {
                HttpURLConnection con = Media.open(b.asset);
                long total = b.size > 0 ? b.size : con.getContentLengthLong();
                try (InputStream raw = new CountingStream(con.getInputStream(), total, (done1, tot) ->
                        a.runOnUiThread(() -> msg.setText("جاري تنزيل " + b.name + "…\n"
                                + (tot > 0 ? (done1 * 100 / tot) + "% من " + (tot / 1048576) + " ميغابايت" : (done1 / 1048576) + " ميغابايت"))), cancel);
                     InputStream in = new GZIPInputStream(raw, 65536);
                     OutputStream os = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        if (cancel[0]) throw new Exception("أُلغي التنزيل");
                        os.write(buf, 0, n);
                    }
                }
                if (!tmp.renameTo(out)) throw new Exception("تعذّر حفظ الملف");
                MAP.remove(b.id);
            } catch (Exception e) {
                err = e.getMessage();
                tmp.delete();
            }
            final String fe = err;
            a.runOnUiThread(() -> {
                try { d.dismiss(); } catch (Exception ignored) { }
                if (fe != null) { if (!cancel[0]) Ui.info(a, "تعذّر التنزيل", fe); }
                else if (done != null) done.run();
            });
        }).start();
    }

    private interface Progress { void on(long done, long total); }

    /** يحسب ما نُزّل من البيانات المضغوطة لعرض النسبة */
    private static final class CountingStream extends java.io.FilterInputStream {
        private final long total; private final Progress cb; private final boolean[] cancel;
        private long n, last;
        CountingStream(InputStream in, long total, Progress cb, boolean[] cancel) { super(in); this.total = total; this.cb = cb; this.cancel = cancel; }
        @Override public int read() throws java.io.IOException { int r = super.read(); if (r >= 0) tick(1); return r; }
        @Override public int read(byte[] b, int o, int l) throws java.io.IOException {
            if (cancel[0]) throw new java.io.IOException("أُلغي التنزيل");
            int r = super.read(b, o, l); if (r > 0) tick(r); return r;
        }
        private void tick(int k) { n += k; if (n - last > 262144) { last = n; cb.on(n, total); } }
    }

    // ---------------------------------------------------------------- القراءة
    /** وصف بنية الجدول بعد الاكتشاف */
    private static final class Map1 {
        String table, sura, aya, end, key, global, text, lang, langVal;
        /** بنية مشروع Furqan: جدول ayah_mapping (سورة، آية، رقم المقطع) وجدول content للنصوص */
        boolean mapped;
    }

    private static final Map<String, Map1> MAP = new HashMap<>();

    private static final List<String> SURA = Arrays.asList("sura", "surah", "sura_no", "surah_no", "sura_id", "surah_id",
            "surah_number", "sura_number", "chapter", "chapter_id", "chapter_no", "chapter_number", "suraid", "soura", "sora");
    private static final List<String> AYA = Arrays.asList("aya", "ayah", "aya_no", "ayah_no", "aya_id", "ayah_number",
            "aya_number", "verse", "verse_number", "verse_no", "ayat", "start_ayah", "ayah_start", "start_aya", "aya_start",
            "from_aya", "from_ayah", "start_verse", "verse_start", "ayah_from", "aya_from", "start");
    private static final List<String> END = Arrays.asList("end_ayah", "ayah_end", "end_aya", "aya_end", "to_aya", "to_ayah",
            "end_verse", "verse_end", "ayah_to", "aya_to", "end");
    private static final List<String> KEY = Arrays.asList("verse_key", "ayah_key", "aya_key", "key");
    private static final List<String> GLOBAL = Arrays.asList("verse_id", "ayah_id", "aya_id", "global_id", "index", "id");
    private static final List<String> TEXT = Arrays.asList("text", "tafsir", "tafseer", "content", "body", "commentary",
            "text_ar", "ar", "arabic", "tafsir_ar", "tafsir_text", "nass", "explanation");
    private static final List<String> LANG = Arrays.asList("lang", "language", "language_code", "lang_code", "locale");

    /** يعيد نص التفسير للآية، أو null إن لم يكن لها تفسير */
    static String lookup(Context c, String id, int s, int a) throws Exception {
        File f = dbFile(c, id);
        if (!f.exists()) throw new Exception("التفسير غير منزّل");
        SQLiteDatabase db = SQLiteDatabase.openDatabase(f.getPath(), null, SQLiteDatabase.OPEN_READONLY);
        try {
            Map1 m = MAP.get(id);
            if (m == null) { m = detect(c, db); MAP.put(id, m); }
            String q = "\"" + m.text + "\"";
            String lw = m.lang != null ? " AND \"" + m.lang + "\"='" + m.langVal.replace("'", "''") + "'" : "";
            List<String> parts = new ArrayList<>();
            if (m.mapped) {
                collect(db, "SELECT c.\"" + m.text + "\" FROM ayah_mapping m JOIN content c ON c.content_id = m.content_id"
                        + " WHERE m.surah_number=? AND m.ayah_number=? ORDER BY c.content_id", new String[]{String.valueOf(s), String.valueOf(a)}, parts);
                List<String> clean = new ArrayList<>();
                for (String p : parts) { String t = markdown(p); if (!t.isEmpty()) clean.add(t); }
                parts = clean;
            } else if (m.key != null) {
                collect(db, "SELECT " + q + " FROM \"" + m.table + "\" WHERE \"" + m.key + "\"=?" + lw, new String[]{s + ":" + a}, parts);
            } else if (m.global != null) {
                int g = globalIndex(c, s, a);
                collect(db, "SELECT " + q + " FROM \"" + m.table + "\" WHERE \"" + m.global + "\"=?" + lw, new String[]{String.valueOf(g)}, parts);
            } else if (m.end != null) {
                collect(db, "SELECT " + q + " FROM \"" + m.table + "\" WHERE \"" + m.sura + "\"=? AND \"" + m.aya + "\"<=? AND \"" + m.end + "\">=?" + lw,
                        new String[]{String.valueOf(s), String.valueOf(a), String.valueOf(a)}, parts);
            } else {
                collect(db, "SELECT " + q + " FROM \"" + m.table + "\" WHERE \"" + m.sura + "\"=? AND \"" + m.aya + "\"=?" + lw,
                        new String[]{String.valueOf(s), String.valueOf(a)}, parts);
                if (parts.isEmpty())   // التفسير مجمّع لعدة آيات: نأخذ المقطع الذي يبدأ قبل الآية
                    collect(db, "SELECT " + q + " FROM \"" + m.table + "\" WHERE \"" + m.sura + "\"=? AND \"" + m.aya + "\"<=?" + lw
                            + " ORDER BY \"" + m.aya + "\" DESC LIMIT 1", new String[]{String.valueOf(s), String.valueOf(a)}, parts);
            }
            if (parts.isEmpty()) return null;
            StringBuilder b = new StringBuilder();
            for (String p : parts) { if (b.length() > 0) b.append("\n\n"); b.append(p); }
            return b.toString();
        } finally {
            db.close();
        }
    }

    private static void collect(SQLiteDatabase db, String sql, String[] args, List<String> out) {
        try (Cursor c = db.rawQuery(sql, args)) {
            while (c.moveToNext()) {
                String t = c.getString(0);
                if (t == null || t.trim().isEmpty()) continue;
                if (t.indexOf('<') >= 0) t = Html.fromHtml(t, Html.FROM_HTML_MODE_LEGACY).toString();
                out.add(t.trim());
            }
        }
    }

    private static int globalIndex(Context c, int s, int a) throws Exception {
        int g = 0;
        for (Content.Surah x : Content.surahs(c)) { if (x.n == s) break; g += x.ayahs; }
        return g + a;
    }

    /** نص المقطع بصيغة Markdown إلى نص مقروء: تُحذف علامات العناوين والتغليظ وأسوار الشيفرة */
    static String markdown(String t) {
        if (t == null) return "";
        StringBuilder b = new StringBuilder();
        for (String line : t.split("\n")) {
            String l = line.trim();
            if (l.startsWith("```")) continue;
            if (l.matches("^[*\\-_ ]{3,}$")) continue;   // فواصل *** و * * * و ---
            l = l.replaceAll("^#{1,6}\\s*", "").replace("**", "").replace("__", "");
            if (l.startsWith("> ")) l = l.substring(2);
            if (l.isEmpty()) { if (b.length() > 0 && !b.toString().endsWith("\n\n")) b.append("\n"); continue; }
            b.append(l).append('\n');
        }
        return b.toString().replaceAll("\n{3,}", "\n\n").trim();
    }

    private static Map1 detect(Context c, SQLiteDatabase db) throws Exception {
        List<String> tables = new ArrayList<>();
        try (Cursor t = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%'", null)) {
            while (t.moveToNext()) tables.add(t.getString(0));
        }
        if (tables.contains("ayah_mapping") && tables.contains("content")) {
            Map1 m = new Map1();
            m.mapped = true;
            m.table = "content";
            // العمود العربي: content_ar إن وُجد (كالأمثل، و content فيه بالفارسية)، وإلا content
            m.text = "content";
            try (Cursor ci = db.rawQuery("PRAGMA table_info(\"content\")", null)) {
                while (ci.moveToNext()) if ("content_ar".equalsIgnoreCase(ci.getString(1))) m.text = "content_ar";
            }
            return m;
        }
        StringBuilder schema = new StringBuilder();
        Map1 best = null;
        int bestScore = -1;
        for (String tb : tables) {
            List<String> cols = new ArrayList<>();
            try (Cursor ci = db.rawQuery("PRAGMA table_info(\"" + tb + "\")", null)) {
                while (ci.moveToNext()) cols.add(ci.getString(1));
            }
            schema.append(tb).append(": ").append(cols).append('\n');
            Map1 m = new Map1();
            m.table = tb;
            for (String col : cols) {
                String l = col.toLowerCase(Locale.US);
                if (m.sura == null && SURA.contains(l)) m.sura = col;
                else if (m.end == null && END.contains(l)) m.end = col;
                else if (m.aya == null && AYA.contains(l)) m.aya = col;
                else if (m.key == null && KEY.contains(l)) m.key = col;
                else if (m.lang == null && LANG.contains(l)) m.lang = col;
            }
            // عمود النص: نختار المطابق للأسماء المعروفة، ويُفضَّل ما فيه "ar"
            List<String> textCands = new ArrayList<>();
            for (String col : cols) {
                String l = col.toLowerCase(Locale.US);
                if (TEXT.contains(l) || l.startsWith("text") || l.startsWith("tafsir") || l.startsWith("content")) textCands.add(col);
            }
            if (textCands.isEmpty()) continue;
            String txt = null;
            for (String col : textCands) if (col.toLowerCase(Locale.US).matches(".*(^|_)(ar|arabic)($|_).*")) txt = col;
            if (txt == null) {
                for (String col : textCands) if (hasArabic(db, tb, col)) { txt = col; break; }
            }
            if (txt == null) txt = textCands.get(0);
            m.text = txt;
            if (m.sura == null && m.key == null) {
                for (String col : cols) if (GLOBAL.contains(col.toLowerCase(Locale.US))) { m.global = col; break; }
                if (m.global == null) continue;
            } else if (m.key == null && m.aya == null) continue;
            if (m.key != null) { m.sura = null; m.aya = null; m.end = null; }
            if (m.end != null && m.aya == null) m.end = null;
            if (m.lang != null) {
                m.langVal = pickArabicLang(db, tb, m.lang);
                if (m.langVal == null) m.lang = null;
            }
            int score = 1;
            if (hasArabic(db, tb, m.text)) score += 10;
            String tl = tb.toLowerCase(Locale.US);
            if (tl.matches(".*(^|_)(ar|arabic)($|_).*")) score += 5;
            if (tl.contains("tafsir") || tl.contains("tafseer")) score += 2;
            score += Math.min(5, (int) (count(db, tb) / 1000));
            if (score > bestScore) { bestScore = score; best = m; }
        }
        if (best == null) throw new Exception("لم أتعرّف على بنية قاعدة التفسير. أرسل هذه الشاشة للمطوّر:\n\n" + schema);
        return best;
    }

    private static long count(SQLiteDatabase db, String tb) {
        try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM \"" + tb + "\"", null)) { return c.moveToFirst() ? c.getLong(0) : 0; }
        catch (Exception e) { return 0; }
    }

    private static boolean hasArabic(SQLiteDatabase db, String tb, String col) {
        try (Cursor c = db.rawQuery("SELECT \"" + col + "\" FROM \"" + tb + "\" WHERE \"" + col + "\" IS NOT NULL LIMIT 5", null)) {
            while (c.moveToNext()) {
                String s = c.getString(0);
                if (s == null) continue;
                int ar = 0;
                for (int i = 0; i < Math.min(s.length(), 400); i++) { char ch = s.charAt(i); if (ch >= '؀' && ch <= 'ۿ') ar++; }
                if (ar > 20) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    private static String pickArabicLang(SQLiteDatabase db, String tb, String col) {
        try (Cursor c = db.rawQuery("SELECT DISTINCT \"" + col + "\" FROM \"" + tb + "\" LIMIT 50", null)) {
            List<String> vals = new ArrayList<>();
            while (c.moveToNext()) vals.add(c.getString(0));
            for (String v : vals) if (v != null && (v.equalsIgnoreCase("ar") || v.equalsIgnoreCase("arabic") || v.equals("عربي") || v.equalsIgnoreCase("ara"))) return v;
            return vals.size() == 1 ? vals.get(0) : null;
        } catch (Exception e) { return null; }
    }
}
