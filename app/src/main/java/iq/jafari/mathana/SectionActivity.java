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
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import iq.jafari.mathana.core.Models.AudioItem;

/** قائمة قسم من المكتبة: سور القرآن، أو فئة أدعية/زيارات، أو المؤذنون — مع بحث */
public class SectionActivity extends Activity {
    public static final String QURAN = "quran", MUEZZINS = "muezzins";

    private static final class Row {
        String title, sub, id; int surah; Content.CatalogEntry entry; AudioItem local; boolean bookmarks; Class<?> screen; int importCat = -1;
    }

    private final List<Row> all = new ArrayList<>();
    private final List<Row> shown = new ArrayList<>();
    private BaseAdapter adapter;
    private String cat;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        cat = getIntent().getStringExtra("cat");
        String title = getIntent().getStringExtra("title");
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.header(this, title == null ? "المكتبة" : title, true);
        root.addView(top);
        EditText search = new EditText(this);
        search.setHint("بحث…");
        search.setSingleLine(true);
        int p = Ui.dp(this, 12);
        LinearLayout sbox = Ui.vbox(this);
        sbox.setPadding(p, Ui.dp(this, 6), p, 0);
        sbox.addView(search);
        root.addView(sbox);
        ListView list = new ListView(this);
        list.setDividerHeight(Ui.dp(this, 1));
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        Ui.fitSystemBars(root, top, list);

        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int i) { return shown.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View v, ViewGroup parent) {
                Row r = shown.get(i);
                LinearLayout row = Ui.vbox(SectionActivity.this);
                int pp = Ui.dp(SectionActivity.this, 14);
                row.setPadding(pp, Ui.dp(SectionActivity.this, 10), pp, Ui.dp(SectionActivity.this, 10));
                row.addView(Ui.text(SectionActivity.this, r.title, 17, true, Color.BLACK));
                if (r.sub != null && !r.sub.isEmpty()) row.addView(Ui.text(SectionActivity.this, r.sub, 13, false, Ui.MUTED));
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, pos, id) -> open(shown.get(pos)));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void afterTextChanged(Editable s) { filter(s.toString()); }
        });
        load();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (MUEZZINS.equals(cat) || QURAN.equals(cat)) load();
    }

    private void load() {
        new Thread(() -> {
            List<Row> rows = new ArrayList<>();
            String err = null;
            try {
                if (QURAN.equals(cat)) {
                    Object[][] tools = {
                            {"📚 الأجزاء والأحزاب", "قراءة الجزء أو الحزب، وتنزيل صوته بالقارئ المختار", QuranPartsActivity.class},
                            {"🔎 البحث في نص القرآن", "بكلمة أو كلمات أو باسم السورة", QuranSearchActivity.class},
                            {"🎧 الختمة المسموعة المبرمجة", "جزء أو حزب كل يوم في وقت تحدده، من مكبّر الجامع", QuranRadioActivity.class}};
                    for (Object[] t : tools) {
                        Row r = new Row();
                        r.title = (String) t[0]; r.sub = (String) t[1]; r.screen = (Class<?>) t[2];
                        rows.add(r);
                    }
                    int nb = QuranTools.bookmarks(this).size();
                    if (nb > 0) {
                        Row r = new Row();
                        r.bookmarks = true;
                        r.title = "🔖 العلامات المرجعية";
                        r.sub = nb + " علامة";
                        rows.add(r);
                    }
                    for (Content.Surah s : Content.surahs(this)) {
                        Row r = new Row();
                        r.surah = s.n;
                        r.title = s.n + ". سورة " + s.name;
                        int have = Media.linked(this, "Q:" + s.n).size();
                        r.sub = s.ayahs + " آية" + (have > 0 ? " · 🔊 " + have + " تلاوة محفوظة" : "");
                        rows.add(r);
                    }
                } else if (MUEZZINS.equals(cat)) {
                    Row imp = new Row();
                    imp.importCat = 0;
                    imp.title = "📂 إضافة مؤذن من ملف في هاتفك";
                    imp.sub = "اختر ملف الأذان (mp3 أو غيره) من ذاكرة الهاتف أو الواتساب أو التنزيلات";
                    rows.add(imp);
                    for (AudioItem a : Store.get(this).library) {
                        if (a.category != 0) continue;
                        Row r = new Row(); r.local = a; r.title = a.title; r.sub = "✓ محفوظ في الهاتف · " + Ui.dur(a.durationMs);
                        rows.add(r);
                    }
                    for (Content.CatalogEntry e : Content.catalog(this)) {
                        if (!"muezzin".equals(e.kind)) continue;
                        boolean have = !Media.linked(this, "M:" + e.id).isEmpty();
                        if (have) continue;
                        Row r = new Row(); r.entry = e; r.title = e.name; r.sub = "⬇ اضغط للتنزيل والحفظ";
                        rows.add(r);
                    }
                } else {
                    Row imp = new Row();
                    String ttl = getIntent().getStringExtra("title");
                    imp.importCat = ttl != null && ttl.contains("زيار") ? 3 : 2;
                    imp.title = "📂 إضافة ملف صوتي من هاتفك";
                    imp.sub = "يُحفظ في المكتبة ويُستعمل في البرامج. لربط صوت بدعاء معيّن افتح الدعاء ثم «🔊 الصوت».";
                    rows.add(imp);
                    for (Content.Item it : Content.items(this)) {
                        if (!it.cat.equals(cat)) continue;
                        Row r = new Row();
                        r.id = it.id; r.title = it.title;
                        int have = Media.linked(this, "D:" + it.id).size();
                        r.sub = have > 0 ? "🔊 " + have + " صوت محفوظ" : "";
                        rows.add(r);
                    }
                }
            } catch (Exception e) {
                err = e.getMessage();
            }
            final String ferr = err;
            runOnUiThread(() -> {
                all.clear();
                all.addAll(rows);
                filter("");
                if (ferr != null) Ui.info(this, "خطأ", ferr);
                if (MUEZZINS.equals(cat) && rows.size() <= 1)
                    Ui.info(this, "المؤذنون", "لا يوجد مؤذنون في القائمة بعد.\n\nاضغط «📂 إضافة مؤذن من ملف في هاتفك» أعلى القائمة، "
                            + "أو يضيف مسؤول التطبيق روابطها في ملف catalog.json على GitHub فتظهر هنا للتنزيل.");
            });
        }).start();
    }

    static String fold(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (ch >= 'ً' && ch <= 'ْ' || ch == 'ٰ') continue;
            if (ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ٱ') ch = 'ا';
            if (ch == 'ة') ch = 'ه';
            if (ch == 'ى') ch = 'ي';
            b.append(ch);
        }
        return b.toString().toLowerCase();
    }

    private void filter(String q) {
        String f = fold(q.trim());
        shown.clear();
        for (Row r : all) if (f.isEmpty() || fold(r.title).contains(f)) shown.add(r);
        adapter.notifyDataSetChanged();
    }

    private void open(Row r) {
        if (r.bookmarks) { showBookmarks(); return; }
        if (r.screen != null) { startActivity(new Intent(this, r.screen)); return; }
        if (r.importCat >= 0) { ImportAudioActivity.start(this, r.importCat, it -> load()); return; }
        if (r.surah > 0) {
            startActivity(new Intent(this, ReaderActivity.class).putExtra("surah", r.surah));
        } else if (r.id != null) {
            startActivity(new Intent(this, ReaderActivity.class).putExtra("id", r.id));
        } else if (r.local != null) {
            Ui.choose(this, r.local.title, new String[]{"▶ استماع", "■ إيقاف"}, -1, w -> {
                if (w == 0) PlayerService.test(this, r.local.title, r.local.id); else PlayerService.stop(this);
            });
        } else if (r.entry != null) {
            Media.download(this, r.entry.url, r.entry.name, 0, "M:" + r.entry.id, it -> load());
        }
    }

    private void showBookmarks() {
        List<QuranTools.Bookmark> l = QuranTools.bookmarks(this);
        if (l.isEmpty()) { load(); return; }
        String[] names = new String[l.size()];
        for (int i = 0; i < names.length; i++)
            names[i] = "سورة " + l.get(i).name + " — الآية " + ReaderActivity.toArabicDigits(l.get(i).ayah);
        new android.app.AlertDialog.Builder(this).setTitle("العلامات المرجعية")
                .setItems(names, (d, w) -> {
                    QuranTools.Bookmark b = l.get(w);
                    Ui.choose(this, names[w], new String[]{"فتح", "حذف العلامة"}, -1, k -> {
                        if (k == 0) startActivity(new Intent(this, ReaderActivity.class).putExtra("surah", b.surah).putExtra("ayah", b.ayah));
                        else { QuranTools.removeBookmark(this, b.surah, b.ayah); load(); }
                    });
                })
                .setNegativeButton("إغلاق", null).show();
    }
}
