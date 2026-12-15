package iq.jafari.mathana.core;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** حساب اتجاه القبلة والمراقد، والمسافات، وأيام تعامد الشمس على الكعبة (Java خالص) */
public final class Qibla {
    private Qibla() {}

    public static final double KAABA_LAT = 21.422487, KAABA_LNG = 39.826206;

    /** هدف تشير إليه البوصلة: الاسم، الوصف، الإحداثيات، ومعرّف الزيارة في مكتبة الأدعية */
    public static final class Target {
        public final String name, sub, ziyara;
        public final double lat, lng;
        Target(String name, String sub, double lat, double lng, String ziyara) {
            this.name = name; this.sub = sub; this.lat = lat; this.lng = lng; this.ziyara = ziyara;
        }
    }

    public static final Target KAABA = new Target("الكعبة المشرفة", "القبلة", KAABA_LAT, KAABA_LNG, "");

    public static final Target[] SHRINES = {
            new Target("كربلاء المقدسة", "الإمام الحسين وأبو الفضل العباس (ع)", 32.6160, 44.0324, "G54"),
            new Target("النجف الأشرف", "أمير المؤمنين (ع)", 31.9960, 44.3143, "G51"),
            new Target("الكاظمية المقدسة", "الإمامان الكاظم والجواد (ع)", 33.3801, 44.3381, "G67"),
            new Target("سامراء", "الإمامان الهادي والعسكري (ع)", 34.1987, 43.8740, "AL1"),
            new Target("مشهد المقدسة", "الإمام الرضا (ع)", 36.2880, 59.6157, "G68"),
            new Target("المدينة المنورة", "النبي (ص) وأئمة البقيع (ع)", 24.4672, 39.6111, ""),
    };

    /** الاتجاه بالدرجات من الشمال الحقيقي باتجاه عقارب الساعة (الدائرة العظمى) */
    public static double bearing(double lat1, double lng1, double lat2, double lng2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2), dl = Math.toRadians(lng2 - lng1);
        double x = Math.sin(dl) * Math.cos(p2);
        double y = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
        double b = Math.toDegrees(Math.atan2(x, y));
        return (b + 360) % 360;
    }

    /** المسافة بالكيلومتر */
    public static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 6371.0 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /** أصغر فرق زاوي بين اتجاهين (-180..180) */
    public static double diff(double a, double b) {
        double d = (a - b) % 360;
        if (d > 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }

    /**
     * لحظتا تعامد الشمس على الكعبة في سنة ميلادية: عند الظهر الشمسي في مكة
     * في اليوم الذي يساوي فيه ميلُ الشمس خطَّ عرض الكعبة (مرة في الصعود ومرة في النزول).
     */
    public static List<Instant> sunOverKaaba(int year) {
        List<Instant> out = new ArrayList<>();
        LocalDate d = LocalDate.of(year, 4, 1);
        double prev = Double.NaN;
        LocalDate prevDay = null;
        double prevNoon = 0;
        for (int i = 0; i < 160; i++, d = d.plusDays(1)) {
            double jd0 = PrayerCalc.julian(d.getYear(), d.getMonthValue(), d.getDayOfMonth());
            double eqt = PrayerCalc.sunPosition(jd0 + 0.4)[1];
            double noonUt = 12 - eqt - KAABA_LNG / 15.0;          // ساعات بالتوقيت العالمي
            double decl = PrayerCalc.sunPosition(jd0 + noonUt / 24.0)[0];
            double v = decl - KAABA_LAT;
            if (!Double.isNaN(prev) && Math.signum(v) != Math.signum(prev)) {
                // اختر اليوم الأقرب إلى التعامد
                boolean takePrev = Math.abs(prev) < Math.abs(v);
                LocalDate day = takePrev ? prevDay : d;
                double noon = takePrev ? prevNoon : noonUt;
                long ms = Math.round(noon * 3600_000.0);
                out.add(day.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().plusMillis(ms));
            }
            prev = v; prevDay = d; prevNoon = noonUt;
        }
        return out;
    }

    /** أقرب تعامدين قادمين بعد لحظة معيّنة */
    public static List<Instant> nextSunOverKaaba(Instant after) {
        int y = after.atZone(java.time.ZoneOffset.UTC).getYear();
        List<Instant> all = new ArrayList<>(sunOverKaaba(y));
        all.addAll(sunOverKaaba(y + 1));
        List<Instant> r = new ArrayList<>();
        for (Instant t : all) if (t.isAfter(after) && r.size() < 2) r.add(t);
        return r;
    }
}
