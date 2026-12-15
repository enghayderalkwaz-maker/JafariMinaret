package iq.jafari.mathana;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * بوصلة مرسومة: القرص يدور مع اتجاه الهاتف، والسهم الأخضر يشير إلى الهدف (القبلة أو المرقد)،
 * والمثلث الذهبي الثابت أعلى القرص هو اتجاه مقدّمة الهاتف.
 */
final class CompassView extends View {
    private float heading = 0;       // اتجاه الهاتف من الشمال الحقيقي
    private float target = 0;        // اتجاه الهدف من الشمال الحقيقي
    private boolean hasHeading = false;
    private boolean aligned = false;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    private static final int GREEN = Color.parseColor("#0F5132");
    private static final int GOLD = Color.parseColor("#E9C46A");
    private static final int TICK = Color.parseColor("#C9BFA5");
    private static final String[] CARD = {"ش", "شر", "ج", "غ"};

    CompassView(Context c) { super(c); }

    void setTarget(float bearing) { target = bearing; invalidate(); }
    void setHeading(float h, boolean ok) { heading = h; hasHeading = ok; invalidate(); }
    void setAligned(boolean a) { aligned = a; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        float r = Math.min(w, h) / 2f * 0.86f;
        float u = r / 130f; // وحدة رسم نسبية

        // القرص
        p.setStyle(Paint.Style.FILL);
        p.setColor(aligned ? Color.parseColor("#E6F2EA") : Color.WHITE);
        c.drawCircle(cx, cy, r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(6 * u);
        p.setColor(aligned ? Color.parseColor("#1E8E4E") : GREEN);
        c.drawCircle(cx, cy, r, p);

        float rot = hasHeading ? -heading : 0;
        c.save();
        c.rotate(rot, cx, cy);
        for (int d = 0; d < 360; d += 10) {
            c.save();
            c.rotate(d, cx, cy);
            p.setColor(d % 90 == 0 ? GREEN : TICK);
            p.setStrokeWidth((d % 90 == 0 ? 3 : 1.5f) * u);
            float len = d % 30 == 0 ? 14 * u : 8 * u;
            c.drawLine(cx, cy - r + 6 * u, cx, cy - r + 6 * u + len, p);
            c.restore();
        }
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(15 * u);
        p.setFakeBoldText(true);
        for (int i = 0; i < 4; i++) {
            c.save();
            c.rotate(i * 90, cx, cy);
            p.setColor(i == 0 ? Color.parseColor("#B23A2E") : Color.parseColor("#6B7A72"));
            c.drawText(CARD[i], cx, cy - r + 40 * u, p);
            c.restore();
        }
        // علامة الهدف على حافة القرص (مكعب الكعبة)
        c.save();
        c.rotate(target, cx, cy);
        p.setColor(Color.parseColor("#1C1C1C"));
        rect.set(cx - 11 * u, cy - r - 4 * u, cx + 11 * u, cy - r + 16 * u);
        c.drawRoundRect(rect, 3 * u, 3 * u, p);
        p.setColor(GOLD);
        rect.set(cx - 11 * u, cy - r + 1 * u, cx + 11 * u, cy - r + 4 * u);
        c.drawRect(rect, p);
        c.restore();
        c.restore();

        // سهم الهدف
        if (hasHeading) {
            c.save();
            c.rotate(target - heading, cx, cy);
            path.reset();
            path.moveTo(cx, cy - r + 48 * u);
            path.lineTo(cx + 13 * u, cy);
            path.lineTo(cx, cy + 12 * u);
            path.lineTo(cx - 13 * u, cy);
            path.close();
            p.setColor(aligned ? Color.parseColor("#1E8E4E") : GREEN);
            c.drawPath(path, p);
            path.reset();
            path.moveTo(cx, cy + r - 48 * u);
            path.lineTo(cx + 9 * u, cy);
            path.lineTo(cx - 9 * u, cy);
            path.close();
            p.setColor(Color.parseColor("#D8D1BF"));
            c.drawPath(path, p);
            c.restore();
        }
        // اتجاه الهاتف (ثابت)
        path.reset();
        path.moveTo(cx, cy - r - 2 * u);
        path.lineTo(cx - 10 * u, cy - r - 18 * u);
        path.lineTo(cx + 10 * u, cy - r - 18 * u);
        path.close();
        p.setColor(GOLD);
        c.drawPath(path, p);
        p.setColor(GOLD);
        c.drawCircle(cx, cy, 9 * u, p);
        p.setColor(Color.WHITE);
        c.drawCircle(cx, cy, 4 * u, p);
    }
}
