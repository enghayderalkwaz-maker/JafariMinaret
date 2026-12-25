package iq.jafari.mathana;

import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;

/** المسبحة: تسبيح الزهراء (ع) بمراحله الثلاث، والتسبيح الحر، والاستغفار */
public class TasbihActivity extends BaseScreen {
    static final String[] MODES = {"تسبيح الزهراء (ع)", "تسبيح حر", "الاستغفار"};
    static final String[][] ZAHRA = {{"الله أكبر", "34"}, {"الحمد لله", "33"}, {"سبحان الله", "33"}};

    private int mode, n;
    private TextView counter, stage;

    @Override String screenTitle() { return "المسبحة والأوراد"; }

    private SharedPreferences sp() { return getSharedPreferences("tasbih", MODE_PRIVATE); }

    @Override void render() {
        mode = sp().getInt("mode", 0);
        n = sp().getInt("n" + mode, 0);
        LinearLayout tabs = Ui.hbox(this);
        for (int i = 0; i < MODES.length; i++) {
            final int k = i;
            tabs.addView(i == mode ? Ui.primary(this, MODES[i], v -> {}) : Ui.button(this, MODES[i], v -> {
                sp().edit().putInt("mode", k).apply(); refresh();
            }), Ui.weight(1));
        }
        box.addView(tabs);

        stage = Ui.text(this, "", 22, true, Ui.GREEN);
        stage.setGravity(Gravity.CENTER);
        box.addView(stage);
        counter = bigCounter("", v -> tap());
        counter.setTextSize(54 * Ui.scale);
        box.addView(counter);

        LinearLayout row = Ui.hbox(this);
        row.addView(Ui.button(this, "إعادة من البداية", v -> { n = 0; save(); show(); }), Ui.weight(1));
        row.addView(Ui.button(this, "تراجع واحدة", v -> { if (n > 0) n--; save(); show(); }), Ui.weight(1));
        box.addView(row);
        String today = LocalDate.now().toString();
        int times = today.equals(sp().getString("day", "")) ? sp().getInt("today", 0) : 0;
        TextView st = Ui.text(this, "أتممتَ اليوم: " + times + " مرة · اضغط الدائرة للعدّ، وينبّه الهاتف عند تمام كل ذكر.", 13, false, Ui.MUTED);
        st.setGravity(Gravity.CENTER);
        box.addView(st);
        box.addView(Feedback.row(this, "tasbih", this::refresh));
        awrad();
        show();
    }

    private void tap() {
        n++;
        boolean boundary = false, done = false;
        if (mode == 0) {
            if (n == 34 || n == 67) boundary = true;
            if (n >= 100) { done = true; }
        } else if (mode == 2 && n % 70 == 0) boundary = true;
        else if (mode == 1 && n % 33 == 0) boundary = true;
        Feedback.tap(this, "tasbih", boundary || done);
        if (done) {
            String today = LocalDate.now().toString();
            int times = today.equals(sp().getString("day", "")) ? sp().getInt("today", 0) : 0;
            sp().edit().putString("day", today).putInt("today", times + 1).apply();
            n = 0;
            save();
            Ui.info(this, "تقبّل الله", "تمّ تسبيح الزهراء (ع).");
            refresh();
            return;
        }
        save();
        show();
    }

    private void save() { sp().edit().putInt("n" + mode, n).apply(); }

    /** أورادي اليومية (كانت زراً مستقلاً): كل ورد مع تقدّمه اليوم، والضغط يفتح عدّاده */
    private void awrad() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, "📿 أورادي اليومية"));
        android.content.SharedPreferences a = getSharedPreferences("adhkar", MODE_PRIVATE);
        org.json.JSONArray list;
        try { list = new org.json.JSONArray(a.getString("list", "")); } catch (Exception e) { list = null; }
        boolean today = LocalDate.now().toString().equals(a.getString("day", ""));
        if (list == null || list.length() == 0) {
            card.addView(Ui.text(this, "أضف أذكارك اليومية بعدد محدد لكل منها، ويُصفَّر العدّ كل يوم.", 13, false, Ui.MUTED));
        } else for (int i = 0; i < list.length(); i++) {
            org.json.JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            int done = today ? o.optInt("n") : 0, g = o.optInt("g", 100);
            final int k = i;
            card.addView(Ui.row(this, o.optString("t"), (done >= g ? "✓ " : "") + ar(done) + " من " + ar(g),
                    v -> startActivity(new android.content.Intent(this, AdhkarActivity.class).putExtra("open", k))));
        }
        card.addView(Ui.button(this, "＋ إضافة وإدارة الأوراد", v -> startActivity(new android.content.Intent(this, AdhkarActivity.class))));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 14), 0, 0);
        box.addView(card, lp);
    }

    @Override protected void onResume() { super.onResume(); if (box != null && box.getChildCount() > 0) refresh(); }

    private void show() {
        if (mode == 0) {
            int rest = n, i = 0;
            while (i < 2 && rest >= Integer.parseInt(ZAHRA[i][1])) { rest -= Integer.parseInt(ZAHRA[i][1]); i++; }
            stage.setText(ZAHRA[i][0] + "  (" + ar(i + 1) + " من ٣)");
            counter.setText(ar(rest) + "\nمن " + ar(Integer.parseInt(ZAHRA[i][1])));
        } else if (mode == 2) {
            stage.setText("أستغفر الله وأتوب إليه");
            counter.setText(ar(n));
        } else {
            stage.setText("سبحان الله");
            counter.setText(ar(n));
        }
    }
}
