package iq.jafari.mathana.core;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.chrono.HijrahDate;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.TreeMap;

/**
 * التقويم الهجري.
 * الأساس حسابي (أم القرى المدمج في النظام)، لكن بداية الشهر عند الشيعة تكون بالرؤية الشرعية،
 * لذلك يمكن: (1) إزاحة عامة بالأيام، (2) تثبيت بداية أي شهر بتاريخ ميلادي حسب إعلان مكتب المرجع،
 * ويسري التصحيح على ذلك الشهر وما بعده إلى أن يُثبَّت شهر لاحق.
 */
public final class Hijri {
    public static final String[] MONTHS = {"محرم", "صفر", "ربيع الأول", "ربيع الثاني", "جمادى الأولى",
            "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"};

    /** أسماء الأشهر مع أوصافها المعروفة، للعرض في التاريخ والعناوين */
    public static final String[] MONTHS_FULL = {"محرم الحرام", "صفر المظفّر", "ربيع الأول", "ربيع الثاني", "جمادى الأولى",
            "جمادى الآخرة", "رجب الأصبّ", "شعبان المعظّم", "رمضان المبارك", "شوال المكرّم", "ذو القعدة الحرام", "ذو الحجة الحرام"};

    public static String fullName(int m) { return MONTHS_FULL[(m - 1 + 12) % 12]; }

    public static final class HDate {
        public final int y, m, d;
        public HDate(int y, int m, int d) { this.y = y; this.m = m; this.d = d; }
        @Override public boolean equals(Object o) {
            if (!(o instanceof HDate)) return false;
            HDate h = (HDate) o; return h.y == y && h.m == m && h.d == d;
        }
        @Override public int hashCode() { return (y * 13 + m) * 32 + d; }
        @Override public String toString() { return d + " " + MONTHS_FULL[m - 1] + " " + y + " هـ"; }
    }

    public static String key(int y, int m) { return String.format(java.util.Locale.US, "%d-%02d", y, m); }

    private final int globalOffset;
    private final TreeMap<LocalDate, Integer> overrides = new TreeMap<>();

    public Hijri(int globalOffset, Map<LocalDate, Integer> ov) {
        this.globalOffset = globalOffset;
        if (ov != null) overrides.putAll(ov);
    }

    /** التاريخ الهجري الحسابي الخام (أم القرى) */
    public static HDate raw(LocalDate g) {
        HijrahDate h = HijrahDate.from(g);
        return new HDate(h.get(ChronoField.YEAR), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.DAY_OF_MONTH));
    }

    public int effectiveOffset(LocalDate g) {
        Map.Entry<LocalDate, Integer> e = overrides.floorEntry(g);
        return e == null ? globalOffset : e.getValue();
    }

    public HDate of(LocalDate g) {
        try {
            return raw(g.plusDays(effectiveOffset(g)));
        } catch (DateTimeException ex) {
            return new HDate(0, 1, 1);
        }
    }

    /** الإزاحة اللازمة كي يكون اليوم start هو أول الشهر (y,m). null إن تعذّر (فرق أكبر من 5 أيام). */
    public static Integer offsetForMonthStart(int y, int m, LocalDate start) {
        for (int e = -5; e <= 5; e++) {
            try {
                HDate h = raw(start.plusDays(e));
                if (h.y == y && h.m == m && h.d == 1) return e;
            } catch (DateTimeException ignored) { }
        }
        return null;
    }

    /**
     * تثبيت بداية الشهر (y,m) في اليوم start (حسب إعلان الرؤية). يعدّل خريطة التصحيحات مباشرة.
     * @return false إذا كان الفرق عن الحساب الفلكي أكبر من 5 أيام.
     */
    public static boolean setMonthStart(Map<LocalDate, Integer> ov, int globalOffset, int y, int m, LocalDate start) {
        Integer e = offsetForMonthStart(y, m, start);
        if (e == null) return false;
        // إزالة أي تصحيح قريب سابق لنفس الشهر
        ov.keySet().removeIf(k -> Math.abs(ChronoUnit.DAYS.between(k, start)) <= 6);
        // إن كانت البداية الجديدة متأخرة عن الحسابية، يبدأ التصحيح من البداية الحسابية
        // كي يُحسب اليوم الفاصل كآخر يوم من الشهر السابق
        LocalDate calc = new Hijri(globalOffset, ov).firstDay(y, m);
        LocalDate key = calc.isBefore(start) ? calc : start;
        ov.put(key, e);
        return true;
    }

    /** أول يوم ميلادي للشهر الهجري (y,m) بعد تطبيق التصحيحات */
    public LocalDate firstDay(int y, int m) {
        LocalDate approx;
        try {
            approx = LocalDate.from(HijrahDate.of(y, m, 1));
        } catch (DateTimeException ex) {
            return LocalDate.now();
        }
        for (int k = 0; k <= 8; k++) {
            for (int s = -1; s <= 1; s += 2) {
                LocalDate g = approx.plusDays((long) k * s);
                HDate h = of(g);
                if (h.y == y && h.m == m && h.d == 1) return g;
            }
        }
        return approx;
    }

    public int length(int y, int m) {
        int ny = m == 12 ? y + 1 : y, nm = m == 12 ? 1 : m + 1;
        long n = ChronoUnit.DAYS.between(firstDay(y, m), firstDay(ny, nm));
        return (n == 29 || n == 30) ? (int) n : 30;
    }

    /** مطابقة يوم مخزّن (1..30) مع تاريخ؛ اليوم 30 يعني «آخر الشهر» إذا كان الشهر 29 يوماً */
    public boolean dayMatches(int storedDay, HDate h) {
        if (storedDay == h.d) return true;
        return storedDay == 30 && h.d == 29 && length(h.y, h.m) == 29;
    }
}
