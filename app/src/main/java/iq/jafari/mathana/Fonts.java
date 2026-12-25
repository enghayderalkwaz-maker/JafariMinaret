package iq.jafari.mathana;

import android.content.Context;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * خطوط القراءة للقرآن والأدعية والزيارات.
 * الخطوط مرخّصة برخصة SIL OFL الحرة وتُضمَّن في assets/fonts أثناء البناء (tools/fetch_fonts.py).
 * يُعرض في القائمة فقط ما هو موجود فعلاً، و«خط الهاتف» متاح دائماً.
 */
final class Fonts {
    private Fonts() { }

    static final class F {
        final String id, label, asset;
        final float spacing; // تباعد الأسطر المناسب للخط
        F(String id, String label, String asset, float spacing) { this.id = id; this.label = label; this.asset = asset; this.spacing = spacing; }
    }

    static final F[] ALL = {
            new F("amiri_quran", "الأميري القرآني (الرسم العثماني)", "fonts/amiri_quran.ttf", 1.15f),
            new F("amiri", "الأميري (نسخ كلاسيكي)", "fonts/amiri.ttf", 1.15f),
            new F("scheherazade", "شهرزاد (واضح وكبير)", "fonts/scheherazade.ttf", 1.2f),
            new F("naskh", "النسخ الحديث (نوتو)", "fonts/naskh.ttf", 1.35f),
            new F("lateef", "لطيف (خفيف)", "fonts/lateef.ttf", 1.2f),
            new F("system", "خط الهاتف (الافتراضي القديم)", null, 1.35f),
    };

    private static final Map<String, Typeface> cache = new HashMap<>();
    private static final Map<String, Boolean> present = new HashMap<>();

    static boolean available(Context c, F f) {
        if (f.asset == null) return true;
        Boolean b = present.get(f.id);
        if (b != null) return b;
        boolean ok;
        try { c.getAssets().open(f.asset).close(); ok = true; } catch (Exception e) { ok = false; }
        present.put(f.id, ok);
        return ok;
    }

    static List<F> list(Context c) {
        List<F> out = new ArrayList<>();
        for (F f : ALL) if (available(c, f)) out.add(f);
        return out;
    }

    static F byId(Context c, String id) {
        for (F f : ALL) if (f.id.equals(id) && available(c, f)) return f;
        return null;
    }

    /** الخط المختار: kind = "q" للقرآن، "d" للأدعية والزيارات */
    static F current(Context c, String kind) {
        String id = c.getSharedPreferences("reader", Context.MODE_PRIVATE).getString("font_" + kind, null);
        F f = id == null ? null : byId(c, id);
        if (f != null) return f;
        // الافتراضي: الأميري القرآني للقرآن، والأميري للأدعية، وإن لم يتوفرا فخط الهاتف
        String[] pref = "q".equals(kind) ? new String[]{"amiri_quran", "amiri", "scheherazade"} : new String[]{"amiri", "scheherazade", "naskh"};
        for (String p : pref) { f = byId(c, p); if (f != null) return f; }
        return ALL[ALL.length - 1];
    }

    static void set(Context c, String kind, String id) {
        c.getSharedPreferences("reader", Context.MODE_PRIVATE).edit().putString("font_" + kind, id).apply();
    }

    static Typeface typeface(Context c, F f) {
        if (f == null || f.asset == null) return Typeface.DEFAULT;
        Typeface t = cache.get(f.id);
        if (t != null) return t;
        try { t = Typeface.createFromAsset(c.getAssets(), f.asset); } catch (Exception e) { t = Typeface.DEFAULT; }
        cache.put(f.id, t);
        return t;
    }

    static Typeface typeface(Context c, String kind) { return typeface(c, current(c, kind)); }

    /** خط من ملف في assets/fonts بالاسم (للعناوين) — يرجع الخط العريض للهاتف إن لم يوجد */
    static Typeface file(Context c, String name) {
        Typeface t = cache.get("file:" + name);
        if (t != null) return t;
        try { t = Typeface.createFromAsset(c.getAssets(), "fonts/" + name + ".ttf"); } catch (Exception e) { t = Typeface.DEFAULT_BOLD; }
        cache.put("file:" + name, t);
        return t;
    }

    static Typeface bold(Context c, String kind) { return Typeface.create(typeface(c, kind), Typeface.BOLD); }

    static String kindName(String kind) { return "q".equals(kind) ? "خط القرآن الكريم" : "خط الأدعية والزيارات"; }

    /** نافذة اختيار الخط: كل خيار يُعرض بنموذج مكتوب بالخط نفسه */
    static void choose(android.app.Activity a, String kind, Runnable after) {
        String sample = "q".equals(kind) ? "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ ﴿١﴾"
                : "اللّهُمَّ إِنّي أَسْأَلُكَ بِرَحْمَتِكَ الَّتي وَسِعَتْ كُلَّ شَيْءٍ";
        F cur = current(a, kind);
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        android.widget.LinearLayout box = Ui.vbox(a);
        int p = Ui.dp(a, 14);
        box.setPadding(p, Ui.dp(a, 6), p, Ui.dp(a, 6));
        sv.addView(box);
        android.app.AlertDialog[] dlg = new android.app.AlertDialog[1];
        for (F f : list(a)) {
            android.widget.LinearLayout item = Ui.vbox(a);
            item.setBackground(Ui.softBg(a, 12));
            item.setPadding(p, Ui.dp(a, 8), p, Ui.dp(a, 8));
            android.widget.TextView name = Ui.text(a, (f == cur ? "✓ " : "") + f.label, 13, true, f == cur ? Ui.GREEN : Ui.MUTED);
            item.addView(name);
            android.widget.TextView t = Ui.text(a, sample, 22, false, Ui.INK);
            t.setTypeface(typeface(a, f));
            t.setGravity(android.view.Gravity.CENTER);
            item.addView(t);
            item.setClickable(true);
            item.setOnClickListener(v -> {
                set(a, kind, f.id);
                if (dlg[0] != null) dlg[0].dismiss();
                if (after != null) after.run();
            });
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, Ui.dp(a, 4), 0, Ui.dp(a, 4));
            box.addView(item, lp);
        }
        if (list(a).size() <= 1)
            box.addView(Ui.text(a, "لم تُضمَّن خطوط إضافية في هذه النسخة.", 13, false, Ui.MUTED));
        dlg[0] = new android.app.AlertDialog.Builder(a).setTitle(kindName(kind)).setView(sv)
                .setNegativeButton("إغلاق", null).show();
    }
}
