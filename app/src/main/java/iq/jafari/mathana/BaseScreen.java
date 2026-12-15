package iq.jafari.mathana;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** أساس الشاشات البسيطة: شريط عنوان، تمرير، مظهر، وإعادة الرسم */
abstract class BaseScreen extends Activity {
    protected LinearLayout box;
    protected ScrollView scroll;

    abstract String screenTitle();
    abstract void render();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.header(this, screenTitle(), true);
        root.addView(top);
        scroll = new ScrollView(this);
        box = Ui.vbox(this);
        int p = Ui.dp(this, 12);
        box.setPadding(p, p, p, p);
        scroll.addView(box);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        Ui.fitSystemBars(root, top, scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        box.removeAllViews();
        render();
    }

    protected void refresh() { box.removeAllViews(); render(); }

    /** بطاقة بخلفية ذهبية فاتحة للتنبيهات */
    protected LinearLayout noteCard() {
        LinearLayout c = Ui.card(this);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Ui.night ? Color.parseColor("#2A2614") : Color.parseColor("#FBF3DC"));
        g.setCornerRadius(Ui.dp(this, 12));
        g.setStroke(Ui.dp(this, 1), Ui.night ? Color.parseColor("#4A4020") : Color.parseColor("#EBD9A4"));
        c.setBackground(g);
        return c;
    }

    /** زر دائري كبير للعدّ */
    protected TextView bigCounter(String label, View.OnClickListener l) {
        int size = Math.min(getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 64), Ui.dp(this, 280));
        TextView t = new TextView(this);
        t.setText(label);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(Color.WHITE);
        t.setTextSize(20 * Ui.scale);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(Color.parseColor("#0F5132"));
        g.setStroke(Ui.dp(this, 10), Color.parseColor("#E9C46A"));
        t.setBackground(g);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.setMargins(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        t.setLayoutParams(lp);
        return t;
    }

    protected static String ar(int n) { return MosqueTvActivity.ar(String.valueOf(n)); }
}
