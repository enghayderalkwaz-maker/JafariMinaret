package iq.jafari.mathana;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** عناصر الواجهة الجديدة (الإصدار 2.6): أيقونات خطية، مربعات الأبواب، شريط التنقل السفلي، قوس الشمس */
final class HomeUi {
    private HomeUi() {}

    static final int ACCENT = Color.parseColor("#A04E1F");

    /** أيقونة خطية من res/drawable/ic_<name>.xml بلون محدد */
    static ImageView icon(Context c, String name, int color, int sizeDp) {
        ImageView iv = new ImageView(c);
        int id = c.getResources().getIdentifier("ic_" + name, "drawable", c.getPackageName());
        if (id != 0) iv.setImageResource(id);
        iv.setColorFilter(color);
        iv.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, sizeDp), Ui.dp(c, sizeDp)));
        return iv;
    }

    static GradientDrawable rounded(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(Ui.dp(c, radiusDp));
        return g;
    }

    /** بطاقة بيضاء بحواف منحنية وظل خفيف */
    static LinearLayout card(Context c) {
        LinearLayout l = Ui.vbox(c);
        l.setBackground(rounded(c, Ui.CARD, 20));
        l.setElevation(Ui.dp(c, 2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Ui.dp(c, 2), 0, Ui.dp(c, 2), Ui.dp(c, 14));
        l.setLayoutParams(lp);
        return l;
    }

    /** عنوان قسم صغير رمادي */
    static TextView sectionTitle(Context c, String s) {
        TextView t = Ui.text(c, s, 15, true, Ui.MUTED);
        t.setPadding(Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 8));
        return t;
    }

    /** مربع باب: أيقونة داخل مربع أبيض واسم تحته */
    static LinearLayout tile(Context c, String iconName, String label, View.OnClickListener l) {
        LinearLayout t = Ui.vbox(c);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout box = new FrameLayout(c);
        box.setBackground(rounded(c, Ui.CARD, 20));
        box.setElevation(Ui.dp(c, 1.5f));
        ImageView ic = icon(c, iconName, Ui.GREEN, 28);
        box.addView(ic, new FrameLayout.LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28), Gravity.CENTER));
        int sz = Ui.dp(c, 60 * Math.max(1f, Ui.scale * 0.95f));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(sz, sz);
        blp.setMargins(0, Ui.dp(c, 2), 0, Ui.dp(c, 6));
        t.addView(box, blp);
        TextView lb = Ui.text(c, label, 15, false, Ui.INK);
        lb.setGravity(Gravity.CENTER);
        lb.setMaxLines(2);
        lb.setIncludeFontPadding(false);
        lb.setAutoSizeTextTypeUniformWithConfiguration(9, Math.max(11, Math.round(15 * Ui.scale)), 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        t.addView(lb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 40 * Math.max(1f, Ui.scale))));
        t.setClickable(true);
        t.setFocusable(true);
        t.setOnClickListener(l);
        return t;
    }

    /** شبكة مربعات: 4 في الصف */
    static void grid(Context c, LinearLayout parent, Object[][] items, int perRow) {
        LinearLayout row = null;
        for (int i = 0; i < items.length; i++) {
            if (i % perRow == 0) { row = Ui.hbox(c); row.setGravity(Gravity.TOP); parent.addView(row); }
            row.addView(tile(c, (String) items[i][0], (String) items[i][1], (View.OnClickListener) items[i][2]), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        if (row != null) for (int k = items.length % perRow; k > 0 && k < perRow; k++)
            row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1));
    }

    /** سطر في بطاقة: أيقونة ملوّنة، عنوان وتحته وصف، وعنصر اختياري في الطرف */
    static LinearLayout listRow(Context c, String iconName, int tint, String title, String sub, View trailing, View.OnClickListener l) {
        LinearLayout r = Ui.hbox(c);
        int p = Ui.dp(c, 14);
        r.setPadding(p, p, p, p);
        FrameLayout ib = new FrameLayout(c);
        ib.setBackground(rounded(c, Color.argb(30, Color.red(tint), Color.green(tint), Color.blue(tint)), 12));
        ib.addView(icon(c, iconName, tint, 22), new FrameLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22), Gravity.CENTER));
        r.addView(ib, new LinearLayout.LayoutParams(Ui.dp(c, 42), Ui.dp(c, 42)));
        LinearLayout tx = Ui.vbox(c);
        tx.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 8), 0);
        tx.addView(Ui.text(c, title, 17, true, Ui.INK));
        if (sub != null && !sub.isEmpty()) tx.addView(Ui.text(c, sub, 14, false, Ui.MUTED));
        r.addView(tx, Ui.weight(1));
        if (trailing != null) r.addView(trailing);
        if (l != null) { r.setClickable(true); r.setOnClickListener(l); }
        return r;
    }

    static View line(Context c) {
        View v = new View(c);
        v.setBackgroundColor(Ui.LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(c, 1))));
        return v;
    }

    /** زر دائري أخضر للتشغيل */
    static FrameLayout playButton(Context c, View.OnClickListener l) {
        FrameLayout f = new FrameLayout(c);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(Ui.GREEN);
        f.setBackground(g);
        f.addView(icon(c, "play", Color.WHITE, 18), new FrameLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18), Gravity.CENTER));
        f.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 38), Ui.dp(c, 38)));
        f.setClickable(true);
        f.setOnClickListener(l);
        return f;
    }

    // ---------------------------------------------------------------- شريط التنقل السفلي
    static final String[][] NAV = {{"home", "يومي"}, {"dome", "الجامع"}, {"grid", "الأبواب"}, {"sliders", "الضبط"}};

    static void nav(Context c, LinearLayout bar, int active, java.util.function.IntConsumer onTab) {
        bar.removeAllViews();
        int p = Ui.dp(c, 8);
        bar.setPadding(p, Ui.dp(c, 6), p, Ui.dp(c, 6));
        for (int i = 0; i < NAV.length; i++) {
            final int k = i;
            boolean on = i == active;
            LinearLayout t = Ui.vbox(c);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(c, 7), 0, Ui.dp(c, 6));
            if (on) t.setBackground(rounded(c, Ui.night ? Color.parseColor("#1F3A2C") : Color.parseColor("#E6F0EA"), 16));
            int col = on ? Ui.GREEN : Ui.MUTED;
            ImageView ic = icon(c, NAV[i][0], col, 24);
            t.addView(ic);
            TextView lb = Ui.text(c, NAV[i][1], 13, on, col);
            lb.setGravity(Gravity.CENTER);
            lb.setPadding(0, Ui.dp(c, 3), 0, 0);
            t.addView(lb);
            t.setClickable(true);
            t.setOnClickListener(v -> onTab.accept(k));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            lp.setMargins(Ui.dp(c, 4), 0, Ui.dp(c, 4), 0);
            bar.addView(t, lp);
        }
    }

    // ---------------------------------------------------------------- قوس الشمس
    /** يرسم مسار الشمس من الشروق (يمين) إلى المغرب (يسار) مع نقاط الظهر والعصر وموضع الشمس الآن */
    static final class SunArc extends View {
        int sunrise, dhuhr, asr, maghrib, now;
        String lSunrise = "", lDhuhr = "", lAsr = "", lMaghrib = "";
        private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG),
                txt = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG);

        SunArc(Context c) {
            super(c);
            arc.setStyle(Paint.Style.STROKE);
            arc.setStrokeWidth(Ui.dp(c, 2));
            arc.setColor(Color.argb(220, 255, 255, 255));
            arc.setStrokeCap(Paint.Cap.ROUND);
            dot.setColor(Color.WHITE);
            txt.setColor(Color.WHITE);
            txt.setTextSize(Ui.dp(c, 13 * Math.max(1f, Ui.scale * 0.95f)));
            txt.setTypeface(Typeface.DEFAULT_BOLD);
            txt.setShadowLayer(Ui.dp(c, 3), 0, 0, Color.argb(160, 0, 0, 0));
            arc.setShadowLayer(Ui.dp(c, 3), 0, 0, Color.argb(90, 0, 0, 0));
        }

        private float[] pt(float cx, float base, float r, int minute) {
            float t = (minute - sunrise) / (float) Math.max(1, maghrib - sunrise);
            t = Math.max(0f, Math.min(1f, t));
            double th = Math.PI * t;
            return new float[]{(float) (cx + r * Math.cos(th)), (float) (base - r * Math.sin(th))};
        }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            float pad = Ui.dp(getContext(), 36);
            float r = Math.min(w / 2f - pad, h - Ui.dp(getContext(), 46));
            float cx = w / 2f, base = h - Ui.dp(getContext(), 40);
            RectF ov = new RectF(cx - r, base - r, cx + r, base + r);
            boolean day = now >= sunrise && now <= maghrib;
            if (!day) arc.setPathEffect(new DashPathEffect(new float[]{Ui.dp(getContext(), 4), Ui.dp(getContext(), 6)}, 0));
            else arc.setPathEffect(null);
            cv.drawArc(ov, 180, 180, false, arc);
            float d = Ui.dp(getContext(), 4.5f);
            float[] a = pt(cx, base, r, sunrise), b = pt(cx, base, r, dhuhr), c2 = pt(cx, base, r, asr), m = pt(cx, base, r, maghrib);
            for (float[] p : new float[][]{a, b, c2, m}) cv.drawCircle(p[0], p[1], d, dot);
            txt.setTextAlign(Paint.Align.CENTER);
            float lh = txt.getTextSize() * 1.25f;
            cv.drawText(lSunrise, a[0], a[1] + lh * 1.3f, txt);
            cv.drawText(lMaghrib, m[0], m[1] + lh * 1.3f, txt);
            cv.drawText(lDhuhr, b[0], b[1] - lh * 0.7f, txt);
            txt.setTextAlign(Paint.Align.RIGHT);
            cv.drawText(lAsr, c2[0] - d * 2.2f, c2[1] - d, txt);
            txt.setTextAlign(Paint.Align.CENTER);
            if (day) {
                float[] s = pt(cx, base, r, now);
                glow.setColor(Color.argb(70, 255, 214, 120));
                cv.drawCircle(s[0], s[1], Ui.dp(getContext(), 20), glow);
                glow.setColor(Color.parseColor("#FFD879"));
                cv.drawCircle(s[0], s[1], Ui.dp(getContext(), 11), glow);
            }
        }
    }

    /** أرقام عربية مشرقية */
    static String ar(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) b.append(ch >= '0' && ch <= '9' ? (char) ('٠' + (ch - '0')) : ch);
        return b.toString();
    }
}
