package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;

/** ختمة الجامع: توزيع الأجزاء الثلاثين على المصلين بأسمائهم ومتابعة إنجازها */
public class KhatmaActivity extends Activity {
    static final int FREE = 0, TAKEN = 1, DONE = 2;
    /** بداية كل جزء: {السورة، الآية} */
    static final int[][] JUZ = {{1, 1}, {2, 142}, {2, 253}, {3, 93}, {4, 24}, {4, 148}, {5, 82}, {6, 111}, {7, 88}, {8, 41},
            {9, 93}, {11, 6}, {12, 53}, {15, 1}, {17, 1}, {18, 75}, {21, 1}, {23, 1}, {25, 21}, {27, 56},
            {29, 46}, {33, 31}, {36, 28}, {39, 32}, {41, 47}, {46, 1}, {51, 31}, {58, 1}, {67, 1}, {78, 1}};

    // ---------------------------------------------------------------- البيانات
    /** الإهداء العام الثابت بعد الأسماء */
    static final String GENERAL = "وإلى جميع المؤمنين والمؤمنات، ومن لم يذكرهم ذاكر من شيعة أمير المؤمنين عليه السلام";

    static final class K {
        java.util.List<String> deds = new java.util.ArrayList<>(); // أسماء المهدى إليهم بالتسلسل
        long start = LocalDate.now().toEpochDay();
        int count = 0; // مجموع كل الختمات المكتملة سابقاً
        /** ختمات كل شهر هجري: المفتاح «سنة-شهر» */
        java.util.Map<String, Integer> months = new java.util.TreeMap<>();
        /** الشهر الذي اكتملت فيه الختمة الجارية (فارغ إن لم تكتمل) */
        String doneKey = "";
        int[] state = new int[30];
        String[] names = new String[30];
        K() { for (int i = 0; i < 30; i++) names[i] = ""; }
        int done() { int n = 0; for (int s : state) if (s == DONE) n++; return n; }
        int taken() { int n = 0; for (int s : state) if (s == TAKEN) n++; return n; }
        /** مجموع كل الختمات المكتملة (مع الحالية إن تمّت) */
        int completed() { return count + (done() == 30 ? 1 : 0); }
        private int stored(String key) { Integer n = months.get(key); return n == null ? 0 : n; }
        /** ختمات شهر معيّن (مع الحالية إن تمّت فيه) */
        int monthCompleted(String key) { return stored(key) + (done() == 30 && key.equals(doneKey.isEmpty() ? key : doneKey) ? 1 : 0); }
        /** رقم الختمة الجارية في هذا الشهر */
        int number(String key) { return stored(key) + 1; }
        /** نص الإهداء كاملاً: الأسماء مرقّمة ثم الإهداء العام */
        String dedicationText(boolean numbered) {
            StringBuilder b = new StringBuilder();
            java.util.List<String> deds = GlobalDeds.merge(GlobalDeds.cached(), this.deds); // العامة من المشرف أولاً
            for (int i = 0; i < deds.size(); i++) {
                if (numbered) b.append(MosqueTvActivity.ar(String.valueOf(i + 1))).append("- ").append(deds.get(i)).append('\n');
                else b.append(i > 0 ? "، " : "").append(deds.get(i));
            }
            if (!numbered && !deds.isEmpty()) b.append("، ");
            b.append(deds.isEmpty() ? GENERAL.substring(GENERAL.indexOf(' ') + 1) : GENERAL);
            return b.toString();
        }
    }

    static K load(Context c) {
        K k = new K();
        try {
            JSONObject j = new JSONObject(Store.state(c).getString("khatma", "{}"));
            JSONArray d = j.optJSONArray("deds");
            if (d != null) { for (int i = 0; i < d.length(); i++) { String x = d.optString(i).trim(); if (!x.isEmpty()) k.deds.add(x); } }
            else if (!j.optString("ded").trim().isEmpty()) k.deds.add(j.optString("ded").trim()); // الصيغة القديمة
            k.start = j.optLong("start", k.start);
            k.count = j.optInt("count");
            k.doneKey = j.optString("doneKey");
            JSONObject mo = j.optJSONObject("months");
            if (mo != null) for (java.util.Iterator<String> it = mo.keys(); it.hasNext(); ) { String key = it.next(); k.months.put(key, mo.optInt(key)); }
            JSONArray a = j.optJSONArray("juz");
            if (a != null) for (int i = 0; i < Math.min(30, a.length()); i++) {
                JSONObject o = a.getJSONObject(i);
                k.state[i] = o.optInt("s"); k.names[i] = o.optString("n");
            }
        } catch (Exception ignored) { }
        return k;
    }

    static void save(Context c, K k) {
        try {
            JSONObject j = new JSONObject();
            j.put("deds", new JSONArray(k.deds)); j.put("start", k.start); j.put("count", k.count);
            j.put("doneKey", k.doneKey);
            j.put("months", new JSONObject(k.months));
            JSONArray a = new JSONArray();
            for (int i = 0; i < 30; i++) { JSONObject o = new JSONObject(); o.put("s", k.state[i]); o.put("n", k.names[i]); a.put(o); }
            j.put("juz", a);
            Store.state(c).edit().putString("khatma", j.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** مفتاح الشهر الهجري الحالي «سنة-شهر» */
    static String monthKey(Context c) {
        iq.jafari.mathana.core.Hijri.HDate h = Store.planner(c).hijri().of(LocalDate.now());
        return h.y + "-" + h.m;
    }

    /** اسم شهر من مفتاحه، مثل «رمضان المبارك ١٤٤٨ هـ» */
    static String monthTitle(String key) {
        try {
            String[] p = key.split("-");
            return iq.jafari.mathana.core.Hijri.fullName(Integer.parseInt(p[1])) + " " + MosqueTvActivity.ar(p[0]) + " هـ";
        } catch (Exception e) { return key; }
    }

    /** هل توجد ختمة جارية (فيها جزء محجوز أو منجز) */
    static boolean active(Context c) { K k = load(c); return k.done() + k.taken() > 0; }

    /** نص للمشاركة على واتساب */
    static String shareText(Context c, K k) {
        String mk = monthKey(c);
        StringBuilder b = new StringBuilder("📖 ختمة الجامع رقم " + k.number(mk) + " لشهر " + monthTitle(mk));
        String mn = MosqueTvActivity.mosqueName(c);
        if (!mn.isEmpty()) b.append(" — ").append(mn);
        b.append('\n');
        b.append("يُهدى ثوابها إلى:\n").append(k.dedicationText(true)).append('\n');
        if (k.monthCompleted(mk) > 0) b.append("الختمات المكتملة هذا الشهر: ").append(k.monthCompleted(mk)).append('\n');
        b.append("أُنجز ").append(k.done()).append(" من ٣٠، ومحجوز ").append(k.taken()).append("\n\n");
        for (int i = 0; i < 30; i++) {
            b.append(i + 1).append(". ");
            if (k.state[i] == DONE) b.append("✅ ").append(k.names[i]);
            else if (k.state[i] == TAKEN) b.append("⏳ ").append(k.names[i]);
            else b.append("— متاح");
            b.append('\n');
        }
        b.append("\nللحجز راسل مسؤول الجامع. تقبّل الله.");
        return b.toString();
    }

    // ---------------------------------------------------------------- الواجهة
    private LinearLayout box;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        GlobalDeds.get(this);
        android.content.Context app = getApplicationContext();
        new Thread(() -> { if (GlobalDeds.refreshIfStale(app)) runOnUiThread(() -> { if (!isFinishing()) render(); }); }).start();
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.header(this, "ختمة الجامع", true);
        root.addView(top);
        ScrollView sc = new ScrollView(this);
        box = Ui.vbox(this);
        int p = Ui.dp(this, 12);
        box.setPadding(p, p, p, p);
        sc.addView(box);
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        Ui.fitSystemBars(root, top, sc);
        render();
    }

    private void render() {
        box.removeAllViews();
        K k = load(this);

        LinearLayout head = Ui.card(this);
        String mk = monthKey(this);
        head.addView(Ui.text(this, "شهر " + monthTitle(mk), 15, true, Ui.GOLD));
        head.addView(Ui.text(this, "الختمة رقم " + MosqueTvActivity.ar(String.valueOf(k.number(mk)))
                + "  ·  المكتملة هذا الشهر: " + MosqueTvActivity.ar(String.valueOf(k.monthCompleted(mk))), 17, true, Ui.GREEN));
        head.addView(Ui.text(this, "يُهدى ثوابها إلى:", 15, true, Ui.INK));
        java.util.List<String> gd = GlobalDeds.get(this);
        for (int i = 0; i < gd.size(); i++)
            head.addView(Ui.text(this, MosqueTvActivity.ar(String.valueOf(i + 1)) + "- " + gd.get(i), 16, false, Ui.INK));
        for (int i = 0; i < k.deds.size(); i++) {
            int fi = i;
            TextView t = Ui.text(this, MosqueTvActivity.ar(String.valueOf(gd.size() + i + 1)) + "- " + k.deds.get(i), 16, false, Ui.INK);
            t.setPadding(0, Ui.dp(this, 5), 0, Ui.dp(this, 5));
            t.setOnClickListener(v -> dedMenu(k, fi));
            head.addView(t);
        }
        head.addView(Ui.text(this, k.deds.isEmpty() && gd.isEmpty() ? k.dedicationText(true) : GENERAL, 15, false, Ui.GOLD));
        head.addView(Ui.button(this, "+ إضافة اسم للإهداء", v -> Ui.input(this, "اسم المهدى إليه (مثال: روح المرحوم الحاج فلان)", "", false, s -> {
            String x = s.replaceAll("\\s+", " ").trim();
            if (x.isEmpty()) return;
            k.deds.add(x); save(this, k); render();
        })));
        if (!k.deds.isEmpty()) head.addView(Ui.text(this, "اضغط على الاسم لتعديله أو حذفه أو تغيير ترتيبه.", 12, false, Ui.MUTED));
        head.addView(Ui.text(this, "أُنجز " + k.done() + " من ٣٠ · محجوز " + k.taken() + " · متاح " + (30 - k.done() - k.taken())
                , 14, true, Ui.GREEN));
        // شريط التقدم
        LinearLayout bar = Ui.hbox(this);
        GradientDrawable bg = new GradientDrawable(); bg.setColor(Color.parseColor("#ECE6D6")); bg.setCornerRadius(Ui.dp(this, 4));
        bar.setBackground(bg);
        View fill = new View(this);
        GradientDrawable fg = new GradientDrawable(); fg.setColor(Ui.GREEN); fg.setCornerRadius(Ui.dp(this, 4));
        fill.setBackground(fg);
        bar.addView(fill, new LinearLayout.LayoutParams(0, Ui.dp(this, 8), Math.max(0.001f, k.done())));
        View rest = new View(this);
        bar.addView(rest, new LinearLayout.LayoutParams(0, Ui.dp(this, 8), Math.max(0.001f, 30 - k.done())));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 8));
        blp.setMargins(0, Ui.dp(this, 8), 0, 0);
        head.addView(bar, blp);
        box.addView(head);

        // شبكة الأجزاء: 5 في كل صف
        LinearLayout grid = Ui.card(this);
        grid.addView(Ui.text(this, "اضغط على الجزء لحجزه أو تعليمه منجزاً", 13, false, Ui.MUTED));
        for (int r = 0; r < 6; r++) {
            LinearLayout row = Ui.hbox(this);
            for (int c = 0; c < 5; c++) {
                int i = r * 5 + c;
                row.addView(cell(k, i), cellLp());
            }
            grid.addView(row);
        }
        box.addView(grid);

        LinearLayout btns = Ui.hbox(this);
        btns.addView(Ui.primary(this, "مشاركة القائمة (واتساب)", v -> MosqueReport.sendWhatsApp(this, shareText(this, k))), Ui.weight(1));
        box.addView(btns);
        box.addView(Ui.button(this, "بدء ختمة جديدة", v -> new AlertDialog.Builder(this).setTitle("بدء ختمة جديدة")
                .setMessage("تُمسح أسماء القرّاء وحالة الأجزاء" + (k.done() == 30 ? "، وتُحسب الختمة الحالية مكتملة." : ".") + "\nهل تبقى أسماء الإهداء نفسها؟")
                .setPositiveButton("إبقاء الإهداء", (d, w) -> newKhatma(k, true))
                .setNeutralButton("مسح الإهداء أيضاً", (d, w) -> newKhatma(k, false))
                .setNegativeButton("إلغاء", null).show()));
        box.addView(Ui.button(this, "تعديل عدد ختمات هذا الشهر", v -> Ui.input(this, "عدد الختمات المكتملة في شهر " + monthTitle(mk) + " قبل الختمة الحالية",
                String.valueOf(k.stored(mk)), true, s -> {
            try {
                int n = Math.max(0, Integer.parseInt(s.replaceAll("[^0-9]", "")));
                k.count += n - k.stored(mk);
                if (k.count < 0) k.count = 0;
                k.months.put(mk, n); save(this, k); render();
            } catch (Exception ignored) { }
        })));
        // سجل الأشهر السابقة
        java.util.List<String> past = new java.util.ArrayList<>();
        for (java.util.Map.Entry<String, Integer> e : k.months.entrySet()) if (!e.getKey().equals(mk) && e.getValue() > 0) past.add(e.getKey());
        past.sort((a, x) -> { String[] p = a.split("-"), q = x.split("-");
            int c = Integer.compare(Integer.parseInt(q[0]), Integer.parseInt(p[0])); return c != 0 ? c : Integer.compare(Integer.parseInt(q[1]), Integer.parseInt(p[1])); });
        if (!past.isEmpty()) {
            LinearLayout hist = Ui.card(this);
            hist.addView(Ui.text(this, "ختمات الأشهر السابقة", 15, true, Ui.GREEN));
            for (int i = 0; i < Math.min(12, past.size()); i++)
                hist.addView(Ui.text(this, monthTitle(past.get(i)) + ": " + MosqueTvActivity.ar(String.valueOf(k.months.get(past.get(i)))) + " ختمة", 14, false, Ui.INK));
            hist.addView(Ui.text(this, "مجموع كل الختمات: " + MosqueTvActivity.ar(String.valueOf(k.completed())), 13, false, Ui.MUTED));
            box.addView(hist);
        }
        box.addView(Ui.text(this, "يظهر رقم الختمة وعدد الختمات المكتملة والإهداء ونسبة الإنجاز على شاشة الجامع. وعند اكتمال الأجزاء الثلاثين يُعرض دعاء ختم القرآن.", 12, false, Ui.MUTED));
    }

    private void newKhatma(K k, boolean keepDeds) {
        K n = new K();
        n.count = k.completed();
        n.months.putAll(k.months);
        if (k.done() == 30) {
            String key = k.doneKey.isEmpty() ? monthKey(this) : k.doneKey;
            n.months.put(key, k.stored(key) + 1);
        }
        if (keepDeds) n.deds.addAll(k.deds);
        save(this, n);
        render();
    }

    private void dedMenu(K k, int i) {
        java.util.List<String> items = new java.util.ArrayList<>();
        items.add("تعديل الاسم");
        if (i > 0) items.add("نقله للأعلى");
        if (i < k.deds.size() - 1) items.add("نقله للأسفل");
        items.add("حذف");
        new AlertDialog.Builder(this).setTitle(k.deds.get(i)).setItems(items.toArray(new String[0]), (d, w) -> {
            String it = items.get(w);
            if (it.startsWith("تعديل")) Ui.input(this, "تعديل الاسم", k.deds.get(i), false, s -> {
                String x = s.replaceAll("\\s+", " ").trim();
                if (!x.isEmpty()) { k.deds.set(i, x); save(this, k); render(); }
            });
            else if (it.contains("للأعلى")) { java.util.Collections.swap(k.deds, i, i - 1); save(this, k); render(); }
            else if (it.contains("للأسفل")) { java.util.Collections.swap(k.deds, i, i + 1); save(this, k); render(); }
            else Ui.confirm(this, "حذف «" + k.deds.get(i) + "» من الإهداء؟", () -> { k.deds.remove(i); save(this, k); render(); });
        }).setNegativeButton("إغلاق", null).show();
    }

    private LinearLayout.LayoutParams cellLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 62), 1);
        int m = Ui.dp(this, 3);
        lp.setMargins(m, m, m, m);
        return lp;
    }

    private View cell(K k, int i) {
        LinearLayout v = Ui.vbox(this);
        v.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(Ui.dp(this, 12));
        int st = k.state[i];
        int fg;
        if (st == DONE) { g.setColor(Ui.GREEN); fg = Color.WHITE; }
        else if (st == TAKEN) { g.setColor(Color.parseColor("#FBF3DC")); g.setStroke(Ui.dp(this, 1), Color.parseColor("#EBD9A4")); fg = Color.parseColor("#5C4410"); }
        else { g.setColor(Color.WHITE); g.setStroke(Ui.dp(this, 1), Color.parseColor("#C9BFA5")); fg = Color.BLACK; }
        v.setBackground(g);
        TextView n = Ui.text(this, MosqueTvActivity.ar(String.valueOf(i + 1)), 17, true, fg);
        n.setGravity(Gravity.CENTER);
        String sub = st == DONE ? "✓" : st == TAKEN ? first(k.names[i]) : "متاح";
        TextView s = Ui.text(this, sub, 11, false, fg);
        s.setGravity(Gravity.CENTER);
        s.setSingleLine(true);
        v.addView(n); v.addView(s);
        v.setOnClickListener(x -> tap(k, i));
        return v;
    }

    private static String first(String name) {
        String t = name.trim();
        int sp = t.indexOf(' ');
        return sp > 0 ? t.substring(0, sp) : t;
    }

    private void tap(K k, int i) {
        String title = "الجزء " + (i + 1) + (k.names[i].isEmpty() ? "" : " — " + k.names[i]);
        String[] items;
        int st = k.state[i];
        if (st == FREE) items = new String[]{"حجز باسم قارئ", "قراءته الآن في التطبيق"};
        else if (st == TAKEN) items = new String[]{"✓ تم الإكمال", "قراءته الآن في التطبيق", "تغيير الاسم", "إلغاء الحجز"};
        else items = new String[]{"قراءته في التطبيق", "إرجاعه إلى غير مكتمل"};
        new AlertDialog.Builder(this).setTitle(title).setItems(items, (d, w) -> {
            String it = items[w];
            if (it.startsWith("حجز") || it.startsWith("تغيير")) {
                Ui.input(this, "اسم القارئ", k.names[i], false, s -> {
                    if (s.isEmpty()) return;
                    k.names[i] = s; if (k.state[i] == FREE) k.state[i] = TAKEN; save(this, k); render();
                });
            } else if (it.startsWith("✓")) {
                k.state[i] = DONE;
                if (k.done() == 30) k.doneKey = monthKey(this); // تُحسب لشهر اكتمالها
                save(this, k); render();
                if (k.done() == 30) completed(k);
            } else if (it.startsWith("قراءته")) {
                startActivity(ReaderActivity.range(this, "الجزء " + MosqueTvActivity.ar(String.valueOf(i + 1)), JUZ, i));
            } else if (it.startsWith("إلغاء")) {
                k.state[i] = FREE; k.names[i] = ""; save(this, k); render();
            } else if (it.startsWith("إرجاعه")) {
                k.state[i] = k.names[i].isEmpty() ? FREE : TAKEN; k.doneKey = ""; save(this, k); render();
            }
        }).setNegativeButton("إغلاق", null).show();
    }

    private void completed(K k) {
        new AlertDialog.Builder(this).setTitle("تمّت الختمة ✦")
                .setMessage("اكتملت الأجزاء الثلاثون، وثوابها إلى " + k.dedicationText(false) + ". تقبّل الله.")
                .setPositiveButton("دعاء ختم القرآن", (d, w) -> startActivity(new Intent(this, ReaderActivity.class).putExtra("id", "AS42")))
                .setNeutralButton("مشاركة", (d, w) -> MosqueReport.sendWhatsApp(this, "✦ تمّت ختمة القرآن الكريم في الجامع"
                        + " إهداءً إلى " + k.dedicationText(false) + "\nجزى الله القرّاء خيراً وتقبّل منهم."))
                .setNegativeButton("إغلاق", null).show();
    }
}
