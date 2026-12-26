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
    /** ألوان الأجزاء: مكتمل وقيد القراءة */
    static final int DONE = Color.parseColor("#22A04B"), TAKEN = Color.parseColor("#E8780C");

    private final Handler h = new Handler(Looper.getMainLooper());
    /** شاشة الجامع مفتوحة الآن على هذا الجهاز (فيبقى مشغّل الهاتف هو من يرفع الصوت) */
    static volatile boolean active;
    private TvPlayerPanel player;
    private org.json.JSONArray localProg;
    private long localProgAt, prefetchAt;
    private float s = 1f; // معامل التكبير حسب عرض الشاشة (التصميم على عرض 1280)
    private TextView name, place, hijri, greg, clock, ampm, cdLabel, cdValue, cdSub, ticker, ayahTv, refTv;
    private long lastRot = -1;
    private View tickerBar, midV, colsV;
    private LinearLayout qrBox;
    private android.widget.ImageView qrImg;
    private String qrFor = "";

    /** يُحدَّث رمز QR متى تغيّر رقم الجامع المعروض */
    private void updateQr() {
        String code = TvLink.linked(this);
        if (code.isEmpty()) code = MosqueNews.myCode(this);
        boolean want = sh("qr");
        String key = code + (want ? "" : "#off");
        if (key.equals(qrFor) || qrBox == null) return;
        qrFor = key;
        if (code.isEmpty() || !want) { qrBox.setVisibility(View.GONE); return; }
        try {
            qrImg.setImageBitmap(TvLink.qr(TvLink.joinLink(code), px(184)));
            qrBox.setVisibility(View.VISIBLE);
        } catch (Exception e) { qrBox.setVisibility(View.GONE); }
    }
    private FrameLayout tickBox;
    private float tickX = Float.NaN;
    private final Handler tickH = new Handler(Looper.getMainLooper());
    private final Runnable tickRun = new Runnable() {
        @Override public void run() {
            if (tickBox != null && ticker != null && tickerBar.getVisibility() == View.VISIBLE) {
                int bw = tickBox.getWidth(), tw = ticker.getWidth();
                if (bw > 0 && tw > 0) {
                    if (Float.isNaN(tickX) || tickX > bw) tickX = -tw;
                    tickX += Math.max(1f, bw / 900f);
                    ticker.setTranslationX(tickX);
                }
            }
            tickH.postDelayed(this, 30);
        }
    };
    /** لوحة الختمة التي تحلّ محلّ الساعة والمواقيت عشر ثوانٍ */
    private LinearLayout khPanel, khGrid, khNames, khCounters;
    private TextView khTitle, khSub, khClock, khBanner, khDedTitle, khGeneral;
    private int khShown;
    private volatile boolean critical;
    /** شاشات إضافية (نعي، سباق الخير، تكريم) تأخذ الشاشة كاملة عشر ثوانٍ */
    private LinearLayout exPanel;
    private TextView exMini;
    private int extraShown;
    private volatile boolean raceOn;
    private volatile Race.Board boardNow, boardPrev;
    private volatile long boardAt, mkV = -1, linkUpd = -1;
    private volatile String raceMk = "";
    /** وضع الليل: من ساعة بعد العشاء إلى ساعة قبل الفجر تقل طلبات الإنترنت إلى مرة كل نصف ساعة */
    private volatile boolean night;

    private long every(long normalMs) { return night ? 30 * 60_000L : normalMs; }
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
        final int X = 7; // أول بند للإقامة
        String[] items = new String[X + PRAYERS.length];
        String lk = TvLink.linked(a);
        String myc = MosqueNews.myCode(a);
        items[5] = "🏆 سباق الخير بين الجوامع (ختمات وصلوات): " + (myc.isEmpty() ? "لمسؤول جامع مسجّل" : Race.enabledCached(a, myc) ? "✓ مشارك ويظهر" : "مخفي");
        items[6] = TvShow.summary(a);
        items[4] = "📡 عرض الشاشة على التلفاز" + (lk.isEmpty() ? "" : " (هذا الجهاز مربوط بالجامع " + lk + ")");
        items[0] = "اسم الجامع: " + (nm.isEmpty() ? "(لم يُحدَّد)" : nm);
        items[1] = "نص الإعلان: " + (an.isEmpty() ? "(لا يوجد)" : an);
        items[2] = "فتح الشاشة تلقائياً بعد تشغيل الجهاز: " + (autoOn(a) ? "✓ مفعّل" : "معطّل");
        items[3] = "جعل شاشة الجامع الواجهة الرئيسية للجهاز: " + (homeOn(a) ? "✓ مفعّل" : "معطّل");
        for (int i = 0; i < PRAYERS.length; i++) {
            int m = iqama(a, PRAYERS[i]);
            items[X + i] = "إقامة " + PrayerCalc.NAMES[PRAYERS[i]] + ": " + (m > 0 ? "بعد الأذان بـ" + Ui.minutes(m) : "بلا إقامة منفصلة (جمعاً)");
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
                    } else if (w == 5) {
                        raceToggle(a, again);
                    } else if (w == 6) {
                        TvShow.dialog(a, again);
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
        // التصميم على 1280×720 (تلفاز 16:9). الهاتف بالعرض أعرض من ذلك، فيؤخذ الأصغر من نسبتي العرض والارتفاع
        // كي لا يزيد المحتوى على ارتفاع الشاشة
        android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        int w = Math.max(dm.widthPixels, dm.heightPixels), hh = Math.min(dm.widthPixels, dm.heightPixels);
        s = Math.min(w / 1280f, hh / 720f);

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
        // اسم التطبيق في الأعلى وتحته اسم الجامع
        TextView app = tv("🕌 المئذنة الجعفرية", 18, true, GOLD, true);
        app.setIncludeFontPadding(false);
        name = tv("", 34, true, GOLD_L, true);
        place = tv("", 16, false, CREAM, false);
        place.setAlpha(.8f);
        r1.addView(app); r1.addView(name); r1.addView(place);
        top.addView(r1, Ui.weight(1));
        // رمز QR: اسم التطبيق وتنزيله ومتابعة هذا الجامع
        qrBox = Ui.hbox(this);
        qrBox.setGravity(Gravity.CENTER_VERTICAL);
        qrImg = new android.widget.ImageView(this);
        qrImg.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        TextView qrT = tv("امسح الرمز\nلتنزيل «المئذنة الجعفرية»\nومتابعة الجامع", 14, false, CREAM, false);
        qrT.setLineSpacing(0, 1.1f);
        qrT.setPadding(0, 0, px(10), 0);
        qrBox.addView(qrT);
        qrBox.addView(qrImg, new LinearLayout.LayoutParams(px(92), px(92)));
        qrBox.setVisibility(View.GONE);
        top.addView(qrBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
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
        // شريط الإعلان يسير من اليسار إلى اليمين
        ticker = tv("", 21, true, Color.parseColor("#1F2A1E"), false);
        ticker.setSingleLine(true);
        ticker.setEllipsize(null);
        ticker.setHorizontallyScrolling(true);
        tickBox = new FrameLayout(this);
        tickBox.setClipChildren(true);
        tickBox.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.LEFT | Gravity.CENTER_VERTICAL);
        tickBox.addView(ticker, tlp);
        LinearLayout.LayoutParams tbl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        tbl.setMargins(px(18), 0, 0, 0);
        bar.addView(tickBox, tbl);
        tickH.post(tickRun);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(58));
        barLp.setMargins(-px(48), 0, -px(48), 0);
        v.addView(bar, barLp);
        tickerBar = bar;

        // شاشة «يُشغَّل الآن» فوق كل شيء: الأذان والدعاء والقرآن بالصوت والصورة
        player = new TvPlayerPanel(this, s);
        player.root.setClickable(true);
        player.root.setOnClickListener(x -> menu());
        root.addView(player.root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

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

    /** مسؤول الجامع: المشاركة في سباق الخير أو الإخفاء */
    static void raceToggle(Activity a, Runnable back) {
        String my = MosqueNews.myCode(a);
        if (my.isEmpty()) { Ui.info(a, "سباق الخير", "هذه الميزة لمسؤول جامع مسجّل. سجّل جامعك من «جامعي» ← «إعلان للمصلّين» أولاً."); return; }
        boolean on = Race.enabledCached(a, my);
        new AlertDialog.Builder(a).setTitle("🏆 سباق الخير بين الجوامع")
                .setMessage(on
                        ? "جامعك مشارك الآن: يظهر في ترتيب الجوامع بعدد ختماته وصلواته، وتظهر لوحة السباق وشاشة تكريم الجامع الأول على شاشتك.\n\nعند الإخفاء يختفي جامعك من الترتيب وتختفي اللوحة من شاشتك."
                        : "عند المشاركة يظهر جامعك في ترتيب كل الجوامع المشاركة بعدد ختمات الجامع المشتركة والصلوات على محمد وآل محمد لهذا الشهر الهجري، "
                        + "وتظهر لوحة السباق على شاشتك، وفي أول ثلاثة أيام من كل شهر شاشة تكريم الجامع الأول للشهر الماضي.")
                .setPositiveButton(on ? "إخفاء" : "مشاركة", (d, w) -> {
                    android.content.Context app = a.getApplicationContext();
                    new Thread(() -> {
                        String err = Race.setEnabled(app, !on);
                        a.runOnUiThread(() -> { if (err != null) Ui.info(a, "سباق الخير", err); back.run(); });
                    }).start();
                })
                .setNegativeButton("رجوع", (d, w) -> back.run()).show();
    }

    // ---------------------------------------------------------------- الربط
    /**
     * طريقتان فقط: رابط متصفح التلفاز الذكي، أو ربط هذا الجهاز (أندرويد TV / بوكس / لوحي) برقم الجامع.
     * بيانات الجامع تُرسل وحدها في الخلفية متى كان الجامع مسجّلاً، والصوت دائماً من الهاتف.
     */
    static void wireless(Activity a, Runnable back) {
        String my = MosqueNews.myCode(a), lk = TvLink.linked(a);
        if (!my.isEmpty()) { android.content.Context app = a.getApplicationContext(); new Thread(() -> TvLink.autoPublish(app)).start(); }
        String[] it = {
                "🌐 رابط الشاشة لمتصفح التلفاز الذكي (سامسونج، LG…)",
                lk.isEmpty() ? "📺 ربط هذا الجهاز بشاشة جامع (بوكس أندرويد أو لوحي)" : "📺 إلغاء ربط هذا الجهاز بالجامع " + lk,
        };
        new AlertDialog.Builder(a).setTitle("عرض الشاشة على التلفاز")
                .setItems(it, (d, w) -> {
                    if (w == 0) {
                        String link = my.isEmpty() ? TvLink.WEB : TvLink.webLink(my);
                        new AlertDialog.Builder(a).setTitle("شاشة الجامع في متصفح التلفاز")
                                .setMessage((my.isEmpty() ? "سجّل جامعك أولاً من «جامعي» ليحصل على رقم من ٦ خانات.\n\n" : "")
                                        + "١. في التلفاز افتح المتصفح (Internet في سامسونج، Web Browser في LG) واكتب:\n" + TvLink.WEB + "\n"
                                        + "٢. أدخل رقم الجامع" + (my.isEmpty() ? "" : " " + my) + " واضغط «عرض».\n"
                                        + "٣. اضغط «موافق (OK)» في جهاز التحكم لملء الشاشة، واحفظ الصفحة في المفضلة.\n\n"
                                        + "تظهر المواقيت والختمة والسباق والنعي والدعوات وحدها، وكل ما يقرؤه هاتف المئذنة يظهر نصّه متتابعاً مع القارئ. "
                                        + "ويُستحسن إطفاء «توفير الطاقة/شاشة التوقف» من إعدادات التلفاز.")
                                .setPositiveButton("مشاركة الرابط", (dd, ww) -> {
                                    android.content.Intent sh = new android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                            .putExtra(android.content.Intent.EXTRA_TEXT, link);
                                    a.startActivity(android.content.Intent.createChooser(sh, "مشاركة رابط الشاشة"));
                                })
                                .setNegativeButton("رجوع", (dd, ww) -> back.run()).show();
                    } else {
                        if (!lk.isEmpty()) { TvLink.setLinked(a, ""); back.run(); return; }
                        Ui.input(a, "رقم الجامع (٦ خانات) — يجده المسؤول أعلى صفحة «جامعي»", "", true, v -> {
                            String code = v.trim().replaceAll("[^0-9٠-٩]", "");
                            StringBuilder b = new StringBuilder();
                            for (char ch : code.toCharArray()) b.append(ch >= '٠' && ch <= '٩' ? (char) ('0' + (ch - '٠')) : ch);
                            if (b.length() != 6) { Ui.info(a, "رقم غير صحيح", "رقم الجامع ٦ خانات."); return; }
                            TvLink.setLinked(a, b.toString());
                            Ui.info(a, "تم الربط ✓", "هذا الجهاز يعرض الآن شاشة الجامع كما يرسلها مسؤوله من هاتفه، ويتحدّث وحده.\n\n"
                                    + "ليعمل دون تدخل: من إعدادات الشاشة فعّل «فتح الشاشة تلقائياً بعد تشغيل الجهاز» و«جعل شاشة الجامع الواجهة الرئيسية للجهاز».");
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

    /** نعي الجامع كما أرسله هاتف المسؤول (للجهاز المربوط لاسلكياً) */
    private java.util.List<Naei> linkedNaei(LocalDate today) {
        java.util.List<Naei> l = new java.util.ArrayList<>();
        org.json.JSONArray a = link.j == null ? null : link.j.optJSONArray("naei");
        if (a == null) return l;
        for (int i = 0; i < a.length(); i++) {
            org.json.JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            Naei n = new Naei();
            n.female = x.optBoolean("f");
            n.name = x.optString("t").replaceFirst("^(المرحومة|المرحوم) ", "");
            n.place = x.optString("p");
            n.when = x.optString("w");
            n.start = x.optLong("s", today.toEpochDay());
            n.days = Math.max(1, x.optInt("n", 1));
            if (n.activeOn(today)) l.add(n);
        }
        return l;
    }

    /** مواقيت اليوم: من هاتف المسؤول إن كان الجهاز مربوطاً، وإلا من حساب الجهاز */
    private int[] dayT(Planner pl, LocalDate d) {
        int[] t = TvLink.linked(this).isEmpty() ? null : TvLink.times(link.j, d);
        return t != null ? t : pl.dayTimes(d);
    }

    /** يجلب بيانات الجامع المربوط كل دقيقة ويطبّق الاسم والإعلان والإقامة */
    private void pollLink(long now) {
        String lk = TvLink.linked(this);
        if (lk.isEmpty() || linkBusy || now - linkAt < (link.j == null ? 60_000L : every(10 * 60_000L))) return;
        linkBusy = true;
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            // ترشيد: رقم صغير يبيّن هل أرسل المسؤول جديداً، والبيانات كاملة لا تُنزَّل إلا عند التغيير
            long u = TvLink.upd(app, lk);
            if (link.j != null && u > 0 && u == linkUpd) { linkAt = System.currentTimeMillis(); linkBusy = false; return; }
            org.json.JSONObject j = TvLink.fetch(app, lk);
            linkAt = System.currentTimeMillis();
            if (j != null) linkUpd = j.optLong("upd", u);
            if (j != null) {
                SharedPreferences sp = Store.state(app);
                SharedPreferences.Editor e = sp.edit();
                boolean ch = !j.optString("name").equals(mosqueName(app)) || !j.optString("announce").equals(announce(app))
                        || !String.valueOf(j.optJSONObject("show")).equals(String.valueOf(link.j == null ? null : link.j.optJSONObject("show")));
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
        updateQr();
        updateProgram(c, now);
        int[] tm = dayT(pl, today);
        int nowMin = LocalTime.now().getHour() * 60 + LocalTime.now().getMinute();
        night = nowMin > tm[PrayerCalc.ISHA] + 60 || nowMin < tm[PrayerCalc.FAJR] - 60;

        if (!today.equals(rendered)) {
            rendered = today;
            String nm = mosqueName(this);
            name.setText(nm.isEmpty() ? "شاشة الجامع" : nm);
            place.setText(c.city + " · بالمواقيت الجعفرية");
            Hijri.HDate hd = pl.hijri().of(today);
            String lh = TvLink.linked(this).isEmpty() ? null : TvLink.hijri(link.j, today);
            hijri.setText(ar(lh != null ? lh : hd.toString()));
            greg.setText(ar(Ui.gdate(today)));
            String an = announce(this);
            tickerBar.setVisibility(an.isEmpty() || !sh("ticker") ? View.GONE : View.VISIBLE);
            if (!an.contentEquals(ticker.getText())) { ticker.setText(an); tickX = Float.NaN; }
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
            java.util.List<Naei> ns = TvLink.linked(this).isEmpty() || link.j == null ? Naei.forTv(this, today) : linkedNaei(today);
            GlobalDeds.get(this);
            KhatmaActivity.K kh = KhatmaActivity.load(this);
            String mk = KhatmaActivity.monthKey(this);
            String mine = MosqueNews.myCode(this);
            final String myMosque = mine.isEmpty() ? TvLink.linked(this) : mine;
            if (!myMosque.isEmpty() && now - onlineAt > every(3 * 60_000L) && !onlineBusy) {
                // ترشيد: يُفحص رقم تغيير الختمة كل ٣ دقائق ولا يُنزَّل الجدول إلا إن تغيّر،
                // ولوحة السباق تُقرأ من GitHub كل ربع ساعة (لا من Firebase)
                onlineBusy = true;
                android.content.Context app = getApplicationContext();
                new Thread(() -> {
                    GlobalDeds.refreshIfStale(app);
                    String p = MosqueKhatmaActivity.path(myMosque);
                    try {
                        MosqueNews.Resp vr = MosqueNews.http("GET", Counter.db(app) + p + "/v.json", null);
                        long v = vr.code == 200 && !"null".equals(vr.body.trim()) ? (long) Double.parseDouble(vr.body.trim()) : 0;
                        if (onlineSt == null || v == 0 || v != mkV) {
                            onlineSt = GlobalKhatmaActivity.load(app, p);
                            mkV = v;
                            Race.syncK(app, myMosque, onlineSt);
                        }
                        onlineAt = System.currentTimeMillis();
                    } catch (Exception ignored) { onlineAt = System.currentTimeMillis() - every(3 * 60_000L) + 60_000L; }
                    try {
                        boolean ro = Race.enabled(app, myMosque);
                        if (ro && System.currentTimeMillis() - boardAt > 15 * 60_000L) {
                            org.json.JSONObject root = Race.fetchBest(app);
                            String m = Race.mk(app);
                            boardNow = Race.board(root, m);
                            boardPrev = Race.board(root, Race.prev(m));
                            raceMk = m;
                            boardAt = System.currentTimeMillis();
                        }
                        raceOn = ro;
                    } catch (Exception ignored) { }
                    onlineBusy = false;
                }).start();
            }
            GlobalKhatmaActivity.State on = myMosque.isEmpty() ? null : onlineSt;
            KD kd = on != null ? KD.of(this, on, mk)
                    : (kh.done() + kh.taken() > 0 || kh.monthCompleted(mk) > 0 || !kh.deds.isEmpty()) ? KD.of(kh, mk) : null;
            // الشاشات الإضافية بالتناوب مع المواقيت: الختمة، ثم كل نعي، ثم صفحات سباق الخير، ثم التكريم
            java.util.List<Object[]> extras = new java.util.ArrayList<>();
            if (kd != null && sh("kh")) extras.add(new Object[]{"kh"});
            if (sh("naei")) for (int i = 0; i < ns.size(); i++) extras.add(new Object[]{"naei", i});
            java.util.List<org.json.JSONObject> cards = tvCards(today);
            if (sh("cards")) for (int i = 0; i < cards.size(); i++) extras.add(new Object[]{"card", i});
            Race.Board bn = boardNow, bp = boardPrev;
            if (raceOn && sh("race") && bn != null && !bn.empty()) extras.add(new Object[]{"race"});
            if (raceOn && sh("honor") && bp != null && !bp.topK.isEmpty() && Race.hijriDay(this) <= Race.HONOR_DAYS) extras.add(new Object[]{"honor"});
            boolean showEx = !extras.isEmpty() && !critical && slot % 2 == 1;
            if (showEx) {
                Object[] x = extras.get(extraShown++ % extras.size());
                switch ((String) x[0]) {
                    case "kh": showKhatma(kd, khShown++); break;
                    case "naei": showNaei(ns.get((Integer) x[1]), (Integer) x[1], ns.size()); break;
                    case "card": showCard(cards.get((Integer) x[1]), (Integer) x[1], cards.size()); break;
                    case "race": showRace(bn, myMosque); break;
                    default: showHonor(bp);
                }
            } else {
                showMain();
                if (sh("ayah")) { setAyah(AYAH, 30); refTv.setText(AYAH_REF); }
                else { ayahTv.setText(""); refTv.setText(""); }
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
        updateMini();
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

    @Override protected void onResume() { super.onResume(); active = true; rendered = null; lastRot = -1; localProg = null; h.post(tick); }
    @Override protected void onPause() {
        super.onPause();
        active = false;
        h.removeCallbacks(tick);
        if (player != null) player.hide();
        TvStream.stop();
    }

    // ---------------------------------------------------------------- البرنامج اليومي على الشاشة
    /** يعرض ما يُشغَّل الآن (أذان، دعاء، قرآن…) بالشاشة الكاملة، ويشغّل صوته إن كان الصوت من الشاشة */
    private volatile org.json.JSONObject liveJ;
    private volatile long liveAt;
    private volatile boolean liveBusy;

    /** للجهاز المربوط برقم جامع: ما يُقرأ الآن في هاتف المئذنة — فوراً بالاتصال المفتوح، وإلا بالسؤال كل دقيقة */
    private org.json.JSONObject linkLive(long now) {
        String code = TvLink.linked(this);
        TvStream.start(this, code);
        if (TvStream.ok(code)) { liveJ = TvStream.live(); liveAt = now; return liveJ; }
        if (!liveBusy && now - liveAt > 60_000L) {
            liveBusy = true;
            liveAt = now;
            android.content.Context app = getApplicationContext();
            new Thread(() -> { liveJ = TvLive.fetch(app, code); liveBusy = false; }).start();
        }
        return liveJ;
    }

    private void updateProgram(Config c, long now) {
        boolean lk = !TvLink.linked(this).isEmpty();
        int pm;
        org.json.JSONArray prog;
        if (lk) {
            pm = link.j == null ? TvProgram.OFF : link.j.optInt("pm", TvProgram.SHOW);
            prog = link.j == null ? null : link.j.optJSONArray("prog");
        } else {
            pm = TvProgram.mode(this);
            if (pm != TvProgram.OFF && (localProg == null || now - localProgAt > 5 * 60_000L)) {
                localProg = TvProgram.build(this, false);
                localProgAt = now;
            }
            prog = localProg;
        }
        if (lk && pm == TvProgram.SCREEN && prog != null && now - prefetchAt > 10 * 60_000L) {
            prefetchAt = now;
            TvPlayerPanel.prefetch(this, prog);
        }
        // ما يُقرأ الآن فعلاً في هاتف المئذنة (مجدولاً أو يدوياً) يتقدّم على الجدول
        org.json.JSONObject live = lk ? linkLive(now) : TvLive.local;
        // إن أوقف المسؤول التشغيل (x = وقت الإيقاف) فلا يُكمل عرض البرنامج المجدول الذي بدأ قبل الإيقاف
        long stopX = live == null ? 0 : live.optLong("x", 0);
        TvProgram.Now np = live == null || stopX > 0 ? null : TvProgram.current(new org.json.JSONArray().put(live), now);
        if (np == null) np = pm == TvProgram.OFF ? null : TvProgram.current(prog, now);
        if (np != null && stopX > 0 && np.slot.optLong("s") <= stopX) np = null;
        if (np == null) { player.hide(); return; }
        boolean here = lk && pm == TvProgram.SCREEN && np.slot.optBoolean("sc");
        int p = np.slot.optInt("p", -1);
        player.show(np, here, mosqueName(this), c.use24h, p >= 0 ? iqama(this, p) : 0);
    }

    @Override protected void onDestroy() {
        tickH.removeCallbacksAndMessages(null);
        if (player != null) player.stopAudio();
        super.onDestroy();
    }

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
            d.deds = GlobalDeds.with(c, MosqueKhatmaActivity.deds(on));
            d.justDone = MosqueKhatmaActivity.justCompleted(c, on);
            d.monthName = mName(mk);
            return d;
        }

        static KD of(KhatmaActivity.K k, String mk) {
            KD d = new KD();
            System.arraycopy(k.state, 0, d.st, 0, 30);
            d.done = k.done(); d.month = k.monthCompleted(mk); d.total = k.completed();
            d.deds = GlobalDeds.merge(GlobalDeds.cached(), k.deds);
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
        exPanel = Ui.vbox(this);
        exPanel.setVisibility(View.GONE);
        parent.addView(exPanel, index + 1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
    }

    private void showMain() {
        exMini = null;
        if (khPanel.getVisibility() != View.VISIBLE && exPanel.getVisibility() != View.VISIBLE) {
            int cv = sh("times") ? View.VISIBLE : View.GONE;
            if (colsV.getVisibility() != cv) colsV.setVisibility(cv);
            return;
        }
        khPanel.setVisibility(View.GONE);
        exPanel.setVisibility(View.GONE);
        midV.setVisibility(View.VISIBLE);
        colsV.setVisibility(sh("times") ? View.VISIBLE : View.GONE);
    }

    /** هل يظهر هذا العنصر على الشاشة (اختيار المسؤول) */
    private boolean sh(String k) { return TvShow.on(this, link.j, k); }

    // ---------------------------------------------------------------- الشاشات الإضافية
    private static final String[] ORD = {"الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع", "العاشر"};

    private void openExtra() {
        exMini = null;
        midV.setVisibility(View.GONE);
        colsV.setVisibility(View.GONE);
        khPanel.setVisibility(View.GONE);
        exPanel.removeAllViews();
        exPanel.setVisibility(View.VISIBLE);
    }

    /** لوح بإطار ذهبي مزدوج وزخارف في الزوايا، يعيد الحاوية الداخلية */
    private LinearLayout framed(int bg1, int bg2) {
        android.widget.FrameLayout fr = new android.widget.FrameLayout(this);
        GradientDrawable outer = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{bg1, bg2});
        outer.setCornerRadius(px(26));
        outer.setStroke(Math.max(2, px(3)), GOLD);
        fr.setBackground(outer);
        int ip = px(10);
        LinearLayout inner = Ui.vbox(this);
        inner.setGravity(Gravity.CENTER);
        GradientDrawable ib = new GradientDrawable();
        ib.setCornerRadius(px(18));
        ib.setStroke(Math.max(1, px(2)), Color.argb(150, 233, 196, 106));
        inner.setBackground(ib);
        inner.setPadding(px(40), px(16), px(40), px(16));
        android.widget.FrameLayout.LayoutParams ilp = new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        ilp.setMargins(ip, ip, ip, ip);
        fr.addView(inner, ilp);
        int[] gs = {Gravity.TOP | Gravity.RIGHT, Gravity.TOP | Gravity.LEFT, Gravity.BOTTOM | Gravity.RIGHT, Gravity.BOTTOM | Gravity.LEFT};
        for (int g : gs) {
            TextView o = tv("۞", 40, false, GOLD, false);
            android.widget.FrameLayout.LayoutParams olp = new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, g);
            olp.setMargins(px(22), px(14), px(22), px(14));
            fr.addView(o, olp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        lp.setMargins(0, px(12), 0, px(14));
        exPanel.addView(fr, lp);
        inner.post(() -> fitInside(inner, 0));
        return inner;
    }

    /** إن زاد محتوى الإطار على ارتفاعه صُغّرت نصوصه بالنسبة نفسها حتى يظهر كاملاً */
    private void fitInside(LinearLayout inner, int round) {
        int avail = inner.getHeight() - inner.getPaddingTop() - inner.getPaddingBottom();
        if (avail <= 0 || round > 4) return;
        int wSpec = View.MeasureSpec.makeMeasureSpec(inner.getWidth() - inner.getPaddingLeft() - inner.getPaddingRight(), View.MeasureSpec.AT_MOST);
        int need = 0;
        for (int i = 0; i < inner.getChildCount(); i++) {
            View ch = inner.getChildAt(i);
            ch.measure(wSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            ViewGroup.LayoutParams p = ch.getLayoutParams();
            int m = p instanceof ViewGroup.MarginLayoutParams ? ((ViewGroup.MarginLayoutParams) p).topMargin + ((ViewGroup.MarginLayoutParams) p).bottomMargin : 0;
            need += ch.getMeasuredHeight() + m;
        }
        if (need <= avail) return;
        float k = Math.max(0.5f, avail / (float) need * 0.97f);
        scaleText(inner, k);
        inner.requestLayout();
        inner.post(() -> fitInside(inner, round + 1));
    }

    private static void scaleText(View v, float k) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX, t.getTextSize() * k);
            t.setPadding(Math.round(t.getPaddingLeft() * k), Math.round(t.getPaddingTop() * k), Math.round(t.getPaddingRight() * k), Math.round(t.getPaddingBottom() * k));
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) scaleText(g.getChildAt(i), k);
        }
    }

    private TextView centered(String t, float size, boolean bold, int color) {
        TextView v = tv(t, size, bold, color, true);
        v.setGravity(Gravity.CENTER);
        return v;
    }

    /** شاشة النعي الكاملة */
    private void showNaei(Naei n, int idx, int total) {
        openExtra();
        LinearLayout in = framed(Color.parseColor("#1C1C1C"), Color.parseColor("#050505"));
        in.addView(centered("بسم الله الرحمن الرحيم", 20, false, Color.parseColor("#CFC6B0")));
        in.addView(centered("﴿إِنَّا لِلَّهِ وَإِنَّا إِلَيْهِ رَاجِعُونَ﴾", 40, true, Color.parseColor("#E3BE5C")));
        in.addView(centered(n.female ? "انتقلت إلى رحمة الله تعالى" : "انتقل إلى رحمة الله تعالى", 24, false, Color.parseColor("#E8E2D2")));
        TextView nm = centered(n.title(), 64, true, Color.WHITE);
        nm.setMaxLines(2);
        nm.setShadowLayer(px(6), 0, px(3), Color.BLACK);
        nm.setPadding(0, px(4), 0, px(8));
        in.addView(nm);
        in.addView(centered("وتُقام الفاتحة على " + (n.female ? "روحها" : "روحه") + " الطاهرة", 24, false, Color.parseColor("#E8E2D2")));
        String where = (n.place.isEmpty() ? "" : "في " + n.place) + (n.when.isEmpty() ? "" : (n.place.isEmpty() ? "" : " · ") + n.when);
        if (!where.isEmpty()) in.addView(centered(where, 30, true, GOLD_L));
        long dayIdx = LocalDate.now().toEpochDay() - n.start;
        if (n.days > 1 && dayIdx >= 0 && dayIdx < n.days) {
            TextView dc = centered("اليوم " + (dayIdx < ORD.length ? ORD[(int) dayIdx] : ar(String.valueOf(dayIdx + 1))) + " من " + n.daysText(), 22, true, Color.parseColor("#13261C"));
            dc.setBackground(box(Color.parseColor("#E3BE5C"), 0, 14));
            dc.setPadding(px(22), px(4), px(22), px(4));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            lp.setMargins(0, px(12), 0, 0);
            in.addView(dc, lp);
        }
        TextView f = centered("رحم الله من قرأ سورة الفاتحة", 22, false, Color.parseColor("#E3BE5C"));
        f.setPadding(0, px(12), 0, 0);
        in.addView(f);
        LinearLayout bottom = Ui.hbox(this);
        exMini = tv("", 18, false, Color.parseColor("#CFC6B0"), false);
        bottom.addView(exMini, Ui.weight(1));
        if (total > 1) bottom.addView(tv("نعي " + ar(String.valueOf(idx + 1)) + " من " + ar(String.valueOf(total)), 16, false, Color.parseColor("#9B937F"), false));
        in.addView(bottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        updateMini();
    }

    // ---------------------------------------------------------------- بطاقات المصمّم (دعوة مجلس أو نعي)
    /** البطاقات المعروضة اليوم: من بيانات الجامع المربوط، أو من تصاميم هذا الجهاز */
    private java.util.List<org.json.JSONObject> tvCards(LocalDate today) {
        java.util.List<org.json.JSONObject> l = new java.util.ArrayList<>();
        long e = today.toEpochDay();
        if (!TvLink.linked(this).isEmpty()) {
            org.json.JSONArray a = link.j == null ? null : link.j.optJSONArray("cards");
            if (a != null) for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                long st = o.optLong("s"), n = Math.max(1, o.optInt("n", 1));
                if (e >= st && e <= st + n - 1) l.add(o);
            }
        } else {
            for (Poster p : Poster.forTv(this, today)) { try { l.add(p.tvJson()); } catch (Exception ignored) { } }
        }
        return l;
    }

    /** شاشة البطاقة الكاملة: أسطر التصميم بأحجامها النسبية، والقرّاء والرواديد بشرائط */
    private void showCard(org.json.JSONObject cd, int idx, int total) {
        openExtra();
        boolean majlis = cd.optInt("k") == Poster.MAJLIS;
        LinearLayout in = majlis ? framed(Color.parseColor("#2A5A3C"), Color.parseColor("#0B2418"))
                : framed(Color.parseColor("#1C1C1C"), Color.parseColor("#050505"));
        org.json.JSONArray ls = cd.optJSONArray("l"), gs = cd.optJSONArray("g");
        int nG = gs == null ? 0 : gs.length();
        // تصغير تلقائي حتى تتسع الأسطر والضيوف في الإطار
        float need = 0;
        int maxZ = 0;
        if (ls != null) for (int i = 0; i < ls.length(); i++) {
            int z = ls.optJSONObject(i).optInt("z", 40);
            need += z * 0.62f * 1.35f;
            maxZ = Math.max(maxZ, z);
        }
        if (nG > 0) need += 120;
        float avail = 500f, k = need > avail ? avail / need : 1f;
        if (ls != null) for (int i = 0; i < ls.length(); i++) {
            org.json.JSONObject o = ls.optJSONObject(i);
            int z = o.optInt("z", 40);
            boolean big = z == maxZ && z >= 70;
            int col = big ? Color.WHITE : o.optBoolean("a") ? GOLD_L : Color.parseColor("#E8E2D2");
            TextView t = centered(o.optString("t"), Math.max(14, z * 0.62f * k), big || o.optBoolean("a"), col);
            t.setMaxLines(2);
            if (big) t.setShadowLayer(px(6), 0, px(3), Color.BLACK);
            t.setPadding(0, px(2 * k), 0, px(2 * k));
            in.addView(t);
        }
        if (nG > 0) {
            LinearLayout row = Ui.hbox(this);
            row.setGravity(Gravity.CENTER);
            for (int i = 0; i < nG; i++) {
                org.json.JSONObject g = gs.optJSONObject(i);
                LinearLayout b = Ui.vbox(this);
                b.setGravity(Gravity.CENTER);
                b.setBackground(box(Color.argb(60, 0, 0, 0), Color.argb(170, 233, 196, 106), 16));
                b.setPadding(px(22), px(8), px(22), px(10));
                if (!g.optString("r").isEmpty()) b.addView(centered(g.optString("r"), 18 * Math.max(.8f, k), false, GOLD_L));
                TextView nm = centered(g.optString("n"), 30 * Math.max(.8f, k), true, Color.WHITE);
                nm.setSingleLine(true);
                nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
                b.addView(nm);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                lp.setMargins(px(10), px(12), px(10), 0);
                row.addView(b, lp);
            }
            in.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        int n = Math.max(1, cd.optInt("n", 1));
        long di = LocalDate.now().toEpochDay() - cd.optLong("s");
        LinearLayout bottom = Ui.hbox(this);
        exMini = tv("", 18, false, Color.parseColor("#CFC6B0"), false);
        bottom.addView(exMini, Ui.weight(1));
        String tag = n > 1 && di >= 0 && di < n ? "اليوم " + (di < ORD.length ? ORD[(int) di] : ar(String.valueOf(di + 1))) + " من " + ar(String.valueOf(n)) : "";
        if (total > 1) tag += (tag.isEmpty() ? "" : " · ") + (majlis ? "دعوة " : "بطاقة ") + ar(String.valueOf(idx + 1)) + " من " + ar(String.valueOf(total));
        if (!tag.isEmpty()) bottom.addView(tv(tag, 16, false, Color.parseColor("#CFC6B0"), false));
        in.addView(bottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        updateMini();
    }

    /** يحدّث سطر الوقت الصغير في الشاشات الإضافية */
    private void updateMini() {
        if (exMini == null) return;
        LocalTime lt = LocalTime.now();
        exMini.setText(ar(cdLabel.getText() + " " + cdValue.getText() + "  ·  الساعة " + Ui.hm(lt.getHour() * 60 + lt.getMinute(), Store.get(this).use24h)));
    }

    private static String num(long v) { return ar(String.format(java.util.Locale.US, "%,d", v)); }

    private static String khatmat(int n) { return ar(String.valueOf(n)) + (n >= 3 && n <= 10 ? " ختمات" : " ختمة"); }

    /** لوحة سباق الخير: أول عشرة بالختمات وأول عشرة بالصلوات وجامعنا معهم، وعدد الجوامع المشاركة */
    private void showRace(Race.Board b, String myCode) {
        openExtra();
        LinearLayout head = Ui.hbox(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout ht = Ui.vbox(this);
        ht.addView(tv("🏆 سباق الخير بين الجوامع — شهر " + Race.monthName(raceMk), 30, true, GOLD_L, true));
        int left = 30 - Race.hijriDay(this);
        ht.addView(tv("الجوامع المشاركة: " + ar(String.valueOf(b.count)) + " جامعاً · مجموع الختمات: " + ar(String.valueOf(b.sk))
                + " · مجموع الصلوات: " + num(Math.max(b.ss, b.salg))
                + (left > 0 ? " · بقي على نهاية الشهر نحو " + ar(String.valueOf(left)) + " أيام" : ""), 16, false, CREAM, true));
        head.addView(ht, Ui.weight(1));
        exMini = tv("", 17, false, CREAM, false);
        head.addView(exMini);
        exPanel.addView(head);
        String myName = mosqueName(this), myCity = Store.get(this).city == null ? "" : Store.get(this).city;
        LinearLayout cols = Ui.hbox(this);
        cols.addView(raceColumn("📖 الأعلى بالختمات", Race.withMine(b.topK, b, myCode, myName, myCity, true), myCode, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        cols.addView(new View(this), new LinearLayout.LayoutParams(px(24), 1));
        cols.addView(raceColumn("💚 الأعلى بالصلوات على محمد وآله", Race.withMine(b.topS, b, myCode, myName, myCity, false), myCode, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        clp.setMargins(0, px(8), 0, px(4));
        exPanel.addView(cols, clp);
        TextView ay = tv("﴿وَفِي ذَٰلِكَ فَلْيَتَنَافَسِ الْمُتَنَافِسُونَ﴾", 18, false, GOLD, true);
        ay.setGravity(Gravity.CENTER);
        exPanel.addView(ay, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        updateMini();
    }

    /** عمود من لوحة السباق: عنوان ثم حتى ١١ صفاً (العشرة الأوائل وجامعنا) */
    private LinearLayout raceColumn(String title, java.util.List<Object[]> rows, String myCode, boolean byK) {
        LinearLayout col = Ui.vbox(this);
        TextView t = tv(title, 20, true, GOLD, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 0, 0, px(4));
        col.addView(t);
        for (Object[] x : rows) {
            int rank = (Integer) x[0];
            Race.Entry e = (Race.Entry) x[1];
            boolean me = e.code.equals(myCode);
            LinearLayout r = Ui.hbox(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(px(10), 0, px(12), 0);
            r.setBackground(box(me ? Color.argb(56, 233, 196, 106) : Color.argb(15, 255, 255, 255), me ? GOLD : Color.argb(50, 233, 196, 106), 12));
            String medal = rank == 1 ? "🥇" : rank == 2 ? "🥈" : rank == 3 ? "🥉" : ar(String.valueOf(rank));
            TextView rk = tv(medal, 20, true, GOLD, false);
            rk.setGravity(Gravity.CENTER);
            r.addView(rk, new LinearLayout.LayoutParams(px(46), ViewGroup.LayoutParams.MATCH_PARENT));
            TextView nm = tv(e.name + (e.city.isEmpty() ? "" : " · " + e.city) + (me ? "  ← جامعنا" : ""), 19, true, Color.WHITE, true);
            nm.setSingleLine(true);
            nm.setEllipsize(TextUtils.TruncateAt.END);
            nm.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            nm.setIncludeFontPadding(false);
            r.addView(nm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
            TextView v = tv(byK ? khatmat(e.k) : num(e.s), 20, true, byK ? GOLD_L : Color.WHITE, false);
            v.setGravity(Gravity.CENTER_VERTICAL);
            v.setIncludeFontPadding(false);
            r.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
            rk.setIncludeFontPadding(false);
            // النص يصغر وحده إن كان الصف أقصر منه (شاشات قصيرة أو صفوف كثيرة)
            int mx = Math.max(2, Math.round(px(20)));
            for (TextView tz : new TextView[]{rk, nm, v})
                tz.setAutoSizeTextTypeUniformWithConfiguration(Math.max(1, px(9)), mx, 1, TypedValue.COMPLEX_UNIT_PX);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
            lp.setMargins(0, px(3), 0, px(3));
            if (rank > Race.TOP) {
                // جامعنا خارج العشرة: فاصل صغير قبله
                TextView dots = tv("⋯", 14, false, CREAM, false);
                dots.setGravity(Gravity.CENTER);
                col.addView(dots, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            col.addView(r, lp);
        }
        // صفوف فارغة حتى لا تتمدد الصفوف القليلة
        for (int i = rows.size(); i < Race.TOP; i++) col.addView(new View(this), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        return col;
    }

    /** تكريم الجامع الأول في الشهر الماضي (أول ثلاثة أيام من الشهر) */
    private void showHonor(Race.Board prev) {
        Race.Entry top = prev.topK.get(0), topS = prev.topS.isEmpty() ? null : prev.topS.get(0);
        String pm = Race.prev(raceMk);
        openExtra();
        LinearLayout in = framed(Color.parseColor("#2A5A3C"), Color.parseColor("#0B2418"));
        in.addView(centered("🏆", 64, false, GOLD));
        in.addView(centered("﴿وَفِي ذَٰلِكَ فَلْيَتَنَافَسِ الْمُتَنَافِسُونَ﴾", 24, false, GOLD));
        in.addView(centered("تهنئة وتكريم · الجامع الأول في سباق الخير لشهر " + Race.monthName(pm) + " " + ar(pm.split("-")[0]) + " هـ", 22, false, Color.parseColor("#E8E2D2")));
        TextView w = centered(top.name, 58, true, Color.WHITE);
        w.setMaxLines(2);
        w.setShadowLayer(px(8), 0, px(3), Color.BLACK);
        in.addView(w);
        if (!top.city.isEmpty()) in.addView(centered(top.city, 24, false, Color.parseColor("#CFC6B0")));
        String cnt = top.k > 0 ? khatmat(top.k) + " كاملة" : "";
        if (topS != null && topS.code.equals(top.code)) cnt += (cnt.isEmpty() ? "" : " · ") + num(topS.s) + " صلاة على محمد وآله";
        if (!cnt.isEmpty()) {
            TextView c = centered(cnt, 28, true, Color.parseColor("#13261C"));
            c.setBackground(box(GOLD, 0, 16));
            c.setPadding(px(28), px(6), px(28), px(6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            lp.setMargins(0, px(12), 0, 0);
            in.addView(c, lp);
        }
        TextView du = centered("بارك الله في القائمين عليه والمشاركين، وجعله في ميزان حسناتهم", 24, false, GOLD_L);
        du.setPadding(0, px(14), 0, 0);
        in.addView(du);
        StringBuilder next = new StringBuilder();
        if (topS != null && !topS.code.equals(top.code))
            next.append("والأول في الصلوات على محمد وآل محمد: ").append(topS.name).append(" (").append(num(topS.s)).append(")");
        else for (int i = 1; i < Math.min(3, prev.topK.size()); i++) {
            Race.Entry e = prev.topK.get(i);
            if (e.k == 0 && e.s == 0) break;
            next.append(next.length() == 0 ? "ويليه: " : " · ").append(e.name).append(" ").append(khatmat(e.k));
        }
        if (next.length() > 0) { TextView nx = centered(next.toString(), 18, false, Color.parseColor("#9FB5A5")); nx.setPadding(0, px(10), 0, 0); in.addView(nx); }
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
        exMini = null;
        exPanel.setVisibility(View.GONE);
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
        // ألوان واضحة: أخضر = مكتمل، برتقالي = محجوز قيد القراءة، شفاف بإطار = متاح
        for (int r = 0; r < 3; r++) {
            LinearLayout row = Ui.hbox(this);
            for (int j = 0; j < 10; j++) {
                int i = r * 10 + j, st = d.st[i];
                TextView c = tv((st == 2 ? "✓" : "") + ar(String.valueOf(i + 1)), 28, true, st == 0 ? CREAM : Color.WHITE, false);
                c.setGravity(Gravity.CENTER);
                c.setIncludeFontPadding(false);
                c.setBackground(st == 2 ? box(DONE, Color.parseColor("#8BE3A8"), 14)
                        : st == 1 ? box(TAKEN, Color.parseColor("#FFC98A"), 14)
                        : box(Color.argb(15, 255, 255, 255), Color.argb(110, 244, 235, 211), 14));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(50), 1);
                lp.setMargins(px(4), px(4), px(4), px(4));
                row.addView(c, lp);
            }
            khGrid.addView(row);
        }

        khCounters.removeAllViews();
        int fill = Color.argb(30, 233, 196, 106);
        Object[][] legend = {{"✓ مكتمل", DONE}, {"محجوز", TAKEN}, {"متاح", 0}};
        for (Object[] lg : legend) {
            int col = (Integer) lg[1];
            TextView c = tv((String) lg[0], 17, true, Color.WHITE, false);
            c.setGravity(Gravity.CENTER);
            c.setBackground(col == 0 ? box(Color.TRANSPARENT, Color.argb(150, 244, 235, 211), 10) : box(col, 0, 10));
            c.setPadding(px(12), px(4), px(12), px(4));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(px(4), 0, px(4), 0);
            khCounters.addView(c, lp);
        }
        for (String t : new String[]{"ختمات شهر " + d.monthName + ": " + ar(String.valueOf(d.month)),
                "مجموع ختمات الجامع: " + ar(String.valueOf(d.total))}) {
            TextView c = chip(t, fill, GOLD_L);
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
