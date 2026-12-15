package iq.jafari.mathana;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;

/** فرائضي وقضائي: سجل الصلوات اليومية، وعدّاد ما فات من صلاة وصيام. البيانات في الهاتف فقط */
public class FaraidActivity extends BaseScreen {
    static final String[] P = {"الصبح", "الظهر", "العصر", "المغرب", "العشاء"};

    @Override String screenTitle() { return "فرائضي والقضاء"; }

    private SharedPreferences sp() { return getSharedPreferences("faraid", MODE_PRIVATE); }

    private int dayMask(LocalDate d) { return sp().getInt("d" + d, 0); }

    @Override void render() {
        LocalDate today = LocalDate.now();
        // ---------------- اليوم
        LinearLayout c1 = Ui.card(this);
        c1.addView(Ui.title(this, "صلوات اليوم — " + Ui.weekday(today.getDayOfWeek())));
        int m = dayMask(today);
        LinearLayout row = Ui.hbox(this);
        for (int i = 0; i < 5; i++) {
            final int k = i;
            boolean on = (m & (1 << i)) != 0;
            TextView t = Ui.text(this, (on ? "✓\n" : "○\n") + P[i], 14, true, on ? Color.WHITE : Ui.INK);
            t.setGravity(Gravity.CENTER);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(Ui.dp(this, 12));
            g.setColor(on ? Color.parseColor("#0F5132") : Ui.CARD);
            g.setStroke(Ui.dp(this, 1), on ? Color.parseColor("#0F5132") : Ui.LINE);
            t.setBackground(g);
            t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            t.setOnClickListener(v -> { sp().edit().putInt("d" + today, dayMask(today) ^ (1 << k)).apply(); refresh(); });
            LinearLayout.LayoutParams lp = Ui.weight(1);
            lp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
            row.addView(t, lp);
        }
        c1.addView(row);
        // ---------------- الأسبوع
        int done = 0;
        StringBuilder wk = new StringBuilder();
        for (int i = 6; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            int dm = dayMask(d), cnt = Integer.bitCount(dm);
            done += cnt;
            wk.append(Ui.weekday(d.getDayOfWeek())).append(": ").append(cnt == 5 ? "✓ كاملة" : cnt + " من ٥").append(i > 0 ? "\n" : "");
        }
        c1.addView(Ui.divider(this));
        c1.addView(Ui.text(this, "آخر سبعة أيام: " + done + " من ٣٥", 15, true, Ui.GREEN));
        c1.addView(Ui.text(this, wk.toString(), 13, false, Ui.MUTED));
        box.addView(c1);

        // ---------------- القضاء
        LinearLayout c2 = Ui.card(this);
        c2.addView(Ui.title(this, "عدّاد القضاء"));
        int totalLeft = 0, totalAll = 0;
        for (int i = 0; i < 5; i++) {
            final int k = i;
            int tot = sp().getInt("qt" + i, 0), dn = sp().getInt("qd" + i, 0);
            totalLeft += Math.max(0, tot - dn); totalAll += tot;
            LinearLayout r = Ui.hbox(this);
            r.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            TextView l = Ui.text(this, P[i] + "\n" + (tot == 0 ? "اضغط لتحديد العدد" : "باقي " + Math.max(0, tot - dn) + " من " + tot), 14, true, Ui.INK);
            l.setOnClickListener(v -> Ui.input(this, "عدد صلوات " + P[k] + " الفائتة (الكلّي)", String.valueOf(sp().getInt("qt" + k, 0)), true, s -> {
                try { sp().edit().putInt("qt" + k, Math.max(0, Integer.parseInt(s.trim()))).apply(); } catch (Exception ignored) { }
                refresh();
            }));
            r.addView(l, Ui.weight(1));
            r.addView(Ui.button(this, "−", v -> { sp().edit().putInt("qd" + k, Math.max(0, sp().getInt("qd" + k, 0) - 1)).apply(); refresh(); }));
            r.addView(Ui.primary(this, "＋ قضيت", v -> {
                int t = sp().getInt("qt" + k, 0), d = sp().getInt("qd" + k, 0);
                if (t == 0 || d < t) { sp().edit().putInt("qd" + k, d + 1).apply(); if (t == 0) sp().edit().putInt("qt" + k, d + 1).apply(); }
                refresh();
            }));
            c2.addView(r);
        }
        c2.addView(Ui.divider(this));
        int ft = sp().getInt("ft", 0), fd = sp().getInt("fd", 0);
        LinearLayout fr = Ui.hbox(this);
        TextView fl = Ui.text(this, "الصيام\n" + (ft == 0 ? "اضغط لتحديد العدد" : "باقي " + Math.max(0, ft - fd) + " من " + ft + " يوماً"), 14, true, Ui.INK);
        fl.setOnClickListener(v -> Ui.input(this, "عدد أيام الصيام الفائتة (الكلّي)", String.valueOf(ft), true, s -> {
            try { sp().edit().putInt("ft", Math.max(0, Integer.parseInt(s.trim()))).apply(); } catch (Exception ignored) { }
            refresh();
        }));
        fr.addView(fl, Ui.weight(1));
        fr.addView(Ui.button(this, "−", v -> { sp().edit().putInt("fd", Math.max(0, fd - 1)).apply(); refresh(); }));
        fr.addView(Ui.primary(this, "＋ صمت", v -> { if (ft == 0 || fd < ft) sp().edit().putInt("fd", fd + 1).apply(); refresh(); }));
        c2.addView(fr);
        if (totalAll > 0) {
            int pct = Math.round(100f * (totalAll - totalLeft) / totalAll);
            c2.addView(Ui.text(this, "أُنجز " + pct + "٪ من قضاء الصلاة · باقي " + totalLeft + " صلاة"
                    + (totalLeft > 0 ? " — بمعدل يومين كل يوم تنتهي خلال نحو " + (int) Math.ceil(totalLeft / 10.0) + " يوماً" : ""), 13, true, Ui.GREEN));
        }
        box.addView(c2);

        LinearLayout n = noteCard();
        n.addView(Ui.text(this, "🔒 هذه الأرقام خاصة بك: تبقى في هاتفك فقط ولا تُرسل لأي جهة. اضغط على اسم الصلاة لتعديل العدد الكلّي.", 13, false, Color.parseColor("#5C4410")));
        box.addView(n);
        View pad = new View(this);
        box.addView(pad, new LinearLayout.LayoutParams(1, Ui.dp(this, 20)));
    }
}
