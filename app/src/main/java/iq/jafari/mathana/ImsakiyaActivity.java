package iq.jafari.mathana;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.List;

import iq.jafari.mathana.core.Hijri;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Models.HEvent;
import iq.jafari.mathana.core.Planner;
import iq.jafari.mathana.core.PrayerCalc;

/** إمساكية شهر رمضان: بطاقة لكل يوم بالاسم الكامل والتاريخ والأوقات، وصورة مشاركة أنيقة */
public class ImsakiyaActivity extends BaseScreen {
    static int imsakMin(android.content.Context c) { return Store.state(c).getInt("imsakMin", 10); }

    private int year;
    private LocalDate first;
    private int len;
    private View todayCard;

    /** أوقات الإمساكية: ما يحتاجه الصائم فقط */
    private static final String[] COLS = {"الإمساك", "الفجر", "المغرب"};
    /** موضعا الإمساك والمغرب (الإفطار) في COLS */
    private static final int K_IMSAK = 0, K_MAGHRIB = 2;

    @Override String screenTitle() { return "إمساكية رمضان"; }

    private void compute() {
        Hijri h = Store.planner(this).hijri();
        Hijri.HDate t = h.of(LocalDate.now());
        year = t.m <= 9 ? t.y : t.y + 1;
        first = h.firstDay(year, 9);
        len = h.length(year, 9);
    }

    /** الأوقات بالدقائق بترتيب COLS */
    private int[] times(Planner pl, LocalDate d) {
        int[] tm = pl.dayTimes(d);
        return new int[]{tm[PrayerCalc.FAJR] - imsakMin(this), tm[PrayerCalc.FAJR], tm[PrayerCalc.MAGHRIB]};
    }

    private static String t(int m, Config c) {
        return MosqueTvActivity.ar(Ui.hm(m, c.use24h).replace(" ص", "").replace(" م", ""));
    }

    

    private static String gShort(LocalDate d) { return MosqueTvActivity.ar(d.getDayOfMonth() + " " + Ui.GMONTHS[d.getMonthValue() - 1]); }

    @Override void render() {
        compute();
        Config c = Store.get(this);
        Planner pl = Store.planner(this);
        LocalDate today = LocalDate.now();
        int todayIdx = (int) (today.toEpochDay() - first.toEpochDay());
        boolean inMonth = todayIdx >= 0 && todayIdx < len;

        // ---------------- البطاقة العلوية
        LinearLayout hero = Ui.vbox(this);
        GradientDrawable hb = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Color.parseColor("#0F5132"), Color.parseColor("#06291A")});
        hb.setCornerRadius(Ui.dp(this, 18));
        hero.setBackground(hb);
        int hp = Ui.dp(this, 16);
        hero.setPadding(hp, hp, hp, hp);
        TextView h1 = Ui.text(this, "🌙 شهر رمضان المبارك " + ar(year) + " هـ", 21, true, Color.parseColor("#F3DC9A"));
        h1.setTextColor(Color.parseColor("#F3DC9A"));
        h1.setGravity(Gravity.CENTER);
        hero.addView(h1);
        TextView h2 = Ui.text(this, c.city + " · بالمواقيت الجعفرية · " + ar(len) + " يوماً", 13, false, Color.WHITE);
        h2.setTextColor(Color.parseColor("#DDEBE3"));
        h2.setGravity(Gravity.CENTER);
        hero.addView(h2);
        if (inMonth) {
            int[] tm = times(pl, today);
            TextView td = Ui.text(this, "اليوم " + ar(todayIdx + 1) + " من رمضان — " + Ui.weekday(today.getDayOfWeek()), 15, true, Color.WHITE);
            td.setTextColor(Color.WHITE);
            td.setGravity(Gravity.CENTER);
            td.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 6));
            hero.addView(td);
            LinearLayout big = Ui.hbox(this);
            big.addView(heroTime("الإمساك", t(tm[0], c)), Ui.weight(1));
            big.addView(heroTime("الإفطار (المغرب)", t(tm[K_MAGHRIB], c)), Ui.weight(1));
            hero.addView(big);
        } else {
            long until = first.toEpochDay() - today.toEpochDay();
            TextView td = Ui.text(this, until > 0 ? "يبدأ " + Ui.gdate(first) + " — بعد " + ar((int) until) + " يوماً" : "انتهى شهر رمضان لهذا العام", 14, true, Color.WHITE);
            td.setTextColor(Color.WHITE);
            td.setGravity(Gravity.CENTER);
            td.setPadding(0, Ui.dp(this, 10), 0, 0);
            hero.addView(td);
        }
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hl.setMargins(0, 0, 0, Ui.dp(this, 8));
        box.addView(hero, hl);

        LinearLayout act = Ui.hbox(this);
        act.addView(Ui.primary(this, "↗ مشاركة الإمساكية صورةً", v -> share()), Ui.weight(1.4f));
        act.addView(Ui.button(this, "الإمساك: " + imsakMin(this) + " د", v -> Ui.input(this, "دقائق الإمساك قبل الفجر", String.valueOf(imsakMin(this)), true, s -> {
            try { Store.state(this).edit().putInt("imsakMin", Math.max(0, Math.min(30, Integer.parseInt(s.trim())))).apply(); } catch (Exception ignored) { }
            refresh();
        })), Ui.weight(1));
        box.addView(act);
        box.addView(Ui.text(this, "بداية الشهر حسب تقويم التطبيق؛ إن ثبتت الرؤية بخلافه صحّحها من «التقويم الهجري» فتتحدّث الإمساكية.", 12, false, Ui.MUTED));

        // ---------------- جدول الشهر: اليوم، الميلادي، رمضان، الإمساك، الفجر، المغرب
        todayCard = null;
        LinearLayout table = Ui.vbox(this);
        GradientDrawable tg = new GradientDrawable();
        tg.setCornerRadius(Ui.dp(this, 16));
        tg.setColor(Ui.CARD);
        table.setBackground(tg);
        table.setElevation(Ui.dp(this, 2));
        table.setClipToOutline(true);
        table.addView(tableRow(new String[]{"اليوم", "الميلادي", "رمضان", "الإمساك", "الفجر", "المغرب"}, 0, false, false, false));
        for (int i = 0; i < len; i++) {
            LocalDate d = first.plusDays(i);
            int[] tm = times(pl, d);
            boolean td = d.equals(today), fri = d.getDayOfWeek() == java.time.DayOfWeek.FRIDAY;
            View r = tableRow(new String[]{Ui.weekday(d.getDayOfWeek()), gShort(d), ar(i + 1), t(tm[0], c), t(tm[1], c), t(tm[2], c)}, 1, td, fri, d.isBefore(today));
            table.addView(r);
            if (td) todayCard = r;
        }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.setMargins(0, Ui.dp(this, 10), 0, Ui.dp(this, 6));
        box.addView(table, tl);
        box.addView(Ui.text(this, "اليوم مظلّل بالأصفر · أيام الجمعة بالأخضر الفاتح · الإمساك قبل الفجر بـ " + ar(imsakMin(this)) + " دقائق", 12, false, Ui.MUTED));
        if (todayCard != null) scroll.post(() -> scroll.smoothScrollTo(0, Math.max(0, table.getTop() + todayCard.getTop() - Ui.dp(this, 80))));
    }

    private static final float[] TW = {1.25f, 1.3f, 0.8f, 1f, 1f, 1f};

    /** صف من جدول الإمساكية. kind: 0 رأس الجدول، 1 يوم */
    private View tableRow(String[] cells, int kind, boolean today, boolean fri, boolean past) {
        LinearLayout row = Ui.hbox(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int bg = kind == 0 ? (Ui.night ? Color.parseColor("#1F3A2C") : Color.parseColor("#E6F0EA"))
                : today ? (Ui.night ? Color.parseColor("#3A3015") : Color.parseColor("#FFF6DB"))
                : fri ? (Ui.night ? Color.parseColor("#1C2A22") : Color.parseColor("#F7FAF8")) : Ui.CARD;
        row.setBackgroundColor(bg);
        row.setPadding(Ui.dp(this, 4), Ui.dp(this, kind == 0 ? 12 : 11), Ui.dp(this, 4), Ui.dp(this, kind == 0 ? 12 : 11));
        if (past && !today) row.setAlpha(0.55f);
        for (int k = 0; k < cells.length; k++) {
            boolean key = k == 3 || k == 5;
            int col = kind == 0 ? (key ? Color.WHITE : Ui.GREEN) : key ? Ui.GREEN : k == 1 ? Ui.MUTED : Ui.INK;
            TextView v = Ui.text(this, cells[k], kind == 0 ? 13 : (k == 1 ? 13 : 15), kind == 0 || key || k == 0 || k == 2, col);
            v.setGravity(Gravity.CENTER);
            v.setMaxLines(1);
            v.setAutoSizeTextTypeUniformWithConfiguration(8, kind == 0 ? 13 : 16, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            if (kind == 0 && key) {
                GradientDrawable kg = new GradientDrawable();
                kg.setCornerRadius(Ui.dp(this, 8));
                kg.setColor(Ui.GREEN);
                v.setBackground(kg);
                v.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 26), TW[k]);
            lp.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
            row.addView(v, lp);
        }
        if (kind == 1 && !today) {
            LinearLayout wrap = Ui.vbox(this);
            wrap.addView(row);
            View line = new View(this);
            line.setBackgroundColor(Ui.LINE);
            wrap.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
            return wrap;
        }
        return row;
    }

    private View heroTime(String label, String time) {
        LinearLayout b = Ui.vbox(this);
        b.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x22FFFFFF);
        g.setCornerRadius(Ui.dp(this, 12));
        b.setBackground(g);
        int p = Ui.dp(this, 8);
        b.setPadding(p, p, p, p);
        TextView l = Ui.text(this, label, 12, false, Color.WHITE);
        l.setTextColor(Color.parseColor("#DDEBE3"));
        TextView tv = Ui.text(this, time, 24, true, Color.WHITE);
        tv.setTextColor(Color.parseColor("#F3DC9A"));
        b.addView(l);
        b.addView(tv);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        b.setLayoutParams(lp);
        return b;
    }

    // ---------------------------------------------------------------- الصورة
    private Typeface asset(String f, Typeface def) {
        try { return Typeface.createFromAsset(getAssets(), f); } catch (Exception e) { return def; }
    }

    private void share() {
        try {
            Config c = Store.get(this);
            Planner pl = Store.planner(this);
            Typeface title = asset("fonts/ruqaa.ttf", Typeface.DEFAULT_BOLD);
            Typeface bold = asset("fonts/amiri_bold.ttf", Typeface.DEFAULT_BOLD);
            Typeface body = asset("fonts/naskh.ttf", Typeface.DEFAULT);
            final int W = 1080, rowH = 54, top = 360, pad = 40;
            int H = top + rowH * len + 170;
            Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            cv.drawColor(Color.parseColor("#FBF8F1"));

            // الرأس: تدرّج أخضر وهلال وعنوان بخط الرقعة
            p.setShader(new LinearGradient(0, 0, W, 260, Color.parseColor("#0F5132"), Color.parseColor("#05261A"), Shader.TileMode.CLAMP));
            cv.drawRoundRect(new RectF(0, -40, W, 250), 60, 60, p);
            p.setShader(null);
            p.setColor(Color.parseColor("#F3DC9A"));
            cv.drawCircle(130, 120, 52, p);
            p.setColor(Color.parseColor("#0C4029"));
            cv.drawCircle(152, 104, 48, p);
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(Color.parseColor("#F3DC9A"));
            p.setTypeface(title);
            p.setTextSize(70);
            cv.drawText("إمساكية شهر رمضان المبارك", W / 2f, 112, p);
            p.setTypeface(bold);
            p.setTextSize(40);
            cv.drawText(ar(year) + " هـ", W / 2f, 168, p);
            p.setColor(Color.WHITE);
            p.setTypeface(body);
            p.setTextSize(30);
            String mn = MosqueTvActivity.mosqueName(this);
            cv.drawText((mn.isEmpty() ? "" : mn + " · ") + c.city + " · بالمواقيت الجعفرية", W / 2f, 222, p);

            String[] hdr = {"اليوم", "الميلادي", "رمضان", "الإمساك", "الفجر", "المغرب"};
            float[] w = TW;
            float sum = 0; for (float x : w) sum += x;
            float usable = W - 2 * pad;
            int y = top - 40;
            // رأس الجدول
            p.setColor(Color.parseColor("#B8962E"));
            cv.drawRoundRect(new RectF(pad, y - 44, W - pad, y + 18), 18, 18, p);
            float x = W - pad;
            p.setTypeface(bold);
            p.setTextSize(28);
            p.setColor(Color.WHITE);
            for (int i = 0; i < hdr.length; i++) { float cw = usable * w[i] / sum; cv.drawText(hdr[i], x - cw / 2f, y, p); x -= cw; }
            y += rowH + 6;
            for (int r = 0; r < len; r++) {
                LocalDate d = first.plusDays(r);
                int[] tm = times(pl, d);
                boolean fri = d.getDayOfWeek() == java.time.DayOfWeek.FRIDAY;
                if (r % 2 == 0 || fri) {
                    p.setColor(fri ? Color.parseColor("#E7F1EC") : Color.parseColor("#F2ECDD"));
                    cv.drawRoundRect(new RectF(pad, y - rowH + 14, W - pad, y + 14), 14, 14, p);
                }
                String[] cells = {Ui.weekday(d.getDayOfWeek()), gShort(d), ar(r + 1), t(tm[0], c), t(tm[1], c), t(tm[2], c)};
                x = W - pad;
                for (int i = 0; i < cells.length; i++) {
                    float cw = usable * w[i] / sum;
                    boolean key = i == 3 || i == 5;
                    p.setTypeface(i == 2 || key ? bold : body);
                    p.setTextSize(i == 2 ? 30 : 28);
                    p.setColor(i == 2 ? Color.parseColor("#8A6714") : key ? Color.parseColor("#0F5132") : Color.parseColor("#1C2A24"));
                    cv.drawText(cells[i], x - cw / 2f, y, p);
                    x -= cw;
                }
                y += rowH;
            }
            p.setColor(Color.parseColor("#B8962E"));
            cv.drawRect(W * 0.3f, y + 10, W * 0.7f, y + 13, p);
            p.setColor(Color.parseColor("#6B6B6B"));
            p.setTypeface(body);
            p.setTextSize(26);
            cv.drawText("الإمساك قبل الفجر بـ " + ar(imsakMin(this)) + " دقائق · أيام الجمعة مظلّلة بالأخضر", W / 2f, y + 60, p);
            p.setTextSize(24);
            cv.drawText("تطبيق المئذنة الجعفرية", W / 2f, y + 100, p);
            PosterActivity.shareBitmap(this, bmp, "imsakiya.png", "الإمساكية");
            bmp.recycle();
        } catch (Exception e) {
            Ui.info(this, "تعذّرت المشاركة", String.valueOf(e.getMessage()));
        }
    }
}
