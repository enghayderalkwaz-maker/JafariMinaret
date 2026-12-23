package iq.jafari.mathana;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import iq.jafari.mathana.core.Defaults;
import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Models.HEvent;
import iq.jafari.mathana.core.Models.Program;
import iq.jafari.mathana.core.Planner;
import iq.jafari.mathana.core.PrayerCalc;

/** حفظ واسترجاع الإعدادات كملف JSON داخل ذاكرة التطبيق */
public final class Store {
    private static Config cfg;
    private Store() {}

    public static synchronized Config get(Context c) {
        if (cfg == null) cfg = load(c.getApplicationContext());
        return cfg;
    }

    public static Planner planner(Context c) { return new Planner(get(c), ZoneId.systemDefault()); }

    /** حفظ ثم إعادة جدولة المنبّه القادم */
    public static synchronized void save(Context c) {
        Context app = c.getApplicationContext();
        try {
            File f = new File(app.getFilesDir(), "config.json");
            File tmp = new File(app.getFilesDir(), "config.json.tmp");
            try (OutputStream o = new FileOutputStream(tmp)) {
                o.write(toJson(get(app)).toString(1).getBytes(StandardCharsets.UTF_8));
            }
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
        } catch (Exception e) {
            e.printStackTrace();
        }
        Scheduler.scheduleNext(app);
    }

    private static Config load(Context c) {
        File f = new File(c.getFilesDir(), "config.json");
        if (f.exists()) {
            try (InputStream in = new FileInputStream(f)) {
                return fromJson(new JSONObject(readAll(in)));
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        return Defaults.create();
    }

    public static String readAll(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[8192]; int n;
        while ((n = in.read(b)) > 0) bo.write(b, 0, n);
        return new String(bo.toByteArray(), StandardCharsets.UTF_8);
    }

    /** استبدال الإعدادات بالكامل (استيراد نسخة احتياطية) مع الإبقاء على مكتبة الصوتيات الحالية */
    public static synchronized void replace(Context c, Config n, boolean keepLibrary) {
        Config old = get(c);
        if (keepLibrary) n.library = old.library;
        cfg = n;
        save(c);
    }

    // ---------------------------------------------------------------- حالة التشغيل
    public static SharedPreferences state(Context c) {
        return c.getApplicationContext().getSharedPreferences("state", Context.MODE_PRIVATE);
    }

    public static Set<String> played(Context c) {
        return new HashSet<>(state(c).getStringSet("played", new HashSet<>()));
    }

    public static synchronized void markPlayed(Context c, String key) {
        Set<String> s = played(c);
        s.add(key);
        // تقليم المفاتيح القديمة (تحتوي التاريخ بصيغة yyyy-mm-dd)
        LocalDate limit = LocalDate.now().minusDays(3);
        Iterator<String> it = s.iterator();
        while (it.hasNext()) {
            String k = it.next();
            int i = k.indexOf(':', 2);
            try {
                String ds = k.startsWith("A:") ? k.substring(2, 12) : k.substring(i + 1, i + 11);
                if (LocalDate.parse(ds).isBefore(limit)) it.remove();
            } catch (Exception e) { it.remove(); }
        }
        state(c).edit().putStringSet("played", s).apply();
    }

    // ---------------------------------------------------------------- JSON
    public static JSONObject toJson(Config c) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("v", 1);
        o.put("city", c.city); o.put("lat", c.lat); o.put("lng", c.lng);
        o.put("method", c.method);
        o.put("fajrAngle", c.fajrAngle); o.put("ishaAngle", c.ishaAngle); o.put("maghribAngle", c.maghribAngle);
        o.put("ishaMinutes", c.ishaMinutes); o.put("maghribByAngle", c.maghribByAngle); o.put("maghribMinutes", c.maghribMinutes);
        o.put("jafariMidnight", c.jafariMidnight); o.put("asrFactor", c.asrFactor);
        JSONArray off = new JSONArray(), on = new JSONArray(), au = new JSONArray();
        for (int k = 0; k < PrayerCalc.COUNT; k++) {
            off.put(c.offsets[k]); on.put(c.adhanOn[k]); au.put(c.adhanAudio[k] == null ? "" : c.adhanAudio[k]);
        }
        o.put("offsets", off); o.put("adhanOn", on); o.put("adhanAudio", au);
        o.put("hijriOffset", c.hijriOffset);
        JSONObject ov = new JSONObject();
        for (Map.Entry<LocalDate, Integer> e : c.hijriOverrides.entrySet()) ov.put(e.getKey().toString(), e.getValue());
        o.put("hijriOverrides", ov);
        o.put("guardMin", c.guardMin); o.put("volume", c.volume);
        o.put("setVolume", c.setVolume); o.put("alarmStream", c.alarmStream); o.put("use24h", c.use24h);

        JSONArray ps = new JSONArray();
        for (Program p : c.programs) ps.put(programToJson(p));
        o.put("programs", ps);
        JSONArray es = new JSONArray();
        for (HEvent e : c.events) {
            JSONObject j = new JSONObject();
            j.put("m", e.month); j.put("d", e.day); j.put("t", e.title); j.put("type", e.type); j.put("on", e.enabled);
            es.put(j);
        }
        o.put("events", es);
        JSONArray ls = new JSONArray();
        for (AudioItem a : c.library) {
            JSONObject j = new JSONObject();
            j.put("id", a.id); j.put("title", a.title); j.put("cat", a.category); j.put("file", a.file); j.put("dur", a.durationMs);
            j.put("ref", a.ref == null ? "" : a.ref);
            if (a.src != null && !a.src.isEmpty()) j.put("src", a.src);
            ls.put(j);
        }
        o.put("library", ls);
        o.put("hijriUrl", c.hijriUrl);
        JSONArray mm = new JSONArray(); for (String k : c.manualMonths) mm.put(k); o.put("manualMonths", mm);
        JSONObject sm = new JSONObject(); for (Map.Entry<String, String> e : c.syncedMonths.entrySet()) sm.put(e.getKey(), e.getValue());
        o.put("syncedMonths", sm);
        return o;
    }

    public static Config fromJson(JSONObject o) throws JSONException {
        Config c = new Config();
        c.city = o.optString("city", c.city);
        c.lat = o.optDouble("lat", c.lat); c.lng = o.optDouble("lng", c.lng);
        c.method = o.optInt("method", 0);
        c.fajrAngle = o.optDouble("fajrAngle", 16); c.ishaAngle = o.optDouble("ishaAngle", 14);
        c.ishaMinutes = o.optInt("ishaMinutes", 0); c.maghribByAngle = o.optBoolean("maghribByAngle", true);
        c.maghribMinutes = o.optInt("maghribMinutes", 0); c.jafariMidnight = o.optBoolean("jafariMidnight", true);
        c.asrFactor = o.optInt("asrFactor", 1);
        c.maghribAngle = o.optDouble("maghribAngle", 4);
        JSONArray off = o.optJSONArray("offsets"), on = o.optJSONArray("adhanOn"), au = o.optJSONArray("adhanAudio");
        for (int k = 0; k < PrayerCalc.COUNT; k++) {
            if (off != null && k < off.length()) c.offsets[k] = off.optInt(k);
            if (on != null && k < on.length()) c.adhanOn[k] = on.optBoolean(k);
            if (au != null && k < au.length()) { String s = au.optString(k, ""); c.adhanAudio[k] = s.isEmpty() ? null : s; }
        }
        c.hijriOffset = o.optInt("hijriOffset", 0);
        JSONObject ov = o.optJSONObject("hijriOverrides");
        if (ov != null) {
            Iterator<String> it = ov.keys();
            while (it.hasNext()) { String k = it.next(); c.hijriOverrides.put(LocalDate.parse(k), ov.getInt(k)); }
        }
        c.guardMin = o.optInt("guardMin", 2); c.volume = o.optInt("volume", 85);
        c.setVolume = o.optBoolean("setVolume", true); c.alarmStream = o.optBoolean("alarmStream", false);
        c.use24h = o.optBoolean("use24h", false);

        JSONArray ps = o.optJSONArray("programs");
        if (ps != null) for (int i = 0; i < ps.length(); i++) c.programs.add(programFromJson(ps.getJSONObject(i)));
        JSONArray es = o.optJSONArray("events");
        if (es != null) {
            for (int i = 0; i < es.length(); i++) {
                JSONObject j = es.getJSONObject(i);
                HEvent e = new HEvent(j.getInt("m"), j.getInt("d"), j.optInt("type", 3), j.optString("t"));
                e.enabled = j.optBoolean("on", true);
                c.events.add(e);
            }
        } else c.events = Defaults.events();
        JSONArray ls = o.optJSONArray("library");
        if (ls != null) for (int i = 0; i < ls.length(); i++) {
            JSONObject j = ls.getJSONObject(i);
            AudioItem a = new AudioItem();
            a.id = j.getString("id"); a.title = j.optString("title"); a.category = j.optInt("cat");
            a.file = j.optString("file"); a.durationMs = j.optLong("dur"); a.ref = j.optString("ref", "");
            a.src = j.optString("src", "");
            c.library.add(a);
        }
        c.hijriUrl = o.optString("hijriUrl", "");
        JSONArray mm = o.optJSONArray("manualMonths");
        if (mm != null) for (int i = 0; i < mm.length(); i++) c.manualMonths.add(mm.getString(i));
        JSONObject sm = o.optJSONObject("syncedMonths");
        if (sm != null) { Iterator<String> it = sm.keys(); while (it.hasNext()) { String k = it.next(); c.syncedMonths.put(k, sm.optString(k, "")); } }
        return c;
    }

    public static JSONObject programToJson(Program p) throws JSONException {
        JSONObject j = new JSONObject();
        j.put("id", p.id); j.put("title", p.title); j.put("on", p.enabled);
        JSONArray a = new JSONArray(); for (String s : p.audio) a.put(s); j.put("audio", a);
        j.put("anchor", p.anchor); j.put("prayer", p.prayer); j.put("offset", p.offsetMin);
        j.put("fixed", p.fixedMin); j.put("endMargin", p.endMargin); j.put("repeat", p.repeat);
        j.put("weekdays", p.weekdays);
        JSONArray hd = new JSONArray(); for (Integer x : p.hijriDays) hd.put(x); j.put("hdays", hd);
        j.put("hMonth", p.hMonth); j.put("hDay", p.hDay); j.put("eventType", p.eventType);
        j.put("months", p.monthsMask); j.put("night", p.nightOf); j.put("conflict", p.conflict); j.put("maxMin", p.maxMin);
        if (p.fromDay != 0) j.put("from", p.fromDay);
        if (p.untilDay != 0) j.put("until", p.untilDay);
        if (!p.khatma.isEmpty()) j.put("khatma", p.khatma);
        return j;
    }

    public static Program programFromJson(JSONObject j) throws JSONException {
        Program p = new Program();
        p.id = j.optString("id", p.id); p.title = j.optString("title"); p.enabled = j.optBoolean("on", true);
        JSONArray a = j.optJSONArray("audio");
        if (a != null) for (int i = 0; i < a.length(); i++) p.audio.add(a.getString(i));
        p.anchor = j.optInt("anchor", 1); p.prayer = j.optInt("prayer", 0); p.offsetMin = j.optInt("offset", 0);
        p.fixedMin = j.optInt("fixed", 240); p.endMargin = j.optInt("endMargin", 2); p.repeat = j.optInt("repeat", 0);
        p.weekdays = j.optInt("weekdays", 0);
        JSONArray hd = j.optJSONArray("hdays");
        if (hd != null) for (int i = 0; i < hd.length(); i++) p.hijriDays.add(hd.getInt(i));
        p.hMonth = j.optInt("hMonth", 1); p.hDay = j.optInt("hDay", 1); p.eventType = j.optInt("eventType", 0);
        p.monthsMask = j.optInt("months", 0); p.nightOf = j.optBoolean("night", false);
        p.conflict = j.optInt("conflict", 0); p.maxMin = j.optInt("maxMin", 0);
        p.fromDay = j.optLong("from", 0); p.untilDay = j.optLong("until", 0);
        p.khatma = j.optString("khatma", "");
        return p;
    }
}
