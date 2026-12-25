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
 * تشغيل شاشة الجامع على التلفاز بخطوتين: ١) تلفاز ذكي بالرابط أو جهاز أندرويد (بوكس أو لوحي)  ٢) العنوان ورقم الجامع.
 * الصوت دائماً من الهاتف (المئذنة)، والشاشة تعرض كل ما يُقرأ وحدها.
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
        stepTv = Ui.text(this, "الخطوة " + HomeUi.ar(String.valueOf(n)) + " من ٢", 14, false, Ui.MUTED);
        box.addView(stepTv);
        LinearLayout bar = Ui.hbox(this);
        bar.setGravity(Gravity.CENTER);
        for (int i = 1; i <= 2; i++) {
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
        box.addView(option("📦", "جهاز أندرويد (الأفضل)", "بوكس أندرويد TV أو تلفاز Google TV أو جهاز لوحي — يعمل وحده دون تدخل", v -> {
            kind = isTvDevice() ? HERE : BOX; step2(); }));
        box.addView(option("📺", "تلفاز ذكي بالرابط", "سامسونج أو LG أو أي تلفاز فيه متصفح إنترنت", v -> { kind = TV; step2(); }));
        box.addView(Ui.text(this, "التلفاز العادي يحتاج بوكس أندرويد صغيراً يُركَّب في منفذ HDMI. "
                + "الصوت يبقى دائماً من الهاتف أو المكبّر الموصول به، والشاشة تعرض كل ما يُقرأ مع المواقيت والختمة والسباق والنعي والدعوات.", 13, false, Ui.MUTED));
        box.addView(Ui.button(this, "أنا الآن على جهاز الشاشة نفسه", v -> { kind = HERE; step2(); }));
        box.addView(Ui.button(this, "📺 ما تقدّمه شاشة الجامع", v -> startActivity(new Intent(this, TvFeaturesActivity.class))));
    }

    /** هل هذا الجهاز تلفاز أو بوكس أندرويد TV؟ */
    static boolean isTv(android.content.Context c) {
        android.app.UiModeManager um = (android.app.UiModeManager) c.getSystemService(UI_MODE_SERVICE);
        return um != null && um.getCurrentModeType() == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION;
    }

    private boolean isTvDevice() { return isTv(this); }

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
        if (!my.isEmpty() && !isTvDevice()) { TvLink.setLinked(this, ""); startActivity(new Intent(this, MosqueTvActivity.class)); finish(); return; }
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
            if (!isTvDevice()) { startActivity(new Intent(this, MosqueTvActivity.class)); finish(); return; }
            // بوكس أو تلفاز: تشغيل دائم دون تدخل
            Store.state(this).edit().putBoolean(MosqueTvActivity.K_AUTO, true).apply();
            new android.app.AlertDialog.Builder(this).setTitle("تشغيل دائم دون تدخل")
                    .setMessage("ليعود هذا الجهاز إلى شاشة الجامع وحده بعد انقطاع الكهرباء وبعد كل تحديث، "
                            + "تُجعل شاشة الجامع الواجهة الرئيسية للجهاز.\n\nبعد الضغط على «تفعيل» اختر «شاشة الجامع» ثم «دائماً».")
                    .setPositiveButton("تفعيل (موصى به)", (d, w) -> {
                        MosqueTvActivity.setHome(this, true);
                        try { startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)); }
                        catch (Exception ex) { startActivity(new Intent(this, MosqueTvActivity.class)); }
                        finish();
                    })
                    .setNegativeButton("لاحقاً", (d, w) -> { startActivity(new Intent(this, MosqueTvActivity.class)); finish(); })
                    .setCancelable(false).show();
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
            box.addView(Ui.text(this, "١. ثبّت تطبيق «المئذنة الجعفرية» على الجهاز من Google Play.\n"
                    + "٢. افتحه، فيعرض نفسه شاشةً للجامع ويطلب رقم الجامع. أدخل:", 16, false, Ui.INK));
            box.addView(big(HomeUi.ar(my), 36));
            box.addView(Ui.text(this, "٣. وافق على «التشغيل التلقائي» حين يُسأل، فتعود الشاشة وحدها بعد انقطاع الكهرباء وبعد كل تحديث.\n\n"
                    + "ليتحدّث التطبيق وحده: في Google Play على الجهاز ← الإعدادات ← «التحديث التلقائي للتطبيقات».\n"
                    + "وأطفئ في الجهاز والتلفاز «توفير الطاقة» و«شاشة التوقف».", 15, false, Ui.MUTED));
        }
        box.addView(Ui.primary(this, "تمّ", v -> done()));
        box.addView(Ui.button(this, "رجوع", v -> step1()));
    }

    private void done() {
        if (kind == HERE) {
            startActivity(new Intent(this, MosqueTvActivity.class));
            finish();
            return;
        }
        head(2, "تمّ ✓");
        box.addView(Ui.text(this, "الشاشة جاهزة، ولا تحتاج أي إعداد آخر:\n"
                + "• كل ما يقرؤه هاتف المئذنة (الأذان والأدعية والقرآن) يظهر نصّه على الشاشة متتابعاً مع القارئ، والصوت من الهاتف.\n"
                + "• في غير ذلك تعرض المواقيت والختمة والسباق والنعي والدعوات.\n"
                + "• كل تعديل تُجريه من هاتفك يصلها وحده.", 16, false, Ui.INK));
        box.addView(Ui.button(this, "📖 شرح بمثال", v -> startActivity(new Intent(this, TvHowActivity.class))));
        box.addView(Ui.primary(this, "إنهاء", v -> finish()));
    }
}
