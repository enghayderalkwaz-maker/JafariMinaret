package iq.jafari.mathana.core;

import iq.jafari.mathana.core.Models.Config;

import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;

/**
 * تطبيق بدايات الأشهر القادمة من الإنترنت (ملف hijri.json) على التقويم.
 * الأشهر المعدّلة يدوياً لا تُمس، والتعديل اليدوي له الأولوية دائماً.
 */
public final class HijriSync {
    private HijriSync() {}

    /** @param months مفتاح "1448-09" ← "2027-02-09". @return عدد الأشهر التي تغيّرت */
    public static int apply(Config c, Map<String, String> months) {
        int changed = 0;
        for (Map.Entry<String, String> e : new TreeMap<>(months).entrySet()) {
            String k = e.getKey();
            if (c.manualMonths.contains(k)) continue;
            if (e.getValue().equals(c.syncedMonths.get(k))) continue;
            try {
                String[] p = k.split("-");
                int y = Integer.parseInt(p[0].trim()), m = Integer.parseInt(p[1].trim());
                LocalDate d = LocalDate.parse(e.getValue().trim());
                if (m < 1 || m > 12) continue;
                if (Hijri.setMonthStart(c.hijriOverrides, c.hijriOffset, y, m, d)) {
                    c.syncedMonths.put(k, e.getValue().trim());
                    changed++;
                }
            } catch (Exception ignored) {
                // سطر غير صالح في الملف — يُتجاهل
            }
        }
        return changed;
    }

    /** إلغاء التعديل اليدوي لشهر وإرجاعه للمزامنة/الحساب */
    public static void clearManual(Config c, int y, int m) {
        String k = Hijri.key(y, m);
        c.manualMonths.remove(k);
        c.syncedMonths.remove(k);
        LocalDate first = c.hijri().firstDay(y, m);
        c.hijriOverrides.keySet().removeIf(d -> Math.abs(java.time.temporal.ChronoUnit.DAYS.between(d, first)) <= 3);
    }

    public static void clearAll(Config c) {
        c.hijriOverrides.clear();
        c.manualMonths.clear();
        c.syncedMonths.clear();
    }
}
