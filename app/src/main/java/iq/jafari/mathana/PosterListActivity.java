package iq.jafari.mathana;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** قائمة تصاميم النعي ودعوات مجالس العزاء المحفوظة */
public class PosterListActivity extends BaseScreen {
    @Override String screenTitle() { return "تصاميم النعي والدعوات"; }

    @Override void render() {
        LinearLayout n = Ui.card(this);
        n.addView(Ui.title(this, "تصميم جديد"));
        n.addView(Ui.text(this, "اختر نوع البطاقة، ثم عدّل النصوص وأحجامها واختر القالب، وأضف صور القرّاء والرواديد، وشاركها صورةً.", 13, false, Ui.MUTED));
        LinearLayout r = Ui.hbox(this);
        String mn = MosqueTvActivity.mosqueName(this);
        r.addView(Ui.eq(this, Ui.primary(this, "🕊 بطاقة نعي", v -> create(Poster.naei(false, "", "", null, null, mn)))), Ui.eqLp(this, 56));
        r.addView(Ui.eq(this, Ui.primary(this, "🏴 دعوة مجلس عزاء", v -> create(Poster.majlis(mn)))), Ui.eqLp(this, 56));
        n.addView(r);
        box.addView(n);

        List<Poster> l = Poster.all(this);
        if (l.isEmpty()) return;
        box.addView(Ui.title(this, "تصاميمي (" + l.size() + ")"));
        SimpleDateFormat df = new SimpleDateFormat("d/M/yyyy", Locale.US);
        for (Poster p : l) {
            LinearLayout c = Ui.card(this);
            LinearLayout row = Ui.hbox(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            PosterActivity.PosterView th = new PosterActivity.PosterView(this, p);
            int w = Ui.dp(this, 70);
            row.addView(th, new LinearLayout.LayoutParams(w, Math.round(w * p.height() / (float) Poster.width())));
            LinearLayout tx = Ui.vbox(this);
            tx.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 4), 0);
            TextView t = Ui.text(this, p.summary(), 16, true, Ui.INK);
            t.setMaxLines(2);
            tx.addView(t);
            tx.addView(Ui.text(this, Poster.KINDS[p.kind] + " · " + Poster.TEMPLATES[Math.min(p.tpl, Poster.TEMPLATES.length - 1)]
                    + " · " + df.format(new Date(p.updated)), 12, false, Ui.MUTED));
            row.addView(tx, Ui.weight(1));
            c.addView(row);
            View.OnClickListener open = v -> PosterActivity.open(this, p.id);
            c.setOnClickListener(open);
            th.setOnClickListener(open);
            box.addView(c);
        }
    }

    private void create(Poster p) {
        Poster.save(this, p);
        PosterActivity.open(this, p.id);
    }
}
