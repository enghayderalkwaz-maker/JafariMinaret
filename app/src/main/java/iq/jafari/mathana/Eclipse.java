package iq.jafari.mathana;

import java.util.ArrayList;
import java.util.List;

/**
 * حساب الكسوف والخسوف كما يُريان من موقع المستخدم (لوجوب صلاة الآيات).
 * - القمر: نظرية Meeus (الفصل ٤٧، ٦٠+٦٠ حداً)، والشمس: Meeus (الفصل ٢٥) — دقة الأوقات نحو دقيقة إلى دقيقتين.
 * - الكسوف: يُحسب البعد الزاوي الطوبوغرافي (مع اختلاف المنظر) بين مركزي الشمس والقمر كل دقيقة.
 * - الخسوف: بعد القمر عن مركز ظل الأرض مقارنةً بنصف قطر الظل (مكبّراً ٢٪ للغلاف الجوي)؛ الخسوف شبه الظلي لا يُعدّ.
 * - لا يُعدّ إلا الجزء الذي يكون فيه الجرم فوق الأفق في موقع المستخدم.
 * لا تعتمد على أندرويد، فيمكن اختبارها على الحاسبة.
 */
public final class Eclipse {
    private Eclipse() {}

    public static final int SOLAR = 1, LUNAR = 2;

    /** حدث يُرى من الموقع. الأوقات بالمللي ثانية (UTC) */
    public static final class Event {
        public int kind;
        public boolean total;          // كلي في هذا الموقع
        public long start, max, end;   // الجزء المرئي فقط (فوق الأفق)
        public long globalStart, globalEnd; // بداية الحدث ونهايته دون اعتبار الأفق
        public double magnitude;       // نسبة القطر المحجوب (0..1+)
        public double obscuration;     // للكسوف: نسبة مساحة القرص المحجوبة
        public boolean risesOrSetsEclipsed; // يشرق أو يغرب منكسفاً/منخسفاً
    }

    private static final double D2R = Math.PI / 180, R2D = 180 / Math.PI;
    private static final double AU_ER = 149597870.7 / 6378.14; // الوحدة الفلكية بأنصاف أقطار الأرض
    private static final double K_MOON = 0.2725076;             // نصف قطر القمر / نصف قطر الأرض

    private static final double[][] LR = {
        {0,0,1,0,6288774.0,-20905355.0},
        {2,0,-1,0,1274027.0,-3699111.0},
        {2,0,0,0,658314.0,-2955968.0},
        {0,0,2,0,213618.0,-569925.0},
        {0,1,0,0,-185116.0,48888.0},
        {0,0,0,2,-114332.0,-3149.0},
        {2,0,-2,0,58793.0,246158.0},
        {2,-1,-1,0,57066.0,-152138.0},
        {2,0,1,0,53322.0,-170733.0},
        {2,-1,0,0,45758.0,-204586.0},
        {0,1,-1,0,-40923.0,-129620.0},
        {1,0,0,0,-34720.0,108743.0},
        {0,1,1,0,-30383.0,104755.0},
        {2,0,0,-2,15327.0,10321.0},
        {0,0,1,2,-12528.0,0.0},
        {0,0,1,-2,10980.0,79661.0},
        {4,0,-1,0,10675.0,-34782.0},
        {0,0,3,0,10034.0,-23210.0},
        {4,0,-2,0,8548.0,-21636.0},
        {2,1,-1,0,-7888.0,24208.0},
        {2,1,0,0,-6766.0,30824.0},
        {1,0,-1,0,-5163.0,-8379.0},
        {1,1,0,0,4987.0,-16675.0},
        {2,-1,1,0,4036.0,-12831.0},
        {2,0,2,0,3994.0,-10445.0},
        {4,0,0,0,3861.0,-11650.0},
        {2,0,-3,0,3665.0,14403.0},
        {0,1,-2,0,-2689.0,-7003.0},
        {2,0,-1,2,-2602.0,0.0},
        {2,-1,-2,0,2390.0,10056.0},
        {1,0,1,0,-2348.0,6322.0},
        {2,-2,0,0,2236.0,-9884.0},
        {0,1,2,0,-2120.0,5751.0},
        {0,2,0,0,-2069.0,0.0},
        {2,-2,-1,0,2048.0,-4950.0},
        {2,0,1,-2,-1773.0,4130.0},
        {2,0,0,2,-1595.0,0.0},
        {4,-1,-1,0,1215.0,-3958.0},
        {0,0,2,2,-1110.0,0.0},
        {3,0,-1,0,-892.0,3258.0},
        {2,1,1,0,-810.0,2616.0},
        {4,-1,-2,0,759.0,-1897.0},
        {0,2,-1,0,-713.0,-2117.0},
        {2,2,-1,0,-700.0,2354.0},
        {2,1,-2,0,691.0,0.0},
        {2,-1,0,-2,596.0,0.0},
        {4,0,1,0,549.0,-1423.0},
        {0,0,4,0,537.0,-1117.0},
        {4,-1,0,0,520.0,-1571.0},
        {1,0,-2,0,-487.0,-1739.0},
        {2,1,0,-2,-399.0,0.0},
        {0,0,2,-2,-381.0,-4421.0},
        {1,1,1,0,351.0,0.0},
        {3,0,-2,0,-340.0,0.0},
        {4,0,-3,0,330.0,0.0},
        {2,-1,2,0,327.0,0.0},
        {0,2,1,0,-323.0,1165.0},
        {1,1,-1,0,299.0,0.0},
        {2,0,3,0,294.0,0.0},
        {2,0,-1,-2,0.0,8752.0}};
    private static final double[][] B = {
        {0,0,0,1,5128122.0},
        {0,0,1,1,280602.0},
        {0,0,1,-1,277693.0},
        {2,0,0,-1,173237.0},
        {2,0,-1,1,55413.0},
        {2,0,-1,-1,46271.0},
        {2,0,0,1,32573.0},
        {0,0,2,1,17198.0},
        {2,0,1,-1,9266.0},
        {0,0,2,-1,8822.0},
        {2,-1,0,-1,8216.0},
        {2,0,-2,-1,4324.0},
        {2,0,1,1,4200.0},
        {2,1,0,-1,-3359.0},
        {2,-1,-1,1,2463.0},
        {2,-1,0,1,2211.0},
        {2,-1,-1,-1,2065.0},
        {0,1,-1,-1,-1870.0},
        {4,0,-1,-1,1828.0},
        {0,1,0,1,-1794.0},
        {0,0,0,3,-1749.0},
        {0,1,-1,1,-1565.0},
        {1,0,0,1,-1491.0},
        {0,1,1,1,-1475.0},
        {0,1,1,-1,-1410.0},
        {0,1,0,-1,-1344.0},
        {1,0,0,-1,-1335.0},
        {0,0,3,1,1107.0},
        {4,0,0,-1,1021.0},
        {4,0,-1,1,833.0},
        {0,0,1,-3,777.0},
        {4,0,-2,1,671.0},
        {2,0,0,-3,607.0},
        {2,0,2,-1,596.0},
        {2,-1,1,-1,491.0},
        {2,0,-2,1,-451.0},
        {0,0,3,-1,439.0},
        {2,0,2,1,422.0},
        {2,0,-3,-1,421.0},
        {2,1,-1,1,-366.0},
        {2,1,0,1,-351.0},
        {4,0,0,1,331.0},
        {2,-1,1,1,315.0},
        {2,-2,0,-1,302.0},
        {0,0,1,3,-283.0},
        {2,1,1,-1,-229.0},
        {1,1,0,-1,223.0},
        {1,1,0,1,223.0},
        {0,1,-2,-1,-220.0},
        {2,1,-1,-1,-220.0},
        {1,0,1,1,-185.0},
        {2,-1,-2,-1,181.0},
        {0,1,2,1,-177.0},
        {4,0,-2,-1,176.0},
        {4,-1,-1,-1,166.0},
        {1,0,1,-1,-164.0},
        {4,0,1,-1,132.0},
        {1,0,-1,-1,-119.0},
        {4,-1,0,-1,115.0},
        {2,-2,0,1,107.0}};

    static double norm(double d) { d %= 360; return d < 0 ? d + 360 : d; }

    static double jd(long ms) { return ms / 86400000.0 + 2440587.5; }

    /** الفرق TT−UT بالثواني (تقريب كافٍ للسنوات ٢٠٢٠–٢٠٥٠) */
    static double deltaT(double jdUT) {
        double y = 2000 + (jdUT - 2451545.0) / 365.25;
        return 69.2 + 0.25 * (y - 2025);
    }

    /** {خط الطول، خط العرض، المسافة بأنصاف أقطار الأرض} للقمر، والاعتدال الحقيقي للتاريخ */
    static double[] moon(double T, double dPsi) {
        double Lp = 218.3164477 + (481267.88123421 + (-0.0015786 + (1.0 / 538841.0 - T / 65194000.0) * T) * T) * T;
        double D = 297.8501921 + (445267.1114034 + (-0.0018819 + (1.0 / 545868.0 - T / 113065000.0) * T) * T) * T;
        double M = 357.5291092 + (35999.0502909 + (-0.0001536 + T / 24490000.0) * T) * T;
        double Mp = 134.9633964 + (477198.8675055 + (0.0087414 + (1.0 / 69699.9 + T / 14712000.0) * T) * T) * T;
        double F = 93.2720950 + (483202.0175233 + (-0.0036539 + (-1.0 / 3526000.0 + T / 863310000.0) * T) * T) * T;
        double A1 = (119.75 + 131.849 * T) * D2R, A2 = (53.09 + 479264.290 * T) * D2R, A3 = (313.45 + 481266.484 * T) * D2R;
        double E = 1 + (-0.002516 - 0.0000074 * T) * T, E2 = E * E;
        double[] arg = {norm(D) * D2R, norm(M) * D2R, norm(Mp) * D2R, norm(F) * D2R};
        double sl = 0, sr = 0, sb = 0;
        for (double[] r : LR) {
            double a = r[0] * arg[0] + r[1] * arg[1] + r[2] * arg[2] + r[3] * arg[3];
            double f = Math.abs(r[1]) == 1 ? E : Math.abs(r[1]) == 2 ? E2 : 1;
            sl += r[4] * f * Math.sin(a);
            sr += r[5] * f * Math.cos(a);
        }
        for (double[] r : B) {
            double a = r[0] * arg[0] + r[1] * arg[1] + r[2] * arg[2] + r[3] * arg[3];
            double f = Math.abs(r[1]) == 1 ? E : Math.abs(r[1]) == 2 ? E2 : 1;
            sb += r[4] * f * Math.sin(a);
        }
        double Lr = norm(Lp) * D2R, Fr = arg[3], Mpr = arg[2];
        sl += 3958 * Math.sin(A1) + 1962 * Math.sin(Lr - Fr) + 318 * Math.sin(A2);
        sb += -2235 * Math.sin(Lr) + 382 * Math.sin(A3) + 175 * Math.sin(A1 - Fr) + 175 * Math.sin(A1 + Fr)
                + 127 * Math.sin(Lr - Mpr) - 115 * Math.sin(Lr + Mpr);
        double lon = norm(Lp + sl / 1e6 + dPsi);
        double lat = sb / 1e6;
        double dist = (385000.56 + sr / 1000) / 6378.14;
        return new double[]{lon, lat, dist};
    }

    /** {خط الطول الظاهري، 0، المسافة بأنصاف أقطار الأرض} للشمس */
    static double[] sun(double T, double dPsi) {
        double L0 = 280.46646 + (36000.76983 + 0.0003032 * T) * T;
        double M = 357.52911 + (35999.05029 - 0.0001537 * T) * T;
        double e = 0.016708634 - (0.000042037 + 0.0000001267 * T) * T;
        double Mr = norm(M) * D2R;
        double C = (1.914602 - (0.004817 + 0.000014 * T) * T) * Math.sin(Mr) + (0.019993 - 0.000101 * T) * Math.sin(2 * Mr)
                + 0.000289 * Math.sin(3 * Mr);
        double tl = L0 + C, v = Mr + C * D2R;
        double R = 1.000001018 * (1 - e * e) / (1 + e * Math.cos(v));
        double lon = norm(tl - 0.00569 + dPsi); // الزيغ + التمايل
        return new double[]{lon, 0, R * AU_ER};
    }

    /** {التمايل في الطول بالدرجات، الميل الحقيقي بالراديان} */
    static double[] nutation(double T) {
        double om = (125.04452 - 1934.136261 * T) * D2R;
        double L = (280.4665 + 36000.7698 * T) * D2R, Lm = (218.3165 + 481267.8813 * T) * D2R;
        double dPsi = (-17.20 * Math.sin(om) - 1.32 * Math.sin(2 * L) - 0.23 * Math.sin(2 * Lm) + 0.21 * Math.sin(2 * om)) / 3600;
        double dEps = (9.20 * Math.cos(om) + 0.57 * Math.cos(2 * L) + 0.10 * Math.cos(2 * Lm) - 0.09 * Math.cos(2 * om)) / 3600;
        double eps0 = 23.4392911 - (46.8150 * T + 0.00059 * T * T - 0.001813 * T * T * T) / 3600;
        return new double[]{dPsi, (eps0 + dEps) * D2R};
    }

    /** متجه استوائي (x,y,z) من إحداثيات بروجية */
    static double[] vec(double lonDeg, double latDeg, double r, double eps) {
        double l = lonDeg * D2R, b = latDeg * D2R;
        double x = Math.cos(b) * Math.cos(l), y = Math.cos(b) * Math.sin(l), z = Math.sin(b);
        return new double[]{r * x, r * (y * Math.cos(eps) - z * Math.sin(eps)), r * (y * Math.sin(eps) + z * Math.cos(eps))};
    }

    /** وقت نجمي ظاهري في غرينتش بالراديان */
    static double gast(double jdUT, double dPsi, double eps) {
        double T = (jdUT - 2451545.0) / 36525;
        double g = 280.46061837 + 360.98564736629 * (jdUT - 2451545.0) + 0.000387933 * T * T - T * T * T / 38710000;
        return norm(g + dPsi * Math.cos(eps)) * D2R;
    }

    /** حالة لحظة واحدة: متجهات الشمس والقمر الطوبوغرافية والمركزية ومتجه الراصد */
    static final class Snap { double[] sunG, moonG, sunT, moonT, up; }

    static Snap snap(long ms, double latDeg, double lonDeg) {
        double jdu = jd(ms);
        double T = (jdu + deltaT(jdu) / 86400 - 2451545.0) / 36525;
        double[] nu = nutation(T);
        double[] m = moon(T, nu[0]), s = sun(T, nu[0]);
        Snap sn = new Snap();
        sn.moonG = vec(m[0], m[1], m[2], nu[1]);
        sn.sunG = vec(s[0], s[1], s[2], nu[1]);
        // الراصد على سطح الإهليلج الأرضي (Meeus الفصل ١١)
        double phi = latDeg * D2R, u = Math.atan(0.99664719 * Math.tan(phi));
        double rc = Math.cos(u), rs = 0.99664719 * Math.sin(u);
        double th = gast(jdu, nu[0], nu[1]) + lonDeg * D2R;
        double[] o = {rc * Math.cos(th), rc * Math.sin(th), rs};
        sn.moonT = sub(sn.moonG, o);
        sn.sunT = sub(sn.sunG, o);
        sn.up = new double[]{Math.cos(phi) * Math.cos(th), Math.cos(phi) * Math.sin(th), Math.sin(phi)};
        return sn;
    }

    static double[] sub(double[] a, double[] b) { return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }
    static double len(double[] a) { return Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]); }
    static double ang(double[] a, double[] b) {
        double c = (a[0] * b[0] + a[1] * b[1] + a[2] * b[2]) / (len(a) * len(b));
        return Math.acos(Math.max(-1, Math.min(1, c)));
    }
    /** الارتفاع عن الأفق بالدرجات */
    static double alt(double[] v, double[] up) { return 90 - ang(v, up) * R2D; }

    // ---------------------------------------------------------------- الكسوف
    /** {البعد بين المركزين، نصف قطر الشمس، نصف قطر القمر} بالراديان، كما يُرى من الموقع */
    static double[] solarGeom(Snap s) {
        double d = ang(s.sunT, s.moonT);
        double rs = 959.63 / 3600 * D2R * AU_ER / len(s.sunT);
        double rm = Math.asin(K_MOON / len(s.moonT));
        return new double[]{d, rs, rm};
    }

    /** نسبة مساحة قرص الشمس المحجوبة */
    static double obscuration(double d, double rs, double rm) {
        if (d >= rs + rm) return 0;
        if (d <= Math.abs(rm - rs)) return rm >= rs ? 1 : (rm * rm) / (rs * rs);
        double a = Math.acos((d * d + rs * rs - rm * rm) / (2 * d * rs));
        double b = Math.acos((d * d + rm * rm - rs * rs) / (2 * d * rm));
        double area = rs * rs * (a - Math.sin(2 * a) / 2) + rm * rm * (b - Math.sin(2 * b) / 2);
        return area / (Math.PI * rs * rs);
    }

    // ---------------------------------------------------------------- الخسوف
    /** {بعد القمر عن مركز الظل، نصف قطر الظل، نصف قطر القمر} بالراديان (من مركز الأرض) */
    static double[] lunarGeom(Snap s) {
        double[] anti = {-s.sunG[0], -s.sunG[1], -s.sunG[2]};
        double d = ang(anti, s.moonG);
        double pm = Math.asin(1 / len(s.moonG)), ps = Math.asin(1 / len(s.sunG));
        double ss = 959.63 / 3600 * D2R * AU_ER / len(s.sunG);
        double umbra = 1.02 * (0.998340 * pm - ss + ps);
        double rm = Math.asin(K_MOON / len(s.moonG));
        return new double[]{d, umbra, rm};
    }

    // ---------------------------------------------------------------- البحث
    /** فرق طول القمر عن الشمس (درجات) */
    static double elong(long ms) {
        double jdu = jd(ms);
        double T = (jdu + deltaT(jdu) / 86400 - 2451545.0) / 36525;
        return norm(moon(T, 0)[0] - sun(T, 0)[0]);
    }

    /** يجد لحظة وصول الاستطالة إلى target (0 اقتران، 180 مقابلة) قرب ms */
    static long refine(long a, long b, double target) {
        for (int i = 0; i < 40; i++) {
            long m = (a + b) / 2;
            double fa = norm(elong(a) - target + 180) - 180, fm = norm(elong(m) - target + 180) - 180;
            if ((fa < 0) == (fm < 0)) a = m; else b = m;
        }
        return (a + b) / 2;
    }

    /** كل الكسوفات والخسوفات المرئية من الموقع بين from و to */
    public static List<Event> find(double latDeg, double lonDeg, long from, long to) {
        List<Event> out = new ArrayList<>();
        long step = 12 * 3600_000L;
        double prev = elong(from);
        for (long t = from + step; t <= to + step; t += step) {
            double cur = elong(t);
            for (double target : new double[]{0, 180}) {
                double p = norm(prev - target + 180) - 180, c = norm(cur - target + 180) - 180;
                if (p < 0 && c >= 0 && c - p < 90) {
                    long syz = refine(t - step, t, target);
                    // تصفية سريعة: لا كسوف/خسوف إن كان القمر بعيداً عن العقدة
                    double jdu = jd(syz), T = (jdu + deltaT(jdu) / 86400 - 2451545.0) / 36525;
                    double beta = Math.abs(moon(T, 0)[1]);
                    if (beta > (target == 0 ? 1.65 : 1.15)) continue;
                    Event e = target == 0 ? solar(syz, latDeg, lonDeg) : lunar(syz, latDeg, lonDeg);
                    if (e != null && e.end >= from && e.start <= to) out.add(e);
                }
            }
            prev = cur;
        }
        return out;
    }

    static Event solar(long syz, double lat, double lon) {
        Event e = null;
        double best = 1e9;
        for (long t = syz - 6 * 3600_000L; t <= syz + 6 * 3600_000L; t += 60_000L) {
            Snap s = snap(t, lat, lon);
            double[] g = solarGeom(s);
            boolean in = g[0] < g[1] + g[2];
            if (in) {
                if (e == null) { e = new Event(); e.kind = SOLAR; e.globalStart = t; }
                e.globalEnd = t;
                double sa = alt(s.sunT, s.up) ;
                if (sa > -0.83) { // الشمس فوق الأفق (مع الانكسار ونصف القطر)
                    if (e.start == 0) e.start = t;
                    e.end = t;
                    double mag = (g[1] + g[2] - g[0]) / (2 * g[1]);
                    if (g[0] < best) { best = g[0]; e.max = t; e.magnitude = mag; e.obscuration = obscuration(g[0], g[1], g[2]); }
                    if (g[0] <= g[2] - g[1]) e.total = true;
                }
            }
        }
        if (e == null || e.start == 0) return null;
        e.risesOrSetsEclipsed = e.start > e.globalStart || e.end < e.globalEnd;
        return e;
    }

    static Event lunar(long syz, double lat, double lon) {
        Event e = null;
        double best = 1e9;
        for (long t = syz - 5 * 3600_000L; t <= syz + 5 * 3600_000L; t += 60_000L) {
            Snap s = snap(t, lat, lon);
            double[] g = lunarGeom(s);
            if (g[0] < g[1] + g[2]) { // خسوف جزئي ظلي على الأقل
                if (e == null) { e = new Event(); e.kind = LUNAR; e.globalStart = t; }
                e.globalEnd = t;
                double ma = alt(s.moonT, s.up);
                if (ma > -0.5) { // القمر فوق الأفق (تقريباً مع الانكسار)
                    if (e.start == 0) e.start = t;
                    e.end = t;
                    double mag = (g[1] + g[2] - g[0]) / (2 * g[2]);
                    if (g[0] < best) { best = g[0]; e.max = t; e.magnitude = mag; e.obscuration = Math.min(1, mag); }
                    if (g[0] <= g[1] - g[2]) e.total = true;
                }
            }
        }
        if (e == null || e.start == 0) return null;
        e.risesOrSetsEclipsed = e.start > e.globalStart || e.end < e.globalEnd;
        return e;
    }
}
