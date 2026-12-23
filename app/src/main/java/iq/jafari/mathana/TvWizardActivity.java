package iq.jafari.mathana;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * تشغيل شاشة الجامع على التلفاز خطوة بخطوة، بسؤال واحد في كل صفحة:
 * ١) أين ستعرض الشاشة؟  ٢) العنوان ورقم الجامع (بعد إرسال البيانات تلقائياً)  ٣) صوت البرنامج اليومي.
 */
public class TvWizardActivity extends Activity {
    private static final int TV = 0, BOX = 1, HERE = 2;
    private LinearLayout box;
    private ScrollView sc;
    private TextView stepTv;
    private int kind = TV;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.header(this, "عرض الشاشة على التلفاز", true);
        root.addView(top);
        sc = new ScrollView(this);
        box = Ui.vbox(this);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p, p, p);
        sc.addView(box);
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        Ui.fitSystemBars(root, top, sc);
        if (getIntent().getBooleanExtra("here", false)) { kind = HERE; step2(); } else step1();
    }

    private void head(int n, String question) {
        box.removeAllViews();
        sc.scrollTo(0, 0);
        stepTv = Ui.text(this, "الخطوة " + HomeUi.ar(String.valueOf(n)) + " من ٣", 14, false, Ui.MUTED);
        box.addView(stepTv);
        LinearLayout bar = Ui.hbox(this);
        bar.setGravity(Gravity.CENTER);
        for (int i = 1; i <= 3; i++) {
            View d = new View(this);
            d.setBackground(HomeUi.rounded(this, i <= n ? Ui.GREEN : Ui.LINE, 3));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 6));
            lp.setMargins(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 12));
            bar.addView(d, lp);
        }
        box.addView(bar);
        TextView q = Ui.text(this, question, 22, true, Ui.INK);
        q.setPadding(0, 0, 0, Ui.dp(this, 12));
        box.addView(q);
    }

    private LinearLayout option(String icon, String title, String sub, View.OnClickListener l) {
        LinearLayout o = Ui.hbox(this);
        o.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.dp(this, 16);
        o.setPadding(p, p, p, p);
        o.setBackground(HomeUi.rounded(this, Ui.CARD, 18));
        o.setElevation(Ui.dp(this, 2));
        o.addView(Ui.text(this, icon, 32, false, Ui.INK));
        LinearLayout t = Ui.vbox(this);
        t.setPadding(Ui.dp(this, 12), 0, 0, 0);
        t.addView(Ui.text(this, title, 19, true, Ui.GREEN));
        t.addView(Ui.text(this, sub, 14, false, Ui.MUTED));
        o.addView(t, Ui.weight(1));
        o.setClickable(true);
        o.setFocusable(true);
        o.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, Ui.dp(this, 12));
        o.setLayoutParams(lp);
        return o;
    }

    // ---------------------------------------------------------------- ١) أين ستعرض الشاشة؟
    private void step1() {
        head(1, "أين ستعرض الشاشة؟");
        box.addView(option("📺", "تلفاز ذكي", "سامسونج أو LG أو أي تلفاز فيه متصفح إنترنت", v -> { kind = TV; step2(); }));
        box.addView(option("📦", "جهاز أندرويد TV", "صندوق TV Box أو تلفاز بنظام أندرويد أو Google TV", v -> { kind = BOX; step2(); }));
        box.addView(option("📱", "هذا الجهاز", "يعرض هذا الهاتف أو الجهاز اللوحي الشاشة مباشرة", v -> { kind = HERE; step2(); }));
        box.addView(Ui.text(this, "التلفاز العادي الذي ليس فيه إنترنت يحتاج جهاز أندرويد TV صغيراً يُركَّب في منفذ HDMI.", 13, false, Ui.MUTED));
    }

    // ---------------------------------------------------------------- ٢) العنوان ورقم الجامع
    private void step2() {
        String my = MosqueNews.myCode(this);
        if (kind == HERE) { here(my); return; }
        if (my.isEmpty()) {
            head(2, "سجّل جامعك أولاً");
            box.addView(Ui.text(this, "تعمل الشاشة برقم جامعك (٦ خانات). سجّل الجامع مرة واحدة ليحصل على رقمه، ثم ارجع إلى هذه الصفحة.", 16, false, Ui.INK));
            box.addView(Ui.primary(this, "تسجيل الجامع", v -> startActivity(new Intent(this, MosqueNewsActivity.class))));
            box.addView(Ui.button(this, "رجوع", v -> step1()));
            return;
        }
        head(2, "جارٍ إرسال بيانات جامعك إلى الشاشة…");
        box.addView(Ui.text(this, "الاسم والمواقيت والإقامة والإعلان والختمة والنعي والبرنامج اليومي.", 15, false, Ui.MUTED));
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            String err = TvLink.publish(app);
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (err != null) {
                    head(2, "تعذّر الإرسال");
                    box.addView(Ui.text(this, err + "\n\nتأكد من اتصال الهاتف بالإنترنت ثم أعد المحاولة.", 16, false, Ui.INK));
                    box.addView(Ui.primary(this, "إعادة المحاولة", v -> step2()));
                    box.addView(Ui.button(this, "رجوع", v -> step1()));
                } else showAddress(my);
            });
        }).start();
    }

    /** هذا الجهاز هو الشاشة: هاتف المسؤول يعرض بياناته، وأي جهاز آخر يُربط برقم الجامع */
    private void here(String my) {
        if (!my.isEmpty()) { TvLink.setLinked(this, ""); step3(); return; }
        head(2, "أدخل رقم الجامع");
        box.addView(Ui.text(this, "رقم الجامع ٦ خانات، يجده مسؤول الجامع أعلى صفحة «جامعي» في هاتفه. "
                + "بعدها يعرض هذا الجهاز بيانات الجامع ويتحدّث وحده كلما عدّلها المسؤول.", 16, false, Ui.INK));
        android.widget.EditText e = new android.widget.EditText(this);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        e.setTextSize(30);
        e.setGravity(Gravity.CENTER);
        e.setHint("٠٠٠٠٠٠");
        String old = TvLink.linked(this);
        if (!old.isEmpty()) e.setText(old);
        box.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(Ui.primary(this, "عرض الشاشة", v -> {
            StringBuilder b = new StringBuilder();
            for (char ch : e.getText().toString().toCharArray()) {
                if (ch >= '٠' && ch <= '٩') b.append((char) ('0' + (ch - '٠')));
                else if (ch >= '0' && ch <= '9') b.append(ch);
            }
            if (b.length() != 6) { Ui.info(this, "رقم غير صحيح", "رقم الجامع ٦ خانات."); return; }
            TvLink.setLinked(this, b.toString());
            startActivity(new Intent(this, MosqueTvActivity.class));
            finish();
        }));
        box.addView(Ui.button(this, "رجوع", v -> step1()));
    }

    private TextView big(String s, int size) {
        TextView t = Ui.text(this, s, size, true, Ui.GREEN);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        int p = Ui.dp(this, 10);
        t.setPadding(p, p, p, p);
        android.graphics.drawable.GradientDrawable g = HomeUi.rounded(this, Ui.CARD, 16);
        g.setStroke(Math.max(2, Ui.dp(this, 2)), Ui.GOLD);
        t.setBackground(g);
        t.setTextIsSelectable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 6), 0, Ui.dp(this, 12));
        t.setLayoutParams(lp);
        return t;
    }

    private void showAddress(String my) {
        head(2, kind == TV ? "اكتب هذا في متصفح التلفاز" : "أدخل رقم جامعك في جهاز أندرويد TV");
        if (kind == TV) {
            box.addView(Ui.text(this, "١. افتح متصفح الإنترنت في التلفاز، واكتب العنوان:", 16, false, Ui.INK));
            TextView url = big(TvLink.WEB.replace("https://", ""), 16);
            url.setTextDirection(View.TEXT_DIRECTION_LTR);
            box.addView(url);
            box.addView(Ui.text(this, "٢. أدخل رقم جامعك:", 16, false, Ui.INK));
            box.addView(big(HomeUi.ar(my), 36));
            box.addView(Ui.text(this, "٣. اضغط «عرض»، ثم احفظ الصفحة في المفضلة لتفتحها مباشرة كل مرة.\n"
                    + "نصيحة: أطفئ «توفير الطاقة» و«شاشة التوقف» من إعدادات التلفاز.", 15, false, Ui.MUTED));
            box.addView(Ui.button(this, "📤 إرسال العنوان إلى نفسي (واتساب أو رسالة)", v -> {
                Intent sh = new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "شاشة " + MosqueTvActivity.mosqueName(this) + ":\n" + TvLink.webLink(my));
                startActivity(Intent.createChooser(sh, "إرسال العنوان"));
            }));
        } else {
            box.addView(Ui.text(this, "١. ثبّت تطبيق «المئذنة الجعفرية» على جهاز أندرويد TV من Google Play.\n"
                    + "٢. افتحه، ثم «جامعي» ← «عرض شاشة الجامع على هذا الجهاز».\n"
                    + "٣. أدخل رقم جامعك:", 16, false, Ui.INK));
            box.addView(big(HomeUi.ar(my), 36));
            box.addView(Ui.text(this, "بعدها يعرض الجهاز بيانات جامعك ويتحدّث وحده كلما عدّلتَ شيئاً من هاتفك.", 15, false, Ui.MUTED));
        }
        box.addView(Ui.primary(this, "التالي", v -> step3()));
        box.addView(Ui.button(this, "رجوع", v -> step1()));
    }

    // ---------------------------------------------------------------- ٣) صوت البرنامج اليومي
    private void step3() {
        head(3, "البرنامج اليومي على الشاشة");
        box.addView(Ui.text(this, "في وقت الأذان والدعاء والقرآن تعرض الشاشة النص بصفحة كاملة. من أين يُرفع الصوت؟", 16, false, Ui.INK));
        int cur = TvProgram.mode(this);
        String[][] o = {{"🚫", "لا يُعرض البرنامج على الشاشة", "تبقى الشاشة على المواقيت والختمة"},
                {"📱", "الصوت من الهاتف (المئذنة)", "الشاشة تعرض النص فقط — الخيار المعتاد"},
                {"🔊", "الصوت من الشاشة", "الشاشة تشغّل الصوت، ويتوقف الهاتف عن تشغيل هذه المقاطع"}};
        for (int i = 0; i < o.length; i++) {
            final int m = i;
            LinearLayout op = option(o[i][0], o[i][1] + (i == cur ? "  ✓" : ""), o[i][2], v -> {
                TvProgram.setMode(this, m);
                android.content.Context app = getApplicationContext();
                if (Store.state(this).getLong("tvPubAt", 0) != 0) new Thread(() -> TvLink.publish(app)).start();
                done();
            });
            if (i == cur) op.setBackground(HomeUi.rounded(this, Color.parseColor(Ui.night ? "#1F3A2C" : "#E6F0EA"), 18));
            box.addView(op);
        }
    }

    private void done() {
        if (kind == HERE) {
            startActivity(new Intent(this, MosqueTvActivity.class));
            finish();
            return;
        }
        head(3, "تمّ ✓");
        box.addView(Ui.text(this, "الشاشة جاهزة. كل تعديل تُجريه من هاتفك (الإعلان، الإقامة، النعي، الدعوات، الختمة، البرنامج) يصل إليها تلقائياً.\n\n"
                + "إن أردت تحديثها فوراً فاضغط أي زر في جهاز تحكم التلفاز.", 16, false, Ui.INK));
        box.addView(Ui.primary(this, "إنهاء", v -> finish()));
    }
}
