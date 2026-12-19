package iq.jafari.mathana;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import iq.jafari.mathana.core.Models.Config;

/**
 * صلاة الآيات: الكسوف والخسوف القادمة كما تُرى من موقع المستخدم، مع تنبيه قبلها بيوم وعند بدايتها،
 * وأحكامها المختصرة على فتاوى سماحة السيد السيستاني (دام ظله) مع روابط المصدر الرسمي.
 */
public class AyatActivity extends BaseScreen {
    static final long YEARS = 3;

    @Override String screenTitle() { return "صلاة الآيات"; }

    // ---------------------------------------------------------------- الحساب مع التخزين المؤقت
    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("ayat", Context.MODE_PRIVATE); }

    /** الأحداث القادمة (تُحسب مرة كل أسبوع أو عند تغيّر الموقع) */
    static List<Eclipse.Event> upcoming(Context c) {
        Config cfg = Store.get(c);
        String loc = String.format(java.util.Locale.US, "%.2f,%.2f", cfg.lat, cfg.lng);
        long now = System.currentTimeMillis();
        List<Eclipse.Event> out = new ArrayList<>();
        try {
            if (loc.equals(sp(c).getString("loc", "")) && now - sp(c).getLong("at", 0) < 7 * 86400_000L) {
                JSONArray a = new JSONArray(sp(c).getString("ev", "[]"));
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    Eclipse.Event e = new Eclipse.Event();
                    e.kind = o.getInt("k"); e.total = o.getBoolean("tot");
                    e.start = o.getLong("s"); e.max = o.getLong("m"); e.end = o.getLong("e");
                    e.globalStart = o.getLong("gs"); e.globalEnd = o.getLong("ge");
                    e.magnitude = o.getDouble("mag"); e.obscuration = o.getDouble("obs");
                    e.risesOrSetsEclipsed = o.getBoolean("hz");
                    if (e.end > now) out.add(e);
                }
                return out;
            }
        } catch (Exception ignored) { out.clear(); }
        List<Eclipse.Event> all = Eclipse.find(cfg.lat, cfg.lng, now - 6 * 3600_000L, now + YEARS * 366 * 86400_000L);
        JSONArray a = new JSONArray();
        try {
            for (Eclipse.Event e : all) {
                if (e.end <= now) continue;
                out.add(e);
                a.put(new JSONObject().put("k", e.kind).put("tot", e.total).put("s", e.start).put("m", e.max).put("e", e.end)
                        .put("gs", e.globalStart).put("ge", e.globalEnd).put("mag", e.magnitude).put("obs", e.obscuration)
                        .put("hz", e.risesOrSetsEclipsed));
            }
        } catch (Exception ignored) { }
        sp(c).edit().putString("loc", loc).putLong("at", now).putString("ev", a.toString()).apply();
        return out;
    }

    static String title(Eclipse.Event e) {
        return e.kind == Eclipse.SOLAR ? (e.total ? "كسوف كلي للشمس" : "كسوف جزئي للشمس")
                : (e.total ? "خسوف كلي للقمر" : "خسوف جزئي للقمر");
    }

    /** صغير جداً فقد لا يُرى بالعين المجردة */
    static boolean faint(Eclipse.Event e) {
        return e.kind == Eclipse.SOLAR ? e.obscuration < 0.05 : e.magnitude < 0.10;
    }

    static String pct(double v) { return MosqueTvActivity.ar(String.valueOf(Math.round(Math.min(1, v) * 100))) + "٪"; }

    static String when(Context c, long ms) {
        Config cfg = Store.get(c);
        LocalDate d = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate();
        return Ui.weekday(d.getDayOfWeek()) + " " + Ui.gdate(d) + " — " + Store.planner(c).hijri().of(d);
    }

    // ---------------------------------------------------------------- التنبيه
    /** موعد التنبيه القادم: قبل البداية بيوم، ثم عند البداية. يُعيد {الوقت، رقم الحدث، المرحلة} */
    static long[] nextAlert(Context c) {
        long now = System.currentTimeMillis();
        List<Eclipse.Event> l = upcoming(c);
        for (int i = 0; i < l.size(); i++) {
            Eclipse.Event e = l.get(i);
            if (e.start - 86400_000L > now) return new long[]{e.start - 86400_000L, i, 0};
            if (e.start > now - 60_000L) return new long[]{Math.max(e.start, now + 5_000), i, 1};
        }
        return null;
    }

    static void alert(Context c, int idx, int stage) {
        List<Eclipse.Event> l = upcoming(c);
        if (idx < 0 || idx >= l.size()) return;
        Eclipse.Event e = l.get(idx);
        Config cfg = Store.get(c);
        String t1 = stage == 0 ? "غداً: " + title(e) : "بدأ " + (e.kind == Eclipse.SOLAR ? "الكسوف" : "الخسوف") + " الآن — صلاة الآيات";
        String body = "من " + Ui.time(e.start, cfg.use24h) + " إلى " + Ui.time(e.end, cfg.use24h) + " (تقريباً) في " + cfg.city
                + ". وقت صلاة الآيات من بدايته إلى تمام الانجلاء."
                + (e.kind == Eclipse.SOLAR ? " لا تنظر إلى الشمس مباشرة بلا نظارة كسوف خاصة." : "");
        Notify.post(c, Notify.ID_AYAT, (e.kind == Eclipse.SOLAR ? "☀ " : "🌑 ") + t1, body, new Intent(c, AyatActivity.class), false);
    }

    // ---------------------------------------------------------------- الواجهة
    @Override void render() {
        Config cfg = Store.get(this);
        LinearLayout top = Ui.card(this);
        top.addView(Ui.text(this, "الكسوف والخسوف القادمة في " + cfg.city, 17, true, Ui.GREEN));
        top.addView(Ui.text(this, "تُحسب فلكياً لموقعك، ولا يُذكر إلا ما يُرى فوق الأفق عندك. الأوقات تقريبية (± دقيقتين تقريباً).", 13, false, Ui.MUTED));
        top.addView(Ui.toggle(this, "تنبيهي قبلها بيوم وعند بدايتها", Notify.on(this, "n_ayat"), on -> {
            Store.state(this).edit().putBoolean("n_ayat", on).apply(); Notify.scheduleAll(this); }));
        box.addView(top);

        LinearLayout list = Ui.vbox(this);
        box.addView(list);
        list.addView(Ui.text(this, "جارٍ الحساب…", 14, false, Ui.MUTED));
        Context app = getApplicationContext();
        new Thread(() -> {
            List<Eclipse.Event> l = upcoming(app);
            runOnUiThread(() -> { if (!isFinishing()) show(list, l); });
        }).start();

        LinearLayout f = noteCard();
        f.addView(Ui.text(this, "أحكام مختصرة (على فتاوى سماحة السيد السيستاني دام ظله)", 15, true, Ui.INK));
        f.addView(Ui.text(this,
                "• تجب صلاة الآيات عند كسوف الشمس أو خسوف القمر ولو كان جزئياً، وعند الزلزلة على الأحوط.\n"
                + "• وقتها في الكسوفين من بداية الانكساف إلى تمام الانجلاء، والأحوط استحباباً ألا تؤخَّر إلى بداية الانجلاء.\n"
                + "• إذا لم يُمكن رؤيته بالعين المجردة لم تجب.\n"
                + "• من علم به ولم يصلِّ ولو نسياناً وجب عليه القضاء. ومن لم يعلم به حتى تمّ الانجلاء: يجب القضاء إن كان كلياً، ولا يجب إن كان جزئياً.\n"
                + "• كيفيتها: ركعتان، في كل ركعة خمسة ركوعات. يكبّر ويقرأ الفاتحة وجزءاً من سورة ثم يركع، ثم يقوم فيقرأ جزءاً آخر من السورة نفسها من حيث قطع ثم يركع، وهكذا حتى يُتم السورة في القيام الخامس ثم يركع الخامس ويسجد سجدتين. ثم الركعة الثانية مثلها، ثم يتشهد ويسلّم.",
                14, false, Ui.INK));
        f.addView(Ui.button(this, "صلاة الآيات في «المسائل المنتخبة»", v -> open("https://www.sistani.org/arabic/book/13/597/")));
        f.addView(Ui.button(this, "استفتاءات صلاة الآيات", v -> open("https://www.sistani.org/arabic/qa/0551/")));
        box.addView(f);
    }

    private void open(String u) { OfficialPageActivity.open(this, u, "صلاة الآيات"); }

    private void show(LinearLayout list, List<Eclipse.Event> l) {
        list.removeAllViews();
        Config cfg = Store.get(this);
        if (l.isEmpty()) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, "لا يوجد كسوف أو خسوف يُرى في موقعك خلال السنوات الثلاث القادمة.", 15, false, Ui.MUTED));
            list.addView(c);
            return;
        }
        for (Eclipse.Event e : l) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, (e.kind == Eclipse.SOLAR ? "☀ " : "🌑 ") + title(e), 17, true, e.kind == Eclipse.SOLAR ? Ui.GOLD : Ui.GREEN));
            c.addView(Ui.text(this, when(this, e.start), 14, true, Ui.INK));
            c.addView(Ui.text(this, "البداية: " + Ui.time(e.start, cfg.use24h) + "   ·   الذروة: " + Ui.time(e.max, cfg.use24h)
                    + "   ·   الانجلاء: " + Ui.time(e.end, cfg.use24h), 15, false, Ui.INK));
            c.addView(Ui.text(this, e.kind == Eclipse.SOLAR ? "يُحجب من قرص الشمس نحو " + pct(e.obscuration)
                    : (e.total ? "يدخل القمر كله في ظل الأرض" : "يدخل نحو " + pct(e.magnitude) + " من قطر القمر في ظل الأرض"), 14, false, Ui.MUTED));
            if (e.risesOrSetsEclipsed) c.addView(Ui.text(this, e.kind == Eclipse.SOLAR
                    ? (e.start > e.globalStart ? "تشرق الشمس منكسفة. " : "") + (e.end < e.globalEnd ? "تغرب الشمس منكسفة، والأوقات المذكورة حتى الغروب." : "")
                    : (e.start > e.globalStart ? "يطلع القمر منخسفاً. " : "") + (e.end < e.globalEnd ? "يغيب القمر منخسفاً، والأوقات المذكورة حتى غيابه." : ""),
                    13, false, Ui.GOLD));
            if (faint(e)) c.addView(Ui.text(this, "الانكساف صغير جداً وقد لا يُرى بالعين المجردة، وتجب الصلاة إن أمكنت رؤيته بها.", 13, true, Ui.RED));
            if (e.kind == Eclipse.SOLAR) c.addView(Ui.text(this, "⚠ لا تنظر إلى الشمس مباشرة ولا بالنظارات الشمسية العادية، فقد يتلف البصر. استعمل نظارة كسوف معتمدة.", 13, true, Ui.RED));
            list.addView(c);
        }
    }
}
