package iq.jafari.mathana;

import android.app.DatePickerDialog;
import android.graphics.Color;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.List;

import iq.jafari.mathana.core.Hijri;
import iq.jafari.mathana.core.Models.HEvent;
import iq.jafari.mathana.core.Planner;

/** محوّل التاريخ: من الميلادي إلى الهجري والعكس، حسب تقويم التطبيق (المضبوط على الرؤية) */
public class DateConvertActivity extends BaseScreen {
    private LocalDate g = LocalDate.now();
    private int hy, hm, hd;

    @Override String screenTitle() { return "محوّل التاريخ"; }

    @Override void render() {
        Planner pl = Store.planner(this);
        Hijri h = pl.hijri();
        if (hy == 0) { Hijri.HDate t = h.of(LocalDate.now()); hy = t.y; hm = t.m; hd = t.d; }

        // ---------------- من ميلادي إلى هجري
        LinearLayout a = Ui.card(this);
        a.addView(Ui.title(this, "من الميلادي إلى الهجري"));
        a.addView(Ui.row(this, "التاريخ الميلادي", Ui.gdate(g), v -> new DatePickerDialog(this, (dp, y, m, d) -> {
            g = LocalDate.of(y, m + 1, d); refresh();
        }, g.getYear(), g.getMonthValue() - 1, g.getDayOfMonth()).show()));
        Hijri.HDate hr = h.of(g);
        a.addView(result(Ui.weekday(g.getDayOfWeek()) + " " + hr, pl, g));
        box.addView(a);

        // ---------------- من هجري إلى ميلادي
        LinearLayout b = Ui.card(this);
        b.addView(Ui.title(this, "من الهجري إلى الميلادي"));
        b.addView(Ui.row(this, "السنة الهجرية", hy + " هـ", v -> Ui.input(this, "السنة الهجرية", String.valueOf(hy), true, s -> {
            try { hy = Math.max(1, Math.min(1600, Integer.parseInt(s.trim()))); } catch (Exception ignored) { }
            refresh();
        })));
        b.addView(Ui.row(this, "الشهر", Hijri.MONTHS[hm - 1], v -> Ui.choose(this, "الشهر الهجري", Hijri.MONTHS, hm - 1, w -> { hm = w + 1; refresh(); })));
        b.addView(Ui.row(this, "اليوم", String.valueOf(hd), v -> Ui.input(this, "اليوم (1–30)", String.valueOf(hd), true, s -> {
            try { hd = Math.max(1, Math.min(30, Integer.parseInt(s.trim()))); } catch (Exception ignored) { }
            refresh();
        })));
        try {
            int len = h.length(hy, hm);
            if (hd > len) {
                b.addView(Ui.text(this, Hijri.MONTHS[hm - 1] + " " + hy + " هـ " + len + " يوماً فقط حسب التقويم.", 14, true, Ui.RED));
            } else {
                LocalDate r = h.firstDay(hy, hm).plusDays(hd - 1);
                b.addView(result(Ui.weekday(r.getDayOfWeek()) + " " + Ui.gdate(r), pl, r));
            }
        } catch (Exception e) {
            b.addView(Ui.text(this, "تاريخ خارج نطاق التقويم.", 14, true, Ui.RED));
        }
        box.addView(b);

        LinearLayout n = noteCard();
        n.addView(Ui.text(this, "التحويل حسب تقويم التطبيق: الأشهر التي ثبتت رؤيتها مأخوذة من الإعلان، والبقية محسوبة فلكياً، "
                + "فقد يختلف يوم واحد في الأشهر البعيدة. يمكن تصحيح بداية أي شهر من تبويب «التقويم».", 13, false, Color.parseColor("#5C4410")));
        box.addView(n);
    }

    private LinearLayout result(String main, Planner pl, LocalDate d) {
        LinearLayout r = Ui.vbox(this);
        r.setPadding(0, Ui.dp(this, 8), 0, 0);
        TextView t = Ui.text(this, "= " + main, 19, true, Ui.GREEN);
        r.addView(t);
        long diff = d.toEpochDay() - LocalDate.now().toEpochDay();
        r.addView(Ui.text(this, diff == 0 ? "اليوم" : diff > 0 ? "بعد " + diff + " يوماً" : "قبل " + (-diff) + " يوماً", 13, false, Ui.MUTED));
        List<HEvent> evs = pl.eventsOn(d);
        for (HEvent e : evs) r.addView(Ui.text(this, "◆ " + e.title, 14, false, Ui.INK));
        r.setOnLongClickListener(v -> { QuranTools.copy(this, main); return true; });
        return r;
    }
}
