package iq.jafari.mathana;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.List;

/**
 * «سباق الخير بين الجوامع» لمسؤول الجامع: مفتاح المشاركة، وترتيب جامعه هذا الشهر،
 * وأول الجوامع، وشرح مختصر لطريقة الحساب. (اللوحة من GitHub كما على الشاشات، بلا استهلاك لقاعدة البيانات.)
 */
public class RaceActivity extends Activity {
    private boolean muting;   // تغيير المفتاح برمجياً دون تنفيذ

    private LinearLayout box;
    private String my;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.header(this, "🏆 سباق الخير بين الجوامع", true);
        root.addView(top);
        ScrollView sc = new ScrollView(this);
        box = Ui.vbox(this);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p, p, p);
        sc.addView(box);
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        Ui.fitSystemBars(root, top, sc);
        my = MosqueNews.myCode(this);
        render(null);
        if (!my.isEmpty()) load();
    }

    private void load() {
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            Race.Board bd = null;
            try {
                boolean on = Race.enabled(app, my);   // يحدّث الحالة المحفوظة
                bd = Race.board(Race.liveRoot(app), Race.mk(app));   // مباشرة: يفتحها المستخدم بنفسه
            } catch (Exception ignored) { }
            final Race.Board fb = bd;
            runOnUiThread(() -> { if (!isFinishing()) render(fb); });
        }).start();
    }

    private void render(Race.Board bd) {
        box.removeAllViews();
        if (my.isEmpty()) {
            LinearLayout c = HomeUi.card(this);
            int p = Ui.dp(this, 16);
            c.setPadding(p, p, p, p);
            c.addView(Ui.text(this, "سجّل جامعك أولاً", 19, true, Ui.GREEN));
            c.addView(Ui.text(this, "يشارك في السباق الجامعُ المسجَّل فقط، لأن الترتيب يُحسب بختمات «ختمة الجامع» وصلوات مصلّيه.", 15, false, Ui.INK));
            c.addView(Ui.primary(this, "تسجيل الجامع", v -> startActivity(new android.content.Intent(this, MosqueNewsActivity.class))));
            box.addView(c);
            explain();
            return;
        }
        boolean on = Race.enabledCached(this, my);
        // مفتاح المشاركة
        LinearLayout sw = HomeUi.card(this);
        sw.setOrientation(LinearLayout.HORIZONTAL);
        sw.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.dp(this, 16);
        sw.setPadding(p, p, p, p);
        LinearLayout t = Ui.vbox(this);
        t.addView(Ui.text(this, on ? "جامعكم مشارك ✓" : "جامعكم غير مشارك", 19, true, on ? Ui.GREEN : Ui.INK));
        t.addView(Ui.text(this, on ? "يظهر في ترتيب الجوامع، وتظهر لوحة السباق على شاشتكم" : "شغّل المفتاح ليدخل جامعكم الترتيب، وتظهر اللوحة على شاشتكم", 13, false, Ui.MUTED));
        sw.addView(t, Ui.weight(1));
        Switch s = new Switch(this);
        s.setChecked(on);
        s.setOnCheckedChangeListener((v, chk) -> {
            if (muting) return;
            if (chk && !Verify.OK.equals(Verify.cached(this, MosqueNews.myCode(this)))) {
                // المشاركة بعد توثيق رقم المسؤول
                muting = true; v.setChecked(false); muting = false;
                Verify.gate(this, () -> s.setChecked(true));
                return;
            }
            v.setEnabled(false);
            android.content.Context app = getApplicationContext();
            new Thread(() -> {
                String err = Race.setEnabled(app, chk);
                runOnUiThread(() -> {
                    if (err != null) Ui.info(this, "سباق الخير", err);
                    render(bd);
                });
            }).start();
        });
        sw.addView(s);
        box.addView(sw);

        // ترتيبكم هذا الشهر
        String mk = Race.mk(this);
        box.addView(HomeUi.sectionTitle(this, "ترتيبكم لشهر " + Race.monthName(mk)));
        long[] r = bd == null ? null : bd.rk.get(my);
        LinearLayout st = Ui.hbox(this);
        st.addView(stat(r == null ? "—" : HomeUi.ar(String.valueOf(r[0])), r == null ? "بالختمات" : "بالختمات · " + HomeUi.ar(String.valueOf(r[2])) + " ختمة"), Ui.weight(1));
        st.addView(stat(r == null ? "—" : HomeUi.ar(String.valueOf(r[1])), r == null ? "بالصلوات" : "بالصلوات · " + HomeUi.ar(String.valueOf(r[3]))), Ui.weight(1));
        st.addView(stat(bd == null ? "—" : HomeUi.ar(String.valueOf(bd.count)), "جامعاً مشاركاً"), Ui.weight(1));
        box.addView(st);
        if (bd == null) {
            TextView w = Ui.text(this, on ? "تُحدَّث اللوحة كل ربع ساعة؛ إن شارك جامعكم الآن فسيظهر ترتيبه بعد قليل." : "", 13, false, Ui.MUTED);
            w.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), 0);
            box.addView(w);
        } else {
            List<Object[]> rows = Race.withMine(bd.topK, bd, on ? my : null, MosqueTvActivity.mosqueName(this), "", true);
            if (!rows.isEmpty()) {
                box.addView(HomeUi.sectionTitle(this, "الأوائل بالختمات"));
                LinearLayout card = HomeUi.card(this);
                int n = 0;
                for (Object[] o : rows) {
                    Race.Entry e = (Race.Entry) o[1];
                    if (n++ > 0) card.addView(HomeUi.line(this));
                    boolean mine = e.code.equals(my);
                    LinearLayout row = Ui.hbox(this);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    int rp = Ui.dp(this, 10);
                    row.setPadding(rp, rp, rp, rp);
                    if (mine) row.setBackground(HomeUi.rounded(this, android.graphics.Color.parseColor(Ui.night ? "#3A3015" : "#FFF6DB"), 10));
                    TextView rk = Ui.text(this, HomeUi.ar(String.valueOf(o[0])), 16, true, Ui.GREEN);
                    rk.setGravity(Gravity.CENTER);
                    rk.setBackground(HomeUi.rounded(this, android.graphics.Color.parseColor(Ui.night ? "#1F3A2C" : "#E6F0EA"), 16));
                    row.addView(rk, new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
                    TextView nm = Ui.text(this, e.name + (e.city.isEmpty() ? "" : " · " + e.city) + (mine ? " · جامعكم" : ""), 15, mine, Ui.INK);
                    nm.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
                    nm.setMaxLines(1);
                    nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    row.addView(nm, Ui.weight(1));
                    row.addView(Ui.text(this, HomeUi.ar(String.valueOf(e.k)) + " ختمة", 15, true, Ui.GREEN));
                    card.addView(row);
                }
                box.addView(card);
            }
        }
        participants(bd, my);
        explain();
    }

    /** كل الجوامع المشاركة (ومنها التي لم تسجّل ختمات أو صلوات بعد) */
    private void participants(Race.Board bd, String my) {
        if (bd == null || bd.all.isEmpty()) return;
        box.addView(HomeUi.sectionTitle(this, "الجوامع المشاركة (" + HomeUi.ar(String.valueOf(bd.count)) + ")"));
        LinearLayout card = HomeUi.card(this);
        int n = 0;
        for (Race.Entry e : bd.all) {
            if (n++ > 0) card.addView(HomeUi.line(this));
            boolean mine = e.code.equals(my);
            String sub = (e.city.isEmpty() ? "" : e.city + " · ") + HomeUi.ar(String.valueOf(e.k)) + " ختمة · "
                    + HomeUi.ar(String.valueOf(e.s)) + " صلاة" + (e.k == 0 && e.s == 0 ? " — لم يبدأ بعد" : "");
            TextView t = Ui.text(this, "🕌 " + e.name + (mine ? " · جامعكم" : "") + "\n" + sub, 14, mine, Ui.INK);
            int p = Ui.dp(this, 10);
            t.setPadding(p, p, p, p);
            card.addView(t);
        }
        box.addView(card);
        box.addView(Ui.text(this, "تتحدث القائمة دورياً، وقد يتأخر ظهور جامع انضم حديثاً بعض الوقت.", 12, false, Ui.MUTED));
    }

    private LinearLayout stat(String v, String k) {
        LinearLayout c = Ui.vbox(this);
        c.setGravity(Gravity.CENTER);
        c.setBackground(HomeUi.rounded(this, Ui.CARD, 16));
        c.setElevation(Ui.dp(this, 2));
        int p = Ui.dp(this, 10);
        c.setPadding(p, p, p, p);
        TextView a = Ui.text(this, v, 28, true, Ui.GREEN);
        a.setGravity(Gravity.CENTER);
        TextView b = Ui.text(this, k, 12, false, Ui.MUTED);
        b.setGravity(Gravity.CENTER);
        c.addView(a);
        c.addView(b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        c.setLayoutParams(lp);
        return c;
    }

    private void explain() {
        LinearLayout c = HomeUi.card(this);
        int p = Ui.dp(this, 16);
        c.setPadding(p, p, p, p);
        c.addView(Ui.text(this, "كيف يعمل السباق؟", 17, true, Ui.GREEN));
        String[] l = {
                "يُحسب لكل جامع عدد ختمات «ختمة الجامع» والصلوات على محمد وآل محمد من مصلّيه، لكل شهر هجري.",
                "تظهر على شاشات الجوامع المشاركة لوحة أول عشرة جوامع بالختمات وأول عشرة بالصلوات، ومعها جامعكم.",
                "في أول ثلاثة أيام من كل شهر تظهر شاشة تكريم الجامع الأول للشهر الماضي.",
                "إيقاف المشاركة يُخفي جامعكم من الترتيب، ويُخفي اللوحة من شاشتكم."};
        for (String s : l) {
            TextView t = Ui.text(this, "• " + s, 14, false, Ui.INK);
            t.setPadding(0, Ui.dp(this, 6), 0, 0);
            t.setLineSpacing(0, 1.2f);
            c.addView(t);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 14), 0, 0);
        box.addView(c, lp);
    }
}
