package iq.jafari.mathana;

import android.content.Intent;
import android.graphics.Color;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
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

    // ---------------------------------------------------------------- تلوين الكلمات المطابقة
    /** مثل key() لكنه يحفظ لكل حرف مُطبَّع موضعه في النص الأصلي */
    static String keyMap(String s, List<Integer> map) {
        StringBuilder b = new StringBuilder(s.length());
        map.clear();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == 'و' && i + 1 < s.length() && s.charAt(i + 1) == '\u0670') { i++; continue; }
            if ((ch >= 'ً' && ch <= 'ٟ') || ch == 'ٰ' || (ch >= 'ۖ' && ch <= 'ۭ') || ch == 'ـ') continue;
            char out;
            switch (ch) {
                case 'ٱ': case 'أ': case 'إ': case 'آ': case 'ا': case 'ء': continue;
                case 'ى': case 'ئ': out = 'ي'; break;
                case 'ؤ': out = 'و'; break;
                case 'ة': out = 'ه'; break;
                default: out = Character.isWhitespace(ch) || ch == '\u00A0' ? ' ' : ch;
            }
            if (out == ' ' && (b.length() == 0 || b.charAt(b.length() - 1) == ' ')) continue; // دمج المسافات
            b.append(out);
            map.add(i);
        }
        return b.toString();
    }

    private static boolean isAlifLike(char ch) {
        return ch == 'ٱ' || ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ا' || ch == 'ء';
    }

    /** يلوّن كل مواضع العبارة (أو كل كلمة منها إن كانت متفرقة) في نص الآية */
    static CharSequence highlight(String ayah, String query) {
        List<Integer> map = new ArrayList<>();
        String norm = keyMap(ayah, map);
        String qk = key(query);
        if (qk.isEmpty()) return ayah;
        List<String> needles = new ArrayList<>();
        if (norm.contains(qk)) needles.add(qk);
        else for (String w : qk.split(" ")) if (!w.isEmpty()) needles.add(w);
        SpannableString sp = new SpannableString(ayah);
        int fg = Color.parseColor("#C0392B"), bg = Color.parseColor("#FFF1B8");
        for (String nd : needles) {
            int from = 0;
            while (true) {
                int at = norm.indexOf(nd, from);
                if (at < 0) break;
                int endN = at + nd.length(); // حصري
                int start = map.get(at);
                // الرجوع لتضمين الألف/الهمزة المحذوفة في بداية الكلمة (ٱلْعَٰلَمِينَ)
                while (start > 0 && isAlifLike(ayah.charAt(start - 1))) start--;
                // التقدم لتضمين التشكيل والألفات التابعة لآخر حرف
                int end = endN < map.size() ? map.get(endN) : ayah.length();
                if (endN < map.size() && norm.charAt(endN) == ' ') end = map.get(endN);
                while (end > start && Character.isWhitespace(ayah.charAt(end - 1))) end--;
                if (end > start) {
                    sp.setSpan(new ForegroundColorSpan(fg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sp.setSpan(new BackgroundColorSpan(bg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                from = at + Math.max(1, nd.length());
            }
        }
        return sp;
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
                at.setText(highlight(ay, text));
                c.addView(at);
                c.setOnClickListener(v -> startActivity(new Intent(this, ReaderActivity.class).putExtra("surah", h[0]).putExtra("ayah", h[1])));
                results.addView(c);
            }
        } catch (Exception ignored) { }
    }
}
