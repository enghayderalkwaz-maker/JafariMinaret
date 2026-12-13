package iq.jafari.mathana.core;

import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Models.HEvent;
import iq.jafari.mathana.core.Models.Program;

import java.util.ArrayList;
import java.util.List;

/**
 * القيم الافتراضية: المناسبات الشيعية (قابلة للتعديل والحذف من داخل التطبيق لاختلاف الروايات)
 * وأمثلة برامج معطّلة إلى أن يختار المستخدم ملفاتها الصوتية.
 */
public final class Defaults {
    private Defaults() {}
    private static final int W = 1, D = 2, E = 3; // ولادة، وفاة، مناسبة

    public static List<HEvent> events() {
        List<HEvent> l = new ArrayList<>();
        // محرم
        l.add(new HEvent(1, 1, E, "رأس السنة الهجرية وبداية أيام العزاء الحسيني"));
        l.add(new HEvent(1, 2, E, "وصول الإمام الحسين (ع) إلى كربلاء"));
        l.add(new HEvent(1, 10, D, "عاشوراء — استشهاد الإمام الحسين (ع) وأهل بيته وأصحابه"));
        l.add(new HEvent(1, 25, D, "استشهاد الإمام علي بن الحسين السجاد (ع)"));
        // صفر
        l.add(new HEvent(2, 7, D, "استشهاد الإمام الحسن المجتبى (ع) (على رواية)"));
        l.add(new HEvent(2, 7, W, "مولد الإمام موسى الكاظم (ع)"));
        l.add(new HEvent(2, 20, E, "أربعينية الإمام الحسين (ع)"));
        l.add(new HEvent(2, 28, D, "وفاة النبي الأكرم (ص) واستشهاد الإمام الحسن المجتبى (ع)"));
        l.add(new HEvent(2, 30, D, "استشهاد الإمام علي بن موسى الرضا (ع) (آخر صفر)"));
        // ربيع الأول
        l.add(new HEvent(3, 1, E, "هجرة النبي (ص) ومبيت أمير المؤمنين (ع) على فراشه"));
        l.add(new HEvent(3, 8, D, "استشهاد الإمام الحسن العسكري (ع)"));
        l.add(new HEvent(3, 9, E, "بداية إمامة الإمام المهدي (عج)"));
        l.add(new HEvent(3, 17, W, "مولد النبي الأكرم (ص) والإمام جعفر الصادق (ع)"));
        // ربيع الثاني
        l.add(new HEvent(4, 8, W, "مولد الإمام الحسن العسكري (ع)"));
        l.add(new HEvent(4, 10, D, "وفاة السيدة فاطمة المعصومة (ع)"));
        // جمادى الأولى
        l.add(new HEvent(5, 5, W, "مولد السيدة زينب الكبرى (ع)"));
        l.add(new HEvent(5, 13, D, "استشهاد السيدة فاطمة الزهراء (ع) (رواية 75 يوماً)"));
        // جمادى الآخرة
        l.add(new HEvent(6, 3, D, "استشهاد السيدة فاطمة الزهراء (ع) (رواية 95 يوماً)"));
        l.add(new HEvent(6, 13, D, "وفاة السيدة أم البنين (ع)"));
        l.add(new HEvent(6, 20, W, "مولد السيدة فاطمة الزهراء (ع)"));
        // رجب
        l.add(new HEvent(7, 1, W, "مولد الإمام محمد الباقر (ع)"));
        l.add(new HEvent(7, 3, D, "استشهاد الإمام علي الهادي (ع)"));
        l.add(new HEvent(7, 10, W, "مولد الإمام محمد الجواد (ع)"));
        l.add(new HEvent(7, 13, W, "مولد أمير المؤمنين الإمام علي بن أبي طالب (ع)"));
        l.add(new HEvent(7, 15, D, "وفاة السيدة زينب الكبرى (ع)"));
        l.add(new HEvent(7, 25, D, "استشهاد الإمام موسى الكاظم (ع)"));
        l.add(new HEvent(7, 27, E, "المبعث النبوي الشريف"));
        // شعبان
        l.add(new HEvent(8, 3, W, "مولد الإمام الحسين (ع)"));
        l.add(new HEvent(8, 4, W, "مولد أبي الفضل العباس (ع)"));
        l.add(new HEvent(8, 5, W, "مولد الإمام علي بن الحسين السجاد (ع)"));
        l.add(new HEvent(8, 11, W, "مولد علي الأكبر (ع)"));
        l.add(new HEvent(8, 15, W, "مولد الإمام المهدي المنتظر (عج)"));
        // رمضان
        l.add(new HEvent(9, 1, E, "بداية شهر رمضان المبارك"));
        l.add(new HEvent(9, 10, D, "وفاة السيدة خديجة الكبرى (ع)"));
        l.add(new HEvent(9, 15, W, "مولد الإمام الحسن المجتبى (ع)"));
        l.add(new HEvent(9, 19, E, "ليلة القدر الأولى وضربة أمير المؤمنين (ع)"));
        l.add(new HEvent(9, 21, D, "استشهاد أمير المؤمنين الإمام علي (ع)"));
        l.add(new HEvent(9, 23, E, "ليلة القدر الكبرى"));
        // شوال
        l.add(new HEvent(10, 1, E, "عيد الفطر المبارك"));
        l.add(new HEvent(10, 25, D, "استشهاد الإمام جعفر الصادق (ع)"));
        // ذو القعدة
        l.add(new HEvent(11, 1, W, "مولد السيدة فاطمة المعصومة (ع)"));
        l.add(new HEvent(11, 11, W, "مولد الإمام علي بن موسى الرضا (ع)"));
        l.add(new HEvent(11, 30, D, "استشهاد الإمام محمد الجواد (ع) (آخر ذي القعدة)"));
        // ذو الحجة
        l.add(new HEvent(12, 7, D, "استشهاد الإمام محمد الباقر (ع)"));
        l.add(new HEvent(12, 9, D, "يوم عرفة واستشهاد مسلم بن عقيل (ع)"));
        l.add(new HEvent(12, 10, E, "عيد الأضحى المبارك"));
        l.add(new HEvent(12, 15, W, "مولد الإمام علي الهادي (ع)"));
        l.add(new HEvent(12, 18, E, "عيد الغدير الأغر"));
        l.add(new HEvent(12, 24, E, "يوم المباهلة"));
        return l;
    }

    public static Config create() {
        Config c = new Config();
        c.events = events();

        Program p = new Program();
        p.title = "قرآن قبل أذان الفجر";
        p.enabled = false; p.anchor = Program.END_BEFORE; p.prayer = PrayerCalc.FAJR; p.endMargin = 2;
        c.programs.add(p);

        p = new Program();
        p.title = "دعاء الصباح بعد الفجر";
        p.enabled = false; p.anchor = Program.RELATIVE; p.prayer = PrayerCalc.FAJR; p.offsetMin = 20;
        c.programs.add(p);

        p = new Program();
        p.title = "دعاء كميل — ليلة الجمعة";
        p.enabled = false; p.anchor = Program.RELATIVE; p.prayer = PrayerCalc.MAGHRIB; p.offsetMin = 30;
        p.repeat = Program.WEEKLY; p.weekdays = 1 << 4; // الخميس
        p.conflict = Program.DELAY;
        c.programs.add(p);

        p = new Program();
        p.title = "زيارة عاشوراء — أيام محرم وصفر";
        p.enabled = false; p.anchor = Program.RELATIVE; p.prayer = PrayerCalc.DHUHR; p.offsetMin = -30;
        p.monthsMask = 1 | 2;
        c.programs.add(p);

        p = new Program();
        p.title = "دعاء الافتتاح — ليالي رمضان";
        p.enabled = false; p.anchor = Program.RELATIVE; p.prayer = PrayerCalc.ISHA; p.offsetMin = 15;
        p.monthsMask = 1 << 8; p.nightOf = true; p.conflict = Program.DELAY;
        c.programs.add(p);

        p = new Program();
        p.title = "رثاء في أيام الوفيات";
        p.enabled = false; p.anchor = Program.RELATIVE; p.prayer = PrayerCalc.MAGHRIB; p.offsetMin = -25;
        p.repeat = Program.EVENTS; p.eventType = 2;
        c.programs.add(p);
        return c;
    }
}
