package iq.jafari.mathana;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** أدوات آيات القرآن: العلامات المرجعية، القرّاء، النسخ والمشاركة، المشاركة كصورة */
final class QuranTools {
    private QuranTools() { }

    // ================================================================ القرّاء (صوت آية بآية من everyayah.com)
    /** {المجلد في everyayah.com, الاسم المعروض} */
    static final String[][] RECITERS = {
            {"Abdul_Basit_Murattal_192kbps", "عبد الباسط عبد الصمد (مرتّل)"},
            {"Abdul_Basit_Mujawwad_128kbps", "عبد الباسط عبد الصمد (مجوّد)"},
            {"Minshawy_Murattal_128kbps", "محمد صديق المنشاوي (مرتّل)"},
            {"Minshawy_Mujawwad_192kbps", "محمد صديق المنشاوي (مجوّد)"},
            {"Husary_128kbps", "محمود خليل الحصري"},
            {"Husary_Muallim_128kbps", "الحصري (المعلّم)"},
            {"Mustafa_Ismail_48kbps", "مصطفى إسماعيل"},
            {"Mohammad_al_Tablaway_128kbps", "محمد الطبلاوي"},
            {"mahmoud_ali_al_banna_32kbps", "محمود علي البنا"},
            {"Parhizgar_48kbps", "شهريار پرهيزگار"},
            {"Karim_Mansoori_40kbps", "كريم منصوري"},
            {"Alafasy_128kbps", "مشاري العفاسي"},
            {"Muhammad_Ayyoub_128kbps", "محمد أيوب"},
            {"Abdullah_Matroud_128kbps", "عبد الله مطرود"},
            {"Hudhaify_128kbps", "علي الحذيفي"},
    };

    static int reciter(Context c) {
        int i = c.getSharedPreferences("reader", Context.MODE_PRIVATE).getInt("reciter", 0);
        return i >= 0 && i < RECITERS.length ? i : 0;
    }

    static void setReciter(Context c, int i) {
        c.getSharedPreferences("reader", Context.MODE_PRIVATE).edit().putInt("reciter", i).apply();
    }

    static String ayahUrl(Context c, int surah, int ayah) {
        return "https://everyayah.com/data/" + RECITERS[reciter(c)][0] + "/"
                + String.format(Locale.US, "%03d%03d.mp3", surah, ayah);
    }

    // ================================================================ العلامات المرجعية
    static final class Bookmark { int surah, ayah; String name; long time; }

    private static SharedPreferences bm(Context c) { return c.getSharedPreferences("quran_bm", Context.MODE_PRIVATE); }

    static List<Bookmark> bookmarks(Context c) {
        List<Bookmark> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(bm(c).getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Bookmark b = new Bookmark();
                b.surah = o.getInt("s"); b.ayah = o.getInt("a"); b.name = o.optString("n"); b.time = o.optLong("t");
                out.add(b);
            }
        } catch (Exception ignored) { }
        return out;
    }

    static boolean isBookmarked(Context c, int s, int a) {
        for (Bookmark b : bookmarks(c)) if (b.surah == s && b.ayah == a) return true;
        return false;
    }

    /** يضيف العلامة أو يزيلها، ويعيد true إن أصبحت مضافة */
    static boolean toggleBookmark(Context c, int s, int a, String surahName) {
        List<Bookmark> l = bookmarks(c);
        boolean removed = false;
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).surah == s && l.get(i).ayah == a) { l.remove(i); removed = true; }
        if (!removed) {
            Bookmark b = new Bookmark();
            b.surah = s; b.ayah = a; b.name = surahName; b.time = System.currentTimeMillis();
            l.add(0, b);
        }
        saveBookmarks(c, l);
        return !removed;
    }

    static void removeBookmark(Context c, int s, int a) {
        List<Bookmark> l = bookmarks(c);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).surah == s && l.get(i).ayah == a) l.remove(i);
        saveBookmarks(c, l);
    }

    private static void saveBookmarks(Context c, List<Bookmark> l) {
        JSONArray a = new JSONArray();
        try {
            for (Bookmark b : l)
                a.put(new JSONObject().put("s", b.surah).put("a", b.ayah).put("n", b.name).put("t", b.time));
        } catch (Exception ignored) { }
        bm(c).edit().putString("list", a.toString()).apply();
    }

    // ================================================================ النسخ والمشاركة
    /** مرجع الآيات: ﴿البقرة: ٣﴾ أو ﴿البقرة: ٣–٥﴾ */
    static String reference(String surahName, int from, int to) {
        String r = from == to ? ReaderActivity.toArabicDigits(from)
                : ReaderActivity.toArabicDigits(from) + "–" + ReaderActivity.toArabicDigits(to);
        return "[سورة " + surahName + ": " + r + "]";
    }

    static void copy(Context c, String text) {
        ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("ayah", text));
        Toast.makeText(c, "تم النسخ", Toast.LENGTH_SHORT).show();
    }

    static void shareText(Activity a, String text) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
        a.startActivity(Intent.createChooser(i, "مشاركة الآية"));
    }

    static void shareImage(Activity a, String header, String body) {
        try {
            File f = renderImage(a, header, body);
            Uri u = ShareProvider.uriFor(f);
            Intent i = new Intent(Intent.ACTION_SEND).setType("image/png")
                    .putExtra(Intent.EXTRA_STREAM, u)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri("ayah", u));
            a.startActivity(Intent.createChooser(i, "مشاركة كصورة"));
        } catch (Exception e) {
            Ui.info(a, "تعذّرت المشاركة", String.valueOf(e.getMessage()));
        }
    }

    /** يرسم الآيات في صورة PNG بإطار أخضر وذهبي ويحفظها في مجلد المشاركة المؤقت */
    static File renderImage(Context c, String header, String body) throws Exception {
        final int W = 1080, pad = 90;
        int green = Color.parseColor("#0F5132"), gold = Color.parseColor("#B8962E");
        TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(Color.parseColor("#1B1B1B"));
        float fs = 54f;
        StaticLayout bodyL;
        do {
            tp.setTextSize(fs);
            bodyL = StaticLayout.Builder.obtain(body, 0, body.length(), tp, W - 2 * pad)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0, 1.45f).build();
            fs -= 4f;
        } while (bodyL.getHeight() > 6000 && fs > 26f);

        TextPaint hp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        hp.setColor(green);
        hp.setTextSize(46f);
        hp.setTypeface(Typeface.DEFAULT_BOLD);
        StaticLayout headL = StaticLayout.Builder.obtain(header, 0, header.length(), hp, W - 2 * pad)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build();

        TextPaint fp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        fp.setColor(Color.parseColor("#6B6B6B"));
        fp.setTextSize(30f);
        String foot = "تطبيق المئذنة الجعفرية";
        StaticLayout footL = StaticLayout.Builder.obtain(foot, 0, foot.length(), fp, W - 2 * pad)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build();

        int H = pad + headL.getHeight() + 50 + bodyL.getHeight() + 60 + footL.getHeight() + pad;
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(Color.parseColor("#FFFDF7"));
        Paint fr = new Paint(Paint.ANTI_ALIAS_FLAG);
        fr.setStyle(Paint.Style.STROKE);
        fr.setStrokeWidth(10f);
        fr.setColor(green);
        cv.drawRoundRect(new RectF(24, 24, W - 24, H - 24), 36, 36, fr);
        fr.setStrokeWidth(4f);
        fr.setColor(gold);
        cv.drawRoundRect(new RectF(44, 44, W - 44, H - 44), 28, 28, fr);

        int y = pad;
        cv.save(); cv.translate(pad, y); headL.draw(cv); cv.restore();
        y += headL.getHeight() + 25;
        Paint ln = new Paint(Paint.ANTI_ALIAS_FLAG);
        ln.setColor(gold);
        ln.setStrokeWidth(3f);
        cv.drawLine(W / 2f - 160, y, W / 2f + 160, y, ln);
        y += 25;
        cv.save(); cv.translate(pad, y); bodyL.draw(cv); cv.restore();
        y += bodyL.getHeight() + 60;
        cv.save(); cv.translate(pad, y); footL.draw(cv); cv.restore();

        File dir = new File(c.getCacheDir(), "share");
        dir.mkdirs();
        File f = new File(dir, "ayah.png");
        try (FileOutputStream out = new FileOutputStream(f)) { bmp.compress(Bitmap.CompressFormat.PNG, 100, out); }
        bmp.recycle();
        return f;
    }

    // ================================================================ التفسير من الإنترنت
    static final String[] WEB_TAFSIR = {"تفسير الميزان", "تفسير الأمثل", "تفسير النور", "تفسير عبد الله شبر"};

    /** يفتح بحثاً على الإنترنت عن تفسير الآية (ayah > 0) أو السورة كاملة (ayah = 0) في الكتاب المختار */
    static void webTafsir(Activity a, String surahName, int ayah) {
        SharedPreferences sp = a.getSharedPreferences("reader", Context.MODE_PRIVATE);
        int def = sp.getInt("webTafsir", 0);
        String[] items = new String[WEB_TAFSIR.length];
        for (int i = 0; i < items.length; i++) items[i] = WEB_TAFSIR[i] + (i == def ? "  ✓ (المعتاد)" : "");
        new android.app.AlertDialog.Builder(a)
                .setTitle(ayah > 0 ? "تفسير سورة " + surahName + " — الآية " + ayah : "تفسير سورة " + surahName)
                .setItems(items, (d, w) -> {
                    sp.edit().putInt("webTafsir", w).apply();   // يُحفظ كتابك المعتاد
                    String q = WEB_TAFSIR[w] + " سورة " + surahName + (ayah > 0 ? " الآية " + ayah : "");
                    try {
                        a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))));
                    } catch (Exception e) { Toast.makeText(a, "لا يوجد متصفح في هذا الهاتف", Toast.LENGTH_LONG).show(); }
                })
                .setNegativeButton("إلغاء", null).show();
    }
}
