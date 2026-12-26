package iq.jafari.mathana;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * دليل علامات الوقف والضبط في رسم القرآن الكريم (على طريقة مصحف المدينة النبوية، وهي التي في نص تنزيل)،
 * يُعرض كل رمز بخط القراءة نفسه مع مثال من القرآن وشرح موجز.
 */
public class QuranGuideActivity extends BaseScreen {
    private Typeface qf;

    @Override String screenTitle() { return "دليل علامات الوقف والضبط"; }

    @Override void render() {
        qf = Fonts.typeface(this, "q");

        LinearLayout intro = noteCard();
        intro.addView(Ui.text(this, "هذه الرموز مكتوبة فوق الكلمات وبينها في القرآن الكريم لتدلّ القارئ على مواضع الوقف، "
                + "وعلى كيفية نطق بعض الحروف. معرفتها تعين على القراءة الصحيحة.", 14, false, Color.parseColor("#5C4410")));
        box.addView(intro);

        String sec = "";
        for (Mark m : MARKS) {
            if (!m.section.equals(sec)) { sec = m.section; section(sec); }
            row(m.sym, m.name, m.desc, m.example);
        }

        LinearLayout tip = noteCard();
        tip.addView(Ui.text(this, "تنبيه: الأمثلة من القرآن الكريم، وتعلّم أحكام التجويد يكون بالتلقي من قارئ متقن.", 13, false, Color.parseColor("#5C4410")));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.setMargins(0, Ui.dp(this, 14), 0, 0);
        box.addView(tip, tl);
    }

    // ---------------------------------------------------------------- بيانات الرموز
    /** رمز من رموز الرسم: chars ما يدلّ عليه في نص تنزيل (فارغ = لا يُكشف تلقائياً) */
    static final class Mark {
        final String section, sym, name, desc, example, chars;
        Mark(String section, String sym, String name, String desc, String example, String chars) {
            this.section = section; this.sym = sym; this.name = name; this.desc = desc; this.example = example; this.chars = chars;
        }
    }

    private static final String W = "أولاً: علامات الوقف", D = "ثانياً: علامات الضبط", H = "ثالثاً: الحركات والتنوين";
    static final Mark[] MARKS = {
            new Mark(W, "ـۘ", "الوقف لازم", "يجب الوقف هنا، لأن الوصل قد يغيّر المعنى.", "إِنَّمَا يَسْتَجِيبُ ٱلَّذِينَ يَسْمَعُونَ ۘ وَٱلْمَوْتَىٰ يَبْعَثُهُمُ ٱللَّهُ", "\u06D8"),
            new Mark(W, "ـۙ", "الوقف ممنوع", "لا يُوقف هنا؛ فإن وقفت لضرورة فأعد الوصل من قبلها.", "ٱلَّذِينَ تَتَوَفَّىٰهُمُ ٱلْمَلَٰٓئِكَةُ طَيِّبِينَ ۙ يَقُولُونَ", "\u06D9"),
            new Mark(W, "ـۚ", "الوقف جائز", "الوقف والوصل سواء.", "نَّحْنُ نَقُصُّ عَلَيْكَ نَبَأَهُم بِٱلْحَقِّ ۚ إِنَّهُمْ فِتْيَةٌ", "\u06DA"),
            new Mark(W, "ـۖ", "الوصل أولى", "يجوز الوقف، والوصل أفضل.", "وَإِن يَمْسَسْكَ ٱللَّهُ بِضُرٍّ فَلَا كَاشِفَ لَهُۥٓ إِلَّا هُوَ ۖ", "\u06D6"),
            new Mark(W, "ـۗ", "الوقف أولى", "يجوز الوصل، والوقف أفضل.", "قُل رَّبِّىٓ أَعْلَمُ بِعِدَّتِهِم مَّا يَعْلَمُهُمْ إِلَّا قَلِيلٌ ۗ", "\u06D7"),
            new Mark(W, "ـۛـ", "تعانق الوقف", "نقاط ثلاث في موضعين: يُوقف على أحدهما لا على كليهما.", "ذَٰلِكَ ٱلْكِتَٰبُ لَا رَيْبَ ۛ فِيهِ ۛ هُدًى لِّلْمُتَّقِينَ", "\u06DB"),
            new Mark(W, "ـۜ", "السكتة", "سكتة لطيفة بلا تنفّس، ثم يُكمل (في رواية حفص في أربعة مواضع).", "وَلَمْ يَجْعَل لَّهُۥ عِوَجَا ۜ قَيِّمًا", "SAKTA"),
            new Mark(W, "۩", "موضع السجدة", "تُستحب السجدة عند تلاوة الآية، وتجب في سور العزائم الأربع.", "", "\u06E9"),
            new Mark(W, "﴿١﴾", "نهاية الآية", "رقم الآية داخل الزخرفة، والوقف على رؤوس الآي سنّة.", "", ""),
            new Mark(W, "۞", "علامة الحزب", "بداية حزب أو ربع حزب (القرآن ستون حزباً، وكل حزب أربعة أرباع)، تُعين على تقسيم القراءة.", "", "\u06DE"),
            new Mark(D, "ٱ", "همزة الوصل", "تُنطق في أول الكلام، وتسقط عند الوصل بما قبلها.", "ٱلْحَمْدُ لِلَّهِ ﴿ ثم ﴾ وَٱلْحَمْدُ", "\u0671"),
            new Mark(D, "ذَٰ", "الألف الصغيرة", "ألف تُلفظ ولا تُكتب كاملة.", "ٱلرَّحْمَٰنِ · ذَٰلِكَ", "\u0670"),
            new Mark(D, "ـ۟", "الصفر المستدير", "فوق حرف علّة: الحرف زائد لا يُلفظ وصلاً ولا وقفاً.", "قَالُوا۟ · أُو۟لَٰٓئِكَ", "\u06DF"),
            new Mark(D, "ـ۠", "الصفر المستطيل", "فوق ألف: تُلفظ عند الوقف وتسقط عند الوصل.", "أَنَا۠", "\u06E0"),
            new Mark(D, "ـۥ ـۦ", "الواو والياء الصغيرتان", "حرف مدّ يُلفظ ولا يُكتب، ويُمدّ حركتين (مدّ الصلة).", "إِنَّهُۥ · بِهِۦ", "\u06E5\u06E6"),
            new Mark(D, "ـٓ", "علامة المدّ", "مدّ زائد على المدّ الطبيعي (أربع حركات أو ستّ أو خمس على قدر نوعه).", "جَآءَ · ٱلضَّآلِّينَ", "\u0653"),
            new Mark(D, "ـۢ", "الميم الصغيرة", "فوق النون أو التنوين: تُقلب النون ميماً عند الباء (الإقلاب).", "مِنۢ بَعْدِ · سَمِيعٌۢ بَصِيرٌ", "\u06E2"),
            new Mark(D, "ـۜ", "السين فوق الصاد", "تُقرأ سيناً في رواية حفص.", "وَيَبْصُۜطُ · بَصْۜطَةً", "SIN"),
            new Mark(D, "ـ۬", "النقطة المطموسة", "تسهيل الهمزة: تُنطق بين الهمزة والألف.", "ءَا۬عْجَمِىٌّ", "\u06EC"),
            new Mark(D, "بًۭ", "التنوين المتتابع", "حركتا التنوين متتابعتان: يُدغم التنوين أو يُخفى في الحرف الذي بعده.", "هُدًۭى لِّلْمُتَّقِينَ", "\u06ED"),
            new Mark(D, "لّ", "الشدّة", "الحرف مشدّد (حرفان: الأول ساكن والثاني متحرك). وإذا جاءت على الحرف التالي لنون ساكنة أو تنوين دلّت على الإدغام.", "مِن رَّبِّهِمْ", "\u0651"),
            new Mark(D, "ـْ", "السكون", "الحرف ساكن يُنطق بلا حركة. وخلوّ الحرف منه يدلّ على أنه لا يُظهر (إدغام أو إخفاء).", "أَنْعَمْتَ", ""),
            new Mark(D, "ـ۪", "الإمالة", "تُنطق الفتحة مائلة نحو الكسرة والألف نحو الياء، وهي في رواية حفص في كلمة واحدة.", "بِسْمِ ٱللَّهِ مَجْر۪ىٰهَا وَمُرْسَىٰهَا", "\u06EA"),
            new Mark(D, "ـ۫", "الإشمام", "ضمّ الشفتين مع النون المدغمة دون صوت، إشارة إلى ضمّها، في كلمة واحدة في سورة يوسف.", "مَا لَكَ لَا تَأْمَ۫نَّا عَلَىٰ يُوسُفَ", "\u06EB"),
            new Mark(H, "ـَ ـُ ـِ", "الفتحة والضمة والكسرة", "الحركات القصيرة فوق الحرف وتحته.", "بِسْمِ", ""),
            new Mark(H, "ـً ـٌ ـٍ", "التنوين", "نون ساكنة زائدة تُلفظ في آخر الاسم ولا تُكتب. إذا رُكّبت الحركتان فوق بعضهما فالتنوين مُظهَر، "
                    + "وإذا تتابعتا (إحداهما بعد الأخرى) فهو مُدغم أو مُخفى بحسب الحرف التالي.", "غَفُورٌ رَّحِيمٌ", ""),
    };

    /** هل الحرف ch في الكلمة رمزُ هذا الوجه؟ (السين الصغيرة: بعد الصاد سين، ومنفردة سكتة) */
    static boolean hit(Mark m, String word) {
        if (m.chars.isEmpty()) return false;
        if (m.chars.equals("SAKTA") || m.chars.equals("SIN")) {
            int i = word.indexOf('\u06DC');
            if (i < 0) return false;
            boolean afterSad = false;
            for (int k = i - 1; k >= 0; k--) {
                char c = word.charAt(k);
                if (c >= '\u064B' && c <= '\u065F') continue;   // حركة
                afterSad = c == '\u0635';
                break;
            }
            return m.chars.equals("SIN") == afterSad && (afterSad || word.replaceAll("[^\\u0621-\\u064A\\u0671-\\u06D3]", "").isEmpty());
        }
        for (int k = 0; k < m.chars.length(); k++) if (word.indexOf(m.chars.charAt(k)) >= 0) return true;
        return false;
    }

    /** «علامات الوقف والضبط للآية»: الرموز الموجودة في الآية مع شرحها ومثالها من الآية نفسها */
    static void ayahMarks(android.app.Activity a, String ayah, String title) {
        String[] words = ayah.trim().split("\\s+");
        Typeface qf = Fonts.typeface(a, "q");
        LinearLayout box = Ui.vbox(a);
        int p = Ui.dp(a, 18);
        box.setPadding(p, p, p, Ui.dp(a, 8));
        box.addView(Ui.text(a, "📘 علامات الوقف والضبط للآية", 19, true, Ui.GREEN));
        TextView sub = Ui.text(a, title, 13, false, Ui.MUTED);
        box.addView(sub);
        int found = 0;
        for (Mark m : MARKS) {
            String ex = null;
            for (int i = 0; i < words.length && ex == null; i++) {
                if (!hit(m, words[i])) continue;
                boolean stop = m.section.equals(W);
                // علامة الوقف كلمة منفردة: يُعرض معها ما قبلها
                ex = stop && i > 0 ? words[i - 1] + " " + words[i] : words[i];
            }
            if (ex == null) continue;
            found++;
            LinearLayout r = Ui.hbox(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 10));
            TextView s = Ui.text(a, m.sym, 26, false, Ui.GREEN);
            s.setTypeface(qf);
            s.setGravity(Gravity.CENTER);
            s.setBackground(HomeUi.rounded(a, Color.parseColor(Ui.night ? "#1F3A2C" : "#E6F0EA"), 12));
            r.addView(s, new LinearLayout.LayoutParams(Ui.dp(a, 62), Ui.dp(a, 54)));
            LinearLayout t = Ui.vbox(a);
            t.setPadding(Ui.dp(a, 12), 0, 0, 0);
            t.addView(Ui.text(a, m.name, 16, true, Ui.INK));
            TextView d = Ui.text(a, m.desc, 13, false, Ui.MUTED);
            d.setLineSpacing(0, 1.15f);
            t.addView(d);
            TextView e = Ui.text(a, "في الآية: " + ex, 18, false, Ui.GREEN);
            e.setTypeface(qf);
            e.setTextDirection(android.view.View.TEXT_DIRECTION_RTL);
            t.addView(e);
            r.addView(t, Ui.weight(1));
            box.addView(r);
        }
        sub.setText(title + " — " + (found == 0 ? "لا توجد فيها علامات وقف أو ضبط خاصة غير الحركات" : Ui.count(found, "علامة", "علامتان", "علامات")));
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(box);
        new android.app.AlertDialog.Builder(a).setView(sv)
                .setPositiveButton("الدليل الكامل", (dd, w) -> a.startActivity(new android.content.Intent(a, QuranGuideActivity.class)))
                .setNegativeButton("إغلاق", null).show();
    }

    private void section(String t) {
        TextView h = HomeUi.sectionTitle(this, t);
        box.addView(h);
    }

    private void row(String sym, String name, String desc, String example) {
        LinearLayout card = Ui.card(this);
        LinearLayout r = Ui.hbox(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView s = Ui.text(this, sym, 30, false, Ui.GREEN);
        s.setTypeface(qf);
        s.setGravity(Gravity.CENTER);
        s.setBackground(HomeUi.rounded(this, Color.parseColor(Ui.night ? "#1F3A2C" : "#E6F0EA"), 14));
        r.addView(s, new LinearLayout.LayoutParams(Ui.dp(this, 76), Ui.dp(this, 64)));
        LinearLayout t = Ui.vbox(this);
        t.setPadding(Ui.dp(this, 12), 0, 0, 0);
        t.addView(Ui.text(this, name, 16, true, Ui.INK));
        TextView d = Ui.text(this, desc, 14, false, Ui.MUTED);
        d.setLineSpacing(0, 1.2f);
        t.addView(d);
        r.addView(t, Ui.weight(1));
        card.addView(r);
        if (!example.isEmpty()) {
            TextView ex = Ui.text(this, example, 20, false, Ui.INK);
            ex.setTypeface(qf);
            ex.setTextDirection(android.view.View.TEXT_DIRECTION_RTL);
            ex.setPadding(0, Ui.dp(this, 8), 0, 0);
            ex.setText(Content.jalala(example, Ui.night ? Color.parseColor("#FF7A7A") : Color.parseColor("#C62828")));
            card.addView(ex);
        }
        box.addView(card);   // كانت البطاقة تُبنى ولا تُضاف إلى الصفحة، فتظهر العناوين وحدها
    }
}
