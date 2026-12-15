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
    private static final String[] TABS = {"الرئيسية", "البرامج", "المكتبة", "التقويم", "الإعدادات"};

    private FrameLayout content;
    private LinearLayout tabBar;
    private int tab = 0;
    private int pendingCat = 0;
    private int libFilter = -1;
    private int viewY = 0, viewM = 0;
    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView countdown;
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
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.header(this, getString(R.string.app_name), false);
        root.addView(top);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        tabBar = Ui.hbox(this);
        tabBar.setBackgroundColor(Color.WHITE);
        root.addView(tabBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);
        Ui.fitSystemBars(root, top, tabBar);
        if (b != null) tab = b.getInt("tab", 0);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_PERM_NOTIF);
        if (!Store.state(this).getBoolean("setupDone", false)) h.post(this::showSetup);
    }

    // =================================================================== الإعداد الأول (يحتاج إنترنت مرة واحدة)
    private void showSetup() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("أهلاً بك في المأذنة الجعفرية")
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
                AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
                if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) requestExactAlarms();
                if (ftc != null) showTimesCheck(ftc, "\nالتقويم الهجري: " + hj);
                else Ui.info(this, "انتهى الإعداد", "تعذّر التحقق من المواقيت (لا يوجد إنترنت؟)، والمواقيت محسوبة محلياً بدقة.\n\nالتقويم الهجري: " + hj);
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
                    .append(diff[k] == 0 ? "  ✓" : (Math.abs(diff[k]) == 1 ? "  (دقيقة احتياط)" : "  ⚠ فرق " + diff[k] + " د")).append("\n");
        }
        if (tc.zoneMismatch) b.append("\n⚠ المنطقة الزمنية للهاتف لا تطابق موقع الجامع (").append(tc.zone).append("). صحّح ساعة الهاتف من إعداداته.\n");
        b.append(bigDiff ? "\nيوجد فرق ملحوظ — راجع الإحداثيات أو اعتمد الفروق كتعديل." : "\nالمواقيت مطابقة. فرق الدقيقة الواحدة هو احتياط التقريب للأعلى.");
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
    protected void onResume() {
        super.onResume();
        Scheduler.scheduleNext(this);
        SyncJob.schedule(this);
        render();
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
        tabBar.removeAllViews();
        for (int i = 0; i < TABS.length; i++) {
            final int k = i;
            TextView t = Ui.text(this, TABS[i], 14, i == tab, i == tab ? Ui.GREEN : Ui.MUTED);
            t.setGravity(Gravity.CENTER);
            int p = Ui.dp(this, 14);
            t.setPadding(0, p, 0, p);
            t.setOnClickListener(v -> { tab = k; render(); });
            tabBar.addView(t, Ui.weight(1));
        }
        content.removeAllViews();
        ScrollView sv = new ScrollView(this);
        LinearLayout box = Ui.vbox(this);
        int p = Ui.dp(this, 12);
        box.setPadding(p, p, p, p);
        sv.addView(box);
        content.addView(sv);
        countdown = null;
        switch (tab) {
            case 0: home(box); break;
            case 1: programs(box); break;
            case 2: library(box); break;
            case 3: calendar(box); break;
            default: settings(box);
        }
    }

    // =================================================================== الرئيسية
    private void home(LinearLayout box) {
        Config c = cfg();
        Planner pl = Store.planner(this);
        LocalDate today = LocalDate.now();
        renderedDay = today;
        Hijri.HDate hd = pl.hijri().of(today);

        LinearLayout head = Ui.card(this);
        TextView ht = Ui.text(this, hd.toString(), 22, true, Ui.GREEN);
        ht.setGravity(Gravity.CENTER);
        head.addView(ht);
        TextView gt = Ui.text(this, Ui.gdate(today) + " — " + c.city, 15, false, Ui.MUTED);
        gt.setGravity(Gravity.CENTER);
        head.addView(gt);
        for (HEvent e : pl.eventsOn(today)) {
            TextView et = Ui.text(this, "◆ " + e.title, 15, true, e.type == 2 ? Ui.RED : Ui.GOLD);
            et.setGravity(Gravity.CENTER);
            head.addView(et);
        }
        List<HEvent> tonight = pl.eventsOn(today.plusDays(1));
        if (!tonight.isEmpty()) {
            TextView et = Ui.text(this, "الليلة: " + tonight.get(0).title, 13, false, Ui.MUTED);
            et.setGravity(Gravity.CENTER);
            head.addView(et);
        }
        box.addView(head);

        LinearLayout quick = Ui.hbox(this);
        quick.addView(Ui.primary(this, "🧭 القبلة", v -> startActivity(new Intent(this, QiblaActivity.class))), Ui.weight(1));
        View qgap = new View(this);
        quick.addView(qgap, new LinearLayout.LayoutParams(Ui.dp(this, 8), 1));
        quick.addView(Ui.primary(this, "📺 شاشة الجامع", v -> startActivity(new Intent(this, MosqueTvActivity.class))), Ui.weight(1));
        quick.setPadding(0, 0, 0, Ui.dp(this, 10));
        box.addView(quick);

        warnings(box, c);

        LinearLayout times = Ui.card(this);
        times.addView(Ui.title(this, "مواقيت اليوم (جعفري)"));
        int[] tm = pl.dayTimes(today);
        int nowMin = LocalTime.now().getHour() * 60 + LocalTime.now().getMinute();
        int nextIdx = -1;
        int[] order = {PrayerCalc.FAJR, PrayerCalc.SUNRISE, PrayerCalc.DHUHR, PrayerCalc.ASR, PrayerCalc.MAGHRIB, PrayerCalc.ISHA, PrayerCalc.MIDNIGHT};
        for (int k : order) if (nextIdx < 0 && tm[k] > nowMin && k != PrayerCalc.SUNRISE && k != PrayerCalc.MIDNIGHT) nextIdx = k;
        for (int k : order) {
            String name = PrayerCalc.NAMES[k] + (c.adhanOn[k] && k != PrayerCalc.SUNRISE && k != PrayerCalc.MIDNIGHT ? "  🔊" : "");
            LinearLayout r = Ui.row(this, name, Ui.hm(tm[k], c.use24h), null);
            if (k == nextIdx) {
                r.setBackgroundColor(Color.parseColor("#E7F1EC"));
                ((TextView) r.getChildAt(0)).setTypeface(Typeface.DEFAULT_BOLD);
            }
            times.addView(r);
        }
        countdown = Ui.text(this, "", 15, true, Ui.GOLD);
        countdown.setGravity(Gravity.CENTER);
        countdown.setPadding(0, Ui.dp(this, 6), 0, 0);
        times.addView(countdown);
        box.addView(times);
        updateCountdown();

        LinearLayout sched = Ui.card(this);
        sched.addView(Ui.title(this, "جدول التشغيل لليوم"));
        List<Planner.Slot> slots = pl.day(today, true);
        if (slots.isEmpty()) sched.addView(Ui.text(this, "لا يوجد شيء مجدول. فعّل الأذان واختر المؤذن من «الإعدادات»، وأضف البرامج من «البرامج».", 14, false, Ui.MUTED));
        for (Planner.Slot s : slots) {
            String line = Ui.time(s.start, c.use24h) + "  —  " + s.title;
            TextView t = Ui.text(this, line, 15, s.kind == Planner.ADHAN, s.skipped ? Ui.MUTED : (s.kind == Planner.ADHAN ? Ui.GREEN : Color.BLACK));
            t.setPadding(0, Ui.dp(this, 4), 0, 0);
            sched.addView(t);
            String sub = s.kind == Planner.PROGRAM ? ("حتى " + Ui.time(s.end(), c.use24h) + (s.note.isEmpty() ? "" : " · " + s.note)) : "";
            if (!sub.isEmpty()) sched.addView(Ui.text(this, "      " + sub, 12, false, s.skipped ? Ui.RED : Ui.MUTED));
        }
        long nextAt = Store.state(this).getLong("nextAt", 0);
        if (nextAt > 0) {
            sched.addView(Ui.divider(this));
            sched.addView(Ui.text(this, "المنبّه القادم: " + Store.state(this).getString("nextTitle", "") + " — "
                    + Ui.time(nextAt, c.use24h) + (dayOf(nextAt).equals(today) ? "" : " (غداً أو لاحقاً)"), 13, false, Ui.MUTED));
        }
        box.addView(sched);

        LinearLayout btns = Ui.hbox(this);
        btns.addView(Ui.button(this, "■ إيقاف الصوت الآن", v -> PlayerService.stop(this)), Ui.weight(1));
        btns.addView(Ui.button(this, "▶ تجربة الأذان", v -> {
            AudioItem a = null;
            for (int k : PrayerCalc.ADHAN_PRAYERS) if (a == null) a = c.audio(c.adhanAudio[k]);
            if (a == null) Ui.info(this, "تجربة", "لم يتم اختيار صوت الأذان بعد (الإعدادات ← الأذان).");
            else PlayerService.test(this, "تجربة الأذان", a.id);
        }), Ui.weight(1));
        box.addView(btns);
        String np = PlayerService.nowPlaying;
        if (np != null) box.addView(Ui.text(this, "يعمل الآن: " + np, 14, true, Ui.GOLD));
    }

    private static LocalDate dayOf(long ms) {
        return java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
    }

    private void updateCountdown() {
        if (countdown == null) return;
        Planner pl = Store.planner(this);
        long now = System.currentTimeMillis();
        LocalDate d = LocalDate.now();
        for (int day = 0; day < 2; day++, d = d.plusDays(1)) {
            int[] tm = pl.dayTimes(d);
            for (int k : new int[]{PrayerCalc.FAJR, PrayerCalc.DHUHR, PrayerCalc.ASR, PrayerCalc.MAGHRIB, PrayerCalc.ISHA}) {
                long t = pl.at(d, tm[k]);
                if (t > now) {
                    long s = (t - now) / 1000;
                    countdown.setText(String.format(Locale.US, "المتبقي على %s: %02d:%02d:%02d", PrayerCalc.NAMES[k], s / 3600, (s / 60) % 60, s % 60));
                    return;
                }
            }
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
                Ui.info(this, "توفير البطارية", "ستُفتح قائمة التطبيقات: اختر «كل التطبيقات»، ثم «المأذنة الجعفرية»، ثم «عدم التحسين» أو «غير مقيّد».");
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
                if (on && p.audio.isEmpty()) {
                    v.setChecked(false);
                    Ui.info(this, p.title, "اختر الملفات الصوتية للبرنامج أولاً (انقر على البرنامج لتعديله).");
                    return;
                }
                p.enabled = on; save();
            });
            top.addView(sw);
            card.addView(top);
            card.addView(Ui.text(this, ProgramActivity.describe(p, c), 13, false, Ui.MUTED));
            card.setOnClickListener(v -> startActivity(new Intent(this, ProgramActivity.class).putExtra("id", p.id)));
            box.addView(card);
        }
    }

    // =================================================================== المكتبة
    private static final String[][] SECTIONS = {
            {SectionActivity.QURAN, "📖 القرآن الكريم"}, {"dua", "🤲 الأدعية"}, {"ziyarat", "🕌 الزيارات"},
            {"munajat", "💬 المناجاة"}, {"sahifa", "📜 الصحيفة السجادية"}, {"aamal", "🗓️ الأعمال والمناسبات"},
            {"taqibat", "📿 التعقيبات"}, {"salat", "🧎 الصلوات"}, {"baqiyat", "✨ الباقيات الصالحات"},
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
            rowL.addView(bt, Ui.weight(1));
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
            acts.addView(Ui.button(this, "▶ استماع", v -> PlayerService.test(this, a.title, a.id)), Ui.weight(1));
            acts.addView(Ui.button(this, "تعديل", v -> editAudio(a)), Ui.weight(1));
            acts.addView(Ui.button(this, "حذف", v -> Ui.confirm(this, "حذف «" + a.title + "»؟ سيُزال من البرامج والأذان أيضاً.", () -> {
                c.library.remove(a);
                new File(a.file).delete();
                for (Program p : c.programs) p.audio.remove(a.id);
                for (int k = 0; k < c.adhanAudio.length; k++) if (a.id.equals(c.adhanAudio[k])) c.adhanAudio[k] = null;
                save();
            })), Ui.weight(1));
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
    private void calendar(LinearLayout box) {
        Config c = cfg();
        Planner pl = Store.planner(this);
        Hijri hj = pl.hijri();
        if (viewY == 0) { Hijri.HDate t = hj.of(LocalDate.now()); viewY = t.y; viewM = t.m; }

        LinearLayout nav = Ui.hbox(this);
        nav.addView(Ui.button(this, "◀ السابق", v -> { viewM--; if (viewM < 1) { viewM = 12; viewY--; } render(); }), Ui.weight(1));
        TextView mt = Ui.text(this, Hijri.MONTHS[viewM - 1] + " " + viewY, 18, true, Ui.GREEN);
        mt.setGravity(Gravity.CENTER);
        nav.addView(mt, Ui.weight(1.3f));
        nav.addView(Ui.button(this, "التالي ▶", v -> { viewM++; if (viewM > 12) { viewM = 1; viewY++; } render(); }), Ui.weight(1));
        box.addView(nav);

        LocalDate first = hj.firstDay(viewY, viewM);
        int len = hj.length(viewY, viewM);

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
        ev.addView(Ui.title(this, "مناسبات " + Hijri.MONTHS[viewM - 1]));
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

        LinearLayout loc = Ui.card(this);
        loc.addView(Ui.title(this, "الموقع"));
        loc.addView(Ui.row(this, "المدينة", c.city, v -> {
            String[] names = new String[CITIES.length];
            for (int i = 0; i < names.length; i++) names[i] = CITIES[i][0];
            Ui.choose(this, "اختر المدينة", names, -1, w -> {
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
        box.addView(loc);

        LinearLayout tv = Ui.card(this);
        tv.addView(Ui.title(this, "شاشة الجامع والإقامة"));
        String mn = MosqueTvActivity.mosqueName(this);
        tv.addView(Ui.row(this, "اسم الجامع", mn.isEmpty() ? "لم يُحدَّد" : mn, v -> MosqueTvActivity.settings(this, this::render)));
        StringBuilder iqs = new StringBuilder();
        for (int k : MosqueTvActivity.PRAYERS) {
            int m = MosqueTvActivity.iqama(this, k);
            if (iqs.length() > 0) iqs.append(" · ");
            iqs.append(PrayerCalc.NAMES[k]).append(" ").append(m > 0 ? m + " د" : "جمعاً");
        }
        tv.addView(Ui.text(this, "الإقامة بعد الأذان: " + iqs, 13, false, Ui.MUTED));
        LinearLayout tvb = Ui.hbox(this);
        tvb.addView(Ui.button(this, "الإعداد", v -> MosqueTvActivity.settings(this, this::render)), Ui.weight(1));
        tvb.addView(Ui.button(this, "📺 تشغيل الشاشة", v -> startActivity(new Intent(this, MosqueTvActivity.class))), Ui.weight(1));
        tv.addView(tvb);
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
        calc.addView(Ui.text(this, "تعديل احتياطي بالدقائق لكل وقت (للمطابقة مع تقويم المرجع المعتمد في مدينتك):", 13, false, Ui.MUTED));
        for (int k = 0; k < PrayerCalc.COUNT; k++) {
            if (k == PrayerCalc.SUNSET) continue;
            final int kk = k;
            calc.addView(Ui.row(this, PrayerCalc.NAMES[k], (c.offsets[k] >= 0 ? "+" : "") + c.offsets[k] + " د", v ->
                    Ui.input(this, "تعديل " + PrayerCalc.NAMES[kk] + " بالدقائق (سالب للتقديم)", String.valueOf(c.offsets[kk]), true, s -> {
                        try { c.offsets[kk] = Integer.parseInt(s); save(); } catch (Exception ignored) { }
                    })));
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
        ad.addView(Ui.button(this, "استخدام مؤذن واحد لكل الأوقات", v ->
                Ui.pickAudio(this, c, "المؤذن", 0, it -> { for (int k : PrayerCalc.ADHAN_PRAYERS) c.adhanAudio[k] = it.id; save(); })));
        ad.addView(Ui.row(this, "هامش الأمان حول الأذان", c.guardMin + " دقيقة", v ->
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
        bk.addView(Ui.text(this, "تصدير الإعدادات والبرامج والمناسبات لنقلها إلى جهاز جامع آخر (الملفات الصوتية لا تُنسخ).", 13, false, Ui.MUTED));
        LinearLayout r = Ui.hbox(this);
        r.addView(Ui.button(this, "تصدير", v -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, "jafari-minaret-backup.json"), REQ_EXPORT)), Ui.weight(1));
        r.addView(Ui.button(this, "استيراد", v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_RESTORE)), Ui.weight(1));
        bk.addView(r);
        box.addView(bk);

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
        about.addView(Ui.text(this, "المأذنة الجعفرية — الإصدار " + ver, 15, true, Ui.GREEN));
        about.addView(Ui.text(this, "تطبيق مجاني بلا إعلانات، صدقة جارية لخدمة المساجد والحسينيات.", 13, false, Ui.MUTED));
        about.addView(Ui.text(this, "تصميم وبرمجة: " + DESIGNER, 15, true, Color.BLACK));
        about.addView(Ui.text(this, "للملاحظات والاقتراحات والإبلاغ عن الأخطاء تواصل معنا:", 13, false, Ui.MUTED));
        final String verF = ver;
        LinearLayout cr = Ui.hbox(this);
        cr.addView(Ui.button(this, "✉ البريد", v -> {
            Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + CONTACT_EMAIL))
                    .putExtra(Intent.EXTRA_SUBJECT, "المأذنة الجعفرية " + verF);
            try { startActivity(i); } catch (Exception e) { Ui.info(this, "البريد", CONTACT_EMAIL); }
        }), Ui.weight(1));
        cr.addView(Ui.button(this, "واتساب", v -> {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + CONTACT_WHATSAPP
                    + "?text=" + Uri.encode("السلام عليكم، بخصوص تطبيق المأذنة الجعفرية " + verF + ": ")));
            try { startActivity(i); } catch (Exception e) { Ui.info(this, "واتساب", "+" + CONTACT_WHATSAPP); }
        }), Ui.weight(1));
        about.addView(cr);
        about.addView(Ui.text(this, CONTACT_EMAIL + "\nواتساب: +" + CONTACT_WHATSAPP, 12, false, Ui.MUTED));
        box.addView(about);
    }

    static final String DESIGNER = "المهندس الاستشاري حيدر صاحب الكواز";
    static final String CONTACT_EMAIL = "hayderalkwaz12122002@gmail.com";
    static final String CONTACT_WHATSAPP = "9647706010761";

    private interface DoubleSetter { void set(double v); }

    private View angleRow(String label, double val, DoubleSetter set) {
        return Ui.row(this, label, val + "°", v -> Ui.input(this, label, String.valueOf(val), true, s -> {
            try { set.set(Double.parseDouble(s)); save(); } catch (Exception ignored) { }
        }));
    }

    @SuppressWarnings("MissingPermission")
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
                JSONObject j = Store.toJson(cfg());
                j.remove("library");
                o.write(j.toString(1).getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this, "تم التصدير", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Ui.info(this, "خطأ", String.valueOf(e.getMessage()));
            }
        } else if (req == REQ_RESTORE && data.getData() != null) {
            try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                Config n = Store.fromJson(new JSONObject(Store.readAll(in)));
                Ui.confirm(this, "استبدال الإعدادات والبرامج الحالية بالنسخة المستوردة؟ (تبقى الملفات الصوتية كما هي، وأعد اختيار المؤذن وملفات البرامج إن لزم)", () -> {
                    Config cur = cfg();
                    // الإبقاء على مراجع الأصوات الموجودة فقط
                    for (Program p : n.programs) p.audio.removeIf(id -> cur.audio(id) == null);
                    for (int k = 0; k < n.adhanAudio.length; k++) if (cur.audio(n.adhanAudio[k]) == null) n.adhanAudio[k] = null;
                    Store.replace(this, n, true);
                    render();
                });
            } catch (Exception e) {
                Ui.info(this, "ملف غير صالح", String.valueOf(e.getMessage()));
            }
        }
    }
}
