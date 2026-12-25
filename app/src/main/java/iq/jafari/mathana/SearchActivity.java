package iq.jafari.mathana;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import iq.jafari.mathana.core.Models.AudioItem;

/**
 * البحث في التطبيق كله باسم الشيء: الأدعية والزيارات والمناجاة والأعمال، وأسماء السور،
 * والأصوات المنزّلة، وأقسام التطبيق نفسها. الناس تعرف اسم الدعاء، لا القسم الذي هو فيه.
 */
public class SearchActivity extends Activity {
    private static final class Hit {
        String icon, title, sub, key;
        int rank;
        Runnable open;
    }

    private final List<Hit> all = new ArrayList<>();
    private LinearLayout results;
    private TextView count;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.header(this, "البحث", true);
        root.addView(top);
        LinearLayout box = Ui.vbox(this);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p, p, 0);
        EditText q = new EditText(this);
        q.setHint("ابحث: دعاء كميل، سورة يس، زيارة عاشوراء…");
        q.setTextSize(20 * Ui.scale);
        q.setSingleLine(true);
        q.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        android.graphics.drawable.GradientDrawable g = HomeUi.rounded(this, Ui.CARD, 22);
        g.setStroke(Math.max(2, Ui.dp(this, 2)), Ui.GREEN);
        q.setBackground(g);
        q.setTextDirection(View.TEXT_DIRECTION_RTL);
        box.addView(q, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        count = Ui.text(this, "", 13, false, Ui.MUTED);
        count.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 4));
        box.addView(count);
        root.addView(box);
        ScrollView sc = new ScrollView(this);
        results = Ui.vbox(this);
        results.setPadding(p, 0, p, p);
        sc.addView(results);
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        Ui.fitSystemBars(root, top, sc);
        build();
        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void afterTextChanged(Editable s) { show(s.toString()); }
        });
        String pre = getIntent().getStringExtra("q");
        if (pre != null) q.setText(pre);
        else show("");
        q.requestFocus();
        q.postDelayed(() -> {
            InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (im != null) im.showSoftInput(q, InputMethodManager.SHOW_IMPLICIT);
        }, 250);
    }

    /** توحيد الكتابة للبحث: بلا حركات ولا تطويل، والهمزات ألفاً، والتاء المربوطة هاءً، والألف المقصورة ياءً */
    static String norm(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if ((ch >= '\u064B' && ch <= '\u065F') || ch == '\u0670' || ch == '\u0640' || (ch >= '\u06D6' && ch <= '\u06ED')) continue;
            if (ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ٱ') ch = 'ا';
            else if (ch == 'ة') ch = 'ه';
            else if (ch == 'ى') ch = 'ي';
            else if (ch == 'ؤ') ch = 'و';
            else if (ch == 'ئ') ch = 'ي';
            b.append(Character.toLowerCase(ch));
        }
        return b.toString().replaceAll("\\s+", " ").trim();
    }

    private void add(String icon, String title, String sub, String extra, Runnable open) {
        Hit h = new Hit();
        h.icon = icon; h.title = title; h.sub = sub; h.open = open;
        h.key = norm(title + " " + (extra == null ? "" : extra));
        all.add(h);
    }

    private void tab(int t) { MainActivity.openTab(this, t); finish(); }

    private void build() {
        // أقسام التطبيق نفسها
        add("home", "الرئيسية «يومي»", "المواقيت والشمس واليوم", "يومي", () -> tab(0));
        add("dome", "جامعي", "إعلانات الجامع وختمته", "جامع الجامع مسجد اعلانات اعلان حسينيه", () -> tab(1));
        add("grid", "المزيد", "جميع الأقسام", "اقسام", () -> tab(2));
        add("sliders", "الضبط", "الإعدادات وحجم الخط والموقع", "اعدادات حجم الخط الموقع المدينه", () -> tab(3));
        add("cal", "التقويم الهجري", "الأشهر والمناسبات والمواقيت", "رزنامه تقويم مناسبات مواقيت الصلاه اوقات", () -> tab(4));
        add("music", "الأصوات والمؤذنون", "الملفات المنزّلة وإضافة صوت", "مؤذن اصوات صوت ملفات", () -> tab(5));
        add("speaker", "الأذان والبرنامج", "الأذان على الهاتف وبرنامج التشغيل", "اذان برنامج تشغيل مئذنه", () -> tab(6));
        add("tv", "ما تقدّمه شاشة الجامع", "ما تعرضه الشاشة في كل وقت وموسم", "شاشه تلفاز تلفزيون عرض جامع مسجد ميزات خصائص", () -> go(TvFeaturesActivity.class));
        add("bookopen", "دليل علامات الوقف والضبط", "رموز القرآن الكريم وحركاته", "وقف لازم جائز ممنوع سكته ضبط تجويد حركات علامات رموز مصحف", () -> go(QuranGuideActivity.class));
        add("moon", "إمساكية رمضان", "الإمساك والفجر والمغرب", "امساكيه رمضان امساك افطار", () -> go(ImsakiyaActivity.class));
        add("qibla", "اتجاه القبلة", "اتجاه الكعبة المشرفة", "قبله كعبه", () -> go(QiblaActivity.class));
        add("tasbih", "المسبحة والأوراد", "التسبيح وأورادي اليومية", "سبحه تسبيح اوراد ورد اذكار اذكاري", () -> go(TasbihActivity.class));
        add("users", "الختمة الجماعية", "ختمة لكل المؤمنين", "ختمه جماعيه", () -> go(GlobalKhatmaActivity.class));
        add("bookopen", "ختمة الجامع", "أجزاء ختمة جامعك", "ختمه جامع", () -> go(MosqueKhatmaActivity.class));
        add("heart", "الصلاة على محمد وآل محمد", "عدّاد الصلوات", "صلوات صلاه على محمد", () -> go(SalawatActivity.class));
        add("search", "البحث في القرآن", "ابحث عن كلمة في الآيات", "بحث قران ايه", () -> go(QuranSearchActivity.class));
        add("list", "الأجزاء والأحزاب", "قراءة القرآن بالجزء والحزب", "جزء حزب اجزاء", () -> go(QuranPartsActivity.class));
        add("headphones", "الختمة المسموعة", "تلاوة القرآن كاملاً", "ختمه مسموعه تلاوه", () -> go(QuranRadioActivity.class));
        add("convert", "محوّل التاريخ", "هجري وميلادي", "تحويل تاريخ هجري ميلادي", () -> go(DateConvertActivity.class));
        add("sun", "صلاة الآيات", "الخسوف والكسوف", "خسوف كسوف ايات", () -> go(AyatActivity.class));
        add("clock", "عدّاد الركعات", "حتى لا تسهو في الصلاة", "ركعات", () -> go(RakaActivity.class));
        add("chart", "سجل القضاء", "الصلوات والصيام الفائتة", "قضاء فائته", () -> go(FaraidActivity.class));
        add("kaaba", "مناسك الحج", "حسب فتاوى السيد السيستاني", "حج", () -> HajjActivity.openKind(this, "hajj"));
        add("walk", "مناسك العمرة", "حسب فتاوى السيد السيستاني", "عمره", () -> HajjActivity.openKind(this, "umrah"));
        add("info", "الاستفتاءات الشرعية", "أرسل سؤالك لمكتب المرجع", "استفتاء فتوى سؤال", () -> go(IstiftaActivity.class));
        add("heart", "ذكرى الأحباب", "إهداء الثواب لمن رحلوا", "ذكرى احباب متوفي", () -> go(AhibbaActivity.class));
        add("walk", "رفيق المشّاية", "زيارة الأربعين", "مشايه اربعين مشي", () -> go(MashaActivity.class));
        add("image", "تصميم بطاقة نعي أو دعوة", "بطاقات النعي والمجالس", "نعي دعوه بطاقه مجلس فاتحه", () -> go(PosterListActivity.class));
        // الأدعية والزيارات والمناجاة والأعمال…
        try {
            Map<String, String> cats = Content.categories(this);
            for (Content.Item it : Content.items(this)) {
                String cat = cats.get(it.cat);
                final String id = it.id;
                add("dua", it.title, cat == null ? "" : cat, it.titleEn,
                        () -> startActivity(new Intent(this, ReaderActivity.class).putExtra("id", id)));
            }
        } catch (Exception ignored) { }
        // السور
        try {
            for (Content.Surah s : Content.surahs(this)) {
                final int n = s.n;
                add("quran", "سورة " + s.name, "القرآن الكريم · " + HomeUi.ar(String.valueOf(s.ayahs)) + " آية", s.name,
                        () -> startActivity(new Intent(this, ReaderActivity.class).putExtra("surah", n)));
            }
        } catch (Exception ignored) { }
        // الأصوات المنزّلة
        try {
            for (AudioItem a : Store.get(this).library) {
                String cat = a.category >= 0 && a.category < AudioItem.CATEGORIES.length ? AudioItem.CATEGORIES[a.category] : "";
                add("headphones", a.title, "الأصوات المنزّلة · " + cat, cat, () -> tab(5));
            }
        } catch (Exception ignored) { }
    }

    private void go(Class<?> k) { startActivity(new Intent(this, k)); }

    private void show(String query) {
        results.removeAllViews();
        String q = norm(query);
        if (q.isEmpty()) {
            count.setText("اكتب اسم ما تبحث عنه، ولو جزءاً منه.");
            return;
        }
        List<Hit> hits = new ArrayList<>();
        for (Hit h : all) {
            int i = h.key.indexOf(q);
            if (i < 0) {
                // كل كلمات البحث موجودة ولو بترتيب آخر
                boolean allWords = true;
                for (String w : q.split(" ")) if (!w.isEmpty() && !h.key.contains(w)) { allWords = false; break; }
                if (!allWords) continue;
                h.rank = 3;
            } else h.rank = i == 0 ? 0 : (h.key.charAt(i - 1) == ' ' ? 1 : 2);
            hits.add(h);
        }
        java.util.Collections.sort(hits, (a, b) -> a.rank != b.rank ? a.rank - b.rank : a.title.length() - b.title.length());
        count.setText(hits.isEmpty() ? "لا نتائج. جرّب كلمة أقصر، مثل «كميل» أو «عاشوراء»."
                : HomeUi.ar(String.valueOf(hits.size())) + " نتيجة — اضغط على النتيجة لفتحها");
        LinearLayout card = HomeUi.card(this);
        int n = 0;
        for (Hit h : hits) {
            if (n++ >= 60) break;
            if (n > 1) card.addView(HomeUi.line(this));
            card.addView(HomeUi.listRow(this, h.icon, Ui.GREEN, h.title, h.sub, HomeUi.icon(this, "chev", Ui.MUTED, 18), v -> h.open.run()));
        }
        if (!hits.isEmpty()) results.addView(card);
    }
}
