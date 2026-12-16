package iq.jafari.mathana.core;

import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Models.HEvent;
import iq.jafari.mathana.core.Models.Program;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * يحوّل الإعدادات إلى جدول زمني فعلي: أذانات + برامج، مع حلّ التعارض بحيث لا يتداخل أي برنامج مع الأذان.
 */
public final class Planner {
    public static final int ADHAN = 0, PROGRAM = 1;
    public static final long DEFAULT_ADHAN_MS = 4 * 60_000L;

    public static final class Slot implements Comparable<Slot> {
        public long start, stopAt, durMs;
        public int kind;
        public String key, title, note = "";
        public List<String> audio = new ArrayList<>();
        public boolean skipped;
        public int prayer = -1;
        @Override public int compareTo(Slot o) {
            if (start != o.start) return Long.compare(start, o.start);
            return Integer.compare(kind, o.kind); // الأذان أولاً عند التساوي
        }
        public long end() { return stopAt > 0 ? stopAt : start + durMs; }
    }

    private final Config c;
    private final ZoneId zone;
    private final Hijri hijri;
    private final Map<LocalDate, int[]> timesCache = new HashMap<>();
    private final Map<LocalDate, List<Slot>> adhanCache = new HashMap<>();

    public Planner(Config c, ZoneId zone) {
        this.c = c; this.zone = zone; this.hijri = c.hijri();
    }

    public Hijri hijri() { return hijri; }

    /** أوقات اليوم بالدقائق: تُحذف الثواني دون إضافة دقيقة احتياط (كالتقاويم المطبوعة)، ثم يُضاف تعديل المستخدم */
    public int[] dayTimes(LocalDate d) {
        int[] cached = timesCache.get(d);
        if (cached != null) return cached;
        double tz = zone.getRules().getOffset(d.atStartOfDay(zone).toInstant().plusSeconds(12 * 3600)).getTotalSeconds() / 3600.0;
        double[] raw = PrayerCalc.compute(d, c.lat, c.lng, tz, c.calcMethod(), c.asrFactor == 2 ? 2 : 1);
        int[] r = new int[PrayerCalc.COUNT];
        for (int k = 0; k < r.length; k++) {
            int v = (int) Math.floor(raw[k] + 1e-9);
            r[k] = v + c.offsets[k];
        }
        timesCache.put(d, r);
        return r;
    }

    public long at(LocalDate d, int minutes) {
        return d.atStartOfDay(zone).plusMinutes(minutes).toInstant().toEpochMilli();
    }

    public long durationMs(List<String> ids) {
        long t = 0;
        for (String id : ids) {
            AudioItem a = c.audio(id);
            if (a != null) t += a.durationMs;
        }
        return t;
    }

    /** الأذانات المفعّلة التي لها ملف صوتي */
    public List<Slot> adhans(LocalDate d) {
        List<Slot> cached = adhanCache.get(d);
        if (cached != null) return cached;
        int[] tm = dayTimes(d);
        List<Slot> l = new ArrayList<>();
        for (int p : PrayerCalc.ADHAN_PRAYERS) {
            if (!c.adhanOn[p]) continue;
            AudioItem a = c.audio(c.adhanAudio[p]);
            if (a == null) continue;
            Slot s = new Slot();
            s.kind = ADHAN; s.prayer = p;
            s.start = at(d, tm[p]);
            s.durMs = a.durationMs > 0 ? a.durationMs : DEFAULT_ADHAN_MS;
            s.audio.add(a.id);
            s.title = "أذان " + PrayerCalc.NAMES[p];
            s.key = "A:" + d + ":" + p;
            l.add(s);
        }
        adhanCache.put(d, l);
        return l;
    }

    public boolean matches(Program p, LocalDate d) {
        long ed = d.toEpochDay();
        if (p.fromDay != 0 && ed < p.fromDay) return false;
        if (p.untilDay != 0 && ed > p.untilDay) return false;
        Hijri.HDate h = hijri.of(p.nightOf ? d.plusDays(1) : d);
        if (p.monthsMask != 0 && (p.monthsMask & (1 << (h.m - 1))) == 0) return false;
        switch (p.repeat) {
            case Program.DAILY: return true;
            case Program.WEEKLY: {
                int wd = d.getDayOfWeek().getValue() % 7; // الأحد = 0
                return (p.weekdays & (1 << wd)) != 0;
            }
            case Program.HMONTHLY:
                for (Integer x : p.hijriDays) if (x != null && hijri.dayMatches(x, h)) return true;
                return false;
            case Program.HYEARLY:
                return h.m == p.hMonth && hijri.dayMatches(p.hDay, h);
            case Program.EVENTS:
                for (HEvent e : c.events)
                    if (e.enabled && e.month == h.m && hijri.dayMatches(e.day, h)
                            && (p.eventType == 0 || e.type == p.eventType)) return true;
                return false;
        }
        return false;
    }

    /** حساب موعد برنامج في يوم معيّن مع حلّ التعارض مع الأذان. null إن لم يكن البرنامج لهذا اليوم. */
    /** رقم جزء/حزب اليوم في الختمة الدوّارة (يبدأ من 1) */
    public static int khatmaPart(Program p, LocalDate d) {
        int n = p.khatma.startsWith("H") ? 60 : 30;
        long i = d.toEpochDay() - p.fromDay;
        return (int) (((i % n) + n) % n) + 1;
    }

    /** ملف جزء اليوم إن كان منزَّلاً (وإلا null) */
    public AudioItem khatmaAudio(Program p, LocalDate d) {
        String r = p.khatma + ":" + khatmaPart(p, d);
        for (AudioItem a : c.library) if (r.equals(a.ref)) return a;
        return null;
    }

    public Slot programSlot(Program p, LocalDate d) {
        if (!matches(p, d)) return null;
        int[] tm = dayTimes(d);
        List<String> audio = p.audio;
        String missingNote = null;
        if (!p.khatma.isEmpty()) {
            AudioItem ka = khatmaAudio(p, d);
            audio = new ArrayList<>();
            if (ka != null) audio.add(ka.id);
            else missingNote = (p.khatma.startsWith("H") ? "الحزب " : "الجزء ") + khatmaPart(p, d) + " غير منزَّل";
        }
        long dur = durationMs(audio);
        if (dur <= 0) dur = 60_000L;
        if (p.maxMin > 0) dur = Math.min(dur, p.maxMin * 60_000L);
        long s;
        switch (p.anchor) {
            case Program.FIXED: s = at(d, p.fixedMin); break;
            case Program.END_BEFORE: s = at(d, tm[p.prayer]) - p.endMargin * 60_000L - dur; break;
            default: s = at(d, tm[p.prayer]) + p.offsetMin * 60_000L;
        }
        long stop = p.maxMin > 0 ? s + dur : 0;
        String note = "";
        boolean skipped = false;

        List<Slot> near = new ArrayList<>();
        near.addAll(adhans(d.minusDays(1)));
        near.addAll(adhans(d));
        near.addAll(adhans(d.plusDays(1)));
        Collections.sort(near);
        long g = c.guardMin * 60_000L;

        for (int iter = 0; iter < 6 && !skipped; iter++) {
            long e = stop > 0 ? stop : s + dur;
            Slot hit = null;
            for (Slot a : near) {
                if (s < a.start + a.durMs + g && e > a.start - g) { hit = a; break; }
            }
            if (hit == null) break;
            switch (p.conflict) {
                case Program.TRIM:
                    if (s < hit.start - g - 60_000L) {
                        stop = hit.start - g;
                        note = "يتوقف قبل " + hit.title + " بـ " + c.guardMin + " د";
                    } else {
                        s = hit.start + hit.durMs + g; stop = p.maxMin > 0 ? s + dur : 0;
                        note = "أُخّر إلى ما بعد " + hit.title;
                    }
                    break;
                case Program.EARLIER:
                    s = hit.start - g - dur; stop = p.maxMin > 0 ? s + dur : 0;
                    note = "قُدّم لينتهي قبل " + hit.title;
                    break;
                case Program.DELAY:
                    s = hit.start + hit.durMs + g; stop = p.maxMin > 0 ? s + dur : 0;
                    note = "أُخّر إلى ما بعد " + hit.title;
                    break;
                default:
                    skipped = true;
                    note = "أُلغي اليوم لتعارضه مع " + hit.title;
            }
        }
        Slot sl = new Slot();
        sl.kind = PROGRAM;
        sl.start = s; sl.stopAt = stop; sl.durMs = dur;
        sl.audio.addAll(audio);
        sl.title = p.khatma.isEmpty() ? p.title : p.title + " — " + (p.khatma.startsWith("H") ? "الحزب " : "الجزء ") + khatmaPart(p, d);
        sl.note = missingNote != null ? missingNote : note;
        sl.skipped = skipped || missingNote != null;
        sl.key = "P:" + p.id + ":" + d;
        return sl;
    }

    /** كل ما يخص يوماً ميلادياً (قد تقع بعض البرامج بعد منتصف الليل) */
    public List<Slot> day(LocalDate d, boolean includeSkipped) {
        List<Slot> l = new ArrayList<>(adhans(d));
        for (Program p : c.programs) {
            if (!p.enabled || (p.audio.isEmpty() && p.khatma.isEmpty())) continue;
            Slot s = programSlot(p, d);
            if (s != null && (includeSkipped || !s.skipped)) l.add(s);
        }
        Collections.sort(l);
        return l;
    }

    public List<Slot> range(long from, long to) {
        LocalDate a = Instant.ofEpochMilli(from).atZone(zone).toLocalDate().minusDays(1);
        LocalDate b = Instant.ofEpochMilli(to).atZone(zone).toLocalDate().plusDays(1);
        List<Slot> l = new ArrayList<>();
        for (LocalDate d = a; !d.isAfter(b); d = d.plusDays(1))
            for (Slot s : day(d, false)) if (s.start >= from && s.start <= to) l.add(s);
        Collections.sort(l);
        return l;
    }

    public Slot next(long now, Set<String> played) {
        for (Slot s : range(now + 1, now + 4L * 86_400_000L))
            if (played == null || !played.contains(s.key)) return s;
        return null;
    }

    public long nextAdhanAfter(long t) {
        for (Slot s : range(t, t + 2L * 86_400_000L)) if (s.kind == ADHAN) return s.start;
        return Long.MAX_VALUE;
    }

    public List<HEvent> eventsOn(LocalDate g) {
        Hijri.HDate h = hijri.of(g);
        List<HEvent> l = new ArrayList<>();
        for (HEvent e : c.events) if (e.enabled && e.month == h.m && hijri.dayMatches(e.day, h)) l.add(e);
        return l;
    }
}
