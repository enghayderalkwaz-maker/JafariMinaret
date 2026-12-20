package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Locale;

import iq.jafari.mathana.core.Hijri;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Planner;
import iq.jafari.mathana.core.PrayerCalc;

/**
 * شاشة الجامع: تُعرض على تلفاز (بكيبل HDMI أو جهاز أندرويد TV أو بوكس) وتبقى مضاءة.
 * ساعة كبيرة، وعدّ تنازلي للأذان ثم للإقامة، ومواقيت اليوم مع الإقامة، وآية، وشريط إعلانات.
 */
public class MosqueTvActivity extends Activity {
    // مفاتيح الإعدادات
    static final String K_NAME = "mosqueName", K_ANNOUNCE = "announce", K_IQAMA = "iqama", K_AUTO = "tvAutoStart";

    // ---------------------------------------------------------------- وضع جهاز الجامع
    static boolean autoOn(Context c) { return Store.state(c).getBoolean(K_AUTO, false); }

    /** هل شاشة الجامع هي الواجهة الرئيسية للجهاز (تظهر وحدها عند التشغيل وعند زر الرئيسية) */
    static boolean homeOn(Context c) {
        return c.getPackageManager().getComponentEnabledSetting(new android.content.ComponentName(c, "iq.jafari.mathana.MosqueHome"))
                == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
    }

    static void setHome(Context c, boolean on) {
        c.getPackageManager().setComponentEnabledSetting(new android.content.ComponentName(c, "iq.jafari.mathana.MosqueHome"),
                on ? android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED : android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                android.content.pm.PackageManager.DONT_KILL_APP);
    }

    /** يُستدعى بعد تشغيل الجهاز: يفتح شاشة الجامع إن كان الوضع مفعّلاً والإذن ممنوحاً */
    static void autoStart(Context c) {
        if (!autoOn(c)) return;
        if (android.os.Build.VERSION.SDK_INT >= 29 && !android.provider.Settings.canDrawOverlays(c)) return;
        try {
            c.startActivity(new android.content.Intent(c, MosqueTvActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP));
        } catch (Exception ignored) { }
    }

    /** تفعيل التشغيل التلقائي: يحتاج إذن «الظهور فوق التطبيقات» في أندرويد 10 فما فوق */
    static void enableAuto(Activity a, Runnable done) {
        Store.state(a).edit().putBoolean(K_AUTO, true).apply();
        if (android.os.Build.VERSION.SDK_INT >= 29 && !android.provider.Settings.canDrawOverlays(a)) {
            new AlertDialog.Builder(a).setTitle("إذن مطلوب")
                    .setMessage("ليفتح التطبيق شاشة الجامع وحده بعد تشغيل الجهاز، يحتاج أندرويد إذن «الظهور فوق التطبيقات الأخرى».\n\n"
                            + "في الصفحة التالية اختر «المئذنة الجعفرية» وفعّل الإذن، ثم ارجع.\n\n"
                            + "إن لم تجد هذه الصفحة في جهاز التلفاز، فاستعمل بدلها خيار «جعل شاشة الجامع الواجهة الرئيسية».")
                    .setPositiveButton("فتح الإعدادات", (d, w) -> {
                        try {
                            a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    android.net.Uri.parse("package:" + a.getPackageName())));
                        } catch (Exception e) {
                            Ui.info(a, "تعذّر فتح الإعدادات", "هذا الجهاز لا يعرض صفحة الإذن. استعمل خيار «جعل شاشة الجامع الواجهة الرئيسية».");
                        }
                        if (done != null) done.run();
                    })
                    .setNegativeButton("لاحقاً", (d, w) -> { if (done != null) done.run(); }).show();
        } else if (done != null) done.run();
    }
    static final int[] PRAYERS = {PrayerCalc.FAJR, PrayerCalc.DHUHR, PrayerCalc.ASR, PrayerCalc.MAGHRIB, PrayerCalc.ISHA};
    static final int[] COLS = {PrayerCalc.FAJR, PrayerCalc.SUNRISE, PrayerCalc.DHUHR, PrayerCalc.ASR, PrayerCalc.MAGHRIB, PrayerCalc.ISHA};
    /** مدة عرض «الصلاة قائمة» بعد الإقامة */
    static final long PRAYING_MS = 10 * 60_000L;
    static final String AYAH = "﴿إِنَّ الصَّلَاةَ كَانَتْ عَلَى الْمُؤْمِنِينَ كِتَابًا مَوْقُوتًا﴾", AYAH_REF = "سورة النساء · ١٠٣";

    private static final int GOLD = Color.parseColor("#E9C46A"), GOLD_L = Color.parseColor("#F3DC9A"), CREAM = Color.parseColor("#F4EBD3");

    private final Handler h = new Handler(Looper.getMainLooper());
    private float s = 1f; // معامل التكبير حسب عرض الشاشة (التصميم على عرض 1280)
    private TextView name, place, hijri, greg, clock, ampm, cdLabel, cdValue, cdSub, ticker, ayahTv, refTv;
    private long lastRot = -1;
    private View tickerBar;
    private final TextView[] colName = new TextView[6], colTime = new TextView[6], colIq = new TextView[6];
    private final LinearLayout[] col = new LinearLayout[6];
    private LocalDate rendered;

    private final Runnable tick = new Runnable() {
        @Override public void run() { update(); h.postDelayed(this, 1000); }
    };

    // ---------------------------------------------------------------- الإعدادات المحفوظة
    static int iqama(Context c, int prayer) {
        int def;
        switch (prayer) {
            case PrayerCalc.FAJR: def = 15; break;
            case PrayerCalc.DHUHR: case PrayerCalc.MAGHRIB: def = 10; break;
            default: def = 0; // العصر والعشاء: جمعاً
        }
        return Store.state(c).getInt(K_IQAMA + prayer, def);
    }

    static String mosqueName(Context c) { return Store.state(c).getString(K_NAME, ""); }
    static String announce(Context c) { return Store.state(c).getString(K_ANNOUNCE, ""); }

    /** نافذة إعداد شاشة الجامع: الاسم، الإعلان، ودقائق الإقامة لكل صلاة */
    static void settings(Activity a, Runnable done) {
        SharedPreferences sp = Store.state(a);
        String nm = mosqueName(a), an = announce(a);
        final int X = 4; // أول بند للإقامة
        String[] items = new String[X + PRAYERS.length];
        items[0] = "اسم الجامع: " + (nm.isEmpty() ? "(لم يُحدَّد)" : nm);
        items[1] = "نص الإعلان: " + (an.isEmpty() ? "(لا يوجد)" : an);
        items[2] = "فتح الشاشة تلقائياً بعد تشغيل الجهاز: " + (autoOn(a) ? "✓ مفعّل" : "معطّل");
        items[3] = "جعل شاشة الجامع الواجهة الرئيسية للجهاز: " + (homeOn(a) ? "✓ مفعّل" : "معطّل");
        for (int i = 0; i < PRAYERS.length; i++) {
            int m = iqama(a, PRAYERS[i]);
            items[X + i] = "إقامة " + PrayerCalc.NAMES[PRAYERS[i]] + ": " + (m > 0 ? "بعد الأذان بـ " + m + " دقيقة" : "بلا إقامة منفصلة (جمعاً)");
        }
        new AlertDialog.Builder(a).setTitle("إعداد شاشة الجامع والإقامة")
                .setItems(items, (d, w) -> {
                    Runnable again = () -> settings(a, done);
                    if (w == 0) Ui.input(a, "اسم الجامع أو الحسينية", nm, false, v -> { sp.edit().putString(K_NAME, v).apply(); again.run(); });
                    else if (w == 1) Ui.input(a, "نص الإعلان (يتحرك أسفل الشاشة) — اتركه فارغاً لإخفاء الشريط", an, false,
                            v -> { sp.edit().putString(K_ANNOUNCE, v).apply(); again.run(); });
                    else if (w == 2) {
                        if (autoOn(a)) { sp.edit().putBoolean(K_AUTO, false).apply(); again.run(); }
                        else enableAuto(a, again);
                    } else if (w == 3) {
                        if (homeOn(a)) { setHome(a, false); again.run(); }
                        else {
                            new AlertDialog.Builder(a).setTitle("الواجهة الرئيسية")
                                    .setMessage("بعد التفعيل اضغط زر «الرئيسية» (Home)، واختر «شاشة الجامع» ثم «دائماً».\n\n"
                                            + "عندها تظهر شاشة الجامع وحدها كلما شُغّل الجهاز أو ضُغط زر الرئيسية، وهذا أنسب لصناديق التلفاز وجهاز الجامع المخصص.\n\n"
                                            + "للخروج إلى تطبيقات الجهاز: من قائمة الشاشة اختر «إعدادات الجهاز» أو أطفئ هذا الخيار.")
                                    .setPositiveButton("تفعيل", (dd, ww) -> {
                                        setHome(a, true);
                                        try { a.startActivity(new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)); }
                                        catch (Exception ignored) { }
                                    })
                                    .setNegativeButton("إلغاء", (dd, ww) -> again.run()).show();
                        }
                    } else {
                        int k = PRAYERS[w - X];
                        Ui.input(a, "دقائق الإقامة بعد أذان " + PrayerCalc.NAMES[k] + " (0 = بلا إقامة منفصلة)", String.valueOf(iqama(a, k)), true, v -> {
                            try {
                                int m = Math.max(0, Math.min(90, (int) Math.round(Double.parseDouble(v))));
                                sp.edit().putInt(K_IQAMA + k, m).apply();
                            } catch (Exception ignored) { }
                            again.run();
                        });
                    }
                })
                .setPositiveButton("تم", (d, w) -> { if (done != null) done.run(); })
                .show();
    }

    // ---------------------------------------------------------------- البناء
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        build();
    }

    private void build() {
        int w = Math.max(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
        s = w / 1280f;

        FrameLayout root = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#145C3A"), Color.parseColor("#0B3324"), Color.parseColor("#06180F")});
        root.setBackground(bg);
        root.setFocusable(true);
        root.setClickable(true);
        root.setOnClickListener(v -> menu());

        LinearLayout v = Ui.vbox(this);
        v.setPadding(px(48), px(30), px(48), 0);
        root.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // الشريط العلوي: اسم الجامع يميناً، والتاريخ يساراً
        LinearLayout top = Ui.hbox(this);
        LinearLayout r1 = Ui.vbox(this);
        name = tv("", 34, true, GOLD_L, true);
        place = tv("", 16, false, CREAM, false);
        place.setAlpha(.8f);
        r1.addView(name); r1.addView(place);
        top.addView(r1, Ui.weight(1));
        LinearLayout l1 = Ui.vbox(this);
        l1.setGravity(Gravity.END);
        hijri = tv("", 30, true, Color.WHITE, true);
        greg = tv("", 16, false, CREAM, false);
        greg.setAlpha(.8f);
        hijri.setGravity(Gravity.END); greg.setGravity(Gravity.END);
        l1.addView(hijri); l1.addView(greg);
        top.addView(l1, Ui.weight(1));
        v.addView(top);

        // الوسط: الساعة والآية يميناً، والعدّ التنازلي يساراً
        LinearLayout mid = Ui.hbox(this);
        LinearLayout clockBox = Ui.vbox(this);
        LinearLayout clockRow = Ui.hbox(this);
        clock = tv("", 148, true, Color.WHITE, false);
        clock.setIncludeFontPadding(false);
        ampm = tv("", 52, true, GOLD, false);
        clockRow.addView(clock);
        clockRow.addView(ampm);
        clockBox.addView(clockRow);
        ayahTv = tv(AYAH, 30, false, GOLD_L, true);
        clockBox.addView(ayahTv);
        refTv = tv(AYAH_REF, 15, false, CREAM, false);
        refTv.setAlpha(.75f);
        clockBox.addView(refTv);
        mid.addView(clockBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f));
        View gap = new View(this);
        mid.addView(gap, new LinearLayout.LayoutParams(px(36), 1));
        LinearLayout cd = Ui.vbox(this);
        cd.setGravity(Gravity.CENTER);
        GradientDrawable cdBg = new GradientDrawable();
        cdBg.setColor(Color.argb(26, 233, 196, 106));
        cdBg.setStroke(Math.max(1, px(1)), Color.argb(115, 233, 196, 106));
        cdBg.setCornerRadius(px(28));
        cd.setBackground(cdBg);
        cd.setPadding(px(28), px(24), px(28), px(24));
        cdLabel = tv("", 22, false, GOLD_L, false);
        cdValue = tv("", 96, true, Color.WHITE, false);
        cdValue.setIncludeFontPadding(false);
        cdSub = tv("", 18, false, CREAM, false);
        for (TextView t : new TextView[]{cdLabel, cdValue, cdSub}) { t.setGravity(Gravity.CENTER); cd.addView(t); }
        mid.addView(cd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams midLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        mid.setGravity(Gravity.CENTER_VERTICAL);
        v.addView(mid, midLp);

        // أعمدة المواقيت
        LinearLayout cols = Ui.hbox(this);
        for (int i = 0; i < 6; i++) {
            LinearLayout c = Ui.vbox(this);
            c.setGravity(Gravity.CENTER);
            c.setPadding(px(6), px(12), px(6), px(12));
            colName[i] = tv(PrayerCalc.NAMES[COLS[i]], 22, true, CREAM, false);
            colTime[i] = tv("", 38, true, CREAM, false);
            colIq[i] = tv("", 15, false, CREAM, false);
            for (TextView t : new TextView[]{colName[i], colTime[i], colIq[i]}) { t.setGravity(Gravity.CENTER); t.setSingleLine(true); c.addView(t); }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            lp.setMargins(px(6), 0, px(6), 0);
            cols.addView(c, lp);
            col[i] = c;
        }
        LinearLayout.LayoutParams colsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        colsLp.setMargins(0, 0, 0, px(18));
        v.addView(cols, colsLp);

        // شريط الإعلان
        LinearLayout bar = Ui.hbox(this);
        bar.setBackgroundColor(GOLD);
        bar.setPadding(px(48), 0, px(48), 0);
        TextView chip = tv("إعلان", 18, true, GOLD_L, false);
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setColor(Color.parseColor("#0F5132"));
        chipBg.setCornerRadius(px(10));
        chip.setBackground(chipBg);
        chip.setPadding(px(16), px(4), px(16), px(4));
        bar.addView(chip);
        ticker = tv("", 21, true, Color.parseColor("#1F2A1E"), false);
        ticker.setSingleLine(true);
        ticker.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        ticker.setMarqueeRepeatLimit(-1);
        ticker.setHorizontallyScrolling(true);
        ticker.setSelected(true);
        ticker.setPadding(px(18), 0, 0, 0);
        bar.addView(ticker, Ui.weight(1));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(58));
        barLp.setMargins(-px(48), 0, -px(48), 0);
        v.addView(bar, barLp);
        tickerBar = bar;

        setContentView(root);
        rendered = null;
    }

    private int px(float designPx) { return Math.round(designPx * s); }

    private TextView tv(String t, float designPx, boolean bold, int color, boolean serif) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, designPx * s);
        v.setTextColor(color);
        v.setTypeface(serif ? Typeface.create(Typeface.SERIF, bold ? Typeface.BOLD : Typeface.NORMAL) : (bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT));
        v.setTextDirection(View.TEXT_DIRECTION_RTL);
        return v;
    }

    // ---------------------------------------------------------------- التحديث كل ثانية
    private void update() {
        Config c = Store.get(this);
        Planner pl = Store.planner(this);
        LocalDate today = LocalDate.now();
        int[] tm = pl.dayTimes(today);
        long now = System.currentTimeMillis();

        if (!today.equals(rendered)) {
            rendered = today;
            String nm = mosqueName(this);
            name.setText(nm.isEmpty() ? "المئذنة الجعفرية" : nm);
            place.setText(c.city + " · بالمواقيت الجعفرية");
            Hijri.HDate hd = pl.hijri().of(today);
            hijri.setText(ar(hd.toString()));
            greg.setText(ar(Ui.gdate(today)));
            String an = announce(this);
            tickerBar.setVisibility(an.isEmpty() ? View.GONE : View.VISIBLE);
            ticker.setText(an);
            ticker.setSelected(true);
            for (int i = 0; i < 6; i++) {
                int k = COLS[i];
                colTime[i].setText(ar(Ui.hm(tm[k], c.use24h).replace(" ص", "").replace(" م", "")));
                colIq[i].setText(iqamaLine(k, tm[k], c.use24h));
            }
        }

        // كل عشر ثوانٍ: النعي (بالتناوب مع الآية) ونسبة الختمة
        long slot = now / 10_000L;
        if (slot != lastRot) {
            lastRot = slot;
            java.util.List<Naei> ns = Naei.forTv(this, today);
            KhatmaActivity.K kh = KhatmaActivity.load(this);
            String mk = KhatmaActivity.monthKey(this);
            String myMosque = MosqueNews.myCode(this);
            if (!myMosque.isEmpty() && now - onlineAt > 60_000L && !onlineBusy) {
                // ختمة الجامع المشتركة: تُجلب كل دقيقة
                onlineBusy = true;
                android.content.Context app = getApplicationContext();
                new Thread(() -> {
                    try { onlineSt = GlobalKhatmaActivity.load(app, MosqueKhatmaActivity.path(myMosque)); onlineAt = System.currentTimeMillis(); }
                    catch (Exception ignored) { onlineAt = System.currentTimeMillis() - 30_000L; }
                    onlineBusy = false;
                }).start();
            }
            GlobalKhatmaActivity.State on = myMosque.isEmpty() ? null : onlineSt;
            boolean khSlide = on != null || kh.done() + kh.taken() > 0 || kh.monthCompleted(mk) > 0 || !kh.deds.isEmpty();
            int slides = ns.size() + 1 + (khSlide ? 1 : 0);
            int phase = (int) (slot % slides);
            if (khSlide && phase == ns.size() + 1 && on != null) {
                onlineSlide(on, mk);
            } else if (khSlide && phase == ns.size() + 1) {
                // شريحة ختمة الجامع: رقمها وإنجازها وعدد المكتمل والإهداء بالتسلسل
                StringBuilder b = new StringBuilder("📖 ختمة الجامع رقم " + ar(String.valueOf(kh.number(mk)))
                        + " — أُنجز " + ar(String.valueOf(kh.done())) + " من ٣٠"
                        + (kh.monthCompleted(mk) > 0 ? "\nختمات شهر " + KhatmaActivity.monthTitle(mk).replace(" هـ", "").replaceAll(" [٠-٩]+$", "")
                            + " المكتملة: " + ar(String.valueOf(kh.monthCompleted(mk))) : "")
                        + "\nيُهدى ثوابها إلى:\n");
                int shown = Math.min(kh.deds.size(), 8);
                for (int i = 0; i < shown; i++) b.append(ar(String.valueOf(i + 1))).append("- ").append(kh.deds.get(i)).append('\n');
                if (kh.deds.size() > shown) b.append("وغيرهم رحمهم الله\n");
                b.append(kh.deds.isEmpty() ? KhatmaActivity.GENERAL.substring(KhatmaActivity.GENERAL.indexOf(' ') + 1) : KhatmaActivity.GENERAL);
                ayahTv.setText(b.toString());
                int lines = 3 + shown + 1;
                ayahTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, (lines <= 6 ? 24 : lines <= 9 ? 20 : 17) * s);
                refTv.setText("رحم الله من قرأ سورة الفاتحة");
            } else if (ns.isEmpty() || phase >= ns.size()) {
                ayahTv.setText(AYAH);
                ayahTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, 30 * s);
                refTv.setText(AYAH_REF);
            } else {
                Naei n = ns.get(phase);
                ayahTv.setText("﴿إِنَّا لِلَّهِ وَإِنَّا إِلَيْهِ رَاجِعُونَ﴾\n" + ar(n.tvText()));
                ayahTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, 26 * s);
                refTv.setText("رحم الله من قرأ سورة الفاتحة");
            }
            KhatmaActivity.K k = KhatmaActivity.load(this);
            String radio = QuranRadioActivity.tvLine(this);
            if (on != null) place.setText(c.city + " · بالمواقيت الجعفرية · ختمة الجامع: " + ar(String.valueOf(on.done())) + " من ٣٠"
                    + " · ختمات الشهر: " + ar(String.valueOf(on.month(mk))) + " · مجموع الختمات: " + ar(String.valueOf(on.count))
                    + (radio.isEmpty() ? "" : " · " + ar(radio)));
            else place.setText(c.city + " · بالمواقيت الجعفرية" + (k.done() + k.taken() > 0
                    ? " · ختمة الجامع: " + ar(String.valueOf(k.done())) + " من ٣٠" : "")
                    + (k.monthCompleted(KhatmaActivity.monthKey(this)) > 0 ? " · ختمات الشهر: " + ar(String.valueOf(k.monthCompleted(KhatmaActivity.monthKey(this)))) : "")
                    + (radio.isEmpty() ? "" : " · " + ar(radio)));
        }

        LocalTime lt = LocalTime.now();
        String hm = Ui.hm(lt.getHour() * 60 + lt.getMinute(), c.use24h);
        if (c.use24h) { clock.setText(ar(hm)); ampm.setText(""); }
        else { clock.setText(ar(hm.substring(0, hm.length() - 2))); ampm.setText(hm.substring(hm.length() - 1)); }

        // الحالة: أذان قادم، أو إقامة قادمة، أو الصلاة قائمة
        String label = "", value = "", sub = "";
        int highlight = -1;
        boolean found = false;
        for (int day = 0; day < 2 && !found; day++) {
            LocalDate d = today.plusDays(day);
            int[] t = pl.dayTimes(d);
            for (int k : PRAYERS) {
                long adhan = pl.at(d, t[k]);
                int m = iqama(this, k);
                long iq = adhan + m * 60_000L;
                long end = (m > 0 ? iq : adhan) + PRAYING_MS;
                if (now < adhan) {
                    label = "أذان " + PrayerCalc.NAMES[k] + " بعد";
                    value = countdown(adhan - now);
                    sub = c.adhanOn[k] ? "يُرفع الأذان تلقائياً من المئذنة" : "";
                } else if (m > 0 && now < iq) {
                    label = "إقامة صلاة " + PrayerCalc.NAMES[k] + " بعد";
                    value = countdown(iq - now);
                    sub = "استووا وأقيموا صفوفكم";
                } else if (now < end) {
                    label = "صلاة " + PrayerCalc.NAMES[k];
                    value = m > 0 ? "قائمة" : "حان وقتها";
                    sub = "تقبّل الله أعمالكم";
                } else continue;
                highlight = indexOfCol(k);
                found = true;
                break;
            }
        }
        cdLabel.setText(label);
        cdValue.setText(ar(value));
        cdSub.setText(sub);
        cdSub.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE);
        for (int i = 0; i < 6; i++) {
            boolean on = i == highlight;
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(px(20));
            g.setColor(on ? GOLD : Color.argb(15, 255, 255, 255));
            g.setStroke(Math.max(1, px(1)), on ? GOLD : Color.argb(31, 255, 255, 255));
            col[i].setBackground(g);
            int fg = on ? Color.parseColor("#13261C") : CREAM;
            colName[i].setTextColor(fg); colTime[i].setTextColor(fg); colIq[i].setTextColor(fg);
        }
    }

    private String iqamaLine(int k, int adhanMin, boolean h24) {
        if (k == PrayerCalc.SUNRISE) return "لا أذان";
        int m = iqama(this, k);
        if (m > 0) return "الإقامة " + ar(Ui.hm(adhanMin + m, h24).replace(" ص", "").replace(" م", ""));
        if (k == PrayerCalc.ASR) return "جمعاً مع الظهر";
        if (k == PrayerCalc.ISHA) return "جمعاً مع المغرب";
        return "—";
    }

    private static int indexOfCol(int k) {
        for (int i = 0; i < COLS.length; i++) if (COLS[i] == k) return i;
        return -1;
    }

    private static String countdown(long ms) {
        long sec = Math.max(0, ms / 1000);
        long hh = sec / 3600, mm = (sec / 60) % 60, ss = sec % 60;
        return hh > 0 ? String.format(Locale.US, "%d:%02d:%02d", hh, mm, ss) : String.format(Locale.US, "%02d:%02d", mm, ss);
    }

    /** الأرقام الهندية المستعملة في العراق */
    static String ar(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) b.append(ch >= '0' && ch <= '9' ? (char) ('٠' + (ch - '0')) : ch);
        return b.toString();
    }

    private void menu() {
        new AlertDialog.Builder(this).setTitle("شاشة الجامع")
                .setItems(new String[]{"الإعدادات (الاسم، الإعلان، الإقامة، التشغيل التلقائي)", "طرق ربط الشاشة بالتلفاز",
                        "فتح التطبيق الكامل", "إعدادات الجهاز (الواي فاي، الصوت…)", "خروج من شاشة الجامع"}, (d, w) -> {
                    if (w == 0) settings(this, () -> { rendered = null; lastRot = -1; update(); });
                    else if (w == 1) startActivity(new android.content.Intent(this, TvGuideActivity.class));
                    else if (w == 2) startActivity(new android.content.Intent(this, MainActivity.class));
                    else if (w == 3) { try { startActivity(new android.content.Intent(android.provider.Settings.ACTION_SETTINGS)); } catch (Exception ignored) { } }
                    else if (homeOn(this)) Ui.info(this, "شاشة الجامع هي الواجهة الرئيسية", "لإيقاف ذلك: الإعدادات ← «جعل شاشة الجامع الواجهة الرئيسية للجهاز».");
                    else finish();
                }).setNegativeButton("رجوع", null).show();
    }

    @Override public void onBackPressed() {
        if (homeOn(this)) { menu(); return; }   // الواجهة الرئيسية لا تُغلق بزر الرجوع
        super.onBackPressed();
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        // زر الوسط أو الإدخال في جهاز التحكم بالتلفاز يفتح القائمة
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_MENU) { menu(); return true; }
        return super.onKeyDown(code, e);
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) hideBars();
    }

    @SuppressWarnings("deprecation")
    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    @Override protected void onResume() { super.onResume(); rendered = null; lastRot = -1; h.post(tick); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

    // ---------------------------------------------------------------- ختمة الجامع المشتركة على الشاشة
    private volatile GlobalKhatmaActivity.State onlineSt;
    private volatile long onlineAt;
    private volatile boolean onlineBusy;

    /** شريحة الختمة: جدول الأجزاء (المكتمل يضيء)، والعدّادان، والإهداء أو إعلان الختمة المكتملة */
    private void onlineSlide(GlobalKhatmaActivity.State on, String mk) {
        String mName = KhatmaActivity.monthTitle(mk).replace(" هـ", "").replaceAll(" [٠-٩]+$", "");
        java.util.List<String> deds = MosqueKhatmaActivity.deds(on);
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder();
        int jc = MosqueKhatmaActivity.justCompleted(this, on);
        if (jc > 0) {
            b.append("✦ تمّت بحمد الله الختمة رقم ").append(ar(String.valueOf(jc))).append(" ✦\nوأُهدي ثوابها إلى ")
                    .append(MosqueKhatmaActivity.dedicationText(deds, false)).append("\n");
        } else {
            b.append("📖 ختمة الجامع رقم ").append(ar(String.valueOf(on.month(mk) + 1))).append(" لشهر ").append(mName).append("\n");
            int gold = Color.parseColor("#E8B923"), gray = Color.parseColor("#8A8A8A");
            for (int i = 0; i < 30; i++) {
                int st0 = b.length();
                b.append(ar(String.valueOf(i + 1)));
                int en = b.length();
                if (on.s[i] == 2) {
                    b.setSpan(new android.text.style.ForegroundColorSpan(gold), st0, en, 0);
                    b.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), st0, en, 0);
                    b.setSpan(new android.text.style.BackgroundColorSpan(Color.parseColor("#33E8B923")), st0, en, 0);
                } else if (on.s[i] == 1) b.setSpan(new android.text.style.ForegroundColorSpan(gray), st0, en, 0);
                b.append(i % 10 == 9 ? "\n" : "   ");
            }
            int shown = Math.min(deds.size(), 4);
            b.append("يُهدى ثوابها إلى: ");
            for (int i = 0; i < shown; i++) b.append(i > 0 ? "، " : "").append(deds.get(i));
            if (deds.size() > shown) b.append(" وغيرهم");
            b.append(shown > 0 ? "، " : "").append(shown > 0 ? KhatmaActivity.GENERAL : KhatmaActivity.GENERAL.substring(KhatmaActivity.GENERAL.indexOf(' ') + 1));
        }
        ayahTv.setText(b);
        ayahTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, (jc > 0 ? 24 : 19) * s);
        refTv.setText("ختمات شهر " + mName + ": " + ar(String.valueOf(on.month(mk))) + "   ·   مجموع ختمات الجامع: " + ar(String.valueOf(on.count))
                + "   ·   الذهبي = مكتمل، الرمادي = غير متاح");
    }
}
