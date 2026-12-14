package iq.jafari.mathana.core;

import java.time.LocalDate;

/**
 * حساب مواقيت الصلاة وفق المنهج الجعفري.
 * الخوارزمية الفلكية مبنية على معادلات PrayTimes المعروفة (موقع الشمس، معادلة الزمن، الميل).
 * الفجر والعشاء والمغرب تُحسب بزاوية انخفاض الشمس، ومنتصف الليل الشرعي = منتصف ما بين الغروب والفجر.
 */
public final class PrayerCalc {
    public static final int FAJR = 0, SUNRISE = 1, DHUHR = 2, ASR = 3, SUNSET = 4, MAGHRIB = 5, ISHA = 6, MIDNIGHT = 7;
    public static final int COUNT = 8;
    public static final String[] NAMES = {"الفجر", "الشروق", "الظهر", "العصر", "الغروب", "المغرب", "العشاء", "منتصف الليل"};
    /** الأوقات التي يمكن أن يُرفع فيها الأذان */
    public static final int[] ADHAN_PRAYERS = {FAJR, DHUHR, ASR, MAGHRIB, ISHA};

    private PrayerCalc() {}

    /**
     * @return الأوقات بالدقائق من منتصف ليل اليوم المحلي (قد تتجاوز 1440 لمنتصف الليل الشرعي)، غير مقرّبة.
     */
    public static double[] compute(LocalDate date, double lat, double lng, double tzHours,
                                   double fajrAngle, double ishaAngle, double maghribAngle) {
        return compute(date, lat, lng, tzHours,
                CalcMethod.resolve(CalcMethod.CUSTOM, fajrAngle, ishaAngle, 0, true, maghribAngle, 0, true), 1);
    }

    /**
     * @param asrFactor 1 = الجمهور والجعفري (ظل المثل)، 2 = الحنفي (ظل المثلين)
     */
    public static double[] compute(LocalDate date, double lat, double lng, double tzHours, CalcMethod m, int asrFactor) {
        double fajrAngle = m.fajrAngle, ishaAngle = m.ishaMinutes > 0 ? 18 : m.ishaAngle;
        double maghribAngle = m.maghribByAngle ? m.maghribAngle : 0.833;
        double jd = julian(date.getYear(), date.getMonthValue(), date.getDayOfMonth()) - lng / (15.0 * 24.0);
        double[] t = {5, 6, 12, 13, 18, 18, 18};
        for (int it = 0; it < 2; it++) {
            double[] p = new double[7];
            for (int k = 0; k < 7; k++) p[k] = t[k] / 24.0;
            t = new double[]{
                    sunAngleTime(jd, lat, fajrAngle, p[0], true),
                    sunAngleTime(jd, lat, 0.833, p[1], true),
                    midDay(jd, p[2]),
                    asrTime(jd, lat, asrFactor, p[3]),
                    sunAngleTime(jd, lat, 0.833, p[4], false),
                    sunAngleTime(jd, lat, maghribAngle, p[5], false),
                    sunAngleTime(jd, lat, ishaAngle, p[6], false)};
        }
        // تصحيح خطوط العرض العالية (طريقة الزاوية)
        double night = fixHour(t[1] - t[4]);
        double fp = fajrAngle / 60.0 * night;
        if (Double.isNaN(t[0]) || fixHour(t[1] - t[0]) > fp) t[0] = t[1] - fp;
        double ip = ishaAngle / 60.0 * night;
        if (Double.isNaN(t[6]) || fixHour(t[6] - t[4]) > ip) t[6] = t[4] + ip;
        double mp = maghribAngle / 60.0 * night;
        if (Double.isNaN(t[5]) || fixHour(t[5] - t[4]) > mp) t[5] = t[4] + mp;
        if (!m.maghribByAngle) t[5] = t[4] + m.maghribMinutes / 60.0;
        if (m.ishaMinutes > 0) t[6] = t[5] + m.ishaMinutes / 60.0;

        double adj = tzHours - lng / 15.0;
        double[] out = new double[COUNT];
        for (int k = 0; k < 7; k++) {
            out[k] = (t[k] + adj) * 60.0; // نفس ترتيب الثوابت FAJR..ISHA
        }
        // منتصف الليل: الجعفري بين الغروب والفجر، والفلكي بين الغروب والشروق
        double sunset = out[SUNSET] / 60.0;
        double end = (m.jafariMidnight ? out[FAJR] : out[SUNRISE]) / 60.0;
        out[MIDNIGHT] = (sunset + fixHour(end - sunset) / 2.0) * 60.0;
        return out;
    }

    // ---------------------------------------------------------------- astronomy
    static double julian(int y, int m, int d) {
        if (m <= 2) { y -= 1; m += 12; }
        double a = Math.floor(y / 100.0);
        double b = 2 - a + Math.floor(a / 4.0);
        return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + d + b - 1524.5;
    }

    /** @return {declination, equationOfTime} */
    static double[] sunPosition(double jd) {
        double d = jd - 2451545.0;
        double g = fixAngle(357.529 + 0.98560028 * d);
        double q = fixAngle(280.459 + 0.98564736 * d);
        double l = fixAngle(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g));
        double e = 23.439 - 0.00000036 * d;
        double ra = darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0;
        double eqt = q / 15.0 - fixHour(ra);
        double decl = darcsin(dsin(e) * dsin(l));
        return new double[]{decl, eqt};
    }

    static double midDay(double jd, double time) {
        double eqt = sunPosition(jd + time)[1];
        return fixHour(12 - eqt);
    }

    static double sunAngleTime(double jd, double lat, double angle, double time, boolean ccw) {
        double decl = sunPosition(jd + time)[0];
        double noon = midDay(jd, time);
        double t = darccos((-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat))) / 15.0;
        return noon + (ccw ? -t : t);
    }

    static double asrTime(double jd, double lat, double factor, double time) {
        double decl = sunPosition(jd + time)[0];
        double angle = -darccot(factor + dtan(Math.abs(lat - decl)));
        return sunAngleTime(jd, lat, angle, time, false);
    }

    private static double dsin(double d) { return Math.sin(Math.toRadians(d)); }
    private static double dcos(double d) { return Math.cos(Math.toRadians(d)); }
    private static double dtan(double d) { return Math.tan(Math.toRadians(d)); }
    private static double darcsin(double x) { return Math.toDegrees(Math.asin(x)); }
    private static double darccos(double x) { return Math.toDegrees(Math.acos(x)); }
    private static double darctan2(double y, double x) { return Math.toDegrees(Math.atan2(y, x)); }
    private static double darccot(double x) { return Math.toDegrees(Math.atan(1.0 / x)); }
    private static double fixAngle(double a) { a = a - 360.0 * Math.floor(a / 360.0); return a < 0 ? a + 360 : a; }
    static double fixHour(double a) { a = a - 24.0 * Math.floor(a / 24.0); return a < 0 ? a + 24 : a; }
}
