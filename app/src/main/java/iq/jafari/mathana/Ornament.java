package iq.jafari.mathana;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/**
 * زخارف القوالب الإسلامية لبطاقات النعي والدعوات: نجوم ثمانية، وورود، وشمسة، ومحراب، وأغصان أرابيسك.
 * كل الرسم بالمتجهات فيبقى واضحاً بأي مقاس.
 */
final class Ornament {
    private Ornament() { }

    /** أول رقم قالب مزخرف في Poster.TEMPLATES */
    static final int FIRST = 6;

    static int alpha(int c, int a) { return (c & 0x00FFFFFF) | (a << 24); }

    private static void stroke(Paint p, float w) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); }
    private static void fill(Paint p) { p.setStyle(Paint.Style.FILL); }

    // ================================================================ العناصر
    /** نجمة ثمانية (خاتم سليمان) كمضلّع واحد */
    static void star8(Canvas cv, Paint p, float x, float y, float r) {
        Path pa = new Path();
        float ri = r * 0.7654f;
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * i / 8 - Math.PI / 2;
            float rr = i % 2 == 0 ? r : ri;
            float px = x + rr * (float) Math.cos(a), py = y + rr * (float) Math.sin(a);
            if (i == 0) pa.moveTo(px, py); else pa.lineTo(px, py);
        }
        pa.close();
        cv.drawPath(pa, p);
    }

    /** وردة من n بتلة مستديرة الأطراف */
    static void rosette(Canvas cv, Paint p, float x, float y, float r, int n) {
        Path pa = new Path();
        double k = 6.0 / n;
        for (int i = 0; i < n; i++) {
            double a0 = 2 * Math.PI * i / n, a1 = 2 * Math.PI * (i + 1) / n, am = (a0 + a1) / 2;
            if (i == 0) pa.moveTo(x + r * 0.5f * cos(a0), y + r * 0.5f * sin(a0));
            pa.cubicTo(x + r * 0.95f * cos(a0 + 0.1 * k), y + r * 0.95f * sin(a0 + 0.1 * k),
                    x + r * 1.05f * cos(am - 0.25 * k), y + r * 1.05f * sin(am - 0.25 * k),
                    x + r * cos(am), y + r * sin(am));
            pa.cubicTo(x + r * 1.05f * cos(am + 0.25 * k), y + r * 1.05f * sin(am + 0.25 * k),
                    x + r * 0.95f * cos(a1 - 0.1 * k), y + r * 0.95f * sin(a1 - 0.1 * k),
                    x + r * 0.5f * cos(a1), y + r * 0.5f * sin(a1));
        }
        pa.close();
        cv.drawPath(pa, p);
    }

    static void diamond(Canvas cv, Paint p, float x, float y, float r) {
        Path d = new Path();
        d.moveTo(x, y - r); d.lineTo(x + r, y); d.lineTo(x, y + r); d.lineTo(x - r, y); d.close();
        cv.drawPath(d, p);
    }

    private static float cos(double a) { return (float) Math.cos(a); }
    private static float sin(double a) { return (float) Math.sin(a); }

    /** شمسة: دائرة مسنّنة، وحلقات بتلات، ونجمة في القلب */
    static void shamsa(Canvas cv, Paint p, float x, float y, float r, int col, int rings) {
        p.setColor(col);
        stroke(p, 3);
        cv.drawCircle(x, y, r, p);
        cv.drawCircle(x, y, r * 0.94f, p);
        int n = 32;
        Path pa = new Path();
        for (int i = 0; i < n; i++) {
            double a0 = 2 * Math.PI * i / n, am = a0 + Math.PI / n, a1 = a0 + 2 * Math.PI / n;
            if (i == 0) pa.moveTo(x + r * 0.94f * cos(a0), y + r * 0.94f * sin(a0));
            pa.lineTo(x + r * 0.84f * cos(am), y + r * 0.84f * sin(am));
            pa.lineTo(x + r * 0.94f * cos(a1), y + r * 0.94f * sin(a1));
        }
        pa.close();
        cv.drawPath(pa, p);
        p.setStrokeWidth(2);
        for (int k = 0; k < rings; k++) {
            float rr = r * (0.78f - k * 0.22f);
            rosette(cv, p, x, y, rr, k == 0 ? 16 : k == 1 ? 12 : 8);
            cv.drawCircle(x, y, rr * 0.5f, p);
        }
        star8(cv, p, x, y, r * 0.16f);
    }

    /** إطار عريض من نجوم ثمانية متتابعة بين خطين، وورود في الزوايا */
    static void starBand(Canvas cv, Paint p, int W, int H, float m, float bw, int gold, int bg) {
        p.setColor(gold);
        stroke(p, 4);
        cv.drawRect(m, m, W - m, H - m, p);
        p.setStrokeWidth(2);
        cv.drawRect(m + bw, m + bw, W - m - bw, H - m - bw, p);
        float c = m + bw / 2f, r = bw * 0.36f;
        float[][] sides = {{c, c, W - c, c}, {c, H - c, W - c, H - c}, {c, c, c, H - c}, {W - c, c, W - c, H - c}};
        for (float[] sd : sides) {
            float L = (float) Math.hypot(sd[2] - sd[0], sd[3] - sd[1]);
            int n = Math.max(2, Math.round(L / (bw * 1.05f)));
            for (int i = 0; i <= n; i++) {
                float x = sd[0] + (sd[2] - sd[0]) * i / n, y = sd[1] + (sd[3] - sd[1]) * i / n;
                stroke(p, 2); p.setColor(gold); star8(cv, p, x, y, r);
                fill(p); p.setColor(alpha(gold, 0x55)); star8(cv, p, x, y, r * 0.45f);
                if (i < n) {
                    float xm = sd[0] + (sd[2] - sd[0]) * (i + .5f) / n, ym = sd[1] + (sd[3] - sd[1]) * (i + .5f) / n;
                    p.setColor(gold); diamond(cv, p, xm, ym, r * 0.22f);
                }
            }
        }
        float[][] cs = {{c, c}, {W - c, c}, {c, H - c}, {W - c, H - c}};
        for (float[] q : cs) {
            fill(p); p.setColor(bg); cv.drawCircle(q[0], q[1], bw * 0.55f, p);
            p.setColor(gold); rosette(cv, p, q[0], q[1], bw * 0.5f, 12);
            p.setColor(bg); cv.drawCircle(q[0], q[1], bw * 0.16f, p);
            stroke(p, 2); p.setColor(gold); cv.drawCircle(q[0], q[1], bw * 0.55f, p);
        }
        fill(p);
    }

    /** محراب: قوس مدبّب مزدوج بحافة مفصّصة، وعمودان، وقنديل معلّق */
    static void mihrab(Canvas cv, Paint p, int W, int H, int gold) {
        float m = 70, top = H * 0.06f, spring = H * 0.26f;
        p.setColor(gold);
        stroke(p, 5);
        cv.drawPath(arch(W, H, m, top, spring, 0), p);
        p.setStrokeWidth(2);
        cv.drawPath(arch(W, H, m, top, spring, 22), p);
        for (float side : new float[]{m + 22, W - m - 22}) {
            int s = side < W / 2f ? 1 : -1;
            for (float y = spring + 30; y < H - m - 60; y += 40) {
                Path pa = new Path();
                pa.moveTo(side, y);
                pa.quadTo(side + s * 26, y + 20, side, y + 40);
                cv.drawPath(pa, p);
            }
        }
        fill(p);
        for (float x : new float[]{m, W - m}) {
            cv.drawRect(x - 16, spring - 6, x + 16, spring + 6, p);
            cv.drawRect(x - 18, H - m - 10, x + 18, H - m + 2, p);
        }
        float cx = W / 2f, y0 = top + 24, ly = y0 + 40;
        stroke(p, 2);
        cv.drawLine(cx, y0, cx, ly, p);
        fill(p);
        Path lamp = new Path();
        lamp.moveTo(cx - 14, ly); lamp.lineTo(cx + 14, ly); lamp.lineTo(cx + 30, ly + 34);
        lamp.quadTo(cx, ly + 64, cx - 30, ly + 34); lamp.close();
        cv.drawPath(lamp, p);
        p.setColor(alpha(0xFFFFF3C4, 0x66));
        cv.drawCircle(cx, ly + 34, 46, p);
    }

    private static Path arch(int W, int H, float m, float top, float spring, float off) {
        Path a = new Path();
        float l = m + off, r = W - m - off, t = top + off * 1.4f, mid = W / 2f;
        a.moveTo(l, H - m - off);
        a.lineTo(l, spring);
        a.cubicTo(l, spring - (spring - t) * 0.55f, mid - (mid - l) * 0.35f, t + (spring - t) * 0.12f, mid, t);
        a.cubicTo(mid + (r - mid) * 0.35f, t + (spring - t) * 0.12f, r, spring - (spring - t) * 0.55f, r, spring);
        a.lineTo(r, H - m - off);
        a.close();
        return a;
    }

    /** غصن أرابيسك على خط: موجة مع لفائف وأوراق متناوبة */
    static void vine(Canvas cv, Paint p, float x0, float y0, float x1, float y1, float amp, float step) {
        float L = (float) Math.hypot(x1 - x0, y1 - y0);
        float ux = (x1 - x0) / L, uy = (y1 - y0) / L, nx = -uy, ny = ux;
        int n = Math.max(2, (int) (L / step));
        float st = L / n;
        Path pa = new Path();
        pa.moveTo(x0, y0);
        for (int i = 0; i < n; i++) {
            int s = i % 2 == 0 ? 1 : -1;
            pa.quadTo(x0 + ux * st * (i + .5f) + nx * amp * s, y0 + uy * st * (i + .5f) + ny * amp * s,
                    x0 + ux * st * (i + 1), y0 + uy * st * (i + 1));
        }
        p.setStyle(Paint.Style.STROKE);
        cv.drawPath(pa, p);
        for (int i = 0; i < n; i++) {
            int s = i % 2 == 0 ? 1 : -1;
            float px = x0 + ux * st * (i + .5f) + nx * amp * s * 0.5f, py = y0 + uy * st * (i + .5f) + ny * amp * s * 0.5f;
            Path cu = new Path();
            cu.moveTo(px, py);
            cu.cubicTo(px + nx * s * amp * 1.3f, py + ny * s * amp * 1.3f,
                    px + ux * amp * 1.2f + nx * s * amp * 0.9f, py + uy * amp * 1.2f + ny * s * amp * 0.9f,
                    px + ux * amp * 0.7f + nx * s * amp * 0.35f, py + uy * amp * 0.7f + ny * s * amp * 0.35f);
            cv.drawPath(cu, p);
            float lx = x0 + ux * st * i + nx * amp * 0.2f * s, ly = y0 + uy * st * i + ny * amp * 0.2f * s;
            float tx = lx - ux * amp * 0.2f - nx * s * amp * 0.95f, ty = ly - uy * amp * 0.2f - ny * s * amp * 0.95f;
            Path lf = new Path();
            lf.moveTo(lx, ly);
            lf.quadTo(lx + ux * amp * 0.5f - nx * s * amp * 0.4f, ly + uy * amp * 0.5f - ny * s * amp * 0.4f, tx, ty);
            lf.quadTo(lx - ux * amp * 0.6f - nx * s * amp * 0.3f, ly - uy * amp * 0.6f - ny * s * amp * 0.3f, lx, ly);
            p.setStyle(Paint.Style.FILL);
            cv.drawPath(lf, p);
            p.setStyle(Paint.Style.STROKE);
        }
    }

    /** ورقة مدبّبة باتجاه الزاوية ang */
    static void leaf(Canvas cv, Paint p, float x, float y, double ang, float L) {
        float ux = cos(ang), uy = sin(ang), nx = -uy, ny = ux;
        Path lf = new Path();
        lf.moveTo(x, y);
        lf.quadTo(x + ux * L * 0.5f + nx * L * 0.32f, y + uy * L * 0.5f + ny * L * 0.32f, x + ux * L, y + uy * L);
        lf.quadTo(x + ux * L * 0.5f - nx * L * 0.32f, y + uy * L * 0.5f - ny * L * 0.32f, x, y);
        Paint.Style st = p.getStyle();
        p.setStyle(Paint.Style.FILL);
        cv.drawPath(lf, p);
        p.setStyle(st);
    }

    /** زاوية أرابيسك: لفيفتان متناظرتان على كل ضلع مع أوراق، ووردة في الرأس */
    static void corner(Canvas cv, Paint p, float x, float y, int sx, int sy, float r, int col) {
        p.setColor(col);
        for (int mirror = 0; mirror < 2; mirror++) {
            for (int k = 0; k < 2; k++) {
                float sc = k == 0 ? 1f : 0.62f, a0 = r * (0.35f + k * 0.9f);
                float[] q = pt(x, y, sx, sy, mirror, a0, 0);
                float[] c1 = pt(x, y, sx, sy, mirror, a0 + r * 0.9f * sc, r * 0.05f);
                float[] c2 = pt(x, y, sx, sy, mirror, a0 + r * 1.05f * sc, r * 0.75f * sc);
                float[] e = pt(x, y, sx, sy, mirror, a0 + r * 0.55f * sc, r * 0.62f * sc);
                float[] c3 = pt(x, y, sx, sy, mirror, a0 + r * 0.25f * sc, r * 0.55f * sc);
                float[] c4 = pt(x, y, sx, sy, mirror, a0 + r * 0.3f * sc, r * 0.3f * sc);
                float[] e2 = pt(x, y, sx, sy, mirror, a0 + r * 0.5f * sc, r * 0.36f * sc);
                Path pa = new Path();
                pa.moveTo(q[0], q[1]);
                pa.cubicTo(c1[0], c1[1], c2[0], c2[1], e[0], e[1]);
                pa.cubicTo(c3[0], c3[1], c4[0], c4[1], e2[0], e2[1]);
                p.setStyle(Paint.Style.STROKE);
                cv.drawPath(pa, p);
                float[] tip = pt(x, y, sx, sy, mirror, a0 + r * 0.95f * sc, r * 0.3f * sc);
                leaf(cv, p, tip[0], tip[1], Math.atan2(tip[1] - y, tip[0] - x), r * 0.32f * sc);
            }
        }
        fill(p);
        rosette(cv, p, x, y, r * 0.36f, 8);
    }

    /** نقطة على بعد a على امتداد الضلع وb نحو الداخل (mirror يبدّل الضلع) */
    private static float[] pt(float x, float y, int sx, int sy, int mirror, float a, float b) {
        return mirror == 0 ? new float[]{x + sx * a, y + sy * b} : new float[]{x + sx * b, y + sy * a};
    }

    /** زاوية هندسية: مثلث من نجوم ثمانية متشابكة */
    static void girihCorner(Canvas cv, Paint p, float x, float y, int sx, int sy, float r, int col) {
        p.setColor(col);
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 3 - i; j++) {
                float cx = x + sx * (r * 0.5f + i * r * 0.66f), cy = y + sy * (r * 0.5f + j * r * 0.66f);
                stroke(p, 2); star8(cv, p, cx, cy, r * 0.36f);
                fill(p); diamond(cv, p, cx, cy, r * 0.09f);
            }
    }

    // ================================================================ القوالب
    /** ألوان القوالب المزخرفة: خلفية1، خلفية2، النص، المميز، الزخرفة */
    static int[] palette(int t) {
        switch (t) {
            case 7: return new int[]{0xFF0F4D33, 0xFF04170F, 0xFFFFFFFF, 0xFFF0CF72, 0xFFE0B84E};
            case 8: return new int[]{0xFF611726, 0xFF21060C, 0xFFFFF3E0, 0xFFF2C94C, 0xFFE3B64A};
            case 9: return new int[]{0xFF172447, 0xFF050913, 0xFFFFFFFF, 0xFFE6D3A3, 0xFFC9B37E};
            case 10: return new int[]{0xFFFBF7EC, 0xFFF1E7CF, 0xFF1D2B22, 0xFF0F5132, 0xFF2E7D5B};
            default: return new int[]{0xFF14201A, 0xFF050807, 0xFFF5F1E6, 0xFFE3BE5C, 0xFFD4AF37};
        }
    }

    static boolean radial(int t) { return t == 6 || t == 9; }
    static boolean light(int t) { return t == 10; }

    /** هامش المحتوى العلوي كنسبة من الارتفاع */
    static float top(int t, int W, int H) {
        if (t == 7) return 0.19f;
        if (t == 6) return (30 + 78 + 40) / (float) H;
        return 0.1f;
    }

    /** يرسم زخرفة القالب فوق الخلفية المتدرّجة */
    static void draw(Canvas cv, Paint p, int t, int[] pal, int W, int H) {
        int gold = pal[4];
        p.setShader(null);
        switch (t) {
            case 6: {
                shamsa(cv, p, W / 2f, H / 2f, W * 0.42f, alpha(gold, 0x1C), 3);
                starBand(cv, p, W, H, 30, 78, gold, pal[1]);
                break;
            }
            case 7: {
                stroke(p, 1.5f);
                p.setColor(alpha(gold, 0x22));
                for (int yy = (int) (H * 0.3f), row = 0; yy < H - 120; yy += 110, row++)
                    for (int xx = 150; xx < W - 120; xx += 110) star8(cv, p, xx + (row % 2 == 1 ? 55 : 0), yy, 20);
                mihrab(cv, p, W, H, gold);
                break;
            }
            case 8: {
                p.setColor(gold);
                float m = 46;
                stroke(p, 3);
                cv.drawRect(m, m, W - m, H - m, p);
                p.setStrokeWidth(1.5f);
                cv.drawRect(m + 64, m + 64, W - m - 64, H - m - 64, p);
                p.setStrokeWidth(2.5f);
                float c = m + 32;
                vine(cv, p, c + 60, c, W - c - 60, c, 16, 70);
                vine(cv, p, c + 60, H - c, W - c - 60, H - c, 16, 70);
                vine(cv, p, c, c + 60, c, H - c - 60, 16, 70);
                vine(cv, p, W - c, c + 60, W - c, H - c - 60, 16, 70);
                float[][] cs = {{c, c, 1, 1}, {W - c, c, -1, 1}, {c, H - c, 1, -1}, {W - c, H - c, -1, -1}};
                for (float[] q : cs) { stroke(p, 2.5f); corner(cv, p, q[0], q[1], (int) q[2], (int) q[3], 60, gold); }
                break;
            }
            case 9: {
                shamsa(cv, p, W / 2f, H * 0.47f, W * 0.48f, alpha(gold, 0x30), 3);
                float m = 40, step = 36;
                p.setColor(gold);
                stroke(p, 3);
                cv.drawRect(m, m, W - m, H - m, p);
                fill(p);
                for (float x = m + step; x < W - m - step / 2; x += step) { cv.drawCircle(x, m, 4, p); cv.drawCircle(x, H - m, 4, p); }
                for (float y = m + step; y < H - m - step / 2; y += step) { cv.drawCircle(m, y, 4, p); cv.drawCircle(W - m, y, 4, p); }
                float[][] cs = {{m, m, 1, 1}, {W - m, m, -1, 1}, {m, H - m, 1, -1}, {W - m, H - m, -1, -1}};
                for (float[] q : cs) girihCorner(cv, p, q[0], q[1], (int) q[2], (int) q[3], 56, gold);
                break;
            }
            case 10: {
                float m = 40, i = m + 14;
                p.setColor(gold);
                stroke(p, 3);
                cv.drawRect(m, m, W - m, H - m, p);
                p.setStrokeWidth(1.5f);
                cv.drawRect(i, i, W - i, H - i, p);
                float[][] cs = {{i, i, 1, 1}, {W - i, i, -1, 1}, {i, H - i, 1, -1}, {W - i, H - i, -1, -1}};
                for (float[] q : cs) { stroke(p, 3); corner(cv, p, q[0], q[1], (int) q[2], (int) q[3], 110, gold); }
                fill(p);
                p.setColor(alpha(gold, 0x22));
                rosette(cv, p, W / 2f, i, 34, 12);
                rosette(cv, p, W / 2f, H - i, 34, 12);
                p.setColor(gold);
                diamond(cv, p, W / 2f, i, 9);
                diamond(cv, p, W / 2f, H - i, 9);
                break;
            }
        }
        fill(p);
    }

    // ================================================================ القالبان الغنيّان (١١ و١٢)
    /** أول قالب بتخطيط غني: صورة جانبية، وعنوان داخل إطار مزخرف، وأشرطة للأدوار */
    static final int RICH = 11;

    static int[] richPalette(int t) {
        if (t == 12) return new int[]{0xFF17605C, 0xFF082827, 0xFFF6EBD0, 0xFFE9CB86, 0xFFCDA85E};
        return new int[]{0xFF141414, 0xFF000000, 0xFFFFFFFF, 0xFFF7E21C, 0xFFE6E6E6};
    }

    /** إطار العنوان (خرطوشة): طرفان مدبّبان بانحناء، وحدّ مزدوج، ولفائف على الجانبين، وتاج في الأعلى */
    static void cartouche(Canvas cv, Paint p, float cx, float cy, float w, float h, int gold, int fillCol) {
        float x0 = cx - w / 2f, x1 = cx + w / 2f, t = cy - h / 2f, b = cy + h / 2f, e = h * 0.55f;
        Path a = cartPath(x0, x1, t, b, e);
        fill(p); p.setColor(fillCol); cv.drawPath(a, p);
        p.setColor(gold); stroke(p, 4); cv.drawPath(a, p);
        float o = h * 0.12f;
        stroke(p, 1.6f); cv.drawPath(cartPath(x0 + o * 1.2f, x1 - o * 1.2f, t + o, b - o, e - o * 0.6f), p);
        // لفائف خارج الطرفين (بحجم ثابت مهما طال العنوان)
        h = Math.min(h, 150);
        for (int s = -1; s <= 1; s += 2) {
            float ex = s < 0 ? x0 : x1;
            stroke(p, 3);
            for (int up = -1; up <= 1; up += 2) {
                Path cu = new Path();
                cu.moveTo(ex, cy);
                cu.cubicTo(ex + s * h * 0.35f, cy + up * h * 0.05f, ex + s * h * 0.55f, cy + up * h * 0.55f, ex + s * h * 0.25f, cy + up * h * 0.5f);
                cu.cubicTo(ex + s * h * 0.08f, cy + up * h * 0.46f, ex + s * h * 0.12f, cy + up * h * 0.28f, ex + s * h * 0.26f, cy + up * h * 0.3f);
                cv.drawPath(cu, p);
            }
            leaf(cv, p, ex + s * h * 0.45f, cy, s < 0 ? Math.PI : 0, h * 0.45f);
            fill(p);
            cv.drawCircle(ex + s * h * 0.98f, cy, h * 0.06f, p);
        }
        // تاج علوي وسفلي
        fill(p);
        Path cr = new Path();
        cr.moveTo(cx - h * 0.5f, t); cr.quadTo(cx - h * 0.18f, t - h * 0.05f, cx, t - h * 0.42f);
        cr.quadTo(cx + h * 0.18f, t - h * 0.05f, cx + h * 0.5f, t); cr.close();
        p.setColor(fillCol); cv.drawPath(cr, p);
        p.setColor(gold); stroke(p, 3); cv.drawPath(cr, p);
        fill(p); diamond(cv, p, cx, t - h * 0.56f, h * 0.09f);
        rosette(cv, p, cx, t - h * 0.16f, h * 0.11f, 8);
        diamond(cv, p, cx, b + h * 0.02f, h * 0.08f);
    }

    private static Path cartPath(float x0, float x1, float t, float b, float e) {
        float cy = (t + b) / 2f;
        Path a = new Path();
        a.moveTo(x0, cy);
        a.cubicTo(x0 + e * 0.15f, cy - (b - t) * 0.3f, x0 + e * 0.5f, t, x0 + e, t);
        a.lineTo(x1 - e, t);
        a.cubicTo(x1 - e * 0.5f, t, x1 - e * 0.15f, cy - (b - t) * 0.3f, x1, cy);
        a.cubicTo(x1 - e * 0.15f, cy + (b - t) * 0.3f, x1 - e * 0.5f, b, x1 - e, b);
        a.lineTo(x0 + e, b);
        a.cubicTo(x0 + e * 0.5f, b, x0 + e * 0.15f, cy + (b - t) * 0.3f, x0, cy);
        a.close();
        return a;
    }

    /** شريط عنوان صغير بطرفين مشقوقين (لأدوار الضيوف) */
    static void ribbon(Canvas cv, Paint p, float cx, float cy, float w, float h, int fillCol, int edge) {
        float x0 = cx - w / 2f, x1 = cx + w / 2f, t = cy - h / 2f, b = cy + h / 2f, n = h * 0.35f;
        Path r = new Path();
        r.moveTo(x0, t); r.lineTo(x1, t); r.lineTo(x1 - n, cy); r.lineTo(x1, b); r.lineTo(x0, b); r.lineTo(x0 + n, cy); r.close();
        fill(p); p.setColor(fillCol); cv.drawPath(r, p);
        stroke(p, 2); p.setColor(edge); cv.drawPath(r, p);
        fill(p);
    }

    /** عقدة زاوية هندسية (مربع ومعيّن ونجمة ودوائر) */
    static void knot(Canvas cv, Paint p, float x, float y, float r, int col) {
        p.setColor(col);
        stroke(p, 2.5f);
        cv.drawRect(x - r, y - r, x + r, y + r, p);
        diamond(cv, p, x, y, r * 1.0f);
        star8(cv, p, x, y, r * 0.62f);
        cv.drawCircle(x, y, r * 0.25f, p);
        for (int i = 0; i < 4; i++) {
            float dx = (i % 2 == 0 ? -1 : 1) * r, dy = (i < 2 ? -1 : 1) * r;
            cv.drawCircle(x + dx, y + dy, r * 0.22f, p);
        }
        fill(p);
        cv.drawCircle(x, y, r * 0.1f, p);
    }

    /** خلفية القالبين الغنيّين وزخرفتهما */
    static void richBackground(Canvas cv, Paint p, int t, int[] pal, int W, int H) {
        int gold = pal[4];
        if (t == 12) {
            // نجوم متشابكة خافتة في الزوايا
            stroke(p, 2);
            p.setColor(alpha(gold, 0x2A));
            float r = W * 0.06f;
            float[][] cs = {{0, 0, 1, 1}, {W, 0, -1, 1}, {0, H, 1, -1}, {W, H, -1, -1}};
            for (float[] q : cs)
                for (int i = 0; i < 4; i++)
                    for (int j = 0; j < 4 - i; j++) {
                        float x = q[0] + q[2] * (r * 0.9f + i * r * 1.32f), y = q[1] + q[3] * (r * 0.9f + j * r * 1.32f);
                        star8(cv, p, x, y, r * 0.72f);
                        cv.drawCircle(x, y, r * 0.3f, p);
                    }
            shamsa(cv, p, W / 2f, H * 0.55f, W * 0.4f, alpha(gold, 0x14), 2);
            float m = 26, i2 = 40;
            p.setColor(gold);
            stroke(p, 3); cv.drawRect(m, m, W - m, H - m, p);
            stroke(p, 1.5f); cv.drawRect(i2, i2, W - i2, H - i2, p);
            float[][] cc = {{i2, i2, 1, 1}, {W - i2, i2, -1, 1}, {i2, H - i2, 1, -1}, {W - i2, H - i2, -1, -1}};
            for (float[] q : cc) { stroke(p, 2.5f); corner(cv, p, q[0], q[1], (int) q[2], (int) q[3], 80, gold); }
        } else {
            float m = 18, i2 = 34;
            p.setColor(gold);
            stroke(p, 2); cv.drawRect(m, m, W - m, H - m, p);
            stroke(p, 1.2f); cv.drawRect(i2, i2, W - i2, H - i2, p);
            // تسنين دقيق بين الخطين
            fill(p);
            for (float x = 70; x < W - 70; x += 22) { diamond(cv, p, x, (m + i2) / 2f, 3.5f); diamond(cv, p, x, H - (m + i2) / 2f, 3.5f); }
            for (float y = 70; y < H - 70; y += 22) { diamond(cv, p, (m + i2) / 2f, y, 3.5f); diamond(cv, p, W - (m + i2) / 2f, y, 3.5f); }
            float k = (m + i2) / 2f + 20;
            float[][] cs = {{k, k}, {W - k, k}, {k, H - k}, {W - k, H - k}};
            for (float[] q : cs) {
                fill(p); p.setColor(pal[1]); cv.drawRect(q[0] - 34, q[1] - 34, q[0] + 34, q[1] + 34, p);
                knot(cv, p, q[0], q[1], 26, gold);
            }
        }
        fill(p);
    }
}
