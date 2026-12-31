package iq.jafari.mathana;

import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * (للمشرفين) طلبات توثيق أرقام مسؤولي الجوامع، ورقم واتساب هذا المشرف الذي تصله الطلبات.
 * أول مشرف يؤكد أو يرفض يُعتمد قراره، ومن يأتي بعده يُبلَّغ بأن الطلب حُسم.
 */
public class AdminVerifyActivity extends BaseScreen {

    static final class R { String code, name, phone, admin, rq, st, byn, manager = "", address = ""; long t; }

    private volatile List<R> list;
    private volatile String err, myN = "", myName = "";
    private boolean loading;

    @Override String screenTitle() { return "طلبات توثيق الجوامع"; }

    @Override protected void onResume() { super.onResume(); list = null; refresh(); }

    @Override void render() {
        if (!Admin.loggedIn(this)) {
            box.addView(Ui.text(this, "هذه الصفحة للمشرفين فقط.", 15, false, Ui.INK));
            return;
        }
        // رقم واتساب هذا المشرف
        LinearLayout me = Ui.card(this);
        me.addView(Ui.text(this, "📱 رقمك لاستقبال طلبات التوثيق", 15, true, Ui.INK));
        me.addView(Ui.text(this, myN.isEmpty() ? "لم تُضف رقماً بعد — لن تصلك طلبات بالواتساب، لكن تستطيع تأكيد الطلبات هنا."
                : "الرقم: " + myN + (myName.isEmpty() ? "" : " — الاسم الظاهر للمسؤولين: " + myName), 13, false, Ui.MUTED));
        me.addView(Ui.button(this, myN.isEmpty() ? "إضافة رقم الواتساب" : "تعديل الرقم", v -> editMine()));
        box.addView(me);

        if (list == null && err == null) {
            box.addView(Ui.text(this, "جارٍ تحميل الطلبات…", 15, false, Ui.MUTED));
            if (!loading) load();
            return;
        }
        if (err != null) {
            box.addView(Ui.text(this, "تعذّر التحميل: " + err, 15, false, Ui.RED));
            box.addView(Ui.primary(this, "إعادة المحاولة", v -> { err = null; refresh(); }));
            return;
        }
        int pend = 0;
        for (R r : list) if (Verify.PEND.equals(r.st)) pend++;
        box.addView(HomeUi.sectionTitle(this, "بانتظار القرار (" + HomeUi.ar(String.valueOf(pend)) + ")"));
        if (pend == 0) box.addView(Ui.text(this, "لا توجد طلبات معلّقة.", 14, false, Ui.MUTED));
        for (R r : list) if (Verify.PEND.equals(r.st)) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, "🕌 " + r.name + " (" + r.code + ")", 15, true, Ui.INK));
            c.addView(Ui.text(this, "المسؤول: " + (r.manager.isEmpty() ? "—" : r.manager) + "\nالعنوان: " + (r.address.isEmpty() ? "—" : r.address)
                    + "\nرقم المسؤول: " + r.phone + "\nرمز الطلب: " + r.rq + " — أُرسل إلى: " + r.admin, 13, false, Ui.MUTED));
            c.addView(Ui.text(this, "قارن رقم المرسل في الواتساب ورمز الطلب بما هنا قبل التأكيد.", 12, false, Ui.MUTED));
            LinearLayout row = Ui.hbox(this);
            row.addView(Ui.primary(this, "✓ تأكيد", v -> decide(r, true)), Ui.weight(1));
            row.addView(Ui.button(this, "✗ رفض", v -> decide(r, false)), Ui.weight(1));
            c.addView(row);
            box.addView(c);
        }
        box.addView(HomeUi.sectionTitle(this, "المحسومة"));
        int done = 0;
        for (R r : list) if (!Verify.PEND.equals(r.st)) {
            if (++done > 100) break;
            box.addView(HomeUi.listRow(this, "phone", Verify.OK.equals(r.st) ? Ui.GREEN : Ui.RED, (Verify.OK.equals(r.st) ? "✓ " : "✗ ") + r.name + " (" + r.code + ")",
                    r.phone + (r.byn.isEmpty() ? "" : " · بقرار " + r.byn), null, null));
        }
        if (done == 0) box.addView(Ui.text(this, "لا شيء بعد.", 14, false, Ui.MUTED));
    }

    private void editMine() {
        LinearLayout f = Ui.vbox(this);
        int p = Ui.dp(this, 20);
        f.setPadding(p, Ui.dp(this, 8), p, 0);
        EditText n = new EditText(this);
        n.setHint("أدخل رقم الهاتف");
        n.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        EditText nm = new EditText(this);
        nm.setHint("اسمك الظاهر للمسؤولين (مثال: المشرف حيدر)");
        nm.setText(myName);
        f.addView(n);
        f.addView(nm);
        new AlertDialog.Builder(this).setTitle("رقمك لطلبات التوثيق").setView(f)
                .setPositiveButton("حفظ", (d, w) -> {
                    String ph = Verify.normalize(n.getText().toString());
                    if (ph == null) { Ui.info(this, "الرقم", "الرقم غير صحيح."); return; }
                    String name = nm.getText().toString().trim();
                    if (name.length() > 40) name = name.substring(0, 40);
                    final String fname = name;
                    new Thread(() -> {
                        boolean ok;
                        try {
                            JSONObject j = new JSONObject().put("n", ph).put("name", fname);
                            ok = MosqueNews.http("PUT", Counter.db(this) + "/adminwa/" + Admin.uid(this) + ".json?auth=" + Admin.token(this), j.toString()).code == 200;
                        } catch (Exception e) { ok = false; }
                        boolean fok = ok;
                        runOnUiThread(() -> {
                            Toast.makeText(this, fok ? "حُفظ ✓" : "تعذّر الحفظ — تأكد من نشر قواعد Firebase الأخيرة.", Toast.LENGTH_LONG).show();
                            list = null;
                            refresh();
                        });
                    }).start();
                })
                .setNegativeButton("إلغاء", null).show();
    }

    private void decide(R r, boolean ok) {
        Ui.confirm(this, (ok ? "تأكيد" : "رفض") + " توثيق «" + r.name + "» بالرقم " + r.phone + "؟", () -> new Thread(() -> {
            boolean done;
            try { done = Verify.decide(getApplicationContext(), r.code, ok, myName); } catch (Exception e) { done = false; }
            boolean fd = done;
            runOnUiThread(() -> {
                Toast.makeText(this, fd ? (ok ? "أُكّد التوثيق ✓" : "رُفض الطلب")
                        : "سبق أن حسم مشرف آخر هذا الطلب، أو تعذّر الاتصال.", Toast.LENGTH_LONG).show();
                list = null;
                refresh();
            });
        }).start());
    }

    private void load() {
        loading = true;
        new Thread(() -> {
            try {
                String db = Counter.db(this), tok = Admin.token(this);
                JSONObject mine = json(MosqueNews.http("GET", db + "/adminwa/" + Admin.uid(this) + ".json", null));
                myN = mine.optString("n");
                myName = mine.optString("name");
                JSONObject v = json(MosqueNews.http("GET", db + "/verify.json?auth=" + tok, null));
                JSONObject ms = v.length() == 0 ? new JSONObject() : json(MosqueNews.http("GET", db + "/mosques.json?auth=" + tok, null));
                JSONObject mi;
                try { mi = v.length() == 0 ? new JSONObject() : json(MosqueNews.http("GET", db + "/minfo.json?auth=" + tok, null)); }
                catch (Exception e) { mi = new JSONObject(); }   // قبل نشر قواعد /minfo
                List<R> l = new ArrayList<>();
                for (Iterator<String> it = v.keys(); it.hasNext(); ) {
                    String k = it.next();
                    JSONObject x = v.optJSONObject(k);
                    if (x == null) continue;
                    R r = new R();
                    r.code = k;
                    JSONObject m = ms.optJSONObject(k);
                    r.name = m == null ? "(جامع محذوف)" : m.optString("name", "—");
                    r.phone = x.optString("p");
                    JSONObject inf = mi.optJSONObject(k);
                    if (inf != null) { r.manager = inf.optString("n"); r.address = inf.optString("a"); }
                    r.admin = x.optString("a");
                    r.rq = x.optString("rq");
                    r.st = x.optString("st");
                    r.byn = x.optString("byn");
                    r.t = x.optLong("t");
                    l.add(r);
                }
                l.sort((a, b) -> Long.compare(b.t, a.t));
                list = l;
            } catch (Exception e) {
                err = e.getMessage() == null ? "خطأ في الاتصال" : e.getMessage();
            }
            runOnUiThread(() -> { loading = false; refresh(); });
        }).start();
    }

    private static JSONObject json(MosqueNews.Resp r) throws Exception {
        if (r.code != 200) throw new Exception("رمز " + r.code);
        String b = r.body == null ? "" : r.body.trim();
        return b.isEmpty() || "null".equals(b) ? new JSONObject() : new JSONObject(b);
    }
}
