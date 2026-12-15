package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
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

    private SharedPreferences prefs() { return getSharedPreferences("reader", MODE_PRIVATE); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        size = prefs().getFloat("size", 22f);
        night = prefs().getBoolean("night", false);
        surah = getIntent().getIntExtra("surah", 0);
        String id = getIntent().getStringExtra("id");
        ref = surah > 0 ? "Q:" + surah : "D:" + id;
        title = "";

        LinearLayout root = Ui.vbox(this);
        LinearLayout top = Ui.header(this, "…", true);
        root.addView(top);
        LinearLayout bar = Ui.hbox(this);
        bar.setBackgroundColor(Color.parseColor("#E7F1EC"));
        bar.addView(Ui.button(this, "🔊 الصوت", v -> audioPanel()), Ui.weight(1.4f));
        bar.addView(Ui.button(this, "أ−", v -> setSize(size - 2)), Ui.weight(0.7f));
        bar.addView(Ui.button(this, "أ+", v -> setSize(size + 2)), Ui.weight(0.7f));
        bar.addView(Ui.button(this, "🌙", v -> { night = !night; prefs().edit().putBoolean("night", night).apply(); applyTheme(); }), Ui.weight(0.7f));
        root.addView(bar);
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
        applyTheme();

        TextView titleView = (TextView) top.getChildAt(top.getChildCount() - 1);
        new Thread(() -> {
            List<Content.Block> l = new ArrayList<>();
            String t = "";
            String err = null;
            try {
                if (surah > 0) {
                    Content.Surah s = Content.surahs(this).get(surah - 1);
                    t = "سورة " + s.name;
                    String[] ayat = Content.surahAyat(this, surah);
                    for (int i = 0; i < ayat.length; i++)
                        l.add(new Content.Block('a', ayat[i] + " ﴿" + toArabicDigits(i + 1) + "﴾"));
                    l.add(new Content.Block('e', "نص المصحف: مشروع تنزيل Tanzil.net — بلا تعديل"));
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
                titleView.setText(ft);
                blocks.clear();
                blocks.addAll(l);
                adapter.notifyDataSetChanged();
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
        TextView t = new TextView(this);
        t.setText(b.text);
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        int p = Ui.dp(this, 16);
        int fg = night ? Color.parseColor("#EDE6D6") : Color.parseColor("#1B1B1B");
        switch (b.type) {
            case 'h':
                t.setTextSize(size * 0.8f);
                t.setTypeface(Typeface.DEFAULT_BOLD);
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
            default:
                t.setTextSize(size);
                t.setTextColor(fg);
                t.setGravity(Gravity.CENTER);
                t.setLineSpacing(0, 1.35f);
                t.setPadding(p, Ui.dp(this, 7), p, Ui.dp(this, 7));
        }
        return t;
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
