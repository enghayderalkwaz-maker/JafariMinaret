package iq.jafari.mathana.core;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;

/** نماذج البيانات (Java خالص ليمكن اختبارها خارج أندرويد) */
public final class Models {
    private Models() {}

    public static String newId() { return UUID.randomUUID().toString().substring(0, 8); }

    // ------------------------------------------------------------------ ملف صوتي
    public static final class AudioItem {
        public static final String[] CATEGORIES = {"مؤذن", "قرآن", "دعاء", "زيارة", "رثاء ولطميات", "مدائح وموالد", "أخرى"};
        public String id = newId();
        public String title = "";
        public int category = 0;
        public String file = "";      // مسار الملف داخل ذاكرة التطبيق
        public long durationMs = 0;
        /** ربط بمحتوى: "D:<id>" دعاء/زيارة، "Q:<رقم السورة>" سورة، "M:<id>" مؤذن من الفهرس */
        public String ref = "";
        /** رابط المصدر الذي نُزّل منه (لتشغيله على شاشة الجامع عبر الإنترنت) — فارغ للملفات المستوردة من الهاتف */
        public String src = "";
    }

    // ------------------------------------------------------------------ مناسبة
    public static final class HEvent {
        public static final String[] TYPES = {"الكل", "ولادة", "وفاة / شهادة", "عيد ومناسبة"};
        public int month, day;        // الشهر الهجري 1..12، اليوم 1..30 (30 = آخر الشهر)
        public String title;
        public int type;              // 1 ولادة، 2 وفاة، 3 مناسبة
        public boolean enabled = true;
        public HEvent() {}
        public HEvent(int m, int d, int type, String t) { month = m; day = d; this.type = type; title = t; }
    }

    // ------------------------------------------------------------------ برنامج
    public static final class Program {
        public static final int FIXED = 0, RELATIVE = 1, END_BEFORE = 2;
        public static final String[] ANCHORS = {"وقت ثابت", "قبل/بعد وقت صلاة", "ينتهي قبل الأذان تلقائياً"};
        public static final int DAILY = 0, WEEKLY = 1, HMONTHLY = 2, HYEARLY = 3, EVENTS = 4;
        public static final String[] REPEATS = {"يومي", "أسبوعي", "أيام محددة من كل شهر هجري", "سنوي (تاريخ هجري)", "أيام المناسبات"};
        public static final int TRIM = 0, EARLIER = 1, DELAY = 2, SKIP = 3;
        public static final String[] CONFLICTS = {"قصّه ليتوقف قبل الأذان", "تقديمه لينتهي قبل الأذان",
                "تأخيره إلى ما بعد الأذان", "إلغاؤه ذلك اليوم"};

        public String id = newId();
        public String title = "برنامج جديد";
        public boolean enabled = true;
        public List<String> audio = new ArrayList<>();
        public int anchor = RELATIVE;
        public int prayer = PrayerCalc.FAJR;
        public int offsetMin = -15;          // سالب = قبل الوقت
        public int fixedMin = 4 * 60;        // دقائق من منتصف الليل
        public int endMargin = 2;            // لنوع «ينتهي قبل الأذان»
        public int repeat = DAILY;
        public int weekdays = 0;             // بت لكل يوم: 0=الأحد .. 6=السبت
        public List<Integer> hijriDays = new ArrayList<>();
        public int hMonth = 1, hDay = 1;
        public int eventType = 0;
        public int monthsMask = 0;           // 0 = كل الأشهر، وإلا بت لكل شهر (محرم = بت 0)
        public boolean nightOf = false;      // برامج الليالي: يُعتمد التاريخ الهجري لليوم التالي
        public int conflict = TRIM;
        public int maxMin = 0;               // 0 = كامل المدة
        /** مدة صلاحية البرنامج بأيام epoch (0 = بلا حد) — تُستعمل لبرامج النعي المؤقتة */
        public long fromDay = 0, untilDay = 0;
        /** ختمة مسموعة دوّارة: "J:مجلد_القارئ" أو "H:مجلد_القارئ" — كل يوم الجزء/الحزب التالي من fromDay ("" = برنامج عادي) */
        public String khatma = "";
    }

    // ------------------------------------------------------------------ الإعدادات الكاملة
    public static final class Config {
        public String city = "النجف الأشرف";
        public double lat = 31.9961, lng = 44.3146;
        public int method = CalcMethod.NAJAF; // للتثبيت الجديد: منهج مكتب المرجعية في النجف
        public double fajrAngle = 16, ishaAngle = 14, maghribAngle = 4;
        public int ishaMinutes = 0;            // مخصص: العشاء بعد المغرب بدقائق (0 = بالزاوية)
        public boolean maghribByAngle = true;  // مخصص: المغرب بالزاوية أو بعد الغروب بدقائق
        public int maghribMinutes = 0;
        public boolean jafariMidnight = true;  // مخصص
        public int asrFactor = 1;              // 1 = ظل المثل، 2 = الحنفي

        public CalcMethod calcMethod() {
            return CalcMethod.resolve(method, fajrAngle, ishaAngle, ishaMinutes, maghribByAngle, maghribAngle, maghribMinutes, jafariMidnight);
        }
        public int[] offsets = new int[PrayerCalc.COUNT];
        public boolean[] adhanOn = new boolean[PrayerCalc.COUNT];
        public String[] adhanAudio = new String[PrayerCalc.COUNT];
        public int hijriOffset = 0;
        public TreeMap<LocalDate, Integer> hijriOverrides = new TreeMap<>();
        public int guardMin = 2;
        public int volume = 85;
        public boolean setVolume = true;
        public boolean alarmStream = false;
        public boolean use24h = false;
        public List<Program> programs = new ArrayList<>();
        public List<HEvent> events = new ArrayList<>();
        public List<AudioItem> library = new ArrayList<>();
        /** رابط ملف بدايات الأشهر (فارغ = الرابط المدمج عند البناء) */
        public String hijriUrl = "";
        /** أشهر عدّلها المستخدم يدوياً — لا تغيّرها المزامنة. المفتاح بصيغة 1448-09 */
        public java.util.Set<String> manualMonths = new java.util.TreeSet<>();
        /** أشهر طُبّقت من المزامنة: المفتاح ← تاريخ البداية */
        public java.util.Map<String, String> syncedMonths = new TreeMap<>();

        public Config() {
            adhanOn[PrayerCalc.FAJR] = true;
            adhanOn[PrayerCalc.DHUHR] = true;
            adhanOn[PrayerCalc.MAGHRIB] = true;
        }

        public AudioItem audio(String id) {
            if (id == null) return null;
            for (AudioItem a : library) if (a.id.equals(id)) return a;
            return null;
        }

        public Program program(String id) {
            for (Program p : programs) if (p.id.equals(id)) return p;
            return null;
        }

        public Hijri hijri() { return new Hijri(hijriOffset, hijriOverrides); }
    }
}
