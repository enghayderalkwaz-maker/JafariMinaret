package iq.jafari.mathana;

import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * (للمشرف فقط) الجوامع المسجّلة: الاسم والمدينة والرقم وتاريخ التسجيل، مع البحث وحذف أي جامع
 * وكل بياناته (الإعلانات والختمة والسباق والشاشة).
 */
public class AdminMosquesActivity extends BaseScreen {

    static final class M { String code, name, city, manager = "", address = ""; long t; boolean race; }

    /** كل ما يُحفظ تحت رقم الجامع في القاعدة؛ /mosques آخرها */
    static final String[] PATHS = {"/ann/", "/annr/", "/mk/", "/race/", "/tv/", "/tvlive/", "/tvon/", "/mkeys/", "/mclaim/", "/verify/", "/minfo/", "/mosques/"};

    private volatile List<M> all;
    private volatile String err;
    private boolean loading;
    private String query = "";
    private LinearLayout list;

    @Override String screenTitle() { return "الجوامع المسجّلة"; }

    @Override void render() {
        if (!Admin.loggedIn(this)) {
            box.addView(Ui.text(this, "هذه الصفحة للمشرف فقط. سجّل دخول المشرف من «الختمة الجماعية» أولاً.", 15, false, Ui.INK));
            return;
        }
        if (all == null && err == null) {
            box.addView(Ui.text(this, "جارٍ تحميل الجوامع…", 15, false, Ui.MUTED));
            if (!loading) load();
            return;
        }
        if (err != null) {
            box.addView(Ui.text(this, "تعذّر التحميل: " + err, 15, false, Ui.RED));
            box.addView(Ui.primary(this, "إعادة المحاولة", v -> { err = null; refresh(); }));
            return;
        }
        box.addView(Ui.text(this, "عدد الجوامع المسجّلة: " + HomeUi.ar(String.valueOf(all.size()))
                + " — اضغط على أي جامع لعرض تفاصيله أو حذفه.", 14, true, Ui.INK));
        EditText e = new EditText(this);
        e.setHint("ابحث بالاسم أو المدينة أو الرقم…");
        e.setSingleLine(true);
        e.setText(query);
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { query = s.toString(); fill(); }
        });
        box.addView(e);
        list = Ui.vbox(this);
        box.addView(list);
        fill();
    }

    private void fill() {
        if (list == null || all == null) return;
        list.removeAllViews();
        String q = Ui.norm(query.trim());
        int shown = 0;
        for (M m : all) {
            if (!q.isEmpty() && !Ui.norm(m.name).contains(q) && !Ui.norm(m.city).contains(q) && !m.code.contains(q)
                    && !Ui.norm(m.manager).contains(q) && !Ui.norm(m.address).contains(q)) continue;
            if (++shown > 300) {
                list.addView(Ui.text(this, "تظهر أول ٣٠٠ نتيجة — اكتب في البحث لتضييقها.", 13, false, Ui.MUTED));
                break;
            }
            String sub = (!m.address.isEmpty() ? m.address : m.city.isEmpty() ? "بلا عنوان" : m.city) + " · رقم " + m.code
                    + (m.t > 0 ? " · سُجّل " + date(m.t) : "") + (m.race ? " · 🏆 مشارك في السباق" : "");
            list.addView(HomeUi.listRow(this, "dome", Ui.GREEN, m.name, sub, HomeUi.icon(this, "chev", Ui.MUTED, 18), v -> details(m)));
        }
        if (shown == 0) list.addView(Ui.text(this, "لا توجد نتائج.", 14, false, Ui.MUTED));
    }

    private static String date(long t) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale.US);
        return HomeUi.ar(f.format(new java.util.Date(t)));
    }

    private void details(M m) {
        String msg = "الاسم: " + m.name
                + "\nمسؤول الجامع: " + (m.manager.isEmpty() ? "— (لم يُكمل البيانات)" : m.manager)
                + "\nالعنوان: " + (m.address.isEmpty() ? "—" : m.address)
                + "\nمدينة الهاتف: " + (m.city.isEmpty() ? "—" : m.city)
                + "\nالرقم: " + m.code
                + (m.t > 0 ? "\nتاريخ التسجيل: " + date(m.t) : "")
                + "\nسباق الخير: " + (m.race ? "مشارك" : "غير مشارك");
        new android.app.AlertDialog.Builder(this).setTitle("🕌 " + m.name).setMessage(msg)
                .setNegativeButton("إغلاق", null)
                .setPositiveButton("🗑 حذف الجامع", (d, w) -> confirmDelete(m))
                .show();
    }

    private void confirmDelete(M m) {
        Ui.confirm(this, "سيُحذف «" + m.name + "» (رقم " + m.code + ") نهائياً مع كل بياناته: الإعلانات، والختمة، "
                + "ونتائج السباق، وبيانات الشاشة. ويتوقف عند مسؤوله ومتابعيه. لا يمكن التراجع.\n\nهل تريد الحذف؟", () -> delete(m));
    }

    private void delete(M m) {
        Toast.makeText(this, "جارٍ الحذف…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            boolean ok = true;
            for (String p : PATHS) {
                try { if (!Admin.deletePath(getApplicationContext(), p + m.code)) ok = false; }
                catch (Exception e) { ok = false; }
            }
            final boolean done = ok;
            runOnUiThread(() -> {
                if (done) {
                    List<M> n = new ArrayList<>(all);
                    n.remove(m);
                    all = n;
                    Toast.makeText(this, "حُذف «" + m.name + "» ✓", Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, "لم يكتمل الحذف — تأكد من نشر قواعد Firebase الأخيرة ثم أعد المحاولة.", Toast.LENGTH_LONG).show();
                    all = null;   // إعادة التحميل لعرض الحال الفعلية
                }
                refresh();
            });
        }).start();
    }

    private void load() {
        loading = true;
        new Thread(() -> {
            try {
                MosqueNews.Resp r = MosqueNews.http("GET", Counter.db(this) + "/mosques.json?auth=" + Admin.token(this), null);
                if (r.code != 200) throw new Exception("رمز " + r.code);
                List<M> l = new ArrayList<>();
                String body = r.body == null ? "" : r.body.trim();
                if (!body.isEmpty() && !"null".equals(body)) {
                    JSONObject o = new JSONObject(body);
                    for (Iterator<String> it = o.keys(); it.hasNext(); ) {
                        String k = it.next();
                        JSONObject x = o.optJSONObject(k);
                        if (x == null) continue;
                        M m = new M();
                        m.code = k;
                        m.name = x.optString("name", "—");
                        m.city = x.optString("city", "");
                        m.t = x.optLong("t", 0);
                        m.race = x.optBoolean("race", false);
                        l.add(m);
                    }
                }
                // البيانات الخاصة (المسؤول والعنوان): للمشرفين فقط
                try {
                    MosqueNews.Resp ri = MosqueNews.http("GET", Counter.db(this) + "/minfo.json?auth=" + Admin.token(this), null);
                    String bi = ri.body == null ? "" : ri.body.trim();
                    if (ri.code == 200 && !bi.isEmpty() && !"null".equals(bi)) {
                        JSONObject oi = new JSONObject(bi);
                        for (M m : l) {
                            JSONObject x = oi.optJSONObject(m.code);
                            if (x != null) { m.manager = x.optString("n"); m.address = x.optString("a"); }
                        }
                    }
                } catch (Exception ignored) { }
                l.sort((a, b) -> Long.compare(b.t, a.t));   // الأحدث أولاً
                all = l;
            } catch (Exception e) {
                err = e.getMessage() == null ? "خطأ في الاتصال" : e.getMessage();
            }
            runOnUiThread(() -> { loading = false; refresh(); });
        }).start();
    }
}
