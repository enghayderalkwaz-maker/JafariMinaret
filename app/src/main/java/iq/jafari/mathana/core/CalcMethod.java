package iq.jafari.mathana.core;

/**
 * طرق حساب المواقيت.
 * الفجر والعشاء بزاوية انخفاض الشمس، والعشاء أحياناً بعدد دقائق بعد المغرب.
 * المغرب: إما بزاوية (ذهاب الحمرة المشرقية عند الشيعة) أو بعد الغروب بدقائق.
 * منتصف الليل: جعفري (بين الغروب والفجر) أو فلكي (بين الغروب والشروق).
 * ملاحظة: الأرقام 0 و1 و2 محفوظة كما في الإصدارات السابقة حتى لا تتغير إعدادات المستخدمين.
 */
public final class CalcMethod {
    public final String name;
    public final double fajrAngle;
    public final double ishaAngle;      // يُستخدم إذا ishaMinutes == 0
    public final int ishaMinutes;       // دقائق بعد المغرب (0 = بالزاوية)
    public final double maghribAngle;   // يُستخدم إذا maghribByAngle
    public final boolean maghribByAngle;
    public final int maghribMinutes;    // دقائق بعد الغروب إذا لم يكن بالزاوية
    public final boolean jafariMidnight;
    public final boolean shia;

    private CalcMethod(String name, double f, double i, int iMin, boolean mByAngle, double mAngle, int mMin, boolean jafariMid, boolean shia) {
        this.name = name; this.fajrAngle = f; this.ishaAngle = i; this.ishaMinutes = iMin;
        this.maghribByAngle = mByAngle; this.maghribAngle = mAngle; this.maghribMinutes = mMin;
        this.jafariMidnight = jafariMid; this.shia = shia;
    }

    public static final int CUSTOM = 2;

    private static CalcMethod shia(String n, double f, double i, double m) { return new CalcMethod(n, f, i, 0, true, m, 0, true, true); }
    private static CalcMethod std(String n, double f, double i) { return new CalcMethod(n, f, i, 0, false, 0, 0, false, false); }
    private static CalcMethod stdMin(String n, double f, int iMin) { return new CalcMethod(n, f, 0, iMin, false, 0, 0, false, false); }

    /** الفهرس = رقم الطريقة المخزن في الإعدادات */
    public static final CalcMethod[] ALL = {
            shia("جعفري — مؤسسة ليفا/قم (فجر 16°، مغرب 4°، عشاء 14°)", 16, 14, 4),
            shia("جعفري — معهد الجيوفيزياء/طهران (فجر 17.7°، مغرب 4.5°، عشاء 14°)", 17.7, 14, 4.5),
            null, // مخصص: تُبنى من إعدادات المستخدم
            std("رابطة العالم الإسلامي (فجر 18°، عشاء 17°)", 18, 17),
            stdMin("أم القرى — مكة (فجر 18.5°، العشاء بعد المغرب 90 د)", 18.5, 90),
            std("الهيئة المصرية العامة للمساحة (فجر 19.5°، عشاء 17.5°)", 19.5, 17.5),
            std("جامعة العلوم الإسلامية — كراتشي (18°، 18°)", 18, 18),
            std("الجمعية الإسلامية لأمريكا الشمالية ISNA (15°، 15°)", 15, 15),
            std("الكويت (فجر 18°، عشاء 17.5°)", 18, 17.5),
            stdMin("قطر (فجر 18°، العشاء بعد المغرب 90 د)", 18, 90),
            stdMin("منطقة الخليج (فجر 19.5°، العشاء بعد المغرب 90 د)", 19.5, 90),
            std("دبي (فجر 18.2°، عشاء 18.2°)", 18.2, 18.2),
            std("رئاسة الشؤون الدينية — تركيا (18°، 17°)", 18, 17),
            std("ماليزيا وسنغافورة وإندونيسيا (فجر 20°، عشاء 18°)", 20, 18),
            std("اتحاد المنظمات الإسلامية — فرنسا (12°، 12°)", 12, 12),
            std("الإدارة الدينية لمسلمي روسيا (16°، 15°)", 16, 15),
            // 16: جدول مكتب المرجعية الدينية العليا في النجف الأشرف — الفجر عند انخفاض الشمس 18°
            shia("جعفري — مكتب المرجعية/النجف الأشرف (فجر 18°، مغرب 4°، عشاء 14°)", 18, 14, 4),
    };

    public static final int NAJAF = 16;

    /** ترتيب العرض في قائمة الاختيار: المناهج الجعفرية أولاً (النجف، قم، طهران، المخصص) ثم العامة */
    public static final int[] ORDER = {16, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15};

    public static int count() { return ALL.length; }

    public static String nameOf(int i) {
        if (i == CUSTOM) return "مخصص (تدخل الزوايا والدقائق بنفسك)";
        return (i >= 0 && i < ALL.length && ALL[i] != null) ? ALL[i].name : ALL[0].name;
    }

    /** الطريقة الفعلية لإعدادات معينة */
    public static CalcMethod resolve(int index, double fajr, double isha, int ishaMin, boolean mByAngle, double mAngle, int mMin, boolean jafariMid) {
        if (index == CUSTOM) return new CalcMethod("مخصص", fajr, isha, ishaMin, mByAngle, mAngle, mMin, jafariMid, mByAngle);
        if (index < 0 || index >= ALL.length || ALL[index] == null) return ALL[0];
        return ALL[index];
    }
}
