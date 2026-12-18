package iq.jafari.mathana;

import android.app.Activity;
import android.content.Context;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.widget.LinearLayout;

/**
 * التنبيه عند النقر في المسبحة والأوراد وغيرها: صوت واهتزاز، أو أحدهما، أو بدون.
 * الاهتزاز يُطلب صراحة من محرّك الاهتزاز (لا يعتمد على إعداد «اهتزاز اللمس» في الهاتف).
 */
final class Feedback {
    private Feedback() {}

    static final String[] MODES = {"الصوت والاهتزاز", "الاهتزاز فقط", "الصوت فقط", "بدون"};
    private static ToneGenerator tone;

    static int mode(Context c, String key) { return Store.state(c).getInt("fb_" + key, 1); }

    static void setMode(Context c, String key, int m) { Store.state(c).edit().putInt("fb_" + key, m).apply(); }

    /** نقرة عادية (strong=false) أو تمام ذكر/حدّ (strong=true) */
    static void tap(Context c, String key, boolean strong) {
        int m = mode(c, key);
        if (m == 0 || m == 1) vibrate(c, strong ? new long[]{0, 120, 90, 120} : new long[]{0, 35});
        if (m == 0 || m == 2) beep(strong);
    }

    static void vibrate(Context c, long[] pattern) {
        try {
            Vibrator vb = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (vb != null && vb.hasVibrator() && Build.VERSION.SDK_INT >= 26)
                vb.vibrate(VibrationEffect.createWaveform(pattern, -1));
        } catch (Exception ignored) { }
    }

    static synchronized void beep(boolean strong) {
        try {
            if (tone == null) tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 70);
            tone.startTone(strong ? ToneGenerator.TONE_PROP_ACK : ToneGenerator.TONE_PROP_BEEP, strong ? 220 : 45);
        } catch (Exception ignored) { tone = null; }
    }

    /** سطر الإعداد في الشاشة: «التنبيه عند النقر» */
    static LinearLayout row(Activity a, String key, Runnable after) {
        return Ui.row(a, "التنبيه عند النقر", MODES[mode(a, key)], v -> Ui.choose(a, "التنبيه عند النقر", MODES, mode(a, key), w -> {
            setMode(a, key, w);
            tap(a, key, true);
            if (after != null) after.run();
        }));
    }
}
