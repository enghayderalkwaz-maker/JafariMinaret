package iq.jafari.mathana;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * عدّاد الصلاة على محمد وآل محمد: يُحسب للمستخدم ولجامعه (إن كان مشاركاً في سباق الخير)
 * ولمجموع كل المستخدمين. يعمل دون إنترنت ويُرسل العدد عند الاتصال.
 */
public class SalawatActivity extends BaseScreen {
    private TextView counter, stats;
    private long lastTap;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable flusher = new Runnable() {
        @Override public void run() { flushAsync(); ui.postDelayed(this, 60_000); }
    };
    private volatile String boardLine = "";

    @Override String screenTitle() { return "الصلاة على محمد وآل محمد"; }

    @Override void render() {
        LinearLayout card = Ui.card(this);
        TextView sal = Ui.text(this, "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ وَآلِ مُحَمَّدٍ\nوَعَجِّلْ فَرَجَهُمْ", 21, true, Ui.GREEN);
        sal.setGravity(Gravity.CENTER);
        sal.setLineSpacing(0, 1.3f);
        card.addView(sal);

        counter = new TextView(this);
        counter.setGravity(Gravity.CENTER);
        counter.setTextColor(Color.WHITE);
        counter.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        counter.setTextSize(54 * Ui.scale);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Color.parseColor("#2E8B5C"), Ui.GREEN});
        g.setShape(GradientDrawable.OVAL);
        counter.setBackground(g);
        counter.setElevation(Ui.dp(this, 6));
        int d = Ui.dp(this, 220);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(d, d);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.setMargins(0, Ui.dp(this, 18), 0, Ui.dp(this, 10));
        counter.setOnClickListener(v -> tap());
        card.addView(counter, lp);

        String code = Race.salMosque(this);
        TextView mos = Ui.text(this, code.isEmpty() ? "لا تتابع جامعاً: تُحسب صلواتك في مجموع كل المستخدمين · اختر جامعاً"
                : "تُحسب لجامعك: " + MosqueNews.cachedName(this, code) + " · تغيير", 13, false, Ui.MUTED);
        mos.setGravity(Gravity.CENTER);
        mos.setOnClickListener(v -> chooseMosque());
        card.addView(mos);
        box.addView(card);

        LinearLayout st = Ui.card(this);
        stats = Ui.text(this, "", 15, false, Ui.INK);
        stats.setLineSpacing(0, 1.4f);
        st.addView(stats);
        TextView note = Ui.text(this, "📶 يعمل دون إنترنت ويُرسل العدد عند الاتصال · الحد اليومي "
                + MosqueTvActivity.ar(String.format(java.util.Locale.US, "%,d", Race.SAL_DAILY_CAP)) + " صلاة", 12, false, Ui.MUTED);
        note.setPadding(0, Ui.dp(this, 6), 0, 0);
        st.addView(note);
        box.addView(st);
        show();
        loadBoard();
    }

    private String n(long v) { return MosqueTvActivity.ar(String.format(java.util.Locale.US, "%,d", v)); }

    private void show() {
        counter.setText(n(Race.today(this)) + "\n");
        counter.append(styled("اضغط مع كل صلاة"));
        stats.setText("صلواتي اليوم: " + n(Race.today(this))
                + "\nصلواتي هذا الشهر: " + n(Race.myMonth(this))
                + "\nمجموع صلواتي: " + n(Race.myAll(this))
                + (boardLine.isEmpty() ? "" : "\n" + boardLine));
    }

    private CharSequence styled(String s) {
        android.text.SpannableString sp = new android.text.SpannableString(s);
        sp.setSpan(new android.text.style.RelativeSizeSpan(0.32f), 0, s.length(), 0);
        return sp;
    }

    private void tap() {
        long now = System.currentTimeMillis();
        if (now - lastTap < 450) return; // ضغطتان في الثانية حداً أعلى
        lastTap = now;
        if (!Race.addOne(this)) {
            Ui.info(this, "تقبّل الله", "بلغت الحد اليومي للعدّاد. جزاك الله خيراً، ويُفتح العدّاد غداً.");
            return;
        }
        counter.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        counter.setText(n(Race.today(this)) + "\n");
        counter.append(styled("اضغط مع كل صلاة"));
        stats.setText("صلواتي اليوم: " + n(Race.today(this))
                + "\nصلواتي هذا الشهر: " + n(Race.myMonth(this))
                + "\nمجموع صلواتي: " + n(Race.myAll(this))
                + (boardLine.isEmpty() ? "" : "\n" + boardLine));
    }

    private void chooseMosque() {
        List<String> codes = new ArrayList<>(MosqueNews.followed(this));
        String my = MosqueNews.myCode(this);
        if (!my.isEmpty() && !codes.contains(my)) codes.add(0, my);
        if (codes.isEmpty()) {
            Ui.info(this, "اختيار الجامع", "تابع جامعك أولاً من «جامعي» ← «إدخال رقم الجامع»، ثم ارجع هنا.");
            return;
        }
        String[] items = new String[codes.size() + 1];
        for (int i = 0; i < codes.size(); i++) items[i] = MosqueNews.cachedName(this, codes.get(i));
        items[codes.size()] = "بلا جامع (المجموع العام فقط)";
        new AlertDialog.Builder(this).setTitle("تُحسب صلواتي لـ").setItems(items, (d, w) -> {
            Race.setSalMosque(this, w < codes.size() ? codes.get(w) : "");
            refreshScreen();
        }).show();
    }

    private void refreshScreen() { box.removeAllViews(); render(); }

    private void loadBoard() {
        Context app = getApplicationContext();
        String code = Race.salMosque(this);
        new Thread(() -> {
            String line = "";
            try {
                String mk = Race.mk(app);
                Race.Board b = Race.board(Race.fetchBoard(), mk); // من GitHub، لا من Firebase
                if (!code.isEmpty() && Race.enabled(app, code)) {
                    long[] r = b == null ? null : b.rk.get(code);
                    line = r == null ? "جامعك مشارك في سباق الخير (تظهر أرقامه خلال ربع ساعة)"
                            : "جامعي هذا الشهر: " + n(r[3]) + " صلاة · المرتبة " + MosqueTvActivity.ar(String.valueOf(r[1]))
                            + " من " + MosqueTvActivity.ar(String.valueOf(b.count));
                } else if (!code.isEmpty()) line = "جامعك غير مشارك في سباق الخير (يفعّله مسؤول الجامع)";
                if (b != null) line += (line.isEmpty() ? "" : "\n") + "كل المستخدمين هذا الشهر: " + n(Math.max(b.salg, b.ss));
            } catch (Exception ignored) { }
            String fl = line;
            ui.post(() -> { boardLine = fl; if (!isFinishing() && stats != null) show(); });
        }).start();
    }

    private void flushAsync() {
        Context app = getApplicationContext();
        new Thread(() -> Race.flush(app)).start();
    }

    @Override protected void onResume() { super.onResume(); ui.postDelayed(flusher, 60_000); }

    @Override protected void onPause() {
        super.onPause();
        ui.removeCallbacks(flusher);
        flushAsync();
    }
}
