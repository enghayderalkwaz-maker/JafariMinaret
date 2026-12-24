package iq.jafari.mathana;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.widget.LinearLayout;
import android.widget.TextView;

/** إرشادات ربط شاشة الجامع بالتلفاز: كل الطرق مع مزايا كل طريقة وتنبيهاتها */
public class TvGuideActivity extends BaseScreen {
    static final String SHOWN = "tvGuideShown";

    /** عند أول ضغط على «شاشة الجامع» تُعرض الإرشادات أولاً، وبعدها تُفتح الشاشة مباشرة */
    static void openTv(Context c) {
        if (!Store.state(c).getBoolean(SHOWN, false)) c.startActivity(new Intent(c, TvGuideActivity.class));
        else c.startActivity(new Intent(c, MosqueTvActivity.class));
    }

    @Override String screenTitle() { return "طرق ربط شاشة الجامع"; }

    @Override void render() {
        Store.state(this).edit().putBoolean(SHOWN, true).apply();

        LinearLayout intro = noteCard();
        intro.addView(Ui.text(this, "شاشة الجامع تعرض المواقيت والعدّ التنازلي للأذان والإقامة، والختمة، وسباق الخير، والنعي والفاتحة والدعوات. "
                + "وكل ما يقرؤه هاتف المئذنة (الأذان والأدعية والقرآن) يظهر نصّه عليها متتابعاً مع القارئ، والصوت يبقى من الهاتف. "
                + "تكفي واحدة من طريقتين:", 14, false, Color.parseColor("#5C4410")));
        box.addView(intro);
        box.addView(Ui.primary(this, "📺 ربط الشاشة الآن", v -> startActivity(new Intent(this, TvWizardActivity.class))));

        method("⭐ ١. جهاز أندرويد (الأفضل)",
                "بوكس Android TV يوصل بالتلفاز بكيبل HDMI، أو تلفاز بنظام Google TV، أو جهاز لوحي مثبّت على الجدار.",
                "ثبّت «المئذنة الجعفرية» عليه من Google Play، وافتحه، وأدخل رقم الجامع. "
                        + "ثم من إعدادات الشاشة (زر OK في جهاز التحكم) فعّل «فتح الشاشة تلقائياً بعد تشغيل الجهاز» و«جعل شاشة الجامع الواجهة الرئيسية للجهاز». "
                        + "وفي Google Play على الجهاز فعّل «التحديث التلقائي للتطبيقات».",
                "يعمل وحده دون تدخل: يعود بعد انقطاع الكهرباء وبعد كل تحديث · يبقى يعرض المواقيت حتى لو انقطع الإنترنت.",
                "يحتاج شراء بوكس إن لم يكن التلفاز ذكياً بنظام أندرويد.");

        method("٢. متصفح التلفاز الذكي",
                "تلفاز سامسونج أو LG أو غيرهما فيه متصفح إنترنت.",
                "افتح المتصفح في التلفاز واكتب:\n" + TvLink.WEB + "\nأدخل رقم الجامع واضغط «عرض»، ثم اضغط «موافق (OK)» لملء الشاشة، واحفظ الصفحة في المفضلة.",
                "بلا تثبيت ولا أجهزة إضافية.",
                "إذا أُطفئ التلفاز يجب فتح الصفحة من المفضلة مرة أخرى.");

        LinearLayout tips = Ui.card(this);
        tips.addView(Ui.title(this, "نصائح"));
        tips.addView(Ui.text(this,
                "• في إعدادات التلفاز: أطفئ «توفير الطاقة» و«الإيقاف التلقائي» و«شاشة التوقف»، وفعّل «التشغيل على آخر مصدر».\n"
                        + "• بيانات الجامع تصل إلى الشاشة وحدها متى سجّلت جامعك، ولا يلزم أن يبقى هاتفك قرب الشاشة.\n"
                        + "• لتحديث الشاشة فوراً: اضغط أي زر في جهاز التحكم.",
                14, false, Ui.INK));
        box.addView(tips);
        box.addView(Ui.button(this, "📖 شرح بمثال: الدعاء والأذان على الشاشة", v -> startActivity(new Intent(this, TvHowActivity.class))));
    }

    private void method(String title, String what, String how, String pros, String cons) {
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, title, 17, true, Ui.GREEN));
        c.addView(label("ما تحتاجه", what));
        c.addView(label("الطريقة", how));
        c.addView(label("✓ المزايا", pros));
        TextView w = label("⚠ انتبه", cons);
        c.addView(w);
        box.addView(c);
    }

    private TextView label(String head, String body) {
        TextView t = Ui.text(this, head + ": " + body, 14, false, Ui.INK);
        t.setPadding(0, Ui.dp(this, 4), 0, 0);
        return t;
    }
}
