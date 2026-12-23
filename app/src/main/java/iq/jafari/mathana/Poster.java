package iq.jafari.mathana;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * تصميم بطاقة: نعي أو دعوة مجلس عزاء.
 * أسطر حرّة (نص + حجم + خط + لون مميز)، صورة رئيسية (المتوفى أو صاحب الذكرى)،
 * وصور الضيوف (القرّاء والرواديد) مع أسمائهم، وعدة قوالب.
 */
final class Poster {
    static final int NAEI = 0, MAJLIS = 1;
    static final String[] KINDS = {"بطاقة نعي", "دعوة مجلس عزاء"};

    static final class Line {
        String text = "";
        int size = 40;        // بالبكسل على عرض 1080
        int font = 0;         // FONT_NAMES
        boolean accent = false;
        Line() { }
        Line(String t, int s, int f, boolean a) { text = t; size = s; font = f; accent = a; }
    }

    static final class Guest {
        String photo = "", role = "", name = "";
    }

    String id = iq.jafari.mathana.core.Models.newId();
    int kind = NAEI;
    int tpl = 0;
    int ratio = 0;            // RATIOS
    String mainPhoto = "";
    List<Line> lines = new ArrayList<>();
    List<Guest> guests = new ArrayList<>();
    long updated = System.currentTimeMillis();
    /** العرض على شاشة الجامع: من يوم tvStart (رقم اليوم) ولمدة tvDays يوماً */
    boolean tv = false;
    long tvStart = java.time.LocalDate.now().toEpochDay();
    int tvDays = 1;

    long tvUntil() { return tvStart + Math.max(1, tvDays) - 1; }
    boolean tvActiveOn(java.time.LocalDate d) { long e = d.toEpochDay(); return tv && e >= tvStart && e <= tvUntil(); }

    /** البطاقات المعروضة على الشاشة في اليوم d */
    static List<Poster> forTv(Context c, java.time.LocalDate d) {
        List<Poster> r = new ArrayList<>();
        for (Poster p : all(c)) if (p.tvActiveOn(d)) r.add(p);
        return r;
    }

    /** البطاقات التي لم ينته عرضها بعد (تُرسل للشاشة اللاسلكية) */
    static List<Poster> forTvUpcoming(Context c) {
        long today = java.time.LocalDate.now().toEpochDay();
        List<Poster> r = new ArrayList<>();
        for (Poster p : all(c)) if (p.tv && p.tvUntil() >= today && r.size() < 6) r.add(p);
        return r;
    }

    private static String cut(String s, int n) { s = s == null ? "" : s.trim(); return s.length() <= n ? s : s.substring(0, n); }

    /** نص البطاقة للشاشة: الأسطر (بحجمها وتمييزها) والضيوف بلا صور، لتوفير الإنترنت */
    JSONObject tvJson() throws Exception {
        JSONObject j = new JSONObject();
        j.put("k", kind).put("s", tvStart).put("n", Math.max(1, Math.min(40, tvDays)));
        JSONArray l = new JSONArray();
        for (Line x : lines) {
            if (x.text == null || x.text.trim().isEmpty() || l.length() >= 12) continue;
            l.put(new JSONObject().put("t", cut(x.text, 120)).put("z", Math.max(16, Math.min(200, x.size))).put("a", x.accent));
        }
        j.put("l", l);
        JSONArray g = new JSONArray();
        for (Guest x : guests) {
            if ((x.name == null || x.name.trim().isEmpty()) || g.length() >= 4) continue;
            g.put(new JSONObject().put("r", cut(x.role, 40)).put("n", cut(x.name, 60)));
        }
        if (g.length() > 0) j.put("g", g);
        return j;
    }

    static final String[] RATIOS = {"منشور ٤:٥", "حالة واتساب ٩:١٦", "مربّع ١:١"};
    static int width() { return 1080; }
    int height() { return ratio == 1 ? 1920 : ratio == 2 ? 1080 : 1350; }

    static final String[] FONT_NAMES = {"أميري عريض", "رقعة", "كوفي حديث", "نسخ", "أميري"};
    private static final String[] FONT_FILES = {"fonts/amiri_bold.ttf", "fonts/ruqaa.ttf", "fonts/kufi.ttf", "fonts/naskh.ttf", "fonts/amiri.ttf"};

    // ================================================================ القوالب
    static final String[] TEMPLATES = {"أسود وذهبي", "أخضر حسيني", "فاتح بشريط حداد", "داكن عصري", "عنابي كربلائي", "كحلي متدرّج",
            "نجوم إسلامية ذهبية", "محراب أخضر", "أرابيسك عنابي", "شمسة كحلية", "فاتح بزخارف خضراء",
            "أسود بصورة جانبية", "فيروزي بإطار العنوان"};

    /** ألوان القالب: خلفية1، خلفية2، النص، اللون المميز، الإطار */
    private static int[] palette(int t) {
        if (t >= Ornament.RICH) return Ornament.richPalette(t);
        if (t >= Ornament.FIRST) return Ornament.palette(t);
        switch (t) {
            case 1: return new int[]{0xFF0E4A2F, 0xFF041C12, 0xFFFFFFFF, 0xFFE9C46A, 0xFFE9C46A};
            case 2: return new int[]{0xFFFBF8F1, 0xFFEFE8D8, 0xFF1B1B1B, 0xFF8A6714, 0xFFB8962E};
            case 3: return new int[]{0xFF1A1D21, 0xFF0C0E10, 0xFFF2F2F2, 0xFFC9A227, 0xFFC9A227};
            case 4: return new int[]{0xFF5A111C, 0xFF1C0408, 0xFFFFF3E0, 0xFFF2C94C, 0xFFF2C94C};
            case 5: return new int[]{0xFF1B2A55, 0xFF04060E, 0xFFFFFFFF, 0xFFD8DDE6, 0xFF8FA3C7};
            default: return new int[]{0xFF1C1C1C, 0xFF050505, 0xFFF5F1E6, 0xFFD4AF37, 0xFFD4AF37};
        }
    }

    // ================================================================ القيم الافتراضية
    static Poster naei(boolean female, String name, String place, String when, String days, String mosque) {
        Poster p = new Poster();
        p.kind = NAEI;
        p.tpl = 12;
        String n = name == null || name.trim().isEmpty() ? "الحاج فلان الفلاني" : name.trim();
        p.lines.add(new Line("بسم الله الرحمن الرحيم", 40, 4, false));
        p.lines.add(new Line("﴿إِنَّا لِلَّهِ وَإِنَّا إِلَيْهِ رَاجِعُونَ﴾", 64, 1, true));
        p.lines.add(new Line("بمزيد من الحزن والأسى " + (female ? "ننعى فقيدتنا الغالية" : "ننعى فقيدنا الغالي"), 44, 3, false));
        p.lines.add(new Line((female ? "المرحومة " : "المرحوم ") + n, 98, 0, false));
        p.lines.add(new Line("وتُقام الفاتحة على " + (female ? "روحها" : "روحه") + " الطاهرة", 44, 3, false));
        p.lines.add(new Line(place == null || place.isEmpty() ? "في حسينية …" : "في " + place, 54, 0, true));
        p.lines.add(new Line("لمدة " + (days == null ? "ثلاثة أيام" : days) + " " + (when == null ? "بعد صلاة المغرب" : when), 42, 3, false));
        p.lines.add(new Line("رحم الله من قرأ سورة الفاتحة", 42, 1, true));
        if (mosque != null && !mosque.isEmpty()) p.lines.add(new Line(mosque, 32, 3, false));
        return p;
    }

    static Poster majlis(String mosque) {
        Poster p = new Poster();
        p.kind = MAJLIS;
        p.tpl = 11;
        p.lines.add(new Line("بسم الله الرحمن الرحيم", 40, 4, false));
        p.lines.add(new Line("دعوة عامة", 50, 2, true));
        p.lines.add(new Line("يتشرّف " + (mosque == null || mosque.isEmpty() ? "موكب …" : mosque) + " بدعوتكم لحضور", 44, 3, false));
        p.lines.add(new Line("مجلس العزاء الحسيني", 96, 1, false));
        p.lines.add(new Line("إحياءً لذكرى …", 54, 0, true));
        p.lines.add(new Line("الزمان: بعد صلاة المغرب والعشاء", 42, 3, false));
        p.lines.add(new Line("المكان: حسينية …", 42, 3, false));
        p.lines.add(new Line("عظّم الله أجورنا وأجوركم", 42, 1, true));
        Guest g1 = new Guest(); g1.role = "يرتقي المنبر"; g1.name = "الشيخ …";
        Guest g2 = new Guest(); g2.role = "الرادود"; g2.name = "الملا …";
        p.guests.add(g1); p.guests.add(g2);
        return p;
    }

    String summary() {
        for (Line l : lines) if (l.size >= 70 && !l.text.isEmpty()) return l.text;
        for (Line l : lines) if (!l.text.isEmpty()) return l.text;
        return KINDS[kind];
    }

    // ================================================================ الرسم
    private static final Map<String, Typeface> tfs = new HashMap<>();
    private static final Map<String, Bitmap> bmps = new HashMap<>();

    private static Typeface font(Context c, int i) {
        String f = FONT_FILES[Math.max(0, Math.min(FONT_FILES.length - 1, i))];
        Typeface t = tfs.get(f);
        if (t == null) {
            try { t = Typeface.createFromAsset(c.getAssets(), f); } catch (Exception e) { t = Typeface.DEFAULT_BOLD; }
            tfs.put(f, t);
        }
        return t;
    }

    static Bitmap photo(String path) {
        if (path == null || path.isEmpty()) return null;
        Bitmap b = bmps.get(path);
        if (b != null && !b.isRecycled()) return b;
        try { b = BitmapFactory.decodeFile(path); } catch (Throwable e) { b = null; }
        if (b != null) bmps.put(path, b);
        return b;
    }

    static void forget(String path) { Bitmap b = bmps.remove(path); if (b != null) b.recycle(); }

    /** رسم البطاقة على لوحة بحجم W×H (القالب t، أو قالب البطاقة إن كان −1) */
    void draw(Context c, Canvas cv, int W, int H, int tOverride) {
        int t = tOverride >= 0 ? tOverride : tpl;
        int[] pal = palette(t);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        background(cv, p, t, pal, W, H);
        if (t >= Ornament.RICH) { drawRich(c, cv, W, H, t, pal, p); return; }

        // منطقة المحتوى حسب القالب
        boolean orn = t >= Ornament.FIRST;
        float top = H * (orn ? Ornament.top(t, W, H) : t == 1 ? 0.15f : t == 2 ? 0.12f : 0.085f);
        float bottom = H - H * (orn ? (t == 6 ? 0.11f : t == 7 ? 0.08f : 0.095f) : t == 1 ? 0.07f : 0.075f);
        float maxW = W * (orn ? (t == 6 ? 0.72f : t == 7 ? 0.74f : 0.76f) : t == 3 ? 0.76f : 0.80f);
        float cx = t == 3 ? W * 0.47f : W / 2f;

        // قياس الارتفاع الكلي
        List<List<String>> wrapped = new ArrayList<>();
        float total = 0;
        Paint m = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (Line l : lines) {
            m.setTypeface(font(c, l.font));
            m.setTextSize(l.size);
            List<String> w = wrap(m, l.text, maxW);
            wrapped.add(w);
            total += w.size() * l.size * 1.45f + l.size * 0.18f;
        }
        Bitmap main = photo(mainPhoto);
        float mainD = main != null ? W * 0.27f : 0;
        if (main != null) total += mainD + W * 0.035f;
        int ng = guests.size();
        int perRow = ng <= 3 ? Math.max(1, ng) : ng == 4 ? 4 : (ng + 1) / 2;
        int rows = ng == 0 ? 0 : (ng + perRow - 1) / perRow;
        float gD = ng == 0 ? 0 : Math.min(W * 0.2f, (W * 0.84f) / perRow - W * 0.04f);
        float gH = gD + 104;
        if (ng > 0) total += rows * gH + W * 0.03f;

        float avail = bottom - top;
        float k = total > avail ? avail / total : 1f;
        float y = top + (avail - total * k) / 2f;

        if (main != null) {
            float d = mainD * k;
            circlePhoto(cv, p, main, cx, y + d / 2f, d, pal[4]);
            y += d + W * 0.035f * k;
        }

        p.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < lines.size(); i++) {
            Line l = lines.get(i);
            float s = l.size * k;
            p.setTypeface(font(c, l.font));
            p.setTextSize(s);
            p.setColor(l.accent ? pal[3] : pal[2]);
            p.setShadowLayer(t == 2 || Ornament.light(t) ? 0 : s * 0.06f, 0, s * 0.03f, 0x66000000);
            for (String w : wrapped.get(i)) {
                y += s * 1.45f;
                cv.drawText(w, cx, y - s * 0.38f, p);
            }
            y += s * 0.18f;
        }
        p.clearShadowLayer();

        if (ng > 0) {
            y += W * 0.03f * k;
            float d = gD * k;
            int idx = 0;
            for (int r = 0; r < rows; r++) {
                int inRow = Math.min(perRow, ng - idx);
                float cell = (W * 0.86f) / inRow;
                float x0 = cx + cell * inRow / 2f; // من اليمين
                for (int j = 0; j < inRow; j++, idx++) {
                    Guest g = guests.get(idx);
                    float gx = x0 - cell * (j + 0.5f);
                    Bitmap gb = photo(g.photo);
                    if (gb != null) circlePhoto(cv, p, gb, gx, y + d / 2f, d, pal[4]);
                    else placeholder(cv, p, gx, y + d / 2f, d, pal);
                    p.setTextAlign(Paint.Align.CENTER);
                    p.setTypeface(font(c, 3));
                    p.setTextSize(30 * k);
                    p.setColor(pal[3]);
                    cv.drawText(g.role, gx, y + d + 42 * k, p);
                    p.setTypeface(font(c, 0));
                    p.setTextSize(40 * k);
                    p.setColor(pal[2]);
                    String nm = g.name;
                    while (nm.length() > 2 && p.measureText(nm) > cell * 0.95f) nm = nm.substring(0, nm.length() - 1);
                    cv.drawText(nm, gx, y + d + 90 * k, p);
                }
                y += gH * k;
            }
        }
    }


    // ================================================================ التخطيط الغني (القالبان ١١ و١٢)
    /** سطر جاهز للرسم */
    private static final class Row { String text; float x, y, size; int font, color; boolean cart; }

    /**
     * ١١: صورة الخطيب/الفقيد جانبية في الأعلى والسطور بجانبها ثم بعرض البطاقة (مثل ملصقات المجالس).
     * ١٢: صورة وسطية بإطار ذهبي، وأكبر سطر (العنوان) داخل إطار مزخرف.
     * وفي الاثنين: أدوار الضيوف على أشرطة ملوّنة.
     */
    private void drawRich(Context c, Canvas cv, int W, int H, int t, int[] pal, Paint p) {
        boolean side = t == 11;
        float L = W * 0.08f, R = W * 0.92f, top = H * (t == 12 ? 0.075f : 0.06f), bottom = H * (t == 12 ? 0.93f : 0.945f);
        Bitmap main = photo(mainPhoto);
        float D = main == null ? 0 : W * (side ? 0.32f : 0.26f);
        float gap = W * 0.03f;
        // أكبر سطر = العنوان (يُؤطَّر في ١٢)
        int titleIdx = -1;
        if (t == 12) { int mx = 0; for (int i = 0; i < lines.size(); i++) if (lines.get(i).size > mx && !lines.get(i).text.trim().isEmpty()) { mx = lines.get(i).size; titleIdx = i; } }

        int ng = guests.size();
        int perRow = ng <= 3 ? Math.max(1, ng) : ng == 4 ? 4 : (ng + 1) / 2;
        int gRows = ng == 0 ? 0 : (ng + perRow - 1) / perRow;
        float gD0 = ng == 0 ? 0 : Math.min(W * 0.2f, (W * 0.84f) / perRow - W * 0.04f);

        Paint m = new Paint(Paint.ANTI_ALIAS_FLAG);
        List<Row> rows = new ArrayList<>();
        float k = 1f, end = top;
        for (int pass = 0; pass < 6; pass++) {
            rows.clear();
            float y = top + (!side && main != null ? D + gap : 0);
            float photoBottom = top + D;
            for (int i = 0; i < lines.size(); i++) {
                Line l = lines.get(i);
                float sz = l.size * k;
                boolean cart = i == titleIdx;
                if (cart) y += sz * 0.95f;
                m.setTypeface(font(c, l.font));
                m.setTextSize(sz);
                // لفّ السطر صفاً صفاً: الصف الذي يحاذي الصورة الجانبية يأخذ العرض الضيق
                for (String para : l.text.split("\n")) {
                    String[] words = para.trim().split("\\s+");
                    int wi = 0;
                    while (wi < words.length) {
                        boolean narrow = side && main != null && y < photoBottom;
                        float x0 = narrow ? L + D + gap * 1.8f : L, w = (R - x0) * (cart ? 0.7f : 1f);
                        StringBuilder cur = new StringBuilder();
                        while (wi < words.length) {
                            if (words[wi].isEmpty()) { wi++; continue; }
                            String test = cur.length() == 0 ? words[wi] : cur + " " + words[wi];
                            if (cur.length() > 0 && m.measureText(test) > w) break;
                            cur.setLength(0); cur.append(test); wi++;
                        }
                        if (cur.length() == 0) break;
                        y += sz * 1.42f;
                        Row r = new Row();
                        r.text = cur.toString(); r.size = sz; r.font = l.font; r.cart = cart;
                        r.x = (x0 + R) / 2f; r.y = y;
                        r.color = l.accent ? pal[3] : pal[2];
                        rows.add(r);
                    }
                }
                y += sz * (cart ? 0.6f : 0.16f);
            }
            if (side && main != null) y = Math.max(y, photoBottom + gap * 0.5f);
            if (ng > 0) y += gap + gRows * (gD0 * k + 120 * k);
            end = y;
            if (end <= bottom) break;
            k *= Math.max(0.5f, (bottom - top) / (end - top) * 0.98f);
        }
        float shift = side && main != null ? Math.max(0, (bottom - end) * 0.35f) : (bottom - end) / 2f;

        // الصورة الرئيسية
        if (main != null) {
            float px = side ? L + D / 2f : W / 2f, py = top + shift + D / 2f;
            if (side) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFFFFFF);
                cv.drawCircle(px, py, D / 2f + D * 0.045f, p);
            }
            circlePhoto(cv, p, main, px, py, D, pal[4]);
        }

        // السطور
        p.setTextAlign(Paint.Align.CENTER);
        boolean cartDone = false;
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            if (r.cart && !cartDone) {
                cartDone = true;
                float first = r.y, last = r.y, wMax = 0;
                p.setTypeface(font(c, r.font)); p.setTextSize(r.size);
                for (Row q : rows) if (q.cart) { last = q.y; wMax = Math.max(wMax, p.measureText(q.text)); }
                float hgt = last - first + r.size * 1.75f, cy = shift + (first + last) / 2f - r.size * 0.35f;
                Ornament.cartouche(cv, p, W / 2f, cy, Math.min(W * 0.74f, wMax + r.size * 1.6f), hgt, pal[4], Ornament.alpha(pal[1], 0xCC));
                p.setStyle(Paint.Style.FILL);
            }
            p.setTypeface(font(c, r.font));
            p.setTextSize(r.size);
            p.setColor(r.color);
            p.setShadowLayer(r.size * 0.05f, 0, r.size * 0.03f, 0x88000000);
            cv.drawText(r.text, r.x, r.y + shift - r.size * 0.36f, p);
        }
        p.clearShadowLayer();

        // الضيوف: صور دائرية وأدوار على أشرطة
        if (ng > 0) {
            float y = end - gRows * (gD0 * k + 120 * k) + shift;
            float d = gD0 * k;
            int idx = 0;
            for (int r = 0; r < gRows; r++) {
                int inRow = Math.min(perRow, ng - idx);
                float cell = (W * 0.86f) / inRow, x0 = W / 2f + cell * inRow / 2f;
                for (int j = 0; j < inRow; j++, idx++) {
                    Guest g = guests.get(idx);
                    float gx = x0 - cell * (j + 0.5f);
                    Bitmap gb = photo(g.photo);
                    if (gb != null) circlePhoto(cv, p, gb, gx, y + d / 2f, d, pal[4]);
                    else placeholder(cv, p, gx, y + d / 2f, d, pal);
                    p.setTypeface(font(c, 3));
                    p.setTextSize(30 * k);
                    float rw = Math.min(cell * 0.92f, p.measureText(g.role) + 70 * k);
                    Ornament.ribbon(cv, p, gx, y + d + 40 * k, rw, 46 * k, pal[4], pal[3]);
                    p.setColor(pal[1]);
                    p.setTextAlign(Paint.Align.CENTER);
                    cv.drawText(g.role, gx, y + d + 50 * k, p);
                    p.setTypeface(font(c, 0));
                    p.setTextSize(40 * k);
                    p.setColor(pal[3]);
                    String nm = g.name;
                    while (nm.length() > 2 && p.measureText(nm) > cell * 0.95f) nm = nm.substring(0, nm.length() - 1);
                    cv.drawText(nm, gx, y + d + 108 * k, p);
                }
                y += d + 120 * k;
            }
        }
    }

    // ---------------------------------------------------------------- الخلفيات
    private static void background(Canvas cv, Paint p, int t, int[] pal, int W, int H) {
        if (t >= Ornament.RICH) {
            p.setShader(new RadialGradient(W / 2f, H * 0.4f, Math.max(W, H) * 0.8f, pal[0], pal[1], Shader.TileMode.CLAMP));
            cv.drawRect(0, 0, W, H, p);
            p.setShader(null);
            Ornament.richBackground(cv, p, t, pal, W, H);
            return;
        }
        if (t >= Ornament.FIRST) {
            p.setShader(Ornament.radial(t)
                    ? new RadialGradient(W / 2f, H * 0.32f, Math.max(W, H) * 0.85f, pal[0], pal[1], Shader.TileMode.CLAMP)
                    : new LinearGradient(0, 0, 0, H, pal[0], pal[1], Shader.TileMode.CLAMP));
            cv.drawRect(0, 0, W, H, p);
            Ornament.draw(cv, p, t, pal, W, H);
            return;
        }
        p.setShader(t == 5 || t == 0
                ? new RadialGradient(W / 2f, H * 0.32f, Math.max(W, H) * 0.85f, pal[0], pal[1], Shader.TileMode.CLAMP)
                : new LinearGradient(0, 0, 0, H, pal[0], pal[1], Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, W, H, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        switch (t) {
            case 0: { // إطار مزدوج مع زخارف الزوايا
                p.setColor(pal[4]);
                p.setStrokeWidth(5);
                cv.drawRect(34, 34, W - 34, H - 34, p);
                p.setStrokeWidth(2);
                cv.drawRect(52, 52, W - 52, H - 52, p);
                p.setStyle(Paint.Style.FILL);
                float[][] cs = {{43, 43}, {W - 43, 43}, {43, H - 43}, {W - 43, H - 43}};
                for (float[] c0 : cs) diamond(cv, p, c0[0], c0[1], 20);
                diamond(cv, p, W / 2f, 43, 14);
                diamond(cv, p, W / 2f, H - 43, 14);
                break;
            }
            case 1: { // قوس ذهبي في الأعلى
                p.setColor(pal[4]);
                p.setStrokeWidth(4);
                Path a = new Path();
                float m = 60, ah = H * 0.11f;
                a.moveTo(m, H - m);
                a.lineTo(m, ah + W * 0.22f);
                a.quadTo(m, ah, W / 2f, ah * 0.55f);
                a.quadTo(W - m, ah, W - m, ah + W * 0.22f);
                a.lineTo(W - m, H - m);
                a.close();
                cv.drawPath(a, p);
                p.setStrokeWidth(1.5f);
                Path b = new Path();
                float n = 78;
                b.moveTo(n, H - n);
                b.lineTo(n, ah + W * 0.22f);
                b.quadTo(n, ah + 18, W / 2f, ah * 0.55f + 18);
                b.quadTo(W - n, ah + 18, W - n, ah + W * 0.22f);
                b.lineTo(W - n, H - n);
                b.close();
                cv.drawPath(b, p);
                p.setStyle(Paint.Style.FILL);
                diamond(cv, p, W / 2f, ah * 0.55f - 22, 16);
                break;
            }
            case 2: { // شريط حداد أسود في الزاوية العليا اليمنى + إطار رفيع
                p.setColor(pal[4]);
                p.setStrokeWidth(2);
                cv.drawRect(40, 40, W - 40, H - 40, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF111111);
                Path r = new Path();
                float s = W * 0.30f, bw = W * 0.075f;
                r.moveTo(W - s, 0);
                r.lineTo(W - s + bw * 1.414f, 0);
                r.lineTo(W, s - bw * 1.414f);
                r.lineTo(W, s);
                r.close();
                cv.drawPath(r, p);
                break;
            }
            case 3: { // شريط ذهبي عمودي ودوائر خافتة
                p.setStyle(Paint.Style.FILL);
                p.setColor(pal[4]);
                cv.drawRect(W - 70, H * 0.12f, W - 58, H * 0.88f, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2);
                p.setColor(0x22FFFFFF);
                for (int i = 1; i <= 5; i++) cv.drawCircle(0, H, W * 0.12f * i, p);
                p.setColor(0x18FFFFFF);
                for (int i = 1; i <= 3; i++) cv.drawCircle(W, 0, W * 0.1f * i, p);
                break;
            }
            case 4: { // نجوم ثمانية خافتة وإطار مستدير
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f);
                p.setColor(0x1FF2C94C);
                float step = 120;
                for (float yy = step / 2; yy < H; yy += step)
                    for (float xx = step / 2; xx < W; xx += step) star(cv, p, xx, yy, 26);
                p.setColor(pal[4]);
                p.setStrokeWidth(3);
                cv.drawRoundRect(new RectF(44, 44, W - 44, H - 44), 40, 40, p);
                break;
            }
            case 5: { // هالة علوية وخطان رفيعان
                p.setStyle(Paint.Style.FILL);
                p.setShader(new RadialGradient(W / 2f, 0, W * 0.6f, 0x448FA3C7, 0x008FA3C7, Shader.TileMode.CLAMP));
                cv.drawRect(0, 0, W, H * 0.5f, p);
                p.setShader(null);
                p.setColor(pal[4]);
                cv.drawRect(W * 0.3f, 70, W * 0.7f, 73, p);
                cv.drawRect(W * 0.3f, H - 73, W * 0.7f, H - 70, p);
                break;
            }
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void diamond(Canvas cv, Paint p, float x, float y, float r) {
        Path d = new Path();
        d.moveTo(x, y - r); d.lineTo(x + r, y); d.lineTo(x, y + r); d.lineTo(x - r, y); d.close();
        cv.drawPath(d, p);
    }

    private static void star(Canvas cv, Paint p, float x, float y, float r) {
        cv.drawRect(x - r * 0.7f, y - r * 0.7f, x + r * 0.7f, y + r * 0.7f, p);
        cv.save();
        cv.rotate(45, x, y);
        cv.drawRect(x - r * 0.7f, y - r * 0.7f, x + r * 0.7f, y + r * 0.7f, p);
        cv.restore();
    }

    private static void circlePhoto(Canvas cv, Paint p, Bitmap b, float x, float y, float d, int ring) {
        float s = Math.max(d / b.getWidth(), d / b.getHeight());
        Matrix mx = new Matrix();
        mx.setScale(s, s);
        mx.postTranslate(x - b.getWidth() * s / 2f, y - b.getHeight() * s / 2f);
        BitmapShader sh = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        sh.setLocalMatrix(mx);
        Paint ip = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        ip.setShader(sh);
        cv.drawCircle(x, y, d / 2f, ip);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(ring);
        p.setStrokeWidth(Math.max(3, d * 0.025f));
        cv.drawCircle(x, y, d / 2f + d * 0.02f, p);
        p.setStrokeWidth(1.5f);
        cv.drawCircle(x, y, d / 2f + d * 0.055f, p);
        p.setStyle(Paint.Style.FILL);
    }

    private static void placeholder(Canvas cv, Paint p, float x, float y, float d, int[] pal) {
        p.setStyle(Paint.Style.FILL);
        p.setColor((pal[2] & 0x00FFFFFF) | 0x22000000);
        cv.drawCircle(x, y, d / 2f, p);
        p.setColor((pal[2] & 0x00FFFFFF) | 0x66000000);
        cv.drawCircle(x, y - d * 0.1f, d * 0.17f, p);
        cv.drawArc(new RectF(x - d * 0.3f, y + d * 0.1f, x + d * 0.3f, y + d * 0.6f), 180, 180, true, p);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(pal[4]);
        p.setStrokeWidth(Math.max(3, d * 0.025f));
        cv.drawCircle(x, y, d / 2f + d * 0.02f, p);
        p.setStyle(Paint.Style.FILL);
    }

    private static List<String> wrap(Paint m, String text, float maxW) {
        List<String> out = new ArrayList<>();
        for (String para : (text == null ? "" : text).split("\n")) {
            String[] words = para.trim().split("\\s+");
            StringBuilder cur = new StringBuilder();
            for (String w : words) {
                if (w.isEmpty()) continue;
                String test = cur.length() == 0 ? w : cur + " " + w;
                if (m.measureText(test) <= maxW || cur.length() == 0) { cur.setLength(0); cur.append(test); }
                else { out.add(cur.toString()); cur.setLength(0); cur.append(w); }
            }
            if (cur.length() > 0) out.add(cur.toString());
        }
        return out;
    }

    Bitmap render(Context c) {
        int W = width(), H = height();
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        draw(c, new Canvas(b), W, H, -1);
        return b;
    }

    // ================================================================ التخزين
    JSONObject toJson() throws Exception {
        JSONObject j = new JSONObject();
        j.put("id", id); j.put("kind", kind); j.put("tpl", tpl); j.put("ratio", ratio); j.put("main", mainPhoto); j.put("u", updated);
        JSONArray a = new JSONArray();
        for (Line l : lines) { JSONObject o = new JSONObject(); o.put("t", l.text); o.put("s", l.size); o.put("f", l.font); o.put("a", l.accent); a.put(o); }
        j.put("lines", a);
        JSONArray g = new JSONArray();
        for (Guest x : guests) { JSONObject o = new JSONObject(); o.put("p", x.photo); o.put("r", x.role); o.put("n", x.name); g.put(o); }
        j.put("guests", g);
        j.put("tv", tv); j.put("ts", tvStart); j.put("td", tvDays);
        return j;
    }

    static Poster fromJson(JSONObject j) {
        Poster p = new Poster();
        p.id = j.optString("id", p.id); p.kind = j.optInt("kind"); p.tpl = j.optInt("tpl"); p.ratio = j.optInt("ratio");
        p.mainPhoto = j.optString("main"); p.updated = j.optLong("u", p.updated);
        p.tv = j.optBoolean("tv"); p.tvStart = j.optLong("ts", p.tvStart); p.tvDays = j.optInt("td", 1);
        JSONArray a = j.optJSONArray("lines");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) p.lines.add(new Line(o.optString("t"), o.optInt("s", 40), o.optInt("f"), o.optBoolean("a")));
        }
        JSONArray g = j.optJSONArray("guests");
        if (g != null) for (int i = 0; i < g.length(); i++) {
            JSONObject o = g.optJSONObject(i);
            if (o == null) continue;
            Guest x = new Guest(); x.photo = o.optString("p"); x.role = o.optString("r"); x.name = o.optString("n");
            p.guests.add(x);
        }
        return p;
    }

    static List<Poster> all(Context c) {
        List<Poster> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(Store.state(c).getString("posters", "[]"));
            for (int i = 0; i < a.length(); i++) l.add(fromJson(a.getJSONObject(i)));
        } catch (Exception ignored) { }
        return l;
    }

    static Poster byId(Context c, String id) {
        for (Poster p : all(c)) if (p.id.equals(id)) return p;
        return null;
    }

    static void save(Context c, Poster p) {
        p.updated = System.currentTimeMillis();
        List<Poster> l = all(c);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id.equals(p.id)) l.remove(i);
        l.add(0, p);
        write(c, l);
    }

    static void delete(Context c, Poster p) {
        List<Poster> l = all(c);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id.equals(p.id)) l.remove(i);
        write(c, l);
        deleteFile(p.mainPhoto);
        for (Guest g : p.guests) deleteFile(g.photo);
    }

    static void deleteFile(String path) {
        if (path == null || path.isEmpty()) return;
        forget(path);
        try { new File(path).delete(); } catch (Exception ignored) { }
    }

    private static void write(Context c, List<Poster> l) {
        try {
            JSONArray a = new JSONArray();
            for (Poster p : l) a.put(p.toJson());
            Store.state(c).edit().putString("posters", a.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** نسخ صورة من الهاتف إلى مجلد التطبيق بعد تصغيرها (حد أقصى 900 بكسل) */
    static String importImage(Context c, android.net.Uri uri) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (java.io.InputStream in = c.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / sample > 1800) sample *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        Bitmap b;
        try (java.io.InputStream in = c.getContentResolver().openInputStream(uri)) { b = BitmapFactory.decodeStream(in, null, o2); }
        if (b == null) throw new Exception("تعذّر قراءة الصورة");
        float s = 900f / Math.max(b.getWidth(), b.getHeight());
        if (s < 1) {
            Bitmap r = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * s), Math.round(b.getHeight() * s), true);
            if (r != b) b.recycle();
            b = r;
        }
        File dir = new File(c.getFilesDir(), "posters");
        dir.mkdirs();
        File f = new File(dir, iq.jafari.mathana.core.Models.newId() + ".jpg");
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.JPEG, 90, out); }
        b.recycle();
        return f.getAbsolutePath();
    }
}
