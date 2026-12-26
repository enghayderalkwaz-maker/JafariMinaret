package iq.jafari.mathana;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import iq.jafari.mathana.core.Planner;
import iq.jafari.mathana.core.PrayerCalc;

/**
 * شاشة «يُشغَّل الآن» في شاشة الجامع: الأذان بفصوله، والدعاء والزيارة والقرآن بنص يسير مع القراءة،
 * وتشغيل الصوت من الشاشة نفسها إن اختار المسؤول ذلك (بتنزيل المقطع مسبقاً، وإلا بالبث المباشر).
 */
final class TvPlayerPanel {
    private static final int GOLD = Color.parseColor("#E9C46A"), GOLD_L = Color.parseColor("#F3DC9A"), CREAM = Color.parseColor("#F4EBD3"),
            DARK = Color.parseColor("#13261C");

    private final Activity a;
    private final float s;
    final FrameLayout root;
    private final TextView kTv, tTv, sTv, cTv, csTv, fRight, fMid, fLeft, plain;
    private final LinearLayout linesBox, grid;
    private final TextView[] lineTv = new TextView[5];
    private final TextView[] cell = new TextView[TvProgram.ADHAN.length];
    private final View fill, rest;

    private String linesKey = null;
    private List<String> lines = new ArrayList<>();
    private int[] w = new int[0];

    TvPlayerPanel(Activity a, float scale) {
        this.a = a;
        this.s = scale;
        root = new FrameLayout(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        bg.setColors(new int[]{Color.parseColor("#17613D"), Color.parseColor("#0B3324"), Color.parseColor("#04120B")});
        bg.setGradientRadius(900 * s);
        bg.setGradientCenter(0.5f, 0.3f);
        root.setBackground(bg);
        root.setVisibility(View.GONE);

        LinearLayout v = Ui.vbox(a);
        v.setPadding(px(48), px(26), px(48), 0);
        root.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout top = Ui.hbox(a);
        LinearLayout r = Ui.vbox(a);
        kTv = tv("", 20, true, GOLD, false);
        tTv = tv("", 46, true, GOLD_L, false);
        tTv.setSingleLine(true);
        tTv.setEllipsize(TextUtils.TruncateAt.END);
        sTv = tv("", 19, false, Color.argb(205, 244, 235, 211), false);
        sTv.setSingleLine(true);
        sTv.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(kTv); r.addView(tTv); r.addView(sTv);
        top.addView(r, Ui.weight(1));
        LinearLayout l = Ui.vbox(a);
        l.setGravity(Gravity.LEFT);
        cTv = tv("", 60, true, Color.WHITE, false);
        csTv = tv("", 18, false, Color.argb(205, 244, 235, 211), false);
        l.addView(cTv); l.addView(csTv);
        top.addView(l);
        v.addView(top);

        // الإطار الأوسط: أسطر النص، أو فصول الأذان، أو عنوان لمقطع بلا نص
        FrameLayout mid = new FrameLayout(a);
        GradientDrawable fb = new GradientDrawable();
        fb.setCornerRadius(px(24));
        fb.setColor(Color.argb(46, 0, 0, 0));
        fb.setStroke(Math.max(1, px(2)), Color.argb(140, 233, 196, 106));
        mid.setBackground(fb);
        int[] gs = {Gravity.TOP | Gravity.RIGHT, Gravity.TOP | Gravity.LEFT};
        for (int g : gs) {
            TextView o = tv("۞", 30, false, GOLD, false);
            FrameLayout.LayoutParams olp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, g);
            olp.setMargins(px(16), px(6), px(16), 0);
            mid.addView(o, olp);
        }
        linesBox = Ui.vbox(a);
        linesBox.setGravity(Gravity.CENTER);
        linesBox.setPadding(px(40), px(10), px(40), px(10));
        for (int i = 0; i < lineTv.length; i++) {
            lineTv[i] = tv("", 36, false, CREAM, true);
            lineTv[i].setGravity(Gravity.CENTER);
            lineTv[i].setMaxLines(i == 2 ? 3 : 1);
            lineTv[i].setEllipsize(TextUtils.TruncateAt.END);
            linesBox.addView(lineTv[i], new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        mid.addView(linesBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // زرّا تصحيح الكتابة مع صوت القارئ: على يسار ويمين النص، لمسؤول الجامع حين تُعرض الشاشة على هاتفه نفسه
        nudgeL = nudgeBtn("◀\nقدّم\nالكتابة", TvLive.NUDGE_MS);
        nudgeR = nudgeBtn("▶\nأخّر\nالكتابة", -TvLive.NUDGE_MS);
        mid.addView(nudgeL, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL));
        mid.addView(nudgeR, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL));

        grid = Ui.vbox(a);
        grid.setGravity(Gravity.CENTER);
        grid.setPadding(px(18), px(18), px(18), px(18));
        for (int row = 0; row < 3; row++) {
            LinearLayout hr = Ui.hbox(a);
            for (int c = 0; c < 3; c++) {
                int i = row * 3 + c;
                TextView t = tv("", 36, false, CREAM, true);
                t.setGravity(Gravity.CENTER);
                t.setMaxLines(2);
                t.setPadding(px(8), px(12), px(8), px(12));
                cell[i] = t;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                lp.setMargins(px(6), px(6), px(6), px(6));
                hr.addView(t, lp);
            }
            grid.addView(hr, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        }
        grid.setVisibility(View.GONE);
        mid.addView(grid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        plain = tv("", 64, true, Color.WHITE, true);
        plain.setGravity(Gravity.CENTER);
        plain.setVisibility(View.GONE);
        mid.addView(plain, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        mlp.setMargins(0, px(16), 0, px(12));
        v.addView(mid, mlp);

        // شريط التقدّم يمتلئ من اليمين
        LinearLayout prog = Ui.hbox(a);
        GradientDrawable pb = new GradientDrawable();
        pb.setCornerRadius(px(5));
        pb.setColor(Color.argb(30, 255, 255, 255));
        prog.setBackground(pb);
        fill = new View(a);
        GradientDrawable fd = new GradientDrawable();
        fd.setCornerRadius(px(5));
        fd.setColor(GOLD);
        fill.setBackground(fd);
        rest = new View(a);
        prog.addView(fill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0));
        prog.addView(rest, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(4, px(10)));
        plp.setMargins(0, 0, 0, px(6));
        v.addView(prog, plp);

        LinearLayout foot = Ui.hbox(a);
        fRight = tv("", 18, false, Color.argb(215, 244, 235, 211), false);
        fMid = tv("", 18, false, Color.argb(215, 244, 235, 211), false);
        fMid.setGravity(Gravity.CENTER);
        fLeft = tv("", 18, false, Color.argb(215, 244, 235, 211), false);
        fLeft.setGravity(Gravity.LEFT);
        foot.addView(fRight, Ui.weight(1)); foot.addView(fMid, Ui.weight(1)); foot.addView(fLeft, Ui.weight(1));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.setMargins(0, 0, 0, px(12));
        v.addView(foot, flp);
    }

    private int px(float d) { return Math.round(d * s); }

    private TextView nudgeL, nudgeR;

    private TextView nudgeBtn(String label, long delta) {
        TextView b = tv(label, 22, true, DARK, false);
        b.setGravity(Gravity.CENTER);
        b.setPadding(px(14), px(16), px(14), px(16));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(px(18));
        g.setColor(Color.argb(210, 233, 196, 106));
        b.setBackground(g);
        b.setVisibility(View.GONE);
        b.setOnClickListener(v -> {
            TvLive.nudge(a, delta);
            android.widget.Toast.makeText(a, delta > 0 ? "قُدّمت الكتابة ثانيتين" : "أُخّرت الكتابة ثانيتين", android.widget.Toast.LENGTH_SHORT).show();
        });
        return b;
    }

    /** يظهر الزرّان لمسؤول الجامع على هاتفه (شاشة باللمس، غير مربوطة برقم جامع) وأثناء تشغيل له نص */
    private void showNudge(boolean on) {
        boolean v = on && TvLive.local != null && !TvLive.local.has("x") && Role.manager(a) && TvLink.linked(a).isEmpty()
                && a.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN);
        int vis = v ? View.VISIBLE : View.GONE;
        if (nudgeL.getVisibility() != vis) {
            nudgeL.setVisibility(vis);
            nudgeR.setVisibility(vis);
            int side = px(v ? 120 : 40);   // مساحة للزرّين حتى لا يغطيا النص
            linesBox.setPadding(side, px(10), side, px(10));
        }
    }

    private TextView tv(String t, float size, boolean bold, int color, boolean serif) {
        TextView v = new TextView(a);
        v.setText(t);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * s);
        v.setTextColor(color);
        v.setTypeface(serif ? Typeface.create(Typeface.SERIF, bold ? Typeface.BOLD : Typeface.NORMAL) : (bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT));
        v.setTextDirection(View.TEXT_DIRECTION_RTL);
        v.setIncludeFontPadding(false);
        return v;
    }

    boolean visible() { return root.getVisibility() == View.VISIBLE; }

    void hide() {
        if (root.getVisibility() != View.GONE) root.setVisibility(View.GONE);
        stopAudio();
    }

    // ================================================================ العرض كل ثانية
    /**
     * @param np        ما يُشغَّل الآن
     * @param playHere  الشاشة هي التي تشغّل الصوت
     * @param iqamaMin  دقائق الإقامة لصلاة هذا الأذان (للأذان فقط)
     */
    void show(TvProgram.Now np, boolean playHere, String mosque, boolean h24, int iqamaMin) {
        if (root.getVisibility() != View.VISIBLE) root.setVisibility(View.VISIBLE);
        JSONObject sl = np.slot;
        JSONObject it = np.item();
        JSONArray all = sl.optJSONArray("a");
        int kind = sl.optInt("k", Planner.PROGRAM);
        String tx = it == null ? "" : it.optString("tx");
        boolean adhan = kind == Planner.ADHAN || "A".equals(tx);
        kTv.setText("🕌 المئذنة الجعفرية" + (mosque.isEmpty() ? "" : " · " + mosque));
        int p = sl.optInt("p", -1);
        String title = sl.optString("t");
        if (adhan && kind == Planner.ADHAN && p >= 0 && p < PrayerCalc.NAMES.length) title = "أذان صلاة " + PrayerCalc.NAMES[p];
        tTv.setText(TvProgram.icon(tx, kind) + " " + title);
        String sub;
        if (kind == Planner.ADHAN && p >= 0 && p < PrayerCalc.NAMES.length) sub = "حان الآن موعد صلاة " + PrayerCalc.NAMES[p] + (it == null ? "" : " · " + it.optString("t"));
        else {
            sub = it == null ? "" : it.optString("t");
            if (sub.equals(sl.optString("t"))) sub = "";
            if (all != null && all.length() > 1) sub = (sub.isEmpty() ? "" : sub + " · ") + "المقطع " + MosqueTvActivity.ar(String.valueOf(np.file + 1)) + " من " + MosqueTvActivity.ar(String.valueOf(all.length()));
        }
        sTv.setText(sub);
        sTv.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE);
        LocalTime lt = LocalTime.now();
        String hm = Ui.hm(lt.getHour() * 60 + lt.getMinute(), h24);
        cTv.setText(MosqueTvActivity.ar(h24 ? hm : hm.replace(" ص", "").replace(" م", "")));
        if (kind == Planner.ADHAN) {
            long left = iqamaMin * 60_000L - np.elapsed;
            csTv.setText(iqamaMin > 0 ? (left > 60_000L ? "الإقامة بعد " + Ui.minutes((left + 59_999) / 60_000L) : "الإقامة قريباً") : MosqueTvActivity.ar(Ui.gdate(LocalDate.now())));
        } else csTv.setText(MosqueTvActivity.ar(Ui.gdate(LocalDate.now())));

        double frac = np.fileDur > 0 ? (double) np.offset / np.fileDur : 0;
        if (adhan) showAdhan(frac, it, np.offset);
        else showLines(tx, frac, it == null ? title : it.optString("t", title), it, np.offset);

        double sf = np.total > 0 ? Math.min(1, (double) np.elapsed / np.total) : 0;
        ((LinearLayout.LayoutParams) fill.getLayoutParams()).weight = (float) sf;
        ((LinearLayout.LayoutParams) rest.getLayoutParams()).weight = (float) (1 - sf);
        fill.requestLayout();
        fRight.setText("مضى " + mmss(np.elapsed) + " من " + mmss(np.total));
        fMid.setText(playHere ? (failed ? "تعذّر تشغيل الصوت — تحقق من إنترنت الشاشة" : "الصوت من الشاشة 🔊") : "الصوت من المئذنة 📱");
        fLeft.setText(kind == Planner.ADHAN ? "اللهم صلِّ على محمد وآل محمد" : "يتوقف تلقائياً قبل الأذان");

        if (playHere && it != null) play(np, it.optString("u"));
        else stopAudio();
    }

    private static String mmss(long ms) {
        long t = Math.max(0, ms / 1000), h = t / 3600, m = (t / 60) % 60, x = t % 60;
        String r = h > 0 ? String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, x) : String.format(java.util.Locale.US, "%d:%02d", m, x);
        return MosqueTvActivity.ar(r);
    }

    // ---------------------------------------------------------------- التوقيت من صوت القارئ
    private String tsRaw = null;
    private long[] tsVal = null;

    /** رقم السطر حسب التوقيت المحسوب من التسجيل نفسه، أو -1 إن لم يتوفر أو لم يطابق عدد الأسطر */
    private int synced(JSONObject it, int n, long offset) {
        if (it == null || n < 2) return -1;
        String raw = it.optString("ts", "");
        if (raw.isEmpty() || it.optInt("tn", -1) != n) return -1;
        if (!raw.equals(tsRaw)) { tsRaw = raw; tsVal = TvSync.decode(raw); }
        if (tsVal == null || tsVal.length != n + 1) return -1;
        return TvSync.lineAt(tsVal, offset);
    }

    private void showAdhan(double frac, JSONObject it, long offset) {
        linesBox.setVisibility(View.GONE);
        plain.setVisibility(View.GONE);
        grid.setVisibility(View.VISIBLE);
        showNudge(false);
        int units = TvSync.adhanUnits().length, u = synced(it, units, offset);
        int cur = u >= 0 ? TvSync.adhanPhrase(u) : TvProgram.lineAt(TvProgram.adhanWeights(), frac);
        for (int i = 0; i < cell.length; i++) {
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(px(18));
            boolean on = i == cur, done = i < cur;
            g.setColor(on ? GOLD : Color.argb(13, 255, 255, 255));
            g.setStroke(Math.max(1, px(2)), on ? GOLD : done ? Color.argb(128, 233, 196, 106) : Color.argb(31, 255, 255, 255));
            cell[i].setBackground(g);
            cell[i].setTextColor(on ? DARK : done ? GOLD_L : Color.argb(140, 244, 235, 211));
            cell[i].setTypeface(Typeface.create(Typeface.SERIF, on ? Typeface.BOLD : Typeface.NORMAL));
            cell[i].setTextSize(TypedValue.COMPLEX_UNIT_PX, (on ? 42 : 36) * s);
            cell[i].setText(TvProgram.ADHAN[i] + "  ×" + MosqueTvActivity.ar(String.valueOf(TvProgram.ADHAN_REP[i])));
        }
    }

    private void showLines(String tx, double frac, String title, JSONObject it, long offset) {
        grid.setVisibility(View.GONE);
        if (!tx.equals(linesKey)) {
            // قراءة النص (والمصحف أول مرة) في الخلفية حتى لا تتقطع الشاشة
            final String key = tx;
            linesKey = tx;
            lines = new ArrayList<>();
            w = new int[0];
            Context app = a.getApplicationContext();
            new Thread(() -> {
                List<String> l = TvProgram.lines(app, key);
                int[] ww = TvProgram.weights(l);
                a.runOnUiThread(() -> { if (key.equals(linesKey)) { lines = l; w = ww; } });
            }).start();
        }
        if (lines.isEmpty()) {
            showNudge(false);
            linesBox.setVisibility(View.GONE);
            plain.setVisibility(View.VISIBLE);
            plain.setText("۞\n" + title + "\n۞");
            return;
        }
        plain.setVisibility(View.GONE);
        linesBox.setVisibility(View.VISIBLE);
        showNudge(true);
        boolean quran = tx.startsWith("Q:") || tx.startsWith("J:") || tx.startsWith("H:");
        Typeface face = Fonts.typeface(a, quran ? "q" : "d");
        int sy = synced(it, lines.size(), offset);
        int cur = sy >= 0 ? sy : TvProgram.lineAt(w, frac);
        for (int i = 0; i < lineTv.length; i++) {
            int k = cur - 2 + i;
            TextView t = lineTv[i];
            t.setText(k >= 0 && k < lines.size() ? lines.get(k) : "");
            int d = Math.abs(i - 2);
            t.setTypeface(Typeface.create(face, d == 0 ? Typeface.BOLD : Typeface.NORMAL));
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX, (d == 0 ? 54 : 36) * s);
            t.setTextColor(d == 0 ? Color.WHITE : d == 1 ? Color.argb(190, 244, 235, 211) : Color.argb(115, 244, 235, 211));
            t.setShadowLayer(d == 0 ? px(14) : 0, 0, 0, Color.argb(110, 233, 196, 106));
            t.setPadding(0, px(d == 0 ? 10 : 4), 0, px(d == 0 ? 10 : 4));
        }
    }

    // ================================================================ تشغيل الصوت من الشاشة
    private MediaPlayer mp;
    private String playingKey = "", doneKey = "";
    private boolean failed;

    private void play(TvProgram.Now np, String url) {
        String key = np.key();
        if (key.equals(playingKey) || key.equals(doneKey)) return;
        stopAudio();
        failed = false;
        if (url == null || url.isEmpty()) { doneKey = key; return; }
        playingKey = key;
        File f = cached(a, url);
        final long startedAt = System.currentTimeMillis(), offset = np.offset;
        MediaPlayer m = new MediaPlayer();
        mp = m;
        try {
            m.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            if (f != null) m.setDataSource(f.getAbsolutePath()); else m.setDataSource(url);
            m.setOnPreparedListener(x -> {
                if (x != mp) return;
                long pos = offset + (System.currentTimeMillis() - startedAt);
                if (pos > 3000) { try { x.seekTo((int) Math.min(Integer.MAX_VALUE, pos)); } catch (Exception ignored) { } }
                x.start();
            });
            m.setOnCompletionListener(x -> { if (x == mp) { doneKey = playingKey; stopAudio(); } });
            m.setOnErrorListener((x, what, extra) -> { if (x == mp) { failed = true; doneKey = playingKey; stopAudio(); } return true; });
            m.prepareAsync();
        } catch (Exception e) {
            failed = true;
            doneKey = key;
            stopAudio();
        }
    }

    void stopAudio() {
        MediaPlayer m = mp;
        mp = null;
        playingKey = "";
        if (m != null) {
            try { m.stop(); } catch (Exception ignored) { }
            try { m.release(); } catch (Exception ignored) { }
        }
    }

    // ================================================================ التنزيل المسبق
    private static File dir(Context c) { File d = new File(c.getCacheDir(), "tvaudio"); d.mkdirs(); return d; }

    private static String name(String url) {
        String ext = ".mp3";
        String path = url.replaceAll("[?#].*$", "");
        int dot = path.lastIndexOf('.');
        if (dot > path.lastIndexOf('/') && path.length() - dot <= 6) ext = path.substring(dot).toLowerCase(java.util.Locale.US);
        return Integer.toHexString(url.hashCode()) + Integer.toHexString(url.length()) + ext;
    }

    /** الملف المنزّل مسبقاً إن وُجد كاملاً */
    static File cached(Context c, String url) {
        File f = new File(dir(c), name(url));
        return f.exists() && f.length() > 1000 ? f : null;
    }

    private static volatile boolean prefetching;

    /** ينزّل مقاطع البرامج التي تبدأ خلال الساعات الثلاث القادمة ليشتغل الصوت بلا انقطاع، ويحذف القديم */
    static void prefetch(Context c, JSONArray prog) {
        if (prog == null || prefetching) return;
        prefetching = true;
        Context app = c.getApplicationContext();
        new Thread(() -> {
            try {
                long now = System.currentTimeMillis();
                File[] old = dir(app).listFiles();
                if (old != null) for (File f : old) if (now - f.lastModified() > 3L * 86_400_000L) f.delete();
                for (int i = 0; i < prog.length(); i++) {
                    JSONObject sl = prog.optJSONObject(i);
                    if (sl == null || !sl.optBoolean("sc") || sl.optLong("e") < now || sl.optLong("s") > now + 3 * 3_600_000L) continue;
                    JSONArray it = sl.optJSONArray("a");
                    if (it != null) for (int k = 0; k < it.length(); k++) {
                        String u = it.optJSONObject(k).optString("u");
                        if (!u.isEmpty() && cached(app, u) == null) download(app, u);
                    }
                }
            } catch (Exception ignored) {
            } finally { prefetching = false; }
        }).start();
    }

    private static void download(Context c, String url) {
        File out = new File(dir(c), name(url)), tmp = new File(dir(c), name(url) + ".part");
        try {
            HttpURLConnection con = null;
            String u = url;
            for (int r = 0; r < 5; r++) {
                con = (HttpURLConnection) new URL(u).openConnection();
                con.setConnectTimeout(20_000);
                con.setReadTimeout(60_000);
                con.setInstanceFollowRedirects(false);
                con.setRequestProperty("User-Agent", "JafariMinaret");
                int code = con.getResponseCode();
                if (code >= 300 && code < 400 && con.getHeaderField("Location") != null) {
                    u = new URL(new URL(u), con.getHeaderField("Location")).toString();
                    con.disconnect();
                    continue;
                }
                if (code != 200) { con.disconnect(); return; }
                break;
            }
            try (InputStream in = con.getInputStream(); OutputStream o = new FileOutputStream(tmp)) {
                byte[] b = new byte[64 * 1024];
                int n;
                while ((n = in.read(b)) > 0) o.write(b, 0, n);
            } finally { con.disconnect(); }
            if (tmp.length() > 1000) tmp.renameTo(out); else tmp.delete();
        } catch (Exception e) {
            tmp.delete();
        }
    }
}
