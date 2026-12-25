package iq.jafari.mathana;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.Iterator;

/**
 * (للمشرف فقط) حالة الخادم: عدد الجوامع والشاشات، وحجم البيانات، وتقدير الاستهلاك الشهري
 * مقارنة بحدود خطة Firebase المجانية (Spark)، وهل يلزم الانتقال إلى الخطة المدفوعة (Blaze).
 */
public class AdminStatsActivity extends BaseScreen {
    // حدود الخطة المجانية لقاعدة Realtime Database
    static final double FREE_STORAGE_MB = 1024, FREE_DOWNLOAD_MB = 10 * 1024;
    static final int FREE_CONNECTIONS = 100;
    /** تقدير ما يُحسب لكل طلب صغير مع رؤوس الاتصال والتشفير */
    static final double REQ_KB = 1.5;
    /** طلبات «يُقرأ الآن» لكل شاشة يومياً (كل دقيقة نهاراً وكل ٥ دقائق ليلاً تقريباً) وطلبات بيانات الشاشة (كل ١٠ دقائق) */
    static final int LIVE_PER_DAY = 1100, TV_PER_DAY = 144;

    private volatile JSONObject res;
    private volatile String err;
    private boolean loading;

    @Override String screenTitle() { return "حالة الخادم والاستهلاك"; }

    @Override void render() {
        if (!Admin.loggedIn(this)) {
            box.addView(Ui.text(this, "هذه الصفحة للمشرف فقط. سجّل دخول المشرف من «الختمة الجماعية» أولاً.", 15, false, Ui.INK));
            return;
        }
        if (res == null && err == null) {
            box.addView(Ui.text(this, "جارٍ جمع البيانات من الخادم…", 15, false, Ui.MUTED));
            if (!loading) load();
            return;
        }
        if (err != null) {
            box.addView(Ui.text(this, "تعذّر جمع البيانات: " + err, 15, false, Ui.RED));
            box.addView(Ui.primary(this, "إعادة المحاولة", v -> { err = null; refresh(); }));
            return;
        }
        int mosques = res.optInt("mosques"), screens = res.optInt("screens"), live = res.optInt("live"), race = res.optInt("race");
        double storeMb = res.optDouble("bytes") / (1024.0 * 1024.0), tvAvgKb = res.optDouble("tvAvg") / 1024.0;
        double perScreenMb = 30 * (LIVE_PER_DAY * REQ_KB + TV_PER_DAY * (tvAvgKb + REQ_KB)) / 1024.0;
        double phonesMb = 30 * mosques * 96 * REQ_KB / 1024.0;   // تقدير متابعات المصلين للإعلانات
        double downMb = screens * perScreenMb + phonesMb;
        double pctDown = downMb / FREE_DOWNLOAD_MB * 100, pctStore = storeMb / FREE_STORAGE_MB * 100;
        int on = res.optInt("on", -1), onLimit = res.optInt("onLimit", FREE_CONNECTIONS);
        double pctConn = on < 0 || onLimit <= 0 ? 0 : on * 100.0 / onLimit;
        double worst = Math.max(Math.max(pctDown, pctStore), pctConn);
        int capacity = perScreenMb > 0 ? (int) Math.floor((FREE_DOWNLOAD_MB - phonesMb) / perScreenMb) : 0;

        // الخلاصة
        LinearLayout v = Ui.card(this);
        String verdict, why;
        int col;
        if (worst < 50) {
            verdict = "✅ الخطة المجانية كافية"; col = Ui.GREEN;
            why = "الاستهلاك المقدّر أقل من نصف الحد المجاني. لا حاجة إلى الخطة المدفوعة الآن.";
        } else if (worst < 80) {
            verdict = "⚠️ اقترب من حد الخطة المجانية"; col = Color.parseColor("#B8860B");
            why = "راقب الاستهلاك شهرياً، واستعدّ للانتقال إلى خطة Blaze (الدفع حسب الاستخدام) إذا استمر النمو.";
        } else {
            verdict = "⛔ يُستحسن الانتقال إلى الخطة المدفوعة"; col = Ui.RED;
            why = "الاستهلاك المقدّر قريب من الحد المجاني أو يتجاوزه. إذا تجاوزه توقفت القاعدة عن الخدمة حتى بداية الشهر التالي. "
                    + "خطة Blaze تحتسب الزيادة فقط (قرابة دولار واحد لكل ١ غيغابايت تنزيل إضافي).";
        }
        v.addView(Ui.text(this, verdict, 20, true, col));
        TextView w = Ui.text(this, why, 14, false, Ui.INK);
        w.setLineSpacing(0, 1.2f);
        v.addView(w);
        box.addView(v);

        // الأرقام
        box.addView(HomeUi.sectionTitle(this, "الأرقام الحالية"));
        LinearLayout g = Ui.hbox(this);
        g.addView(stat(HomeUi.ar(String.valueOf(mosques)), "جامع مسجّل"), Ui.weight(1));
        g.addView(stat(HomeUi.ar(String.valueOf(screens)), "شاشة مفعّلة"), Ui.weight(1));
        g.addView(stat(HomeUi.ar(String.valueOf(race)), "في سباق الخير"), Ui.weight(1));
        box.addView(g);
        TextView lv = Ui.text(this, "يُقرأ الآن على الشاشات: " + HomeUi.ar(String.valueOf(live)) + " جامع", 13, false, Ui.MUTED);
        lv.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), 0, 0);
        box.addView(lv);

        // مقارنة بالحدود
        box.addView(HomeUi.sectionTitle(this, "مقارنة بحدود الخطة المجانية"));
        LinearLayout lim = Ui.card(this);
        bar(lim, "التخزين", mb(storeMb) + " من ١ غيغابايت", pctStore);
        bar(lim, "التنزيل الشهري (تقدير)", mb(downMb) + " من ١٠ غيغابايت", pctDown);
        if (on >= 0) {
            bar(lim, "الشاشات العاملة الآن", HomeUi.ar(String.valueOf(on)) + " من " + HomeUi.ar(String.valueOf(onLimit)), pctConn);
            lim.addView(Ui.text(this, "كل شاشة تعمل بالتحديث الفوري تشغل اتصالاً واحداً، والخطة المجانية تسمح بـ"
                    + HomeUi.ar(String.valueOf(onLimit)) + " اتصال متزامن. الفورية الآن: " + HomeUi.ar(String.valueOf(res.optInt("onLive")))
                    + ". إن زادت الشاشات على الحد تعمل الزائدة بالتحديث كل دقيقة ولا تتوقف.", 13, false, Ui.MUTED));
            if (pctConn >= 80) lim.addView(Ui.text(this, "المطلوب: من Firebase Console اضغط «Upgrade» واختر خطة Blaze، ثم ضع تنبيه ميزانية بمبلغ صغير.", 13, true, Ui.RED));
        } else {
            lim.addView(Ui.text(this, "الشاشات العاملة الآن: يظهر عددها خلال ربع ساعة من نشر التحديث.", 13, false, Ui.MUTED));
        }
        box.addView(lim);

        // السعة
        box.addView(HomeUi.sectionTitle(this, "السعة المتوقعة"));
        LinearLayout cap = Ui.card(this);
        cap.addView(Ui.text(this, "كل شاشة تستهلك نحو " + mb(perScreenMb) + " شهرياً، فتكفي الخطة المجانية لنحو "
                + HomeUi.ar(String.valueOf(Math.max(0, capacity))) + " شاشة تعمل طوال اليوم.", 15, false, Ui.INK));
        cap.addView(Ui.text(this, "التقدير تقريبي ويفترض أن كل الشاشات تعمل ٢٤ ساعة. الأرقام الدقيقة في لوحة Firebase.", 12, false, Ui.MUTED));
        box.addView(cap);

        box.addView(Ui.primary(this, "فتح الاستهلاك الدقيق في Firebase Console", vv -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://console.firebase.google.com/project/jafariminaret/database/usage"))); }
            catch (Exception ignored) { }
        }));
        box.addView(Ui.button(this, "تحديث", vv -> { res = null; refresh(); }));
    }


    private void load() {
        loading = true;
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            JSONObject o = new JSONObject();
            String e = null;
            try {
                String tok = Admin.token(app), db = Counter.db(app);
                o.put("mosques", count(db + "/mosques.json?shallow=true&auth=" + tok));
                o.put("live", count(db + "/tvlive.json?shallow=true&auth=" + tok));
                // حجم القاعدة: مجموع أحجام العقد العليا
                String top = Net.get(db + "/.json?shallow=true&auth=" + tok);
                JSONObject keys = new JSONObject(top);
                long bytes = 0, tvBytes = 0;
                Iterator<String> it = keys.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    String body = Net.get(db + "/" + k + ".json?auth=" + tok);
                    long n = body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                    bytes += n;
                    if (k.equals("tv")) {
                        tvBytes = n;
                        o.put("screens", body.trim().equals("null") ? 0 : new JSONObject(body).length());
                    }
                }
                o.put("bytes", bytes);
                int sc = o.optInt("screens");
                o.put("tvAvg", sc > 0 ? (double) tvBytes / sc : 0);
                try {
                    JSONObject bj = Race.fetchBoard();
                    Race.Board b = Race.board(bj, Race.mk(app));
                    o.put("race", b == null ? 0 : b.count);
                    int[] sc2 = AdminAlert.screens(bj);
                    if (sc2 != null) { o.put("on", sc2[0]); o.put("onLive", sc2[1]); o.put("onLimit", sc2[2]); }
                } catch (Exception ignored) { o.put("race", 0); }
            } catch (Exception ex) {
                e = "notadmin".equals(ex.getMessage()) ? "انتهت جلسة المشرف، سجّل الدخول مجدداً." : String.valueOf(ex.getMessage());
            }
            final String fe = e;
            runOnUiThread(() -> {
                loading = false;
                if (isFinishing()) return;
                if (fe != null) err = fe; else res = o;
                refresh();
            });
        }).start();
    }

    private static int count(String url) throws Exception {
        String s = Net.get(url).trim();
        return s.equals("null") || s.isEmpty() ? 0 : new JSONObject(s).length();
    }

    private static String mb(double m) {
        if (m >= 1024) return HomeUi.ar(String.format(java.util.Locale.US, "%.1f", m / 1024)) + " غيغابايت";
        if (m >= 1) return HomeUi.ar(String.format(java.util.Locale.US, "%.0f", m)) + " ميغابايت";
        return HomeUi.ar(String.format(java.util.Locale.US, "%.0f", m * 1024)) + " كيلوبايت";
    }

    private LinearLayout stat(String v, String k) {
        LinearLayout c = Ui.vbox(this);
        c.setGravity(Gravity.CENTER);
        c.setBackground(HomeUi.rounded(this, Ui.CARD, 16));
        c.setElevation(Ui.dp(this, 2));
        int p = Ui.dp(this, 10);
        c.setPadding(p, p, p, p);
        TextView a = Ui.text(this, v, 26, true, Ui.GREEN);
        a.setGravity(Gravity.CENTER);
        TextView b = Ui.text(this, k, 12, false, Ui.MUTED);
        b.setGravity(Gravity.CENTER);
        c.addView(a);
        c.addView(b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        c.setLayoutParams(lp);
        return c;
    }

    private void bar(LinearLayout card, String label, String value, double pct) {
        LinearLayout r = Ui.hbox(this);
        r.addView(Ui.text(this, label, 15, true, Ui.INK), Ui.weight(1));
        r.addView(Ui.text(this, value, 14, false, Ui.MUTED));
        card.addView(r);
        int col = pct < 50 ? Ui.GREEN : pct < 80 ? Color.parseColor("#B8860B") : Ui.RED;
        android.widget.ProgressBar pb = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(1000);
        pb.setProgress((int) Math.min(1000, Math.round(pct * 10)));
        pb.setProgressTintList(android.content.res.ColorStateList.valueOf(col));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 10));
        lp.setMargins(0, Ui.dp(this, 4), 0, Ui.dp(this, 2));
        card.addView(pb, lp);
        TextView t = Ui.text(this, HomeUi.ar(String.format(java.util.Locale.US, "%.1f", pct)) + "٪ من الحد", 12, false, col);
        t.setPadding(0, 0, 0, Ui.dp(this, 10));
        card.addView(t);
    }
}
