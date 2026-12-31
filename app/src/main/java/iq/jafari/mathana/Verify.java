package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * توثيق رقم هاتف مسؤول الجامع بالواتساب:
 * المسؤول يكتب رقمه ويرسل رسالة واتساب جاهزة إلى أحد المشرفين (الكلفة عليه، والواتساب مجاني)،
 * فيظهر الطلب لكل المشرفين في «طلبات التوثيق»، وأول مشرف يؤكد أو يرفض يُعتمد قراره (تفرضه قواعد Firebase).
 * الرقم لا يقرؤه إلا المسؤول نفسه والمشرفون.
 */
final class Verify {
    private Verify() { }

    static final String PEND = "p", OK = "ok", NO = "no";

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("verify", Context.MODE_PRIVATE); }

    static String cached(Context c, String code) { return sp(c).getString("st_" + code, ""); }

    static String cachedPhone(Context c) { return sp(c).getString("phone", ""); }

    /** حالة الطلب من الخادم (ويُحفظ آخرها) — null عند تعذّر الاتصال */
    static JSONObject fetch(Context c, String code) {
        try {
            MosqueNews.Resp r = MosqueNews.http("GET", Counter.db(c) + "/verify/" + code + ".json?auth=" + MosqueNews.token(c), null);
            if (r.code != 200) return null;
            String b = r.body == null ? "" : r.body.trim();
            JSONObject j = b.isEmpty() || "null".equals(b) ? new JSONObject() : new JSONObject(b);
            sp(c).edit().putString("st_" + code, j.optString("st", "")).apply();
            return j;
        } catch (Exception e) {
            return null;
        }
    }

    /** أرقام واتساب المشرفين: {uid, رقم, اسم} */
    static List<String[]> admins(Context c) throws Exception {
        List<String[]> out = new ArrayList<>();
        MosqueNews.Resp r = MosqueNews.http("GET", Counter.db(c) + "/adminwa.json", null);
        if (r.code != 200 || r.body == null || r.body.trim().equals("null")) return out;
        JSONObject o = new JSONObject(r.body);
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            JSONObject x = o.optJSONObject(k);
            if (x != null && !x.optString("n").isEmpty()) out.add(new String[]{k, x.optString("n"), x.optString("name")});
        }
        return out;
    }

    /** رقم عراقي أو دولي بصيغة +9647xxxxxxxxx، أو null إن لم يكن صالحاً */
    static String normalize(String in) {
        if (in == null) return null;
        StringBuilder d = new StringBuilder();
        for (char ch : in.toCharArray()) {
            if (ch >= '0' && ch <= '9') d.append(ch);
            else if (ch >= '\u0660' && ch <= '\u0669') d.append((char) ('0' + ch - '\u0660'));   // أرقام عربية
            else if (ch >= '\u06F0' && ch <= '\u06F9') d.append((char) ('0' + ch - '\u06F0'));
        }
        String s = d.toString();
        if (s.startsWith("00")) s = s.substring(2);
        else if (s.length() == 11 && s.startsWith("07")) s = "964" + s.substring(1);   // 07xxxxxxxxx
        else if (s.length() == 10 && s.startsWith("7")) s = "964" + s;                 // 7xxxxxxxxx
        if (s.length() < 8 || s.length() > 15) return null;
        if (s.startsWith("964") && s.length() != 13) return null;                       // العراق: 964 + 10 أرقام
        return "+" + s;
    }

    /**
     * يسجّل الطلب ويفتح الواتساب برسالة جاهزة إلى أحد المشرفين.
     * يُستدعى في خيط خلفي، ويعيد نية فتح الواتساب أو يرمي استثناء برسالة للمستخدم.
     */
    static Intent submit(Context c, String phone) throws Exception {
        String code = MosqueNews.myCode(c);
        if (code.isEmpty()) throw new Exception("سجّل جامعك أولاً.");
        List<String[]> ad = admins(c);
        if (ad.isEmpty()) throw new Exception("لا يوجد مشرف متاح لاستقبال طلبات التوثيق الآن. حاول لاحقاً.");
        String[] a = ad.get(new java.security.SecureRandom().nextInt(ad.size()));
        String rq = rnd(4);
        JSONObject j = new JSONObject().put("p", phone).put("st", PEND).put("t", new JSONObject().put(".sv", "timestamp"))
                .put("a", a[2].isEmpty() ? "مشرف" : cut(a[2], 40)).put("rq", rq);
        MosqueNews.Resp r = MosqueNews.http("PUT", Counter.db(c) + "/verify/" + code + ".json?auth=" + MosqueNews.token(c), j.toString());
        if (r.code != 200) throw new Exception("تعذّر تسجيل الطلب (" + r.code + "). تأكد من الإنترنت.");
        sp(c).edit().putString("st_" + code, PEND).putString("phone", phone).apply();
        String name = MosqueNews.cachedName(c, code);
        String msg = "طلب توثيق جامع في تطبيق «المئذنة الجعفرية»\n"
                + "الجامع: " + name + "\n"
                + "رقم الجامع: " + code + "\n"
                + "رقم هاتف المسؤول: " + phone + "\n"
                + "رمز الطلب: " + rq;
        String to = a[1].replaceAll("[^0-9]", "");
        return new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + to + "?text=" + Uri.encode(msg)));
    }

    /** قرار المشرف: يُقبل فقط إن كان الطلب ما زال معلّقاً (أول قرار هو المعتمد) */
    static boolean decide(Context c, String code, boolean ok, String adminName) throws Exception {
        JSONObject j = new JSONObject().put("st", ok ? OK : NO).put("by", Admin.uid(c))
                .put("byn", cut(adminName == null || adminName.isEmpty() ? "مشرف" : adminName, 40))
                .put("at", new JSONObject().put(".sv", "timestamp"));
        MosqueNews.Resp r = MosqueNews.http("PATCH", Counter.db(c) + "/verify/" + code + ".json?auth=" + Admin.token(c), j.toString());
        return r.code == 200;
    }

    /**
     * قبل الإعلانات ومشاركة السباق: إن لم يكن رقم المسؤول موثّقاً تظهر رسالة تدعوه للتوثيق.
     */
    static void gate(Activity a, Runnable proceed) {
        MosqueInfo.ensure(a, () -> gate2(a, proceed));   // بيانات الجامع (المسؤول والعنوان) أولاً
    }

    private static void gate2(Activity a, Runnable proceed) {
        String code = MosqueNews.myCode(a);
        if (code.isEmpty() || OK.equals(cached(a, code))) { proceed.run(); return; }
        Context app = a.getApplicationContext();
        new Thread(() -> {
            JSONObject j = fetch(app, code);
            String st = j == null ? cached(app, code) : j.optString("st", "");
            a.runOnUiThread(() -> {
                if (a.isFinishing()) return;
                if (OK.equals(st)) { proceed.run(); return; }
                String msg = PEND.equals(st)
                        ? "طلب توثيق رقم هاتفك قيد المراجعة عند المشرفين. يمكنك النشر بعد تأكيده."
                        : "قبل نشر الإعلانات والمشاركة في سباق الخير، وثّق رقم هاتفك مسؤولاً عن الجامع برسالة واتساب واحدة.";
                new AlertDialog.Builder(a).setTitle("📱 توثيق رقم الهاتف").setMessage(msg)
                        .setPositiveButton(PEND.equals(st) ? "عرض الحالة" : "توثيق الآن", (d, w) -> a.startActivity(new Intent(a, VerifyActivity.class)))
                        .setNegativeButton("لاحقاً", null).show();
            });
        }).start();
    }

    static String label(String st) {
        if (OK.equals(st)) return "✓ موثّق";
        if (PEND.equals(st)) return "⏳ بانتظار تأكيد المشرف";
        if (NO.equals(st)) return "✗ رُفض الطلب";
        return "غير موثّق";
    }

    private static String rnd(int n) {
        String a = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        java.security.SecureRandom r = new java.security.SecureRandom();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(a.charAt(r.nextInt(a.length())));
        return b.toString();
    }

    private static String cut(String s, int n) { return s.length() <= n ? s : s.substring(0, n); }
}
