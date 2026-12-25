package iq.jafari.mathana;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;

/** أذكاري: أذكار يكتبها المستخدم بعدد محدد لكل منها، ويُصفَّر العدّ كل يوم */
public class AdhkarActivity extends BaseScreen {
    private JSONArray list;

    @Override String screenTitle() { return "أورادي اليومية"; }

    /** هل الذكر صلاة على محمد وآل محمد؟ (تُحسب في عدّاد الصلوات وسباق الخير) */
    static boolean isSalawat(String t) {
        String s = t.replaceAll("[\\u064B-\\u065F\\u0670]", "");
        return s.contains("صل") && s.contains("محمد");
    }

    @Override protected void onPostCreate(android.os.Bundle b) {
        super.onPostCreate(b);
        int k = getIntent().getIntExtra("open", -1);
        if (k >= 0 && b == null) box.post(() -> counter(k));
    }

    private SharedPreferences sp() { return getSharedPreferences("adhkar", MODE_PRIVATE); }

    private void load() {
        try {
            list = new JSONArray(sp().getString("list", ""));
        } catch (Exception e) {
            list = new JSONArray();
            add("سبحان الله وبحمده", 100);
            add("اللهم صلِّ على محمد وآل محمد", 100);
            add("أستغفر الله ربي وأتوب إليه", 70);
            add("لا إله إلا الله", 100);
            save();
        }
        String today = LocalDate.now().toString();
        if (!today.equals(sp().getString("day", ""))) {
            for (int i = 0; i < list.length(); i++) { try { list.getJSONObject(i).put("n", 0); } catch (Exception ignored) { } }
            sp().edit().putString("day", today).apply();
            save();
        }
    }

    private void add(String t, int target) {
        try { JSONObject o = new JSONObject(); o.put("t", t); o.put("g", target); o.put("n", 0); list.put(o); } catch (Exception ignored) { }
    }

    private void save() { sp().edit().putString("list", list.toString()).apply(); }

    @Override void render() {
        load();
        box.addView(Ui.primary(this, "＋ إضافة ذكر", v -> Ui.input(this, "نص الذكر", "", false, t -> {
            if (t.isEmpty()) return;
            Ui.input(this, "العدد المطلوب يومياً", "100", true, g -> {
                int target = 100;
                try { target = Math.max(1, Integer.parseInt(g.trim())); } catch (Exception ignored) { }
                add(t, target); save(); refresh();
            });
        })));
        for (int i = 0; i < list.length(); i++) {
            final int k = i;
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            int n = o.optInt("n"), g = o.optInt("g", 100);
            LinearLayout card = Ui.card(this);
            card.addView(Ui.text(this, o.optString("t"), 17, true, n >= g ? Ui.GREEN : Ui.INK));
            card.addView(Ui.text(this, (n >= g ? "✓ أتممتَه اليوم · " : "") + n + " من " + g, 14, false, Ui.MUTED));
            LinearLayout r = Ui.hbox(this);
            r.addView(Ui.primary(this, "ابدأ العدّ", v -> counter(k)), Ui.weight(1));
            r.addView(Ui.button(this, "حذف", v -> Ui.confirm(this, "حذف هذا الذكر؟", () -> { list.remove(k); save(); refresh(); })), Ui.weight(0.5f));
            card.addView(r);
            box.addView(card);
        }
        box.addView(Feedback.row(this, "adhkar", this::refresh));
        box.addView(Ui.text(this, "يُصفَّر العدّ تلقائياً كل يوم جديد. وأوراد الصلاة على محمد وآل محمد تُحسب أيضاً في عدّاد الصلوات.", 12, false, Ui.MUTED));
    }

    private void counter(int k) {
        JSONObject o = list.optJSONObject(k);
        if (o == null) return;
        LinearLayout v = Ui.vbox(this);
        v.setGravity(Gravity.CENTER);
        TextView t = Ui.text(this, o.optString("t"), 19, true, Ui.GREEN);
        t.setGravity(Gravity.CENTER);
        v.addView(t);
        TextView big = bigCounter("", null);
        big.setTextSize(48 * Ui.scale);
        Runnable show = () -> big.setText(ar(o.optInt("n")) + "\nمن " + ar(o.optInt("g", 100)));
        boolean sal = isSalawat(o.optString("t"));
        big.setOnClickListener(x -> {
            if (sal) Race.addOne(this);   // تُحسب في عدّاد الصلوات (ضمن حدّه اليومي)
            try { o.put("n", o.optInt("n") + 1); } catch (Exception ignored) { }
            Feedback.tap(this, "adhkar", o.optInt("n") % 33 == 0 || o.optInt("n") == o.optInt("g", 100));
            save();
            show.run();
        });
        show.run();
        v.addView(big);
        new AlertDialog.Builder(this).setView(v).setPositiveButton("تم", (d, w) -> refresh())
                .setOnDismissListener(d -> refresh()).show();
    }
}
