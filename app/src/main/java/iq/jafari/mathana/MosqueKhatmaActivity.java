package iq.jafari.mathana;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * ختمة الجامع المشتركة: يستلم مصلّو الجامع (المتابعون برمزه) الأجزاء من هواتفهم.
 * - الجدول واحد عند الجميع وعلى شاشة الجامع: متاح / غير متاح / مكتمل (يضيء).
 * - لا يُقبل «أكملت القراءة» إلا بعد قراءة الجزء داخل التطبيق حتى آخره، ومرور ١٥ دقيقة قراءة فعلية.
 * - عند اكتمال الثلاثين يُعلن الإهداء (الأسماء بالتسلسل + المؤمنين)، ويزيد عدّاد الشهر وعدّاد الجامع الكلي.
 * القاعدة: /mk/{رمز الجامع} = {id, count, months, start, last, deds, juz}
 * الإهداء (deds) والتعديلات الإدارية يكتبها مسؤول الجامع فقط.
 */
public class MosqueKhatmaActivity extends BaseScreen {
    static final long MIN_READ_MS = 15 * 60_000L;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private String code;
    private GlobalKhatmaActivity.State st;
    private String error;
    private boolean busy;
    private final Runnable tick = new Runnable() { public void run() { load(false); ui.postDelayed(this, 60_000L); } };

    @Override String screenTitle() { return "ختمة الجامع"; }

    static String path(String code) { return "/mk/" + code; }

    static String trackKey(String code, int khatmaId, int juz) { return "mk_" + code + "_" + khatmaId + "_" + (juz + 1); }

    /** أسماء الإهداء من نص الأسطر */
    static List<String> deds(GlobalKhatmaActivity.State s) {
        List<String> l = new ArrayList<>();
        if (s == null || s.raw == null) return l;
        for (String x : s.raw.optString("deds").split("\n")) if (!x.trim().isEmpty()) l.add(x.trim());
        return l;
    }

    static String dedicationText(List<String> d, boolean numbered) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < d.size(); i++) {
            if (numbered) b.append(MosqueTvActivity.ar(String.valueOf(i + 1))).append("- ").append(d.get(i)).append('\n');
            else b.append(i > 0 ? "، " : "").append(d.get(i));
        }
        String g = KhatmaActivity.GENERAL;
        if (d.isEmpty()) g = g.substring(g.indexOf(' ') + 1); // «جميع المؤمنين…» بلا «وإلى»
        else if (!numbered) b.append("، ");
        return b.append(g).toString();
    }

    /** الختمة المكتملة حديثاً (خلال ١٢ ساعة) لإعلان إهدائها، أو -1 */
    static int justCompleted(Context c, GlobalKhatmaActivity.State s) {
        if (s == null || s.raw == null) return -1;
        JSONObject last = s.raw.optJSONObject("last");
        if (last == null) return -1;
        long at = last.optLong("at");
        return GlobalKhatmaActivity.serverNow(c) - at < 12 * 3600_000L ? last.optInt("id") : -1;
    }

    /** الجامع الذي تُعرض ختمته: المطلوب، أو جامعي، أو أول جامع أتابعه */
    private String pickCode() {
        String want = getIntent().getStringExtra("code");
        if (want != null && !want.isEmpty()) return want;
        if (!MosqueNews.myCode(this).isEmpty()) return MosqueNews.myCode(this);
        List<String> f = MosqueNews.followed(this);
        return f.isEmpty() ? "" : f.get(0);
    }

    private boolean owner() { return code.equals(MosqueNews.myCode(this)); }

    @Override protected void onResume() { super.onResume(); ui.removeCallbacks(tick); ui.post(tick); }
    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(tick); }

    private void load(boolean force) {
        if (code == null || code.isEmpty() || busy) return;
        Context app = getApplicationContext();
        String p = path(code);
        new Thread(() -> {
            GlobalKhatmaActivity.State s = null; String err = null;
            boolean gch = GlobalDeds.refreshIfStale(app);
            try { s = GlobalKhatmaActivity.load(app, p); MosqueNews.mosque(app, code); Race.enabled(app, code); Race.syncK(app, code, s); }
            catch (Exception e) { err = "noconfig".equals(e.getMessage()) ? "الخدمة غير مهيأة بعد." : "تعذّر الاتصال. ختمة الجامع تحتاج إنترنت."; }
            GlobalKhatmaActivity.State fs = s; String fe = err;
            ui.post(() -> {
                // لا يُعاد رسم الشاشة إن لم يتغير شيء (حتى لا تقفز الصفحة كل دقيقة)
                boolean same = fs != null && st != null && fs.raw != null && st.raw != null
                        && fs.raw.toString().equals(st.raw.toString()) && java.util.Objects.equals(fe, error) && !gch;
                if (fs != null) st = fs;
                error = fe;
                if (!same && !isFinishing()) refresh();
            });
        }).start();
    }

    // ================================================================ الواجهة
    @Override void render() {
        if (code == null) code = pickCode();
        if (code.isEmpty()) { renderNoMosque(); return; }
        String mk = KhatmaActivity.monthKey(this);
        String mName = KhatmaActivity.monthTitle(mk).replace(" هـ", "").replaceAll(" [٠-٩]+$", "");

        // اختيار الجامع إن كان أكثر من واحد
        List<String> codes = new ArrayList<>(MosqueNews.followed(this));
        if (!MosqueNews.myCode(this).isEmpty() && !codes.contains(MosqueNews.myCode(this))) codes.add(0, MosqueNews.myCode(this));
        LinearLayout head = Ui.card(this);
        TextView name = Ui.text(this, "🕌 " + MosqueNews.cachedName(this, code) + (codes.size() > 1 ? "  ▾" : ""), 18, true, Ui.GREEN);
        if (codes.size() > 1) name.setOnClickListener(v -> {
            String[] items = new String[codes.size()];
            for (int i = 0; i < items.length; i++) items[i] = MosqueNews.cachedName(this, codes.get(i));
            new AlertDialog.Builder(this).setTitle("اختر الجامع").setItems(items, (d, w) -> { code = codes.get(w); st = null; refresh(); load(true); }).show();
        });
        head.addView(name);
        if (st == null) {
            head.addView(Ui.text(this, error != null ? error : "جارٍ التحميل…", 15, false, error != null ? Ui.RED : Ui.MUTED));
            box.addView(head);
            return;
        }
        int monthDone = st.month(mk);
        head.addView(Ui.text(this, "الختمة رقم " + ar(monthDone + 1) + " لشهر " + mName, 17, true, Ui.INK));
        head.addView(Ui.text(this, "أُنجز " + ar(st.done()) + " من ٣٠ · محجوز " + ar(st.reading()) + " · متاح " + ar(30 - st.done() - st.reading()), 14, true, Ui.GREEN));
        LinearLayout counters = Ui.hbox(this);
        counters.addView(counterBox("ختمات شهر " + mName, monthDone), Ui.weight(1));
        counters.addView(counterBox("مجموع ختمات الجامع", st.count), Ui.weight(1));
        head.addView(counters);
        box.addView(head);

        // إعلان ختمة مكتملة حديثاً
        int jc = justCompleted(this, st);
        if (jc > 0) {
            LinearLayout ann = Ui.card(this);
            ann.setBackgroundColor(Color.parseColor("#FBF3DC"));
            ann.addView(Ui.text(this, "✦ تمّت بحمد الله الختمة رقم " + ar(jc), 17, true, Ui.GOLD));
            ann.addView(Ui.text(this, "وأُهدي ثوابها إلى " + dedicationText(GlobalDeds.with(this, deds(st)), false) + ". تقبّل الله من القرّاء.", 15, false, Ui.INK));
            box.addView(ann);
        }

        // الإهداء
        LinearLayout ded = Ui.card(this);
        ded.addView(Ui.text(this, "يُهدى ثوابها إلى:", 15, true, Ui.INK));
        TextView dt = Ui.text(this, dedicationText(GlobalDeds.with(this, deds(st)), true), 15, false, Ui.INK);
        dt.setLineSpacing(0, 1.3f);
        ded.addView(dt);
        if (owner()) ded.addView(Ui.button(this, "تعديل أسماء الإهداء", v -> editDeds()));
        box.addView(ded);

        // جزئي
        String me = GlobalKhatmaActivity.me(this);
        int m = st.mine(me);
        LinearLayout mine = Ui.card(this);
        if (m >= 0) renderMine(mine, m);
        else mine.addView(Ui.text(this, "اختر جزءاً «متاحاً» من الجدول لتستلمه، ثم اقرأه داخل التطبيق خلال ٢٤ ساعة.", 14, false, Ui.INK));
        box.addView(mine);

        // الجدول
        LinearLayout grid = Ui.card(this);
        grid.addView(Ui.text(this, "أجزاء الختمة", 15, true, Ui.INK));
        for (int r = 0; r < 6; r++) {
            LinearLayout row = Ui.hbox(this);
            for (int c = 0; c < 5; c++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 62), 1);
                int mg = Ui.dp(this, 3);
                lp.setMargins(mg, mg, mg, mg);
                row.addView(cell(r * 5 + c, me), lp);
            }
            grid.addView(row);
        }
        if (owner()) grid.addView(Ui.text(this, "مسؤول الجامع: اضغط مطوّلاً على جزء «محجوز» لإرجاعه متاحاً.", 12, false, Ui.MUTED));
        box.addView(grid);

        LinearLayout btns = Ui.hbox(this);
        btns.addView(Ui.button(this, "تحديث", v -> load(true)), Ui.weight(1));
        btns.addView(Ui.button(this, "دعوة المصلين", v -> MosqueReport.sendWhatsApp(this, invite())), Ui.weight(1));
        box.addView(btns);
        if (owner()) box.addView(Ui.button(this, "تعديل عدّاد ختمات الشهر والمجموع", v -> editCounts(mk)));
        box.addView(Ui.button(this, "ختمة محلية على هذا الهاتف (بدون إنترنت)", v -> startActivity(new android.content.Intent(this, KhatmaActivity.class))));
        if (error != null) box.addView(Ui.text(this, error, 13, false, Ui.RED));
    }

    private void renderNoMosque() {
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, "ختمة الجامع المشتركة تعمل مع جامع مسجّل: مسؤول الجامع يسجّل جامعه، والمصلّون يتابعونه برقمه، فيستلم كلٌّ منهم جزءاً من هاتفه.", 15, false, Ui.INK));
        c.addView(Ui.primary(this, "إعلانات الجوامع: تسجيل جامع أو متابعته", v -> startActivity(new android.content.Intent(this, MosqueNewsActivity.class))));
        c.addView(Ui.button(this, "ختمة محلية على هذا الهاتف (بدون إنترنت)", v -> startActivity(new android.content.Intent(this, KhatmaActivity.class))));
        box.addView(c);
    }

    private View counterBox(String label, int n) {
        LinearLayout v = Ui.vbox(this);
        v.setGravity(Gravity.CENTER);
        int p = Ui.dp(this, 8);
        v.setPadding(p, p, p, p);
        TextView num = Ui.text(this, ar(n), 26, true, Ui.GOLD);
        num.setGravity(Gravity.CENTER);
        TextView l = Ui.text(this, label, 12, false, Ui.MUTED);
        l.setGravity(Gravity.CENTER);
        v.addView(num);
        v.addView(l);
        return v;
    }

    private void renderMine(LinearLayout card, int m) {
        String key = trackKey(code, st.id, m);
        long ms = ReaderActivity.trackMs(this, key);
        boolean end = ReaderActivity.trackEnd(this, key);
        long left = Math.max(0, GlobalKhatmaActivity.HOLD_MS - (GlobalKhatmaActivity.serverNow(this) - st.t[m]));
        card.addView(Ui.text(this, "جزؤك: الجزء " + ar(m + 1), 18, true, Ui.GREEN));
        card.addView(Ui.text(this, "مدة القراءة: " + ar((int) Math.min(15, ms / 60_000L)) + " من ١٥ دقيقة"
                + "   ·   " + (end ? "✓ وصلت إلى آخر الجزء" : "لم تصل إلى آخر الجزء بعد"), 14, true, ms >= MIN_READ_MS && end ? Ui.GREEN : Ui.GOLD));
        card.addView(Ui.text(this, "يبقى الجزء لك " + hours(left) + "، ثم يرجع متاحاً لغيرك.", 12, false, Ui.MUTED));
        card.addView(Ui.primary(this, ms > 0 ? "متابعة القراءة" : "اقرأ الجزء الآن", v -> read(m)));
        int id = st.id;
        card.addView(Ui.primary(this, "✓ أكملت قراءة الجزء", v -> {
            long ms2 = ReaderActivity.trackMs(this, key);
            boolean end2 = ReaderActivity.trackEnd(this, key);
            if (ms2 < MIN_READ_MS || !end2) {
                Ui.info(this, "التحقق من القراءة", "يُقبل الإكمال بعد قراءة الجزء داخل التطبيق حتى آخره، ومرور ١٥ دقيقة قراءة على الأقل.\n\n"
                        + "مضى: " + ar((int) (ms2 / 60_000L)) + " دقيقة · " + (end2 ? "وصلت إلى آخر الجزء ✓" : "لم تصل إلى آخر الجزء"));
                return;
            }
            Ui.confirm(this, "هل أكملت قراءة الجزء " + ar(m + 1) + "؟", () -> run(() -> GlobalKhatmaActivity.complete(getApplicationContext(), path(code), m, id, st.n[m]), r -> {
                ReaderActivity.trackReset(this, key);
                if (r.whole) Ui.info(this, "تمّت الختمة ✦", "بجزئك اكتملت الأجزاء الثلاثون، وأُهدي ثوابها إلى " + dedicationText(GlobalDeds.with(this, deds(st)), false) + ". تقبّل الله.");
                else Ui.info(this, "تقبّل الله", "أضاء الجزء " + ar(m + 1) + " في جدول الجامع. جزاك الله خيراً.");
            }));
        }));
        card.addView(Ui.button(this, "إرجاع الجزء", v -> Ui.confirm(this, "إرجاع الجزء ليستلمه غيرك؟", () ->
                run(() -> GlobalKhatmaActivity.release(getApplicationContext(), path(code), m), r -> ReaderActivity.trackReset(this, key)))));
    }

    private View cell(int i, String me) {
        LinearLayout v = Ui.vbox(this);
        v.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(Ui.dp(this, 12));
        int s = st.s[i];
        boolean mine = s == 1 && me.equals(st.u[i]);
        int fg;
        String sub;
        // أخضر = مكتمل، برتقالي = محجوز (وجزؤك بإطار أزرق)، أبيض بإطار = متاح
        if (s == 2) { g.setColor(MosqueTvActivity.DONE); fg = Color.WHITE; sub = "✓ تمّ"; }
        else if (s == 1) { g.setColor(MosqueTvActivity.TAKEN); if (mine) g.setStroke(Ui.dp(this, 3), Color.parseColor("#1565C0")); fg = Color.WHITE; sub = mine ? "جزؤك" : "محجوز"; }
        else { g.setColor(Color.WHITE); g.setStroke(Ui.dp(this, 1), Ui.GREEN); fg = Ui.GREEN; sub = "متاح"; }
        v.setBackground(g);
        TextView n = Ui.text(this, ar(i + 1), 18, true, fg);
        n.setGravity(Gravity.CENTER);
        TextView t = Ui.text(this, sub, 11, s == 2, fg);
        t.setGravity(Gravity.CENTER);
        v.addView(n);
        v.addView(t);
        v.setOnClickListener(x -> {
            if (s == 0) askClaim(i);
            else if (mine) read(i);
            else if (s == 2) Ui.info(this, "الجزء " + ar(i + 1), "قرأه " + (st.n[i].isEmpty() ? "قارئ" : st.n[i]) + ". تقبّل الله منه.");
            else Ui.info(this, "الجزء " + ar(i + 1), "يقرؤه الآن " + (st.n[i].isEmpty() ? "قارئ" : st.n[i]) + ".");
        });
        if (owner() && s == 1) v.setOnLongClickListener(x -> {
            Ui.confirm(this, "مسؤول الجامع: إرجاع الجزء " + ar(i + 1) + " متاحاً؟", () -> run(() -> MosqueOwner.freeJuz(getApplicationContext(), code, i), null));
            return true;
        });
        return v;
    }

    private void askClaim(int i) {
        String last = GlobalKhatmaActivity.sp(this).getString("name", "");
        Ui.input(this, "استلام الجزء " + ar(i + 1) + " — اسمك (اختياري)", last, false, s -> {
            String n = GlobalKhatmaActivity.clean(s, 30);
            GlobalKhatmaActivity.sp(this).edit().putString("name", n).apply();
            run(() -> GlobalKhatmaActivity.claim(getApplicationContext(), path(code), n, i), r -> {
                ReaderActivity.trackReset(this, trackKey(code, r.st != null ? r.st.id : st.id, r.juz));
                new AlertDialog.Builder(this).setTitle("استلمت الجزء " + ar(r.juz + 1))
                        .setMessage("اقرأه داخل التطبيق حتى آخره. يُقبل الإكمال بعد ١٥ دقيقة قراءة على الأقل، وخلال ٢٤ ساعة.")
                        .setPositiveButton("اقرأ الآن", (d, w) -> read(r.juz)).setNegativeButton("لاحقاً", null).show();
            });
        });
    }

    private void read(int i) {
        startActivity(ReaderActivity.range(this, "الجزء " + ar(i + 1), KhatmaActivity.JUZ, i).putExtra("track", trackKey(code, st.id, i)));
    }

    private void editDeds() {
        EditText e = new EditText(this);
        e.setText(String.join("\n", deds(st)));
        e.setHint("اسم في كل سطر، بالتسلسل\nمثال: روح المرحوم الحاج فلان");
        e.setMinLines(5);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        LinearLayout f = Ui.vbox(this);
        int p = Ui.dp(this, 20);
        f.setPadding(p, Ui.dp(this, 8), p, 0);
        f.addView(e);
        f.addView(Ui.text(this, "يُضاف بعدها دائماً: " + KhatmaActivity.GENERAL, 12, false, Ui.MUTED));
        new AlertDialog.Builder(this).setTitle("أسماء الإهداء").setView(f)
                .setPositiveButton("حفظ", (d, w) -> {
                    StringBuilder b = new StringBuilder();
                    for (String line : e.getText().toString().split("\n")) {
                        String x = line.replaceAll("\\s+", " ").trim();
                        if (!x.isEmpty()) b.append(b.length() > 0 ? "\n" : "").append(x.length() > 120 ? x.substring(0, 120) : x);
                    }
                    String all = b.length() > 3000 ? b.substring(0, 3000) : b.toString();
                    run(() -> MosqueOwner.setDeds(getApplicationContext(), code, all), null);
                }).setNegativeButton("إلغاء", null).show();
    }

    private void editCounts(String mk) {
        Ui.input(this, "ختمات هذا الشهر المكتملة", String.valueOf(st.month(mk)), true, a -> {
            int month;
            try { month = Math.max(0, Integer.parseInt(a.replaceAll("[^0-9]", ""))); } catch (Exception e) { return; }
            Ui.input(this, "مجموع ختمات الجامع منذ البداية", String.valueOf(Math.max(st.count, month)), true, b -> {
                int total;
                try { total = Math.max(month, Integer.parseInt(b.replaceAll("[^0-9]", ""))); } catch (Exception e) { return; }
                run(() -> MosqueOwner.setCounts(getApplicationContext(), code, mk, month, total), null);
            });
        });
    }

    private String invite() {
        return "📖 ختمة " + MosqueNews.cachedName(this, code) + " في تطبيق «المئذنة الجعفرية»\n"
                + "أُنجز " + st.done() + " من ٣٠ جزءاً. اختر جزءاً متاحاً واقرأه داخل التطبيق.\n"
                + "إعلانات الجوامع ← متابعة جامع برقمه ← " + code + " ثم: ختمة الجامع\n"
                + "https://play.google.com/store/apps/details?id=iq.jafari.mathana";
    }

    // ---------------------------------------------------------------- تنفيذ العمليات
    interface Job { GlobalKhatmaActivity.Result get() throws Exception; }

    private void run(Job job, java.util.function.Consumer<GlobalKhatmaActivity.Result> after) {
        if (busy) return;
        busy = true;
        AlertDialog wait = new AlertDialog.Builder(this).setMessage("لحظة…").setCancelable(false).show();
        new Thread(() -> {
            GlobalKhatmaActivity.Result r = null; String err = null;
            try { r = job.get(); }
            catch (Exception e) { err = "busy".equals(e.getMessage()) ? "الضغط كبير الآن، حاول مرة أخرى." : "notowner".equals(e.getMessage()) ? "هذا لمسؤول الجامع فقط." : "تعذّر الاتصال بالإنترنت."; }
            GlobalKhatmaActivity.Result fr = r; String fe = err;
            ui.post(() -> {
                busy = false;
                try { wait.dismiss(); } catch (Exception ignored) { }
                if (isFinishing()) return;
                if (fe != null) { Ui.info(this, "ختمة الجامع", fe); return; }
                if (fr != null && fr.st != null) st = fr.st;
                refresh();
                if (fr != null && fr.msg != null) Ui.info(this, "ختمة الجامع", fr.msg);
                else if (after != null && fr != null) after.accept(fr);
                load(true);
            });
        }).start();
    }

    private static String hours(long ms) {
        long h = ms / 3600_000L, m = (ms / 60_000L) % 60;
        return h > 0 ? MosqueTvActivity.ar(String.valueOf(h)) + " ساعة و" + MosqueTvActivity.ar(String.valueOf(m)) + " دقيقة" : MosqueTvActivity.ar(String.valueOf(m)) + " دقيقة";
    }

    // ================================================================ عمليات مسؤول الجامع
    static final class MosqueOwner {
        private static GlobalKhatmaActivity.Result put(Context c, String code, String sub, String json) throws Exception {
            if (!code.equals(MosqueNews.myCode(c))) throw new Exception("notowner");
            // تأكد أن الختمة موجودة أولاً
            GlobalKhatmaActivity.transact(c, path(code), (s, next, res) -> null);
            String url = Counter.db(c) + path(code) + sub + ".json?auth=" + MosqueNews.token(c);
            MosqueNews.Resp w = MosqueNews.http(json == null ? "DELETE" : "PUT", url, json);
            if (w.code != 200) throw new Exception("HTTP " + w.code);
            // رقم التغيير حتى تلتقط الشاشات التعديل
            MosqueNews.http("PUT", Counter.db(c) + path(code) + "/v.json?auth=" + MosqueNews.token(c), "{\".sv\":\"timestamp\"}");
            GlobalKhatmaActivity.Result r = new GlobalKhatmaActivity.Result();
            r.st = GlobalKhatmaActivity.load(c, path(code));
            return r;
        }

        static GlobalKhatmaActivity.Result setDeds(Context c, String code, String deds) throws Exception {
            return put(c, code, "/deds", JSONObject.quote(deds));
        }

        static GlobalKhatmaActivity.Result freeJuz(Context c, String code, int i) throws Exception {
            return put(c, code, "/juz/j" + (i + 1), null);
        }

        static GlobalKhatmaActivity.Result setCounts(Context c, String code, String mk, int month, int total) throws Exception {
            put(c, code, "/months/" + mk, String.valueOf(month));
            return put(c, code, "/count", String.valueOf(total));
        }
    }
}
