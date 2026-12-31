package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/**
 * بيانات الجامع الخاصة: اسم مسؤول الجامع وعنوان الجامع. إلزامية، ولا يراها إلا المسؤول نفسه والمشرفون
 * (تُحفظ في /minfo/{رقم الجامع} بقواعد تمنع غيرهم من قراءتها).
 */
final class MosqueInfo {
    private MosqueInfo() { }

    static final class Info { String manager = "", address = ""; }

    private static String okKey(String code) { return "minfo_ok_" + code; }

    static boolean cachedOk(Context c, String code) {
        return c.getSharedPreferences("mnews", Context.MODE_PRIVATE).getBoolean(okKey(code), false);
    }

    private static void markOk(Context c, String code) {
        c.getSharedPreferences("mnews", Context.MODE_PRIVATE).edit().putBoolean(okKey(code), true).apply();
    }

    static String clean(String s, int max) {
        String t = s == null ? "" : s.replaceAll("[\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    /** يحفظ البيانات (مسؤول الجامع فقط يستطيع الكتابة) */
    static boolean save(Context c, String code, String manager, String address) {
        try {
            String body = new JSONObject().put("n", manager).put("a", address)
                    .put("t", new JSONObject().put(".sv", "timestamp")).toString();
            boolean ok = MosqueNews.http("PUT", MosqueNews.db(c) + "/minfo/" + code + ".json?auth=" + MosqueNews.token(c), body).code == 200;
            if (ok) markOk(c, code);
            return ok;
        } catch (Exception e) {
            return false;
        }
    }

    /** يقرأ بيانات جامعي من القاعدة، أو null إن لم تُحفظ بعد (أو تعذّر الاتصال: يُعاد null أيضاً ويُعلَم بـ err) */
    static Info fetch(Context c, String code, boolean[] err) {
        try {
            MosqueNews.Resp r = MosqueNews.http("GET", MosqueNews.db(c) + "/minfo/" + code + ".json?auth=" + MosqueNews.token(c), null);
            if (r.code != 200) { if (err != null) err[0] = true; return null; }
            String b = r.body == null ? "" : r.body.trim();
            if (b.isEmpty() || "null".equals(b)) return null;
            JSONObject j = new JSONObject(b);
            Info i = new Info();
            i.manager = j.optString("n");
            i.address = j.optString("a");
            if (i.manager.length() >= 3 && i.address.length() >= 3) markOk(c, code);
            return i;
        } catch (Exception e) {
            if (err != null) err[0] = true;
            return null;
        }
    }

    /** قبل النشر والتوثيق: إن لم تكتمل بيانات الجامع يُطلب إكمالها أولاً ثم يُتابَع */
    static void ensure(Activity a, Runnable then) {
        String code = MosqueNews.myCode(a);
        if (code.isEmpty() || cachedOk(a, code)) { then.run(); return; }
        Context app = a.getApplicationContext();
        new Thread(() -> {
            boolean[] err = {false};
            Info i = fetch(app, code, err);
            a.runOnUiThread(() -> {
                if (a.isFinishing()) return;
                if (i != null && cachedOk(app, code)) { then.run(); return; }
                if (err[0]) { Ui.info(a, "بيانات الجامع", "تعذّر الاتصال. تحقق من الإنترنت وحاول مرة أخرى."); return; }
                form(a, code, i, then);
            });
        }).start();
    }

    /** نموذج إكمال البيانات لجامع مسجّل مسبقاً */
    static void form(Activity a, String code, Info old, Runnable then) {
        LinearLayout box = Ui.vbox(a);
        int p = Ui.dp(a, 20);
        box.setPadding(p, Ui.dp(a, 8), p, 0);
        TextView note = Ui.text(a, "🔒 العنوان واسم المسؤول إلزاميان. هذه البيانات لا يطّلع عليها أحد غير مشرفي التطبيق، فلا تظهر للمصلّين ولا على الشاشة، وهي لإثبات معلومات التسجيل فقط.", 13, false, Ui.MUTED);
        box.addView(note);
        EditText mgr = field(a, "اسم مسؤول الجامع الكامل", old == null ? "" : old.manager);
        EditText adr = field(a, "عنوان الجامع (المحافظة، المدينة، المنطقة)", old == null ? "" : old.address);
        box.addView(mgr);
        box.addView(adr);
        AlertDialog d = new AlertDialog.Builder(a).setTitle("🕌 بيانات الجامع").setView(box)
                .setPositiveButton("حفظ", null).setNegativeButton("إلغاء", null).create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String m = clean(mgr.getText().toString(), 60), ad = clean(adr.getText().toString(), 120);
            String bad = check(m, ad);
            if (bad != null) { Ui.info(a, "بيانات الجامع", bad); return; }
            Context app = a.getApplicationContext();
            new Thread(() -> {
                boolean ok = save(app, code, m, ad);
                a.runOnUiThread(() -> {
                    if (a.isFinishing()) return;
                    if (!ok) { Ui.info(a, "بيانات الجامع", "تعذّر الحفظ. تحقق من الإنترنت وحاول مرة أخرى."); return; }
                    d.dismiss();
                    if (then != null) then.run();
                });
            }).start();
        }));
        d.show();
    }

    /** رسالة الخطأ، أو null إن كانت البيانات مقبولة */
    static String check(String manager, String address) {
        if (manager.length() < 3) return "اكتب اسم مسؤول الجامع.";
        if (address.length() < 5) return "اكتب عنوان الجامع: المحافظة والمدينة والمنطقة.";
        return null;
    }

    static EditText field(Context c, String hint, String val) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setSingleLine(false);
        e.setMaxLines(3);
        if (val != null) e.setText(val);
        return e;
    }
}
