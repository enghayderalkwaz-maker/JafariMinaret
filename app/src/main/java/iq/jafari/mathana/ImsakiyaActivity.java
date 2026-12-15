package iq.jafari.mathana;

import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.time.LocalDate;

import iq.jafari.mathana.core.Hijri;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Planner;
import iq.jafari.mathana.core.PrayerCalc;

/** إمساكية شهر رمضان: تُحسب لموقع الجامع بالمواقيت الجعفرية، وتُشارك صورةً */
public class ImsakiyaActivity extends BaseScreen {
    static int imsakMin(android.content.Context c) { return Store.state(c).getInt("imsakMin", 10); }

    private int year;
    private LocalDate first;
    private int len;

    @Override String screenTitle() { return "إمساكية رمضان"; }

    private void compute() {
        Hijri h = Store.planner(this).hijri();
        Hijri.HDate t = h.of(LocalDate.now());
        year = t.m <= 9 ? t.y : t.y + 1;
        first = h.firstDay(year, 9);
        len = h.length(year, 9);
    }

    /** صف: {اليوم، التاريخ، الإمساك، الفجر، الظهر، المغرب} */
    private String[] row(Planner pl, Config c, int i) {
        LocalDate d = first.plusDays(i);
        int[] tm = pl.dayTimes(d);
        String g = d.getDayOfMonth() + " " + Ui.GMONTHS[d.getMonthValue() - 1];
        return new String[]{ar(i + 1) + " " + Ui.weekday(d.getDayOfWeek()).substring(0, Math.min(3, Ui.weekday(d.getDayOfWeek()).length())),
                MosqueTvActivity.ar(g), t(tm[PrayerCalc.FAJR] - imsakMin(this), c), t(tm[PrayerCalc.FAJR], c), t(tm[PrayerCalc.DHUHR], c), t(tm[PrayerCalc.MAGHRIB], c)};
    }

    private static String t(int m, Config c) {
        return MosqueTvActivity.ar(Ui.hm(m, c.use24h).replace(" ص", "").replace(" م", ""));
    }

    @Override void render() {
        compute();
        Config c = Store.get(this);
        Planner pl = Store.planner(this);
        LinearLayout head = Ui.card(this);
        head.addView(Ui.title(this, "شهر رمضان المبارك " + year + " هـ"));
        head.addView(Ui.text(this, "يبدأ " + Ui.gdate(first) + " · " + len + " يوماً · " + c.city + " · بالمواقيت الجعفرية", 13, false, Ui.MUTED));
        head.addView(Ui.row(this, "الإمساك قبل الفجر", imsakMin(this) + " دقائق", v -> Ui.input(this, "دقائق الإمساك قبل الفجر", String.valueOf(imsakMin(this)), true, s -> {
            try { Store.state(this).edit().putInt("imsakMin", Math.max(0, Math.min(30, Integer.parseInt(s.trim())))).apply(); } catch (Exception ignored) { }
            refresh();
        })));
        head.addView(Ui.text(this, "بداية الشهر حسب التقويم في التطبيق؛ إذا ثبتت الرؤية بخلافه صحّحها من تبويب «التقويم» فتُحدَّث الإمساكية.", 12, false, Ui.MUTED));
        LinearLayout btns = Ui.hbox(this);
        btns.addView(Ui.primary(this, "مشاركة صورة", v -> share()), Ui.weight(1));
        head.addView(btns);
        box.addView(head);

        LinearLayout table = Ui.card(this);
        table.addView(tableRow(new String[]{"اليوم", "التاريخ", "الإمساك", "الفجر", "الظهر", "المغرب"}, true, false));
        LocalDate today = LocalDate.now();
        for (int i = 0; i < len; i++) table.addView(tableRow(row(pl, c, i), false, first.plusDays(i).equals(today)));
        box.addView(table);
    }

    private LinearLayout tableRow(String[] cells, boolean header, boolean today) {
        LinearLayout r = Ui.hbox(this);
        r.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        if (header) r.setBackgroundColor(Ui.night ? Color.parseColor("#2A2614") : Color.parseColor("#FBF3DC"));
        if (today) r.setBackgroundColor(Ui.night ? Color.parseColor("#1F3A2C") : Color.parseColor("#E7F1EC"));
        float[] w = {1.3f, 1.4f, 1f, 1f, 1f, 1f};
        for (int i = 0; i < cells.length; i++) {
            TextView t = Ui.text(this, cells[i], header ? 12 : 13, header || today || i == 2 || i == 5, header ? Ui.GOLD : (i == 2 || i == 5 ? Ui.GREEN : Ui.INK));
            t.setGravity(Gravity.CENTER);
            r.addView(t, Ui.weight(w[i]));
        }
        return r;
    }

    // ---------------------------------------------------------------- الصورة
    private void share() {
        try {
            Config c = Store.get(this);
            Planner pl = Store.planner(this);
            final int W = 1240, rowH = 46, top = 260, pad = 50;
            int H = top + rowH * (len + 1) + 140;
            Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bmp);
            cv.drawColor(Color.parseColor("#FFFDF7"));
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Color.parseColor("#0F5132"));
            cv.drawRect(new RectF(0, 0, W, 200), p);
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(Color.parseColor("#F3DC9A"));
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(56);
            cv.drawText("إمساكية شهر رمضان المبارك " + MosqueTvActivity.ar(String.valueOf(year)) + " هـ", W / 2f, 95, p);
            p.setColor(Color.WHITE);
            p.setTypeface(Typeface.DEFAULT);
            p.setTextSize(32);
            String mn = MosqueTvActivity.mosqueName(this);
            cv.drawText((mn.isEmpty() ? "" : mn + " · ") + c.city + " · بالمواقيت الجعفرية", W / 2f, 155, p);
            String[] hdr = {"اليوم", "التاريخ", "الإمساك", "الفجر", "الظهر", "المغرب"};
            float[] w = {1.3f, 1.4f, 1f, 1f, 1f, 1f};
            float sum = 0; for (float x : w) sum += x;
            float usable = W - 2 * pad;
            int y = top;
            for (int r = -1; r < len; r++) {
                String[] cells = r < 0 ? hdr : row(pl, c, r);
                if (r < 0) { p.setColor(Color.parseColor("#FBF3DC")); cv.drawRect(new RectF(pad, y - rowH + 10, W - pad, y + 12), p); }
                else if (r % 2 == 1) { p.setColor(Color.parseColor("#F4EFE2")); cv.drawRect(new RectF(pad, y - rowH + 10, W - pad, y + 12), p); }
                float x = W - pad; // من اليمين
                for (int i = 0; i < cells.length; i++) {
                    float cw = usable * w[i] / sum;
                    p.setTextSize(r < 0 ? 28 : 27);
                    p.setTypeface(r < 0 || i == 2 || i == 5 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                    p.setColor(r < 0 ? Color.parseColor("#8A6714") : (i == 2 || i == 5 ? Color.parseColor("#0F5132") : Color.parseColor("#1C2A24")));
                    cv.drawText(cells[i], x - cw / 2f, y, p);
                    x -= cw;
                }
                y += rowH;
            }
            p.setColor(Color.parseColor("#6B6B6B"));
            p.setTypeface(Typeface.DEFAULT);
            p.setTextSize(26);
            cv.drawText("الإمساك قبل الفجر بـ " + MosqueTvActivity.ar(String.valueOf(imsakMin(this))) + " دقائق · تطبيق المأذنة الجعفرية", W / 2f, y + 50, p);
            File dir = new File(getCacheDir(), "share");
            dir.mkdirs();
            File f = new File(dir, "imsakiya.png");
            try (FileOutputStream out = new FileOutputStream(f)) { bmp.compress(Bitmap.CompressFormat.PNG, 100, out); }
            bmp.recycle();
            Uri u = ShareProvider.uriFor(f);
            Intent i = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri("imsakiya", u));
            startActivity(Intent.createChooser(i, "مشاركة الإمساكية"));
        } catch (Exception e) {
            Ui.info(this, "تعذّرت المشاركة", String.valueOf(e.getMessage()));
        }
    }
}
