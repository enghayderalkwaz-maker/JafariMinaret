package iq.jafari.mathana;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * مناسك الحج والعمرة (assets/hajj.json): أقسام، خطوات مرقّمة، ملاحظات، مسائل الخلاف بين المراجع،
 * وأدعية الطواف والسعي. يفتح القسم الواحد في الشاشة نفسها بتمرير "sec".
 */
public class HajjActivity extends BaseScreen {
    private static JSONObject data;

    static JSONObject data(android.content.Context c) {
        if (data != null) return data;
        try (InputStream in = c.getAssets().open("hajj.json")) {
            byte[] b = new byte[in.available()];
            int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            data = new JSONObject(new String(b, 0, n, StandardCharsets.UTF_8));
        } catch (Exception e) { data = new JSONObject(); }
        return data;
    }

    /** فهرس الحج (hajj) أو العمرة (umrah) */
    static void openKind(android.content.Context c, String kind) {
        c.startActivity(new Intent(c, HajjActivity.class).putExtra("kind", kind));
    }

    private String kind() { return getIntent().getStringExtra("kind"); }

    static void open(android.content.Context c, String sec) {
        Intent i = new Intent(c, HajjActivity.class);
        if (sec != null) i.putExtra("sec", sec);
        c.startActivity(i);
    }

    private JSONObject section() {
        String id = getIntent().getStringExtra("sec");
        if (id == null) return null;
        JSONArray a = data(this).optJSONArray("sections");
        if (a != null) for (int i = 0; i < a.length(); i++) if (id.equals(a.optJSONObject(i).optString("id"))) return a.optJSONObject(i);
        return null;
    }

    @Override String screenTitle() {
        JSONObject s = section();
        if (s != null) return s.optString("title");
        return "umrah".equals(kind()) ? "مناسك العمرة" : "hajj".equals(kind()) ? "مناسك الحج" : "مناسك الحج والعمرة";
    }

    @Override void render() {
        JSONObject s = section();
        if (s == null) renderIndex(); else renderSection(s);
    }

    // ------------------------------------------------------------ الفهرس
    private void renderIndex() {
        JSONObject d = data(this);
        LinearLayout intro = Ui.card(this);
        String kind = kind();
        intro.addView(Ui.text(this, "umrah".equals(kind)
                ? "دليل مبسّط للعمرة بنوعيها (عمرة التمتع والعمرة المفردة) خطوة بخطوة، على فتاوى السيد علي السيستاني (دام ظله)، مع أدعية الطواف والسعي."
                : "hajj".equals(kind)
                ? "دليل مبسّط للحج بأنواعه (التمتع والإفراد والقِران) خطوة بخطوة، على فتاوى السيد علي السيستاني (دام ظله)، مع أدعية الطواف والسعي."
                : "دليل مبسّط لأعمال الحج والعمرة خطوة بخطوة، على فتاوى السيد علي السيستاني (دام ظله).", 15, false, Ui.INK));
        box.addView(intro);
        JSONArray a = d.optJSONArray("sections");
        if (a == null || a.length() == 0) { box.addView(Ui.text(this, "تعذّر تحميل المحتوى.", 15, false, Ui.RED)); return; }
        LinearLayout list = HomeUi.card(this);
        boolean first = true;
        for (int i = 0; i < a.length(); i++) {
            JSONObject s = a.optJSONObject(i);
            final String id = s.optString("id");
            JSONArray in = s.optJSONArray("in");
            if (kind != null && in != null && !in.toString().contains("\"" + kind + "\"")) continue; // ليس من هذا القسم
            if (!first) list.addView(HomeUi.line(this));
            first = false;
            list.addView(HomeUi.listRow(this, s.optString("icon", "kaaba"), Ui.GREEN, s.optString("title"), s.optString("sub"),
                    HomeUi.icon(this, "chev", Ui.MUTED, 18), v -> open(this, id)));
        }
        box.addView(list);
        box.addView(HomeUi.sectionTitle(this, "أدوات"));
        HomeUi.actionRow(this, box,
                HomeUi.action(this, "kaaba", "عدّاد الطواف والسعي", Ui.GREEN, v -> startActivity(new Intent(this, TawafActivity.class))),
                HomeUi.action(this, "qibla", "اتجاه القبلة", Ui.GREEN, v -> startActivity(new Intent(this, QiblaActivity.class))));
        TextView cr = Ui.text(this, d.optString("credits"), 13, false, Ui.MUTED);
        cr.setPadding(Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6), 0);
        box.addView(cr);
    }

    // ------------------------------------------------------------ القسم
    private void renderSection(JSONObject s) {
        JSONArray items = s.optJSONArray("items");
        if (items == null) return;
        LinearLayout pCard = null;
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            String k = it.optString("k");
            if (!"p".equals(k)) pCard = null;
            switch (k) {
                case "h":
                    box.addView(HomeUi.sectionTitle(this, it.optString("x")));
                    break;
                case "p": {
                    if (pCard == null) { pCard = Ui.card(this); box.addView(pCard); }
                    TextView t = Ui.text(this, it.optString("x"), 16, false, Ui.INK);
                    t.setLineSpacing(0, 1.25f);
                    t.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 3));
                    pCard.addView(t);
                    break;
                }
                case "step":
                    box.addView(step(it));
                    break;
                case "note":
                    box.addView(callout(it.optString("x"), Color.parseColor(Ui.night ? "#2E2816" : "#FFF7E0"), Color.parseColor(Ui.night ? "#E9C46A" : "#5C4410"), "ℹ"));
                    break;
                case "warn":
                    box.addView(callout(it.optString("x"), Color.parseColor(Ui.night ? "#33201C" : "#FDECEA"), Color.parseColor(Ui.night ? "#F2A7A0" : "#8A2A1F"), "⚠"));
                    break;
                case "link":
                    box.addView(link(it.optString("t"), it.optString("a")));
                    break;
                case "diff":
                    box.addView(diff(it));
                    break;
                case "dua":
                    box.addView(dua(it));
                    break;
            }
        }
    }

    private View step(JSONObject it) {
        LinearLayout c = Ui.card(this);
        LinearLayout row = Ui.hbox(this);
        row.setGravity(Gravity.TOP);
        TextView n = Ui.text(this, it.optString("n"), 18, true, Color.WHITE);
        n.setTextColor(Color.WHITE);
        n.setGravity(Gravity.CENTER);
        n.setBackground(HomeUi.rounded(this, Ui.GREEN, 18));
        row.addView(n, new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));
        LinearLayout tx = Ui.vbox(this);
        tx.setPadding(Ui.dp(this, 12), 0, 0, 0);
        tx.addView(Ui.text(this, it.optString("t"), 17, true, Ui.GREEN));
        TextView b = Ui.text(this, it.optString("x"), 15, false, Ui.INK);
        b.setLineSpacing(0, 1.2f);
        b.setPadding(0, Ui.dp(this, 4), 0, 0);
        tx.addView(b);
        row.addView(tx, Ui.weight(1));
        c.addView(row);
        return c;
    }

    private View callout(String text, int bg, int fg, String sym) {
        LinearLayout c = Ui.card(this);
        c.setBackground(HomeUi.rounded(this, bg, 16));
        TextView t = Ui.text(this, sym + "  " + text, 15, false, fg);
        t.setTextColor(fg);
        t.setLineSpacing(0, 1.25f);
        c.addView(t);
        return c;
    }

    private View link(String title, String action) {
        android.widget.Button b = Ui.button(this, title, v -> {
            if ("tawaf".equals(action)) startActivity(new Intent(this, TawafActivity.class));
            else if (action.startsWith("id:")) startActivity(new Intent(this, ReaderActivity.class).putExtra("id", action.substring(3)));
            else open(this, action);
        });
        Ui.eq(this, b);
        b.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 50 * Math.max(1f, Ui.scale * 0.95f))));
        return b;
    }

    private View diff(JSONObject it) {
        LinearLayout c = HomeUi.card(this);
        c.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 10));
        c.addView(Ui.text(this, it.optString("t"), 18, true, Ui.GREEN));
        JSONArray rows = it.optJSONArray("rows");
        if (rows != null) for (int i = 0; i < rows.length(); i++) {
            JSONArray r = rows.optJSONArray(i);
            View ln = HomeUi.line(this);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(this, 1)));
            llp.setMargins(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            c.addView(ln, llp);
            String txt = r.optString(1);
            boolean missing = txt.startsWith("لم نعثر");
            c.addView(Ui.text(this, r.optString(0), 16, true, missing ? Ui.MUTED : HomeUi.ACCENT));
            TextView b = Ui.text(this, txt, 15, false, missing ? Ui.MUTED : Ui.INK);
            b.setLineSpacing(0, 1.2f);
            b.setPadding(0, Ui.dp(this, 3), 0, 0);
            c.addView(b);
            String src = r.optString(2);
            if (!src.isEmpty()) c.addView(Ui.text(this, "المصدر: " + src, 12, false, Ui.MUTED));
        }
        return c;
    }

    private View dua(JSONObject it) {
        LinearLayout c = HomeUi.card(this);
        c.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 12));
        c.addView(Ui.text(this, it.optString("t"), 17, true, Ui.GREEN));
        String w = it.optString("w");
        if (!w.isEmpty()) c.addView(Ui.text(this, w, 13, false, Ui.MUTED));
        TextView x = new TextView(this);
        x.setText(it.optString("x"));
        x.setTypeface(Fonts.typeface(this, "d"));
        x.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21 * Ui.scale);
        x.setTextColor(Ui.INK);
        x.setLineSpacing(0, 1.35f);
        x.setGravity(Gravity.CENTER_HORIZONTAL);
        x.setTextDirection(View.TEXT_DIRECTION_RTL);
        x.setTextIsSelectable(true);
        Ui.noHyphen(x);
        x.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 6));
        c.addView(x);
        LinearLayout r = Ui.hbox(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView src = Ui.text(this, it.optString("s"), 12, false, Ui.MUTED);
        r.addView(src, Ui.weight(1));
        TextView cp = Ui.text(this, "نسخ", 14, true, Ui.GREEN);
        cp.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        cp.setOnClickListener(v -> QuranTools.copy(this, it.optString("t") + "\n" + it.optString("x")));
        r.addView(cp);
        c.addView(r);
        return c;
    }
}
