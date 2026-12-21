package iq.jafari.mathana;

import android.content.Context;
import android.content.Intent;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;

import iq.jafari.mathana.core.Hijri;

/**
 * إعلان بداية الشهر الهجري لكل المستخدمين:
 * المشرف يثبّت أول الشهر من هاتفه بعد صدور بيان مكتب السيد السيستاني (دام ظله)،
 * فيُحفظ في القاعدة (/hijri) وتلتقطه كل الهواتف خلال ساعتين تقريباً أو فور فتح التطبيق، مع إشعار.
 */
final class HijriLive {
    private HijriLive() { }

    /** بدايات الأشهر المعلنة: "1448-09" ← "2027-02-09" (فارغة إن تعذّر الاتصال) */
    static Map<String, String> fetch(Context c) {
        Map<String, String> m = new TreeMap<>();
        String db = Counter.db(c);
        if (db.isEmpty()) return m;
        try {
            String s = Net.get(db + "/hijri.json").trim();
            if (s.isEmpty() || "null".equals(s)) return m;
            JSONObject j = new JSONObject(s);
            Iterator<String> it = j.keys();
            while (it.hasNext()) { String k = it.next(); String v = j.optString(k, "").trim(); if (!v.isEmpty()) m.put(k, v); }
        } catch (Exception ignored) { }
        return m;
    }

    /** المشرف: تثبيت أول الشهر (y,m) في اليوم d لجميع المستخدمين. @return null عند النجاح أو رسالة خطأ */
    static String announce(Context c, int y, int m, LocalDate d) {
        try {
            HttpURLConnection con = (HttpURLConnection) new URL(Counter.db(c) + "/hijri/" + Hijri.key(y, m) + ".json?auth=" + Admin.token(c)).openConnection();
            con.setRequestMethod("PUT");
            con.setConnectTimeout(15000);
            con.setReadTimeout(20000);
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream o = con.getOutputStream()) { o.write(JSONObject.quote(d.toString()).getBytes(StandardCharsets.UTF_8)); }
            int code = con.getResponseCode();
            con.disconnect();
            if (code == 200) return null;
            return code == 401 || code == 403 ? "رفضت القاعدة الكتابة. تأكد أن قواعد Firebase محدّثة (مسار hijri) وأن الحساب مشرف." : "خطأ " + code;
        } catch (Exception e) {
            return "notadmin".equals(e.getMessage()) ? "سجّل دخول المشرف أولاً." : "تعذّر الاتصال. تحقق من الإنترنت.";
        }
    }

    /**
     * فحص خفيف (من المهمة الدورية): إن تغيّر ما في القاعدة تُحدَّث بدايات الأشهر ويظهر إشعار بآخر إعلان.
     */
    static boolean check(Context c) {
        Map<String, String> live = fetch(c);
        if (live.isEmpty()) return false;
        String sig = live.toString();
        String old = Store.state(c).getString("hijriLive", "");
        if (sig.equals(old)) return false;
        Net.syncHijri(c);
        Store.state(c).edit().putString("hijriLive", sig).apply();
        if (old.isEmpty()) return true; // أول فحص بعد التثبيت: بلا إشعار
        // إشعار بأحدث شهر لم يمضِ بعد
        String lastK = null;
        LocalDate lastD = null;
        for (Map.Entry<String, String> e : live.entrySet()) {
            try {
                LocalDate d = LocalDate.parse(e.getValue());
                if (!d.isBefore(LocalDate.now().minusDays(1)) && (lastD == null || d.isAfter(lastD))) { lastD = d; lastK = e.getKey(); }
            } catch (Exception ignored) { }
        }
        if (lastK == null || old.contains(lastK + "=" + live.get(lastK))) return true;
        try {
            int m = Integer.parseInt(lastK.split("-")[1]);
            String when = lastD.equals(LocalDate.now()) ? "اليوم" : lastD.equals(LocalDate.now().plusDays(1)) ? "غداً" : Ui.weekday(lastD.getDayOfWeek());
            Notify.post(c, 520, "🌙 بداية شهر " + Hijri.fullName(m),
                    when + " " + Ui.gdate(lastD) + " هو أول شهر " + Hijri.fullName(m) + " حسب إعلان مكتب سماحة السيد السيستاني (دام ظله). تحدّث التقويم تلقائياً.",
                    new Intent(c, MainActivity.class), false);
        } catch (Exception ignored) { }
        return true;
    }
}
