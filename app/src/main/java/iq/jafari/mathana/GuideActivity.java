package iq.jafari.mathana;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * الدليل المصوّر لقسم الجامع: رسوم متحركة مرسومة بالكود (بلا فيديو ولا إنترنت) تشرح بالترتيب:
 * تنزيل الملفات في المكتبة، اختيار المؤذن، برنامج تجريبي، ربط الهاتف بمكبّر الجامع (كيبل أو بلوتوث)،
 * إعدادات الهاتف، وربط شاشة الجامع.
 */
public class GuideActivity extends Activity {
    static final String[][] STEPS = {
            {"كيف تشغّل المئذنة في جامعك", "هاتف واحد موصول بمكبّر الصوت يرفع الأذان والأدعية والبرامج في أوقاتها تلقائياً، وجهاز آخر يعرض المواقيت على شاشة الجامع. تابع الخطوات بالترتيب.", ""},
            {"١. نزّل الملفات في المكتبة أولاً", "التطبيق لا يشغّل إلا ما في مكتبة الهاتف. من «جامعي» ← «الأصوات والمؤذنون» نزّل صوت المؤذن والأدعية التي تريدها، أو أضف ملفاً صوتياً من هاتفك. انتظر حتى يكتمل التنزيل.", "افتح الأصوات والمؤذنين"},
            {"٢. اختر المؤذن لكل صلاة", "من «الضبط» ← «الأذان» فعّل الصلوات التي يُرفع فيها الأذان، واختر لكل صلاة صوت المؤذن الذي نزّلته.", "افتح الضبط"},
            {"٣. اعمل برنامجاً تجريبياً", "من «جامعي» ← «برنامج المئذنة» أضف برنامجاً: اختر دعاءً من المكتبة، واجعل وقته بعد دقيقتين من الآن، واحفظ. انتظر لترى أنه يعمل وحده في وقته.", "افتح برنامج المئذنة"},
            {"٤. جرّب الصوت الآن", "في «جامعي» ← «برنامج المئذنة» اضغط «تجربة الأذان» ليُشغَّل فوراً، وزر «إيقاف الصوت» يوقفه. هكذا تضبط مستوى الصوت قبل وصل المكبّر.", "افتح برنامج المئذنة"},
            {"٥. صِل الهاتف بمكبّر الجامع (بكيبل)", "استعمل كيبل AUX من مخرج السماعة في الهاتف (أو محوّل USB-C إلى 3.5 ملم) إلى مدخل AUX أو LINE في مكبّر الجامع (الأمبليفاير). ارفع صوت الوسائط في الهاتف إلى الأعلى، واضبط الصوت من المكبّر. الكيبل هو الأثبت ولا ينقطع.", ""},
            {"٦. أو بالبلوتوث", "إذا لم يكن الكيبل ممكناً: ضع مستقبِل بلوتوث صغيراً (Bluetooth Receiver) في مدخل AUX للمكبّر، واقرنه بالهاتف مرة واحدة. انتبه أن بعض المستقبلات تنطفئ بعد مدة، فالكيبل أفضل للتشغيل الدائم.", ""},
            {"٧. إعدادات الهاتف المهمة", "اترك الهاتف على الشاحن دائماً، واستثنِ التطبيق من «تحسين البطارية»، واسمح له بالمنبّهات الدقيقة، وارفع صوت الوسائط، ولا تغلق التطبيق من قائمة التطبيقات الأخيرة. التحذيرات في أعلى «يومي» تدلّك على ما ينقص.", "إعدادات التطبيق في الهاتف"},
            {"٨. شاشة الجامع", "أفضل طريقة: صندوق أندرويد (Android TV Box) موصول بالتلفاز بكيبل HDMI، ثبّت عليه التطبيق، ومن «جامعي» ← «عرض شاشة الجامع على هذا الجهاز» أدخل رقم جامعك، فتعرض الساعة والمواقيت والعدّ التنازلي والإعلانات والنعي. ويمكن أيضاً العرض في متصفح أي تلفاز ذكي من «جامعي» ← «عرض الشاشة».", "دليل شاشة الجامع"},
            {"تمّ! المئذنة جاهزة", "يعمل الأذان والبرامج الآن وحدها في أوقاتها حتى لو كانت الشاشة مطفأة. راجع «جدول التشغيل لليوم» في «جامعي» ← «برنامج المئذنة» للتأكد، وتقبّل الله أعمالكم.", "افتح الجامع"},
    };

    private int step = 0;
    private boolean playing = true;
    private long stepStart;
    private Scene scene;
    private TextView title, body, playBtn;
    private android.widget.Button action;
    private LinearLayout dots;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (scene != null) scene.invalidate();
            if (playing && System.currentTimeMillis() - stepStart > 9000 && step < STEPS.length - 1) go(step + 1);
            h.postDelayed(this, 33);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(Ui.header(this, "الدليل المصوّر للجامع", true));
        ScrollView sv = new ScrollView(this);
        LinearLayout box = Ui.vbox(this);
        int p = Ui.dp(this, 14);
        box.setPadding(p, p, p, p);
        sv.addView(box);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout card = HomeUi.card(this);
        card.setPadding(0, 0, 0, 0);
        scene = new Scene(this);
        card.addView(scene, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 260)));
        box.addView(card);

        dots = Ui.hbox(this);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 10));
        box.addView(dots);

        title = Ui.text(this, "", 20, true, Ui.GREEN);
        title.setGravity(Gravity.CENTER);
        box.addView(title);
        body = Ui.text(this, "", 16, false, Ui.INK);
        body.setLineSpacing(0, 1.3f);
        body.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 12));
        box.addView(body);
        action = Ui.primary(this, "", v -> doAction());
        Ui.eq(this, action);
        box.addView(action, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52 * Math.max(1f, Ui.scale * 0.95f))));

        LinearLayout ctl = Ui.hbox(this);
        ctl.setPadding(0, Ui.dp(this, 14), 0, 0);
        android.widget.Button prev = Ui.button(this, "→ السابق", v -> { if (step > 0) go(step - 1); });
        playBtn = Ui.eq(this, Ui.button(this, "⏸ إيقاف مؤقت", v -> { playing = !playing; stepStart = System.currentTimeMillis(); syncPlay(); }));
        android.widget.Button next = Ui.button(this, "التالي ←", v -> { if (step < STEPS.length - 1) go(step + 1); });
        ctl.addView(Ui.eq(this, prev), Ui.eqLp(this, 48));
        ctl.addView(playBtn, Ui.eqLp(this, 48));
        ctl.addView(Ui.eq(this, next), Ui.eqLp(this, 48));
        box.addView(ctl);
        setContentView(root);
        go(Math.max(0, Math.min(STEPS.length - 1, getIntent().getIntExtra("step", 0))));
    }

    @Override protected void onResume() { super.onResume(); h.removeCallbacks(tick); h.post(tick); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

    private void syncPlay() { ((TextView) playBtn).setText(playing ? "⏸ إيقاف مؤقت" : "▶ تشغيل"); }

    private void go(int s) {
        step = s;
        stepStart = System.currentTimeMillis();
        scene.step = s;
        title.setText(STEPS[s][0]);
        body.setText(STEPS[s][1]);
        action.setVisibility(STEPS[s][2].isEmpty() ? View.GONE : View.VISIBLE);
        action.setText(STEPS[s][2]);
        dots.removeAllViews();
        for (int i = 0; i < STEPS.length; i++) {
            View d = new View(this);
            d.setBackground(HomeUi.rounded(this, i == s ? Ui.GREEN : Ui.LINE, 4));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, i == s ? 22 : 8), Ui.dp(this, 8));
            lp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
            final int k = i;
            d.setOnClickListener(v -> go(k));
            dots.addView(d, lp);
        }
        if (s == STEPS.length - 1) playing = false;
        syncPlay();
    }

    private void doAction() {
        switch (step) {
            case 1: MainActivity.openTab(this, 5); break;
            case 2: MainActivity.openTab(this, 3); break;
            case 3: case 4: case 9: MainActivity.openTab(this, 6); break;
            case 7:
                try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); } catch (Exception ignored) { }
                break;
            case 8: startActivity(new Intent(this, TvWizardActivity.class)); break;
        }
    }

    // =================================================================== الرسوم
    static final class Scene extends View {
        int step;
        private final long t0 = System.currentTimeMillis();
        private final Paint f = new Paint(Paint.ANTI_ALIAS_FLAG), s = new Paint(Paint.ANTI_ALIAS_FLAG), tx = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int green = Color.parseColor("#0F5132"), gold = Color.parseColor("#E9C46A"), ink = Color.parseColor("#1D2B24"),
                soft = Color.parseColor("#E6F0EA"), grey = Color.parseColor("#9AA5A0"), red = Color.parseColor("#C0392B");

        Scene(Context c) {
            super(c);
            s.setStyle(Paint.Style.STROKE);
            s.setStrokeCap(Paint.Cap.ROUND);
            s.setStrokeJoin(Paint.Join.ROUND);
            tx.setTextAlign(Paint.Align.CENTER);
            tx.setTypeface(Typeface.DEFAULT_BOLD);
        }

        private float dp(float v) { return v * getResources().getDisplayMetrics().density; }
        private float time() { return (System.currentTimeMillis() - t0) / 1000f; }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), t = time();
            f.setStyle(Paint.Style.FILL);
            f.setColor(Ui.night ? Color.parseColor("#14211B") : Color.parseColor("#F3F7F4"));
            c.drawRect(0, 0, w, h, f);
            float cx = w / 2f, cy = h / 2f;
            switch (step) {
                case 0: intro(c, w, h, t); break;
                case 1: library(c, cx, cy, t); break;
                case 2: adhan(c, cx, cy, t); break;
                case 3: program(c, cx, cy, t); break;
                case 4: test(c, cx, cy, t); break;
                case 5: wired(c, w, h, t, false); break;
                case 6: wired(c, w, h, t, true); break;
                case 7: phoneSettings(c, cx, cy, t); break;
                case 8: tvScreen(c, w, h, t); break;
                default: done(c, cx, cy, t);
            }
        }

        // ---------- عناصر
        private RectF phone(Canvas c, float cx, float cy, float ph) {
            float pw = ph * 0.52f;
            RectF r = new RectF(cx - pw / 2, cy - ph / 2, cx + pw / 2, cy + ph / 2);
            f.setColor(ink);
            c.drawRoundRect(r, dp(14), dp(14), f);
            RectF sc = new RectF(r.left + dp(5), r.top + dp(12), r.right - dp(5), r.bottom - dp(10));
            f.setColor(Color.WHITE);
            c.drawRoundRect(sc, dp(8), dp(8), f);
            return sc;
        }

        private void text(Canvas c, String str, float x, float y, float size, int color) {
            tx.setTextSize(dp(size));
            tx.setColor(color);
            c.drawText(str, x, y, tx);
        }

        private void waves(Canvas c, float x, float y, float t, int color, boolean right) {
            s.setColor(color);
            s.setStrokeWidth(dp(2.5f));
            for (int i = 0; i < 3; i++) {
                float ph = ((t * 1.2f + i / 3f) % 1f);
                float r = dp(10) + ph * dp(34);
                s.setAlpha((int) (255 * (1 - ph)));
                RectF o = new RectF(x - r, y - r, x + r, y + r);
                c.drawArc(o, right ? -40 : 140, 80, false, s);
            }
            s.setAlpha(255);
        }

        private void horn(Canvas c, float x, float y, float sz, boolean right) {
            Path p = new Path();
            float d = right ? 1 : -1;
            p.moveTo(x, y - sz * 0.25f);
            p.lineTo(x + d * sz, y - sz * 0.6f);
            p.lineTo(x + d * sz, y + sz * 0.6f);
            p.lineTo(x, y + sz * 0.25f);
            p.close();
            f.setColor(Color.parseColor("#B8C2BD"));
            c.drawPath(p, f);
            f.setColor(grey);
            c.drawRect(Math.min(x, x - d * sz * 0.3f), y - sz * 0.25f, Math.max(x, x - d * sz * 0.3f), y + sz * 0.25f, f);
        }

        private void minaret(Canvas c, float x, float base, float hgt) {
            float wd = hgt * 0.16f;
            f.setColor(Color.parseColor("#D9C9A3"));
            c.drawRect(x - wd / 2, base - hgt * 0.78f, x + wd / 2, base, f);
            f.setColor(Color.parseColor("#C9B68C"));
            c.drawRect(x - wd * 0.85f, base - hgt * 0.62f, x + wd * 0.85f, base - hgt * 0.57f, f);
            f.setColor(gold);
            Path dome = new Path();
            dome.moveTo(x - wd / 2, base - hgt * 0.78f);
            dome.quadTo(x, base - hgt * 1.02f, x + wd / 2, base - hgt * 0.78f);
            dome.close();
            c.drawPath(dome, f);
            s.setColor(gold);
            s.setStrokeWidth(dp(2));
            c.drawLine(x, base - hgt * 0.92f, x, base - hgt * 1.04f, s);
        }

        private void cable(Canvas c, float x1, float y1, float x2, float y2, float t, int color) {
            Path p = new Path();
            p.moveTo(x1, y1);
            float mx = (x1 + x2) / 2;
            p.cubicTo(mx, y1 + dp(40), mx, y2 + dp(40), x2, y2);
            s.setColor(color);
            s.setStrokeWidth(dp(4));
            c.drawPath(p, s);
            f.setColor(gold);
            for (int i = 0; i < 4; i++) {
                float u = ((t * 0.6f) + i / 4f) % 1f;
                float a = (1 - u), b = u;
                float px = a * a * a * x1 + 3 * a * a * b * mx + 3 * a * b * b * mx + b * b * b * x2;
                float py = a * a * a * y1 + 3 * a * a * b * (y1 + dp(40)) + 3 * a * b * b * (y2 + dp(40)) + b * b * b * y2;
                c.drawCircle(px, py, dp(3.5f), f);
            }
        }

        private void amp(Canvas c, float cx, float cy) {
            RectF r = new RectF(cx - dp(42), cy - dp(24), cx + dp(42), cy + dp(24));
            f.setColor(Color.parseColor("#2C3A33"));
            c.drawRoundRect(r, dp(6), dp(6), f);
            f.setColor(gold);
            c.drawCircle(cx - dp(20), cy, dp(8), f);
            c.drawCircle(cx + dp(4), cy, dp(8), f);
            f.setColor(Color.parseColor("#4CD964"));
            c.drawCircle(cx + dp(28), cy - dp(10), dp(3), f);
            text(c, "AMP", cx, cy + dp(38), 11, grey);
        }

        // ---------- المشاهد
        private void intro(Canvas c, float w, float h, float t) {
            float base = h - dp(28);
            minaret(c, w * 0.30f, base, h * 0.78f);
            horn(c, w * 0.30f + dp(10), base - h * 0.6f, dp(18), true);
            horn(c, w * 0.30f - dp(10), base - h * 0.6f, dp(18), false);
            waves(c, w * 0.30f + dp(30), base - h * 0.6f, t, green, true);
            waves(c, w * 0.30f - dp(30), base - h * 0.6f, t, green, false);
            RectF sc = phone(c, w * 0.72f, h * 0.5f, h * 0.72f);
            text(c, "٤:٥٨", sc.centerX(), sc.top + dp(34), 22, green);
            text(c, "المغرب", sc.centerX(), sc.top + dp(54), 12, ink);
            float pulse = (float) (0.5 + 0.5 * Math.sin(t * 4));
            f.setColor(green);
            f.setAlpha((int) (120 + 135 * pulse));
            c.drawCircle(sc.centerX(), sc.bottom - dp(30), dp(14), f);
            f.setAlpha(255);
            text(c, "▶", sc.centerX(), sc.bottom - dp(25), 13, Color.WHITE);
        }

        private void library(Canvas c, float cx, float cy, float t) {
            RectF sc = phone(c, cx + dp(40), cy, getHeight() * 0.8f);
            text(c, "صوت المئذنة", sc.centerX(), sc.top + dp(20), 11, green);
            String[] rows = {"أذان — المؤذن ١", "دعاء كميل", "دعاء الندبة", "زيارة عاشوراء"};
            float prog = (t % 3f) / 3f;
            for (int i = 0; i < rows.length; i++) {
                float y = sc.top + dp(38) + i * dp(30);
                f.setColor(soft);
                c.drawRoundRect(new RectF(sc.left + dp(6), y, sc.right - dp(6), y + dp(24)), dp(6), dp(6), f);
                text(c, rows[i], sc.centerX(), y + dp(16), 9, ink);
                if (i == 0) {
                    f.setColor(green);
                    c.drawRect(sc.left + dp(6), y + dp(21), sc.left + dp(6) + (sc.width() - dp(12)) * prog, y + dp(24), f);
                }
            }
            // سحابة وسهم تنزيل
            float x = cx - dp(70), y = cy - dp(50);
            f.setColor(Color.parseColor("#CFE3D7"));
            c.drawCircle(x, y, dp(20), f);
            c.drawCircle(x + dp(20), y + dp(4), dp(16), f);
            c.drawCircle(x - dp(20), y + dp(6), dp(14), f);
            float ay = y + dp(20) + (t * dp(40)) % dp(50);
            s.setColor(green);
            s.setStrokeWidth(dp(4));
            c.drawLine(x, y + dp(14), x, ay, s);
            c.drawLine(x - dp(9), ay - dp(9), x, ay, s);
            c.drawLine(x + dp(9), ay - dp(9), x, ay, s);
            text(c, "تنزيل", x, cy + dp(70), 12, green);
        }

        private void adhan(Canvas c, float cx, float cy, float t) {
            RectF sc = phone(c, cx, cy, getHeight() * 0.82f);
            text(c, "الأذان", sc.centerX(), sc.top + dp(20), 11, green);
            String[] p = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"};
            int on = (int) ((t % 6f) / 1f);
            for (int i = 0; i < p.length; i++) {
                float y = sc.top + dp(36) + i * dp(28);
                text(c, p[i], sc.right - dp(30), y + dp(14), 10, ink);
                boolean act = i < on;
                RectF tg = new RectF(sc.left + dp(10), y + dp(4), sc.left + dp(40), y + dp(20));
                f.setColor(act ? green : Color.parseColor("#D5DAD7"));
                c.drawRoundRect(tg, dp(8), dp(8), f);
                f.setColor(Color.WHITE);
                c.drawCircle(act ? tg.right - dp(8) : tg.left + dp(8), tg.centerY(), dp(6), f);
            }
        }

        private void program(Canvas c, float cx, float cy, float t) {
            float r = dp(70);
            float x = cx - dp(60);
            f.setColor(Color.WHITE);
            c.drawCircle(x, cy, r, f);
            s.setColor(green);
            s.setStrokeWidth(dp(4));
            c.drawCircle(x, cy, r, s);
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12;
                c.drawLine(x + (float) Math.cos(a) * r * 0.85f, cy + (float) Math.sin(a) * r * 0.85f, x + (float) Math.cos(a) * r * 0.95f, cy + (float) Math.sin(a) * r * 0.95f, s);
            }
            float cyc = t % 6f;
            float ang = (float) (-Math.PI / 2 + Math.min(cyc, 3f) / 3f * Math.PI * 0.6f);
            s.setStrokeWidth(dp(5));
            c.drawLine(x, cy, x + (float) Math.cos(ang) * r * 0.75f, cy + (float) Math.sin(ang) * r * 0.75f, s);
            s.setColor(red);
            s.setStrokeWidth(dp(2.5f));
            double target = -Math.PI / 2 + Math.PI * 0.6;
            c.drawLine(x, cy, x + (float) Math.cos(target) * r * 0.9f, cy + (float) Math.sin(target) * r * 0.9f, s);
            f.setColor(ink);
            c.drawCircle(x, cy, dp(5), f);
            RectF sc = phone(c, cx + dp(90), cy, getHeight() * 0.7f);
            text(c, "+ برنامج", sc.centerX(), sc.top + dp(24), 11, green);
            text(c, "دعاء كميل", sc.centerX(), sc.top + dp(50), 10, ink);
            text(c, "بعد دقيقتين", sc.centerX(), sc.top + dp(70), 9, grey);
            if (cyc > 3f) waves(c, sc.left - dp(8), sc.centerY(), t, green, false);
        }

        private void test(Canvas c, float cx, float cy, float t) {
            RectF sc = phone(c, cx, cy, getHeight() * 0.82f);
            float pulse = (float) (0.5 + 0.5 * Math.sin(t * 5));
            RectF b = new RectF(sc.left + dp(8), sc.centerY() - dp(18), sc.right - dp(8), sc.centerY() + dp(18));
            f.setColor(green);
            f.setAlpha((int) (170 + 85 * pulse));
            c.drawRoundRect(b, dp(10), dp(10), f);
            f.setAlpha(255);
            text(c, "▶ تجربة الأذان", b.centerX(), b.centerY() + dp(5), 11, Color.WHITE);
            RectF st = new RectF(sc.left + dp(8), b.bottom + dp(10), sc.right - dp(8), b.bottom + dp(40));
            f.setColor(Color.parseColor("#FDECEA"));
            c.drawRoundRect(st, dp(10), dp(10), f);
            text(c, "■ إيقاف", st.centerX(), st.centerY() + dp(5), 11, red);
            waves(c, sc.right + dp(14), cy, t, green, true);
            waves(c, sc.left - dp(14), cy, t, green, false);
        }

        private void wired(Canvas c, float w, float h, float t, boolean bt) {
            RectF sc = phone(c, w * 0.82f, h * 0.55f, h * 0.55f);
            text(c, "▶", sc.centerX(), sc.centerY() + dp(6), 16, green);
            float ax = w * 0.48f, ay = h * 0.72f;
            amp(c, ax, ay);
            if (bt) {
                RectF rcv = new RectF(ax + dp(48), ay - dp(12), ax + dp(70), ay + dp(12));
                f.setColor(Color.parseColor("#3B5BA9"));
                c.drawRoundRect(rcv, dp(4), dp(4), f);
                text(c, "BT", rcv.centerX(), rcv.centerY() + dp(4), 9, Color.WHITE);
                float ph = (t * 1.4f) % 1f;
                s.setColor(Color.parseColor("#3B5BA9"));
                s.setStrokeWidth(dp(2.5f));
                for (int i = 0; i < 3; i++) {
                    float u = (ph + i / 3f) % 1f;
                    float x = sc.left - u * (sc.left - rcv.right);
                    s.setAlpha((int) (255 * (1 - u * 0.7f)));
                    c.drawArc(new RectF(x - dp(10), sc.centerY() - dp(14), x + dp(10), sc.centerY() + dp(14)), 120, 120, false, s);
                }
                s.setAlpha(255);
                text(c, "بلوتوث", (sc.left + rcv.right) / 2, sc.top - dp(6), 11, Color.parseColor("#3B5BA9"));
            } else {
                cable(c, sc.left, sc.bottom - dp(18), ax + dp(42), ay, t, ink);
                text(c, "كيبل AUX", (sc.left + ax) / 2 + dp(20), h - dp(10), 11, ink);
            }
            float mx = w * 0.16f, base = h - dp(14);
            minaret(c, mx, base, h * 0.85f);
            float hy = base - h * 0.85f * 0.6f;
            horn(c, mx + dp(8), hy, dp(16), true);
            horn(c, mx - dp(8), hy, dp(16), false);
            cable(c, ax - dp(42), ay, mx + dp(6), hy + dp(10), t, grey);
            waves(c, mx + dp(26), hy, t, green, true);
            waves(c, mx - dp(26), hy, t, green, false);
        }

        private void phoneSettings(Canvas c, float cx, float cy, float t) {
            String[] lb = {"الشاحن دائماً", "بلا تحسين بطارية", "صوت الوسائط كاملاً", "منبّهات دقيقة"};
            float gap = getWidth() / 4f;
            for (int i = 0; i < 4; i++) {
                float x = gap * (3 - i) + gap / 2, y = cy - dp(10);
                float bounce = (float) Math.max(0, Math.sin((t * 2 - i * 0.6f)) * dp(6));
                f.setColor(soft);
                c.drawCircle(x, y - bounce, dp(30), f);
                s.setColor(green);
                s.setStrokeWidth(dp(3));
                switch (i) {
                    case 0: c.drawLine(x - dp(8), y - bounce - dp(14), x - dp(8), y - bounce - dp(4), s); c.drawLine(x + dp(8), y - bounce - dp(14), x + dp(8), y - bounce - dp(4), s);
                        c.drawRoundRect(new RectF(x - dp(14), y - bounce - dp(4), x + dp(14), y - bounce + dp(10)), dp(4), dp(4), s); break;
                    case 1: c.drawRoundRect(new RectF(x - dp(16), y - bounce - dp(9), x + dp(12), y - bounce + dp(9)), dp(3), dp(3), s);
                        f.setColor(green); c.drawRect(x - dp(13), y - bounce - dp(6), x - dp(13) + dp(22) * ((t % 3f) / 3f), y - bounce + dp(6), f); break;
                    case 2: for (int k = 0; k < 4; k++) c.drawLine(x - dp(12) + k * dp(8), y - bounce + dp(10), x - dp(12) + k * dp(8), y - bounce + dp(10) - dp(5) * (k + 1), s); break;
                    default: c.drawCircle(x, y - bounce, dp(13), s); c.drawLine(x, y - bounce, x, y - bounce - dp(8), s); c.drawLine(x, y - bounce, x + dp(6), y - bounce + dp(3), s);
                }
                text(c, lb[i], x, cy + dp(45), 10, ink);
            }
        }

        private void tvScreen(Canvas c, float w, float h, float t) {
            RectF tv = new RectF(w * 0.08f, h * 0.12f, w * 0.62f, h * 0.70f);
            f.setColor(ink);
            c.drawRoundRect(tv, dp(8), dp(8), f);
            RectF sc = new RectF(tv.left + dp(6), tv.top + dp(6), tv.right - dp(6), tv.bottom - dp(6));
            f.setColor(Color.parseColor("#0B2A1E"));
            c.drawRect(sc, f);
            text(c, "٤:٠٣", sc.centerX(), sc.top + dp(40), 26, gold);
            String[] pr = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"};
            float cw = sc.width() / 5f;
            for (int i = 0; i < 5; i++) {
                RectF cell = new RectF(sc.left + i * cw + dp(2), sc.bottom - dp(44), sc.left + (i + 1) * cw - dp(2), sc.bottom - dp(6));
                f.setColor(i == 3 ? gold : Color.parseColor("#1D4535"));
                c.drawRoundRect(cell, dp(4), dp(4), f);
                text(c, pr[i], cell.centerX(), cell.centerY() + dp(4), 8, i == 3 ? ink : Color.WHITE);
            }
            f.setColor(ink);
            c.drawRect(tv.centerX() - dp(4), tv.bottom, tv.centerX() + dp(4), tv.bottom + dp(14), f);
            c.drawRect(tv.centerX() - dp(30), tv.bottom + dp(14), tv.centerX() + dp(30), tv.bottom + dp(18), f);
            RectF bx = new RectF(w * 0.74f, h * 0.70f, w * 0.92f, h * 0.80f);
            f.setColor(Color.parseColor("#2C3A33"));
            c.drawRoundRect(bx, dp(6), dp(6), f);
            text(c, "Android TV", bx.centerX(), bx.bottom + dp(16), 10, ink);
            cable(c, bx.left, bx.centerY(), tv.right, tv.bottom - dp(20), t, ink);
            text(c, "HDMI", (bx.left + tv.right) / 2, h * 0.95f, 11, ink);
        }

        private void done(Canvas c, float cx, float cy, float t) {
            float k = Math.min(1f, t % 4f);
            f.setColor(green);
            c.drawCircle(cx, cy, dp(56) * (0.8f + 0.2f * k), f);
            s.setColor(Color.WHITE);
            s.setStrokeWidth(dp(9));
            Path p = new Path();
            p.moveTo(cx - dp(24), cy);
            p.lineTo(cx - dp(6), cy + dp(18));
            p.lineTo(cx + dp(26), cy - dp(16));
            c.drawPath(p, s);
        }
    }
}
