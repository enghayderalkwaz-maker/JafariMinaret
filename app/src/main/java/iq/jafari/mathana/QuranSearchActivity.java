package iq.jafari.mathana;

import android.content.Intent;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * البحث في نص القرآن بكلمة أو عدة كلمات (تُطابَق كلها في الآية) أو باسم السورة.
 * يتجاهل التشكيل والهمزات والألف الخنجرية، فـ«العالمين» تطابق «ٱلْعَٰلَمِينَ».
 */
public class QuranSearchActivity extends BaseScreen {
    private EditText q;
    private LinearLayout results;
    private static String[][] keys; // [سورة][آية] نص مُطبَّع
    private String last = null;     // آخر بحث (يُعاد عند الرجوع من القارئ)
    static final int MAX = 300;

    @Override String screenTitle() { return "البحث في القرآن"; }

    /** تطبيع للبحث: حذف التشكيل والعلامات والألفات، وتوحيد الياء والهاء والواو */
    static String key(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            // الرسم العثماني: «وٰ» تُقرأ ألفاً (الصلوٰة = الصلاة، الزكوٰة = الزكاة) فتُهمل كالألف
            if (ch == 'و' && i + 1 < s.length() && s.charAt(i + 1) == '\u0670') { i++; continue; }
            if ((ch >= 'ً' && ch <= 'ٟ') || ch == 'ٰ' || (ch >= 'ۖ' && ch <= 'ۭ') || ch == 'ـ') continue;
            switch (ch) {
                case 'ٱ': case 'أ': case 'إ': case 'آ': case 'ا': case 'ء': continue; // الألف والهمزة تُهمل
                case 'ى': case 'ئ': b.append('ي'); break;
                case 'ؤ': b.append('و'); break;
                case 'ة': b.append('ه'); break;
                case ' ': case ' ': b.append(' '); break;
                default: b.append(ch);
            }
        }
        return b.toString().replaceAll("\\s+", " ").trim();
    }

    @Override void render() {
        LinearLayout c = Ui.card(this);
        q = new EditText(this);
        q.setHint("اكتب كلمة أو كلمات أو اسم سورة…");
        q.setSingleLine(true);
        q.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        q.setOnEditorActionListener((v, id, ev) -> { search(); return true; });
        c.addView(q);
        c.addView(Ui.primary(this, "🔎 بحث", v -> search()));
        c.addView(Ui.text(this, "الكلمات المتعددة تُبحث معاً في الآية نفسها. التشكيل والهمزات لا تؤثر. النص بالرسم العثماني، والتطبيق يطابق الإملاء الحديث معه (الصلاة = الصلوٰة). "
                + "وإن لم تجد كلمة فجرّب جزءاً منها.", 12, false, Ui.MUTED));
        box.addView(c);
        results = Ui.vbox(this);
        box.addView(results);
        if (last != null) { q.setText(last); search(); }
    }

    private void search() {
        String text = q.getText().toString().trim();
        results.removeAllViews();
        if (text.isEmpty()) return;
        last = text;
        TextView wait = Ui.text(this, "جارٍ البحث…", 14, false, Ui.MUTED);
        results.addView(wait);
        new Thread(() -> {
            List<int[]> hits = new ArrayList<>();
            List<Content.Surah> surahHits = new ArrayList<>();
            int total = 0;
            String err = null;
            try {
                List<Content.Surah> ss = Content.surahs(this);
                if (keys == null) {
                    String[][] k = new String[115][];
                    for (Content.Surah s : ss) {
                        String[] a = Content.surahAyat(this, s.n);
                        k[s.n] = new String[a.length];
                        for (int i = 0; i < a.length; i++) k[s.n][i] = key(a[i]);
                    }
                    keys = k;
                }
                String qk = key(text);
                String qn = Ui.norm(text).replace("سورة", "").trim();
                for (Content.Surah s : ss) if (!qn.isEmpty() && Ui.norm(s.name).contains(qn)) surahHits.add(s);
                String[] words = qk.split(" ");
                List<int[]> loose = new ArrayList<>();
                for (Content.Surah s : ss) {
                    String[] a = keys[s.n];
                    for (int i = 0; i < a.length; i++) {
                        if (a[i].contains(qk)) { total++; if (hits.size() < MAX) hits.add(new int[]{s.n, i + 1}); continue; }
                        if (words.length < 2) continue;
                        boolean all = true;
                        for (String w : words) if (!w.isEmpty() && !a[i].contains(w)) { all = false; break; }
                        if (all) { total++; if (loose.size() < MAX) loose.add(new int[]{s.n, i + 1}); }
                    }
                }
                // العبارة كما كُتبت أولاً، ثم الآيات التي فيها الكلمات متفرقة
                for (int[] h : loose) if (hits.size() < MAX) hits.add(h);
            } catch (Exception e) { err = e.getMessage(); }
            final int ft = total;
            final String fe = err;
            runOnUiThread(() -> show(text, hits, surahHits, ft, fe));
        }).start();
    }

    private void show(String text, List<int[]> hits, List<Content.Surah> surahHits, int total, String err) {
        results.removeAllViews();
        if (err != null) { results.addView(Ui.text(this, "خطأ: " + err, 14, false, Ui.RED)); return; }
        for (Content.Surah s : surahHits) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, "📖 سورة " + s.name, 16, true, Ui.GREEN));
            c.addView(Ui.text(this, s.ayahs + " آية — اضغط للفتح", 13, false, Ui.MUTED));
            c.setOnClickListener(v -> startActivity(new Intent(this, ReaderActivity.class).putExtra("surah", s.n)));
            results.addView(c);
        }
        results.addView(Ui.text(this, total == 0 ? "لا توجد آيات تطابق «" + text + "»."
                : "عدد الآيات: " + total + (total > MAX ? " (يُعرض أول " + MAX + ")" : ""), 14, true, Ui.INK));
        try {
            List<Content.Surah> ss = Content.surahs(this);
            for (int[] h : hits) {
                String ay = Content.surahAyat(this, h[0])[h[1] - 1];
                LinearLayout c = Ui.card(this);
                c.addView(Ui.text(this, "سورة " + ss.get(h[0] - 1).name + " — الآية " + h[1], 13, true, Ui.GREEN));
                TextView at = Ui.text(this, ay, 19, false, Ui.INK);
                at.setTypeface(Fonts.typeface(this, "q"));
                c.addView(at);
                c.setOnClickListener(v -> startActivity(new Intent(this, ReaderActivity.class).putExtra("surah", h[0]).putExtra("ayah", h[1])));
                results.addView(c);
            }
        } catch (Exception ignored) { }
    }
}
