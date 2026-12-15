package iq.jafari.mathana;

import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalTime;
import java.util.Locale;

/** عدّاد الطواف والسعي: سبعة أشواط مع وقت كل شوط */
public class TawafActivity extends BaseScreen {
    static final String[] MODES = {"الطواف", "السعي"};

    @Override String screenTitle() { return "الطواف والسعي"; }

    private SharedPreferences sp() { return getSharedPreferences("tawaf", MODE_PRIVATE); }

    @Override void render() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        int mode = sp().getInt("mode", 0);
        String times = sp().getString("t" + mode, "");
        int n = times.isEmpty() ? 0 : times.split(",").length;

        LinearLayout tabs = Ui.hbox(this);
        for (int i = 0; i < 2; i++) {
            final int k = i;
            tabs.addView(i == mode ? Ui.primary(this, MODES[i], v -> {}) : Ui.button(this, MODES[i], v -> { sp().edit().putInt("mode", k).apply(); refresh(); }), Ui.weight(1));
        }
        box.addView(tabs);

        String label;
        if (n >= 7) label = "✓\nتمّ " + MODES[mode];
        else if (mode == 1) label = "الشوط " + ar(n + 1) + "\n" + (n % 2 == 0 ? "من الصفا إلى المروة" : "من المروة إلى الصفا");
        else label = "الشوط\n" + ar(n + 1) + "\nمن ٧";
        TextView big = bigCounter(label, v -> {
            if (n >= 7) return;
            String t = LocalTime.now().toString().substring(0, 5);
            sp().edit().putString("t" + mode, times.isEmpty() ? t : times + "," + t).apply();
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            refresh();
        });
        big.setTextSize(24 * Ui.scale);
        box.addView(big);
        TextView h = Ui.text(this, n >= 7 ? (mode == 0 ? "صلِّ ركعتي الطواف خلف المقام" : "تقبّل الله سعيك") : "اضغط عند إكمال كل شوط", 16, true, Ui.GREEN);
        h.setGravity(Gravity.CENTER);
        box.addView(h);

        if (n > 0) {
            LinearLayout c = Ui.card(this);
            String[] ts = times.split(",");
            for (int i = 0; i < ts.length; i++) c.addView(Ui.text(this, String.format(Locale.US, "الشوط %d — أُكمل الساعة %s", i + 1, ts[i]), 14, false, Ui.INK));
            box.addView(c);
        }
        LinearLayout r = Ui.hbox(this);
        r.addView(Ui.button(this, "تراجع شوطاً", v -> {
            if (times.isEmpty()) return;
            int i = times.lastIndexOf(',');
            sp().edit().putString("t" + mode, i < 0 ? "" : times.substring(0, i)).apply();
            refresh();
        }), Ui.weight(1));
        r.addView(Ui.button(this, "بدء من جديد", v -> Ui.confirm(this, "تصفير العدّاد؟", () -> { sp().edit().putString("t" + mode, "").apply(); refresh(); })), Ui.weight(1));
        box.addView(r);
        box.addView(Ui.text(this, "أداة تذكير فقط؛ والعبرة بيقين الحاج وأحكام الشك في رسالة مرجعه.", 12, false, Ui.MUTED));
    }
}
