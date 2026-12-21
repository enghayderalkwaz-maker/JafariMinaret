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
    static final int[] COLS = {PrayerCalc.FAJR, PrayerCalc.SUNRISE, PrayerCalc.DHUHR, PrayerCalc.ASR, PrayerCalc.MAGHRIB, PrayerCalc.ISHA, PrayerCalc.MIDNIGHT};
    /** مدة عرض «الصلاة قائمة» بعد الإقامة */
    static final long PRAYING_MS = 10 * 60_000L;
    static final String AYAH = "﴿إِنَّ الصَّلَاةَ كَانَتْ عَلَى الْمُؤْمِنِينَ كِتَابًا مَوْقُوتًا﴾", AYAH_REF = "سورة النساء · ١٠٣";

    private static final int GOLD = Color.parseColor("#E9C46A"), GOLD_L = Color.parseColor("#F3DC9A"), CREAM = Color.parseColor("#F4EBD3");

    private final Handler h = new Handler(Looper.getMainLooper());
    private float s = 1f; // معامل التكبير حسب عرض الشاشة (التصميم على عرض 1280)
    private TextView name, place, hijri, greg, clock, ampm, cdLabel, cdValue, cdSub, ticker, ayahTv, refTv;
    private long lastRot = -1;
    private View tickerBar, midV, colsV;
    /** لوحة الختمة التي تحلّ محلّ الساعة والمواقيت عشر ثوانٍ */
    private LinearLayout khPanel, khGrid, khNames, khCounters;
    private TextView khTitle, khSub, khClock, khBanner, khDedTitle, khGeneral;
    private int khShown;
    private volatile boolean critical;
    private final TextView[] colName = new TextView[COLS.length], colTime = new TextView[COLS.length], colIq = new TextView[COLS.length];
    private final LinearLayout[] col = new LinearLayout[COLS.length];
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
        final int X = 5; // أول بند للإقامة
        String[] items = new String[X + PRAYERS.length];
        String lk = TvLink.linked(a);
        items[4] = "📡 الربط اللاسلكي بشاشة الجامع" + (lk.isEmpty() ? "" : " (هذا الجهاز مربوط بالجامع " + lk + ")");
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
                    } else if (w == 4) {
                        wireless(a, again);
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
                .setPositiveButton("تم", (d, w) -> {
                    // تُرسَل التعديلات للشاشات المربوطة إن كان الربط مفعّلاً
                    android.content.Context app = a.getApplicationContext();
                    new Thread(() -> TvLink.autoPublish(app)).start();
                    if (done != null) done.run();
                })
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
        // الآية/النعي محصورة في المساحة المتبقية تحت الساعة، ويصغر خطها تلقائياً حتى لا تنزل على أعمدة المواقيت
        ayahTv = tv(AYAH, 30, false, GOLD_L, true);
        ayahTv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        clockBox.addView(ayahTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        refTv = tv(AYAH_REF, 15, false, CREAM, false);
        refTv.setAlpha(.75f);
        refTv.setSingleLine(true);
        refTv.setEllipsize(TextUtils.TruncateAt.END);
        clockBox.addView(refTv);
        clockBox.setPadding(0, 0, 0, px(8));
        mid.addView(clockBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f));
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
        for (int i = 0; i < COLS.length; i++) {
            LinearLayout c = Ui.vbox(this);
            c.setGravity(Gravity.CENTER);
            c.setPadding(px(6), px(12), px(6), px(12));
            colName[i] = tv(PrayerCalc.NAMES[COLS[i]], 20, true, CREAM, false);
            colTime[i] = tv("", 34, true, CREAM, false);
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
        midV = mid; colsV = cols;
        buildKhatmaPanel(v, v.indexOfChild(mid));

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

    /** يضع نص الآية أو النعي ويصغّر الخط حتى يتسع في مكانه دون أن يتجاوزه */
    private void setAyah(CharSequence text, float designPx) {
        ayahTv.setText(text);
        ayahTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, designPx * s);
        ayahTv.post(() -> fitAyah(designPx * s));
    }

    private void fitAyah(float size) {
        int w = ayahTv.getWidth() - ayahTv.getPaddingLeft() - ayahTv.getPaddingRight();
        int h = ayahTv.getHeight() - ayahTv.getPaddingTop() - ayahTv.getPaddingBottom();
        if (w <= 0 || h <= 0) return;
        CharSequence t = ayahTv.getText();
        android.text.TextPaint tp = new android.text.TextPaint(ayahTv.getPaint());
        float min = 11 * s;
        while (true) {
            tp.setTextSize(size);
            android.text.StaticLayout sl = android.text.StaticLayout.Builder.obtain(t, 0, t.length(), tp, w)
                    .setIncludePad(ayahTv.getIncludeFontPadding())
                    .setLineSpacing(ayahTv.getLineSpacingExtra(), ayahTv.getLineSpacingMultiplier()).build();
            if (sl.getHeight() <= h || size <= min) break;
            size *= 0.92f;
        }
        ayahTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(min, size));
        // آخر احتياط: لا يتجاوز عدد الأسطر ما يسع
        int lines = Math.max(1, (int) (h / (ayahTv.getLineHeight() * 1f)));
        ayahTv.setMaxLines(lines);
        ayahTv.setEllipsize(TextUtils.TruncateAt.END);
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

    // ---------------------------------------------------------------- الربط اللاسلكي
    /** خيارات الربط: إرسال من هاتف المسؤول، أو ربط هذا الجهاز (أندرويد TV) برمز الجامع */
    static void wireless(Activity a, Runnable back) {
        String my = MosqueNews.myCode(a), lk = TvLink.linked(a);
        String[] it = {
                "📤 إرسال إعدادات ومواقيت جامعي إلى الشاشة (لمسؤول الجامع)",
                "🌐 رابط الشاشة لمتصفح التلفاز الذكي (سامسونج، LG…)",
                lk.isEmpty() ? "📺 ربط هذا الجهاز بشاشة جامع (أدخل رمز الجامع)" : "📺 إلغاء ربط هذا الجهاز بالجامع " + lk,
        };
        new AlertDialog.Builder(a).setTitle("الربط اللاسلكي")
                .setItems(it, (d, w) -> {
                    if (w == 0) {
                        if (my.isEmpty()) { Ui.info(a, "سجّل جامعك أولاً", "من «إعلانات الجامع» سجّل الجامع ليحصل على رمز من ٦ أرقام، ثم ارجع هنا."); return; }
                        android.content.Context app = a.getApplicationContext();
                        android.widget.Toast.makeText(a, "جارٍ الإرسال…", android.widget.Toast.LENGTH_SHORT).show();
                        new Thread(() -> {
                            String err = TvLink.publish(app);
                            a.runOnUiThread(() -> {
                                if (err != null) { Ui.info(a, "لم يتم الإرسال", err); return; }
                                new AlertDialog.Builder(a).setTitle("تم الإرسال ✓")
                                        .setMessage("رمز جامعك: " + my + "\n\n"
                                                + "• تلفاز ذكي (سامسونج، LG…): افتح متصفح التلفاز واكتب الرابط:\n" + TvLink.WEB + "\nثم أدخل الرمز " + my + "\n\n"
                                                + "• جهاز أندرويد TV أو بوكس: ثبّت التطبيق عليه، ومن إعدادات شاشة الجامع ← الربط اللاسلكي ← «ربط هذا الجهاز» أدخل الرمز " + my + "\n\n"
                                                + "بعدها كل تعديل تسويه هنا (الاسم، الإعلان، الإقامة، الختمة) يوصل للشاشة وحده خلال دقيقة، "
                                                + "والمواقيت تُرسل لـ ٤٥ يوماً وتتجدد تلقائياً.")
                                        .setPositiveButton("مشاركة الرابط", (dd, ww) -> {
                                            android.content.Intent sh = new android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                                    .putExtra(android.content.Intent.EXTRA_TEXT, "شاشة " + mosqueName(a) + ":\n" + TvLink.webLink(my));
                                            a.startActivity(android.content.Intent.createChooser(sh, "مشاركة رابط الشاشة"));
                                        })
                                        .setNegativeButton("تم", null).show();
                            });
                        }).start();
                    } else if (w == 1) {
                        String link = my.isEmpty() ? TvLink.WEB : TvLink.webLink(my);
                        new AlertDialog.Builder(a).setTitle("شاشة الجامع في متصفح التلفاز")
                                .setMessage("١. أرسل الإعدادات أولاً (الخيار الأول).\n"
                                        + "٢. في التلفاز افتح المتصفح (Internet في سامسونج، Web Browser في LG) واكتب:\n" + TvLink.WEB + "\n"
                                        + "٣. أدخل رمز الجامع" + (my.isEmpty() ? "" : " " + my) + " واضغط «عرض».\n"
                                        + "٤. احفظ الصفحة في المفضلة، واضغط زر ملء الشاشة.\n\n"
                                        + "يحتاج التلفاز إنترنت (واي فاي)، والهاتف ما يحتاج يبقى قريباً أو شغّالاً. "
                                        + "ويُستحسن إطفاء «شاشة التوقف/توفير الطاقة» من إعدادات التلفاز.")
                                .setPositiveButton("مشاركة الرابط", (dd, ww) -> {
                                    android.content.Intent sh = new android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                            .putExtra(android.content.Intent.EXTRA_TEXT, link);
                                    a.startActivity(android.content.Intent.createChooser(sh, "مشاركة رابط الشاشة"));
                                })
                                .setNegativeButton("رجوع", (dd, ww) -> back.run()).show();
                    } else {
                        if (!lk.isEmpty()) { TvLink.setLinked(a, ""); back.run(); return; }
                        Ui.input(a, "رمز الجامع (٦ أرقام) — يجده المسؤول في «إعلانات الجامع»", "", true, v -> {
                            String code = v.trim().replaceAll("[^0-9٠-٩]", "");
                            StringBuilder b = new StringBuilder();
                            for (char ch : code.toCharArray()) b.append(ch >= '٠' && ch <= '٩' ? (char) ('0' + (ch - '٠')) : ch);
                            if (b.length() != 6) { Ui.info(a, "رمز غير صحيح", "الرمز ٦ أرقام."); return; }
                            TvLink.setLinked(a, b.toString());
                            Ui.info(a, "تم الربط ✓", "هذا الجهاز يعرض الآن اسم الجامع وإعلانه وإقامته ومواقيته وختمته كما يرسلها مسؤول الجامع من هاتفه، ويتحدّث كل دقيقة.");
                            back.run();
                        });
                    }
                })
                .setNegativeButton("رجوع", (d, w) -> back.run()).show();
    }

    private volatile JSONObjectHolder link = new JSONObjectHolder();
    private volatile long linkAt;
    private volatile boolean linkBusy;
    private static final class JSONObjectHolder { org.json.JSONObject j; }

    /** مواقيت اليوم: من هاتف المسؤول إن كان الجهاز مربوطاً، وإلا من حساب الجهاز */
    private int[] dayT(Planner pl, LocalDate d) {
        int[] t = TvLink.linked(this).isEmpty() ? null : TvLink.times(link.j, d);
        return t != null ? t : pl.dayTimes(d);
    }

    /** يجلب بيانات الجامع المربوط كل دقيقة ويطبّق الاسم والإعلان والإقامة */
    private void pollLink(long now) {
        String lk = TvLink.linked(this);
        if (lk.isEmpty() || linkBusy || now - linkAt < 60_000L) return;
        linkBusy = true;
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            org.json.JSONObject j = TvLink.fetch(app, lk);
            linkAt = System.currentTimeMillis() - (j == null ? 30_000L : 0);
            if (j != null) {
                SharedPreferences sp = Store.state(app);
                SharedPreferences.Editor e = sp.edit();
                boolean ch = !j.optString("name").equals(mosqueName(app)) || !j.optString("announce").equals(announce(app));
                e.putString(K_NAME, j.optString("name")).putString(K_ANNOUNCE, j.optString("announce"));
                org.json.JSONObject iq = j.optJSONObject("iqama");
                if (iq != null) for (int k : PRAYERS) {
                    int m = iq.optInt(String.valueOf(k), iqama(app, k));
                    if (m != iqama(app, k)) ch = true;
                    e.putInt(K_IQAMA + k, m);
                }
                e.apply();
                boolean first = link.j == null;
                link.j = j;
                if (ch || first) runOnUiThread(() -> { rendered = null; lastRot = -1; });
            }
            linkBusy = false;
        }).start();
    }

    // ---------------------------------------------------------------- التحديث كل ثانية
    private void update() {
        Config c = Store.get(this);
        Planner pl = Store.planner(this);
        LocalDate today = LocalDate.now();
        long now = System.currentTimeMillis();
        pollLink(now);
        int[] tm = dayT(pl, today);

        if (!today.equals(rendered)) {
            rendered = today;
            String nm = mosqueName(this);
            name.setText(nm.isEmpty() ? "المئذنة الجعفرية" : nm);
            place.setText(c.city + " · بالمواقيت الجعفرية");
            Hijri.HDate hd = pl.hijri().of(today);
            String lh = TvLink.linked(this).isEmpty() ? null : TvLink.hijri(link.j, today);
            hijri.setText(ar(lh != null ? lh : hd.toString()));
            greg.setText(ar(Ui.gdate(today)));
            String an = announce(this);
            tickerBar.setVisibility(an.isEmpty() ? View.GONE : View.VISIBLE);
            ticker.setText(an);
            ticker.setSelected(true);
            for (int i = 0; i < COLS.length; i++) {
                int k = COLS[i];
                colTime[i].setText(ar(Ui.hm(tm[k], c.use24h).replace(" ص", "").replace(" م", "")));
                colIq[i].setText(iqamaLine(k, tm[k], c.use24h));
            }
        }

        // كل عشر ثوانٍ تتبدّل الشاشة: المواقيت ثم الختمة ثم المواقيت…
        // (والآية تتناوب مع بطاقات النعي في شاشة المواقيت). قرب الأذان والإقامة تبقى المواقيت ثابتة.
        long slot = now / 10_000L;
        if (slot != lastRot) {
            lastRot = slot;
            java.util.List<Naei> ns = Naei.forTv(this, today);
            KhatmaActivity.K kh = KhatmaActivity.load(this);
            String mk = KhatmaActivity.monthKey(this);
            String mine = MosqueNews.myCode(this);
            final String myMosque = mine.isEmpty() ? TvLink.linked(this) : mine;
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
            KD kd = on != null ? KD.of(this, on, mk)
                    : (kh.done() + kh.taken() > 0 || kh.monthCompleted(mk) > 0 || !kh.deds.isEmpty()) ? KD.of(kh, mk) : null;
            boolean showKh = kd != null && !critical && slot % 2 == 1;
            long mainSlot = kd == null ? slot : slot / 2;
            if (showKh) {
                showKhatma(kd, khShown++);
            } else {
                showMain();
                int phase = (int) (mainSlot % (ns.size() + 1));
                if (phase >= ns.size()) {
                    setAyah(AYAH, 30);
                    refTv.setText(AYAH_REF);
                } else {
                    Naei n = ns.get(phase);
                    setAyah("﴿إِنَّا لِلَّهِ وَإِنَّا إِلَيْهِ رَاجِعُونَ﴾\n" + ar(n.tvText()), 26);
                    refTv.setText("رحم الله من قرأ سورة الفاتحة");
                }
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
            int[] t = dayT(pl, d);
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
        // قبل الأذان بخمس دقائق وحتى انتهاء الصلاة لا تُعرض شاشة الختمة
        boolean crit = found && (label.startsWith("إقامة") || label.startsWith("صلاة")
                || (label.startsWith("أذان") && value.length() <= 5 && value.compareTo("05:00") <= 0));
        if (crit != critical) { critical = crit; if (crit) { lastRot = -1; } }
        if (khPanel.getVisibility() == View.VISIBLE) khClock.setText(ar(hm));
        cdLabel.setText(label);
        cdValue.setText(ar(value));
        cdSub.setText(sub);
        cdSub.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE);
        for (int i = 0; i < COLS.length; i++) {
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
        if (k == PrayerCalc.SUNRISE || k == PrayerCalc.MIDNIGHT) return "لا أذان";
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

    // ---------------------------------------------------------------- شاشة الختمة (عشر ثوانٍ بالتناوب)
    /** بيانات الختمة المعروضة: المشتركة عبر الإنترنت أو المحلية */
    static final class KD {
        int[] st = new int[30];
        int done, month, total, justDone = -1;
        String monthName = "";
        java.util.List<String> deds = new java.util.ArrayList<>();

        static String mName(String mk) { return KhatmaActivity.monthTitle(mk).replace(" هـ", "").replaceAll(" [٠-٩]+$", ""); }

        static KD of(Context c, GlobalKhatmaActivity.State on, String mk) {
            KD d = new KD();
            System.arraycopy(on.s, 0, d.st, 0, 30);
            d.done = on.done(); d.month = on.month(mk); d.total = on.count;
            d.deds = MosqueKhatmaActivity.deds(on);
            d.justDone = MosqueKhatmaActivity.justCompleted(c, on);
            d.monthName = mName(mk);
            return d;
        }

        static KD of(KhatmaActivity.K k, String mk) {
            KD d = new KD();
            System.arraycopy(k.state, 0, d.st, 0, 30);
            d.done = k.done(); d.month = k.monthCompleted(mk); d.total = k.completed();
            d.deds = new java.util.ArrayList<>(k.deds);
            d.monthName = mName(mk);
            if (d.done == 30) d.justDone = d.month;
            return d;
        }
    }

    private GradientDrawable box(int fill, int stroke, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        if (stroke != 0) g.setStroke(Math.max(1, px(2)), stroke);
        g.setCornerRadius(px(radius));
        return g;
    }

    private void buildKhatmaPanel(LinearLayout parent, int index) {
        khPanel = Ui.vbox(this);
        khPanel.setVisibility(View.GONE);
        khPanel.setPadding(0, px(10), 0, px(8));

        LinearLayout head = Ui.hbox(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout ht = Ui.vbox(this);
        khTitle = tv("", 38, true, GOLD_L, true);
        khSub = tv("", 18, false, CREAM, false);
        khSub.setAlpha(.85f);
        ht.addView(khTitle); ht.addView(khSub);
        head.addView(ht, Ui.weight(1));
        khClock = tv("", 54, true, Color.WHITE, false);
        khClock.setIncludeFontPadding(false);
        head.addView(khClock);
        khPanel.addView(head);

        khBanner = tv("", 30, true, Color.parseColor("#13261C"), true);
        khBanner.setGravity(Gravity.CENTER);
        khBanner.setBackground(box(GOLD, 0, 18));
        khBanner.setPadding(px(20), px(8), px(20), px(8));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.setMargins(0, px(8), 0, 0);
        khPanel.addView(khBanner, blp);

        khGrid = Ui.vbox(this);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.setMargins(0, px(10), 0, 0);
        khPanel.addView(khGrid, glp);

        khCounters = Ui.hbox(this);
        khCounters.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, px(10), 0, 0);
        khPanel.addView(khCounters, clp);

        khDedTitle = tv("", 24, true, GOLD, true);
        khDedTitle.setGravity(Gravity.CENTER);
        khDedTitle.setPadding(0, px(10), 0, px(4));
        khPanel.addView(khDedTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        khNames = Ui.vbox(this);
        khPanel.addView(khNames, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        khGeneral = tv("", 20, false, CREAM, true);
        khGeneral.setGravity(Gravity.CENTER);
        khGeneral.setMaxLines(2);
        khPanel.addView(khGeneral, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        parent.addView(khPanel, index, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
    }

    private void showMain() {
        if (khPanel.getVisibility() != View.VISIBLE) return;
        khPanel.setVisibility(View.GONE);
        midV.setVisibility(View.VISIBLE);
        colsV.setVisibility(View.VISIBLE);
    }

    private TextView chip(String t, int fill, int fg) {
        TextView c = tv(t, 22, true, fg, false);
        c.setGravity(Gravity.CENTER);
        c.setSingleLine(true);
        c.setBackground(box(fill, Color.argb(90, 233, 196, 106), 16));
        c.setPadding(px(18), px(6), px(18), px(6));
        return c;
    }

    /** يعرض الختمة: جدول الأجزاء الثلاثين، والعدّادات، وصفحة من أسماء المهدى إليهم بقدر ما يسع */
    private void showKhatma(KD d, int shownCount) {
        midV.setVisibility(View.GONE);
        colsV.setVisibility(View.GONE);
        khPanel.setVisibility(View.VISIBLE);
        LocalTime lt = LocalTime.now();
        khClock.setText(ar(Ui.hm(lt.getHour() * 60 + lt.getMinute(), Store.get(this).use24h)));
        boolean ann = d.justDone > 0;
        khTitle.setText(ann ? "📖 ختمة الجامع" : "📖 ختمة الجامع رقم " + ar(String.valueOf(d.month + 1)) + " لشهر " + d.monthName);
        khSub.setText("أُنجز " + ar(String.valueOf(d.done)) + " جزءاً من ٣٠ · " + (30 - d.done > 0 ? "بقي " + ar(String.valueOf(30 - d.done)) : "اكتملت الأجزاء كلها"));
        khBanner.setVisibility(ann ? View.VISIBLE : View.GONE);
        if (ann) khBanner.setText("✦ تمّت بحمد الله الختمة رقم " + ar(String.valueOf(d.justDone)) + " لشهر " + d.monthName + " ✦");

        // جدول الأجزاء: ٣ صفوف × ١٠
        khGrid.removeAllViews();
        int goldDark = Color.parseColor("#13261C");
        for (int r = 0; r < 3; r++) {
            LinearLayout row = Ui.hbox(this);
            for (int j = 0; j < 10; j++) {
                int i = r * 10 + j, st = d.st[i];
                TextView c = tv(ar(String.valueOf(i + 1)), 28, true, st == 2 ? goldDark : st == 1 ? Color.argb(150, 244, 235, 211) : CREAM, false);
                c.setGravity(Gravity.CENTER);
                c.setIncludeFontPadding(false);
                c.setBackground(st == 2 ? box(GOLD, GOLD_L, 14)
                        : st == 1 ? box(Color.argb(70, 120, 120, 120), Color.argb(90, 200, 200, 200), 14)
                        : box(Color.argb(15, 255, 255, 255), Color.argb(80, 233, 196, 106), 14));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(50), 1);
                lp.setMargins(px(4), px(4), px(4), px(4));
                row.addView(c, lp);
            }
            khGrid.addView(row);
        }

        khCounters.removeAllViews();
        int fill = Color.argb(30, 233, 196, 106);
        for (String t : new String[]{"■ مكتمل  ■ قيد القراءة  □ متاح",
                "ختمات شهر " + d.monthName + ": " + ar(String.valueOf(d.month)),
                "مجموع ختمات الجامع: " + ar(String.valueOf(d.total))}) {
            TextView c = chip(t, fill, t.startsWith("■") ? CREAM : GOLD_L);
            if (t.startsWith("■")) c.setTextSize(TypedValue.COMPLEX_UNIT_PX, 17 * s);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(px(8), 0, px(8), 0);
            khCounters.addView(c, lp);
        }

        String g = KhatmaActivity.GENERAL;
        if (d.deds.isEmpty()) {
            khDedTitle.setText(ann ? "وأُهدي ثوابها إلى" : "يُهدى ثوابها إلى");
            khNames.removeAllViews();
            TextView all = tv(g.substring(g.indexOf(' ') + 1), 30, true, Color.WHITE, true);
            all.setGravity(Gravity.CENTER);
            khNames.addView(all, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            khGeneral.setText("رحم الله من قرأ سورة الفاتحة");
            return;
        }
        khGeneral.setText(g + " · رحم الله من قرأ سورة الفاتحة");
        // تُحسب الصفحة بعد أن تأخذ اللوحة مقاسها الفعلي (والعنوان مكتوب قبل القياس)
        khDedTitle.setText((ann ? "وأُهدي ثوابها إلى أرواح" : "يُهدى ثوابها إلى أرواح") + "   (١)");
        khNames.post(() -> fillNames(d, ann, shownCount));
    }

    private static final int NAME_COLS = 3;

    private void fillNames(KD d, boolean ann, int shownCount) {
        int h = khNames.getHeight();
        int rowH = px(46);
        int rows = h > rowH ? Math.max(1, h / rowH) : 3;
        int per = rows * NAME_COLS;
        int n = d.deds.size();
        int pages = Math.max(1, (n + per - 1) / per);
        int page = shownCount % pages;
        khDedTitle.setText((ann ? "وأُهدي ثوابها إلى أرواح" : "يُهدى ثوابها إلى أرواح")
                + (pages > 1 ? "   (" + ar(String.valueOf(page + 1)) + " من " + ar(String.valueOf(pages)) + ")" : ""));
        khNames.removeAllViews();
        int from = page * per, to = Math.min(n, from + per);
        int used = (int) Math.ceil((to - from) / (double) NAME_COLS);
        for (int r = 0; r < used; r++) {
            LinearLayout row = Ui.hbox(this);
            for (int j = 0; j < NAME_COLS; j++) {
                int i = from + r * NAME_COLS + j;
                TextView t = tv(i < to ? ar(String.valueOf(i + 1)) + "- " + d.deds.get(i) : "", 26, true, Color.WHITE, true);
                t.setGravity(Gravity.CENTER);
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(t, new LinearLayout.LayoutParams(0, rowH, 1));
            }
            khNames.addView(row);
        }
    }
}
