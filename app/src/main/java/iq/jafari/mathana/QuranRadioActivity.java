package iq.jafari.mathana;

import android.content.Context;
import android.graphics.Color;
import android.widget.LinearLayout;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Models.Program;
import iq.jafari.mathana.core.Planner;
import iq.jafari.mathana.core.PrayerCalc;

/**
 * الختمة المسموعة المبرمجة: كل يوم يُقرأ الجزء (أو الحزب) التالي من مكبّر الجامع في وقت محدد،
 * ثم تبدأ ختمة جديدة تلقائياً. الأجزاء تُنزَّل مسبقاً ليعمل بلا إنترنت وقت القراءة.
 */
public class QuranRadioActivity extends BaseScreen {
    static final String[] TIMES = {"بعد أذان الفجر بعشر دقائق", "بعد أذان الظهر بعشر دقائق", "قبل أذان المغرب (ينتهي قبله بخمس دقائق)",
            "بعد أذان المغرب بربع ساعة", "ساعة محددة…"};

    @Override String screenTitle() { return "الختمة المسموعة المبرمجة"; }

    static Program find(Config c) {
        for (Program p : c.programs) if (!p.khatma.isEmpty()) return p;
        return null;
    }

    static char kindOf(Program p) { return p.khatma.startsWith("H") ? QuranParts.HIZB : QuranParts.JUZ; }
    static String folderOf(Program p) { return p.khatma.substring(2); }
    static int reciterOf(Program p) {
        String f = folderOf(p);
        for (int i = 0; i < QuranTools.RECITERS.length; i++) if (QuranTools.RECITERS[i][0].equals(f)) return i;
        return 0;
    }

    /** نص قصير لشاشة الجامع، أو "" */
    static String tvLine(Context ctx) {
        Program p = find(Store.get(ctx));
        if (p == null || !p.enabled) return "";
        return "الختمة المسموعة: " + QuranParts.kindName(kindOf(p)) + " " + Planner.khatmaPart(p, LocalDate.now()) + " اليوم";
    }

    /** تنزيل صامت لأجزاء اليوم والغد وبعد الغد (يُستدعى في الخلفية عند توفر الإنترنت) */
    private static volatile boolean prefetching = false;

    static void prefetch(Context ctx) {
        if (prefetching) return;
        prefetching = true;
        try {
            Config c = Store.get(ctx);
            Program p = find(c);
            if (p == null || !p.enabled) return;
            if (Media.wifiOnly(ctx) && !Media.onWifi(ctx)) return;
            int rec = reciterOf(p);
            for (int k = 0; k < 3; k++) {
                int part = Planner.khatmaPart(p, LocalDate.now().plusDays(k));
                if (QuranParts.audioFor(Store.get(ctx), folderOf(p), kindOf(p), part) == null)
                    QuranParts.build(ctx, rec, kindOf(p), part, null, null);
            }
            Scheduler.scheduleNext(ctx);
        } catch (Exception ignored) {
        } finally { prefetching = false; }
    }

    @Override void render() {
        Config c = Store.get(this);
        Program p = find(c);
        boolean exists = p != null;
        if (p == null) {
            p = new Program();
            p.title = "الختمة المسموعة";
            p.khatma = QuranParts.JUZ + ":" + QuranTools.RECITERS[QuranTools.reciter(this)][0];
            p.repeat = Program.DAILY;
            p.anchor = Program.RELATIVE; p.prayer = PrayerCalc.FAJR; p.offsetMin = 10;
            p.conflict = Program.DELAY;
            p.fromDay = LocalDate.now().toEpochDay();
            p.enabled = false;
        }
        final Program prog = p;
        char kind = kindOf(prog);
        int rec = reciterOf(prog);
        int n = QuranParts.count(kind);
        LocalDate today = LocalDate.now();
        int part = Planner.khatmaPart(prog, today);

        // ---------------- الحالة
        LinearLayout st = noteCard();
        st.addView(Ui.text(this, exists && prog.enabled ? "✓ الختمة تعمل" : "الختمة متوقفة", 17, true, exists && prog.enabled ? Ui.GREEN : Color.parseColor("#5C4410")));
        st.addView(Ui.text(this, "اليوم: " + QuranParts.kindName(kind) + " " + part + " من " + n + " — " + QuranParts.range(this, kind, part)
                + "\nغداً: " + QuranParts.kindName(kind) + " " + Planner.khatmaPart(prog, today.plusDays(1)), 14, false, Color.parseColor("#5C4410")));
        box.addView(st);

        // ---------------- الإعداد
        LinearLayout set = Ui.card(this);
        set.addView(Ui.title(this, "الإعداد"));
        String[] names = new String[QuranTools.RECITERS.length];
        for (int i = 0; i < names.length; i++) names[i] = QuranTools.RECITERS[i][1];
        set.addView(Ui.row(this, "القارئ", names[rec], v -> Ui.choose(this, "القارئ", names, rec, w -> {
            prog.khatma = kind + ":" + QuranTools.RECITERS[w][0]; persist(prog, exists);
        })));
        set.addView(Ui.row(this, "المقدار اليومي", kind == QuranParts.JUZ ? "جزء كل يوم (ختمة في ٣٠ يوماً)" : "حزب كل يوم (ختمة في ٦٠ يوماً)", v ->
                Ui.choose(this, "المقدار اليومي", new String[]{"جزء كل يوم", "حزب كل يوم (نصف جزء)"}, kind == QuranParts.JUZ ? 0 : 1, w -> {
                    char nk = w == 0 ? QuranParts.JUZ : QuranParts.HIZB;
                    prog.khatma = nk + ":" + folderOf(prog);
                    prog.fromDay = LocalDate.now().toEpochDay();
                    persist(prog, exists);
                })));
        set.addView(Ui.row(this, "الوقت", timeText(prog, c), v -> Ui.choose(this, "وقت القراءة", TIMES, -1, w -> {
            prog.anchor = Program.RELATIVE; prog.conflict = Program.DELAY;
            switch (w) {
                case 0: prog.prayer = PrayerCalc.FAJR; prog.offsetMin = 10; break;
                case 1: prog.prayer = PrayerCalc.DHUHR; prog.offsetMin = 10; break;
                case 2: prog.anchor = Program.END_BEFORE; prog.prayer = PrayerCalc.MAGHRIB; prog.endMargin = 5; prog.conflict = Program.EARLIER; break;
                case 3: prog.prayer = PrayerCalc.MAGHRIB; prog.offsetMin = 15; break;
                default:
                    new android.app.TimePickerDialog(this, (tp, hh, mm) -> {
                        prog.anchor = Program.FIXED; prog.fixedMin = hh * 60 + mm; persist(prog, exists);
                    }, 6, 0, c.use24h).show();
                    return;
            }
            persist(prog, exists);
        })));
        set.addView(Ui.row(this, "ابدأ اليوم من", QuranParts.kindName(kind) + " " + part, v ->
                Ui.input(this, "رقم " + QuranParts.kindName(kind) + " الذي يُقرأ اليوم (1–" + n + ")", String.valueOf(part), true, s -> {
                    try {
                        int x = Math.max(1, Math.min(n, Integer.parseInt(s.trim())));
                        prog.fromDay = LocalDate.now().toEpochDay() - (x - 1);
                        persist(prog, exists);
                    } catch (Exception ignored) { }
                })));
        set.addView(exists && prog.enabled
                ? Ui.button(this, "⏸ إيقاف الختمة", v -> { prog.enabled = false; persist(prog, true); })
                : Ui.primary(this, "▶ تشغيل الختمة", v -> { prog.enabled = true; persist(prog, exists); }));
        box.addView(set);

        // ---------------- الأجزاء القادمة
        LinearLayout dl = Ui.card(this);
        dl.addView(Ui.title(this, "الأجزاء القادمة"));
        List<Integer> next7 = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < 7; k++) {
            int pt = Planner.khatmaPart(prog, today.plusDays(k));
            boolean have = QuranParts.audioFor(c, folderOf(prog), kind, pt) != null;
            if (!have) next7.add(pt);
            sb.append(k == 0 ? "اليوم" : k == 1 ? "غداً" : Ui.weekday(today.plusDays(k).getDayOfWeek()))
                    .append(": ").append(QuranParts.kindName(kind)).append(' ').append(pt).append(have ? "  ✓ منزَّل" : "  ⬇ غير منزَّل").append('\n');
        }
        dl.addView(Ui.text(this, sb.toString().trim(), 14, false, Ui.INK));
        if (!next7.isEmpty()) dl.addView(Ui.primary(this, "⬇ تنزيل الأيام السبعة القادمة (" + next7.size() + ")",
                v -> QuranParts.download(this, rec, kind, next7, k -> refresh())));
        List<Integer> all = new ArrayList<>();
        for (int i = 1; i <= n; i++) if (QuranParts.audioFor(c, folderOf(prog), kind, i) == null) all.add(i);
        if (!all.isEmpty()) dl.addView(Ui.button(this, "⬇ تنزيل الختمة كاملة (" + all.size() + " باقية)",
                v -> Ui.confirm(this, "تنزيل " + all.size() + " " + (kind == QuranParts.JUZ ? "جزءاً" : "حزباً") + " (مئات الميغابايت، يُفضَّل الواي فاي)؟",
                        () -> QuranParts.download(this, rec, kind, all, k -> refresh()))));
        dl.addView(Ui.button(this, "🧹 حذف ما قُرئ (عدا آخر يومين)", v -> Ui.confirm(this, "حذف صوت الأجزاء التي قُرئت لتوفير المساحة؟ (تُنزَّل من جديد في الختمة التالية)", () -> {
            Config cc = Store.get(this);
            List<Integer> keep = new ArrayList<>();
            for (int k = -1; k < 7; k++) keep.add(Planner.khatmaPart(prog, today.plusDays(k)));
            int removed = 0;
            for (AudioItem a : new ArrayList<>(cc.library)) {
                if (a.ref == null || !a.ref.startsWith(prog.khatma + ":")) continue;
                int pt;
                try { pt = Integer.parseInt(a.ref.substring(a.ref.lastIndexOf(':') + 1)); } catch (Exception e) { continue; }
                if (keep.contains(pt)) continue;
                cc.library.remove(a);
                try { new File(a.file).delete(); } catch (Exception ignored) { }
                removed++;
            }
            Store.save(this);
            Ui.info(this, "تم", "حُذف " + removed + " ملفاً.");
            refresh();
        })));
        box.addView(dl);

        LinearLayout n2 = noteCard();
        n2.addView(Ui.text(this, "• يُنزَّل جزء اليوم والغد تلقائياً عند توفر الإنترنت (مع فتح التطبيق أو في الخلفية). وإن لم يُنزَّل جزء اليوم يُتخطّى ذلك اليوم.\n"
                + "• إذا وافقت القراءة وقت أذان أُخّرت إلى ما بعده.\n"
                + "• بعد آخر جزء تبدأ ختمة جديدة من الجزء الأول تلقائياً.\n"
                + "• الصوت مكوَّن آيةً آيةً من everyayah.com، فيبدأ الجزء وينتهي في موضعه الصحيح تماماً.", 13, false, Color.parseColor("#5C4410")));
        box.addView(n2);
    }

    private String timeText(Program p, Config c) {
        if (p.anchor == Program.FIXED) return "الساعة " + Ui.hm(p.fixedMin, c.use24h);
        if (p.anchor == Program.END_BEFORE) return "قبل أذان " + PrayerCalc.NAMES[p.prayer] + " (ينتهي قبله بـ " + p.endMargin + " د)";
        return "بعد أذان " + PrayerCalc.NAMES[p.prayer] + " بـ " + p.offsetMin + " د";
    }

    private void persist(Program p, boolean exists) {
        Config c = Store.get(this);
        if (!exists && find(c) == null) c.programs.add(p);
        Store.save(this);
        Scheduler.scheduleNext(this);
        if (p.enabled) new Thread(() -> prefetch(getApplicationContext())).start();
        refresh();
    }
}
