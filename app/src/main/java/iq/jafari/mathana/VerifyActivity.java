package iq.jafari.mathana;

import android.content.Intent;
import android.graphics.Color;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONObject;

/** توثيق رقم هاتف مسؤول الجامع برسالة واتساب إلى المشرفين */
public class VerifyActivity extends BaseScreen {

    private volatile JSONObject st;
    private volatile boolean loading, busy;
    private String typed;
    /** بعد التوثيق: تظهر خانة الرقم الجديد بعد الضغط على «استبدال رقم الهاتف» فقط */
    private boolean changing;

    @Override String screenTitle() { return "توثيق رقم الهاتف"; }

    @Override protected void onResume() { super.onResume(); st = null; refresh(); }

    @Override void render() {
        String code = MosqueNews.myCode(this);
        if (code.isEmpty()) {
            box.addView(Ui.text(this, "هذه الصفحة لمسؤول جامع مسجّل. سجّل جامعك أولاً من «جامعي».", 15, false, Ui.INK));
            return;
        }
        LinearLayout intro = noteCard();
        intro.addView(Ui.text(this, "لماذا التوثيق؟", 16, true, Color.parseColor("#5C4410")));
        intro.addView(Ui.text(this, "يربط رقم هاتفك بالجامع حتى يُعرف مسؤوله الحقيقي، ويمنع انتحال الجوامع. "
                + "رقمك لا يظهر لأحد إلا للمشرفين. المطلوب رسالة واتساب واحدة تُرسل من رقمك نفسه.", 14, false, Color.parseColor("#5C4410")));
        box.addView(intro);

        if (st == null && !loading) load(code);
        String s = st == null ? Verify.cached(this, code) : st.optString("st", "");
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "الجامع: " + MosqueNews.cachedName(this, code) + " (" + code + ")", 15, true, Ui.INK));
        card.addView(Ui.text(this, "الحالة: " + (st == null && loading ? "جارٍ التحقق…" : Verify.label(s)), 15, true,
                Verify.OK.equals(s) ? Ui.GREEN : Verify.NO.equals(s) ? Ui.RED : Ui.INK));
        if (st != null && !st.optString("p").isEmpty()) card.addView(Ui.text(this, "الرقم: " + st.optString("p"), 14, false, Ui.MUTED));
        if (st != null && Verify.PEND.equals(s))
            card.addView(Ui.text(this, "أُرسل الطلب إلى المشرف «" + st.optString("a") + "» — رمز الطلب " + st.optString("rq")
                    + ". يمكن لأي مشرف تأكيده، وتظهر النتيجة هنا.", 13, false, Ui.MUTED));
        if (st != null && !st.optString("byn").isEmpty() && !Verify.PEND.equals(s))
            card.addView(Ui.text(this, (Verify.OK.equals(s) ? "أكّده" : "رفضه") + " المشرف «" + st.optString("byn") + "».", 13, false, Ui.MUTED));
        box.addView(card);
        if (Verify.OK.equals(s) && !changing) {
            // موثّق: لا حاجة لطلب جديد، إلا إذا أراد استبدال الرقم
            box.addView(Ui.button(this, "🔁 استبدال رقم الهاتف", v -> { changing = true; refresh(); }));
            return;
        }
        if (Verify.OK.equals(s)) {
            box.addView(Ui.text(this, "بعد إرسال الرقم الجديد يعود الجامع إلى «بانتظار التأكيد» حتى يؤكده مشرف.", 13, false, Ui.MUTED));
        }

        box.addView(HomeUi.sectionTitle(this, Verify.OK.equals(s) ? "الرقم الجديد" : "رقم هاتفك (الواتساب)"));
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_PHONE);
        e.setHint("أدخل رقم الهاتف");
        e.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        // الحقل فارغ دائماً (لا يُعرض أي رقم سابق)، ويبقى ما كتبه المستخدم الآن فقط عند تحديث الصفحة
        if (typed != null) e.setText(typed);
        box.addView(e);
        box.addView(Ui.text(this, "مثال: 07701234567 — اكتب الرقم المفعّل عليه الواتساب في هذا الهاتف. سيفتح الواتساب برسالة جاهزة، اضغط «إرسال» فيه فقط.", 13, false, Ui.MUTED));
        box.addView(Ui.primary(this, busy ? "جارٍ التحضير…" : "📲 إرسال طلب التوثيق بالواتساب", v -> {
            if (busy) return;
            typed = e.getText().toString();
            String ph = Verify.normalize(typed);
            if (ph == null) { Ui.info(this, "رقم الهاتف", "الرقم غير صحيح. اكتبه بالصيغة 07701234567 أو بالرمز الدولي مثل +9647701234567."); return; }
            MosqueInfo.ensure(this, () -> send(ph));   // لا يُرسل الطلب قبل اكتمال بيانات الجامع
        }));
    }

    private void load(String code) {
        loading = true;
        new Thread(() -> {
            JSONObject j = Verify.fetch(getApplicationContext(), code);
            runOnUiThread(() -> { loading = false; st = j != null ? j : new JSONObject(); refresh(); });
        }).start();
    }

    private void send(String phone) {
        busy = true;
        refresh();
        new Thread(() -> {
            Intent wa = null;
            String err = null;
            try { wa = Verify.submit(getApplicationContext(), phone); }
            catch (Exception ex) { err = ex.getMessage() == null ? "تعذّر الإرسال." : ex.getMessage(); }
            final Intent fw = wa;
            final String fe = err;
            runOnUiThread(() -> {
                busy = false;
                if (fe == null) { changing = false; typed = null; }
                st = null;
                refresh();
                if (fe != null) { Ui.info(this, "توثيق الرقم", fe); return; }
                try { startActivity(fw); }
                catch (Exception ex) { Ui.info(this, "الواتساب", "تعذّر فتح الواتساب. تأكد أنه مثبّت في هذا الهاتف."); }
            });
        }).start();
    }
}
