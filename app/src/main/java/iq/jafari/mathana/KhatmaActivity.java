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
    static final class K {
        String dedication = "";
        long start = LocalDate.now().toEpochDay();
        int count = 0; // عدد الختمات المكتملة سابقاً
        int[] state = new int[30];
        String[] names = new String[30];
        K() { for (int i = 0; i < 30; i++) names[i] = ""; }
        int done() { int n = 0; for (int s : state) if (s == DONE) n++; return n; }
        int taken() { int n = 0; for (int s : state) if (s == TAKEN) n++; return n; }
    }

    static K load(Context c) {
        K k = new K();
        try {
            JSONObject j = new JSONObject(Store.state(c).getString("khatma", "{}"));
            k.dedication = j.optString("ded");
            k.start = j.optLong("start", k.start);
            k.count = j.optInt("count");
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
            j.put("ded", k.dedication); j.put("start", k.start); j.put("count", k.count);
            JSONArray a = new JSONArray();
            for (int i = 0; i < 30; i++) { JSONObject o = new JSONObject(); o.put("s", k.state[i]); o.put("n", k.names[i]); a.put(o); }
            j.put("juz", a);
            Store.state(c).edit().putString("khatma", j.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** هل توجد ختمة جارية (فيها جزء محجوز أو منجز) */
    static boolean active(Context c) { K k = load(c); return k.done() + k.taken() > 0; }

    /** نص للمشاركة على واتساب */
    static String shareText(Context c, K k) {
        StringBuilder b = new StringBuilder("📖 ختمة الجامع");
        String mn = MosqueTvActivity.mosqueName(c);
        if (!mn.isEmpty()) b.append(" — ").append(mn);
        b.append('\n');
        if (!k.dedication.isEmpty()) b.append("إهداء إلى ").append(k.dedication).append('\n');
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
        head.addView(Ui.row(this, "إهداء إلى", k.dedication.isEmpty() ? "اضغط للكتابة" : k.dedication,
                v -> Ui.input(this, "إهداء ثواب الختمة إلى (مثلاً: روح المرحوم …)", k.dedication, false, s -> { k.dedication = s; save(this, k); render(); })));
        head.addView(Ui.text(this, "أُنجز " + k.done() + " من ٣٠ · محجوز " + k.taken() + " · متاح " + (30 - k.done() - k.taken())
                + (k.count > 0 ? " · ختمات سابقة: " + k.count : ""), 14, true, Ui.GREEN));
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
        box.addView(Ui.button(this, "بدء ختمة جديدة", v -> Ui.confirm(this, "مسح الأسماء والبدء بختمة جديدة؟", () -> {
            K n = new K(); n.count = k.count + (k.done() == 30 ? 1 : 0); save(this, n); render();
        })));
        box.addView(Ui.text(this, "تظهر نسبة الإنجاز على شاشة الجامع. وعند اكتمال الأجزاء الثلاثين يُعرض دعاء ختم القرآن.", 12, false, Ui.MUTED));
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
                k.state[i] = DONE; save(this, k); render();
                if (k.done() == 30) completed(k);
            } else if (it.startsWith("قراءته")) {
                startActivity(new Intent(this, ReaderActivity.class).putExtra("surah", JUZ[i][0]).putExtra("ayah", JUZ[i][1]));
            } else if (it.startsWith("إلغاء")) {
                k.state[i] = FREE; k.names[i] = ""; save(this, k); render();
            } else if (it.startsWith("إرجاعه")) {
                k.state[i] = k.names[i].isEmpty() ? FREE : TAKEN; save(this, k); render();
            }
        }).setNegativeButton("إغلاق", null).show();
    }

    private void completed(K k) {
        new AlertDialog.Builder(this).setTitle("تمّت الختمة ✦")
                .setMessage("اكتملت الأجزاء الثلاثون" + (k.dedication.isEmpty() ? "" : "، وثوابها إلى " + k.dedication) + ". تقبّل الله.")
                .setPositiveButton("دعاء ختم القرآن", (d, w) -> startActivity(new Intent(this, ReaderActivity.class).putExtra("id", "AS42")))
                .setNeutralButton("مشاركة", (d, w) -> MosqueReport.sendWhatsApp(this, "✦ تمّت ختمة القرآن الكريم في الجامع"
                        + (k.dedication.isEmpty() ? "" : " إهداءً إلى " + k.dedication) + "\nجزى الله القرّاء خيراً وتقبّل منهم."))
                .setNegativeButton("إغلاق", null).show();
    }
}
