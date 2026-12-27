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
    private final LinearLayout linesBox;
    private final FrameLayout stage;                 // الأذان: عبارة واحدة كبيرة تنساب من عمق الشاشة
    private final TextView[] big = new TextView[2];
    private final TextView repTv;
    private final TextView[] lineTv = new TextView[5];
    // القرآن: الآية الحالية وحدها بخط المصحف، تُكبَّر حتى تملأ الإطار دون أن يُقطع شيء منها
    private final FrameLayout qBox, qArea;
    private final TextView qHead;
    private final TextView[] qAy = new TextView[2];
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

        qBox = new FrameLayout(a);
        qHead = tv("", 30, true, GOLD_L, true);
        qHead.setGravity(Gravity.CENTER);
        qHead.setSingleLine(true);
        qHead.setEllipsize(TextUtils.TruncateAt.END);
        qHead.setPadding(px(34), px(8), px(34), px(10));
        GradientDrawable hb = new GradientDrawable();
        hb.setCornerRadius(px(40));
        hb.setColor(Color.argb(150, 6, 40, 28));
        hb.setStroke(Math.max(1, px(2)), Color.argb(200, 233, 196, 106));
        qHead.setBackground(hb);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        hlp.setMargins(px(90), px(14), px(90), 0);
        qBox.addView(qHead, hlp);
        qArea = new FrameLayout(a);
        for (int i = 0; i < 2; i++) {
            TextView t = tv("", 60, false, Color.WHITE, true);
            t.setGravity(Gravity.CENTER);
            t.setTypeface(Fonts.typeface(a, "q"));
            t.setLineSpacing(0, 1.32f);
            t.setShadowLayer(px(10), 0, 0, Color.argb(90, 233, 196, 106));
            t.setAlpha(0f);
            qAy[i] = t;
            qArea.addView(t, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        }
        FrameLayout.LayoutParams alp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        alp.setMargins(px(40), px(88), px(40), px(22));
        qBox.addView(qArea, alp);
        qBox.setVisibility(View.GONE);
        mid.addView(qBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // زرّا تصحيح الكتابة مع صوت القارئ: على يسار ويمين النص، لمسؤول الجامع حين تُعرض الشاشة على هاتفه نفسه
        nudgeL = nudgeBtn("◀\nقدّم\nالكتابة", TvLive.NUDGE_MS);
        nudgeR = nudgeBtn("▶\nأخّر\nالكتابة", -TvLive.NUDGE_MS);
        mid.addView(nudgeL, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL));
        mid.addView(nudgeR, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL));

        stage = new FrameLayout(a);
        stage.setClipChildren(false);
        for (int i = 0; i < 2; i++) {
            TextView t = tv("", 100, true, GOLD_L, true);
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(3);
            t.setPadding(px(60), px(10), px(60), px(10));
            t.setShadowLayer(28 * s, 0, 0, Color.argb(170, 233, 196, 106));   // توهّج ذهبي خفيف
            t.setAlpha(0f);
            big[i] = t;
            stage.addView(t, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        repTv = tv("", 30, false, GOLD, false);
        repTv.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        rlp.setMargins(0, 0, 0, px(18));
        stage.addView(repTv, rlp);
        stage.setVisibility(View.GONE);
        mid.addView(stage, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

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
        boolean v = on && !TvLive.exact && TvLive.local != null && !TvLive.local.has("x") && Role.manager(a) && TvLink.linked(a).isEmpty()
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
        stopTick();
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

    // ---------------------------------------------------------------- الأذان: عبارة كبيرة مع صوت المؤذن
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private JSONObject adIt;
    private double adFrac;
    private long adBase = -1;           // وقت بدء التسجيل بساعة الجهاز (لحساب الموضع بين تحديثات الثانية)
    private boolean ticking;
    private String adKey = null, paRaw = null;
    private long[] paAt = new long[0];
    private String[] paTx = new String[0];
    private int front = 0;
    private int mode = 0;               // ١ أذان، ٢ قرآن

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!ticking) return;
            if (adBase >= 0) {
                long off = android.os.SystemClock.uptimeMillis() - adBase;
                if (mode == 2) renderQuran(off); else renderAdhan(off);
            }
            ui.postDelayed(this, 80);
        }
    };

    private void stopTick() {
        ticking = false;
        ui.removeCallbacks(tick);
        adKey = null;
        qKey = null;
        mode = 0;
    }

    private void showAdhan(double frac, JSONObject it, long offset) {
        linesBox.setVisibility(View.GONE);
        plain.setVisibility(View.GONE);
        qBox.setVisibility(View.GONE);
        stage.setVisibility(View.VISIBLE);
        showNudge(false);
        if (mode != 1) { stopTick(); mode = 1; }
        adIt = it;
        adFrac = frac;
        long base = android.os.SystemClock.uptimeMillis() - offset;
        if (adBase < 0 || Math.abs(base - adBase) > 400) adBase = base;   // تصحيح الانحراف فقط إن تجاوز ٠٫٤ ث
        if (!ticking) { ticking = true; ui.post(tick); }
    }

    /** يُستدعى كل ٨٠ ملي ثانية أثناء الأذان: يحدد العبارة الحالية، ويُدخلها بانسياب إن تغيّرت */
    private void renderAdhan(long offset) {
        JSONObject it = adIt;
        int units = TvSync.adhanUnits().length, u = synced(it, units, offset);
        String key, text;
        int phrase = -1, rep = 0;
        boolean quran = false;
        if (u >= 0 && tsVal != null && offset < tsVal[0]) {
            // قبل أول «الله أكبر»: ما قاله المؤذن في المقدمة (إن كُشف)
            parsePre(it == null ? "" : it.optString("pa", ""));
            int k = -1;
            for (int i = 0; i < paAt.length; i++) if (paAt[i] <= offset + 150) k = i;
            if (k < 0 && paAt.length > 0 && offset >= paAt[0] - 1500) k = 0;
            if (k >= 0) { key = "p" + k; text = paTx[k]; quran = paTx[k].contains("يا أيُّها") || paTx[k].contains("إنَّ اللهَ"); }
            else { key = "o"; text = "۞"; }
        } else {
            if (u >= 0) {
                phrase = TvSync.adhanPhrase(u);
                int acc = 0;
                for (int i = 0; i < phrase; i++) acc += TvProgram.ADHAN_REP[i];
                rep = u - acc;
                key = "u" + u;
            } else {
                phrase = TvProgram.lineAt(TvProgram.adhanWeights(), adFrac);
                key = "f" + phrase;
            }
            text = TvProgram.ADHAN[phrase];
        }
        if (phrase >= 0 && u >= 0) {
            StringBuilder d = new StringBuilder();
            for (int i = 0; i < TvProgram.ADHAN_REP[phrase]; i++) d.append(i > 0 ? "   " : "").append(i <= rep ? "●" : "○");
            repTv.setText(d.toString());
        } else repTv.setText("");
        if (key.equals(adKey)) return;
        adKey = key;
        TextView out = big[front], in = big[1 - front];
        front = 1 - front;
        int len = text.length();
        float size = len <= 4 ? 150 : len <= 12 ? 128 : len <= 26 ? 100 : len <= 50 ? 76 : len <= 90 ? 60 : 50;
        in.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * s);
        in.setTypeface(quran ? Fonts.typeface(a, "q") : Typeface.create(Typeface.SERIF, Typeface.BOLD));
        in.setText(text);
        // العبارة الجديدة تأتي من عمق الشاشة (صغيرة شفافة) وتكبر، والسابقة تتقدّم نحو المصلين وتتلاشى
        in.animate().cancel();
        in.setScaleX(0.35f); in.setScaleY(0.35f); in.setAlpha(0f); in.setTranslationY(px(40));
        in.animate().scaleX(1f).scaleY(1f).alpha(1f).translationY(0).setDuration(700)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2.2f)).start();
        out.animate().cancel();
        out.animate().scaleX(1.45f).scaleY(1.45f).alpha(0f).translationY(-px(20)).setDuration(450)
                .setInterpolator(new android.view.animation.AccelerateInterpolator(1.4f)).start();
    }

    private void parsePre(String raw) {
        if (raw.equals(paRaw)) return;
        paRaw = raw;
        List<Long> at = new ArrayList<>();
        List<String> tx = new ArrayList<>();
        for (String e : raw.split("~")) {
            int b = e.indexOf('|');
            if (b <= 0) continue;
            try { at.add(Long.parseLong(e.substring(0, b).trim())); tx.add(e.substring(b + 1).trim()); } catch (Exception ignored) { }
        }
        paAt = new long[at.size()];
        for (int i = 0; i < paAt.length; i++) paAt[i] = at.get(i);
        paTx = tx.toArray(new String[0]);
    }

    // ---------------------------------------------------------------- القرآن: آية واحدة بإطار المصحف
    private String qKey = null, qTitle = "";
    private double qFrac;
    private JSONObject qIt;
    private int qFront = 0, qLine = -1;
    private long qLineAt = 0;
    private String qPk = null;
    private List<String> qParts = new ArrayList<>();

    private void showQuran(String title, double frac, JSONObject it, long offset) {
        if (mode != 2) { stopTick(); mode = 2; }
        stage.setVisibility(View.GONE);
        qBox.setVisibility(View.VISIBLE);
        showNudge(true);
        if (qBox.getPaddingLeft() != linesBox.getPaddingLeft() - px(40)) {
            int side = Math.max(0, linesBox.getPaddingLeft() - px(40));   // مساحة أزرار التصحيح إن ظهرت
            qBox.setPadding(side, 0, side, 0);
        }
        String head = "۞  " + title + "  ۞";
        if (!head.equals(qTitle)) { qTitle = head; qHead.setText(head); }
        qIt = it;
        qFrac = frac;
        long base = android.os.SystemClock.uptimeMillis() - offset;
        if (adBase < 0 || Math.abs(base - adBase) > 400) adBase = base;
        if (!ticking) { ticking = true; ui.post(tick); }
    }

    private void renderQuran(long offset) {
        if (lines.isEmpty()) return;
        int aw = qArea.getWidth(), ah = qArea.getHeight();
        if (aw <= 0 || ah <= 0) return;
        int sy = synced(qIt, lines.size(), offset);
        int cur = sy >= 0 ? sy : TvProgram.lineAt(w, qFrac);
        cur = Math.max(0, Math.min(lines.size() - 1, cur));
        long now = android.os.SystemClock.uptimeMillis();
        if (cur != qLine) { qLine = cur; qLineAt = now; }
        String text = lines.get(cur);
        boolean bas = !text.contains("﴿");    // سطر البسملة وحده
        TextView probe = qAy[1 - qFront];
        Typeface tf = Fonts.typeface(a, "q");
        int pad = px(6);
        int availW = aw - pad * 2, availH = (int) ((ah - pad * 2) * 0.86f);   // هامش لعلامات الوقف فوق السطر الأول
        float max = (bas ? 70 : 76) * s, min = 30 * s;
        // الآية الطويلة جداً تُعرض أجزاءً متتابعة مع صوت القارئ بدل تصغيرها حتى لا تُقرأ
        String pk = cur + "|" + text.length() + "|" + availW + "x" + availH;
        if (!pk.equals(qPk)) { qPk = pk; qParts = fitParts(text, tf, availW, availH, min); }
        List<String> parts = qParts;
        int part = 0;
        if (parts.size() > 1) {
            double f;
            if (sy >= 0 && tsVal != null && cur + 1 < tsVal.length) {
                long st = tsVal[cur], en = tsVal[cur + 1];
                f = en > st ? (offset - st) / (double) (en - st) : 0;
            } else {
                f = (now - qLineAt) / (double) Math.max(4000, text.length() * 95L);
            }
            double tot = 0, acc = 0;
            for (String pp : parts) tot += pp.length();
            for (int i = 0; i < parts.size(); i++) {
                acc += parts.get(i).length();
                if (f * tot < acc) { part = i; break; }
                part = i;
            }
        }
        String key = cur + ":" + part;
        if (key.equals(qKey)) return;
        qKey = key;
        String shown = parts.get(part);
        float size = fitSize(shown, tf, availW, availH, max, min);
        TextView in = probe, out = qAy[qFront];
        qFront = 1 - qFront;
        in.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        in.setTextColor(bas ? GOLD_L : Color.WHITE);
        android.text.SpannableString sp = new android.text.SpannableString(shown);
        int k = shown.indexOf('﴿');
        if (k >= 0) sp.setSpan(new android.text.style.ForegroundColorSpan(GOLD), k, shown.length(), 0);
        in.setText(sp);
        in.animate().cancel();
        in.setAlpha(0f);
        in.setTranslationY(px(18));
        in.animate().alpha(1f).translationY(0).setDuration(520)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f)).start();
        out.animate().cancel();
        out.animate().alpha(0f).translationY(-px(14)).setDuration(380).start();
    }

    private android.text.StaticLayout layoutOf(CharSequence t, Typeface tf, float size, int width) {
        android.text.TextPaint p = new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(tf);
        p.setTextSize(size);
        return android.text.StaticLayout.Builder.obtain(t, 0, t.length(), p, Math.max(1, width))
                .setAlignment(android.text.Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0, 1.32f).setIncludePad(false)
                .setTextDirection(android.text.TextDirectionHeuristics.RTL).build();
    }

    /** أكبر حجم خط يتسع فيه النص كاملاً للإطار */
    private float fitSize(String t, Typeface tf, int wpx, int hpx, float max, float min) {
        float lo = min, hi = max;
        if (layoutOf(t, tf, hi, wpx).getHeight() <= hpx) return hi;
        for (int i = 0; i < 12; i++) {
            float mid = (lo + hi) / 2;
            if (layoutOf(t, tf, mid, wpx).getHeight() <= hpx) lo = mid; else hi = mid;
        }
        return lo;
    }

    /** يقسم الآية إلى أجزاء يتسع كل منها بأصغر حجم مقروء (جزء واحد في الغالب) */
    private List<String> fitParts(String t, Typeface tf, int wpx, int hpx, float min) {
        List<String> out = new ArrayList<>();
        if (layoutOf(t, tf, min, wpx).getHeight() <= hpx) { out.add(t); return out; }
        String[] ws = t.split(" ");
        StringBuilder cur = new StringBuilder();
        for (String wd : ws) {
            String trial = cur.length() == 0 ? wd : cur + " " + wd;
            if (cur.length() > 0 && layoutOf(trial + " …", tf, min * 1.15f, wpx).getHeight() > hpx) {
                out.add(cur + " …");
                cur = new StringBuilder(wd);
            } else {
                cur = new StringBuilder(trial);
            }
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    private void showLines(String tx, double frac, String title, JSONObject it, long offset) {
        if (mode == 1) stopTick();
        stage.setVisibility(View.GONE);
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
            if (mode == 2) stopTick();
            qBox.setVisibility(View.GONE);
            linesBox.setVisibility(View.GONE);
            plain.setVisibility(View.VISIBLE);
            plain.setText("۞\n" + title + "\n۞");
            return;
        }
        plain.setVisibility(View.GONE);
        boolean quran = tx.startsWith("Q:") || tx.startsWith("J:") || tx.startsWith("H:");
        if (quran) {
            linesBox.setVisibility(View.GONE);
            showQuran(title, frac, it, offset);
            return;
        }
        if (mode == 2) stopTick();
        qBox.setVisibility(View.GONE);
        linesBox.setVisibility(View.VISIBLE);
        showNudge(true);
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
