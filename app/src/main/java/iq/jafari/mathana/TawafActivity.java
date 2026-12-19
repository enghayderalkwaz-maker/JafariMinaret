package iq.jafari.mathana;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalTime;
import java.util.Locale;

/**
 * عدّاد الطواف والسعي.
 * لا يُحسب الشوط إلا بضغط مستمر ٣ ثوانٍ على الدائرة (تمتلئ الحلقة أثناء الضغط)،
 * فاللمسة العابرة في الزحام أو في الجيب لا تُحسب. عند الحساب: اهتزاز بعدد الشوط، ونغمة، وإعلان صوتي.
 */
public class TawafActivity extends BaseScreen {
    static final String[] MODES = {"الطواف", "السعي"};
    static final String[] ORD = {"الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع"};
    static final long HOLD_MS = 3000;

    private TextToSpeech tts;
    private boolean ttsReady = false;

    @Override String screenTitle() { return "الطواف والسعي"; }

    private SharedPreferences sp() { return getSharedPreferences("tawaf", MODE_PRIVATE); }

    @Override protected void onDestroy() {
        if (tts != null) try { tts.shutdown(); } catch (Exception ignored) { }
        super.onDestroy();
    }

    private void initTts() {
        if (tts != null) return;
        try {
            tts = new TextToSpeech(getApplicationContext(), st -> {
                if (st == TextToSpeech.SUCCESS) {
                    int r = tts.setLanguage(new Locale("ar"));
                    ttsReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED;
                    if (ttsReady) runOnUiThread(() -> { applyVoice(); refresh(); });
                }
            });
        } catch (Exception ignored) { }
    }

    @Override void render() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        initTts();
        int mode = sp().getInt("mode", 0);
        boolean voice = !"off".equals(sp().getString("voiceName", ""));
        String times = sp().getString("t" + mode, "");
        int n = times.isEmpty() ? 0 : times.split(",").length;

        LinearLayout tabs = Ui.hbox(this);
        for (int i = 0; i < 2; i++) {
            final int k = i;
            tabs.addView(i == mode ? Ui.primary(this, MODES[i], v -> {}) : Ui.button(this, MODES[i], v -> { sp().edit().putInt("mode", k).apply(); refresh(); }), Ui.weight(1));
        }
        box.addView(tabs);

        String sub = n >= 7 ? "" : mode == 1 ? (n % 2 == 0 ? "من الصفا إلى المروة" : "من المروة إلى الصفا") : "من ٧";
        HoldRing ring = new HoldRing(this, n >= 7 ? "✓" : ar(n + 1), n >= 7 ? "تمّ " + MODES[mode] : "الشوط", sub, n < 7);
        ring.onDone = () -> {
            String t = LocalTime.now().toString().substring(0, 5);
            sp().edit().putString("t" + mode, times.isEmpty() ? t : times + "," + t).apply();
            announce(n + 1, mode, voice);
            refresh();
        };
        int size = Math.min(getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 48), Ui.dp(this, 300));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.setMargins(0, Ui.dp(this, 14), 0, Ui.dp(this, 8));
        box.addView(ring, lp);

        TextView h = Ui.text(this, n >= 7 ? (mode == 0 ? "صلِّ ركعتي الطواف خلف المقام" : "تقبّل الله سعيك")
                : "اضغط على الدائرة باستمرار ٣ ثوانٍ عند إكمال الشوط", 17, true, Ui.GREEN);
        h.setGravity(Gravity.CENTER);
        box.addView(h);
        TextView h2 = Ui.text(this, n >= 7 ? "" : "تمتلئ الحلقة أثناء الضغط، ولا يُحسب الشوط إن رفعت إصبعك قبل امتلائها. عند الحساب يهتز الهاتف بعدد الشوط ويُعلَن رقمه.", 14, false, Ui.MUTED);
        h2.setGravity(Gravity.CENTER);
        h2.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 10));
        if (n < 7) box.addView(h2);

        LinearLayout r = Ui.hbox(this);
        r.addView(Ui.button(this, "↶ إلغاء آخر شوط", v -> {
            if (times.isEmpty()) return;
            Ui.confirm(this, "إلغاء الشوط " + ORD[Math.min(6, n - 1)] + "؟", () -> {
                int i = times.lastIndexOf(',');
                sp().edit().putString("t" + mode, i < 0 ? "" : times.substring(0, i)).apply();
                refresh();
            });
        }), Ui.weight(1));
        r.addView(Ui.button(this, "بدء من جديد", v -> Ui.confirm(this, "تصفير العدّاد؟", () -> { sp().edit().putString("t" + mode, "").apply(); refresh(); })), Ui.weight(1));
        box.addView(r);

        HomeUi.actionRow(this, box,
                HomeUi.action(this, "dua", mode == 0 ? "أدعية الطواف" : "أدعية السعي", Ui.GREEN, v -> HajjActivity.open(this, mode == 0 ? "dua_tawaf" : "dua_sai")),
                HomeUi.action(this, "kaaba", "مناسك الحج والعمرة", Ui.GREEN, v -> HajjActivity.open(this, null)));

        LinearLayout opt = Ui.card(this);
        opt.addView(Ui.row(this, "صوت إعلان الشوط", voiceLabel(), v -> chooseVoice()));
        opt.addView(Ui.row(this, "سرعة النطق", RATES[Math.max(0, Math.min(2, sp().getInt("rate", 1)))], v ->
                Ui.choose(this, "سرعة النطق", RATES, sp().getInt("rate", 1), w -> { sp().edit().putInt("rate", w).apply(); applyVoice(); refresh(); })));
        opt.addView(Ui.button(this, "▶ تجربة الإعلان", v -> announce(Math.max(1, Math.min(6, n + 1)), mode, voice)));
        box.addView(opt);

        if (n > 0) {
            LinearLayout c = Ui.card(this);
            String[] ts = times.split(",");
            for (int i = 0; i < ts.length; i++) c.addView(Ui.text(this, "الشوط " + ORD[Math.min(6, i)] + " — أُكمل الساعة " + MosqueTvActivity.ar(ts[i]), 15, false, Ui.INK));
            box.addView(c);
        }
        box.addView(Ui.text(this, "أداة تذكير فقط؛ والعبرة بيقين الحاج وأحكام الشك في رسالة مرجعه.", 13, false, Ui.MUTED));
    }

    /** تنبيه إكمال الشوط: اهتزاز بعدد الشوط + نغمة + إعلان صوتي */
    private void announce(int lap, int mode, boolean voice) {
        try {
            Vibrator vb = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (vb != null && vb.hasVibrator()) {
                long[] p = new long[lap * 2];
                for (int i = 0; i < lap; i++) { p[i * 2] = i == 0 ? 0 : 280; p[i * 2 + 1] = 220; }
                if (Build.VERSION.SDK_INT >= 26) vb.vibrate(VibrationEffect.createWaveform(p, -1));
            }
        } catch (Exception ignored) { }
        try {
            ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_MUSIC, 80);
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 250);
            new Handler(Looper.getMainLooper()).postDelayed(tg::release, 600);
        } catch (Exception ignored) { }
        if (voice && ttsReady && tts != null) {
            String msg = lap >= 7 ? "تمّ الشوط السابع، تمّ " + MODES[mode]
                    : "تمّ الشوط " + ORD[lap - 1] + "، بقي " + remain(7 - lap);
            try { tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "lap" + lap); } catch (Exception ignored) { }
        }
    }

    static final String[] RATES = {"بطيئة", "عادية", "سريعة"};
    private static final float[] RATE_V = {0.8f, 1.0f, 1.2f};

    /** أصوات النطق العربية المتاحة في الهاتف */
    private java.util.List<android.speech.tts.Voice> arabicVoices() {
        java.util.List<android.speech.tts.Voice> out = new java.util.ArrayList<>();
        if (tts == null || !ttsReady) return out;
        try {
            for (android.speech.tts.Voice v : tts.getVoices())
                if (v.getLocale() != null && "ar".equals(v.getLocale().getLanguage()) && !v.isNetworkConnectionRequired()) out.add(v);
            out.sort((a, b) -> a.getName().compareTo(b.getName()));
        } catch (Exception ignored) { }
        return out;
    }

    private String voiceLabel() {
        String vn = sp().getString("voiceName", "");
        if ("off".equals(vn)) return "نغمة واهتزاز فقط (بدون كلام)";
        if (vn.isEmpty()) return "صوت الهاتف الافتراضي";
        java.util.List<android.speech.tts.Voice> l = arabicVoices();
        for (int i = 0; i < l.size(); i++) if (l.get(i).getName().equals(vn)) return "الصوت " + ar(i + 1);
        return "صوت الهاتف الافتراضي";
    }

    private void chooseVoice() {
        java.util.List<android.speech.tts.Voice> l = arabicVoices();
        String[] items = new String[l.size() + 2];
        items[0] = "صوت الهاتف الافتراضي";
        for (int i = 0; i < l.size(); i++) items[i + 1] = "الصوت " + ar(i + 1) + "  (" + l.get(i).getLocale().getDisplayCountry(new Locale("ar")) + ")";
        items[items.length - 1] = "نغمة واهتزاز فقط (بدون كلام)";
        if (!ttsReady) Ui.info(this, "صوت الإعلان", "لا يوجد محرك نطق عربي في هذا الهاتف. ثبّت «خدمات Google للنطق» من متجر Play ثم أضف اللغة العربية من إعدادات الهاتف ← تحويل النص إلى كلام. وإلى ذلك الحين يبقى التنبيه بالنغمة والاهتزاز.");
        Ui.choose(this, "صوت إعلان الشوط", items, -1, w -> {
            String name = w == 0 ? "" : w == items.length - 1 ? "off" : l.get(w - 1).getName();
            sp().edit().putString("voiceName", name).apply();
            applyVoice();
            refresh();
            if (!"off".equals(name)) announce(1, sp().getInt("mode", 0), true);
        });
    }

    private void applyVoice() {
        if (tts == null || !ttsReady) return;
        try {
            tts.setSpeechRate(RATE_V[Math.max(0, Math.min(2, sp().getInt("rate", 1)))]);
            String vn = sp().getString("voiceName", "");
            if (!vn.isEmpty() && !"off".equals(vn))
                for (android.speech.tts.Voice v : tts.getVoices()) if (v.getName().equals(vn)) { tts.setVoice(v); return; }
            tts.setLanguage(new Locale("ar"));
        } catch (Exception ignored) { }
    }

    private static String remain(int k) {
        switch (k) {
            case 1: return "شوط واحد";
            case 2: return "شوطان";
            default: return new String[]{"", "", "", "ثلاثة", "أربعة", "خمسة", "ستة"}[k] + " أشواط";
        }
    }

    /** دائرة الضغط المستمر: الحلقة تمتلئ خلال ٣ ثوانٍ، وتُصفَّر إن رُفع الإصبع */
    static final class HoldRing extends View {
        Runnable onDone;
        private final String big, top, bottom;
        private final boolean active;
        private float progress = 0f;
        private long downAt = 0;
        private boolean fired = false;
        private final Handler hh = new Handler(Looper.getMainLooper());
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), track = new Paint(Paint.ANTI_ALIAS_FLAG),
                prog = new Paint(Paint.ANTI_ALIAS_FLAG), txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Runnable step = new Runnable() {
            @Override public void run() {
                if (downAt == 0) return;
                progress = Math.min(1f, (System.currentTimeMillis() - downAt) / (float) HOLD_MS);
                invalidate();
                if (progress >= 1f && !fired) {
                    fired = true;
                    performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    if (onDone != null) onDone.run();
                    return;
                }
                hh.postDelayed(this, 16);
            }
        };

        HoldRing(Context c, String big, String top, String bottom, boolean active) {
            super(c);
            this.big = big; this.top = top; this.bottom = bottom; this.active = active;
            fill.setColor(Color.parseColor("#0F5132"));
            track.setStyle(Paint.Style.STROKE);
            track.setColor(Color.parseColor("#33E9C46A"));
            prog.setStyle(Paint.Style.STROKE);
            prog.setColor(Color.parseColor("#E9C46A"));
            prog.setStrokeCap(Paint.Cap.ROUND);
            txt.setColor(Color.WHITE);
            txt.setTextAlign(Paint.Align.CENTER);
            setContentDescription(active ? "اضغط باستمرار ثلاث ثوانٍ لحساب الشوط" : top);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (!active) return true;
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    downAt = System.currentTimeMillis();
                    fired = false;
                    hh.removeCallbacks(step);
                    hh.post(step);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    downAt = 0;
                    hh.removeCallbacks(step);
                    if (!fired) { progress = 0f; invalidate(); }
                    return true;
            }
            return true;
        }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f;
            float stroke = w * 0.06f, r = Math.min(w, h) / 2f - stroke;
            cv.drawCircle(cx, cy, r - stroke * 0.6f, fill);
            track.setStrokeWidth(stroke);
            prog.setStrokeWidth(stroke);
            RectF ov = new RectF(cx - r, cy - r, cx + r, cy + r);
            cv.drawArc(ov, 0, 360, false, track);
            if (progress > 0) cv.drawArc(ov, -90, 360 * progress, false, prog);
            else if (!active) cv.drawArc(ov, 0, 360, false, prog);
            txt.setTypeface(Typeface.DEFAULT);
            txt.setTextSize(w * 0.075f);
            cv.drawText(top, cx, cy - w * 0.17f, txt);
            txt.setTypeface(Typeface.DEFAULT_BOLD);
            txt.setTextSize(w * 0.30f);
            cv.drawText(big, cx, cy + w * 0.11f, txt);
            txt.setTypeface(Typeface.DEFAULT);
            txt.setTextSize(w * 0.065f);
            String b = progress > 0 && progress < 1 ? "استمر بالضغط…" : bottom;
            cv.drawText(b, cx, cy + w * 0.25f, txt);
        }
    }
}
