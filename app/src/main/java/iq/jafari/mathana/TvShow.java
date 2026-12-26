package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;

import org.json.JSONObject;

/**
 * ما يظهر على شاشة الجامع: يختار المسؤول كل صفحة أو عنصر (المواقيت، الآية، الختمة، النعي…) إظهاراً أو إخفاءً.
 * يُحفظ في هاتف المسؤول ويُرسل مع بيانات الشاشة (show)، فتتبعه الشاشات المربوطة وصفحة المتصفح.
 */
final class TvShow {
    private TvShow() { }

    /** المفتاح، والاسم الظاهر */
    static final String[][] ITEMS = {
            {"times", "🕌 مواقيت الصلاة (أعمدة الأوقات والإقامة)"},
            {"ayah", "📖 الآية القرآنية تحت الساعة"},
            {"ticker", "📢 شريط الإعلان أسفل الشاشة"},
            {"qr", "🔳 رمز QR لتنزيل التطبيق ومتابعة الجامع"},
            {"kh", "📗 ختمة الجامع المشتركة"},
            {"naei", "🖤 النعي والفاتحة"},
            {"cards", "🎙 دعوات المجالس"},
            {"race", "🏆 سباق الخير بين الجوامع"},
            {"honor", "🥇 تكريم الجامع الأول"}};

    static boolean local(Context c, String k) { return Store.state(c).getBoolean("tvs_" + k, true); }

    /** للشاشة: الجهاز المربوط يتبع اختيار المسؤول المنشور، وغيره يتبع إعداده هو */
    static boolean on(Context c, JSONObject linked, String k) {
        if (!TvLink.linked(c).isEmpty()) {
            JSONObject s = linked == null ? null : linked.optJSONObject("show");
            return s == null || s.optBoolean(k, true);
        }
        return local(c, k);
    }

    static JSONObject json(Context c) throws Exception {
        JSONObject j = new JSONObject();
        for (String[] it : ITEMS) j.put(it[0], local(c, it[0]));
        return j;
    }

    static int count(Context c) {
        int n = 0;
        for (String[] it : ITEMS) if (local(c, it[0])) n++;
        return n;
    }

    static String summary(Context c) {
        return "🖥 صفحات العرض على الشاشة: " + HomeUi.ar(String.valueOf(count(c))) + " من " + HomeUi.ar(String.valueOf(ITEMS.length)) + " ظاهرة";
    }

    /** نافذة اختيار بعلامات ✓، وتُرسل التعديلات للشاشات بعد الحفظ */
    static void dialog(Activity a, Runnable done) {
        String[] names = new String[ITEMS.length];
        boolean[] on = new boolean[ITEMS.length];
        for (int i = 0; i < ITEMS.length; i++) { names[i] = ITEMS[i][1]; on[i] = local(a, ITEMS[i][0]); }
        new AlertDialog.Builder(a).setTitle("ما يظهر على شاشة الجامع")
                .setMultiChoiceItems(names, on, (d, w, v) -> on[w] = v)
                .setPositiveButton("حفظ", (d, w) -> {
                    android.content.SharedPreferences.Editor e = Store.state(a).edit();
                    for (int i = 0; i < ITEMS.length; i++) e.putBoolean("tvs_" + ITEMS[i][0], on[i]);
                    e.apply();
                    Context app = a.getApplicationContext();
                    new Thread(() -> TvLink.autoPublish(app)).start();
                    android.widget.Toast.makeText(a, "حُفظ — تتحدث الشاشات خلال دقائق", android.widget.Toast.LENGTH_SHORT).show();
                    if (done != null) done.run();
                })
                .setNegativeButton("إلغاء", (d, w) -> { if (done != null) done.run(); })
                .show();
    }
}
