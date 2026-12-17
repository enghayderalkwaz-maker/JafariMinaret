package iq.jafari.mathana;

import android.app.DatePickerDialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.List;

import iq.jafari.mathana.core.Hijri;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Models.HEvent;
import iq.jafari.mathana.core.Planner;

/**
 * محوّل التاريخ: اتجاه واحد في كل مرة (ميلادي ← هجري أو هجري ← ميلادي)،
 * بخطوتين واضحتين: «١. أدخل التاريخ» ثم «٢. النتيجة»، حسب تقويم التطبيق المضبوط على الرؤية.
 */
public class DateConvertActivity extends BaseScreen {
    private boolean toHijri = true;
    private LocalDate g = LocalDate.now();
    private int hy, hm, hd;
    private String clampNote;

    @Override String screenTitle() { return "محوّل التاريخ"; }

    @Override void render() {
        Planner pl = Store.planner(this);
        Hijri h = pl.hijri();
        if (hy == 0) setHijriFrom(h, LocalDate.now());

        // ---------------- شرح مختصر
        LinearLayout help = noteCard();
        help.addView(Ui.text(this, "كيف أستعمله؟", 15, true, Color.parseColor("#5C4410")));
        help.addView(Ui.text(this, "١. اختر اتجاه التحويل من الزرّين أدناه.\n"
                + "٢. أدخل التاريخ الذي تعرفه.\n"
                + "٣. يظهر التاريخ المقابل مباشرة مع اسم اليوم والمناسبات.", 13, false, Color.parseColor("#5C4410")));
        box.addView(help);

        // ---------------- اتجاه التحويل
        LinearLayout mode = Ui.hbox(this);
        mode.addView(toHijri ? Ui.primary(this, "ميلادي ← هجري", v -> { })
                : Ui.button(this, "ميلادي ← هجري", v -> { g = h.firstDay(hy, hm).plusDays(Math.min(hd, h.length(hy, hm)) - 1); toHijri = true; refresh(); }), Ui.weight(1));
        mode.addView(!toHijri ? Ui.primary(this, "هجري ← ميلادي", v -> { })
                : Ui.button(this, "هجري ← ميلادي", v -> { setHijriFrom(h, g); toHijri = false; refresh(); }), Ui.weight(1));
        box.addView(mode);

        LocalDate gd;
        Hijri.HDate hr;
        LinearLayout in = Ui.card(this);
        if (toHijri) {
            in.addView(step("١", "اختر التاريخ الميلادي"));
            in.addView(bigValue(Ui.gdate(g) + " م", v -> pickGregorian()));
            LinearLayout nav = Ui.hbox(this);
            nav.addView(Ui.button(this, "◀ يوم سابق", v -> { g = g.minusDays(1); refresh(); }), Ui.weight(1));
            nav.addView(Ui.button(this, "📅 من التقويم", v -> pickGregorian()), Ui.weight(1.1f));
            nav.addView(Ui.button(this, "يوم تالٍ ▶", v -> { g = g.plusDays(1); refresh(); }), Ui.weight(1));
            in.addView(nav);
            if (!g.equals(LocalDate.now())) in.addView(Ui.button(this, "↺ الرجوع إلى اليوم", v -> { g = LocalDate.now(); refresh(); }));
            gd = g;
            hr = h.of(g);
        } else {
            in.addView(step("١", "أدخل التاريخ الهجري"));
            int len;
            try { len = h.length(hy, hm); } catch (Exception e) { len = 30; }
            // تصحيح اليوم إن تجاوز طول الشهر
            clampNote = null;
            if (hd < 1) hd = 1;
            if (hd > len) {
                clampNote = Hijri.MONTHS[hm - 1] + " " + hy + " هـ " + len + " يوماً فقط حسب التقويم، فعُدّل اليوم إلى " + len + ".";
                hd = len;
            }
            in.addView(stepper("اليوم", String.valueOf(hd),
                    () -> { if (hd > 1) hd--; else { prevMonth(); hd = safeLen(h); } refresh(); },
                    () -> { if (hd < safeLen(h)) hd++; else { nextMonth(); hd = 1; } refresh(); },
                    () -> Ui.input(this, "اليوم (1–" + safeLen(h) + ")", String.valueOf(hd), true, s -> {
                        try { hd = Integer.parseInt(s.trim()); } catch (Exception ignored) { }
                        refresh();
                    })));
            in.addView(stepper("الشهر", Hijri.MONTHS[hm - 1],
                    () -> { prevMonth(); refresh(); },
                    () -> { nextMonth(); refresh(); },
                    () -> Ui.choose(this, "الشهر الهجري", Hijri.MONTHS, hm - 1, w -> { hm = w + 1; refresh(); })));
            in.addView(stepper("السنة", hy + " هـ",
                    () -> { if (hy > 1) hy--; refresh(); },
                    () -> { if (hy < 1600) hy++; refresh(); },
                    () -> Ui.input(this, "السنة الهجرية (مثل 1448)", String.valueOf(hy), true, s -> {
                        try { hy = Math.max(1, Math.min(1600, Integer.parseInt(s.trim()))); } catch (Exception ignored) { }
                        refresh();
                    })));
            in.addView(Ui.text(this, "اضغط على الرقم أو اسم الشهر لكتابته أو اختياره مباشرة.", 12, false, Ui.MUTED));
            if (clampNote != null) in.addView(Ui.text(this, clampNote, 13, true, Ui.RED));
            LocalDate today = LocalDate.now();
            Hijri.HDate th = h.of(today);
            if (!(th.y == hy && th.m == hm && th.d == hd))
                in.addView(Ui.button(this, "↺ الرجوع إلى اليوم", v -> { setHijriFrom(h, LocalDate.now()); refresh(); }));
            try {
                gd = h.firstDay(hy, hm).plusDays(hd - 1);
            } catch (Exception e) {
                box.addView(in);
                box.addView(Ui.text(this, "التاريخ خارج نطاق التقويم.", 14, true, Ui.RED));
                return;
            }
            hr = new Hijri.HDate(hy, hm, hd);
        }
        box.addView(in);

        // ---------------- النتيجة
        String gText = Ui.gdate(gd) + " م";
        String hText = Ui.weekday(gd.getDayOfWeek()) + " " + hr;
        LinearLayout out = Ui.card(this);
        out.addView(step("٢", toHijri ? "يقابله بالتاريخ الهجري" : "يقابله بالتاريخ الميلادي"));
        TextView big = Ui.text(this, toHijri ? hText : gText, 22, true, Ui.GREEN);
        big.setGravity(Gravity.CENTER);
        big.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        out.addView(big);
        TextView from = Ui.text(this, "المُدخَل: " + (toHijri ? gText : hText), 13, false, Ui.MUTED);
        from.setGravity(Gravity.CENTER);
        out.addView(from);

        long diff = gd.toEpochDay() - LocalDate.now().toEpochDay();
        TextView rel = Ui.text(this, diff == 0 ? "● هذا هو تاريخ اليوم" : diff > 0 ? "● بعد " + diff + " يوماً من اليوم" : "● قبل " + (-diff) + " يوماً من اليوم", 14, true, Ui.INK);
        rel.setPadding(0, Ui.dp(this, 10), 0, 0);
        out.addView(rel);

        // معلومات الشهر الهجري ومصدره
        try {
            Config c = Store.get(this);
            String mk = Hijri.key(hr.y, hr.m);
            String src = c.manualMonths.contains(mk) ? "مثبَّت يدوياً حسب الرؤية"
                    : c.syncedMonths.containsKey(mk) ? "حسب إعلان الرؤية (مزامنة)" : "حساب فلكي تقديري";
            LocalDate f = h.firstDay(hr.y, hr.m);
            out.addView(Ui.text(this, "● شهر " + Hijri.MONTHS[hr.m - 1] + " " + hr.y + ": " + h.length(hr.y, hr.m)
                    + " يوماً، أوله " + Ui.gdate(f) + "\n● مصدر بداية الشهر: " + src, 13, false, Ui.MUTED));
        } catch (Exception ignored) { }

        List<HEvent> evs = pl.eventsOn(gd);
        if (!evs.isEmpty()) {
            out.addView(Ui.text(this, "المناسبات في هذا اليوم:", 14, true, Ui.GOLD));
            for (HEvent e : evs) out.addView(Ui.text(this, "◆ " + e.title, 14, false, Ui.INK));
        }

        String share = gText + "\nيوافق: " + hr;
        LinearLayout act = Ui.hbox(this);
        act.addView(Ui.button(this, "⧉ نسخ", v -> QuranTools.copy(this, share)), Ui.weight(1));
        act.addView(Ui.button(this, "↗ مشاركة", v -> QuranTools.shareText(this, share)), Ui.weight(1));
        final LocalDate fgd = gd;
        act.addView(Ui.button(this, "⇄ اعكس", v -> {
            if (toHijri) { setHijriFrom(h, fgd); toHijri = false; } else { g = fgd; toHijri = true; }
            refresh();
        }), Ui.weight(1));
        out.addView(act);
        box.addView(out);

        LinearLayout n = noteCard();
        n.addView(Ui.text(this, "ملاحظة: يبدأ الشهر الهجري بثبوت الرؤية، لذلك تُؤخذ الأشهر المعلنة من إعلان الرؤية، والأشهر البعيدة "
                + "محسوبة فلكياً وقد تختلف يوماً واحداً. يمكنك تصحيح بداية أي شهر من تبويب «التقويم» فيتحدّث المحوّل تلقائياً.", 12, false, Color.parseColor("#5C4410")));
        box.addView(n);
    }

    private int safeLen(Hijri h) {
        try { return h.length(hy, hm); } catch (Exception e) { return 30; }
    }

    private void prevMonth() { hm--; if (hm < 1) { hm = 12; hy--; } }
    private void nextMonth() { hm++; if (hm > 12) { hm = 1; hy++; } }

    private void setHijriFrom(Hijri h, LocalDate d) {
        Hijri.HDate t = h.of(d);
        hy = t.y; hm = t.m; hd = t.d;
    }

    private void pickGregorian() {
        new DatePickerDialog(this, (dp, y, m, d) -> { g = LocalDate.of(y, m + 1, d); refresh(); },
                g.getYear(), g.getMonthValue() - 1, g.getDayOfMonth()).show();
    }

    /** عنوان خطوة مرقّمة بدائرة */
    private View step(String num, String label) {
        LinearLayout r = Ui.hbox(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView n = Ui.text(this, num, 14, true, Color.WHITE);
        n.setTextColor(Color.WHITE);
        n.setGravity(Gravity.CENTER);
        GradientDrawable g1 = new GradientDrawable();
        g1.setShape(GradientDrawable.OVAL);
        g1.setColor(Ui.GREEN);
        n.setBackground(g1);
        int s = Ui.dp(this, 26);
        r.addView(n, new LinearLayout.LayoutParams(s, s));
        TextView t = Ui.text(this, label, 16, true, Ui.INK);
        t.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        r.addView(t);
        r.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 6));
        return r;
    }

    /** قيمة كبيرة قابلة للضغط */
    private View bigValue(String s, View.OnClickListener l) {
        TextView t = Ui.text(this, s, 18, true, Ui.INK);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.softBg(this, 12));
        int p = Ui.dp(this, 12);
        t.setPadding(p, p, p, p);
        t.setClickable(true);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, Ui.dp(this, 6));
        t.setLayoutParams(lp);
        return t;
    }

    /** صف: التسمية — [−] القيمة [+] */
    private View stepper(String label, String value, Runnable minus, Runnable plus, Runnable tap) {
        LinearLayout r = Ui.hbox(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        TextView lb = Ui.text(this, label, 15, true, Ui.INK);
        r.addView(lb, Ui.weight(0.8f));
        int s = Ui.dp(this, 42);
        TextView m = Ui.round(this, "−");
        m.setOnClickListener(v -> minus.run());
        r.addView(m, new LinearLayout.LayoutParams(s, s));
        TextView val = Ui.text(this, value, 17, true, Ui.GREEN);
        val.setGravity(Gravity.CENTER);
        val.setBackground(Ui.softBg(this, 10));
        val.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8));
        val.setClickable(true);
        val.setOnClickListener(v -> tap.run());
        LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f);
        vl.setMargins(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        r.addView(val, vl);
        TextView p = Ui.round(this, "+");
        p.setOnClickListener(v -> plus.run());
        r.addView(p, new LinearLayout.LayoutParams(s, s));
        return r;
    }
}
