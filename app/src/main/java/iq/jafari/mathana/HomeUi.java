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

    /** مربع باب: أيقونة داخل مربع وتحته اسم بحجم ثابت موحّد (سطران دائماً) */
    static LinearLayout tile(Context c, String iconName, String label, View.OnClickListener l, boolean onCard) {
        LinearLayout t = Ui.vbox(c);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout box = new FrameLayout(c);
        box.setBackground(rounded(c, onCard ? (Ui.night ? Color.parseColor("#22302A") : Color.parseColor("#F1EEE6")) : Ui.CARD, 18));
        if (!onCard) box.setElevation(Ui.dp(c, 1.5f));
        box.addView(icon(c, iconName, Ui.GREEN, 26), new FrameLayout.LayoutParams(Ui.dp(c, 26), Ui.dp(c, 26), Gravity.CENTER));
        int sz = Ui.dp(c, 58);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(sz, sz);
        blp.setMargins(0, Ui.dp(c, 2), 0, Ui.dp(c, 6));
        t.addView(box, blp);
        TextView lb = Ui.text(c, label, 14, false, Ui.INK);
        lb.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        lb.setLines(2);
        lb.setEllipsize(android.text.TextUtils.TruncateAt.END);
        lb.setLineSpacing(0, 1.0f);
        t.addView(lb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        t.setPadding(Ui.dp(c, 2), Ui.dp(c, 4), Ui.dp(c, 2), Ui.dp(c, 6));
        t.setClickable(true);
        t.setFocusable(true);
        t.setOnClickListener(l);
        return t;
    }

    /** عدد المربعات في الصف: ٤، أو ٣ مع الخط الكبير */
    static int perRow() { return Ui.scale >= 1.15f ? 3 : 4; }

    /** شبكة مربعات متساوية */
    static void grid(Context c, LinearLayout parent, Object[][] items, boolean onCard) {
        int perRow = perRow();
        LinearLayout row = null;
        for (int i = 0; i < items.length; i++) {
            if (i % perRow == 0) {
                row = Ui.hbox(c);
                row.setGravity(Gravity.TOP);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rl.setMargins(0, i == 0 ? 0 : Ui.dp(c, 6), 0, 0);
                parent.addView(row, rl);
            }
            row.addView(tile(c, (String) items[i][0], (String) items[i][1], (View.OnClickListener) items[i][2], onCard), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        int rest = items.length % perRow;
        if (row != null && rest != 0) for (int k = rest; k < perRow; k++) row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1));
    }

    /**
     * أزرار الرئيسية الكبيرة: زرّان في كل صف، أيقونة واسم وسطر صغير تحته (اختياري).
     * العناصر: {أيقونة، اسم، سطر صغير أو null، OnClickListener، Boolean مميّز}
     */
    static void bigGrid(Context c, LinearLayout parent, Object[][] items) {
        LinearLayout row = null;
        for (int i = 0; i < items.length; i++) {
            if (i % 2 == 0) {
                row = Ui.hbox(c);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rl.setMargins(0, i == 0 ? 0 : Ui.dp(c, 10), 0, 0);
                parent.addView(row, rl);
            }
            boolean hl = items[i].length > 4 && Boolean.TRUE.equals(items[i][4]);
            LinearLayout t = Ui.vbox(c);
            t.setGravity(Gravity.CENTER);
            t.setBackground(rounded(c, hl ? Ui.GREEN : Ui.CARD, 20));
            t.setElevation(Ui.dp(c, 2));
            int p = Ui.dp(c, 12);
            t.setPadding(p, Ui.dp(c, 16), p, Ui.dp(c, 14));
            t.addView(icon(c, (String) items[i][0], hl ? Color.WHITE : Ui.GREEN, 34), new LinearLayout.LayoutParams(Ui.dp(c, 34), Ui.dp(c, 34)));
            TextView lb = Ui.text(c, (String) items[i][1], 18, true, hl ? Color.WHITE : Ui.INK);
            lb.setGravity(Gravity.CENTER);
            lb.setMaxLines(2);
            lb.setPadding(0, Ui.dp(c, 8), 0, 0);
            t.addView(lb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            String sub = (String) items[i][2];
            if (sub != null && !sub.isEmpty()) {
                TextView sb = Ui.text(c, sub, 13, false, hl ? Color.argb(220, 255, 255, 255) : Ui.MUTED);
                sb.setGravity(Gravity.CENTER);
                sb.setMaxLines(1);
                sb.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.addView(sb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            t.setClickable(true);
            t.setFocusable(true);
            t.setOnClickListener((View.OnClickListener) items[i][3]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            lp.setMargins(Ui.dp(c, 5), 0, Ui.dp(c, 5), 0);
            row.addView(t, lp);
        }
        if (row != null && items.length % 2 == 1) row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1));
    }

    /** مجموعة أبواب: بطاقة مستقلة فيها عنوان المجموعة ثم المربعات، مع مسافة واضحة بين المجاميع */
    static void group(Context c, LinearLayout parent, String title, Object[][] items) {
        LinearLayout g = card(c);
        g.setPadding(Ui.dp(c, 10), Ui.dp(c, 14), Ui.dp(c, 10), Ui.dp(c, 10));
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) g.getLayoutParams();
        lp.setMargins(Ui.dp(c, 2), 0, Ui.dp(c, 2), Ui.dp(c, 18));
        TextView t = Ui.text(c, title, 18, true, Ui.GREEN);
        t.setPadding(Ui.dp(c, 8), 0, Ui.dp(c, 8), Ui.dp(c, 6));
        g.addView(t);
        View ln = line(c);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(c, 1)));
        ll.setMargins(Ui.dp(c, 8), 0, Ui.dp(c, 8), Ui.dp(c, 12));
        g.addView(ln, ll);
        grid(c, g, items, true);
        parent.addView(g);
    }

    /** زر إجراء موحّد: أيقونة ونص في سطر واحد، بارتفاع ثابت، ليتساوى الزران المتجاوران */
    static LinearLayout action(Context c, String iconName, String label, int color, View.OnClickListener l) {
        LinearLayout b = Ui.hbox(c);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rounded(c, Ui.CARD, 16));
        b.setElevation(Ui.dp(c, 1.5f));
        b.setPadding(Ui.dp(c, 8), 0, Ui.dp(c, 8), 0);
        b.addView(icon(c, iconName, color, 22));
        TextView t = Ui.text(c, label, 15, true, color);
        t.setMaxLines(1);
        t.setPadding(Ui.dp(c, 8), 0, 0, 0);
        t.setAutoSizeTextTypeUniformWithConfiguration(10, Math.round(15 * Ui.scale), 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        b.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(c, 26 * Math.max(1f, Ui.scale))));
        b.setClickable(true);
        b.setOnClickListener(l);
        return b;
    }

    static void actionRow(Context c, LinearLayout parent, View a, View b) {
        LinearLayout r = Ui.hbox(c);
        int h = Ui.dp(c, 54 * Math.max(1f, Ui.scale * 0.95f));
        LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(0, h, 1);
        la.setMargins(Ui.dp(c, 3), 0, Ui.dp(c, 5), 0);
        LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(0, h, 1);
        lb.setMargins(Ui.dp(c, 5), 0, Ui.dp(c, 3), 0);
        r.addView(a, la);
        r.addView(b, lb);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rl.setMargins(0, Ui.dp(c, 4), 0, Ui.dp(c, 16));
        parent.addView(r, rl);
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
    static final String[][] NAV = {{"home", "يومي"}, {"dome", "جامعي"}, {"grid", "المزيد"}, {"sliders", "الضبط"}};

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
    /**
     * يرسم مسار الشمس من الشروق (يمين) إلى المغرب (يسار) مع نقاط الظهر والعصر وموضع الشمس الآن،
     * ويرسم العدّ التنازلي داخل القوس بأحجام نسبية لنصف القطر فلا يتداخل شيء مهما كان حجم الشاشة أو الخط.
     */
    static final class SunArc extends View {
        int sunrise, dhuhr, asr, maghrib, now;
        String lSunrise = "", lDhuhr = "", lAsr = "", lMaghrib = "";
        String cdLabel = "", cdNum = "", cdAt = "";
        Typeface numFace = Typeface.DEFAULT_BOLD;
        private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG),
                txt = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG),
                lit = new Paint(Paint.ANTI_ALIAS_FLAG), litHalo = new Paint(Paint.ANTI_ALIAS_FLAG);

        SunArc(Context c) {
            super(c);
            arc.setStyle(Paint.Style.STROKE);
            arc.setStrokeWidth(Ui.dp(c, 2));
            arc.setColor(Color.argb(220, 255, 255, 255));
            arc.setStrokeCap(Paint.Cap.ROUND);
            arc.setShadowLayer(Ui.dp(c, 3), 0, 0, Color.argb(90, 0, 0, 0));
            // الجزء الذي مرّت عليه الشمس: خط ذهبي مضيء مع هالة
            lit.setStyle(Paint.Style.STROKE);
            lit.setStrokeWidth(Ui.dp(c, 3.5f));
            lit.setStrokeCap(Paint.Cap.ROUND);
            lit.setColor(Color.parseColor("#FFD879"));
            lit.setShadowLayer(Ui.dp(c, 6), 0, 0, Color.argb(230, 255, 200, 90));
            litHalo.setStyle(Paint.Style.STROKE);
            litHalo.setStrokeWidth(Ui.dp(c, 11));
            litHalo.setStrokeCap(Paint.Cap.ROUND);
            litHalo.setColor(Color.argb(60, 255, 214, 120));
            dot.setColor(Color.WHITE);
            txt.setColor(Color.WHITE);
            txt.setShadowLayer(Ui.dp(c, 4), 0, 0, Color.argb(170, 0, 0, 0));
        }

        void setCountdown(String label, String num, String at) { cdLabel = label; cdNum = num; cdAt = at; invalidate(); }

        private float frac(int minute) {
            float t = (minute - sunrise) / (float) Math.max(1, maghrib - sunrise);
            return Math.max(0f, Math.min(1f, t));
        }

        /** يصغّر الخط حتى يتسع النص للعرض المتاح */
        private void fit(String s, float size, float maxW) {
            txt.setTextSize(size);
            float w = txt.measureText(s);
            if (w > maxW && w > 0) txt.setTextSize(size * maxW / w);
        }

        @Override protected void onDraw(Canvas cv) {
            Context c = getContext();
            float w = getWidth(), h = getHeight();
            float small = Ui.dp(c, 13);
            float r = Math.min(w / 2f - Ui.dp(c, 34), h - Ui.dp(c, 30) - small * 3.2f);
            float cx = w / 2f, base = h - small * 2.6f;
            RectF ov = new RectF(cx - r, base - r, cx + r, base + r);
            boolean day = now >= sunrise && now <= maghrib;
            arc.setPathEffect(day ? null : new DashPathEffect(new float[]{Ui.dp(c, 4), Ui.dp(c, 6)}, 0));
            cv.drawArc(ov, 180, 180, false, arc);
            if (day) {
                // من الشروق (يمين القوس) حتى موضع الشمس الآن
                float deg = 180f * frac(now);
                if (deg > 0.5f) {
                    cv.drawArc(ov, -deg, deg, false, litHalo);
                    cv.drawArc(ov, -deg, deg, false, lit);
                }
            }
            float d = Ui.dp(c, 4.5f);
            float[] fr = {frac(sunrise), frac(dhuhr), frac(asr), frac(maghrib)};
            float[][] p = new float[4][];
            for (int i = 0; i < 4; i++) {
                double th = Math.PI * fr[i];
                p[i] = new float[]{(float) (cx + r * Math.cos(th)), (float) (base - r * Math.sin(th)), (float) th};
                cv.drawCircle(p[i][0], p[i][1], d, dot);
            }
            // تسميات النقاط: الشروق والمغرب تحت طرفي القوس، الظهر فوقه، والعصر خارج القوس
            txt.setTypeface(Typeface.DEFAULT_BOLD);
            txt.setTextAlign(Paint.Align.CENTER);
            fit(lSunrise, small, r * 0.9f);
            cv.drawText(lSunrise, Math.min(p[0][0], w - txt.measureText(lSunrise) / 2f - 4), p[0][1] + small * 1.9f, txt);
            fit(lMaghrib, small, r * 0.9f);
            cv.drawText(lMaghrib, Math.max(p[3][0], txt.measureText(lMaghrib) / 2f + 4), p[3][1] + small * 1.9f, txt);
            fit(lDhuhr, small, r);
            cv.drawText(lDhuhr, p[1][0], p[1][1] - small * 0.9f, txt);
            fit(lAsr, small, r * 0.9f);
            float aw = txt.measureText(lAsr);
            float ox = (float) Math.cos(p[2][2]), oy = (float) -Math.sin(p[2][2]);
            float ax = p[2][0] + ox * (d * 3f), ay = p[2][1] + oy * (d * 3f);
            txt.setTextAlign(ox < 0 ? Paint.Align.RIGHT : Paint.Align.LEFT);
            if (ox < 0 && ax - aw < 4) { txt.setTextAlign(Paint.Align.CENTER); ax = Math.max(aw / 2f + 4, p[2][0]); ay = p[2][1] - small * 0.9f; }
            cv.drawText(lAsr, ax, ay + small * 0.35f, txt);
            if (day) {
                double th = Math.PI * frac(now);
                float sx = (float) (cx + r * Math.cos(th)), sy = (float) (base - r * Math.sin(th));
                glow.setColor(Color.argb(70, 255, 214, 120));
                cv.drawCircle(sx, sy, Ui.dp(c, 20), glow);
                glow.setColor(Color.parseColor("#FFD879"));
                cv.drawCircle(sx, sy, Ui.dp(c, 11), glow);
            }
            // العدّ التنازلي داخل القوس
            txt.setTextAlign(Paint.Align.CENTER);
            float inner = r * 1.45f;
            txt.setTypeface(Typeface.DEFAULT);
            fit(cdAt, r * 0.15f, inner);
            cv.drawText(cdAt, cx, base - r * 0.10f, txt);
            txt.setTypeface(numFace);
            fit(cdNum, r * 0.46f, inner);
            cv.drawText(cdNum, cx, base - r * 0.32f, txt);
            txt.setTypeface(Typeface.DEFAULT);
            fit(cdLabel, r * 0.14f, r * 1.2f);
            cv.drawText(cdLabel, cx, base - r * 0.74f, txt);
        }
    }

    /** أرقام عربية مشرقية */
    static String ar(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) b.append(ch >= '0' && ch <= '9' ? (char) ('٠' + (ch - '0')) : ch);
        return b.toString();
    }
}
