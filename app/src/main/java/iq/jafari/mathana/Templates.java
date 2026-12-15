package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;

import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Models.Program;
import iq.jafari.mathana.core.PrayerCalc;

/** برامج جاهزة تعمل تلقائياً حسب التقويم الهجري والأسبوع (ليلة الجمعة، محرم، رمضان…) */
final class Templates {
    private Templates() {}

    /** {العنوان، الوصف، مرجع الصوت في الفهرس} */
    static final String[][] T = {
            {"دعاء كميل — ليلة الجمعة", "كل خميس بعد أذان المغرب بربع ساعة", "D:E31"},
            {"دعاء الندبة — صباح الجمعة", "كل جمعة الساعة 7:00 صباحاً", "D:E34"},
            {"دعاء التوسل — ليلة الأربعاء", "كل ثلاثاء بعد أذان المغرب بربع ساعة", "D:E24"},
            {"دعاء العهد — بعد الفجر", "يومياً بعد أذان الفجر بعشر دقائق", "D:E18"},
            {"زيارة عاشوراء — العشرة الأولى من محرم", "من 1 إلى 10 محرم بعد أذان الظهر بعشر دقائق", "D:G4"},
            {"دعاء الافتتاح — ليالي رمضان", "كل ليلة من شهر رمضان بعد أذان المغرب بربع ساعة", "D:AA10"},
            {"دعاء أبي حمزة الثمالي — أسحار رمضان", "كل ليلة من رمضان، ينتهي قبل أذان الفجر", "D:AA12"},
            {"دعاء يوم الأسبوع — بعد الفجر", "يومياً بعد أذان الفجر بعشرين دقيقة (يحتاج تنزيل أدعية الأيام)", "DAYS"},
    };

    static void show(Activity a) {
        String[] items = new String[T.length];
        for (int i = 0; i < T.length; i++) items[i] = T[i][0] + "\n   " + T[i][1];
        new AlertDialog.Builder(a).setTitle("قوالب جاهزة — تعمل تلقائياً")
                .setItems(items, (d, w) -> add(a, w))
                .setNegativeButton("إغلاق", null).show();
    }

    private static AudioItem find(Config c, String ref) {
        for (AudioItem x : c.library) if (ref.equals(x.ref)) return x;
        return null;
    }

    private static void add(Activity a, int w) {
        Config c = Store.get(a);
        Program p = new Program();
        p.title = T[w][0];
        p.anchor = Program.RELATIVE;
        p.conflict = Program.DELAY;
        String ref = T[w][2];
        if ("DAYS".equals(ref)) {
            // برنامج لكل يوم من الأسبوع بدعائه
            String[] ids = {"L1", "M1", "N1", "O1", "Q1", "J4", "K1"};
            int made = 0;
            StringBuilder missing = new StringBuilder();
            for (int dow = 0; dow < 7; dow++) {
                AudioItem au = find(c, "D:" + ids[dow]);
                if (au == null) { missing.append("• ").append(Ui.WEEKDAYS[dow]).append('\n'); continue; }
                Program q = new Program();
                q.title = "دعاء يوم " + Ui.WEEKDAYS[dow];
                q.anchor = Program.RELATIVE; q.prayer = PrayerCalc.FAJR; q.offsetMin = 20; q.conflict = Program.DELAY;
                q.repeat = Program.WEEKLY; q.weekdays = 1 << dow;
                q.audio.add(au.id);
                c.programs.add(q);
                made++;
            }
            Store.save(a);
            Scheduler.scheduleNext(a);
            Ui.info(a, "أدعية الأيام", "أُضيف " + made + " برامج." + (missing.length() > 0
                    ? "\n\nلم تُنزَّل أصوات أدعية هذه الأيام بعد (المكتبة ← الأدعية):\n" + missing : ""));
            return;
        }
        AudioItem au = find(c, ref);
        if (au == null) {
            Ui.info(a, "الصوت غير منزَّل", "نزّل صوت «" + T[w][0].split(" — ")[0] + "» أولاً من تبويب «المكتبة» (الأدعية أو الزيارات ← 🔊 الصوت)، ثم أعد اختيار هذا القالب.");
            return;
        }
        p.audio.add(au.id);
        switch (w) {
            case 0: p.prayer = PrayerCalc.MAGHRIB; p.offsetMin = 15; p.repeat = Program.WEEKLY; p.weekdays = 1 << 4; break;
            case 1: p.anchor = Program.FIXED; p.fixedMin = 7 * 60; p.repeat = Program.WEEKLY; p.weekdays = 1 << 5; break;
            case 2: p.prayer = PrayerCalc.MAGHRIB; p.offsetMin = 15; p.repeat = Program.WEEKLY; p.weekdays = 1 << 2; break;
            case 3: p.prayer = PrayerCalc.FAJR; p.offsetMin = 10; p.repeat = Program.DAILY; break;
            case 4:
                p.prayer = PrayerCalc.DHUHR; p.offsetMin = 10; p.repeat = Program.HMONTHLY; p.monthsMask = 1;
                for (int i = 1; i <= 10; i++) p.hijriDays.add(i);
                break;
            case 5: p.prayer = PrayerCalc.MAGHRIB; p.offsetMin = 15; p.repeat = Program.DAILY; p.monthsMask = 1 << 8; p.nightOf = true; break;
            case 6: p.anchor = Program.END_BEFORE; p.prayer = PrayerCalc.FAJR; p.endMargin = 5; p.repeat = Program.DAILY; p.monthsMask = 1 << 8; p.conflict = Program.EARLIER; break;
            default: break;
        }
        c.programs.add(p);
        Store.save(a);
        Scheduler.scheduleNext(a);
        Ui.info(a, "أُضيف البرنامج", "«" + p.title + "»\n" + ProgramActivity.describe(p, c) + "\n\nيمكنك تعديله من تبويب «البرامج».");
    }
}
