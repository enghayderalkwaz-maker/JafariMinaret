package iq.jafari.mathana;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Models.Program;
import iq.jafari.mathana.core.PrayerCalc;

/** نعي وفاتحة: بيانات النعي، ونصّه، وبرامج إذاعته المؤقتة من المكبّر */
final class Naei {
    String id = iq.jafari.mathana.core.Models.newId();
    boolean female = false;
    String name = "", place = "", when = "بعد صلاة المغرب";
    int days = 3;
    long start = LocalDate.now().toEpochDay();
    String audio = "";            // معرّف الملف الصوتي في المكتبة
    boolean onTv = true, afterDhuhr = false, afterMaghrib = true;
    List<String> programs = new ArrayList<>();

    static final String[] DAYS = {"", "يوماً واحداً", "يومين", "ثلاثة أيام", "أربعة أيام", "خمسة أيام", "ستة أيام", "سبعة أيام"};

    long until() { return start + Math.max(1, days) - 1; }
    boolean activeOn(LocalDate d) { long e = d.toEpochDay(); return e >= start && e <= until(); }
    boolean ended() { return LocalDate.now().toEpochDay() > until(); }

    String title() { return (female ? "المرحومة " : "المرحوم ") + name; }
    String daysText() { return days >= 1 && days < DAYS.length ? DAYS[days] : days + " أيام"; }

    /** نص النعي الكامل (للصورة والمشاركة) */
    String fullText() {
        StringBuilder b = new StringBuilder();
        b.append(female ? "انتقلت إلى رحمة الله تعالى" : "انتقل إلى رحمة الله تعالى").append('\n');
        b.append(title()).append("\n\n");
        b.append("تُقام الفاتحة على ").append(female ? "روحها" : "روحه");
        if (!place.isEmpty()) b.append(" في ").append(place);
        b.append('\n').append("لمدة ").append(daysText());
        if (!when.isEmpty()) b.append(' ').append(when);
        b.append("\n\nرحم الله من قرأ سورة الفاتحة");
        return b.toString();
    }

    /** سطران مختصران لشاشة الجامع */
    String tvText() {
        return title() + "\nالفاتحة " + (place.isEmpty() ? "" : "في " + place + " ") + when;
    }

    // ---------------------------------------------------------------- التخزين
    JSONObject toJson() throws Exception {
        JSONObject j = new JSONObject();
        j.put("id", id); j.put("f", female); j.put("name", name); j.put("place", place); j.put("when", when);
        j.put("days", days); j.put("start", start); j.put("audio", audio); j.put("tv", onTv);
        j.put("dh", afterDhuhr); j.put("mg", afterMaghrib);
        JSONArray a = new JSONArray(); for (String s : programs) a.put(s); j.put("progs", a);
        return j;
    }

    static Naei fromJson(JSONObject j) {
        Naei n = new Naei();
        n.id = j.optString("id", n.id); n.female = j.optBoolean("f"); n.name = j.optString("name"); n.place = j.optString("place");
        n.when = j.optString("when"); n.days = j.optInt("days", 3); n.start = j.optLong("start", n.start);
        n.audio = j.optString("audio"); n.onTv = j.optBoolean("tv", true);
        n.afterDhuhr = j.optBoolean("dh"); n.afterMaghrib = j.optBoolean("mg", true);
        JSONArray a = j.optJSONArray("progs");
        if (a != null) for (int i = 0; i < a.length(); i++) n.programs.add(a.optString(i));
        return n;
    }

    static List<Naei> all(Context c) {
        List<Naei> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(Store.state(c).getString("naei", "[]"));
            for (int i = 0; i < a.length(); i++) l.add(fromJson(a.getJSONObject(i)));
        } catch (Exception ignored) { }
        return l;
    }

    static void saveAll(Context c, List<Naei> l) {
        try {
            JSONArray a = new JSONArray();
            for (Naei n : l) a.put(n.toJson());
            Store.state(c).edit().putString("naei", a.toString()).apply();
        } catch (Exception ignored) { }
        // يصل النعي لصفحة شاشة الجامع في متصفح التلفاز إن كان الربط اللاسلكي مفعّلاً
        Context app = c.getApplicationContext();
        new Thread(() -> TvLink.autoPublish(app)).start();
    }

    /** النعي المعروض على الشاشة اليوم */
    static List<Naei> forTv(Context c, LocalDate d) {
        List<Naei> r = new ArrayList<>();
        for (Naei n : all(c)) if (n.onTv && n.activeOn(d)) r.add(n);
        return r;
    }

    // ---------------------------------------------------------------- النشر والحذف
    /** ينشئ برامج الإذاعة المؤقتة (تنتهي وحدها بانتهاء أيام الفاتحة) ثم يحفظ */
    static void publish(Context ctx, Naei n) {
        Config c = Store.get(ctx);
        removePrograms(c, n);
        if (!n.audio.isEmpty() && c.audio(n.audio) != null) {
            if (n.afterDhuhr) n.programs.add(addProgram(c, n, PrayerCalc.DHUHR));
            if (n.afterMaghrib) n.programs.add(addProgram(c, n, PrayerCalc.MAGHRIB));
        }
        Store.save(ctx);
        List<Naei> l = all(ctx);
        boolean found = false;
        for (int i = 0; i < l.size(); i++) if (l.get(i).id.equals(n.id)) { l.set(i, n); found = true; }
        if (!found) l.add(0, n);
        saveAll(ctx, l);
        Scheduler.scheduleNext(ctx);
    }

    private static String addProgram(Config c, Naei n, int prayer) {
        Program p = new Program();
        p.title = "نعي: " + n.title() + " — بعد أذان " + PrayerCalc.NAMES[prayer];
        p.audio.add(n.audio);
        p.anchor = Program.RELATIVE;
        p.prayer = prayer;
        p.offsetMin = 1;                 // بعد الأذان؛ وإن تداخل معه يُؤخَّر حتى ينتهي
        p.conflict = Program.DELAY;
        p.repeat = Program.DAILY;
        p.fromDay = n.start;
        p.untilDay = n.until();
        c.programs.add(p);
        return p.id;
    }

    private static void removePrograms(Config c, Naei n) {
        for (String id : n.programs) {
            Program p = c.program(id);
            if (p != null) c.programs.remove(p);
        }
        n.programs.clear();
    }

    /** حذف النعي وبرامجه وملفه الصوتي المسجّل */
    static void delete(Context ctx, Naei n) {
        Config c = Store.get(ctx);
        removePrograms(c, n);
        AudioItem a = c.audio(n.audio);
        if (a != null && a.title.startsWith("نعي ")) {
            c.library.remove(a);
            try { new File(a.file).delete(); } catch (Exception ignored) { }
        }
        Store.save(ctx);
        List<Naei> l = all(ctx);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id.equals(n.id)) l.remove(i);
        saveAll(ctx, l);
        Scheduler.scheduleNext(ctx);
    }

    /** تنظيف: حذف ما انتهى منذ أكثر من أسبوع */
    static void cleanup(Context ctx) {
        long cut = LocalDate.now().toEpochDay() - 7;
        for (Naei n : all(ctx)) if (n.until() < cut) delete(ctx, n);
    }
}
