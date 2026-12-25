package iq.jafari.mathana;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import iq.jafari.mathana.core.Hijri;
import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Models.HEvent;
import iq.jafari.mathana.core.Models.Program;
import iq.jafari.mathana.core.Planner;
import iq.jafari.mathana.core.PrayerCalc;

/** محرّر البرنامج: التوقيت، التكرار، الأشهر، الملفات، وسلوك التعارض مع الأذان */
public class ProgramActivity extends Activity {
    private Program work;
    private boolean isNew;
    private LinearLayout box;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        Config c = Store.get(this);
        String id = getIntent().getStringExtra("id");
        Program orig = id == null ? null : c.program(id);
        isNew = orig == null;
        try {
            work = isNew ? new Program() : Store.programFromJson(Store.programToJson(orig));
        } catch (Exception e) {
            work = new Program();
            isNew = true;
        }
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.header(this, isNew ? "برنامج جديد" : "تعديل البرنامج", true);
        root.addView(top);
        ScrollView sv = new ScrollView(this);
        box = Ui.vbox(this);
        int p = Ui.dp(this, 12);
        box.setPadding(p, p, p, p);
        sv.addView(box);
        root.addView(sv, new LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        Ui.fitSystemBars(root, top, box);
        render();
    }

    private void render() {
        Config c = Store.get(this);
        box.removeAllViews();
        Program p = work;

        LinearLayout a = Ui.card(this);
        a.addView(Ui.row(this, "اسم البرنامج", p.title, v -> Ui.input(this, "اسم البرنامج", p.title, false, s -> { if (!s.isEmpty()) { p.title = s; render(); } })));
        a.addView(Ui.toggle(this, "مفعّل", p.enabled, on -> p.enabled = on));
        box.addView(a);

        // ------------------------------------------------ الملفات
        LinearLayout f = Ui.card(this);
        f.addView(Ui.title(this, "الملفات الصوتية (تُشغّل بالترتيب)"));
        for (int i = 0; i < p.audio.size(); i++) {
            final int k = i;
            AudioItem it = c.audio(p.audio.get(i));
            LinearLayout r = Ui.hbox(this);
            r.addView(Ui.text(this, (i + 1) + ". " + (it == null ? "(ملف محذوف)" : it.title + " · " + Ui.dur(it.durationMs)), 14, false, Color.BLACK), Ui.weight(1));
            r.addView(Ui.button(this, "▲", v -> { if (k > 0) { p.audio.add(k - 1, p.audio.remove(k)); render(); } }));
            r.addView(Ui.button(this, "✕", v -> { p.audio.remove(k); render(); }));
            f.addView(r);
        }
        Planner pl = Store.planner(this);
        long total = pl.durationMs(p.audio);
        f.addView(Ui.text(this, "المدة الكلية: " + Ui.dur(total), 13, true, Ui.MUTED));
        f.addView(Ui.button(this, "＋ إضافة ملف من المكتبة", v -> Ui.pickAudio(this, c, "اختر ملفاً", guessCategory(p), it -> { p.audio.add(it.id); render(); })));
        f.addView(Ui.row(this, "الحد الأقصى للمدة", p.maxMin == 0 ? "كامل الملفات" : Ui.minutes(p.maxMin), v ->
                Ui.input(this, "الحد الأقصى بالدقائق (0 = كامل الملفات)", String.valueOf(p.maxMin), true, s -> {
                    try { p.maxMin = Math.max(0, Integer.parseInt(s)); render(); } catch (Exception ignored) { }
                })));
        box.addView(f);

        // ------------------------------------------------ التوقيت
        LinearLayout t = Ui.card(this);
        t.addView(Ui.title(this, "التوقيت"));
        t.addView(Ui.row(this, "نوع التوقيت", Program.ANCHORS[p.anchor], v -> Ui.choose(this, "نوع التوقيت", Program.ANCHORS, p.anchor, w -> { p.anchor = w; render(); })));
        String[] prayers = PrayerCalc.NAMES;
        if (p.anchor == Program.FIXED) {
            t.addView(Ui.row(this, "الساعة", Ui.hm(p.fixedMin, c.use24h), v ->
                    new TimePickerDialog(this, (tp, hh, mm) -> { p.fixedMin = hh * 60 + mm; render(); },
                            p.fixedMin / 60, p.fixedMin % 60, c.use24h).show()));
        } else if (p.anchor == Program.RELATIVE) {
            t.addView(Ui.row(this, "الوقت المرجعي", prayers[p.prayer], v -> Ui.choose(this, "الوقت المرجعي", prayers, p.prayer, w -> { p.prayer = w; render(); })));
            t.addView(Ui.row(this, "قبل / بعد", p.offsetMin < 0 ? "قبل" : "بعد", v ->
                    Ui.choose(this, "قبل أم بعد", new String[]{"قبل", "بعد"}, p.offsetMin < 0 ? 0 : 1, w -> {
                        int m = Math.abs(p.offsetMin); p.offsetMin = w == 0 ? -m : m; render();
                    })));
            t.addView(Ui.row(this, "بمقدار", Ui.minutes(Math.abs(p.offsetMin)), v ->
                    Ui.input(this, "عدد الدقائق", String.valueOf(Math.abs(p.offsetMin)), true, s -> {
                        try { int m = Math.abs(Integer.parseInt(s)); p.offsetMin = p.offsetMin < 0 ? -m : m; render(); } catch (Exception ignored) { }
                    })));
        } else {
            int[] ad = PrayerCalc.ADHAN_PRAYERS;
            String[] names = new String[ad.length];
            int sel = 0;
            for (int i = 0; i < ad.length; i++) { names[i] = "أذان " + prayers[ad[i]]; if (ad[i] == p.prayer) sel = i; }
            final int fsel = sel;
            t.addView(Ui.row(this, "ينتهي قبل", "أذان " + prayers[p.prayer], v -> Ui.choose(this, "ينتهي قبل", names, fsel, w -> { p.prayer = ad[w]; render(); })));
            t.addView(Ui.row(this, "بهامش", Ui.minutes(p.endMargin), v ->
                    Ui.input(this, "ينتهي قبل الأذان بكم دقيقة؟", String.valueOf(p.endMargin), true, s -> {
                        try { p.endMargin = Math.max(0, Integer.parseInt(s)); render(); } catch (Exception ignored) { }
                    })));
            t.addView(Ui.text(this, "يُحسب وقت البدء يومياً من مدة الملفات بحيث ينتهي البرنامج قبل الأذان تماماً، مهما تغيّر وقت الأذان.", 12, false, Ui.MUTED));
        }
        t.addView(Ui.row(this, "عند التعارض مع الأذان", Program.CONFLICTS[p.conflict], v ->
                Ui.choose(this, "إذا تداخل البرنامج مع وقت أذان", Program.CONFLICTS, p.conflict, w -> { p.conflict = w; render(); })));
        box.addView(t);

        // ------------------------------------------------ التكرار
        LinearLayout r = Ui.card(this);
        r.addView(Ui.title(this, "التكرار"));
        r.addView(Ui.row(this, "النوع", Program.REPEATS[p.repeat], v -> Ui.choose(this, "التكرار", Program.REPEATS, p.repeat, w -> { p.repeat = w; render(); })));
        switch (p.repeat) {
            case Program.WEEKLY: {
                boolean[] st = new boolean[7];
                for (int i = 0; i < 7; i++) st[i] = (p.weekdays & (1 << i)) != 0;
                r.addView(Ui.row(this, "الأيام", weekdaysText(p.weekdays), v -> Ui.chooseMulti(this, "أيام الأسبوع", Ui.WEEKDAYS, st, res -> {
                    int m = 0; for (int i = 0; i < 7; i++) if (res[i]) m |= 1 << i; p.weekdays = m; render();
                })));
                break;
            }
            case Program.HMONTHLY:
                r.addView(Ui.row(this, "أيام الشهر", p.hijriDays.isEmpty() ? "اختر…" : join(p.hijriDays), v ->
                        Ui.input(this, "أيام الشهر الهجري مفصولة بفاصلة (مثال: 1,13,15 — و30 = آخر الشهر)", join(p.hijriDays), false, s -> {
                            p.hijriDays.clear();
                            for (String x : s.replace('،', ',').split(",")) {
                                try { int d = Integer.parseInt(x.trim()); if (d >= 1 && d <= 30 && !p.hijriDays.contains(d)) p.hijriDays.add(d); } catch (Exception ignored) { }
                            }
                            render();
                        })));
                break;
            case Program.HYEARLY:
                r.addView(Ui.row(this, "الشهر", Hijri.MONTHS[p.hMonth - 1], v -> Ui.choose(this, "الشهر", Hijri.MONTHS, p.hMonth - 1, w -> { p.hMonth = w + 1; render(); })));
                r.addView(Ui.row(this, "اليوم", p.hDay == 30 ? "آخر الشهر" : String.valueOf(p.hDay), v ->
                        Ui.input(this, "اليوم (1-30)", String.valueOf(p.hDay), true, s -> {
                            try { int d = Integer.parseInt(s); if (d >= 1 && d <= 30) { p.hDay = d; render(); } } catch (Exception ignored) { }
                        })));
                break;
            case Program.EVENTS:
                r.addView(Ui.row(this, "نوع المناسبة", HEvent.TYPES[p.eventType], v -> Ui.choose(this, "المناسبات", HEvent.TYPES, p.eventType, w -> { p.eventType = w; render(); })));
                break;
            default:
        }
        boolean[] ms = new boolean[12];
        for (int i = 0; i < 12; i++) ms[i] = (p.monthsMask & (1 << i)) != 0;
        r.addView(Ui.row(this, "يعمل في الأشهر", monthsText(p.monthsMask), v -> Ui.chooseMulti(this, "اختر الأشهر (بدون اختيار = كل الأشهر)", Hijri.MONTHS, ms, res -> {
            int m = 0; for (int i = 0; i < 12; i++) if (res[i]) m |= 1 << i; p.monthsMask = m; render();
        })));
        r.addView(Ui.toggle(this, "برنامج ليلي (يُعتمد تاريخ اليوم الهجري التالي، مثل ليالي رمضان وليلة القدر)", p.nightOf, on -> { p.nightOf = on; render(); }));
        box.addView(r);

        // ------------------------------------------------ المعاينة
        LinearLayout pv = Ui.card(this);
        pv.addView(Ui.title(this, "المواعيد المحسوبة (القادمة)"));
        int shown = 0;
        LocalDate d = LocalDate.now();
        for (int i = 0; i < 400 && shown < 8; i++, d = d.plusDays(1)) {
            Planner.Slot s = pl.programSlot(p, d);
            if (s == null) continue;
            shown++;
            String line = Ui.gdate(d) + " (" + pl.hijri().of(d).toString() + ")\n   " + Ui.time(s.start, c.use24h) + " ← " + Ui.time(s.end(), c.use24h)
                    + (s.note.isEmpty() ? "" : "  · " + s.note);
            pv.addView(Ui.text(this, line, 13, false, s.skipped ? Ui.RED : Color.BLACK));
        }
        if (shown == 0) pv.addView(Ui.text(this, "لا توجد مواعيد خلال السنة القادمة بهذه الإعدادات.", 13, false, Ui.RED));
        if (p.audio.isEmpty()) pv.addView(Ui.text(this, "أضف ملفاً صوتياً واحداً على الأقل ليعمل البرنامج.", 13, true, Ui.RED));
        box.addView(pv);

        // ------------------------------------------------ أزرار
        LinearLayout btns = Ui.hbox(this);
        btns.addView(Ui.primary(this, "حفظ", v -> saveAndClose()), Ui.weight(2));
        if (!p.audio.isEmpty())
            btns.addView(Ui.button(this, "▶ تجربة", v -> PlayerService.test(this, p.title, p.audio.toArray(new String[0]))), Ui.weight(1));
        if (!isNew)
            btns.addView(Ui.button(this, "حذف", v -> Ui.confirm(this, "حذف البرنامج «" + p.title + "»؟", () -> {
                Config cc = Store.get(this);
                Program o = cc.program(p.id);
                if (o != null) cc.programs.remove(o);
                Store.save(this);
                finish();
            })), Ui.weight(1));
        box.addView(btns);
        TextView sp = new TextView(this);
        sp.setGravity(Gravity.CENTER);
        box.addView(sp);
    }

    private void saveAndClose() {
        Config c = Store.get(this);
        if (work.audio.isEmpty()) work.enabled = false;
        Program o = c.program(work.id);
        if (o != null) c.programs.set(c.programs.indexOf(o), work);
        else c.programs.add(work);
        Store.save(this);
        finish();
    }

    private static int guessCategory(Program p) {
        String t = p.title;
        if (t.contains("قرآن") || t.contains("تلاوة")) return 1;
        if (t.contains("دعاء")) return 2;
        if (t.contains("زيارة")) return 3;
        if (t.contains("رثاء") || t.contains("لطم") || t.contains("عزاء")) return 4;
        return 2;
    }

    private static String join(List<Integer> l) {
        StringBuilder b = new StringBuilder();
        for (Integer x : l) { if (b.length() > 0) b.append(','); b.append(x); }
        return b.toString();
    }

    static String weekdaysText(int mask) {
        if (mask == 0) return "اختر…";
        List<String> l = new ArrayList<>();
        for (int i = 0; i < 7; i++) if ((mask & (1 << i)) != 0) l.add(Ui.WEEKDAYS[i]);
        return String.join("، ", l);
    }

    static String monthsText(int mask) {
        if (mask == 0) return "كل الأشهر";
        List<String> l = new ArrayList<>();
        for (int i = 0; i < 12; i++) if ((mask & (1 << i)) != 0) l.add(Hijri.MONTHS[i]);
        return String.join("، ", l);
    }

    /** وصف مختصر يظهر في قائمة البرامج */
    static String describe(Program p, Config c) {
        StringBuilder b = new StringBuilder();
        switch (p.repeat) {
            case Program.DAILY: b.append("يومياً"); break;
            case Program.WEEKLY: b.append("كل ").append(weekdaysText(p.weekdays)); break;
            case Program.HMONTHLY: b.append("أيام ").append(p.hijriDays.isEmpty() ? "؟" : join(p.hijriDays)).append(" من كل شهر"); break;
            case Program.HYEARLY: b.append(p.hDay == 30 ? "آخر " : p.hDay + " ").append(Hijri.MONTHS[p.hMonth - 1]).append(" سنوياً"); break;
            default: b.append("أيام المناسبات (").append(HEvent.TYPES[p.eventType]).append(")");
        }
        if (p.nightOf) b.append(" — ليلاً");
        b.append(" · ");
        switch (p.anchor) {
            case Program.FIXED: b.append("الساعة ").append(Ui.hm(p.fixedMin, c.use24h)); break;
            case Program.END_BEFORE: b.append("ينتهي قبل أذان ").append(PrayerCalc.NAMES[p.prayer]).append(" بـ ").append(p.endMargin).append(" د"); break;
            default:
                if (p.offsetMin == 0) b.append("عند ").append(PrayerCalc.NAMES[p.prayer]);
                else b.append(p.offsetMin < 0 ? "قبل " : "بعد ").append(PrayerCalc.NAMES[p.prayer]).append(" بـ ").append(Math.abs(p.offsetMin)).append(" د");
        }
        if (p.monthsMask != 0) b.append("\nفي: ").append(monthsText(p.monthsMask));
        if (!p.khatma.isEmpty()) {
            int part = Planner.khatmaPart(p, java.time.LocalDate.now());
            b.append("\nختمة دوّارة: اليوم ").append(p.khatma.startsWith("H") ? "الحزب " : "الجزء ").append(part)
                    ;
            return b.toString();
        }
        long dur = 0;
        for (String id : p.audio) { AudioItem a = c.audio(id); if (a != null) dur += a.durationMs; }
        b.append("\n").append(p.audio.size()).append(" ملف").append(p.audio.isEmpty() ? " — اختر الملفات" : " · " + Ui.dur(dur));
        return b.toString();
    }
}
