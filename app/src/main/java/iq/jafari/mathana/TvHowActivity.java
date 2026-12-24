package iq.jafari.mathana;

import android.content.Intent;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * شرح لمسؤول الجامع بمثال عملي: كيف يظهر الدعاء والأذان على شاشة الجامع مكتوباً ومسموعاً،
 * ومن أين يُرفع الصوت، وكيف تملأ الصفحة شاشة التلفاز.
 */
public class TvHowActivity extends BaseScreen {

    @Override String screenTitle() { return "البرنامج والأذان على الشاشة"; }

    @Override void render() {
        LinearLayout intro = noteCard();
        intro.addView(Ui.text(this, "ماذا تعرض الشاشة؟", 17, true, Color.parseColor("#5C4410")));
        intro.addView(Ui.text(this, "في الأوقات العادية تعرض الشاشة الساعة والمواقيت والإعلانات. وفي وقت الأذان أو الدعاء أو الزيارة أو القرآن "
                + "تنتقل وحدها إلى صفحة كاملة يظهر فيها النص سطراً بعد سطر متوافقاً مع صوت القارئ، ثم تعود إلى المواقيت بعد انتهائه. "
                + "لا تحتاج إلى أي ضغطة في وقت التشغيل.", 14, false, Color.parseColor("#5C4410")));
        box.addView(intro);

        // ------------------------------------------------ المثال
        box.addView(HomeUi.sectionTitle(this, "مثال عملي: دعاء كميل كل ليلة جمعة"));
        LinearLayout ex = Ui.card(this);
        ex.addView(Ui.text(this, "نريد أن يُقرأ دعاء كميل كل ليلة جمعة بعد أذان العشاء بعشرين دقيقة، فيُسمع ويظهر نصّه على شاشة الجامع.", 15, true, Ui.INK));
        step(ex, "١", "أضف البرنامج",
                "من «جامعي» ← «برنامج المئذنة» ← «＋ إضافة برنامج».\n"
                        + "• اسم البرنامج: دعاء كميل.\n"
                        + "• «＋ إضافة ملف من المكتبة» ← اختر «دعاء كميل» من الأدعية.");
        step(ex, "٢", "حدّد الوقت",
                "• نوع التوقيت: «قبل/بعد وقت صلاة».\n"
                        + "• الوقت المرجعي: العشاء — بعد — بمقدار ٢٠ دقيقة.\n"
                        + "• التكرار: «أسبوعي»، والأيام: الخميس (لأن ليلة الجمعة مساء الخميس).\n"
                        + "ثم اضغط «حفظ». يتحرك موعده مع وقت العشاء كل أسبوع وحده.");
        step(ex, "٣", "اربط الشاشة مرة واحدة",
                "من «جامعي» ← «عرض الشاشة»: بوكس أندرويد أو جهاز لوحي برقم الجامع، أو متصفح التلفاز الذكي بالرابط. "
                        + "لا يلزم أي إعداد آخر: بيانات جامعك وبرنامجه تصل إلى الشاشة وحدها.");
        step(ex, "٤", "ماذا يحدث ليلة الجمعة؟",
                "يقرأ هاتف المئذنة الدعاء من مكبّر الجامع، وفي اللحظة نفسها تنتقل الشاشة إلى صفحة «دعاء كميل»، "
                        + "ويتقدّم النص مع القارئ أسرع أو أبطأ بحسب قراءته، ثم تعود إلى المواقيت عند انتهائه.");
        box.addView(ex);

        // ------------------------------------------------ الأذان
        box.addView(HomeUi.sectionTitle(this, "الأذان على الشاشة"));
        LinearLayout ad = Ui.card(this);
        ad.addView(Ui.text(this, "لا يحتاج إلى إعداد خاص: في وقت كل أذان تعرض الشاشة كلماته مقطعاً بعد مقطع مع صوت المؤذن، "
                + "بشرط أن يكون «الأذان على هاتفي» مفعّلاً والمؤذن مختاراً من «الضبط».", 14, false, Ui.INK));
        box.addView(ad);

        // ------------------------------------------------ تنبيهات
        LinearLayout nb = noteCard();
        nb.addView(Ui.text(this, "⚠ تنبيهات", 16, true, Color.parseColor("#5C4410")));
        nb.addView(Ui.text(this,
                "• الصوت دائماً من الهاتف أو المكبّر الموصول به، والشاشة تعرض النص فقط.\n"
                        + "• ما يُشغَّل من الهاتف يدوياً خارج البرنامج يظهر على الشاشة أيضاً خلال دقيقة تقريباً، في الموضع الذي بلغه القارئ.\n"
                        + "• بعد إرسال بيانات جامعك إلى الشاشة مرة واحدة، يصلها كل تعديل في البرنامج وحده.\n"
                        + "• لتجربة سريعة: أضف دعاءً قصيراً بعد خمس دقائق من الآن بـ«وقت ثابت»، وراقب الشاشة.",
                14, false, Color.parseColor("#5C4410")));
        box.addView(nb);

        box.addView(Ui.primary(this, "＋ إضافة برنامج الآن", v -> startActivity(new Intent(this, ProgramActivity.class))));
        box.addView(Ui.button(this, "ربط الشاشة", v -> startActivity(new Intent(this, TvWizardActivity.class))));
    }

    private void step(LinearLayout card, String n, String title, String body) {
        LinearLayout row = Ui.hbox(this);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, Ui.dp(this, 14), 0, 0);
        TextView num = Ui.text(this, n, 16, true, Color.WHITE);
        num.setGravity(Gravity.CENTER);
        num.setBackground(HomeUi.rounded(this, Ui.GREEN, 16));
        row.addView(num, new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
        LinearLayout t = Ui.vbox(this);
        t.setPadding(Ui.dp(this, 12), 0, 0, 0);
        t.addView(Ui.text(this, title, 16, true, Ui.GREEN));
        TextView b = Ui.text(this, body, 14, false, Ui.INK);
        b.setLineSpacing(0, 1.25f);
        t.addView(b);
        row.addView(t, Ui.weight(1));
        card.addView(row);
    }
}
