package iq.jafari.mathana;

import android.content.Context;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * عدّاد الركعات: يوضع الهاتف أمام موضع السجود، فيعدّ السجدات بحساس القرب
 * (كل سجدتين ركعة) ويعرض رقم الركعة، وينبّه عند التشهد وعند تمام الصلاة.
 */
public class RakaActivity extends BaseScreen implements SensorEventListener {
    static final String[] PRAYERS = {"الصبح (ركعتان)", "الظهر (٤)", "العصر (٤)", "المغرب (٣)", "العشاء (٤)", "صلاة ركعتين"};
    static final int[] RAKAAT = {2, 4, 4, 3, 4, 2};

    private int choice = 0, sajdas = 0;
    private boolean near = false;
    private long lastChange = 0;
    private SensorManager sm;
    private Sensor prox;
    private float maxRange = 5f;
    private TextView big, hint;
    private ToneGenerator tone;

    @Override String screenTitle() { return "عدّاد الركعات"; }

    @Override void render() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        prox = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_PROXIMITY);
        if (prox != null) maxRange = prox.getMaximumRange();

        LinearLayout ch = Ui.card(this);
        ch.addView(Ui.row(this, "الصلاة", PRAYERS[choice], v -> Ui.choose(this, "اختر الصلاة", PRAYERS, choice, w -> { choice = w; sajdas = 0; refresh(); })));
        box.addView(ch);

        big = bigCounter("", v -> count());
        big.setTextSize(30 * Ui.scale);
        box.addView(big);
        hint = Ui.text(this, "", 17, true, Ui.GREEN);
        hint.setGravity(Gravity.CENTER);
        box.addView(hint);

        LinearLayout r = Ui.hbox(this);
        r.addView(Ui.button(this, "بدء من جديد", v -> { sajdas = 0; show(); }), Ui.weight(1));
        r.addView(Ui.button(this, "تراجع سجدة", v -> { if (sajdas > 0) sajdas--; show(); }), Ui.weight(1));
        box.addView(r);

        LinearLayout n = noteCard();
        n.addView(Ui.text(this, prox != null
                ? "ضع الهاتف على الأرض أمام موضع السجود والشاشة إلى الأعلى. عند كل سجدة يقترب الرأس من أعلى الهاتف فيُعدّ تلقائياً، "
                + "وكل سجدتين ركعة. جرّبه قبل الصلاة. يمكنك أيضاً الضغط على الدائرة بعد كل سجدة."
                : "هاتفك لا يحتوي حساس قرب؛ اضغط على الدائرة بعد كل سجدة، وكل سجدتين ركعة.", 13, false, Color.parseColor("#5C4410")));
        n.addView(Ui.text(this, "هذه أداة مساعدة للتذكير فقط، والعبرة بيقين المصلّي وأحكام الشك عند مرجعه.", 12, false, Ui.MUTED));
        box.addView(n);
        show();
    }

    private void count() {
        int total = RAKAAT[choice] * 2;
        if (sajdas >= total) return;
        sajdas++;
        big.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        if (sajdas % 2 == 0) beep(sajdas >= total ? 3 : 1);
        show();
    }

    private void show() {
        int total = RAKAAT[choice] * 2;
        int raka = Math.min(RAKAAT[choice], sajdas / 2 + 1);
        boolean done = sajdas >= total;
        if (done) {
            big.setText("✓\nتمّت");
            hint.setText("تمّت الصلاة — " + ar(RAKAAT[choice]) + " ركعات");
            return;
        }
        big.setText("الركعة\n" + ar(raka) + "\nالسجدة " + ar(sajdas % 2 + 1));
        int completed = sajdas / 2;
        String h = "";
        if (sajdas % 2 == 0 && completed == 2 && RAKAAT[choice] > 2) h = "أتممتَ ركعتين: التشهد ثم القيام للثالثة";
        else if (sajdas % 2 == 0 && completed == RAKAAT[choice] - 1 && completed > 0) h = "هذه الركعة الأخيرة";
        hint.setText(h);
    }

    private void beep(int times) {
        try {
            if (tone == null) tone = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60);
            for (int i = 0; i < times; i++) {
                final int d = i * 350;
                big.postDelayed(() -> { try { tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150); } catch (Exception ignored) { } }, d);
            }
        } catch (Exception ignored) { }
    }

    @Override protected void onResume() {
        super.onResume();
        if (sm != null && prox != null) sm.registerListener(this, prox, SensorManager.SENSOR_DELAY_NORMAL);
    }

    @Override protected void onPause() {
        super.onPause();
        if (sm != null) sm.unregisterListener(this);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (tone != null) { try { tone.release(); } catch (Exception ignored) { } }
    }

    @Override public void onSensorChanged(SensorEvent e) {
        boolean isNear = e.values[0] < Math.min(maxRange, 5f) * 0.6f || e.values[0] == 0f;
        long now = System.currentTimeMillis();
        if (isNear && !near && now - lastChange > 1500) {
            // سجدة جديدة: الاقتراب بعد ابتعاد لا يقل عن ثانية ونصف
            count();
        }
        if (isNear != near) lastChange = now;
        near = isNear;
    }

    @Override public void onAccuracyChanged(Sensor s, int a) { }
}
