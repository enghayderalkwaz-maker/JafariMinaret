package iq.jafari.mathana;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.location.Location;
import android.location.LocationManager;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import iq.jafari.mathana.core.Hijri;
import iq.jafari.mathana.core.HijriSync;
import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Models.HEvent;
import iq.jafari.mathana.core.Models.Program;
import iq.jafari.mathana.core.Planner;
import iq.jafari.mathana.core.PrayerCalc;

public class MainActivity extends Activity {
    private static final int REQ_IMPORT = 10, REQ_EXPORT = 11, REQ_RESTORE = 12, REQ_PERM_LOC = 20, REQ_PERM_NOTIF = 21;
    /** 0 يومي، 1 الجامع، 2 الأبواب، 3 الضبط — و4 التقويم الهجري، 5 صوت المئذنة (تُفتحان من الأبواب) */
    private static final String[] TAB_TITLES = {"", "جامعي", "المزيد", "الضبط", "التقويم الهجري", "الأصوات والملفات", "الأذان والبرنامج"};

    private FrameLayout content;
    private LinearLayout tabBar;
    private int tab = 0;
    private int pendingCat = 0;
    private int libFilter = -1;
    private int viewY = 0, viewM = 0;
    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView countdown, cdLabel, cdAt;
    private HomeUi.SunArc sunArc;
    private LinearLayout topBar;
    private TextView topTitle;
    private View heroTop;
    private int insetTop = 0, navInset = 0;
    private LocalDate renderedDay;
    /** أثناء معالج الإعداد الأول: بعد تحديد الموقع نكمل التحقق والمزامنة */
    private boolean setupMode = false;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (tab == 0) {
                if (!LocalDate.now().equals(renderedDay)) render();
                else updateCountdown();
            }
            h.postDelayed(this, 1000);
        }
    };

    private Config cfg() { return Store.get(this); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.header(this, getString(R.string.app_name), false);
        topBar = top;
        topTitle = (TextView) top.getChildAt(0);
        root.addView(top);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        tabBar = Ui.hbox(this);
        tabBar.setBackgroundColor(Ui.CARD);
        root.addView(tabBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);
        InstallRef.check(this);   // متابعة الجامع تلقائياً إن نُزّل التطبيق من رمز QR شاشته
        final int tt = top.getPaddingTop(), bb = tabBar.getPaddingBottom();
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((v, ins) -> {
                android.graphics.Insets s = ins.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                boolean changed = insetTop != s.top;
                insetTop = s.top;
                if (changed && tab == 0) h.post(this::render);
                top.setPadding(top.getPaddingLeft(), Ui.dp(this, 14) + s.top, top.getPaddingRight(), top.getPaddingBottom());
                tabBar.setPadding(tabBar.getPaddingLeft(), tabBar.getPaddingTop(), tabBar.getPaddingRight(), Ui.dp(this, 6) + s.bottom);
                navInset = s.bottom;
                if (heroTop != null) heroTop.setPadding(heroTop.getPaddingLeft(), Ui.dp(this, 14) + s.top, heroTop.getPaddingRight(), 0);
                return android.view.WindowInsets.CONSUMED;
            });
            root.requestApplyInsets();
        }
        if (b != null) tab = b.getInt("tab", 0);
        else if (getIntent() != null && getIntent().hasExtra("tab")) tab = getIntent().getIntExtra("tab", 0);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_PERM_NOTIF);
        // المؤذن الافتراضي: الأذان المضمَّن يُسند فوراً لكل صلاة بلا صوت
        DefaultAdhan.installBundled(this);
        // بوكس أو تلفاز أندرويد: أول تشغيل يفتح شاشة الجامع مباشرة ويطلب رقم الجامع فقط
        if (TvWizardActivity.isTv(this) && TvLink.linked(this).isEmpty() && MosqueNews.myCode(this).isEmpty()
                && !Store.state(this).getBoolean("tvFirstAsked", false)) {
            Store.state(this).edit().putBoolean("tvFirstAsked", true).apply();
            startActivity(new Intent(this, TvWizardActivity.class).putExtra("here", true));
            return;
        }
        // أول تشغيل: سؤال واحد (مصلٍّ أو مسؤول جامع) ثم إعداد الموقع والمواقيت
        if (!Store.state(this).getBoolean("setupDone", false)) h.post(() -> {
            if (Role.chosen(this)) showSetup();
            else Role.ask(this, false, () -> { render(); showSetup(); });
        });
    }

    // =================================================================== الإعداد الأول (يحتاج إنترنت مرة واحدة)
    private void showSetup() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("أهلاً بك في المئذنة الجعفرية")
                .setMessage("سيُحدَّد الآن موقع الجامع بدقة، ويُتحقق من المواقيت، ويُزامَن التقويم الهجري مع إعلان الرؤية عبر الإنترنت.\n\n"
                        + "يكفي ذلك مرة واحدة، فبعدها يعمل التطبيق والأذان بدون إنترنت تماماً، ويحدّث التقويم تلقائياً كلما توفر الاتصال.")
                .setPositiveButton("ابدأ الإعداد", (d, w) -> { setupMode = true; locate(); })
                .setNegativeButton("لاحقاً", (d, w) -> Store.state(this).edit().putBoolean("setupDone", true).apply())
                .setCancelable(false)
                .show();
    }

    /** يشرح سبب إذن «المنبّهات والتذكيرات» ثم يفتح صفحته في الإعدادات */
    private void requestExactAlarms() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("إذن المنبّهات والتذكيرات")
                .setMessage("يحتاج التطبيق هذا الإذن ليرفع الأذان في وقته بالضبط حتى والهاتف مقفل. ستُفتح صفحة الإذن: فعّل «السماح بضبط المنبّهات والتذكيرات» ثم ارجع.")
                .setPositiveButton("متابعة", (d, w) -> {
                    try { startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()))); }
                    catch (Exception e) { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
                })
                .setNegativeButton("لاحقاً", null).show();
    }

    /** بعد تحديد الموقع: التحقق من المواقيت ثم مزامنة التقويم، وعرض النتيجة */
    private void continueSetup() {
        setupMode = false;
        Toast.makeText(this, "جاري التحقق من المواقيت والتقويم…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            Net.TimesCheck tc = null;
            try { tc = Net.checkTimes(this); } catch (Exception ignored) { }
            String hj = Net.syncHijri(this);
            final Net.TimesCheck ftc = tc;
            runOnUiThread(() -> {
                Store.state(this).edit().putBoolean("setupDone", true).apply();
                render();
                // المؤذن الافتراضي: إن لم يكن في التطبيق أذان مضمَّن يُنزَّل أول مؤذن الآن
                DefaultAdhan.ensure(this, () -> {
                    render();
                    AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
                    if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) requestExactAlarms();
                    if (ftc != null) showTimesCheck(ftc, "\nالتقويم الهجري: " + hj);
                    else Ui.info(this, "انتهى الإعداد", "تعذّر التحقق من المواقيت (لا يوجد إنترنت؟)، والمواقيت محسوبة محلياً بدقة.\n\nالتقويم الهجري: " + hj);
                });
            });
        }).start();
    }

    private void showTimesCheck(Net.TimesCheck tc, String extra) {
        Config c = cfg();
        StringBuilder b = new StringBuilder();
        boolean bigDiff = false;
        int[] diff = new int[PrayerCalc.COUNT];
        for (int k = 0; k < PrayerCalc.COUNT; k++) {
            if (!tc.has[k] || k == PrayerCalc.SUNSET) continue;
            diff[k] = tc.theirs[k] - tc.ours[k];
            if (Math.abs(diff[k]) >= 2) bigDiff = true;
            b.append(PrayerCalc.NAMES[k]).append(": ").append(Ui.hm(tc.ours[k], c.use24h))
                    .append("  ←→  ").append(Ui.hm(tc.theirs[k], c.use24h))
                    .append(diff[k] == 0 ? "  ✓" : (Math.abs(diff[k]) == 1 ? "  (فرق دقيقة في التقريب)" : "  ⚠ فرق " + diff[k] + " د")).append("\n");
        }
        if (tc.zoneMismatch) b.append("\n⚠ المنطقة الزمنية للهاتف لا تطابق موقع الجامع (").append(tc.zone).append("). صحّح ساعة الهاتف من إعداداته.\n");
        b.append(bigDiff ? "\nيوجد فرق ملحوظ — راجع الإحداثيات أو اعتمد الفروق كتعديل." : "\nالمواقيت مطابقة. فرق الدقيقة الواحدة سببه اختلاف تقريب الثواني بين المصادر.");
        b.append(extra);
        android.app.AlertDialog.Builder d = new android.app.AlertDialog.Builder(this)
                .setTitle("التحقق من المواقيت (تطبيق ←→ إنترنت)")
                .setMessage(b.toString())
                .setPositiveButton("حسناً", null);
        if (bigDiff) d.setNeutralButton("اعتماد الفروق", (x, w) -> {
            for (int k = 0; k < PrayerCalc.COUNT; k++) if (Math.abs(diff[k]) >= 2) c.offsets[k] += diff[k];
            save();
        });
        d.show();
    }

    @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); o.putInt("tab", tab); }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        if (i.hasExtra("tab")) { tab = i.getIntExtra("tab", 0); render(); }
    }

    /**
     * لنسخة التجربة (debug) فقط — لا تعمل في نسخة المتجر: تفتح صفحة معيّنة بأمر من أداة تصوير الواجهات
     * (tools/screens.py)، لأن أداة قراءة الأزرار تتعثر مع العدّاد الذي يتحدّث كل ثانية في الرئيسية.
     */
    private void debugShot() {
        if (!BuildConfig.DEBUG) return;
        Intent i = getIntent();
        if (i == null || !i.hasExtra("shotTab")) return;
        String role = i.getStringExtra("shotRole");
        if (role != null) Role.set(this, "m".equals(role));
        tab = i.getIntExtra("shotTab", 0);
        String dlg = i.getStringExtra("shotDlg");
        i.removeExtra("shotTab"); i.removeExtra("shotRole"); i.removeExtra("shotDlg");
        render();
        if ("dua".equals(dlg)) duaMenu();
        else if ("role".equals(dlg)) Role.ask(this, true, this::render);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Scheduler.scheduleNext(this);
        SyncJob.schedule(this);
        // إعلان بداية الشهر من المشرف: فحص خفيف عند فتح التطبيق
        new Thread(() -> {
            if (HijriLive.check(getApplicationContext())) runOnUiThread(() -> { if (!isFinishing()) render(); });
            TvLink.autoPublish(getApplicationContext());
            GlobalDeds.refreshIfStale(getApplicationContext());
        }).start();
        MosqueNews.schedule(this);
        Notify.scheduleAll(this);
        Notify.refreshOngoing(this);
        PrayerWidget.updateAll(this);
        if (pendingTab >= 0) { tab = pendingTab; pendingTab = -1; }
        render();
        debugShot();
        autoLocate();
        if (Store.state(this).getBoolean("setupDone", false) && DefaultAdhan.missing(cfg())) DefaultAdhan.ensure(this, this::render);
        new Thread(() -> QuranRadioActivity.prefetch(getApplicationContext())).start();
        new Thread(() -> Counter.registerOnce(getApplicationContext())).start();
        Updater.check(this);   // نسخة أحدث على Google Play؟
        h.removeCallbacks(tick);
        h.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(tick);
    }

    private void save() { Store.save(this); render(); }

    private void render() {
        if (tab < 0 || tab > 6) tab = 0;
        HomeUi.nav(this, tabBar, tab >= 4 ? parentTab() : tab, k -> { tab = k; render(); });
        tabBar.setPadding(tabBar.getPaddingLeft(), tabBar.getPaddingTop(), tabBar.getPaddingRight(), Ui.dp(this, 6) + navInset);
        tabBar.setElevation(Ui.dp(this, 8));
        topBar.setVisibility(tab == 0 ? View.GONE : View.VISIBLE);
        topTitle.setText(tab == 0 ? getString(R.string.app_name) : (tab >= 4 ? "→  " : "") + TAB_TITLES[tab]);
        topTitle.setOnClickListener(tab >= 4 ? v -> { tab = parentTab(); render(); } : null);
        content.removeAllViews();
        ScrollView sv = new ScrollView(this);
        LinearLayout box = Ui.vbox(this);
        int p = Ui.dp(this, 14);
        if (tab != 0) box.setPadding(p, p, p, p);
        sv.addView(box);
        content.addView(sv);
        countdown = null; cdLabel = null; cdAt = null; sunArc = null; heroTop = null;
        switch (tab) {
            case 0: home(box); break;
            case 1: mosque(box); break;
            case 2: sections(box); break;
            case 4: calendar(box); break;
            case 5: library(box); break;
            case 6: programTab(box); break;
            default: settings(box);
        }
        syncBack();
    }

    /** الصفحة الأم للصفحات الفرعية: برنامج المئذنة والأصوات يعودان لـ«جامعي» عند المسؤول، وإلا لـ«المزيد» */
    private int parentTab() { return (tab == 5 || tab == 6) && Role.manager(this) ? 1 : 2; }

    /** أندرويد 13+ (ومنه 16 الذي لا يستدعي onBackPressed): زر الرجوع يعود إلى «يومي» قبل الخروج */
    private Object backCb;
    private void syncBack() {
        if (Build.VERSION.SDK_INT < 33) return;
        android.window.OnBackInvokedDispatcher d = getOnBackInvokedDispatcher();
        if (tab != 0 && backCb == null) {
            android.window.OnBackInvokedCallback cb = () -> { tab = tab >= 4 ? parentTab() : 0; render(); };
            backCb = cb;
            d.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
        } else if (tab == 0 && backCb != null) {
            d.unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback) backCb);
            backCb = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (tab >= 4) { tab = parentTab(); render(); }
        else if (tab != 0) { tab = 0; render(); }
        else super.onBackPressed();
    }

    private Intent sec(String cat, String title) {
        return new Intent(this, SectionActivity.class).putExtra("cat", cat).putExtra("title", title);
    }

    private android.widget.Button eq(android.widget.Button b) { return Ui.eq(this, b); }

    private LinearLayout.LayoutParams eqLp() { return Ui.eqLp(this, 46); }

    /** فتح تبويب معيّن من شاشة أخرى (مثل الدليل المصوّر) */
    static int pendingTab = -1;
    static void openTab(android.app.Activity from, int t) {
        pendingTab = t;
        from.startActivity(new Intent(from, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    private static String shortHm(int m, boolean h24) { return Ui.hm(m, h24).replace(" ص", "").replace(" م", ""); }

    private View.OnClickListener go(Class<?> cls) { return v -> startActivity(new Intent(this, cls)); }

    /** دعاء اليوم حسب أيام الأسبوع، وليلة الجمعة كميل */
    private String[] duaOfDay(LocalDate d, int nowMin, int maghrib) {
        java.time.DayOfWeek w = d.getDayOfWeek();
        if (w == java.time.DayOfWeek.THURSDAY && nowMin >= maghrib) return new String[]{"E31", "دعاء كميل", "ليلة الجمعة"};
        switch (w) {
            case FRIDAY: return new String[]{"E34", "دعاء الندبة", "دعاء يوم الجمعة"};
            case SATURDAY: return new String[]{"K1", "دعاء يوم السبت", "دعاء اليوم"};
            case SUNDAY: return new String[]{"L1", "دعاء يوم الأحد", "دعاء اليوم"};
            case MONDAY: return new String[]{"M1", "دعاء يوم الاثنين", "دعاء اليوم"};
            case TUESDAY: return new String[]{"N1", "دعاء يوم الثلاثاء", "دعاء اليوم"};
            case WEDNESDAY: return new String[]{"O1", "دعاء يوم الأربعاء", "دعاء اليوم"};
            default: return new String[]{"Q1", "دعاء يوم الخميس", "دعاء اليوم"};
        }
    }

    // =================================================================== يومي (الرئيسية الجديدة)
    private void home(LinearLayout box) {
        Config c = cfg();
        Planner pl = Store.planner(this);
        LocalDate today = LocalDate.now();
        renderedDay = today;
        Hijri.HDate hd = pl.hijri().of(today);
        int[] tm = pl.dayTimes(today);
        int nowMin = LocalTime.now().getHour() * 60 + LocalTime.now().getMinute();
        int maghrib = tm[PrayerCalc.MAGHRIB];
        boolean eve = nowMin >= maghrib;   // بعد المغرب تبدأ الليلة التالية

        // ---------- الصورة العلوية
        String photo = (nowMin >= tm[PrayerCalc.ISHA] || nowMin < tm[PrayerCalc.FAJR]) ? "hero_night"
                : (nowMin >= tm[PrayerCalc.SUNRISE] + 30 && nowMin < tm[PrayerCalc.ASR]) ? "hero_morning" : "hero_dusk";
        FrameLayout hero = new FrameLayout(this);
        android.widget.ImageView img = new android.widget.ImageView(this);
        img.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        img.setImageResource(getResources().getIdentifier(photo, "drawable", getPackageName()));
        img.setContentDescription("مرقد أمير المؤمنين علي عليه السلام");
        hero.addView(img, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View shade = new View(this);
        shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.argb(150, 8, 20, 16), Color.argb(40, 8, 20, 16), Color.argb(60, 8, 20, 16), Color.argb(150, 8, 20, 16)}));
        hero.addView(shade, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout over = Ui.vbox(this);
        heroTop = over;
        over.setPadding(Ui.dp(this, 18), Ui.dp(this, 14) + insetTop, Ui.dp(this, 18), 0);
        LinearLayout tr = Ui.hbox(this);
        tr.setGravity(Gravity.TOP);
        LinearLayout dates = Ui.vbox(this);
        String dateLine = (eve ? "ليلة " + Ui.weekday(today.plusDays(1).getDayOfWeek()) : Ui.weekday(today.getDayOfWeek()))
                + " " + HomeUi.ar(String.valueOf((eve ? pl.hijri().of(today.plusDays(1)) : hd).d)) + " "
                + Hijri.fullName((eve ? pl.hijri().of(today.plusDays(1)) : hd).m);
        TextView dt = Ui.text(this, dateLine, 30, true, Color.WHITE);
        dt.setTextColor(Color.WHITE);
        dt.setTypeface(Fonts.file(this, "amiri_bold"));
        dt.setMaxLines(1);
        dt.setAutoSizeTextTypeUniformWithConfiguration(16, Math.round(32 * Math.min(1.1f, Ui.scale)), 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        dt.setShadowLayer(Ui.dp(this, 4), 0, 0, Color.argb(140, 0, 0, 0));
        dates.addView(dt, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 46 * Math.min(1.1f, Ui.scale))));
        TextView gd = Ui.text(this, HomeUi.ar(today.getDayOfMonth() + " " + Ui.GMONTHS[today.getMonthValue() - 1]) + (c.city == null || c.city.isEmpty() ? "" : " · " + c.city), 17, false, Color.WHITE);
        gd.setTextColor(Color.argb(235, 255, 255, 255));
        gd.setShadowLayer(Ui.dp(this, 3), 0, 0, Color.argb(140, 0, 0, 0));
        dates.addView(gd);
        tr.addView(dates, Ui.weight(1));
        FrameLayout set = new FrameLayout(this);
        set.setBackground(HomeUi.rounded(this, Color.argb(50, 255, 255, 255), 22));
        set.addView(HomeUi.icon(this, "sliders", Color.WHITE, 22), new FrameLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22), Gravity.CENTER));
        set.setContentDescription("الضبط");
        set.setOnClickListener(v -> { tab = 3; render(); });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44));
        slp.setMargins(Ui.dp(this, 10), 0, 0, 0);
        tr.addView(set, slp);
        over.addView(tr);

        FrameLayout arcBox = new FrameLayout(this);
        sunArc = new HomeUi.SunArc(this);
        sunArc.sunrise = tm[PrayerCalc.SUNRISE]; sunArc.dhuhr = tm[PrayerCalc.DHUHR]; sunArc.asr = tm[PrayerCalc.ASR]; sunArc.maghrib = maghrib; sunArc.now = nowMin;
        sunArc.lSunrise = HomeUi.ar("الشروق " + shortHm(tm[PrayerCalc.SUNRISE], c.use24h));
        sunArc.lDhuhr = HomeUi.ar("الظهر " + shortHm(tm[PrayerCalc.DHUHR], c.use24h));
        sunArc.lAsr = HomeUi.ar("العصر " + shortHm(tm[PrayerCalc.ASR], c.use24h));
        sunArc.lMaghrib = HomeUi.ar("المغرب " + shortHm(maghrib, c.use24h));
        arcBox.addView(sunArc, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        sunArc.numFace = Fonts.file(this, "amiri_bold");
        // ارتفاع القوس يتبع عرض الشاشة فلا تبقى مساحة فارغة فوقه في الهواتف الضيقة
        int arcH = (getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 36)) / 2 + Ui.dp(this, 40);
        over.addView(arcBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, arcH));
        hero.addView(over, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(hero, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, insetTop + Ui.dp(this, 14 + 74 * Math.min(1.1f, Ui.scale) + 44) + arcH));

        // ---------- اللوح السفلي (يعلو الصورة قليلاً)
        LinearLayout panel = Ui.vbox(this);
        android.graphics.drawable.GradientDrawable pg = new android.graphics.drawable.GradientDrawable();
        pg.setColor(Ui.BG);
        float r = Ui.dp(this, 28);
        pg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        panel.setBackground(pg);
        panel.setPadding(Ui.dp(this, 16), Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = -Ui.dp(this, 30);
        box.addView(panel, plp);

        // ---------- شريط المواقيت: مربّعات كبيرة تتمرر جانبياً، والصلاة القادمة مميّزة ويبدأ الشريط عندها
        int[] five = {PrayerCalc.FAJR, PrayerCalc.DHUHR, PrayerCalc.ASR, PrayerCalc.MAGHRIB, PrayerCalc.ISHA};
        int nextIdx = -1;
        for (int k : five) if (nextIdx < 0 && tm[k] > nowMin) nextIdx = k;
        if (nextIdx < 0) nextIdx = PrayerCalc.FAJR;
        android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setClipToPadding(false);
        LinearLayout strip = Ui.hbox(this);
        strip.setPadding(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 6));
        int[] seven = {PrayerCalc.FAJR, PrayerCalc.SUNRISE, PrayerCalc.DHUHR, PrayerCalc.ASR, PrayerCalc.MAGHRIB, PrayerCalc.ISHA, PrayerCalc.MIDNIGHT};
        View nextCard = null;
        for (int k : seven) {
            boolean on = k == nextIdx;
            boolean minor = k == PrayerCalc.SUNRISE || k == PrayerCalc.MIDNIGHT;
            LinearLayout col = Ui.vbox(this);
            col.setGravity(Gravity.CENTER);
            col.setBackground(HomeUi.rounded(this, on ? Ui.GREEN : Ui.CARD, 18));
            col.setElevation(Ui.dp(this, 2));
            col.setPadding(Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10));
            TextView n = Ui.text(this, k == PrayerCalc.MIDNIGHT ? "منتصف الليل" : PrayerCalc.NAMES[k], 15, on, on ? Color.argb(230, 255, 255, 255) : Ui.MUTED);
            n.setGravity(Gravity.CENTER);
            n.setMaxLines(1);
            TextView t = Ui.text(this, HomeUi.ar(shortHm(tm[k], c.use24h)), 27, true, on ? Color.WHITE : minor ? Ui.MUTED : Ui.INK);
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(1);
            t.setAutoSizeTextTypeUniformWithConfiguration(14, Math.round(27 * Math.min(1.25f, Ui.scale)), 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            col.addView(n, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            col.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 38 * Math.min(1.25f, Ui.scale))));
            if (on) {
                TextView q = Ui.text(this, "القادمة", 11, true, Color.parseColor("#F3DC9A"));
                q.setGravity(Gravity.CENTER);
                col.addView(q);
                nextCard = col;
            }
            col.setOnClickListener(v -> startActivity(new Intent(this, ImsakiyaActivity.class)));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(this, 92 * Math.min(1.2f, Ui.scale)), ViewGroup.LayoutParams.MATCH_PARENT);
            clp.setMargins(Ui.dp(this, 5), 0, Ui.dp(this, 5), 0);
            strip.addView(col, clp);
        }
        hsv.addView(strip);
        panel.addView(hsv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final View nc = nextCard;
        if (nc != null) hsv.post(() -> {
            int x = nc.getLeft() - (hsv.getWidth() - nc.getWidth()) / 2;
            hsv.scrollTo(Math.max(0, x), 0);
        });
        TextView swipe = Ui.text(this, "‹ اسحب لترى باقي الأوقات · اضغط على أي وقت للإمساكية", 12, false, Ui.MUTED);
        swipe.setPadding(Ui.dp(this, 4), Ui.dp(this, 2), Ui.dp(this, 4), Ui.dp(this, 4));
        panel.addView(swipe);

        // في شهر رمضان: بطاقة عدّاد الصلوات في الأعلى
        if (hd.m == 9) {
            LinearLayout sc = HomeUi.card(this);
            sc.setOrientation(LinearLayout.HORIZONTAL);
            sc.setGravity(Gravity.CENTER_VERTICAL);
            int sp = Ui.dp(this, 14);
            sc.setPadding(sp, sp, sp, sp);
            TextView st = Ui.text(this, "💚 الصلاة على محمد وآل محمد\nصلواتك اليوم: " + HomeUi.ar(String.valueOf(Race.today(this))) + " · شارك جامعك في سباق الخير", 15, true, Ui.GREEN);
            sc.addView(st, Ui.weight(1));
            sc.addView(Ui.primary(this, "صلِّ", v -> startActivity(new Intent(this, SalawatActivity.class))));
            sc.setOnClickListener(v -> startActivity(new Intent(this, SalawatActivity.class)));
            panel.addView(sc);
        }

        // الأذان على هاتفي: حالته بسطر واحد، وبضغطة يُفعَّل أو يُعدَّل
        int onN = 0;
        AudioItem mu = null;
        for (int k : PrayerCalc.ADHAN_PRAYERS) if (c.adhanOn[k]) { onN++; if (mu == null) mu = c.audio(c.adhanAudio[k]); }
        // ما ينقص الهاتف ليرفع الأذان بدقة: سطر واحد هادئ بدل التحذيرات الحمراء
        if (onN > 0 || !c.programs.isEmpty()) fixRow(panel, c);

        String np = PlayerService.nowPlaying;
        if (np != null) {
            LinearLayout pc = HomeUi.card(this);
            TextView stop = Ui.text(this, "■ إيقاف", 16, true, Ui.RED);
            stop.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
            stop.setOnClickListener(v -> { PlayerService.stop(this); h.postDelayed(this::render, 400); });
            pc.addView(HomeUi.listRow(this, "speaker", Ui.GREEN, "يعمل الآن", np, stop, null));
            panel.addView(pc);
        }

        // ---------- الأقسام: ستة أزرار كبيرة أول ما يُرى (جامعي والمزيد في الشريط السفلي)
        android.content.SharedPreferences rp = getSharedPreferences("reader", MODE_PRIVATE);
        int ls = rp.getInt("lastS", 0), la = rp.getInt("lastA", 0);
        String sname = "";
        try { if (ls > 0) sname = Content.surahs(this).get(ls - 1).name; } catch (Exception ignored) { }
        final int fs = ls, fa = la;
        String[] dua = duaOfDay(today, nowMin, maghrib);
        panel.addView(HomeUi.sectionTitle(this, "الأقسام"));
        HomeUi.bigGrid(this, panel, new Object[][]{
                {"cal", "المواقيت", "والتقويم الهجري والإمساكية", (View.OnClickListener) v -> { tab = 4; render(); }, false},
                {"quran", "القرآن الكريم", ls > 0 ? HomeUi.ar("استكمال: " + sname + " " + la) : "القرآن الكريم",
                        (View.OnClickListener) v -> startActivity(fs > 0 ? new Intent(this, ReaderActivity.class).putExtra("surah", fs).putExtra("ayah", fa)
                                : sec(SectionActivity.QURAN, "القرآن الكريم")), false},
                {"dua", "الأدعية والزيارات", dua[1], (View.OnClickListener) v -> duaMenu(), false},
                {"qibla", "القبلة", "اتجاه الكعبة المشرفة", go(QiblaActivity.class), false},
                {"tasbih", "المسبحة", "التسبيح وأورادي اليومية", go(TasbihActivity.class), false},
                {"users", "الختمة الجماعية", "استلم جزءاً واقرأه", go(GlobalKhatmaActivity.class), false}});

        // ---------- سطر الأذان على هاتفي
        LinearLayout adc = HomeUi.card(this);
        adc.addView(HomeUi.listRow(this, "bell", onN > 0 ? Ui.GREEN : Ui.RED, "الأذان على هاتفي",
                onN > 0 ? "مفعّل لـ " + HomeUi.ar(String.valueOf(onN)) + (onN >= 3 && onN <= 10 ? " أوقات" : " وقت") + (mu != null ? " · " + mu.title : "")
                        : "غير مفعّل — اضغط لتفعيله",
                HomeUi.icon(this, "chev", Ui.MUTED, 18), v -> adhanQuick()));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.setMargins(0, Ui.dp(this, 14), 0, Ui.dp(this, 4));
        panel.addView(adc, alp);

        // ---------- اليوم: المناسبة القادمة ودعاء اليوم (القرآن الكريم صار زراً في الأقسام)
        panel.addView(HomeUi.sectionTitle(this, "اليوم"));
        LinearLayout today_ = HomeUi.card(this);
        HEvent ev = null; int evIn = 0;
        for (int d = 0; d <= 30 && ev == null; d++) {
            List<HEvent> l = pl.eventsOn(today.plusDays(d));
            if (!l.isEmpty()) { ev = l.get(0); evIn = d; }
        }
        if (ev != null) {
            Hijri.HDate ed = pl.hijri().of(today.plusDays(evIn));
            String when = evIn == 0 ? "اليوم" : evIn == 1 ? "غداً" : evIn == 2 ? "بعد يومين" : "بعد " + HomeUi.ar(String.valueOf(evIn)) + (evIn <= 10 ? " أيام" : " يوماً");
            int tint = ev.type == 2 ? Ui.RED : HomeUi.ACCENT;
            today_.addView(HomeUi.listRow(this, ev.type == 2 ? "flag" : "star", tint, ev.title,
                    HomeUi.ar(String.valueOf(ed.d)) + " " + Hijri.fullName(ed.m) + " · " + when, null, v -> { tab = 4; render(); }));
            today_.addView(HomeUi.line(this));
        }
        today_.addView(HomeUi.listRow(this, "dua", Ui.GREEN, dua[1], dua[2],
                HomeUi.playButton(this, v -> startActivity(new Intent(this, ReaderActivity.class).putExtra("id", dua[0]))),
                v -> startActivity(new Intent(this, ReaderActivity.class).putExtra("id", dua[0]))));
        panel.addView(today_);
        updateCountdown();
    }

    // =================================================================== جامعي
    private void mosque(LinearLayout box) {
        if (Role.manager(this)) managerHome(box); else worshipperHome(box);
    }

    /** صفحة «جامعي» لمسؤول الجامع: الحالة بلمحة، ثم «ماذا تريد أن تفعل؟» بستة أزرار كبيرة */
    private void managerHome(LinearLayout box) {
        Config c = cfg();
        String my = MosqueNews.myCode(this);
        String name = MosqueTvActivity.mosqueName(this);
        LinearLayout hc = HomeUi.card(this);
        hc.setBackground(HomeUi.rounded(this, Ui.GREEN, 20));
        int hp = Ui.dp(this, 16);
        hc.setPadding(hp, hp, hp, hp);
        TextView hn = Ui.text(this, name.isEmpty() ? "جامعي" : name, 20, true, Color.WHITE);
        hc.addView(hn);
        hc.addView(Ui.text(this, my.isEmpty() ? "لم يُسجَّل الجامع بعد" : "رقم جامعك: " + HomeUi.ar(my) + "  ·  يعطى للمصلّين ولشاشة الجامع", 15, false, Color.argb(225, 255, 255, 255)));
        box.addView(hc);

        if (my.isEmpty()) {
            // من اختار «مسؤول جامع» ولم يسجّل جامعاً بعد: التسجيل أو الرجوع إلى وضع المصلّي
            LinearLayout rc = HomeUi.card(this);
            rc.setPadding(hp, hp, hp, hp);
            rc.addView(Ui.text(this, "لم تسجّل جامعاً بعد", 18, true, Ui.INK));
            rc.addView(Ui.text(this, "سجّل جامعك ليحصل على رقم من ٦ خانات يتابعه به المصلّون وتعمل به شاشة الجامع. "
                    + "وإن لم تكن مسؤول جامع فارجع إلى وضع المصلّي، ولن يتغيّر شيء من إعداداتك.", 14, false, Ui.MUTED));
            LinearLayout br = Ui.hbox(this);
            br.addView(Ui.primary(this, "تسجيل الجامع", v -> startActivity(new Intent(this, MosqueNewsActivity.class))), Ui.weight(1));
            br.addView(Ui.button(this, "الرجوع إلى وضع المصلّي", v -> { Role.set(this, false); render(); }), Ui.weight(1));
            rc.addView(br);
            box.addView(rc);
        }

        // الحالة بلمحة: المئذنة، الأذان القادم، الشاشة
        int onN = 0;
        for (int k : PrayerCalc.ADHAN_PRAYERS) if (c.adhanOn[k]) onN++;
        long nextAt = Store.state(this).getLong("nextAt", 0);
        boolean tvOn = Store.state(this).getLong("tvPubAt", 0) != 0;
        LinearLayout st = Ui.hbox(this);
        st.addView(stat("المئذنة", onN > 0 ? "✓ تعمل" : "متوقفة", onN > 0), Ui.weight(1));
        st.addView(stat("المنبّه القادم", nextAt > 0 ? Ui.time(nextAt, c.use24h) : "—", true), Ui.weight(1));
        st.addView(stat("الشاشة", tvOn ? "✓ تعمل" : "غير مشغّلة", tvOn), Ui.weight(1));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMargins(0, Ui.dp(this, 10), 0, 0);
        box.addView(st, slp);

        // سباق الخير: زر ذهبي واضح، يفتح صفحة المشاركة والترتيب
        LinearLayout race = Ui.hbox(this);
        race.setGravity(Gravity.CENTER_VERTICAL);
        race.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TR_BL,
                new int[]{Color.parseColor("#7A5A00"), Color.parseColor("#B8860B")}));
        ((android.graphics.drawable.GradientDrawable) race.getBackground()).setCornerRadius(Ui.dp(this, 20));
        race.setElevation(Ui.dp(this, 2));
        race.setPadding(hp, hp, hp, hp);
        race.addView(HomeUi.icon(this, "trophy", Color.WHITE, 36));
        LinearLayout rt = Ui.vbox(this);
        rt.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
        rt.addView(Ui.text(this, "سباق الخير بين الجوامع", 18, true, Color.WHITE));
        rt.addView(Ui.text(this, my.isEmpty() ? "يشارك بعد تسجيل الجامع"
                : Race.enabledCached(this, my) ? "جامعكم مشارك ✓ — اضغط لعرض الترتيب" : "جامعكم غير مشارك — اضغط للمشاركة", 14, false, Color.argb(235, 255, 255, 255)));
        race.addView(rt, Ui.weight(1));
        race.addView(HomeUi.icon(this, "chev", Color.WHITE, 20));
        race.setClickable(true);
        race.setFocusable(true);
        race.setOnClickListener(v -> startActivity(new Intent(this, RaceActivity.class)));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.setMargins(0, Ui.dp(this, 12), 0, 0);
        box.addView(race, rlp);

        if (!my.isEmpty()) {
            // توثيق رقم هاتف المسؤول
            String vs = Verify.cached(this, my);
            LinearLayout vc = HomeUi.card(this);
            vc.addView(HomeUi.listRow(this, "phone", Verify.OK.equals(vs) ? Ui.GREEN : Ui.RED, "رقم هاتف المسؤول: " + Verify.label(vs),
                    Verify.OK.equals(vs) ? "مرتبط بالجامع" : "وثّقه برسالة واتساب واحدة لتفعيل الإعلانات والسباق",
                    HomeUi.icon(this, "chev", Ui.MUTED, 18), v -> startActivity(new Intent(this, VerifyActivity.class))));
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            vlp.setMargins(0, Ui.dp(this, 12), 0, 0);
            box.addView(vc, vlp);
            if (!Verify.OK.equals(vs)) { android.content.Context app = getApplicationContext(); new Thread(() -> Verify.fetch(app, my)).start(); }
        }
        box.addView(HomeUi.sectionTitle(this, "ماذا تريد أن تفعل؟"));
        // قبل تسجيل الجامع تظهر الأدوات باهتة ليعرف ما ينتظره، وتطلب التسجيل عند الضغط
        boolean reg = !my.isEmpty();
        LinearLayout tools = Ui.vbox(this);
        HomeUi.bigGrid(this, tools, new Object[][]{
                {"users", "نعي وفاتحة", "يُبثّ في المئذنة ويظهر على الشاشة", need(reg, go(NaeiActivity.class)), reg},
                {"image", "بطاقة دعوة", "أو نعي أو ترحيب", need(reg, go(PosterListActivity.class)), false},
                {"bell", "إعلان للمصلّين", "يصلهم إشعاراً", need(reg, go(MosqueNewsActivity.class)), false},
                {"bookopen", "ختمة الجامع", "الأجزاء والإهداء", need(reg, go(MosqueKhatmaActivity.class)), false},
                {"tv", "عرض الشاشة", "على التلفاز", need(reg, go(TvWizardActivity.class)), false},
                {"speaker", "برنامج المئذنة", "الأذان والأدعية والقرآن", (View.OnClickListener) v -> { tab = 6; render(); }, false}});
        if (!reg) tools.setAlpha(0.55f);
        box.addView(tools);
        if (!reg) {
            TextView nt = Ui.text(this, "تعمل هذه الأدوات بعد تسجيل الجامع", 13, false, Ui.MUTED);
            nt.setGravity(Gravity.CENTER);
            nt.setPadding(0, Ui.dp(this, 8), 0, 0);
            box.addView(nt);
        }

        LinearLayout more = HomeUi.card(this);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.setMargins(0, Ui.dp(this, 14), 0, 0);
        more.addView(HomeUi.listRow(this, "tv", Ui.GREEN, "عرض شاشة الجامع على هذا الجهاز", "المواقيت والإقامة والختمة والنعي",
                HomeUi.icon(this, "chev", Ui.MUTED, 18), v -> startActivity(new Intent(this, TvWizardActivity.class).putExtra("here", true))));
        more.addView(HomeUi.line(this));
        more.addView(HomeUi.listRow(this, "music", Ui.GREEN, "الأصوات والمؤذنون", "الملفات المنزّلة وإضافة صوت من الهاتف",
                HomeUi.icon(this, "chev", Ui.MUTED, 18), v -> { tab = 5; render(); }));
        more.addView(HomeUi.line(this));
        more.addView(HomeUi.listRow(this, "headphones", Ui.GREEN, "الختمة المسموعة", "تلاوة القرآن كاملاً عبر المئذنة",
                HomeUi.icon(this, "chev", Ui.MUTED, 18), go(QuranRadioActivity.class)));
        more.addView(HomeUi.line(this));
        more.addView(HomeUi.listRow(this, "doc", Ui.GREEN, "تقرير اليوم", "ما رُفع اليوم في المئذنة",
                HomeUi.icon(this, "chev", Ui.MUTED, 18), v -> showReport()));
        more.addView(HomeUi.line(this));
        more.addView(HomeUi.listRow(this, "play", Ui.GREEN, "الدليل المصوّر للجامع", "ربط المكبّر والشاشة خطوة بخطوة",
                HomeUi.icon(this, "chev", Ui.MUTED, 18), v -> startActivity(new Intent(this, GuideActivity.class))));
        box.addView(more, mlp);
        warnings(box, c);
    }

    /** أداة تحتاج جامعاً مسجّلاً: قبل التسجيل تشرح ذلك بدل أن تفتح */
    private View.OnClickListener need(boolean reg, View.OnClickListener l) {
        return reg ? l : v -> new android.app.AlertDialog.Builder(this).setTitle("سجّل جامعك أولاً")
                .setMessage("تعمل هذه الأداة بعد تسجيل الجامع، فيحصل على رقم من ٦ خانات يتابعه به المصلّون وتعمل به الشاشة.")
                .setPositiveButton("تسجيل الجامع", (d, w) -> startActivity(new Intent(this, MosqueNewsActivity.class)))
                .setNegativeButton("رجوع", null).show();
    }

    private LinearLayout stat(String label, String value, boolean ok) {
        LinearLayout v = Ui.vbox(this);
        v.setGravity(Gravity.CENTER);
        v.setBackground(HomeUi.rounded(this, Ui.CARD, 14));
        int p = Ui.dp(this, 8);
        v.setPadding(p, p, p, p);
        TextView l = Ui.text(this, label, 12, false, Ui.MUTED);
        l.setGravity(Gravity.CENTER);
        TextView t = Ui.text(this, HomeUi.ar(value), 15, true, ok ? Ui.GREEN : Ui.RED);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(1);
        v.addView(l);
        v.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
        v.setLayoutParams(lp);
        return v;
    }

    /** صفحة «جامعي» للمصلّي: الجامع الذي يتابعه، وإعلاناته وختمته */
    private void worshipperHome(LinearLayout box) {
        List<String> fl = MosqueNews.followed(this);
        LinearLayout hc = HomeUi.card(this);
        int hp = Ui.dp(this, 16);
        hc.setPadding(hp, hp, hp, hp);
        if (fl.isEmpty()) {
            hc.addView(Ui.text(this, "تابع جامعك", 20, true, Ui.GREEN));
            hc.addView(Ui.text(this, "اطلب «رقم الجامع» من مسؤول جامعك (٦ خانات)، ثم أدخله هنا لتصلك إعلاناته وأخبار الفاتحة، "
                    + "وتشارك في ختمته.", 15, false, Ui.INK));
            hc.addView(Ui.primary(this, "إدخال رقم الجامع", v -> startActivity(new Intent(this, MosqueNewsActivity.class))));
        } else {
            hc.addView(Ui.text(this, fl.size() == 1 ? "الجامع الذي تتابعه" : "الجوامع التي تتابعها", 14, false, Ui.MUTED));
            hc.addView(Ui.text(this, HomeUi.ar(String.valueOf(fl.size())) + (fl.size() == 1 ? " جامع" : " جوامع") + " · اضغط «إعلانات جامعي» لعرضها", 17, true, Ui.GREEN));
        }
        box.addView(hc);
        box.addView(HomeUi.sectionTitle(this, "جامعي"));
        HomeUi.bigGrid(this, box, new Object[][]{
                {"bell", "إعلانات جامعي", "الفاتحة والمجالس والمواعيد", go(MosqueNewsActivity.class), true},
                {"bookopen", "ختمة الجامع", "استلم جزءاً واقرأه", go(MosqueKhatmaActivity.class), false},
                {"heart", "عدّاد الصلوات", "صلواتك اليوم: " + HomeUi.ar(String.valueOf(Race.today(this))) + " · المجموع: " + HomeUi.ar(String.valueOf(Race.myAll(this))), go(SalawatActivity.class), false}});
        LinearLayout rc = HomeUi.card(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 16), 0, 0);
        rc.addView(HomeUi.listRow(this, "tv", Ui.GREEN, "عرض شاشة الجامع على هذا الجهاز", "لجهاز أندرويد TV أو لوحي في الجامع، برقم الجامع",
                HomeUi.icon(this, "chev", Ui.MUTED, 18), v -> startActivity(new Intent(this, TvWizardActivity.class).putExtra("here", true))));
        box.addView(rc, lp);
        // سطر صغير بدل الزر الكبير: يدلّ المسؤول على الإعدادات ولا يشغل المصلّي
        TextView hint = Ui.text(this, "مسؤول جامع؟ غيّر طريقة الاستخدام من الإعدادات", 12, false, Ui.MUTED);
        hint.setGravity(android.view.Gravity.CENTER);
        hint.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 6));
        hint.setOnClickListener(v -> Role.ask(this, true, this::render));
        box.addView(hint);
    }

    /** الأذان والبرنامج على هذا الهاتف: جدول اليوم والتجربة والبرامج (للجميع) */
    private void programTab(LinearLayout box) {
        Config c = cfg();
        Planner pl = Store.planner(this);
        LocalDate today = LocalDate.now();
        warnings(box, c);

        box.addView(HomeUi.sectionTitle(this, "جدول التشغيل لليوم"));
        LinearLayout sched = HomeUi.card(this);
        int p = Ui.dp(this, 16);
        sched.setPadding(p, p, p, p);
        List<Planner.Slot> slots = pl.day(today, true);
        if (slots.isEmpty()) sched.addView(Ui.text(this, "لا يوجد شيء مجدول. فعّل الأذان واختر المؤذن من «الضبط»، وأضف البرامج من قسم «البرنامج» أدناه.", 15, false, Ui.MUTED));
        for (Planner.Slot s : slots) {
            String line = Ui.time(s.start, c.use24h) + "  —  " + s.title;
            TextView t = Ui.text(this, line, 16, s.kind == Planner.ADHAN, s.skipped ? Ui.MUTED : (s.kind == Planner.ADHAN ? Ui.GREEN : Color.BLACK));
            t.setPadding(0, Ui.dp(this, 5), 0, 0);
            sched.addView(t);
            String sub = s.kind == Planner.PROGRAM ? ("حتى " + Ui.time(s.end(), c.use24h) + (s.note.isEmpty() ? "" : " · " + s.note)) : "";
            if (!sub.isEmpty()) sched.addView(Ui.text(this, "      " + sub, 13, false, s.skipped ? Ui.RED : Ui.MUTED));
        }
        long nextAt = Store.state(this).getLong("nextAt", 0);
        if (nextAt > 0) {
            sched.addView(Ui.divider(this));
            sched.addView(Ui.text(this, "المنبّه القادم: " + Store.state(this).getString("nextTitle", "") + " — "
                    + Ui.time(nextAt, c.use24h) + (dayOf(nextAt).equals(today) ? "" : " (غداً أو لاحقاً)"), 14, false, Ui.MUTED));
        }
        box.addView(sched);

        HomeUi.actionRow(this, box,
                HomeUi.action(this, "pause", "إيقاف الصوت", Ui.RED, v -> PlayerService.stop(this)),
                HomeUi.action(this, "play", "تجربة الأذان", Ui.GREEN, v -> {
                    AudioItem a = null;
                    for (int k : PrayerCalc.ADHAN_PRAYERS) if (a == null) a = c.audio(c.adhanAudio[k]);
                    if (a == null) Ui.info(this, "تجربة", "لم يتم اختيار صوت الأذان بعد (الضبط ← الأذان).");
                    else PlayerService.test(this, "تجربة الأذان", a.id);
                }));
        String np = PlayerService.nowPlaying;
        if (np != null) box.addView(Ui.text(this, "يعمل الآن: " + np, 15, true, Ui.GOLD));

        box.addView(HomeUi.sectionTitle(this, "البرنامج: أدعية وقرآن بعد الأذان أو في أوقات تختارها"));
        programs(box);
    }

    /** الأدعية والزيارات وما يتصل بها في قائمة واحدة واضحة */
    private void duaMenu() {
        String[][] it = {{"dua", "الأدعية"}, {"ziyarat", "الزيارات"}, {"munajat", "المناجاة"}, {"sahifa", "الصحيفة السجادية"},
                {"aamal", "الأعمال والمناسبات"}, {"taqibat", "تعقيبات الصلاة"}};
        String[] names = new String[it.length];
        for (int i = 0; i < it.length; i++) names[i] = it[i][1];
        new android.app.AlertDialog.Builder(this).setTitle("الأدعية والزيارات")
                .setItems(names, (d, w) -> startActivity(sec(it[w][0], it[w][1]))).setNegativeButton("رجوع", null).show();
    }

    /** الأذان على الهاتف: إن كان مفعّلاً تُفتح إعداداته، وإلا يُفعَّل بخطوة واحدة */
    private void adhanQuick() {
        Config c = cfg();
        boolean any = false;
        for (int k : PrayerCalc.ADHAN_PRAYERS) any |= c.adhanOn[k];
        if (any) { tab = 3; render(); return; }
        new android.app.AlertDialog.Builder(this).setTitle("تفعيل الأذان على هاتفي")
                .setItems(new String[]{"الفجر والظهر والمغرب (مع الجمع بين الصلاتين)", "الأوقات الخمسة"}, (d, w) -> {
                    for (int k : PrayerCalc.ADHAN_PRAYERS)
                        c.adhanOn[k] = w == 1 || k == PrayerCalc.FAJR || k == PrayerCalc.DHUHR || k == PrayerCalc.MAGHRIB;
                    Store.save(this);
                    DefaultAdhan.ensure(this, () -> {
                        render();
                        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
                        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) requestExactAlarms();
                        else Toast.makeText(this, "فُعّل الأذان. يمكنك تغيير المؤذن من «الضبط».", Toast.LENGTH_LONG).show();
                    });
                }).setNegativeButton("رجوع", null).show();
    }

    // =================================================================== الأبواب
    private void sections(LinearLayout box) {
        // مربّع البحث أولاً: الناس تعرف اسم الدعاء لا القسم الذي هو فيه
        LinearLayout sb = Ui.hbox(this);
        sb.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.GradientDrawable sg = HomeUi.rounded(this, Ui.CARD, 22);
        sg.setStroke(Math.max(2, Ui.dp(this, 2)), Ui.GREEN);
        sb.setBackground(sg);
        int sp = Ui.dp(this, 14);
        sb.setPadding(sp, sp, sp, sp);
        sb.addView(HomeUi.icon(this, "search", Ui.GREEN, 24));
        TextView sh = Ui.text(this, "ابحث: دعاء كميل، سورة يس، زيارة عاشوراء…", 17, false, Ui.MUTED);
        sh.setPadding(Ui.dp(this, 12), 0, 0, 0);
        sb.addView(sh, Ui.weight(1));
        sb.setClickable(true);
        sb.setFocusable(true);
        sb.setOnClickListener(v -> startActivity(new Intent(this, SearchActivity.class)));
        LinearLayout.LayoutParams sbl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbl.setMargins(0, 0, 0, Ui.dp(this, 6));
        box.addView(sb, sbl);
        // كل قسم في مكان واحد فقط. أدوات إدارة الجامع في «جامعي» عند المسؤول، والصلوات على محمد وآل محمد في «جامعي» لأنها تُحسب للجامع
        HomeUi.group(this, box, "الأذان والبرنامج على هاتفي", new Object[][]{
                {"bell", "الأذان", (View.OnClickListener) v -> adhanQuick()},
                {"speaker", "برنامج التشغيل", (View.OnClickListener) v -> { tab = 6; render(); }},
                {"music", "الأصوات والمؤذنون", (View.OnClickListener) v -> { tab = 5; render(); }}});
        // الختمة المسموعة: للمسؤول في «جامعي» فقط، وللمصلّي هنا
        Object[][] quranItems = Role.manager(this) ? new Object[][]{
                {"quran", "القرآن الكريم", (View.OnClickListener) v -> startActivity(sec(SectionActivity.QURAN, "القرآن الكريم"))},
                {"list", "الأجزاء والأحزاب", go(QuranPartsActivity.class)},
                {"search", "البحث في القرآن", go(QuranSearchActivity.class)},
                {"bookopen", "الوقف والضبط", go(QuranGuideActivity.class)}} : new Object[][]{
                {"quran", "القرآن الكريم", (View.OnClickListener) v -> startActivity(sec(SectionActivity.QURAN, "القرآن الكريم"))},
                {"list", "الأجزاء والأحزاب", go(QuranPartsActivity.class)},
                {"search", "البحث في القرآن", go(QuranSearchActivity.class)},
                {"bookopen", "الوقف والضبط", go(QuranGuideActivity.class)},
                {"headphones", "الختمة المسموعة", go(QuranRadioActivity.class)}};
        HomeUi.group(this, box, "القرآن الكريم", quranItems);
        HomeUi.group(this, box, "الأدعية والذكر", new Object[][]{
                {"dua", "الأدعية", (View.OnClickListener) v -> startActivity(sec("dua", "الأدعية"))},
                {"pin", "الزيارات", (View.OnClickListener) v -> startActivity(sec("ziyarat", "الزيارات"))},
                {"heart", "المناجاة", (View.OnClickListener) v -> startActivity(sec("munajat", "المناجاة"))},
                {"doc", "الصحيفة السجادية", (View.OnClickListener) v -> startActivity(sec("sahifa", "الصحيفة السجادية"))},
                {"star", "الأعمال والمناسبات", (View.OnClickListener) v -> startActivity(sec("aamal", "الأعمال والمناسبات"))},
                {"repeat", "تعقيبات الصلاة", (View.OnClickListener) v -> startActivity(sec("taqibat", "تعقيبات الصلاة"))},
                {"heart", "عدّاد الصلوات", go(SalawatActivity.class)},
                {"tasbih", "المسبحة والأوراد", go(TasbihActivity.class)},
                {"check", "الصلاة والنوافل", (View.OnClickListener) v -> startActivity(sec("salat", "الصلاة والنوافل"))},
                {"sun", "الباقيات الصالحات", (View.OnClickListener) v -> startActivity(sec("baqiyat", "الباقيات الصالحات"))}});
        HomeUi.group(this, box, "المواقيت والتقويم", new Object[][]{
                {"cal", "التقويم الهجري", (View.OnClickListener) v -> { tab = 4; render(); }},
                {"moon", "إمساكية رمضان", go(ImsakiyaActivity.class)},
                {"convert", "محوّل التاريخ", go(DateConvertActivity.class)},
                {"qibla", "اتجاه القبلة", go(QiblaActivity.class)},
                {"sun", "صلاة الآيات", go(AyatActivity.class)}});
        HomeUi.group(this, box, "العبادات والأحكام", new Object[][]{
                {"clock", "عدّاد الركعات", go(RakaActivity.class)},
                {"chart", "سجل القضاء", go(FaraidActivity.class)},
                {"kaaba", "مناسك الحج", (View.OnClickListener) v -> HajjActivity.openKind(this, "hajj")},
                {"walk", "مناسك العمرة", (View.OnClickListener) v -> HajjActivity.openKind(this, "umrah")},
                {"repeat", "الطواف والسعي", go(TawafActivity.class)},
                {"info", "الاستفتاءات الشرعية", go(IstiftaActivity.class)}});
        HomeUi.group(this, box, "الذكرى والمسير", new Object[][]{
                {"heart", "ذكرى الأحباب", go(AhibbaActivity.class)},
                {"walk", "رفيق المشّاية", go(MashaActivity.class)},
                {"image", "تصميم بطاقة نعي أو دعوة", go(PosterListActivity.class)}});
    }

    // ---------------------------------------------------------------- تعديل الدقائق: الاسم — الوقت — [−] الرقم [+]
    private static final int OFFSET_LIMIT = 60;
    private final Runnable reschedule = () -> { Scheduler.scheduleNext(this); PrayerWidget.updateAll(this); Notify.refreshOngoing(this); };

    private View offsetRow(Config c, int k, int baseMin) {
        LinearLayout r = Ui.hbox(this);
        r.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        TextView name = Ui.text(this, PrayerCalc.NAMES[k], 16, false, Ui.INK);
        r.addView(name, Ui.weight(1));
        TextView time = Ui.text(this, "", 16, true, Ui.GREEN);
        time.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 10), 0);
        r.addView(time);
        TextView minus = roundButton("−");
        TextView num = Ui.text(this, "", 16, true, Ui.INK);
        num.setGravity(Gravity.CENTER);
        TextView plus = roundButton("+");
        int sz = Ui.dp(this, 40);
        r.addView(minus, new LinearLayout.LayoutParams(sz, sz));
        r.addView(num, new LinearLayout.LayoutParams(Ui.dp(this, 46), ViewGroup.LayoutParams.WRAP_CONTENT));
        r.addView(plus, new LinearLayout.LayoutParams(sz, sz));

        Runnable show = () -> {
            int o = c.offsets[k];
            num.setText(o > 0 ? "+" + o : String.valueOf(o));
            time.setText(Ui.hm(baseMin + o, c.use24h));
            minus.setAlpha(o <= -OFFSET_LIMIT ? 0.35f : 1f);
            plus.setAlpha(o >= OFFSET_LIMIT ? 0.35f : 1f);
        };
        java.util.function.IntConsumer setTo = v -> {
            int nv = Math.max(-OFFSET_LIMIT, Math.min(OFFSET_LIMIT, v));
            if (nv == c.offsets[k]) { show.run(); return; }
            c.offsets[k] = nv;
            Store.save(this);           // حفظ دون إعادة رسم الصفحة: لا تقفز إلى الأعلى
            show.run();
            h.removeCallbacks(reschedule);
            h.postDelayed(reschedule, 800);
        };
        minus.setOnClickListener(v -> setTo.accept(c.offsets[k] - 1));
        plus.setOnClickListener(v -> setTo.accept(c.offsets[k] + 1));
        num.setOnLongClickListener(v -> {
            Ui.input(this, "تعديل " + PrayerCalc.NAMES[k] + " بالدقائق (من −60 إلى +60، السالب يقدّم)", String.valueOf(c.offsets[k]), true, s2 -> {
                try { setTo.accept((int) Math.round(Double.parseDouble(s2.trim().replace('−', '-')))); }
                catch (Exception e) { Toast.makeText(this, "اكتب رقماً صحيحاً", Toast.LENGTH_SHORT).show(); }
            });
            return true;
        });
        show.run();
        return r;
    }

    private TextView roundButton(String label) { return Ui.round(this, label); }

    /** رقم الجزء لآية معيّنة */
    static int juzOf(int surah, int ayah) {
        int j = 1;
        for (int i = 0; i < KhatmaActivity.JUZ.length; i++) {
            int[] st = KhatmaActivity.JUZ[i];
            if (surah > st[0] || (surah == st[0] && ayah >= st[1])) j = i + 1;
        }
        return j;
    }

    /** تقرير اليوم: معاينة ثم إرسال على واتساب */
    private void showReport() {
        String r = MosqueReport.build(this);
        new android.app.AlertDialog.Builder(this).setTitle("تقرير اليوم").setMessage(r)
                .setPositiveButton("إرسال واتساب", (d, w) -> MosqueReport.sendWhatsApp(this, r))
                .setNeutralButton("نسخ", (d, w) -> QuranTools.copy(this, r))
                .setNegativeButton("إغلاق", null).show();
    }

    /** الصوت الذكي: مستوى خاص لكل أذان (0 = المستوى العام) */
    private void prayerVolumes() {
        Config c = cfg();
        int[] ps = MosqueTvActivity.PRAYERS;
        String[] items = new String[ps.length];
        for (int i = 0; i < ps.length; i++) {
            int v = PlayerService.prayerVolume(this, ps[i]);
            items[i] = "أذان " + PrayerCalc.NAMES[ps[i]] + ": " + (v > 0 ? v + "٪" : "المستوى العام (" + c.volume + "٪)");
        }
        new android.app.AlertDialog.Builder(this).setTitle("الصوت الذكي — مستوى كل أذان")
                .setItems(items, (d, w) -> Ui.input(this, "مستوى أذان " + PrayerCalc.NAMES[ps[w]] + " بالنسبة المئوية (0 = المستوى العام)",
                        String.valueOf(PlayerService.prayerVolume(this, ps[w])), true, s -> {
                            try {
                                int v = Math.max(0, Math.min(100, (int) Math.round(Double.parseDouble(s))));
                                Store.state(this).edit().putInt("vol" + ps[w], v).apply();
                            } catch (Exception ignored) { }
                            prayerVolumes();
                        }))
                .setPositiveButton("تم", null)
                .setNegativeButton("الفجر أخفض (٥٥٪)", (d, w) -> { Store.state(this).edit().putInt("vol" + PrayerCalc.FAJR, 55).apply(); prayerVolumes(); })
                .show();
        if (!c.setVolume) Toast.makeText(this, "فعّل «ضبط مستوى الصوت تلقائياً عند التشغيل» في الإعدادات ليعمل الصوت الذكي", Toast.LENGTH_LONG).show();
    }

    private static LocalDate dayOf(long ms) {
        return java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
    }

    private void updateCountdown() {
        if (countdown == null && sunArc == null) return;
        Planner pl = Store.planner(this);
        long now = System.currentTimeMillis();
        LocalDate d = LocalDate.now();
        if (sunArc != null) { sunArc.now = LocalTime.now().getHour() * 60 + LocalTime.now().getMinute(); sunArc.invalidate(); }
        for (int day = 0; day < 2; day++, d = d.plusDays(1)) {
            int[] tm = pl.dayTimes(d);
            for (int k : new int[]{PrayerCalc.FAJR, PrayerCalc.DHUHR, PrayerCalc.ASR, PrayerCalc.MAGHRIB, PrayerCalc.ISHA}) {
                long t = pl.at(d, tm[k]);
                if (t > now) {
                    long s = (t - now) / 1000;
                    if (sunArc != null) {
                        sunArc.setCountdown("يؤذَّن لل" + PrayerCalc.NAMES[k].substring(2) + " بعد",
                                HomeUi.ar(s >= 3600 ? String.format(Locale.US, "%d:%02d", s / 3600, (s / 60) % 60)
                                        : String.format(Locale.US, "%d:%02d", s / 60, s % 60)),
                                HomeUi.ar("عند " + Ui.hm(tm[k], cfg().use24h)));
                    } else if (countdown != null)
                        countdown.setText(String.format(Locale.US, "المتبقي على %s: %02d:%02d:%02d", PrayerCalc.NAMES[k], s / 3600, (s / 60) % 60, s % 60));
                    return;
                }
            }
        }
    }

    /** ما ينقص الهاتف ليرفع الأذان بدقة (منبّهات دقيقة، توفير البطارية، الإشعارات، صوت الأذان) */
    private List<String> missing(Config c) {
        List<String> m = new java.util.ArrayList<>();
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) m.add("exact");
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (!pm.isIgnoringBatteryOptimizations(getPackageName())) m.add("battery");
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) m.add("notif");
        for (int k : PrayerCalc.ADHAN_PRAYERS) if (c.adhanOn[k] && c.audio(c.adhanAudio[k]) == null) { m.add("audio"); break; }
        return m;
    }

    /** سطر واحد هادئ بدل التحذيرات الحمراء: بضغطة يُصلَح أول نقص، ثم التالي في المرة التالية */
    private void fixRow(LinearLayout box, Config c) {
        List<String> m = missing(c);
        if (m.isEmpty()) return;
        LinearLayout w = Ui.hbox(this);
        w.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.GradientDrawable g = HomeUi.rounded(this, Color.parseColor(Ui.night ? "#3A3015" : "#FFF6DB"), 16);
        g.setStroke(Math.max(1, Ui.dp(this, 1)), Color.parseColor("#F0D58A"));
        w.setBackground(g);
        int p = Ui.dp(this, 12);
        w.setPadding(p, p, p, p);
        w.addView(Ui.text(this, "🔔", 20, false, Ui.INK));
        TextView t = Ui.text(this, "حتى يرفع هاتفك الأذان في وقته بالضبط: اضغط هنا"
                + (m.size() > 1 ? " (" + HomeUi.ar(String.valueOf(m.size())) + " خطوات قصيرة)" : " (خطوة واحدة)"), 14, false, Color.parseColor(Ui.night ? "#F3DC9A" : "#6B5205"));
        t.setPadding(Ui.dp(this, 10), 0, 0, 0);
        w.addView(t, Ui.weight(1));
        w.setClickable(true);
        w.setFocusable(true);
        w.setOnClickListener(v -> fixNext(c));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));
        box.addView(w, lp);
    }

    private void fixNext(Config c) {
        List<String> m = missing(c);
        if (m.isEmpty()) { render(); return; }
        switch (m.get(0)) {
            case "exact":
                Ui.info(this, "المنبّهات الدقيقة", "ستُفتح صفحة الإذن: فعّل «السماح بضبط المنبّهات»، ثم ارجع إلى التطبيق.");
                h.postDelayed(this::requestExactAlarms, 1800);
                break;
            case "battery":
                Ui.info(this, "توفير البطارية", "ستُفتح قائمة التطبيقات: اختر «كل التطبيقات»، ثم «المئذنة الجعفرية»، ثم «عدم التحسين» أو «غير مقيّد»، ثم ارجع إلى التطبيق.");
                h.postDelayed(() -> {
                    try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
                    catch (Exception e) { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
                }, 2500);
                break;
            case "notif":
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_PERM_NOTIF);
                break;
            default:
                Ui.info(this, "صوت الأذان", "لم يُختر صوت لبعض الأوقات. اختر المؤذن من «الضبط».");
                tab = 3; render();
        }
    }

    private void warnings(LinearLayout box, Config c) {
        LinearLayout w = Ui.card(this);
        boolean any = false;
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            any = true;
            w.addView(Ui.text(this, "⚠ إذن المنبّهات الدقيقة غير مفعّل — قد يتأخر الأذان.", 14, true, Ui.RED));
            w.addView(Ui.button(this, "تفعيل المنبّهات الدقيقة", v -> requestExactAlarms()));
        }
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
            any = true;
            w.addView(Ui.text(this, "⚠ التطبيق خاضع لتوفير البطارية — يُنصح باستثنائه ليعمل في الخلفية بثبات.", 14, true, Ui.RED));
            w.addView(Ui.button(this, "استثناء من توفير البطارية", v -> {
                Ui.info(this, "توفير البطارية", "ستُفتح قائمة التطبيقات: اختر «كل التطبيقات»، ثم «المئذنة الجعفرية»، ثم «عدم التحسين» أو «غير مقيّد».");
                h.postDelayed(() -> {
                    try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
                    catch (Exception e) { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
                }, 2500);
            }));
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            any = true;
            w.addView(Ui.text(this, "⚠ الإشعارات معطلة — لن يظهر زر الإيقاف أثناء التشغيل.", 14, false, Ui.RED));
            w.addView(Ui.button(this, "السماح بالإشعارات", v -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_PERM_NOTIF)));
        }
        for (int k : PrayerCalc.ADHAN_PRAYERS) {
            if (c.adhanOn[k] && c.audio(c.adhanAudio[k]) == null) {
                any = true;
                w.addView(Ui.text(this, "⚠ لم يُختر صوت أذان " + PrayerCalc.NAMES[k] + " — لن يُرفع الأذان.", 14, false, Ui.RED));
            }
        }
        if (any) box.addView(w);
    }

    // =================================================================== البرامج
    private void programs(LinearLayout box) {
        Config c = cfg();
        box.addView(Ui.primary(this, "＋ إضافة برنامج", v -> startActivity(new Intent(this, ProgramActivity.class))));
        box.addView(Ui.button(this, "✦ قوالب جاهزة (ليلة الجمعة، محرم، رمضان…)", v -> Templates.show(this)));
        TextView hint = Ui.text(this, "البرامج تُحسب يومياً حسب المواقيت والتقويم الهجري، ولا تتداخل مع الأذان: "
                + "أي برنامج يقترب من وقت الأذان يُقصّ أو يُقدَّم أو يُؤخَّر حسب اختيارك، والأذان يوقف أي صوت جارٍ.", 13, false, Ui.MUTED);
        hint.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        box.addView(hint);
        for (Program p : c.programs) {
            LinearLayout card = Ui.card(this);
            LinearLayout top = Ui.hbox(this);
            TextView t = Ui.text(this, p.title, 16, true, p.enabled ? Ui.GREEN : Ui.MUTED);
            top.addView(t, Ui.weight(1));
            android.widget.Switch sw = new android.widget.Switch(this);
            sw.setChecked(p.enabled);
            sw.setOnCheckedChangeListener((v, on) -> {
                if (on && p.audio.isEmpty() && p.khatma.isEmpty()) {
                    v.setChecked(false);
                    Ui.info(this, p.title, "اختر الملفات الصوتية للبرنامج أولاً (انقر على البرنامج لتعديله).");
                    return;
                }
                p.enabled = on; save();
            });
            top.addView(sw);
            card.addView(top);
            card.addView(Ui.text(this, ProgramActivity.describe(p, c), 13, false, Ui.MUTED));
            card.setOnClickListener(v -> startActivity(p.khatma.isEmpty() ? new Intent(this, ProgramActivity.class).putExtra("id", p.id)
                    : new Intent(this, QuranRadioActivity.class)));
            box.addView(card);
        }
    }

    // =================================================================== المكتبة
    private static final String[][] SECTIONS = {
            {SectionActivity.QURAN, "📖 القرآن الكريم"}, {"dua", "🤲 الأدعية"}, {"ziyarat", "🕌 الزيارات"},
            {"munajat", "💬 المناجاة"}, {"sahifa", "📜 الصحيفة السجادية"}, {"aamal", "🗓️ الأعمال والمناسبات"},
            {"taqibat", "📿 تعقيبات الصلاة"}, {"baqiyat", "✨ الباقيات الصالحات"}, {"salat", "🧎 الصلاة والنوافل"},
            {SectionActivity.MUEZZINS, "📢 المؤذنون"}};

    private void library(LinearLayout box) {
        Config c = cfg();
        LinearLayout hub = Ui.card(this);
        hub.addView(Ui.title(this, "مكتبة المحتوى"));
        hub.addView(Ui.text(this, "نصوص مكتوبة تعمل بدون إنترنت، مع تنزيل الأصوات وحفظها في الهاتف لاستخدامها في البرامج والأذان.", 13, false, Ui.MUTED));
        LinearLayout rowL = null;
        for (int i = 0; i < SECTIONS.length; i++) {
            if (i % 2 == 0) { rowL = Ui.hbox(this); hub.addView(rowL); }
            final String[] sec = SECTIONS[i];
            android.widget.Button bt = Ui.button(this, sec[1], v -> startActivity(new Intent(this, SectionActivity.class)
                    .putExtra("cat", sec[0]).putExtra("title", sec[1].substring(sec[1].indexOf(' ') + 1))));
            eq(bt);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, Ui.dp(this, 52 * Math.max(1f, Ui.scale * 0.95f)), 1);
            blp.setMargins(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
            rowL.addView(bt, blp);
        }
        box.addView(hub);
        syncCatalogIfStale();
        box.addView(Ui.title(this, "ملفاتي الصوتية"));
        LinearLayout b1 = Ui.hbox(this);
        b1.addView(Ui.primary(this, "استيراد من الهاتف", v ->
                Ui.choose(this, "فئة الملفات المستوردة", AudioItem.CATEGORIES, pendingCat, w -> {
                    pendingCat = w;
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("audio/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    startActivityForResult(i, REQ_IMPORT);
                })), Ui.weight(1));
        View gap = new View(this);
        b1.addView(gap, new LinearLayout.LayoutParams(Ui.dp(this, 8), 1));
        b1.addView(Ui.primary(this, "تنزيل من رابط", v -> downloadDialog()), Ui.weight(1));
        box.addView(b1);

        String[] filters = new String[AudioItem.CATEGORIES.length + 1];
        filters[0] = "الكل";
        System.arraycopy(AudioItem.CATEGORIES, 0, filters, 1, AudioItem.CATEGORIES.length);
        box.addView(Ui.row(this, "عرض", filters[libFilter + 1], v -> Ui.choose(this, "عرض", filters, libFilter + 1, w -> { libFilter = w - 1; render(); })));

        int n = 0;
        for (AudioItem a : new ArrayList<>(c.library)) {
            if (libFilter >= 0 && a.category != libFilter) continue;
            n++;
            LinearLayout card = Ui.card(this);
            card.addView(Ui.text(this, a.title, 16, true, Color.BLACK));
            card.addView(Ui.text(this, AudioItem.CATEGORIES[a.category] + " · " + Ui.dur(a.durationMs), 13, false, Ui.MUTED));
            LinearLayout acts = Ui.hbox(this);
            acts.addView(eq(Ui.button(this, "▶ استماع", v -> PlayerService.test(this, a.title, a.id))), eqLp());
            acts.addView(eq(Ui.button(this, "■ إيقاف", v -> PlayerService.stop(this))), eqLp());
            acts.addView(eq(Ui.button(this, "✎ تعديل", v -> editAudio(a))), eqLp());
            acts.addView(eq(Ui.button(this, "✕ حذف", v -> Ui.confirm(this, "حذف «" + a.title + "»؟ سيُزال من البرامج والأذان أيضاً.", () -> {
                c.library.remove(a);
                new File(a.file).delete();
                for (Program p : c.programs) p.audio.remove(a.id);
                for (int k = 0; k < c.adhanAudio.length; k++) if (a.id.equals(c.adhanAudio[k])) c.adhanAudio[k] = null;
                save();
            }))), eqLp());
            card.addView(acts);
            box.addView(card);
        }
        if (n == 0) box.addView(Ui.text(this, "\nلا توجد ملفات. استورد أصوات المؤذنين والقرّاء والأدعية والزيارات من ذاكرة الهاتف، أو نزّلها برابط مباشر.", 14, false, Ui.MUTED));
    }

    private void syncCatalogIfStale() {
        long last = Store.state(this).getLong("catalogSync", 0);
        if (System.currentTimeMillis() - last < 12 * 3600_000L) return;
        Store.state(this).edit().putLong("catalogSync", System.currentTimeMillis()).apply();
        new Thread(() -> Net.syncCatalog(this)).start();
    }

    private void editAudio(AudioItem a) {
        Ui.choose(this, a.title, new String[]{"تغيير الاسم", "تغيير الفئة"}, -1, w -> {
            if (w == 0) Ui.input(this, "الاسم", a.title, false, s -> { if (!s.isEmpty()) { a.title = s; save(); } });
            else Ui.choose(this, "الفئة", AudioItem.CATEGORIES, a.category, k -> { a.category = k; save(); });
        });
    }

    private void downloadDialog() {
        LinearLayout f = Ui.vbox(this);
        int p = Ui.dp(this, 20);
        f.setPadding(p, Ui.dp(this, 8), p, 0);
        EditText title = new EditText(this);
        title.setHint("الاسم (مثال: أذان — باسم الكربلائي)");
        EditText url = new EditText(this);
        url.setHint("رابط مباشر لملف mp3");
        url.setTextDirection(View.TEXT_DIRECTION_LTR);
        f.addView(title);
        f.addView(url);
        new android.app.AlertDialog.Builder(this).setTitle("تنزيل ملف صوتي").setView(f)
                .setPositiveButton("التالي", (d, w) -> {
                    String u = url.getText().toString().trim();
                    String t = title.getText().toString().trim();
                    if (!u.startsWith("http")) { Toast.makeText(this, "الرابط غير صالح", Toast.LENGTH_LONG).show(); return; }
                    Ui.choose(this, "الفئة", AudioItem.CATEGORIES, 0, cat -> download(u, t, cat));
                })
                .setNegativeButton("إلغاء", null).show();
    }

    private void download(String link, String title, int cat) {
        Media.download(this, link, title, cat, "", it -> render());
    }

    static long probe(File f) { return Media.probe(f); }

    private AudioItem importUri(Uri uri, int cat) throws Exception { return importUriStatic(this, uri, cat); }

    /** نسخ ملف صوتي من الهاتف إلى مكتبة التطبيق (يُستدعى من خيط خلفي) */
    static AudioItem importUriStatic(android.content.Context ctx, Uri uri, int cat) throws Exception {
        String name = "ملف صوتي";
        try (Cursor cur = ctx.getContentResolver().query(uri, null, null, null, null)) {
            if (cur != null && cur.moveToFirst()) {
                int i = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0 && cur.getString(i) != null) name = cur.getString(i);
            }
        }
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.')) : ".mp3";
        AudioItem a = new AudioItem();
        a.category = cat;
        a.title = name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : name;
        File dir = new File(ctx.getFilesDir(), "audio");
        dir.mkdirs();
        File out = new File(dir, a.id + ext);
        try (InputStream in = ctx.getContentResolver().openInputStream(uri); OutputStream o = new FileOutputStream(out)) {
            if (in == null) throw new Exception("تعذّر فتح الملف");
            byte[] b = new byte[64 * 1024];
            int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
        }
        a.file = out.getAbsolutePath();
        a.durationMs = Media.probe(out);
        return a;
    }

    // =================================================================== التقويم
    /** شبكة الشهر الهجري: السبت أولاً، ونقطة ملوّنة للمناسبات (أخضر ولادة، أحمر وفاة، ذهبي مناسبة) */
    private View monthGrid(Planner pl, LocalDate first, int len) {
        LinearLayout card = Ui.card(this);
        String[] wd = {"السبت", "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة"};
        LinearLayout hr = Ui.hbox(this);
        for (String w : wd) {
            TextView t = Ui.text(this, w, 10, true, Ui.MUTED);
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(1);
            t.setAutoSizeTextTypeUniformWithConfiguration(6, 10, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            t.setPadding(1, 0, 1, Ui.dp(this, 2));
            hr.addView(t, new LinearLayout.LayoutParams(0, Ui.dp(this, 18), 1));
        }
        card.addView(hr);
        int offset = (first.getDayOfWeek().getValue() % 7 + 1) % 7;
        LocalDate today = LocalDate.now();
        int cells = offset + len;
        LinearLayout row = null;
        for (int i = 0; i < ((cells + 6) / 7) * 7; i++) {
            if (i % 7 == 0) { row = Ui.hbox(this); card.addView(row); }
            int day = i - offset + 1;
            if (day < 1 || day > len) { View e = new View(this); row.addView(e, new LinearLayout.LayoutParams(0, Ui.dp(this, 52), 1)); continue; }
            LocalDate g = first.plusDays(day - 1);
            List<HEvent> evs = pl.eventsOn(g);
            int dot = 0;
            for (HEvent e : evs) dot = e.type == 2 ? Ui.RED : (dot == 0 ? (e.type == 1 ? Ui.GREEN : Ui.GOLD) : dot);
            LinearLayout cell = Ui.vbox(this);
            cell.setGravity(Gravity.CENTER);
            if (g.equals(today)) {
                android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
                bg.setColor(Color.parseColor("#0F5132"));
                bg.setCornerRadius(Ui.dp(this, 12));
                cell.setBackground(bg);
            }
            boolean on = g.equals(today);
            TextView n = Ui.text(this, ReaderActivity.toArabicDigits(day), 16, true, on ? Color.WHITE : (dot != 0 ? dot : Ui.INK));
            n.setGravity(Gravity.CENTER);
            TextView gd = Ui.text(this, (dot != 0 ? "● " : "") + g.getDayOfMonth(), 10, false, on ? Color.parseColor("#F3DC9A") : (dot != 0 ? dot : Ui.MUTED));
            gd.setGravity(Gravity.CENTER);
            cell.addView(n); cell.addView(gd);
            cell.setOnClickListener(v -> {
                StringBuilder b = new StringBuilder(Ui.gdate(g));
                if (evs.isEmpty()) b.append("\n\nلا توجد مناسبة في هذا اليوم.");
                for (HEvent e : evs) b.append("\n\n◆ ").append(e.title);
                Ui.info(this, pl.hijri().of(g).toString(), b.toString());
            });
            row.addView(cell, new LinearLayout.LayoutParams(0, Ui.dp(this, 52), 1));
        }
        card.addView(Ui.text(this, "● أخضر: ولادة   ● أحمر: وفاة/شهادة   ● ذهبي: مناسبة — اضغط على اليوم للتفاصيل", 11, false, Ui.MUTED));
        return card;
    }

    private void calendar(LinearLayout box) {
        Config c = cfg();
        Planner pl = Store.planner(this);
        Hijri hj = pl.hijri();
        if (viewY == 0) { Hijri.HDate t = hj.of(LocalDate.now()); viewY = t.y; viewM = t.m; }

        LinearLayout nav = Ui.hbox(this);
        nav.addView(Ui.button(this, "◀ السابق", v -> { viewM--; if (viewM < 1) { viewM = 12; viewY--; } render(); }), Ui.weight(1));
        TextView mt = Ui.text(this, Hijri.fullName(viewM) + " " + viewY, 18, true, Ui.GREEN);
        mt.setGravity(Gravity.CENTER);
        nav.addView(mt, Ui.weight(1.3f));
        nav.addView(Ui.button(this, "التالي ▶", v -> { viewM++; if (viewM > 12) { viewM = 1; viewY++; } render(); }), Ui.weight(1));
        box.addView(nav);

        LocalDate first = hj.firstDay(viewY, viewM);
        int len = hj.length(viewY, viewM);

        box.addView(monthGrid(pl, first, len));
        box.addView(Ui.button(this, "📅 محوّل التاريخ (هجري ↔ ميلادي)", v -> startActivity(new Intent(this, DateConvertActivity.class))));

        LinearLayout ctl = Ui.card(this);
        ctl.addView(Ui.text(this, "بداية الشهر: " + Ui.gdate(first) + " · عدد الأيام: " + len, 14, true, Color.BLACK));
        String mk = Hijri.key(viewY, viewM);
        String src = c.manualMonths.contains(mk) ? "تعديل يدوي (له الأولوية على المزامنة)"
                : (c.syncedMonths.containsKey(mk) ? "مزامنة عبر الإنترنت حسب إعلان الرؤية" : "حساب فلكي" + (c.hijriOffset != 0 ? " مع إزاحة عامة " + c.hijriOffset : ""));
        ctl.addView(Ui.text(this, "المصدر: " + src, 13, true, c.manualMonths.contains(mk) ? Ui.GOLD : Ui.GREEN));
        ctl.addView(Ui.text(this, "يبدأ الشهر الهجري عند الشيعة بثبوت الرؤية. عند صدور إعلان مكتب المرجع، ثبّت بداية الشهر هنا وسيُعاد حساب التقويم والمناسبات والبرامج تلقائياً.", 12, false, Ui.MUTED));
        ctl.addView(Ui.primary(this, "تثبيت بداية " + Hijri.MONTHS[viewM - 1] + " حسب الرؤية", v -> {
            DatePickerDialog dp = new DatePickerDialog(this, (dv, y, m, d) -> {
                LocalDate s = LocalDate.of(y, m + 1, d);
                if (Hijri.setMonthStart(c.hijriOverrides, c.hijriOffset, viewY, viewM, s)) { c.manualMonths.add(Hijri.key(viewY, viewM)); save(); }
                else Ui.info(this, "تعذّر", "التاريخ بعيد جداً عن الحساب الفلكي لهذا الشهر.");
            }, first.getYear(), first.getMonthValue() - 1, first.getDayOfMonth());
            dp.setTitle("أول يوم من " + Hijri.MONTHS[viewM - 1] + " " + viewY);
            dp.show();
        }));
        if (Admin.loggedIn(this))
            ctl.addView(Ui.button(this, "📣 (مشرف) إعلان بداية " + Hijri.MONTHS[viewM - 1] + " لجميع المستخدمين", v -> announceMonth(first)));
        LinearLayout row2 = Ui.hbox(this);
        row2.addView(Ui.button(this, "تقديم يوم (−1)", v -> { shiftFromHere(c, hj, first, -1); }), Ui.weight(1));
        row2.addView(Ui.button(this, "تأخير يوم (+1)", v -> { shiftFromHere(c, hj, first, +1); }), Ui.weight(1));
        ctl.addView(row2);
        if (c.manualMonths.contains(mk))
            ctl.addView(Ui.button(this, "إلغاء التعديل اليدوي لهذا الشهر واعتماد المزامنة", v -> {
                HijriSync.clearManual(c, viewY, viewM);
                save();
                syncNow(false);
            }));
        ctl.addView(Ui.divider(this));
        LinearLayout row3 = Ui.hbox(this);
        row3.addView(Ui.text(this, "إزاحة عامة للحساب الفلكي: " + (c.hijriOffset > 0 ? "+" : "") + c.hijriOffset + " يوم", 14, false, Color.BLACK), Ui.weight(1.4f));
        row3.addView(Ui.button(this, "−", v -> { c.hijriOffset = Math.max(-3, c.hijriOffset - 1); save(); }), Ui.weight(0.5f));
        row3.addView(Ui.button(this, "+", v -> { c.hijriOffset = Math.min(3, c.hijriOffset + 1); save(); }), Ui.weight(0.5f));
        ctl.addView(row3);
        ctl.addView(Ui.text(this, "الإزاحة العامة تُطبَّق على الأشهر التي لم تُثبَّت بالمزامنة أو يدوياً.", 12, false, Ui.MUTED));
        LinearLayout row4 = Ui.hbox(this);
        row4.addView(Ui.button(this, "مزامنة الآن", v -> syncNow(true)), Ui.weight(1));
        if (!c.hijriOverrides.isEmpty() || !c.manualMonths.isEmpty())
            row4.addView(Ui.button(this, "مسح كل التصحيحات", v ->
                    Ui.confirm(this, "إرجاع التقويم إلى الحساب الفلكي ومسح التعديلات اليدوية والمزامنة؟", () -> { HijriSync.clearAll(c); save(); })), Ui.weight(1));
        ctl.addView(row4);
        box.addView(ctl);

        LinearLayout days = Ui.card(this);
        LocalDate today = LocalDate.now();
        for (int i = 0; i < len; i++) {
            LocalDate g = first.plusDays(i);
            Hijri.HDate h = hj.of(g);
            LinearLayout r = Ui.hbox(this);
            int p = Ui.dp(this, 5);
            r.setPadding(0, p, 0, p);
            if (g.equals(today)) r.setBackgroundColor(Color.parseColor("#E7F1EC"));
            TextView dn = Ui.text(this, String.valueOf(h.d), 18, true, Ui.GREEN);
            dn.setGravity(Gravity.CENTER);
            r.addView(dn, new LinearLayout.LayoutParams(Ui.dp(this, 40), ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout col = Ui.vbox(this);
            col.addView(Ui.text(this, Ui.gdate(g), 13, false, Ui.MUTED));
            for (HEvent e : pl.eventsOn(g))
                col.addView(Ui.text(this, e.title, 14, true, e.type == 2 ? Ui.RED : (e.type == 1 ? Ui.GREEN : Ui.GOLD)));
            r.addView(col, Ui.weight(1));
            days.addView(r);
            days.addView(Ui.divider(this));
        }
        box.addView(days);

        LinearLayout ev = Ui.card(this);
        ev.addView(Ui.title(this, "مناسبات " + Hijri.fullName(viewM)));
        for (HEvent e : new ArrayList<>(c.events)) {
            if (e.month != viewM) continue;
            LinearLayout r = Ui.hbox(this);
            TextView t = Ui.text(this, (e.day == 30 ? "آخره" : String.valueOf(e.day)) + " — " + e.title + " (" + HEvent.TYPES[e.type] + ")",
                    14, false, e.enabled ? Color.BLACK : Ui.MUTED);
            r.addView(t, Ui.weight(1));
            android.widget.Switch sw = new android.widget.Switch(this);
            sw.setChecked(e.enabled);
            sw.setOnCheckedChangeListener((v, on) -> { e.enabled = on; Store.save(this); });
            r.addView(sw);
            r.setOnLongClickListener(v -> { Ui.confirm(this, "حذف هذه المناسبة؟", () -> { c.events.remove(e); save(); }); return true; });
            ev.addView(r);
        }
        ev.addView(Ui.text(this, "مطوّلاً على المناسبة لحذفها. اليوم 30 يعني آخر الشهر.", 12, false, Ui.MUTED));
        ev.addView(Ui.button(this, "＋ إضافة مناسبة لهذا الشهر", v -> Ui.input(this, "اليوم من الشهر (1-30)", "1", true, ds -> {
            int d;
            try { d = Integer.parseInt(ds); } catch (Exception ex) { return; }
            if (d < 1 || d > 30) return;
            Ui.choose(this, "النوع", new String[]{"ولادة", "وفاة / شهادة", "عيد ومناسبة"}, 0, type ->
                    Ui.input(this, "عنوان المناسبة", "", false, t -> {
                        if (t.isEmpty()) return;
                        c.events.add(new HEvent(viewM, d, type + 1, t));
                        save();
                    }));
        })));
        box.addView(ev);
    }

    /** إزاحة بداية الشهر المعروض يوماً للأمام/الخلف (تصحيح سريع) */
    private void shiftFromHere(Config c, Hijri hj, LocalDate first, int delta) {
        if (Hijri.setMonthStart(c.hijriOverrides, c.hijriOffset, viewY, viewM, first.plusDays(delta))) {
            c.manualMonths.add(Hijri.key(viewY, viewM));
            save();
        }
        else Ui.info(this, "تعذّر", "لا يمكن الإزاحة أكثر من ذلك.");
    }

    /** المشرف: تثبيت أول الشهر المعروض لكل المستخدمين بعد بيان مكتب المرجع */
    private void announceMonth(LocalDate first) {
        final int y = viewY, m = viewM;
        DatePickerDialog dp = new DatePickerDialog(this, (dv, yy, mm, dd) -> {
            LocalDate d = LocalDate.of(yy, mm + 1, dd);
            if (Hijri.offsetForMonthStart(y, m, d) == null) { Ui.info(this, "تعذّر", "التاريخ بعيد جداً عن الحساب الفلكي لهذا الشهر."); return; }
            Ui.confirm(this, "إعلان أن " + Ui.weekday(d.getDayOfWeek()) + " " + Ui.gdate(d) + " هو أول شهر " + Hijri.fullName(m) + " " + y
                    + " لجميع مستخدمي التطبيق؟\n\nسيصلهم إشعار ويتحدّث تقويمهم خلال ساعتين تقريباً.", () -> {
                android.content.Context app = getApplicationContext();
                new Thread(() -> {
                    String err = HijriLive.announce(app, y, m, d);
                    if (err == null) Net.syncHijri(app);
                    runOnUiThread(() -> { render(); Ui.info(this, err == null ? "تم الإعلان" : "لم يتم", err == null ? "ثُبّت أول شهر " + Hijri.fullName(m) + " لجميع المستخدمين." : err); });
                }).start();
            });
        }, first.getYear(), first.getMonthValue() - 1, first.getDayOfMonth());
        dp.setTitle("أول يوم من " + Hijri.MONTHS[m - 1] + " " + y + " (حسب بيان المكتب)");
        dp.show();
    }

    private void syncNow(boolean showResult) {
        if (showResult) Toast.makeText(this, "جاري المزامنة…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String r = Net.syncHijri(this);
            runOnUiThread(() -> { render(); if (showResult) Ui.info(this, "التقويم الهجري", r); });
        }).start();
    }

    // =================================================================== الإعدادات
    private static final String[][] CITIES = {
            {"النجف الأشرف", "31.9961", "44.3146"}, {"كربلاء المقدسة", "32.6160", "44.0324"},
            {"الكاظمية المقدسة", "33.3797", "44.3381"}, {"بغداد", "33.3152", "44.3661"},
            {"سامراء", "34.1987", "43.8741"}, {"الكوفة", "32.0285", "44.4012"}, {"الحلة", "32.4637", "44.4199"},
            {"الديوانية", "31.9929", "44.9255"}, {"السماوة", "31.3099", "45.2803"}, {"الناصرية", "31.0439", "46.2575"},
            {"العمارة", "31.8356", "47.1446"}, {"الكوت", "32.5128", "45.8182"}, {"البصرة", "30.5085", "47.7804"},
            {"بعقوبة", "33.7466", "44.6437"}, {"كركوك", "35.4681", "44.3922"}, {"الموصل", "36.3400", "43.1300"},
            {"قم المقدسة", "34.6399", "50.8759"}, {"مشهد المقدسة", "36.2880", "59.6158"}, {"الكويت", "29.3759", "47.9774"},
            {"المنامة", "26.2235", "50.5876"}, {"بيروت", "33.8938", "35.5018"}, {"دمشق", "33.5138", "36.2765"}};

    private void settings(LinearLayout box) {
        Config c = cfg();
        boolean h24 = c.use24h;

        LinearLayout rl = Ui.card(this);
        rl.addView(Ui.title(this, "طريقة الاستخدام"));
        rl.addView(Ui.row(this, "أستخدم التطبيق بصفتي", Role.label(this), v -> Role.ask(this, true, this::render)));
        rl.addView(Ui.text(this, "المصلّي والمسؤول يملكان الأقسام نفسها، ويختلف ترتيب الواجهة فقط: تظهر للمسؤول في «جامعي» أدوات المئذنة والشاشة والنعي والإعلانات.", 13, false, Ui.MUTED));
        box.addView(rl);

        LinearLayout loc = Ui.card(this);
        loc.addView(Ui.title(this, "الموقع"));
        loc.addView(Ui.row(this, "المدينة", c.city, v -> {
            String[] names = new String[CITIES.length];
            for (int i = 0; i < names.length; i++) names[i] = CITIES[i][0];
            Ui.search(this, "اختر المدينة", names, w -> {
                c.city = CITIES[w][0]; c.lat = Double.parseDouble(CITIES[w][1]); c.lng = Double.parseDouble(CITIES[w][2]); save();
            });
        }));
        loc.addView(Ui.row(this, "الإحداثيات", String.format(Locale.US, "%.4f , %.4f", c.lat, c.lng), v ->
                Ui.input(this, "خط العرض , خط الطول", String.format(Locale.US, "%.5f,%.5f", c.lat, c.lng), false, s -> {
                    try {
                        String[] p = s.replace('،', ',').split(",");
                        c.lat = Double.parseDouble(p[0].trim()); c.lng = Double.parseDouble(p[1].trim());
                        Ui.input(this, "اسم الموقع", c.city, false, n -> { if (!n.isEmpty()) c.city = n; save(); });
                    } catch (Exception e) { Toast.makeText(this, "صيغة غير صحيحة", Toast.LENGTH_LONG).show(); }
                })));
        loc.addView(Ui.button(this, "تحديد الموقع تلقائياً (GPS)", v -> locate()));
        loc.addView(Ui.toggle(this, "تحديث الموقع تلقائياً عند فتح التطبيق", autoLocOn(this), on -> {
            Store.state(this).edit().putBoolean("autoLoc", on).putLong("autoLocAt", 0).apply();
            if (on) {
                if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) locate();
                else autoLocate();
            }
        }));
        loc.addView(Ui.text(this, "عند فتح التطبيق يتحقق من موقعك بصمت، ويحدّث المواقيت إذا انتقلت أكثر من 3 كم (مفيد في السفر). "
                + "لجهاز الجامع الثابت يمكنك إطفاؤه ليبقى الموقع المحفوظ كما هو.", 12, false, Ui.MUTED));
        box.addView(loc);

        LinearLayout look = Ui.card(this);
        look.addView(Ui.title(this, "المظهر والخط"));
        look.addView(Ui.row(this, "مظهر التطبيق", Ui.THEMES[Ui.themePref(this)], v -> Ui.choose(this, "مظهر التطبيق", Ui.THEMES, Ui.themePref(this), w -> {
            Store.state(this).edit().putInt("theme", w).apply();
            Ui.applyNightMode(this);
            recreate();
        })));
        look.addView(Ui.row(this, "حجم الخط", Ui.SCALE_NAMES[Ui.fontPref(this)], v -> Ui.choose(this, "حجم الخط", Ui.SCALE_NAMES, Ui.fontPref(this), w -> {
            Store.state(this).edit().putInt("font", w).apply();
            recreate();
        })));
        look.addView(Ui.row(this, "خط القرآن الكريم", Fonts.current(this, "q").label, v -> Fonts.choose(this, "q", this::render)));
        look.addView(Ui.row(this, "خط الأدعية والزيارات", Fonts.current(this, "d").label, v -> Fonts.choose(this, "d", this::render)));
        look.addView(Ui.row(this, "إدارة التنزيلات", "المساحة والحذف", v -> startActivity(new Intent(this, DownloadsActivity.class))));
        look.addView(Ui.toggle(this, "بطاقة المواقيت على الشاشة الرئيسية للهاتف", PrayerWidget.enabled(this), on -> PrayerWidget.setEnabled(this, on)));
        look.addView(Ui.text(this, "بطاقة صغيرة تعرض الصلاة القادمة ومواقيت اليوم على الشاشة الرئيسية للهاتف دون فتح التطبيق. "
                + "لإضافتها: اضغط مطوّلاً على مكان فارغ في الشاشة الرئيسية ← «الأدوات» ← «المئذنة الجعفرية». "
                + "إيقافها يزيلها من الشاشة الرئيسية.", 12, false, Ui.MUTED));
        box.addView(look);

        LinearLayout nt = Ui.card(this);
        nt.addView(Ui.title(this, "الإشعارات"));
        nt.addView(Ui.toggle(this, "دعاء اليوم (دعاء يوم الأسبوع)", Notify.on(this, "n_dua"), on -> { Store.state(this).edit().putBoolean("n_dua", on).apply(); Notify.scheduleAll(this); }));
        nt.addView(Ui.toggle(this, "آية من القرآن الكريم كل يوم", Notify.on(this, "n_ayah"), on -> { Store.state(this).edit().putBoolean("n_ayah", on).apply(); Notify.scheduleAll(this); }));
        nt.addView(Ui.row(this, "وقت إشعار الدعاء والآية", Ui.hm(Notify.dailyMin(this), c.use24h), v -> {
            int m = Notify.dailyMin(this);
            new android.app.TimePickerDialog(this, (tp, hh, mm) -> {
                Store.state(this).edit().putInt("n_time", hh * 60 + mm).putString("n_dailyDone", "").apply();
                Notify.scheduleAll(this); render();
            }, m / 60, m % 60, c.use24h).show();
        }));
        nt.addView(Ui.toggle(this, "تنبيه وقت الإمساك في رمضان", Notify.on(this, "n_imsak"), on -> { Store.state(this).edit().putBoolean("n_imsak", on).apply(); Notify.scheduleAll(this); }));
        nt.addView(Ui.toggle(this, "تذكير ذكرى الأحباب وليلة الجمعة", Notify.on(this, "n_ahibba"), on -> { Store.state(this).edit().putBoolean("n_ahibba", on).apply(); Notify.scheduleAll(this); }));
        nt.addView(Ui.toggle(this, "إشعار ثابت بالصلاة القادمة (عدّ تنازلي)", Notify.on(this, "n_ongoing"), on -> { Store.state(this).edit().putBoolean("n_ongoing", on).apply(); Notify.refreshOngoing(this); Notify.scheduleAll(this); }));
        nt.addView(Ui.text(this, "بطاقة المواقيت تعرض الصلاة القادمة ومواقيت اليوم على الشاشة الرئيسية للهاتف دون فتح التطبيق. لإضافتها: اضغط مطولاً على مكان فارغ في الشاشة الرئيسية ← الأدوات ← المئذنة الجعفرية.", 12, false, Ui.MUTED));
        box.addView(nt);

        LinearLayout tv = Ui.card(this);
        tv.addView(Ui.title(this, "شاشة الجامع والإقامة"));
        String mn = MosqueTvActivity.mosqueName(this);
        tv.addView(Ui.row(this, "اسم الجامع", mn.isEmpty() ? "لم يُحدَّد" : mn, v -> MosqueTvActivity.settings(this, this::render)));
        StringBuilder iqs = new StringBuilder();
        for (int k : MosqueTvActivity.PRAYERS) {
            int m = MosqueTvActivity.iqama(this, k);
            if (iqs.length() > 0) iqs.append(" · ");
            iqs.append(PrayerCalc.NAMES[k]).append(" ").append(m > 0 ? Ui.minutes(m) : "جمعاً");
        }
        tv.addView(Ui.text(this, "الإقامة بعد الأذان: " + iqs, 13, false, Ui.MUTED));
        LinearLayout tvb = Ui.hbox(this);
        tv.addView(Ui.row(this, "الصوت الذكي", "مستوى لكل أذان", v -> prayerVolumes()));
        tvb.addView(Ui.button(this, "الإعداد", v -> MosqueTvActivity.settings(this, this::render)), Ui.weight(1));
        tvb.addView(Ui.button(this, "📺 عرض الشاشة", v -> startActivity(new Intent(this, MosqueTvActivity.class))), Ui.weight(1));
        tv.addView(tvb);
        tv.addView(Ui.button(this, "🖥 ما يظهر على الشاشة (إظهار أو إخفاء الصفحات)", v -> TvShow.dialog(this, null)));
        tv.addView(Ui.button(this, "📺 ما تقدّمه شاشة الجامع", v -> startActivity(new Intent(this, TvFeaturesActivity.class))));
        tv.addView(Ui.button(this, "📖 طرق ربط الشاشة بالتلفاز", v -> startActivity(new Intent(this, TvGuideActivity.class))));
        tv.addView(Ui.button(this, "📖 شرح بمثال: الدعاء والأذان على الشاشة", v -> startActivity(new Intent(this, TvHowActivity.class))));
        tv.addView(Ui.text(this, "صِل الهاتف أو جهاز أندرويد بالتلفاز (كيبل HDMI أو بوكس أو Android TV)، وشغّل الشاشة؛ تبقى مضاءة وتتحدّث وحدها. "
                + "للإعداد من الشاشة نفسها: المس الشاشة أو اضغط زر الوسط في جهاز التحكم.", 12, false, Ui.MUTED));
        box.addView(tv);

        LinearLayout calc = Ui.card(this);
        calc.addView(Ui.title(this, "طريقة الحساب"));
        final int[] morder = iq.jafari.mathana.core.CalcMethod.ORDER;
        String[] mnames = new String[morder.length];
        int mcur = 0;
        for (int i = 0; i < morder.length; i++) {
            mnames[i] = iq.jafari.mathana.core.CalcMethod.nameOf(morder[i]);
            if (morder[i] == c.method) mcur = i;
        }
        final int mcurF = mcur;
        calc.addView(Ui.row(this, "المنهج", iq.jafari.mathana.core.CalcMethod.nameOf(c.method), v ->
                Ui.choose(this, "منهج الحساب (الأربعة الأولى جعفرية)", mnames, mcurF, w -> { c.method = morder[w]; save(); })));
        if (c.method == iq.jafari.mathana.core.CalcMethod.CUSTOM) {
            calc.addView(angleRow("زاوية الفجر", c.fajrAngle, x -> c.fajrAngle = x));
            calc.addView(Ui.row(this, "المغرب", c.maghribByAngle ? "بالزاوية (ذهاب الحمرة)" : "بعد الغروب بدقائق", v ->
                    Ui.choose(this, "طريقة المغرب", new String[]{"بزاوية انخفاض الشمس (ذهاب الحمرة المشرقية)", "بعد الغروب بعدد دقائق"},
                            c.maghribByAngle ? 0 : 1, w -> { c.maghribByAngle = w == 0; save(); })));
            if (c.maghribByAngle) calc.addView(angleRow("زاوية المغرب", c.maghribAngle, x -> c.maghribAngle = x));
            else calc.addView(Ui.row(this, "المغرب بعد الغروب بـ", c.maghribMinutes + " د", v ->
                    Ui.input(this, "دقائق بعد الغروب", String.valueOf(c.maghribMinutes), true, s2 -> {
                        try { c.maghribMinutes = Math.max(0, Integer.parseInt(s2)); save(); } catch (Exception ignored) { }
                    })));
            calc.addView(Ui.row(this, "العشاء", c.ishaMinutes > 0 ? "بعد المغرب بـ " + c.ishaMinutes + " د" : "بالزاوية", v ->
                    Ui.choose(this, "طريقة العشاء", new String[]{"بزاوية انخفاض الشمس", "بعد المغرب بعدد دقائق"},
                            c.ishaMinutes > 0 ? 1 : 0, w -> {
                                if (w == 0) { c.ishaMinutes = 0; save(); }
                                else Ui.input(this, "دقائق بعد المغرب", "90", true, s2 -> {
                                    try { c.ishaMinutes = Math.max(1, Integer.parseInt(s2)); save(); } catch (Exception ignored) { }
                                });
                            })));
            if (c.ishaMinutes == 0) calc.addView(angleRow("زاوية العشاء", c.ishaAngle, x -> c.ishaAngle = x));
            calc.addView(Ui.row(this, "منتصف الليل", c.jafariMidnight ? "شرعي (الغروب ← الفجر)" : "فلكي (الغروب ← الشروق)", v ->
                    Ui.choose(this, "منتصف الليل", new String[]{"شرعي جعفري: منتصف ما بين الغروب والفجر", "فلكي: منتصف ما بين الغروب والشروق"},
                            c.jafariMidnight ? 0 : 1, w -> { c.jafariMidnight = w == 0; save(); })));
        }
        calc.addView(Ui.row(this, "العصر", c.asrFactor == 2 ? "ظل المثلين (الحنفي)" : "ظل المثل (الجعفري والجمهور)", v ->
                Ui.choose(this, "حساب العصر", new String[]{"ظل المثل — الجعفري والجمهور", "ظل المثلين — الحنفي"},
                        c.asrFactor == 2 ? 1 : 0, w -> { c.asrFactor = w == 1 ? 2 : 1; save(); })));
        calc.addView(Ui.text(this, "تعديل أوقات الأذان بالدقائق (+ يؤخّر، − يقدّم) للمطابقة مع تقويم المرجع المعتمد في مدينتك. "
                + "اضغط مطولاً على الرقم لكتابته مباشرة:", 13, false, Ui.MUTED));
        int[] base = Store.planner(this).dayTimes(LocalDate.now());
        for (int k = 0; k < PrayerCalc.COUNT; k++) {
            if (k == PrayerCalc.SUNSET) continue;
            calc.addView(offsetRow(c, k, base[k] - c.offsets[k]));
        }
        calc.addView(Ui.toggle(this, "نظام 24 ساعة", h24, on -> { c.use24h = on; save(); }));
        box.addView(calc);

        LinearLayout ad = Ui.card(this);
        ad.addView(Ui.title(this, "الأذان"));
        ad.addView(Ui.text(this, "يُرفع الأذان في المواقيت المفعّلة فقط (الافتراضي: الفجر والظهر والمغرب مع الجمع). لكل وقت مؤذن مستقل.", 13, false, Ui.MUTED));
        for (int k : PrayerCalc.ADHAN_PRAYERS) {
            final int kk = k;
            ad.addView(Ui.toggle(this, "أذان " + PrayerCalc.NAMES[k], c.adhanOn[k], on -> { c.adhanOn[kk] = on; save(); }));
            AudioItem a = c.audio(c.adhanAudio[k]);
            ad.addView(Ui.row(this, "      المؤذن", a == null ? "اختر…" : a.title, v ->
                    Ui.pickAudio(this, c, "صوت أذان " + PrayerCalc.NAMES[kk], 0, it -> { c.adhanAudio[kk] = it.id; save(); })));
        }
        ad.addView(Ui.button(this, "📂 إضافة مؤذن من ملف في هاتفي (لكل الأوقات)", v ->
                ImportAudioActivity.start(this, 0, it -> { for (int k : PrayerCalc.ADHAN_PRAYERS) c.adhanAudio[k] = it.id; save(); })));
        ad.addView(Ui.button(this, "استخدام مؤذن واحد لكل الأوقات", v ->
                Ui.pickAudio(this, c, "المؤذن", 0, it -> { for (int k : PrayerCalc.ADHAN_PRAYERS) c.adhanAudio[k] = it.id; save(); })));
        ad.addView(Ui.row(this, "هامش الأمان حول الأذان", Ui.minutes(c.guardMin), v ->
                Ui.input(this, "عدد الدقائق التي لا يُشغَّل فيها أي برنامج قبل الأذان وبعده", String.valueOf(c.guardMin), true, s -> {
                    try { c.guardMin = Math.max(0, Math.min(30, Integer.parseInt(s))); save(); } catch (Exception ignored) { }
                })));
        box.addView(ad);

        LinearLayout out = Ui.card(this);
        out.addView(Ui.title(this, "الصوت والمخرج"));
        out.addView(Ui.row(this, "مخرج الصوت", c.alarmStream ? "مسار المنبّه" : "مسار الوسائط", v ->
                Ui.choose(this, "مخرج الصوت", new String[]{
                        "مسار الوسائط — للربط بالمكسر عبر سماعة الأذن/AUX أو بلوتوث (موصى به)",
                        "مسار المنبّه — يعمل حتى في الوضع الصامت، وقد يخرج من سماعة الهاتف أيضاً"},
                        c.alarmStream ? 1 : 0, w -> { c.alarmStream = w == 1; save(); })));
        out.addView(Ui.toggle(this, "ضبط مستوى الصوت تلقائياً عند التشغيل", c.setVolume, on -> { c.setVolume = on; save(); }));
        out.addView(Ui.toggle(this, "إيقاف الأذان عند فتح شاشة الهاتف", PlayerService.stopOnScreen(this),
                on -> Store.state(this).edit().putBoolean("scrStop", on).apply()));
        out.addView(Ui.text(this, "يُستحسن تعطيله في هاتف المئذنة حتى لا ينقطع الأذان إذا فُتحت الشاشة.", 12, false, Ui.MUTED));
        out.addView(Ui.row(this, "مستوى الصوت", c.volume + "%", v ->
                Ui.input(this, "مستوى الصوت (10-100)", String.valueOf(c.volume), true, s -> {
                    try { c.volume = Math.max(10, Math.min(100, Integer.parseInt(s))); save(); } catch (Exception ignored) { }
                })));
        box.addView(out);

        LinearLayout net = Ui.card(this);
        net.addView(Ui.title(this, "الإنترنت (اختياري)"));
        net.addView(Ui.text(this, "التطبيق والأذان يعملان بدون إنترنت. يُستخدم الإنترنت عند توفره فقط لتحديد الموقع والتحقق من المواقيت وتحديث بداية الشهر حسب إعلان الرؤية.", 13, false, Ui.MUTED));
        net.addView(Ui.primary(this, "الإعداد التلقائي (الموقع + المواقيت + التقويم)", v -> { setupMode = true; locate(); }));
        net.addView(Ui.button(this, "التحقق من المواقيت عبر الإنترنت", v -> {
            Toast.makeText(this, "جاري التحقق…", Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                try {
                    Net.TimesCheck tc = Net.checkTimes(this);
                    runOnUiThread(() -> showTimesCheck(tc, ""));
                } catch (Exception e) {
                    runOnUiThread(() -> Ui.info(this, "تعذّر التحقق", "تأكد من الاتصال بالإنترنت.\n" + e.getMessage()));
                }
            }).start();
        }));
        net.addView(Ui.button(this, "مزامنة التقويم الهجري الآن", v -> syncNow(true)));
        long last = Store.state(this).getLong("lastSync", 0);
        net.addView(Ui.text(this, "آخر مزامنة ناجحة: " + (last == 0 ? "لم تتم بعد" : Ui.gdate(dayOf(last)) + " " + Ui.time(last, c.use24h)), 13, false, Ui.MUTED));
        String msg = Store.state(this).getString("syncMsg", "");
        if (!msg.isEmpty()) net.addView(Ui.text(this, "رسالة التقويم: " + msg, 13, true, Ui.GOLD));
        String url = Net.hijriUrl(c);
        net.addView(Ui.row(this, "مصدر التقويم", url.isEmpty() ? "غير محدد" : "محدد ✓", v ->
                Ui.input(this, "رابط ملف بدايات الأشهر (hijri.json) — اتركه فارغاً للرابط الافتراضي", c.hijriUrl, false, s2 -> { c.hijriUrl = s2; save(); })));
        box.addView(net);

        LinearLayout bk = Ui.card(this);
        bk.addView(Ui.title(this, "نسخة احتياطية"));
        bk.addView(Ui.text(this, "ملف واحد فيه الإعدادات والبرامج والمناسبات، وعلامات القراءة والأذكار والمسبحة، والجوامع التي تتابعها"
                + (MosqueNews.myCode(this).isEmpty() ? "" : "، وجامعك (يعود إليك على الهاتف الجديد تلقائياً)")
                + ". احفظه في مكان آمن أو أرسله لنفسك. الملفات الصوتية لا تُنسخ.", 13, false, Ui.MUTED));
        LinearLayout r = Ui.hbox(this);
        r.addView(Ui.eq(this, Ui.button(this, "⬆ حفظ نسخة احتياطية", v -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, "المئذنة-نسخة-احتياطية-" + java.time.LocalDate.now() + ".json"), REQ_EXPORT))), Ui.eqLp(this, 50));
        r.addView(Ui.eq(this, Ui.button(this, "⬇ استرجاع", v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_RESTORE))), Ui.eqLp(this, 50));
        bk.addView(r);
        box.addView(bk);
        if (Admin.loggedIn(this)) {
            LinearLayout adm = Ui.card(this);
            adm.addView(Ui.title(this, "🛡 المشرف"));
            adm.addView(Ui.row(this, "📊 حالة الخادم والاستهلاك", "الجوامع والشاشات وحدود الخطة المجانية",
                    v -> startActivity(new Intent(this, AdminStatsActivity.class))));
            adm.addView(Ui.row(this, "🕌 الجوامع المسجّلة", "أسماؤها ومدنها، وحذف أي جامع",
                    v -> startActivity(new Intent(this, AdminMosquesActivity.class))));
            adm.addView(Ui.row(this, "📱 طلبات توثيق الجوامع", "تأكيد أرقام المسؤولين، ورقم واتسابك لاستقبالها",
                    v -> startActivity(new Intent(this, AdminVerifyActivity.class))));
            box.addView(adm);
        }

        LinearLayout ab = Ui.card(this);
        ab.addView(Ui.title(this, "للعمل الموثوق في الخلفية"));
        ab.addView(Ui.text(this, "• اترك الهاتف موصولاً بالشاحن واستثنِ التطبيق من توفير البطارية (من الرئيسية).\n"
                + "• في هواتف شاومي وأوبو وهواوي وسامسونج: فعّل «التشغيل التلقائي» واجعل البطارية «غير مقيّدة» للتطبيق من إعدادات الهاتف.\n"
                + "• لا تغلق التطبيق من قائمة التطبيقات الأخيرة على بعض الهواتف.\n"
                + "• يُعاد ضبط الجدول تلقائياً بعد إعادة تشغيل الهاتف أو تغيير الوقت.", 13, false, Color.BLACK));
        ab.addView(Ui.button(this, "مصادر المحتوى والتراخيص", v -> Ui.info(this, "مصادر المحتوى",
                "• نص القرآن الكريم: مشروع تنزيل (Tanzil.net)، النص العثماني، منسوخ حرفياً بلا تعديل وفق شروطه:\n"
                + Content.tanzilNotice(this)
                + "\n\n• الأدعية والزيارات والأعمال: مكتبة تطبيق Shia Companion المفتوحة المصدر (رخصة MIT، © 2020 Saeed Jassani)، "
                + "ومصدرها مفاتيح الجنان والمصادر الكلاسيكية. وُحّد الإملاء إلى الرسم العربي القياسي (الياء والتاء المربوطة والهمزات) دون تغيير الكلمات.\n\n"
                + "• تلاوات القرآن: تُنزَّل مباشرة من mp3quran.net عبر واجهته البرمجية العامة.\n\n"
                + "• التفاسير (الميزان، الصافي): من مشروع Furqan Apps ‏(github.com/app-furqan/quran-app-data) برخصة CC BY-ND 4.0، تُنزَّل كما هي دون تعديل.\n\n"
                + "• الاستماع آية بآية: من everyayah.com.\n\n"
                + "• أصوات المؤذنين والأدعية والزيارات: روابط لتسجيلات منشورة للعامة على أرشيف الإنترنت (archive.org)، عبر فهرس catalog.json الذي يديره مسؤول التطبيق، أو مما يضيفه المستخدم.")));
        ab.addView(Ui.button(this, "فتح إعدادات التطبيق في الهاتف", v ->
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))));
        box.addView(ab);

        // ------------------------------------------------ عن التطبيق والتواصل مع المصمم
        String ver = "";
        try { ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
        LinearLayout about = Ui.card(this);
        about.addView(Ui.title(this, "عن التطبيق"));
        about.addView(Ui.text(this, "المئذنة الجعفرية — الإصدار " + ver, 15, true, Ui.GREEN));
        about.addView(Ui.text(this, "تطبيق مجاني بلا إعلانات، صدقة جارية لخدمة المساجد والحسينيات.", 13, false, Ui.MUTED));
        about.addView(Ui.text(this, "للملاحظات والاقتراحات والإبلاغ عن الأخطاء تواصل معنا:", 13, false, Ui.MUTED));
        final String verF = ver;
        LinearLayout cr = Ui.hbox(this);
        cr.addView(Ui.eq(this, Ui.button(this, "✉ البريد", v -> {
            Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + CONTACT_EMAIL))
                    .putExtra(Intent.EXTRA_SUBJECT, "المئذنة الجعفرية " + verF);
            try { startActivity(i); } catch (Exception e) { Toast.makeText(this, "لا يوجد تطبيق بريد في هذا الهاتف", Toast.LENGTH_LONG).show(); }
        })), Ui.eqLp(this, 50));
        cr.addView(Ui.eq(this, Ui.button(this, "💬 واتساب", v -> {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + CONTACT_WHATSAPP
                    + "?text=" + Uri.encode("السلام عليكم، بخصوص تطبيق المئذنة الجعفرية " + verF + ": ")));
            try { startActivity(i); } catch (Exception e) { Toast.makeText(this, "تعذّر فتح واتساب", Toast.LENGTH_LONG).show(); }
        })), Ui.eqLp(this, 50));
        about.addView(cr);
        LinearLayout sr = Ui.hbox(this);
        sr.addView(Ui.eq(this, Ui.button(this, "↗ مشاركة التطبيق", v -> {
            Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,
                    "تطبيق «المئذنة الجعفرية» — الأذان والمواقيت الجعفرية والأدعية والزيارات، مجاني بلا إعلانات:\n"
                            + "https://play.google.com/store/apps/details?id=" + getPackageName());
            startActivity(Intent.createChooser(i, "مشاركة التطبيق"));
        })), Ui.eqLp(this, 50));
        sr.addView(Ui.eq(this, Ui.button(this, "★ تقييم التطبيق", v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + getPackageName()))); }
            catch (Exception e) { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + getPackageName()))); }
        })), Ui.eqLp(this, 50));
        about.addView(sr);
        box.addView(about);

        // ------------------------------------------------ عدّاد التنصيبات (يظهر للجميع)
        LinearLayout cc = HomeUi.card(this);
        cc.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));
        cc.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView cl = Ui.text(this, "عدد من نصّبوا التطبيق", 15, true, Ui.MUTED);
        cl.setGravity(Gravity.CENTER);
        cc.addView(cl);
        counterView = Ui.text(this, fmtCount(Counter.lastKnown(this)), 34, true, Ui.GREEN);
        counterView.setGravity(Gravity.CENTER);
        cc.addView(counterView);
        TextView cn = Ui.text(this, "﴿وَأَمَّا مَا يَنفَعُ النَّاسَ فَيَمْكُثُ فِي الْأَرْضِ﴾", 15, false, Ui.GOLD);
        cn.setTypeface(Fonts.typeface(this, "q"));
        cn.setGravity(Gravity.CENTER);
        cc.addView(cn);
        counterCard = cc;
        cc.setVisibility(Counter.enabled(this) || Counter.lastKnown(this) >= 0 ? View.VISIBLE : View.GONE);
        box.addView(cc);
        h.removeCallbacks(counterTick);
        h.post(counterTick);
    }

    private TextView counterView;
    private View counterCard;

    private static String fmtCount(long n) {
        if (n < 0) return "…";
        return HomeUi.ar(String.format(Locale.US, "%,d", n).replace(',', '٬'));
    }

    /** يقرأ العدد الآن ثم كل دقيقة ما دام «الضبط» مفتوحاً */
    private final Runnable counterTick = new Runnable() {
        @Override public void run() {
            if (tab != 3 || counterView == null) return;
            final android.content.Context app = getApplicationContext();
            new Thread(() -> {
                long n = Counter.read(app);
                h.post(() -> {
                    if (counterView == null || tab != 3) return;
                    if (n >= 0) { counterView.setText(fmtCount(n)); counterCard.setVisibility(View.VISIBLE); }
                    else if (!Counter.enabled(app)) counterCard.setVisibility(View.GONE);
                });
            }).start();
            h.postDelayed(this, 60_000);
        }
    };

    static final String CONTACT_EMAIL = "hayderalkwaz12122002@gmail.com";
    static final String CONTACT_WHATSAPP = "9647706010761";

    private interface DoubleSetter { void set(double v); }

    private View angleRow(String label, double val, DoubleSetter set) {
        return Ui.row(this, label, val + "°", v -> Ui.input(this, label, String.valueOf(val), true, s -> {
            try { set.set(Double.parseDouble(s)); save(); } catch (Exception ignored) { }
        }));
    }

    @SuppressWarnings("MissingPermission")
    // ---------------------------------------------------------------- تحديث الموقع تلقائياً
    /** المسافة التي يُعدّ بعدها الهاتف قد انتقل إلى مكان آخر */
    private static final double AUTO_KM = 3.0;

    static boolean autoLocOn(android.content.Context c) { return Store.state(c).getBoolean("autoLoc", true); }

    /**
     * عند فتح التطبيق: يقرأ الموقع بصمت (دون طلب إذن ودون رسائل) إن كان الإذن ممنوحاً،
     * ولا يغيّر شيئاً إلا إذا ابتعد الهاتف أكثر من 3 كم عن الموقع المحفوظ.
     */
    private void autoLocate() {
        if (!autoLocOn(this) || setupMode) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        long last = Store.state(this).getLong("autoLocAt", 0);
        if (System.currentTimeMillis() - last < 15 * 60_000L) return;
        Store.state(this).edit().putLong("autoLocAt", System.currentTimeMillis()).apply();
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm == null) return;
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException ignored) { }
        if (best != null && System.currentTimeMillis() - best.getTime() < 30 * 60_000L) { autoApply(best); return; }
        String prov = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER
                : (lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER : null);
        if (prov == null) return; // خدمة الموقع مغلقة: لا إزعاج
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(prov, null, getMainExecutor(), l -> { if (l != null) autoApply(l); });
            } else {
                lm.requestSingleUpdate(prov, new android.location.LocationListener() {
                    @Override public void onLocationChanged(Location l) { autoApply(l); }
                    @Override public void onStatusChanged(String p, int st, Bundle e) { }
                    @Override public void onProviderEnabled(String p) { }
                    @Override public void onProviderDisabled(String p) { }
                }, Looper.getMainLooper());
            }
        } catch (SecurityException ignored) { }
    }

    private void autoApply(Location l) {
        Config c = cfg();
        double km = iq.jafari.mathana.core.Qibla.distanceKm(c.lat, c.lng, l.getLatitude(), l.getLongitude());
        if (km < AUTO_KM) return;
        if (l.hasAccuracy() && l.getAccuracy() > 5000) return; // موقع غير دقيق: لا نغيّر المواقيت به
        final double la = l.getLatitude(), lo = l.getLongitude();
        c.lat = la; c.lng = lo;
        c.city = "موقعي الحالي";
        Store.save(this);
        Scheduler.scheduleNext(this);
        PrayerWidget.updateAll(this);
        Notify.refreshOngoing(this);
        render();
        new Thread(() -> {
            String name = null;
            try {
                android.location.Geocoder g = new android.location.Geocoder(this, new Locale("ar"));
                @SuppressWarnings("deprecation")
                List<android.location.Address> a = g.getFromLocation(la, lo, 1);
                if (a != null && !a.isEmpty()) {
                    android.location.Address ad = a.get(0);
                    name = ad.getLocality() != null ? ad.getLocality() : (ad.getSubAdminArea() != null ? ad.getSubAdminArea() : ad.getAdminArea());
                }
            } catch (Exception ignored) { }
            final String n = name;
            runOnUiThread(() -> {
                if (n != null && !n.isEmpty() && cfg().lat == la) { cfg().city = n; Store.save(this); render(); }
                Toast.makeText(this, "📍 تم تحديث الموقع تلقائياً إلى " + cfg().city + " — وأُعيد حساب المواقيت", Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    private void locate() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_PERM_LOC);
            return;
        }
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        Location best = null;
        for (String p : lm.getProviders(true)) {
            try {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (SecurityException ignored) { }
        }
        if (best != null && System.currentTimeMillis() - best.getTime() < 6 * 3600_000L) { applyLocation(best); return; }
        String prov = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : LocationManager.GPS_PROVIDER;
        if (!lm.isProviderEnabled(prov)) {
            if (best != null) applyLocation(best);
            else ipFallback("خدمة الموقع (GPS) مغلقة في الهاتف.");
            return;
        }
        Toast.makeText(this, "جاري تحديد الموقع…", Toast.LENGTH_SHORT).show();
        final Location fallback = best;
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(prov, null, getMainExecutor(), l -> {
                    if (l != null) applyLocation(l);
                    else if (fallback != null) applyLocation(fallback);
                    else ipFallback("تعذّر الحصول على إشارة الموقع.");
                });
            } else {
                lm.requestSingleUpdate(prov, new android.location.LocationListener() {
                    @Override public void onLocationChanged(Location l) { applyLocation(l); }
                    @Override public void onStatusChanged(String p, int st, Bundle e) { }
                    @Override public void onProviderEnabled(String p) { }
                    @Override public void onProviderDisabled(String p) { }
                }, Looper.getMainLooper());
            }
        } catch (SecurityException e) {
            ipFallback("لا يوجد إذن للموقع.");
        }
    }

    /** آخر حل: الموقع التقريبي من عنوان الإنترنت (على مستوى المدينة) */
    private void ipFallback(String why) {
        Toast.makeText(this, why + " جاري التقدير عبر الإنترنت…", Toast.LENGTH_LONG).show();
        new Thread(() -> {
            Object[] r = Net.ipLocation();
            runOnUiThread(() -> {
                if (r == null) {
                    Ui.info(this, "الموقع", why + "\nوتعذّر التقدير عبر الإنترنت. اختر المدينة من القائمة أو أدخل الإحداثيات.");
                    if (setupMode) continueSetup();
                    return;
                }
                Config c = cfg();
                c.lat = (Double) r[0]; c.lng = (Double) r[1];
                c.city = ((String) r[2]).isEmpty() ? "موقع تقريبي" : r[2] + " (تقريبي)";
                save();
                Ui.info(this, "موقع تقريبي",
                        "حُدّد الموقع تقريبياً من الإنترنت: " + c.city + "\n"
                        + "قد يُظهر مدينة مزوّد الإنترنت لا مدينة الجامع. تأكد منه، والأدق: تشغيل GPS ثم «تحديد الموقع تلقائياً» من الإعدادات.");
                if (setupMode) continueSetup();
            });
        }).start();
    }

    private void applyLocation(Location l) {
        Config c = cfg();
        c.lat = l.getLatitude();
        c.lng = l.getLongitude();
        c.city = "موقع الجامع";
        save();
        Toast.makeText(this, String.format(Locale.US, "تم تحديد الموقع: %.4f , %.4f", c.lat, c.lng), Toast.LENGTH_LONG).show();
        final double la = c.lat, lo = c.lng;
        new Thread(() -> {
            String name = null;
            try {
                android.location.Geocoder g = new android.location.Geocoder(this, new Locale("ar"));
                @SuppressWarnings("deprecation")
                List<android.location.Address> a = g.getFromLocation(la, lo, 1);
                if (a != null && !a.isEmpty()) {
                    android.location.Address ad = a.get(0);
                    name = ad.getLocality() != null ? ad.getLocality() : (ad.getSubAdminArea() != null ? ad.getSubAdminArea() : ad.getAdminArea());
                }
            } catch (Exception ignored) { }
            final String n = name;
            runOnUiThread(() -> {
                if (n != null && !n.isEmpty() && cfg().lat == la) { cfg().city = n; save(); }
                if (setupMode) continueSetup();
            });
        }).start();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == REQ_PERM_LOC) {
            boolean ok = false;
            for (int r : res) ok |= r == PackageManager.PERMISSION_GRANTED;
            if (ok) locate(); else ipFallback("لم يُمنح إذن الموقع.");
        } else render();
    }

    // =================================================================== نتائج الاختيار
    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == REQ_IMPORT) {
            List<Uri> uris = new ArrayList<>();
            if (data.getClipData() != null)
                for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
            else if (data.getData() != null) uris.add(data.getData());
            final int cat = pendingCat;
            Toast.makeText(this, "جاري استيراد " + uris.size() + " ملف…", Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                List<AudioItem> added = new ArrayList<>();
                int failed = 0;
                for (Uri u : uris) {
                    try { added.add(importUri(u, cat)); } catch (Exception e) { failed++; }
                }
                final int f = failed;
                runOnUiThread(() -> {
                    cfg().library.addAll(added);
                    save();
                    Toast.makeText(this, "تمت إضافة " + added.size() + (f > 0 ? " — فشل " + f : ""), Toast.LENGTH_LONG).show();
                });
            }).start();
        } else if (req == REQ_EXPORT && data.getData() != null) {
            try (OutputStream o = getContentResolver().openOutputStream(data.getData())) {
                o.write(Backup.export(this).toString(1).getBytes(StandardCharsets.UTF_8));
                Store.state(this).edit().putLong("backupAt", System.currentTimeMillis()).apply();
                Toast.makeText(this, "تم حفظ النسخة الاحتياطية", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Ui.info(this, "خطأ", String.valueOf(e.getMessage()));
            }
        } else if (req == REQ_RESTORE && data.getData() != null) {
            try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                JSONObject bj = new JSONObject(Store.readAll(in));
                Store.fromJson(Backup.isFull(bj) ? bj.getJSONObject("config") : bj);   // تحقق من صلاحية الملف قبل السؤال
                Ui.confirm(this, "استبدال الإعدادات والبرامج الحالية بالنسخة الاحتياطية؟ (تبقى الملفات الصوتية كما هي، وأعد اختيار المؤذن وملفات البرامج إن لزم)", () -> {
                    String[] mq;
                    try { mq = Backup.restore(this, bj); } catch (Exception e) { Ui.info(this, "ملف غير صالح", String.valueOf(e.getMessage())); return; }
                    render();
                    if (mq == null) { Toast.makeText(this, "تم الاسترجاع", Toast.LENGTH_LONG).show(); return; }
                    // استعادة الجامع على هذا الهاتف برمز الاسترجاع المحفوظ في النسخة
                    android.content.Context app = getApplicationContext();
                    new Thread(() -> {
                        String err = MosqueNews.recover(app, mq[0], mq[1]);
                        runOnUiThread(() -> {
                            Ui.info(this, "تم الاسترجاع", err == null ? "عادت الإعدادات، وعاد جامعك (" + HomeUi.ar(mq[0]) + ") إلى هذا الهاتف."
                                    : "عادت الإعدادات. تعذّرت استعادة الجامع الآن: " + err + "\nيمكنك استعادته لاحقاً من «جامعي» برمز الاسترجاع.");
                            render();
                        });
                    }).start();
                });
            } catch (Exception e) {
                Ui.info(this, "ملف غير صالح", String.valueOf(e.getMessage()));
            }
        }
    }
}
