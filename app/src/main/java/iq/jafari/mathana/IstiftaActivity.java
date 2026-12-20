package iq.jafari.mathana;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.Editable;
import android.text.Html;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * الاستفتاءات الشرعية (مكتب سماحة السيد السيستاني دام ظله):
 * ١) البحث في الاستفتاءات المنشورة على الموقع الرسمي sistani.org وعرض المشابه منها.
 * ٢) كتابة استفتاء جديد وإرساله بالواتساب إلى رقم قسم الاستفتاءات.
 *    الرقم يُقرأ من app-config.json (الحقل istiftaWhatsapp)؛ إن كان فارغاً يُفتح نموذج الإرسال
 *    في الموقع الرسمي ويُنسخ نص السؤال تلقائياً.
 * بحث الموقع: POST /arabic/qa/search/ (s, is_ajax=1) ← {"sid": "…"} ثم GET /arabic/qa/search/{sid}/
 */
public class IstiftaActivity extends BaseScreen {
    static final String SITE = "https://www.sistani.org";
    static final String SEND_PAGE = SITE + "/arabic/send-question/";

    // تبقى القيم عند إعادة الرسم
    private String fName = "", fSex = "", fAge = "", fCountry = "", fQuestion = "", fKeys = "";
    private List<Qa> found;
    private String foundFor, searchErr;
    private boolean searching;
    private LinearLayout resultsBox;

    @Override String screenTitle() { return "الاستفتاءات الشرعية"; }

    static final class Qa { String id = "", q = "", a = "", topic = ""; }

    // ================================================================ البحث في الموقع الرسمي
    static List<Qa> search(String query) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(SITE + "/arabic/qa/search/").openConnection();
        con.setRequestMethod("POST");
        con.setConnectTimeout(15000);
        con.setReadTimeout(25000);
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
        con.setRequestProperty("X-Requested-With", "XMLHttpRequest");
        con.setRequestProperty("User-Agent", "JafariMinaret/1.0 (Android)");
        // الموقع لا يُرجع رقم البحث (sid) إلا إذا جاء الطلب من صفحة البحث نفسها
        con.setRequestProperty("Referer", SITE + "/arabic/qa/search/");
        con.setRequestProperty("Origin", SITE);
        con.setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01");
        String body = "s=" + URLEncoder.encode(query, "UTF-8") + "&is_ajax=1";
        try (OutputStream o = con.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
        int code = con.getResponseCode();
        String s;
        try (InputStream in = con.getInputStream()) { s = Store.readAll(in); }
        con.disconnect();
        if (code != 200) throw new Exception("HTTP " + code);
        String sid = new JSONObject(s.trim()).optString("sid");
        if (!sid.matches("\\d+")) throw new Exception("sid");
        return parse(Net.get(SITE + "/arabic/qa/search/" + sid + "/"));
    }

    private static final Pattern ID = Pattern.compile("name=\"(\\d+)\"");
    private static final Pattern TOPIC = Pattern.compile("<a class=\"fl\" href=\"[^\"]*\">(.*?)</a>", Pattern.DOTALL);

    static List<Qa> parse(String html) {
        List<Qa> out = new ArrayList<>();
        String[] parts = html.split("<div class=\"one-qa\">");
        for (int i = 1; i < parts.length; i++) {
            String p = parts[i];
            Qa qa = new Qa();
            Matcher m = ID.matcher(p);
            if (m.find()) qa.id = m.group(1);
            int qs = p.indexOf("السؤال</span>");
            int as = p.indexOf("الجواب</span>");
            if (qs < 0 || as < 0) continue;
            int qe = p.lastIndexOf("<div", as);
            qa.q = plain(p.substring(qs + "السؤال</span>".length(), qe > qs ? qe : as));
            int ae = p.indexOf("</div>", as);
            qa.a = plain(p.substring(as + "الجواب</span>".length(), ae > as ? ae : p.length()));
            Matcher t = TOPIC.matcher(p.substring(ae > 0 ? ae : 0));
            if (t.find()) qa.topic = plain(t.group(1));
            if (!qa.q.isEmpty()) out.add(qa);
        }
        return out;
    }

    private static String plain(String h) {
        String s = Html.fromHtml(h.replaceAll("(?i)<br\\s*/?>", "\n"), Html.FROM_HTML_MODE_LEGACY).toString();
        s = s.replaceAll("^[\\s:：]+", "").replaceAll("[ \\t\\u00A0]+", " ").replaceAll("\\n{3,}", "\n\n");
        return s.trim();
    }

    /** كلمات البحث: ما كتبه المستخدم، وإلا أول كلمات السؤال المفيدة */
    static String keywords(String keys, String question) {
        if (!keys.trim().isEmpty()) return keys.trim();
        String[] stop = {"هل", "ما", "ماذا", "كيف", "متى", "اين", "أين", "من", "في", "على", "عن", "الى", "إلى", "او", "أو", "ان", "أن", "إن",
                "يجوز", "حكم", "سماحة", "السيد", "سيدنا", "سؤالي", "السلام", "عليكم", "وعليكم", "شيخنا", "مولانا", "لو", "اذا", "إذا", "هذا", "هذه", "ذلك", "التي", "الذي", "مع", "لي", "انا", "أنا"};
        List<String> out = new ArrayList<>();
        for (String w : question.replaceAll("[\\p{Punct}،؟؛«»]", " ").split("\\s+")) {
            String x = w.trim();
            if (x.length() < 3) continue;
            boolean skip = false;
            for (String st : stop) if (st.equals(x)) { skip = true; break; }
            if (!skip) out.add(x);
            if (out.size() == 3) break;
        }
        return String.join(" ", out);
    }

    // ================================================================ الإرسال
    static String phone(Context c) { return Counter.istiftaPhone(c).replaceAll("[^0-9]", "").replaceFirst("^00", ""); }

    String message() {
        StringBuilder b = new StringBuilder("بسم الله الرحمن الرحيم\nإلى مكتب سماحة المرجع الديني الأعلى السيد علي الحسيني السيستاني (دام ظله) — قسم الاستفتاءات\n\n");
        b.append("الاسم: ").append(fName).append('\n');
        if (!fSex.isEmpty()) b.append("الجنس: ").append(fSex).append('\n');
        if (!fAge.isEmpty()) b.append("العمر: ").append(fAge).append('\n');
        if (!fCountry.isEmpty()) b.append("البلد: ").append(fCountry).append('\n');
        b.append("\nالسؤال:\n").append(fQuestion.trim());
        return b.toString();
    }

    private void send() {
        if (fName.trim().isEmpty() || fQuestion.trim().length() < 10) {
            Ui.info(this, "الاستفتاء", "اكتب اسمك ونص السؤال كاملاً.\nملاحظة: المكتب لا يجيب عن استفتاء مكتوب باسم شخص غير المستفتي نفسه.");
            return;
        }
        String ph = phone(this);
        if (!ph.isEmpty()) {
            Ui.confirm(this, "سيُفتح واتساب برسالة الاستفتاء إلى قسم الاستفتاءات (" + ph + ")، ثم تضغط أنت «إرسال». متابعة؟", () -> {
                String url = "https://wa.me/" + ph + "?text=" + Uri.encode(message());
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                for (String pkg : new String[]{"com.whatsapp", "com.whatsapp.w4b"}) {
                    try { startActivity(new Intent(i).setPackage(pkg)); return; } catch (Exception ignored) { }
                }
                try { startActivity(i); } catch (Exception e) { Ui.info(this, "الاستفتاء", "واتساب غير مثبت على الهاتف."); }
            });
        } else {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("استفتاء", fQuestion.trim()));
            Ui.confirm(this, "لم يُضبط رقم واتساب للاستفتاءات بعد، فسيُفتح نموذج الإرسال الرسمي للمكتب داخل التطبيق.\nنُسخ نص سؤالك — الصقه في خانة السؤال هناك. متابعة؟",
                    () -> openUrl(SEND_PAGE));
        }
    }

    private void openUrl(String u) { OfficialPageActivity.open(this, u, "موقع مكتب السيد السيستاني"); }

    // ================================================================ الواجهة
    @Override void render() {
        LinearLayout intro = noteCard();
        intro.addView(Ui.text(this, "ابحث أولاً في الاستفتاءات المنشورة على الموقع الرسمي لمكتب سماحة السيد السيستاني (دام ظله)، فقد تجد جواب سؤالك. وإن لم تجده فأرسل استفتاءك.", 14, false, Ui.INK));
        box.addView(intro);

        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, "نص الاستفتاء", 16, true, Ui.GREEN));
        EditText q = field("اكتب سؤالك بوضوح…", fQuestion, false, s -> fQuestion = s);
        q.setSingleLine(false);
        q.setMinLines(4);
        q.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        c.addView(q);
        c.addView(field("كلمات البحث (اختياري، مثل: صلاة المسافر)", fKeys, false, s -> fKeys = s));
        c.addView(Ui.primary(this, searching ? "جارٍ البحث…" : "🔎 ابحث عن استفتاءات مشابهة", v -> doSearch()));
        box.addView(c);

        resultsBox = Ui.vbox(this);
        box.addView(resultsBox);
        showResults();

        LinearLayout s = Ui.card(this);
        s.addView(Ui.text(this, "إرسال الاستفتاء إلى المكتب", 16, true, Ui.GREEN));
        s.addView(field("الاسم (اسم المستفتي نفسه)", fName, false, v -> fName = v));
        s.addView(Ui.row(this, "الجنس", fSex.isEmpty() ? "اختر" : fSex, v -> Ui.choose(this, "الجنس", new String[]{"ذكر", "أنثى"},
                "أنثى".equals(fSex) ? 1 : "ذكر".equals(fSex) ? 0 : -1, w -> { fSex = w == 1 ? "أنثى" : "ذكر"; refresh(); })));
        s.addView(field("العمر (اختياري)", fAge, true, v -> fAge = v));
        s.addView(field("البلد / المدينة (اختياري)", fCountry, false, v -> fCountry = v));
        String ph = phone(this);
        s.addView(Ui.primary(this, ph.isEmpty() ? "إرسال عبر نموذج المكتب الرسمي" : "إرسال بالواتساب", v -> send()));
        s.addView(Ui.text(this, "توجيهات المكتب: سؤال واحد واضح، ابتلائي (ليس افتراضياً)، باسم المستفتي نفسه، دون ذكر مؤسسات أو شركات بالاسم. وقد يتأخر الجواب لكثرة الاستفتاءات.", 12, false, Ui.MUTED));
        s.addView(Ui.button(this, "قراءة توجيهات المكتب كاملة", v -> openUrl(SEND_PAGE)));
        box.addView(s);
    }

    private EditText field(String hint, String value, boolean number, Consumer<String> onChange) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine(true);
        e.setTextSize(16 * Ui.scale);
        if (number) e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) { onChange.accept(s.toString()); }
        });
        return e;
    }

    private void doSearch() {
        if (searching) return;
        String k = keywords(fKeys, fQuestion);
        if (k.length() < 3) { Ui.info(this, "البحث", "اكتب سؤالك أو كلمات البحث (ثلاثة أحرف على الأقل)."); return; }
        searching = true;
        searchErr = null;
        foundFor = k;
        found = null;
        showResults();
        new Thread(() -> {
            List<Qa> r = null; String err = null;
            try { r = search(k); } catch (Exception e) { err = "تعذّر الاتصال بموقع المكتب. تحقق من الإنترنت وحاول مرة أخرى."; }
            List<Qa> fr = r; String fe = err;
            runOnUiThread(() -> { searching = false; found = fr; searchErr = fe; if (!isFinishing()) showResults(); });
        }).start();
    }

    private void showResults() {
        if (resultsBox == null) return;
        resultsBox.removeAllViews();
        if (searching) { resultsBox.addView(Ui.text(this, "جارٍ البحث في موقع المكتب عن «" + foundFor + "»…", 14, false, Ui.MUTED)); return; }
        if (searchErr != null) { resultsBox.addView(Ui.text(this, searchErr, 14, false, Ui.RED)); return; }
        if (found == null) return;
        resultsBox.addView(Ui.text(this, found.isEmpty() ? "لم توجد استفتاءات منشورة لـ«" + foundFor + "». جرّب كلمات أخرى، أو أرسل استفتاءك."
                : "استفتاءات مشابهة لـ«" + foundFor + "»: " + ar(found.size()), 14, true, Ui.INK));
        for (Qa qa : found) {
            LinearLayout c = Ui.card(this);
            if (!qa.topic.isEmpty()) c.addView(Ui.text(this, qa.topic, 12, true, Ui.GOLD));
            TextView q = Ui.text(this, "السؤال: " + qa.q, 15, false, Ui.INK);
            c.addView(q);
            TextView a = Ui.text(this, "الجواب: " + qa.a, 15, true, Ui.GREEN);
            a.setPadding(0, Ui.dp(this, 6), 0, 0);
            c.addView(a);
            c.addView(Ui.text(this, "المصدر: الموقع الرسمي للمكتب — اضغط لعرض الاستفتاءات المشابهة في موضوعه", 11, false, Ui.MUTED));
            if (!qa.id.isEmpty()) c.setOnClickListener(v -> OfficialPageActivity.open(this, SITE + "/arabic/qa/" + qa.id + "/#" + qa.id, qa.topic.isEmpty() ? "الاستفتاء" : qa.topic));
            resultsBox.addView(c);
        }
    }
}
