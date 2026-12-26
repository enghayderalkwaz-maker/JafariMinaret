package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.Locale;

import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Models.Program;

/** قارئ الأدعية والزيارات والقرآن، مع لوحة الصوت (تنزيل/استماع/ربط بملف) */
public class ReaderActivity extends Activity {
    private static final int REQ_IMPORT = 31;
    private final List<Content.Block> blocks = new ArrayList<>();
    private BaseAdapter adapter;
    private ListView list;
    private float size;
    private boolean night;
    private String ref, title;
    private int surah;
    private int audioCat = 2;
    private String surahName = "";
    private int targetAyah;
    /** قراءة جزء أو حزب: من (fromS,fromA) حتى ما قبل (endS,endA) */
    private String rangeTitle;
    private int fromS, fromA, endS, endA;

    /** فتح جزء/حزب للقراءة المتصلة عبر السور */
    static android.content.Intent range(android.content.Context c, String title, int[][] starts, int i) {
        int[] st = starts[i];
        int[] en = i + 1 < starts.length ? starts[i + 1] : new int[]{115, 1};
        return new android.content.Intent(c, ReaderActivity.class).putExtra("surah", st[0]).putExtra("ayah", st[1])
                .putExtra("rangeTitle", title).putExtra("fromS", st[0]).putExtra("fromA", st[1])
                .putExtra("endS", en[0]).putExtra("endA", en[1]);
    }

    // ---------------------------------------------------------------- تتبّع قراءة جزء الختمة
    /** مفتاح تتبّع القراءة (لختمة الجامع): يُحسب وقت القراءة الفعلي والوصول إلى آخر الجزء */
    private String track;
    private long trackResumedAt;

    static SharedPreferences trackPrefs(android.content.Context c) { return c.getSharedPreferences("readtrack", MODE_PRIVATE); }
    /** دقائق القراءة الفعلية (والشاشة مفتوحة) */
    static long trackMs(android.content.Context c, String key) { return trackPrefs(c).getLong(key + "_ms", 0); }
    static boolean trackEnd(android.content.Context c, String key) { return trackPrefs(c).getBoolean(key + "_end", false); }
    static void trackReset(android.content.Context c, String key) { trackPrefs(c).edit().remove(key + "_ms").remove(key + "_end").apply(); }

    private void trackFlush() {
        if (track == null || trackResumedAt == 0) return;
        long add = Math.min(System.currentTimeMillis() - trackResumedAt, 30 * 60_000L); // لا يُحسب أكثر من نصف ساعة دفعة واحدة
        trackPrefs(this).edit().putLong(track + "_ms", trackMs(this, track) + Math.max(0, add)).apply();
        trackResumedAt = 0;
    }

    @Override protected void onResume() {
        super.onResume();
        if (track != null) trackResumedAt = System.currentTimeMillis();
    }

    private int lastRangeSurah() { return endA <= 1 ? endS - 1 : endS; }

    /** نصوص آيات كل سورة في قراءة الجزء/الحزب */
    private final java.util.Map<Integer, List<String>> rangeAyat = new java.util.HashMap<>();

    /** في قراءة الجزء: تصبح سورة الآية التي لمستها هي «السورة الحالية» لأدوات الآية (التفسير، النسخ، العلامة، الاستماع) */
    private void activate(int s) {
        if (rangeTitle == null || s <= 0 || s == surah) return;
        surah = s;
        try { surahName = Content.surahs(this).get(s - 1).name; } catch (Exception ignored) { }
        ayat.clear();
        List<String> l = rangeAyat.get(s);
        if (l != null) ayat.addAll(l);
        if (selecting) selected.clear();
    }

    private boolean hasAyah(int s, int a) {
        for (Content.Block b : blocks) if (b.surah == s && b.ayah == a) return true;
        return false;
    }
    /** نص كل آية بلا رقم (للنسخ والمشاركة) — الفهرس = رقم الآية − 1 */
    private final List<String> ayat = new ArrayList<>();
    // التحديد المتعدد
    private boolean selecting;
    private final TreeSet<Integer> selected = new TreeSet<>();
    private LinearLayout selBar;
    private TextView selCount;
    // الاستماع آية بآية
    private MediaPlayer ayahPlayer;
    private int playingAyah;
    private LinearLayout playBar;
    private TextView playInfo;
    private boolean playContinuous = true;

    private SharedPreferences prefs() { return getSharedPreferences("reader", MODE_PRIVATE); }

    // خط القراءة المختار
    private Typeface tf = Typeface.DEFAULT, tfBold = Typeface.DEFAULT_BOLD;
    private float lineSp = 1.35f;
    private String fontKind() { return surah > 0 ? "q" : "d"; }
    private void loadFont() {
        Fonts.F f = Fonts.current(this, fontKind());
        tf = Fonts.typeface(this, f);
        tfBold = Typeface.create(tf, Typeface.BOLD);
        lineSp = f.spacing;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        size = prefs().getFloat("size", 22f);
        night = prefs().getBoolean("night", Ui.night);
        surah = getIntent().getIntExtra("surah", 0);
        String id = getIntent().getStringExtra("id");
        rangeTitle = getIntent().getStringExtra("rangeTitle");
        fromS = getIntent().getIntExtra("fromS", 0); fromA = getIntent().getIntExtra("fromA", 1);
        endS = getIntent().getIntExtra("endS", 0); endA = getIntent().getIntExtra("endA", 1);
        ref = surah > 0 ? "Q:" + surah : "D:" + id;
        loadFont();
        title = "";

        LinearLayout root = Ui.vbox(this);
        LinearLayout top = Ui.header(this, "…", true);
        root.addView(top);
        LinearLayout bar = Ui.hbox(this);
        bar.setBackgroundColor(Color.parseColor("#E7F1EC"));
        bar.addView(Ui.button(this, "🔊 الصوت", v -> audioPanel()), Ui.weight(1.3f));
        bar.addView(Ui.button(this, "أ−", v -> setSize(size - 2)), Ui.weight(0.7f));
        bar.addView(Ui.button(this, "أ+", v -> setSize(size + 2)), Ui.weight(0.7f));
        bar.addView(Ui.button(this, "خط", v -> Fonts.choose(this, fontKind(), () -> { loadFont(); adapter.notifyDataSetChanged(); })), Ui.weight(0.7f));
        bar.addView(Ui.button(this, "🌙", v -> { night = !night; prefs().edit().putBoolean("night", night).apply(); applyTheme(); }), Ui.weight(0.7f));
        bar.addView(Ui.button(this, "⋯", v -> moreMenu()), Ui.weight(0.6f));
        root.addView(bar);

        // شريط التحديد المتعدد (مخفي)
        selBar = Ui.hbox(this);
        selBar.setBackgroundColor(Color.parseColor("#FFF4D6"));
        selCount = Ui.text(this, "", 14, true, Color.BLACK);
        selCount.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 6), 0);
        selBar.addView(selCount, Ui.weight(1.2f));
        selBar.addView(Ui.button(this, "نسخ", v -> selectionAction(0)), Ui.weight(0.8f));
        selBar.addView(Ui.button(this, "مشاركة", v -> selectionAction(1)), Ui.weight(1f));
        selBar.addView(Ui.button(this, "صورة", v -> selectionAction(2)), Ui.weight(0.8f));
        selBar.addView(Ui.button(this, "✕", v -> endSelection()), Ui.weight(0.5f));
        selBar.setVisibility(View.GONE);
        root.addView(selBar);

        // شريط الاستماع (مخفي)
        playBar = Ui.hbox(this);
        playBar.setBackgroundColor(Color.parseColor("#E7F1EC"));
        playInfo = Ui.text(this, "", 13, true, Ui.GREEN);
        playInfo.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 6), 0);
        playBar.addView(playInfo, Ui.weight(1.6f));
        playBar.addView(Ui.button(this, "القارئ", v -> chooseReciter(playingAyah)), Ui.weight(0.8f));
        playBar.addView(Ui.button(this, "⏹ إيقاف", v -> stopAyah()), Ui.weight(0.9f));
        playBar.setVisibility(View.GONE);
        root.addView(playBar);

        list = new ListView(this);
        list.setDivider(null);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        Ui.fitSystemBars(root, top, list);

        adapter = new BaseAdapter() {
            @Override public int getCount() { return blocks.size(); }
            @Override public Object getItem(int i) { return blocks.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View v, ViewGroup parent) { return row(blocks.get(i)); }
        };
        list.setAdapter(adapter);
        track = getIntent().getStringExtra("track");
        if (track != null) {
            trackResumedAt = System.currentTimeMillis();
            list.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
                public void onScrollStateChanged(android.widget.AbsListView v, int st) { }
                public void onScroll(android.widget.AbsListView v, int first, int visible, int total) {
                    if (total > 5 && first + visible >= total && !trackEnd(ReaderActivity.this, track))
                        trackPrefs(ReaderActivity.this).edit().putBoolean(track + "_end", true).apply();
                }
            });
        }
        applyTheme();
        targetAyah = rangeTitle != null ? 0 : getIntent().getIntExtra("ayah", 0);
        list.setOnItemClickListener((parent, view, pos, id2) -> {
            Content.Block bl = blocks.get(pos);
            if (bl.ayah <= 0) return;
            activate(bl.surah);
            if (selecting) toggleSelect(bl.ayah); else ayahSheet(bl.ayah);
        });
        list.setOnItemLongClickListener((parent, view, pos, id2) -> {
            Content.Block bl = blocks.get(pos);
            if (bl.ayah <= 0) return false;
            activate(bl.surah);
            if (!selecting) { selecting = true; selected.clear(); }
            toggleSelect(bl.ayah);
            return true;
        });

        TextView titleView = (TextView) top.getChildAt(top.getChildCount() - 1);
        new Thread(() -> {
            List<Content.Block> l = new ArrayList<>();
            List<String> plain = new ArrayList<>();
            String[] sn = {""};
            String t = "";
            String err = null;
            try {
                if (surah > 0 && rangeTitle != null) {
                    // الجزء/الحزب منفرداً: من أول آية فيه إلى آخر آية، متصلاً عبر السور
                    t = rangeTitle;
                    int last = lastRangeSurah();
                    for (int sNo = fromS; sNo <= last && sNo <= 114; sNo++) {
                        Content.Surah s = Content.surahs(this).get(sNo - 1);
                        String[] arr = Content.surahAyat(this, sNo);
                        int a0 = sNo == fromS ? fromA : 1;
                        int a1 = sNo == endS ? endA - 1 : arr.length;
                        List<String> pl = new ArrayList<>();
                        for (String x : arr) pl.add(x);
                        if (a0 == 1) l.add(new Content.Block('S', "سورة " + s.name));
                        for (int i = a0 - 1; i < a1 && i < arr.length; i++) {
                            String a = arr[i];
                            if (i == 0 && sNo != 1 && sNo != 9) {
                                String[] w = a.split(" ", 5);
                                if (w.length == 5 && w[0].contains("سْمِ")) {
                                    l.add(new Content.Block('B', w[0] + " " + w[1] + " " + w[2] + " " + w[3]));
                                    a = w[4];
                                    pl.set(0, a);
                                }
                            }
                            Content.Block bl = new Content.Block('a', a + " ﴿" + toArabicDigits(i + 1) + "﴾");
                            bl.ayah = i + 1;
                            bl.surah = sNo;
                            l.add(bl);
                        }
                        rangeAyat.put(sNo, pl);
                        if (sNo == fromS) { sn[0] = s.name; plain.addAll(pl); }
                    }
                    audioCat = 1;
                } else if (surah > 0) {
                    Content.Surah s = Content.surahs(this).get(surah - 1);
                    t = "سورة " + s.name;
                    sn[0] = s.name;
                    String[] arr = Content.surahAyat(this, surah);
                    l.add(new Content.Block('S', "سورة " + s.name));
                    for (int i = 0; i < arr.length; i++) {
                        String a = arr[i];
                        // البسملة مدمجة في بداية الآية الأولى في نص تنزيل: تُعرض منفصلة (عدا الفاتحة والتوبة)
                        if (i == 0 && surah != 1 && surah != 9) {
                            String[] w = a.split(" ", 5);
                            if (w.length == 5 && w[0].contains("سْمِ")) {
                                l.add(new Content.Block('B', w[0] + " " + w[1] + " " + w[2] + " " + w[3]));
                                a = w[4];
                            }
                        }
                        plain.add(a);
                        Content.Block bl = new Content.Block('a', a + " ﴿" + toArabicDigits(i + 1) + "﴾");
                        bl.ayah = i + 1;
                        bl.surah = surah;
                        l.add(bl);
                    }
                    l.add(new Content.Block('e', "نص القرآن الكريم: مشروع تنزيل Tanzil.net — بلا تعديل"));
                    audioCat = 1;
                } else {
                    Content.Item it = Content.item(this, id);
                    if (it == null) throw new Exception("النص غير موجود");
                    t = it.title;
                    l.addAll(Content.blocks(this, id));
                    audioCat = "ziyarat".equals(it.cat) ? 3 : 2;
                }
            } catch (Exception e) {
                err = e.getMessage();
            }
            final String ft = t, fe = err;
            runOnUiThread(() -> {
                title = ft;
                surahName = sn[0];
                titleView.setText(ft);
                blocks.clear();
                blocks.addAll(l);
                ayat.clear();
                ayat.addAll(plain);
                adapter.notifyDataSetChanged();
                if (targetAyah > 0) scrollToAyah(targetAyah, true);
                if (fe != null) Ui.info(this, "خطأ", fe);
            });
        }).start();
    }

    static String toArabicDigits(int n) {
        String s = Integer.toString(n);
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) b.append((char) ('٠' + (c - '0')));
        return b.toString();
    }

    private void setSize(float s) {
        size = Math.max(14, Math.min(44, s));
        prefs().edit().putFloat("size", size).apply();
        adapter.notifyDataSetChanged();
    }

    private void applyTheme() {
        list.setBackgroundColor(night ? Color.parseColor("#14181A") : Color.parseColor("#FFFDF7"));
        adapter.notifyDataSetChanged();
    }

    private View row(Content.Block b) {
        if (b.type == 'S') return surahFrame(b.text);
        TextView t = new TextView(this);
        if (b.text != null && b.text.indexOf("](") >= 0) {
            t.setText(Content.linked(this, b.text, night ? Color.parseColor("#D4A72C") : Ui.GREEN));
            t.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        } else if (b.surah > 0 || b.type == 'B') {
            // لفظ الجلالة بالأحمر في كل سور القرآن الكريم
            t.setText(Content.jalala(b.text, night ? Color.parseColor("#FF7A7A") : Color.parseColor("#C62828")));
        } else t.setText(b.text);
        t.setTypeface(tf);
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        int p = Ui.dp(this, 16);
        int fg = night ? Color.parseColor("#EDE6D6") : Color.parseColor("#1B1B1B");
        switch (b.type) {
            case 'h':
                t.setTextSize(size * 0.8f);
                t.setTypeface(tfBold);
                t.setTextColor(night ? Color.parseColor("#D4A72C") : Ui.GREEN);
                t.setGravity(Gravity.CENTER);
                t.setPadding(p, Ui.dp(this, 18), p, Ui.dp(this, 6));
                break;
            case 'n':
            case 'e':
                t.setTextSize(Math.max(13, size * 0.62f));
                t.setTextColor(night ? Color.parseColor("#9AA0A6") : Ui.MUTED);
                t.setGravity(Gravity.CENTER);
                t.setPadding(p, Ui.dp(this, 6), p, Ui.dp(this, 6));
                break;
            case 'B':
                t.setTextSize(size * 1.05f);
                t.setTextColor(night ? Color.parseColor("#EDE6D6") : Color.parseColor("#1B1B1B"));
                t.setGravity(Gravity.CENTER);
                t.setPadding(p, Ui.dp(this, 4), p, Ui.dp(this, 12));
                break;
            default:
                t.setTextSize(size);
                t.setTextColor(fg);
                t.setGravity(Gravity.CENTER);
                t.setLineSpacing(0, lineSp);
                t.setPadding(p, Ui.dp(this, 7), p, Ui.dp(this, 7));
                if (b.ayah > 0) {
                    if (selecting && selected.contains(b.ayah) && b.surah == surah)
                        t.setBackgroundColor(night ? Color.parseColor("#3A3320") : Color.parseColor("#FFF0C2"));
                    else if (playBar != null && playBar.getVisibility() == View.VISIBLE && b.ayah == playingAyah && b.surah == surah)
                        t.setBackgroundColor(night ? Color.parseColor("#1F3A2C") : Color.parseColor("#DDEFE4"));
                    else if (b.ayah == flashAyah && b.surah == surah)
                        t.setBackgroundColor(night ? Color.parseColor("#2A2A2A") : Color.parseColor("#F1ECDD"));
                }
        }
        return t;
    }

    /** حفظ موضع القراءة في القرآن لبطاقة «متابعة القراءة» */
    @Override protected void onPause() {
        super.onPause();
        trackFlush();
        if (surah <= 0 || list == null || blocks.isEmpty()) return;
        int pos = list.getFirstVisiblePosition();
        for (int i = Math.max(0, pos); i < blocks.size(); i++) {
            if (blocks.get(i).ayah > 0) {
                prefs().edit().putInt("lastS", blocks.get(i).surah > 0 ? blocks.get(i).surah : surah).putInt("lastA", blocks.get(i).ayah).apply();
                return;
            }
        }
    }

    private int flashAyah;

    /** إطار اسم السورة: إطار أخضر خارجي وذهبي داخلي */
    private View surahFrame(String name) {
        int green = night ? Color.parseColor("#2E7D57") : Ui.GREEN;
        int gold = Color.parseColor("#B8962E");
        LinearLayout outer = new LinearLayout(this);
        int m = Ui.dp(this, 14);
        outer.setPadding(m, Ui.dp(this, 16), m, Ui.dp(this, 6));
        LinearLayout frame = new LinearLayout(this);
        GradientDrawable g1 = new GradientDrawable();
        g1.setCornerRadius(Ui.dp(this, 14));
        g1.setStroke(Ui.dp(this, 2), green);
        g1.setColor(night ? Color.parseColor("#1A2420") : Color.parseColor("#EEF6F1"));
        frame.setBackground(g1);
        int q = Ui.dp(this, 4);
        frame.setPadding(q, q, q, q);
        TextView t = new TextView(this);
        GradientDrawable g2 = new GradientDrawable();
        g2.setCornerRadius(Ui.dp(this, 10));
        g2.setStroke(Ui.dp(this, 1), gold);
        t.setBackground(g2);
        t.setText("❁  " + name + "  ❁");
        t.setTextSize(size * 0.85f);
        t.setTypeface(tfBold);
        t.setTextColor(green);
        t.setGravity(Gravity.CENTER);
        t.setPadding(q, Ui.dp(this, 10), q, Ui.dp(this, 10));
        frame.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        outer.addView(frame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return outer;
    }

    private int blockIndex(int ayah) {
        for (int i = 0; i < blocks.size(); i++) if (blocks.get(i).ayah == ayah && blocks.get(i).surah == surah) return i;
        return -1;
    }

    private void scrollToAyah(int ayah, boolean flash) {
        int i = blockIndex(ayah);
        if (i < 0) return;
        if (flash) { flashAyah = ayah; adapter.notifyDataSetChanged(); }
        list.post(() -> list.setSelectionFromTop(i, Ui.dp(this, 60)));
    }

    private String ayahText(int n) { return n >= 1 && n <= ayat.size() ? ayat.get(n - 1) : ""; }

    // ================================================================ قائمة الآية
    private void ayahSheet(int n) {
        String text = ayahText(n);
        LinearLayout box = Ui.vbox(this);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p, p, Ui.dp(this, 6));
        LinearLayout card = Ui.vbox(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(this, 12));
        bg.setColor(Color.parseColor("#F4F4F1"));
        card.setBackground(bg);
        card.setPadding(p, Ui.dp(this, 10), p, Ui.dp(this, 12));
        card.addView(Ui.text(this, surahName + "، الآية " + toArabicDigits(n), 14, false, Ui.MUTED));
        TextView at = Ui.text(this, text + " ﴿" + toArabicDigits(n) + "﴾", Math.min(22, size), false, Color.BLACK);
        at.setTypeface(tf);
        at.setLineSpacing(0, 1.3f);
        at.setMaxLines(6);
        at.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(at);
        box.addView(card);
        boolean marked = QuranTools.isBookmarked(this, surah, n);
        String[] labels = {
                "⧉   نسخ الآية",
                "↗   مشاركة الآية",
                "🖼   مشاركة كصورة",
                "☑   تحديد الآيات",
                marked ? "🔖   إزالة العلامة المرجعية" : "🔖   إضافة علامة مرجعية",
                "📖   عرض التفسير",
                "▷   الاستماع إلى الآية",
                "📘   علامات الوقف والضبط للآية",
        };
        final AlertDialog[] dlg = new AlertDialog[1];
        for (int i = 0; i < labels.length; i++) {
            final int w = i;
            TextView item = Ui.text(this, labels[i], 17, false, Color.BLACK);
            item.setPadding(Ui.dp(this, 6), Ui.dp(this, 13), Ui.dp(this, 6), Ui.dp(this, 13));
            item.setOnClickListener(v -> { dlg[0].dismiss(); ayahAction(w, n); });
            box.addView(item);
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        dlg[0] = new AlertDialog.Builder(this).setView(sv).show();
    }

    private void ayahAction(int w, int n) {
        String text = ayahText(n);
        String full = text + " ﴿" + toArabicDigits(n) + "﴾\n" + QuranTools.reference(surahName, n, n);
        switch (w) {
            case 0: QuranTools.copy(this, full); break;
            case 1: QuranTools.shareText(this, full); break;
            case 2: QuranTools.shareImage(this, "سورة " + surahName + " — الآية " + toArabicDigits(n), text + " ﴿" + toArabicDigits(n) + "﴾"); break;
            case 3: selecting = true; selected.clear(); toggleSelect(n); break;
            case 4:
                boolean on = QuranTools.toggleBookmark(this, surah, n, surahName);
                Toast.makeText(this, on ? "أُضيفت العلامة المرجعية" : "أُزيلت العلامة المرجعية", Toast.LENGTH_SHORT).show();
                break;
            case 5: showTafsir(n, null); break;
            case 6: playAyah(n); break;
            case 7: QuranGuideActivity.ayahMarks(this, text, "سورة " + surahName + " · الآية " + toArabicDigits(n)); break;
        }
    }

    // ================================================================ قائمة «المزيد»
    private void moreMenu() {
        if (surah <= 0) {
            Ui.choose(this, title, new String[]{"⧉ نسخ النص كاملاً"}, -1, w -> {
                StringBuilder b = new StringBuilder(title).append("\n\n");
                for (Content.Block bl : blocks) if (bl.text != null) b.append(Content.plain(bl.text)).append("\n");
                QuranTools.copy(this, b.toString().trim());
            });
            return;
        }
        String[] items = {"⧉ نسخ السورة كاملة", "↗ مشاركة السورة كاملة", "📚 الأجزاء والأحزاب", "🔎 البحث في القرآن", "📘 دليل علامات الوقف والضبط"};
        Ui.choose(this, "سورة " + surahName, items, -1, w -> {
            if (w == 0 || w == 1) {
                StringBuilder b = new StringBuilder("سورة ").append(surahName).append("\n");
                if (surah != 1 && surah != 9) b.append("بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ\n");
                for (int i = 1; i <= ayat.size(); i++) b.append(ayahText(i)).append(" ﴿").append(toArabicDigits(i)).append("﴾ ");
                String t = b.toString().trim();
                if (w == 0) QuranTools.copy(this, t); else QuranTools.shareText(this, t);
            } else if (w == 2) startActivity(new Intent(this, QuranPartsActivity.class));
            else if (w == 3) startActivity(new Intent(this, QuranSearchActivity.class));
            else startActivity(new Intent(this, QuranGuideActivity.class));
        });
    }

    // ================================================================ التحديد المتعدد
    private void toggleSelect(int n) {
        if (!selected.remove(n)) selected.add(n);
        if (selected.isEmpty()) { endSelection(); return; }
        selBar.setVisibility(View.VISIBLE);
        selCount.setText("محدد: " + toArabicDigits(selected.size()));
        adapter.notifyDataSetChanged();
    }

    private void endSelection() {
        selecting = false;
        selected.clear();
        selBar.setVisibility(View.GONE);
        adapter.notifyDataSetChanged();
    }

    private void selectionAction(int w) {
        if (selected.isEmpty()) return;
        StringBuilder b = new StringBuilder();
        for (int n : selected) { if (b.length() > 0) b.append(' '); b.append(ayahText(n)).append(" ﴿").append(toArabicDigits(n)).append('﴾'); }
        int from = selected.first(), to = selected.last();
        String ref2 = QuranTools.reference(surahName, from, to);
        if (w == 0) QuranTools.copy(this, b + "\n" + ref2);
        else if (w == 1) QuranTools.shareText(this, b + "\n" + ref2);
        else QuranTools.shareImage(this, "سورة " + surahName + " — " + (from == to ? "الآية " + toArabicDigits(from)
                : "الآيات " + toArabicDigits(from) + "–" + toArabicDigits(to)), b.toString());
        endSelection();
    }

    // ================================================================ الاستماع آية بآية
    private void playAyah(int n) {
        if (!getSharedPreferences("reader", MODE_PRIVATE).contains("reciter")) { chooseReciter(n); return; }
        stopPlayerOnly();
        playingAyah = n;
        playBar.setVisibility(View.VISIBLE);
        playInfo.setText("⏳ " + QuranTools.RECITERS[QuranTools.reciter(this)][1] + " — الآية " + toArabicDigits(n));
        adapter.notifyDataSetChanged();
        scrollToAyah(n, false);
        try {
            MediaPlayer mp = new MediaPlayer();
            ayahPlayer = mp;
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            mp.setDataSource(QuranTools.ayahUrl(this, surah, n));
            mp.setOnPreparedListener(m -> {
                if (ayahPlayer != m) return;
                playInfo.setText("▶ " + QuranTools.RECITERS[QuranTools.reciter(this)][1] + " — الآية " + toArabicDigits(n));
                m.start();
            });
            mp.setOnCompletionListener(m -> {
                if (ayahPlayer != m) return;
                if (!playContinuous) stopAyah();
                else if (rangeTitle == null ? n < ayat.size() : hasAyah(surah, n + 1)) playAyah(n + 1);
                else if (rangeTitle != null && hasAyah(surah + 1, 1)) { activate(surah + 1); playAyah(1); }
                else stopAyah();
            });
            mp.setOnErrorListener((m, what, extra) -> {
                if (ayahPlayer == m) {
                    stopAyah();
                    Ui.info(this, "تعذّر الاستماع", "تأكد من الاتصال بالإنترنت، أو جرّب قارئاً آخر.");
                }
                return true;
            });
            mp.prepareAsync();
        } catch (Exception e) {
            stopAyah();
            Ui.info(this, "تعذّر الاستماع", String.valueOf(e.getMessage()));
        }
    }

    private void chooseReciter(int thenPlay) {
        String[] names = new String[QuranTools.RECITERS.length];
        for (int i = 0; i < names.length; i++) names[i] = QuranTools.RECITERS[i][1];
        Ui.choose(this, "اختر القارئ (يحتاج إنترنت)", names, QuranTools.reciter(this), w -> {
            QuranTools.setReciter(this, w);
            if (thenPlay > 0) playAyah(thenPlay);
        });
    }

    private void stopPlayerOnly() {
        MediaPlayer mp = ayahPlayer;
        ayahPlayer = null;
        if (mp != null) { try { mp.stop(); } catch (Exception ignored) { } mp.release(); }
    }

    private void stopAyah() {
        stopPlayerOnly();
        if (playBar != null) playBar.setVisibility(View.GONE);
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    @Override
    protected void onDestroy() {
        stopPlayerOnly();
        super.onDestroy();
    }

    // ================================================================ التفسير
    /** يعرض تفسير الآية من الكتاب المحفوظ آخر مرة، أو يطلب اختيار كتاب */
    private void showTafsir(int n, String forceBook) {
        String last = forceBook != null ? forceBook : getSharedPreferences("reader", MODE_PRIVATE).getString("tafsir", null);
        if (last != null && Tafsir.installed(this, last)) { renderTafsir(n, last); return; }
        chooseTafsir(n);
    }

    private void chooseTafsir(int n) {
        AlertDialog pd = new AlertDialog.Builder(this).setMessage("جاري تحميل قائمة التفاسير…").show();
        new Thread(() -> {
            List<Tafsir.Book> bs = null;
            String err = null;
            try { bs = Tafsir.books(this, false); } catch (Exception e) { err = e.getMessage(); }
            final List<Tafsir.Book> fb = bs;
            final String fe = err;
            runOnUiThread(() -> {
                try { pd.dismiss(); } catch (Exception ignored) { }
                if (fe != null || fb == null || fb.isEmpty()) {
                    Ui.info(this, "التفسير", fe != null ? fe : "لا توجد تفاسير متاحة حالياً.");
                    return;
                }
                String[] names = new String[fb.size()];
                for (int i = 0; i < names.length; i++) {
                    Tafsir.Book b = fb.get(i);
                    boolean inst = Tafsir.installed(this, b.id);
                    boolean old = inst && getSharedPreferences("reader", MODE_PRIVATE).getLong("tafsir_size_" + b.id, b.size) != b.size;
                    names[i] = b.name + (b.author.isEmpty() ? "" : " — " + b.author)
                            + (old ? "  ⟳ تحديث متوفر" : inst ? "  ✓ محفوظ" : "  ⬇ " + Math.max(1, b.size / 1048576) + " ميغابايت");
                }
                Ui.choose(this, "اختر التفسير", names, -1, w -> {
                    Tafsir.Book b = fb.get(w);
                    getSharedPreferences("reader", MODE_PRIVATE).edit().putString("tafsir", b.id)
                            .putString("tafsir_name_" + b.id, b.name)
                            .putString("tafsir_src_" + b.id, b.source + (b.license.isEmpty() ? "" : " — " + b.license)).apply();
                    boolean upToDate = Tafsir.installed(this, b.id)
                            && getSharedPreferences("reader", MODE_PRIVATE).getLong("tafsir_size_" + b.id, b.size) == b.size;
                    if (upToDate) renderTafsir(n, b.id);
                    else Tafsir.download(this, b, () -> {
                        getSharedPreferences("reader", MODE_PRIVATE).edit().putLong("tafsir_size_" + b.id, b.size).apply();
                        renderTafsir(n, b.id);
                    });
                });
            });
        }).start();
    }

    private void renderTafsir(int n, String bookId) {
        SharedPreferences sp = getSharedPreferences("reader", MODE_PRIVATE);
        String bookName = sp.getString("tafsir_name_" + bookId, "التفسير");
        String src = sp.getString("tafsir_src_" + bookId, "");
        new Thread(() -> {
            String txt = null, err = null;
            try { txt = Tafsir.lookup(this, bookId, surah, n); } catch (Exception e) { err = e.getMessage(); }
            final String ft = txt, fe = err;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                TextView tv = new TextView(this);
                int p = Ui.dp(this, 18);
                tv.setPadding(p, Ui.dp(this, 8), p, p);
                tv.setTextSize(Math.max(15, size * 0.7f));
                tv.setLineSpacing(0, 1.4f);
                tv.setTextColor(Color.BLACK);
                tv.setTextIsSelectable(true);
                tv.setText(fe != null ? fe : ft == null ? "لا يوجد تفسير لهذه الآية في هذا الكتاب." : ft);
                LinearLayout box = Ui.vbox(this);
                box.addView(tv);
                if (!src.isEmpty()) {
                    TextView s2 = Ui.text(this, "المصدر: " + src, 11, false, Ui.MUTED);
                    s2.setPadding(p, 0, p, p);
                    box.addView(s2);
                }
                ScrollView sv = new ScrollView(this);
                sv.addView(box);
                AlertDialog.Builder bld = new AlertDialog.Builder(this)
                        .setTitle(bookName + " — " + surahName + " " + toArabicDigits(n))
                        .setView(sv)
                        .setPositiveButton("إغلاق", null)
                        .setNeutralButton("تفسير آخر", (d, w) -> chooseTafsir(n));
                if (ft != null) bld.setNegativeButton("نسخ", (d, w) ->
                        QuranTools.copy(this, bookName + " — " + QuranTools.reference(surahName, n, n) + "\n\n" + ft));
                bld.show();
            });
        }).start();
    }

    // ================================================================ البحث في المكتبة الصوتية
    /** يبحث عن اسم النص في مجموعات أرشيف الإنترنت المعرّفة ويعرض المطابقات للتنزيل */
    private void searchArchive() {
        AlertDialog pd = new AlertDialog.Builder(this).setMessage("جاري البحث عن «" + title + "»…").setCancelable(true).show();
        new Thread(() -> {
            List<String[]> hits = new ArrayList<>();   // {المعرّف, اسم الملف}
            String err = null;
            try {
                String key = Media.titleKey(title);
                for (String id : Media.AUDIO_SOURCES) {
                    org.json.JSONArray files;
                    try { files = Media.iaFiles(this, id, false); } catch (Exception e) { err = e.getMessage(); continue; }
                    for (int i = 0; i < files.length(); i++) {
                        org.json.JSONObject j = files.optJSONObject(i);
                        if (j == null) continue;
                        String n = j.optString("name", "");
                        if (!Media.isAudio(n) || !"original".equals(j.optString("source", "original"))) continue;
                        String nn = Media.norm(n);
                        if (key.length() >= 4 && (nn.contains(key) || (nn.length() >= 6 && key.contains(nn)))) hits.add(new String[]{id, n});
                    }
                }
            } catch (Exception e) { err = e.getMessage(); }
            final String ferr = err;
            runOnUiThread(() -> {
                try { pd.dismiss(); } catch (Exception ignored) { }
                if (hits.isEmpty()) {
                    Ui.info(this, "لا يوجد تسجيل", (ferr != null ? "تعذّر الاتصال بالمكتبة الصوتية: " + ferr + "\n\n" : "لم يُعثر على تسجيل باسم «" + title + "».\n\n")
                            + "يمكنك إضافة صوت من ملفات الهاتف أو من رابط مباشر.");
                    return;
                }
                String[] names = new String[hits.size()];
                for (int i = 0; i < names.length; i++) names[i] = hits.get(i)[1].replaceAll("\\.[^.]*$", "");
                new AlertDialog.Builder(this).setTitle("تسجيلات «" + title + "»")
                        .setItems(names, (d, w) -> Media.download(this, "ia:" + hits.get(w)[0] + "/" + hits.get(w)[1],
                                names[w], audioCat, ref, it -> audioPanel()))
                        .setNegativeButton("إغلاق", null).show();
            });
        }).start();
    }

    // ================================================================ لوحة الصوت
    private void audioPanel() {
        Config c = Store.get(this);
        List<AudioItem> mine = Media.linked(this, ref);
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (AudioItem a : mine) {
            labels.add("▶ " + a.title + " (" + Ui.dur(a.durationMs) + ")");
            actions.add(() -> audioItemMenu(a));
        }
        if (surah > 0) {
            String rec = prefs().getString("reciterLabel", null);
            labels.add("⬇ تنزيل السورة بصوت قارئ" + (rec == null ? "…" : ": " + rec));
            actions.add(() -> chooseReciterAndDownload(rec != null));
            if (rec != null) { labels.add("🔄 تغيير القارئ"); actions.add(() -> chooseReciterAndDownload(false)); }
        } else {
            for (Content.CatalogEntry e : Content.catalog(this)) {
                if (!"audio".equals(e.kind) || !ref.equals(e.ref)) continue;
                boolean have = false;
                for (AudioItem a : mine) if (a.title.equals(e.name)) have = true;
                if (have) continue;
                labels.add("⬇ تنزيل: " + e.name);
                actions.add(() -> Media.download(this, e.url, e.name, audioCat, ref, it -> audioPanel()));
            }
            labels.add("🔎 البحث عن تسجيل صوتي لهذا النص");
            actions.add(this::searchArchive);
        }
        labels.add("📁 إضافة صوت من ملفات الهاتف");
        actions.add(() -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), REQ_IMPORT));
        labels.add("🔗 إضافة صوت من رابط");
        actions.add(this::linkDialog);
        labels.add("■ إيقاف الصوت");
        actions.add(() -> PlayerService.stop(this));
        new AlertDialog.Builder(this).setTitle("الصوت — " + title)
                .setItems(labels.toArray(new String[0]), (d, w) -> actions.get(w).run())
                .setNegativeButton("إغلاق", null).show();
    }

    private void audioItemMenu(AudioItem a) {
        Ui.choose(this, a.title, new String[]{"▶ استماع", "■ إيقاف", "＋ إنشاء برنامج يشغّل هذا الصوت", "🗑 حذف من الهاتف"}, -1, w -> {
            switch (w) {
                case 0: PlayerService.test(this, a.title, a.id); break;
                case 1: PlayerService.stop(this); break;
                case 2: {
                    Program p = new Program();
                    p.title = title;
                    p.audio.add(a.id);
                    p.enabled = false;
                    Store.get(this).programs.add(p);
                    Store.save(this);
                    startActivity(new Intent(this, ProgramActivity.class).putExtra("id", p.id));
                    break;
                }
                default:
                    Ui.confirm(this, "حذف «" + a.title + "» من الهاتف؟", () -> {
                        Config c = Store.get(this);
                        c.library.remove(a);
                        new File(a.file).delete();
                        for (Program p : c.programs) p.audio.remove(a.id);
                        for (int k = 0; k < c.adhanAudio.length; k++) if (a.id.equals(c.adhanAudio[k])) c.adhanAudio[k] = null;
                        Store.save(this);
                    });
            }
        });
    }

    private void linkDialog() {
        EditText url = new EditText(this);
        url.setHint("رابط مباشر لملف mp3");
        url.setTextDirection(View.TEXT_DIRECTION_LTR);
        LinearLayout box = Ui.vbox(this);
        int p = Ui.dp(this, 20);
        box.setPadding(p, Ui.dp(this, 8), p, 0);
        box.addView(url);
        new AlertDialog.Builder(this).setTitle("تنزيل صوت لـ «" + title + "»").setView(box)
                .setPositiveButton("تنزيل", (d, w) -> {
                    String u = url.getText().toString().trim();
                    if (!u.startsWith("http")) { Toast.makeText(this, "الرابط غير صالح", Toast.LENGTH_LONG).show(); return; }
                    Media.download(this, u, title, audioCat, ref, null);
                })
                .setNegativeButton("إلغاء", null).show();
    }

    private void chooseReciterAndDownload(boolean useSaved) {
        String savedKey = prefs().getString("reciterKey", null);
        Toast.makeText(this, "جاري جلب قائمة القرّاء…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                List<Media.Reciter> rs = Media.reciters(this, false);
                runOnUiThread(() -> {
                    if (useSaved && savedKey != null) {
                        for (Media.Reciter r : rs) if (r.key.equals(savedKey)) { downloadSurah(r); return; }
                    }
                    List<Media.Reciter> ok = new ArrayList<>();
                    for (Media.Reciter r : rs) if (r.surahs.contains(surah)) ok.add(r);
                    String[] names = new String[ok.size()];
                    for (int i = 0; i < names.length; i++) names[i] = ok.get(i).label();
                    new AlertDialog.Builder(this).setTitle("اختر القارئ (" + ok.size() + ")")
                            .setItems(names, (d, w) -> {
                                Media.Reciter r = ok.get(w);
                                prefs().edit().putString("reciterKey", r.key).putString("reciterLabel", r.label()).apply();
                                downloadSurah(r);
                            })
                            .setNegativeButton("إلغاء", null).show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.info(this, "القرّاء", String.valueOf(e.getMessage())));
            }
        }).start();
    }

    private void downloadSurah(Media.Reciter r) {
        if (!r.surahs.contains(surah)) { Ui.info(this, "غير متوفر", "هذه السورة غير متوفرة بصوت " + r.name + ". اختر قارئاً آخر."); return; }
        Media.download(this, r.url(surah), title + " — " + r.name, 1, ref, null);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_IMPORT || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        new Thread(() -> {
            try {
                AudioItem a = MainActivity.importUriStatic(this, u, audioCat);
                a.ref = ref;
                if (a.title.isEmpty()) a.title = title;
                runOnUiThread(() -> {
                    Store.get(this).library.add(a);
                    Store.save(this);
                    Toast.makeText(this, "تمت إضافة «" + a.title + "»", Toast.LENGTH_LONG).show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.info(this, "تعذّر الاستيراد", String.valueOf(e.getMessage())));
            }
        }).start();
    }
}
