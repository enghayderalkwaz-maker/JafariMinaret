package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;

/** أدوات بناء الواجهة برمجياً (بدون مكتبات خارجية) */
final class Ui {
    // الألوان تتغير حسب المظهر (فاتح/مظلم) — تُضبط في بداية كل شاشة عبر theme()
    static int GREEN = Color.parseColor("#0F5132");
    static int GOLD = Color.parseColor("#B8860B");
    static int BG = Color.parseColor("#F4F1EA");
    static int MUTED = Color.parseColor("#6B6B6B");
    static int RED = Color.parseColor("#B02A37");
    static int CARD = Color.WHITE, INK = Color.BLACK, LINE = Color.parseColor("#E2DCCB");
    static boolean night = false;
    private static final int BROWN = Color.parseColor("#5C4410"), DARK_INK = Color.parseColor("#1B1B1B");
    /** معامل حجم الخط العام: صغير، افتراضي، كبير، كبير جداً */
    static final float[] SCALES = {0.88f, 1f, 1.15f, 1.32f};
    static final String[] SCALE_NAMES = {"صغير", "افتراضي", "كبير", "كبير جداً"};
    static final String[] THEMES = {"تلقائي (حسب الهاتف)", "فاتح", "مظلم"};
    static float scale = 1f;

    static int themePref(Context c) { return Store.state(c).getInt("theme", 0); }
    static int fontPref(Context c) { return Store.state(c).getInt("font", 1); }

    /** يُستدعى في بداية كل شاشة: يحدد المظهر وحجم الخط */
    static void theme(Activity a) {
        int tp = themePref(a);
        boolean sys = (a.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        night = tp == 2 || (tp == 0 && sys);
        int fp = fontPref(a);
        scale = SCALES[Math.max(0, Math.min(3, fp))];
        if (night) {
            GREEN = Color.parseColor("#5FBF8A"); GOLD = Color.parseColor("#E0B84F"); BG = Color.parseColor("#101613");
            MUTED = Color.parseColor("#9AA49E"); RED = Color.parseColor("#E06C75");
            CARD = Color.parseColor("#1A2420"); INK = Color.parseColor("#ECE6D6"); LINE = Color.parseColor("#2C3A33");
        } else {
            GREEN = Color.parseColor("#0F5132"); GOLD = Color.parseColor("#B8860B"); BG = Color.parseColor("#F4F1EA");
            MUTED = Color.parseColor("#6B6B6B"); RED = Color.parseColor("#B02A37");
            CARD = Color.WHITE; INK = Color.BLACK; LINE = Color.parseColor("#E2DCCB");
        }
        try { a.getWindow().getDecorView().setBackgroundColor(BG); } catch (Exception ignored) { }
    }

    /** تطبيق اختيار المظهر على مستوى النظام (أندرويد 12 فما فوق) */
    static void applyNightMode(Context c) {
        if (Build.VERSION.SDK_INT < 31) return;
        try {
            android.app.UiModeManager um = (android.app.UiModeManager) c.getSystemService(Context.UI_MODE_SERVICE);
            int tp = themePref(c);
            um.setApplicationNightMode(tp == 1 ? android.app.UiModeManager.MODE_NIGHT_NO
                    : tp == 2 ? android.app.UiModeManager.MODE_NIGHT_YES : android.app.UiModeManager.MODE_NIGHT_AUTO);
        } catch (Exception ignored) { }
    }

    /** يحوّل الألوان الثابتة المكتوبة في الشاشات إلى ما يناسب المظهر المظلم */
    static int fix(int color) {
        if (!night) return color;
        if (color == Color.BLACK) return INK;
        if (color == Color.WHITE) return CARD;
        if (color == BROWN) return Color.parseColor("#E9D9A8");
        if (color == DARK_INK) return INK;
        return color;
    }
    static final String[] WEEKDAYS = {"الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"};
    static final String[] GMONTHS = {"كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران", "تموز", "آب",
            "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول"};

    private Ui() {}

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static TextView text(Context c, String s, float sp, boolean bold, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp * scale);
        t.setTextColor(fix(color));
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        noHyphen(t);
        return t;
    }

    /** منع تقطيع الكلمة العربية عند نهاية السطر (مثل «وا-لمناسبات»): الكلمة تنزل كاملة */
    static void noHyphen(TextView t) {
        if (Build.VERSION.SDK_INT >= 23) {
            t.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
            t.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        }
    }

    static TextView text(Context c, String s) { return text(c, s, 15, false, Color.BLACK); }

    static TextView title(Context c, String s) {
        TextView t = text(c, s, 17, true, GREEN);
        t.setPadding(0, dp(c, 6), 0, dp(c, 6));
        return t;
    }

    static LinearLayout vbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout hbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = vbox(c);
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(c, 12));
        g.setStroke(dp(c, 1), LINE);
        l.setBackground(g);
        int p = dp(c, 12);
        l.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(c, 10));
        l.setLayoutParams(lp);
        return l;
    }

    /** خلفية موحّدة للأزرار والخلايا: حواف منحنية، ولون يناسب الفاتح والمظلم، وأثر لمس */
    static android.graphics.drawable.Drawable softBg(Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, radiusDp));
        g.setColor(night ? Color.parseColor("#1F2B26") : Color.parseColor("#EEF4F0"));
        g.setStroke(dp(c, 1), night ? Color.parseColor("#2E3D36") : Color.parseColor("#D3E3D9"));
        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadius(dp(c, radiusDp));
        mask.setColor(Color.WHITE);
        int ripple = night ? Color.argb(50, 255, 255, 255) : Color.argb(40, 15, 81, 50);
        return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(ripple), g, mask);
    }

    /** خلية أداة: رمز في الأعلى واسم تحته، بارتفاع ثابت وحواف منحنية */
    static LinearLayout tile(Context c, String icon, String label, View.OnClickListener l) {
        LinearLayout t = vbox(c);
        t.setGravity(Gravity.CENTER);
        t.setBackground(softBg(c, 16));
        int p = dp(c, 4);
        t.setPadding(p, dp(c, 6), p, dp(c, 4));
        TextView ic = text(c, icon, 22, false, INK);
        ic.setGravity(Gravity.CENTER);
        ic.setIncludeFontPadding(false);
        // الاسم: سطران كحدّ أقصى، ويصغر الخط تلقائياً ليظهر الاسم كاملاً داخل الخلية
        TextView lb = text(c, label, 13, true, INK);
        lb.setGravity(Gravity.CENTER);
        lb.setMaxLines(2);
        lb.setIncludeFontPadding(false);
        lb.setLineSpacing(0, 0.95f);
        int max = Math.max(10, Math.round(13 * scale));
        lb.setAutoSizeTextTypeUniformWithConfiguration(8, max, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        t.addView(ic);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        lp.setMargins(0, dp(c, 3), 0, 0);
        t.addView(lb, lp);
        t.setClickable(true);
        t.setFocusable(true);
        t.setOnClickListener(l);
        return t;
    }

    /** زر دائري صغير (− / +) */
    static TextView round(Context c, String label) {
        TextView b = text(c, label, 20, false, INK);
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        g.setColor(Color.TRANSPARENT);
        g.setStroke(dp(c, 1), night ? Color.parseColor("#3A4A42") : Color.parseColor("#C9C3B4"));
        b.setBackground(g);
        b.setClickable(true);
        return b;
    }

    /** مواصفات خلية في صف: عرض متساوٍ وارتفاع ثابت وهامش */
    static LinearLayout.LayoutParams tileLp(Context c, float heightDp) {
        // يكبر ارتفاع الخلية مع حجم الخط المختار حتى لا تُقصّ الأسماء
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(c, heightDp * Math.max(1f, scale)), 1);
        int m = dp(c, 4);
        lp.setMargins(m, m, m, m);
        return lp;
    }

    static Button button(Context c, String s, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(14 * scale);
        b.setBackground(softBg(c, 12));
        b.setTextColor(INK);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 44));
        b.setPadding(dp(c, 10), dp(c, 6), dp(c, 10), dp(c, 6));
        b.setOnClickListener(l);
        return b;
    }

    /** زر بسطر واحد يصغر خطه تلقائياً، لتتساوى الأزرار المتجاورة في الحجم */
    static Button eq(Context c, Button b) {
        noHyphen(b);
        b.setMaxLines(1);
        b.setPadding(dp(c, 4), 0, dp(c, 4), 0);
        b.setAutoSizeTextTypeUniformWithConfiguration(9, Math.round(15 * scale), 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        return b;
    }

    /** مواصفات زر متساوٍ: عرض متساوٍ وارتفاع ثابت */
    static LinearLayout.LayoutParams eqLp(Context c, float hDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(c, hDp * Math.max(1f, scale * 0.95f)), 1);
        lp.setMargins(dp(c, 3), dp(c, 3), dp(c, 3), dp(c, 3));
        return lp;
    }

    static Button primary(Context c, String s, View.OnClickListener l) {
        Button b = button(c, s, l);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor("#0F5132"));
        g.setCornerRadius(dp(c, 12));
        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadius(dp(c, 12));
        mask.setColor(Color.WHITE);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Color.argb(60, 255, 255, 255)), g, mask));
        b.setTextColor(Color.WHITE);
        return b;
    }

    static LinearLayout.LayoutParams weight(float w) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
        lp.setMargins(3, 3, 3, 3);
        return lp;
    }

    /** صف «عنوان : قيمة» قابل للنقر */
    static LinearLayout row(Context c, String label, String value, View.OnClickListener l) {
        LinearLayout r = hbox(c);
        int p = dp(c, 8);
        r.setPadding(0, p, 0, p);
        TextView a = text(c, label, 15, false, INK);
        TextView b = text(c, value, 15, true, l != null ? GREEN : INK);
        b.setGravity(Gravity.END);
        r.addView(a, weight(1));
        r.addView(b, weight(1));
        if (l != null) {
            r.setOnClickListener(l);
            r.setBackgroundResource(android.R.drawable.list_selector_background);
        }
        return r;
    }

    static Switch toggle(Context c, String label, boolean on, Consumer<Boolean> cb) {
        Switch s = new Switch(c);
        s.setText(label);
        s.setTextSize(15 * scale);
        s.setTextColor(INK);
        s.setChecked(on);
        s.setPadding(0, dp(c, 6), 0, dp(c, 6));
        s.setOnCheckedChangeListener((v, b) -> cb.accept(b));
        return s;
    }

    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(night ? LINE : Color.parseColor("#EEE8D8"));
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1)));
        return v;
    }

    // ---------------------------------------------------------------- الشريط العلوي والحواف
    /** شريط عنوان أخضر (بديل شريط النظام). back = زر رجوع يغلق الصفحة */
    static LinearLayout header(Activity a, String title, boolean back) {
        LinearLayout h = hbox(a);
        h.setBackgroundColor(Color.parseColor("#0B3D26"));
        int p = dp(a, 14);
        h.setPadding(p, p, p, p);
        if (back) {
            TextView b = text(a, "→", 22, true, Color.WHITE);
            b.setPadding(0, 0, dp(a, 4), 0);
            b.setOnClickListener(v -> a.finish());
            h.addView(b);
            View gap = new View(a);
            h.addView(gap, new LinearLayout.LayoutParams(dp(a, 12), 1));
        }
        TextView t = text(a, title, 19, true, Color.WHITE);
        h.addView(t, weight(1));
        return h;
    }

    /**
     * أندرويد 15/16 يرسم التطبيق خلف شريط الحالة وشريط التنقل.
     * نضيف مسافة أعلى الشريط العلوي وأسفل العنصر السفلي بقدر أشرطة النظام.
     */
    static void fitSystemBars(View root, View top, View bottom) {
        if (Build.VERSION.SDK_INT < 30) return;
        final int tl = top.getPaddingLeft(), tt = top.getPaddingTop(), tr = top.getPaddingRight(), tb = top.getPaddingBottom();
        final int bl = bottom.getPaddingLeft(), bt = bottom.getPaddingTop(), br = bottom.getPaddingRight(), bb = bottom.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            android.graphics.Insets s = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            android.graphics.Insets ime = ins.getInsets(WindowInsets.Type.ime());
            top.setPadding(tl + s.left, tt + s.top, tr + s.right, tb);
            bottom.setPadding(bl + s.left, bt, br + s.right, bb + Math.max(s.bottom, ime.bottom));
            return WindowInsets.CONSUMED;
        });
        root.requestApplyInsets();
    }

    // ---------------------------------------------------------------- حوارات
    static void choose(Context c, String title, String[] items, int checked, IntConsumer cb) {
        new AlertDialog.Builder(c).setTitle(title)
                .setSingleChoiceItems(items, checked, (d, w) -> { d.dismiss(); cb.accept(w); })
                .setNegativeButton("إلغاء", null).show();
    }

    /** قائمة اختيار مع مربع بحث (للمدن والقوائم الطويلة) */
    static void search(Context c, String title, String[] items, IntConsumer cb) {
        LinearLayout box = vbox(c);
        int p = dp(c, 16);
        box.setPadding(p, dp(c, 8), p, 0);
        EditText e = new EditText(c);
        e.setHint("ابحث هنا…");
        e.setSingleLine(true);
        box.addView(e);
        android.widget.ListView lv = new android.widget.ListView(c);
        java.util.List<Integer> shown = new java.util.ArrayList<>();
        java.util.List<String> labels = new java.util.ArrayList<>();
        android.widget.ArrayAdapter<String> ad = new android.widget.ArrayAdapter<>(c, android.R.layout.simple_list_item_1, labels);
        lv.setAdapter(ad);
        Runnable filter = () -> {
            String q = norm(e.getText().toString());
            shown.clear(); labels.clear();
            for (int i = 0; i < items.length; i++) if (q.isEmpty() || norm(items[i]).contains(q)) { shown.add(i); labels.add(items[i]); }
            ad.notifyDataSetChanged();
        };
        filter.run();
        box.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 360)));
        AlertDialog d = new AlertDialog.Builder(c).setTitle(title).setView(box).setNegativeButton("إلغاء", null).create();
        lv.setOnItemClickListener((pa, v, pos, id) -> { d.dismiss(); cb.accept(shown.get(pos)); });
        e.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int x) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int x) { filter.run(); }
            @Override public void afterTextChanged(android.text.Editable s) { }
        });
        d.show();
    }

    /** تطبيع عربي بسيط للبحث (الهمزات والتاء المربوطة والياء) */
    static String norm(String s) {
        return s.trim().replaceAll("[أإآ]", "ا").replace('ة', 'ه').replace('ى', 'ي').replaceAll("[\\u064B-\\u0652]", "");
    }

    static void chooseMulti(Context c, String title, String[] items, boolean[] checked, Consumer<boolean[]> cb) {
        boolean[] st = checked.clone();
        new AlertDialog.Builder(c).setTitle(title)
                .setMultiChoiceItems(items, st, (d, w, b) -> st[w] = b)
                .setPositiveButton("موافق", (d, w) -> cb.accept(st))
                .setNegativeButton("إلغاء", null).show();
    }

    static void input(Context c, String title, String initial, boolean number, Consumer<String> cb) {
        EditText e = new EditText(c);
        e.setText(initial);
        e.setSelectAllOnFocus(true);
        if (number) e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        int p = dp(c, 20);
        LinearLayout box = vbox(c);
        box.setPadding(p, dp(c, 8), p, 0);
        box.addView(e);
        new AlertDialog.Builder(c).setTitle(title).setView(box)
                .setPositiveButton("موافق", (d, w) -> cb.accept(e.getText().toString().trim()))
                .setNegativeButton("إلغاء", null).show();
    }

    static void confirm(Context c, String msg, Runnable yes) {
        new AlertDialog.Builder(c).setMessage(msg)
                .setPositiveButton("نعم", (d, w) -> yes.run())
                .setNegativeButton("لا", null).show();
    }

    static void info(Context c, String title, String msg) {
        new AlertDialog.Builder(c).setTitle(title).setMessage(msg).setPositiveButton("حسناً", null).show();
    }

    /** اختيار ملف صوتي من المكتبة (الفئة المفضلة تظهر أولاً) */
    static void pickAudio(Context c, Config cfg, String title, int preferredCat, Consumer<AudioItem> cb) {
        List<AudioItem> l = new java.util.ArrayList<>();
        for (AudioItem a : cfg.library) if (a.category == preferredCat) l.add(a);
        for (AudioItem a : cfg.library) if (a.category != preferredCat) l.add(a);
        // أول خيارين: إضافة ملف جديد من الهاتف أو من رابط، ثم ملفات المكتبة
        final int extra = c instanceof Activity ? 2 : 1;
        String[] names = new String[l.size() + extra];
        names[0] = "📂 إضافة ملف صوتي من الهاتف…";
        if (extra == 2) names[1] = "🔗 تنزيل ملف من رابط مباشر…";
        for (int i = 0; i < l.size(); i++) {
            AudioItem a = l.get(i);
            names[i + extra] = a.title + "  (" + AudioItem.CATEGORIES[a.category] + " · " + dur(a.durationMs) + ")";
        }
        new AlertDialog.Builder(c).setTitle(title)
                .setItems(names, (d, w) -> {
                    if (w == 0) ImportAudioActivity.start(c, preferredCat, cb);
                    else if (w == 1 && extra == 2) linkDialog((Activity) c, preferredCat, cb);
                    else cb.accept(l.get(w - extra));
                })
                .setNegativeButton("إلغاء", null).show();
    }

    /** تنزيل ملف صوتي من رابط مباشر وإضافته إلى المكتبة */
    static void linkDialog(Activity a, int cat, Consumer<AudioItem> cb) {
        LinearLayout f = vbox(a);
        int p = dp(a, 20);
        f.setPadding(p, dp(a, 8), p, 0);
        android.widget.EditText name = new android.widget.EditText(a);
        name.setHint("الاسم (مثال: أذان — باسم الكربلائي)");
        android.widget.EditText url = new android.widget.EditText(a);
        url.setHint("رابط مباشر لملف mp3");
        url.setTextDirection(View.TEXT_DIRECTION_LTR);
        f.addView(name);
        f.addView(url);
        new AlertDialog.Builder(a).setTitle("تنزيل ملف صوتي").setView(f)
                .setPositiveButton("تنزيل", (d, w) -> {
                    String u = url.getText().toString().trim();
                    if (!u.startsWith("http")) { android.widget.Toast.makeText(a, "الرابط غير صالح", android.widget.Toast.LENGTH_LONG).show(); return; }
                    Media.download(a, u, name.getText().toString().trim(), Math.max(0, cat), "", cb);
                })
                .setNegativeButton("إلغاء", null).show();
    }

    // ---------------------------------------------------------------- تنسيق
    static String hm(int minutes, boolean h24) {
        int m = ((minutes % 1440) + 1440) % 1440;
        int hh = m / 60, mm = m % 60;
        if (h24) return String.format(java.util.Locale.US, "%02d:%02d", hh, mm);
        String ap = hh < 12 ? "ص" : "م";
        int h12 = hh % 12 == 0 ? 12 : hh % 12;
        return String.format(java.util.Locale.US, "%d:%02d %s", h12, mm, ap);
    }

    static String time(long ms, boolean h24) {
        ZonedDateTime z = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault());
        return hm(z.getHour() * 60 + z.getMinute(), h24);
    }

    /** العدد مع تمييزه على قواعد العربية: دقيقة واحدة، دقيقتين، ٥ دقائق، ١٥ دقيقة */
    static String count(long n, String one, String two, String few) {
        if (n == 1) return one + (one.endsWith("ة") ? " واحدة" : " واحد");
        if (n == 2) return two;
        String d = HomeUi.ar(String.valueOf(n));
        long r = n % 100;
        return d + " " + (r >= 3 && r <= 10 ? few : one);
    }

    static String minutes(long n) { return count(n, "دقيقة", "دقيقتين", "دقائق"); }

    static String hours(long n) { return count(n, "ساعة", "ساعتين", "ساعات"); }

    /** «ساعتان و٥ دقائق» أو «٤٠ دقيقة» */
    static String hoursMinutes(long totalMin) {
        long h = totalMin / 60, m = totalMin % 60;
        if (h == 0) return minutes(m);
        return m == 0 ? hours(h) : hours(h) + " و" + minutes(m);
    }

    static String dur(long ms) {
        if (ms <= 0) return "مدة غير معروفة";
        long s = ms / 1000;
        if (s >= 3600) return String.format(java.util.Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
        return String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60);
    }

    static String gdate(LocalDate d) {
        return weekday(d.getDayOfWeek()) + " " + d.getDayOfMonth() + " " + GMONTHS[d.getMonthValue() - 1] + " " + d.getYear();
    }

    static String weekday(DayOfWeek w) { return WEEKDAYS[w.getValue() % 7]; }
}
