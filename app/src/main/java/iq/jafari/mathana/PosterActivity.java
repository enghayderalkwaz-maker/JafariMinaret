package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;

/** محرّر تصميم بطاقة النعي أو دعوة مجلس العزاء: معاينة حيّة ثابتة في الأعلى والتحرير تحتها */
public class PosterActivity extends Activity {
    private static final int REQ_MAIN = 41, REQ_GUEST = 42;
    private Poster po;
    private PosterView preview;
    private FrameLayout frame;
    private LinearLayout box;
    private ScrollView sc;
    private int pendingGuest = -1;

    /** معاينة البطاقة بأي حجم مع الحفاظ على النسبة */
    static final class PosterView extends View {
        Poster p;
        int tpl = -1;
        PosterView(Context c, Poster p) { super(c); this.p = p; }
        @Override protected void onDraw(Canvas cv) {
            if (p == null) return;
            int W = Poster.width(), H = p.height();
            float s = Math.min(getWidth() / (float) W, getHeight() / (float) H);
            cv.save();
            cv.translate((getWidth() - W * s) / 2f, (getHeight() - H * s) / 2f);
            cv.scale(s, s);
            cv.clipRect(0, 0, W, H);
            p.draw(getContext(), cv, W, H, tpl);
            cv.restore();
        }
    }

    static void open(Context c, String id) { c.startActivity(new Intent(c, PosterActivity.class).putExtra("id", id)); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        String id = getIntent().getStringExtra("id");
        po = id == null ? null : Poster.byId(this, id);
        if (po == null) { finish(); return; }
        if (b != null) pendingGuest = b.getInt("pg", -1);

        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.header(this, "تصميم " + Poster.KINDS[po.kind], true);
        root.addView(top);
        frame = new FrameLayout(this);
        frame.setBackgroundColor(Ui.night ? Color.parseColor("#0E1110") : Color.parseColor("#E9E4D8"));
        int fp = Ui.dp(this, 8);
        frame.setPadding(fp, fp, fp, fp);
        preview = new PosterView(this, po);
        frame.addView(preview, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        int ph = Math.round(getResources().getDisplayMetrics().heightPixels * 0.40f);
        root.addView(frame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ph));
        sc = new ScrollView(this);
        box = Ui.vbox(this);
        int p = Ui.dp(this, 12);
        box.setPadding(p, p, p, p);
        sc.addView(box);
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        Ui.fitSystemBars(root, top, sc);
        render();
    }

    @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); o.putInt("pg", pendingGuest); }

    @Override protected void onPause() {
        super.onPause();
        if (po == null) return;
        Poster.save(this, po);
        // تعديل بطاقة معروضة يصل للشاشة اللاسلكية
        if (po.tv && Store.state(this).getLong("tvPubAt", 0) != 0) {
            android.content.Context app = getApplicationContext();
            new Thread(() -> TvLink.autoPublish(app)).start();
        }
    }

    /** تحديث المعاينة والحفظ بلا إعادة بناء الصفحة */
    private void changed() { preview.invalidate(); Poster.save(this, po); }

    private void render() {
        final int keep = sc == null ? 0 : sc.getScrollY();
        box.removeAllViews();
        changed();
        if (keep > 0) sc.post(() -> sc.scrollTo(0, keep));

        // ---------------- الإجراءات
        LinearLayout act = Ui.hbox(this);
        act.addView(Ui.primary(this, "↗ مشاركة الصورة", v -> share()), Ui.weight(1.3f));
        act.addView(Ui.button(this, "⧉ نسخة", v -> duplicate()), Ui.weight(0.8f));
        act.addView(Ui.button(this, "🗑 حذف", v -> Ui.confirm(this, "حذف هذا التصميم؟", () -> { Poster.delete(this, po); po = null; finish(); })), Ui.weight(0.8f));
        box.addView(act);
        String tvLbl = po.tv ? "📺 معروضة على شاشة الجامع ✓ — اضغط للتعديل أو الإيقاف" : "📺 عرض على شاشة الجامع (شاشة كاملة ضمن التناوب)";
        box.addView(po.tv ? Ui.primary(this, tvLbl, v -> tvDialog()) : Ui.button(this, tvLbl, v -> tvDialog()));
        box.addView(Ui.text(this, "يُحفظ التصميم تلقائياً. المشاركة تتيح الإرسال بالواتساب أو الحفظ في الصور.", 12, false, Ui.MUTED));

        // ---------------- القالب
        LinearLayout tc = Ui.card(this);
        tc.addView(Ui.title(this, "القالب"));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout strip = Ui.hbox(this);
        for (int i = 0; i < Poster.TEMPLATES.length; i++) {
            final int t = i;
            LinearLayout cell = Ui.vbox(this);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            PosterView th = new PosterView(this, po);
            th.tpl = t;
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(Ui.dp(this, 6));
            g.setStroke(Ui.dp(this, po.tpl == t ? 3 : 1), po.tpl == t ? Ui.GOLD : Ui.LINE);
            th.setBackground(g);
            int pad = Ui.dp(this, 3);
            th.setPadding(pad, pad, pad, pad);
            int w = Ui.dp(this, 84);
            cell.addView(th, new LinearLayout.LayoutParams(w, Math.round(w * po.height() / (float) Poster.width())));
            TextView nm = Ui.text(this, Poster.TEMPLATES[t], 11, po.tpl == t, po.tpl == t ? Ui.GOLD : Ui.MUTED);
            nm.setGravity(Gravity.CENTER);
            cell.addView(nm, new LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT));
            cell.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
            cell.setOnClickListener(v -> { po.tpl = t; render(); });
            th.setOnClickListener(v -> { po.tpl = t; render(); });
            strip.addView(cell);
        }
        hs.addView(strip);
        tc.addView(hs);
        tc.addView(Ui.row(this, "المقاس", Poster.RATIOS[po.ratio], v -> Ui.choose(this, "مقاس البطاقة", Poster.RATIOS, po.ratio, w -> { po.ratio = w; render(); })));
        box.addView(tc);

        // ---------------- الصورة الرئيسية
        LinearLayout mc = Ui.card(this);
        mc.addView(Ui.title(this, po.kind == Poster.NAEI ? "صورة المتوفى (اختيارية)" : "صورة رئيسية (اختيارية)"));
        LinearLayout mr = Ui.hbox(this);
        mr.setGravity(Gravity.CENTER_VERTICAL);
        if (!po.mainPhoto.isEmpty()) mr.addView(thumb(po.mainPhoto));
        mr.addView(Ui.button(this, po.mainPhoto.isEmpty() ? "🖼 اختيار صورة" : "🖼 تغيير", v -> pickImage(REQ_MAIN)), Ui.weight(1));
        if (!po.mainPhoto.isEmpty()) mr.addView(Ui.button(this, "إزالة", v -> { Poster.deleteFile(po.mainPhoto); po.mainPhoto = ""; render(); }), Ui.weight(0.6f));
        mc.addView(mr);
        box.addView(mc);

        // ---------------- الأسطر
        LinearLayout lc = Ui.card(this);
        lc.addView(Ui.title(this, "النصوص"));
        lc.addView(Ui.text(this, "اضغط على النص لتعديله. − / + لحجم السطر، ويمكن اختيار الخط واللون المميّز وترتيب الأسطر.", 12, false, Ui.MUTED));
        for (int i = 0; i < po.lines.size(); i++) lc.addView(lineRow(i));
        lc.addView(Ui.primary(this, "＋ إضافة سطر", v -> addLine()));
        box.addView(lc);

        // ---------------- الضيوف
        LinearLayout gc = Ui.card(this);
        gc.addView(Ui.title(this, "القرّاء والرواديد (صور وأسماء)"));
        gc.addView(Ui.text(this, "تظهر صورهم في دوائر أسفل البطاقة مع الصفة والاسم. الصورة اختيارية.", 12, false, Ui.MUTED));
        for (int i = 0; i < po.guests.size(); i++) gc.addView(guestRow(i));
        if (po.guests.size() < 8)
            gc.addView(Ui.button(this, "＋ إضافة قارئ أو رادود", v -> {
                Poster.Guest g = new Poster.Guest();
                g.role = po.guests.isEmpty() ? "يرتقي المنبر" : "الرادود";
                g.name = "…";
                po.guests.add(g);
                render();
            }));
        box.addView(gc);
    }

    // ---------------------------------------------------------------- سطر نص
    private View lineRow(int i) {
        Poster.Line l = po.lines.get(i);
        LinearLayout c = Ui.vbox(this);
        c.setBackground(Ui.softBg(this, 12));
        int p = Ui.dp(this, 8);
        c.setPadding(p, p, p, p);
        TextView t = Ui.text(this, l.text.isEmpty() ? "(سطر فارغ — اضغط للكتابة)" : l.text, 16, true, l.accent ? Ui.GOLD : Ui.INK);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 6));
        t.setOnClickListener(v -> editText(l));
        c.addView(t);

        LinearLayout r1 = Ui.hbox(this);
        r1.setGravity(Gravity.CENTER_VERTICAL);
        int s = Ui.dp(this, 38);
        TextView minus = Ui.round(this, "−");
        TextView size = Ui.text(this, String.valueOf(l.size), 15, true, Ui.GREEN);
        size.setGravity(Gravity.CENTER);
        TextView plus = Ui.round(this, "+");
        minus.setOnClickListener(v -> { l.size = Math.max(18, l.size - 4); size.setText(String.valueOf(l.size)); changed(); });
        plus.setOnClickListener(v -> { l.size = Math.min(180, l.size + 4); size.setText(String.valueOf(l.size)); changed(); });
        size.setOnClickListener(v -> Ui.input(this, "حجم السطر (18–180)", String.valueOf(l.size), true, x -> {
            try { l.size = Math.max(18, Math.min(180, Integer.parseInt(x.trim()))); } catch (Exception ignored) { }
            render();
        }));
        r1.addView(Ui.text(this, "الحجم", 13, false, Ui.MUTED));
        r1.addView(minus, new LinearLayout.LayoutParams(s, s));
        r1.addView(size, new LinearLayout.LayoutParams(Ui.dp(this, 46), ViewGroup.LayoutParams.WRAP_CONTENT));
        r1.addView(plus, new LinearLayout.LayoutParams(s, s));
        View sp = new View(this);
        r1.addView(sp, new LinearLayout.LayoutParams(0, 1, 1));
        r1.addView(Ui.button(this, Poster.FONT_NAMES[Math.min(l.font, Poster.FONT_NAMES.length - 1)], v ->
                Ui.choose(this, "خط السطر", Poster.FONT_NAMES, l.font, w -> { l.font = w; render(); })));
        c.addView(r1);

        LinearLayout r2 = Ui.hbox(this);
        r2.addView(Ui.button(this, l.accent ? "★ مميّز" : "☆ عادي", v -> { l.accent = !l.accent; render(); }), Ui.weight(1));
        r2.addView(Ui.button(this, "▲", v -> { if (i > 0) { po.lines.add(i - 1, po.lines.remove(i)); render(); } }), Ui.weight(0.6f));
        r2.addView(Ui.button(this, "▼", v -> { if (i < po.lines.size() - 1) { po.lines.add(i + 1, po.lines.remove(i)); render(); } }), Ui.weight(0.6f));
        r2.addView(Ui.button(this, "✕", v -> Ui.confirm(this, "حذف هذا السطر؟", () -> { po.lines.remove(i); render(); })), Ui.weight(0.6f));
        c.addView(r2);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 5), 0, Ui.dp(this, 5));
        c.setLayoutParams(lp);
        return c;
    }

    private void editText(Poster.Line l) {
        EditText e = new EditText(this);
        e.setText(l.text);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        e.setMinLines(2);
        e.setGravity(Gravity.CENTER);
        LinearLayout f = Ui.vbox(this);
        int p = Ui.dp(this, 18);
        f.setPadding(p, Ui.dp(this, 6), p, 0);
        f.addView(e);
        f.addView(Ui.text(this, "السطر الطويل يُقسَّم تلقائياً، ويمكنك الانتقال لسطر جديد بنفسك.", 12, false, Ui.MUTED));
        new AlertDialog.Builder(this).setTitle("نص السطر").setView(f)
                .setPositiveButton("تم", (d, w) -> { l.text = e.getText().toString().trim(); render(); })
                .setNegativeButton("إلغاء", null).show();
    }

    private static final String[][] PRESETS = {
            {"سطر فارغ", "", "40", "3", "0"},
            {"بسم الله الرحمن الرحيم", "بسم الله الرحمن الرحيم", "40", "4", "0"},
            {"﴿إنا لله وإنا إليه راجعون﴾", "﴿إِنَّا لِلَّهِ وَإِنَّا إِلَيْهِ رَاجِعُونَ﴾", "60", "1", "1"},
            {"﴿كل نفس ذائقة الموت﴾", "﴿كُلُّ نَفْسٍ ذَائِقَةُ الْمَوْتِ﴾", "56", "1", "1"},
            {"اسم كبير (عنوان)", "…", "96", "0", "0"},
            {"رحم الله من قرأ سورة الفاتحة", "رحم الله من قرأ سورة الفاتحة", "42", "1", "1"},
            {"عظّم الله أجورنا وأجوركم", "عظّم الله أجورنا وأجوركم", "42", "1", "1"},
            {"السلام عليك يا أبا عبد الله", "السلام عليك يا أبا عبد الله", "48", "1", "1"},
            {"الزمان: …", "الزمان: …", "42", "3", "0"},
            {"المكان: …", "المكان: …", "42", "3", "0"},
            {"للتواصل: …", "للتواصل: …", "34", "3", "0"},
            {"لا أراكم الله مكروهاً بعزيز", "لا أراكم الله مكروهاً بعزيز", "38", "3", "0"},
    };

    private void addLine() {
        String[] names = new String[PRESETS.length];
        for (int i = 0; i < names.length; i++) names[i] = PRESETS[i][0];
        Ui.choose(this, "إضافة سطر", names, -1, w -> {
            String[] pr = PRESETS[w];
            Poster.Line l = new Poster.Line(pr[1], Integer.parseInt(pr[2]), Integer.parseInt(pr[3]), "1".equals(pr[4]));
            po.lines.add(l);
            if (l.text.isEmpty() || l.text.equals("…") || l.text.endsWith("…")) { render(); editText(l); } else render();
        });
    }

    // ---------------------------------------------------------------- ضيف
    private View guestRow(int i) {
        Poster.Guest g = po.guests.get(i);
        LinearLayout c = Ui.hbox(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(Ui.softBg(this, 12));
        int p = Ui.dp(this, 8);
        c.setPadding(p, p, p, p);
        View th = g.photo.isEmpty() ? Ui.round(this, "👤") : thumb(g.photo);
        th.setOnClickListener(v -> { pendingGuest = i; pickImage(REQ_GUEST); });
        int s = Ui.dp(this, 54);
        c.addView(th, new LinearLayout.LayoutParams(s, s));
        LinearLayout tx = Ui.vbox(this);
        tx.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 6), 0);
        TextView role = Ui.text(this, g.role.isEmpty() ? "الصفة…" : g.role, 13, false, Ui.GOLD);
        role.setOnClickListener(v -> {
            String[] roles = {"يرتقي المنبر", "الخطيب", "الرادود", "القارئ", "قارئ القرآن", "الشاعر", "كتابة صفة أخرى…"};
            Ui.choose(this, "الصفة", roles, -1, w -> {
                if (w < roles.length - 1) { g.role = roles[w]; render(); }
                else Ui.input(this, "الصفة", g.role, false, x -> { g.role = x.trim(); render(); });
            });
        });
        TextView name = Ui.text(this, g.name.isEmpty() ? "الاسم…" : g.name, 16, true, Ui.INK);
        name.setOnClickListener(v -> Ui.input(this, "الاسم (مثل: الشيخ … / الملا …)", g.name, false, x -> { g.name = x.trim(); render(); }));
        tx.addView(role);
        tx.addView(name);
        c.addView(tx, Ui.weight(1));
        // الأزرار في سطر مستقل تحت الاسم حتى لا يضيق حقل الاسم
        LinearLayout outer = Ui.vbox(this);
        outer.setBackground(Ui.softBg(this, 12));
        c.setBackground(null);
        c.setPadding(0, 0, 0, 0);
        outer.setPadding(p, p, p, p);
        outer.addView(c, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout btns = Ui.hbox(this);
        btns.setPadding(0, Ui.dp(this, 8), 0, 0);
        btns.addView(Ui.button(this, g.photo.isEmpty() ? "🖼 إضافة صورة" : "🖼 تغيير الصورة", v -> { pendingGuest = i; pickImage(REQ_GUEST); }), Ui.weight(1));
        btns.addView(Ui.button(this, "✕ حذف", v -> Ui.confirm(this, "حذف «" + g.name + "»؟", () -> { Poster.deleteFile(g.photo); po.guests.remove(i); render(); })), Ui.weight(1));
        outer.addView(btns);
        c = outer;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        c.setLayoutParams(lp);
        return c;
    }

    private View thumb(String path) {
        ImageView iv = new ImageView(this);
        Bitmap b = Poster.photo(path);
        if (b != null) iv.setImageBitmap(b);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setClipToOutline(true);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(Ui.LINE);
        iv.setBackground(g);
        int s = Ui.dp(this, 54);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
        lp.setMargins(0, 0, Ui.dp(this, 8), 0);
        iv.setLayoutParams(lp);
        return iv;
    }

    // ---------------------------------------------------------------- الصور
    private void pickImage(int req) {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), req);
        } catch (Exception e) {
            Ui.info(this, "تعذّر فتح الصور", "لا يوجد تطبيق لاختيار الصور.");
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null || po == null) return;
        Uri u = data.getData();
        Toast.makeText(this, "جارٍ تجهيز الصورة…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                String path = Poster.importImage(this, u);
                runOnUiThread(() -> {
                    if (req == REQ_MAIN) { Poster.deleteFile(po.mainPhoto); po.mainPhoto = path; }
                    else if (pendingGuest >= 0 && pendingGuest < po.guests.size()) {
                        Poster.Guest g = po.guests.get(pendingGuest);
                        Poster.deleteFile(g.photo);
                        g.photo = path;
                    }
                    pendingGuest = -1;
                    render();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.info(this, "تعذّرت إضافة الصورة", String.valueOf(e.getMessage())));
            }
        }).start();
    }

    // ---------------------------------------------------------------- المشاركة والنسخ
    private void duplicate() {
        try {
            Poster c = Poster.fromJson(po.toJson());
            c.id = iq.jafari.mathana.core.Models.newId();
            c.tv = false;   // النسخة لا تظهر على الشاشة حتى تختار ذلك
            // الصور تُنسخ حتى لا يحذفها حذف الأصل
            c.mainPhoto = copyFile(c.mainPhoto);
            for (Poster.Guest g : c.guests) g.photo = copyFile(g.photo);
            Poster.save(this, c);
            Toast.makeText(this, "أُنشئت نسخة — عدّلها لتصميم آخر", Toast.LENGTH_SHORT).show();
            finish();
            open(this, c.id);
        } catch (Exception e) {
            Ui.info(this, "تعذّر النسخ", String.valueOf(e.getMessage()));
        }
    }

    private String copyFile(String path) {
        if (path == null || path.isEmpty() || !new File(path).exists()) return "";
        File dir = new File(getFilesDir(), "posters");
        File out = new File(dir, iq.jafari.mathana.core.Models.newId() + ".jpg");
        try (java.io.InputStream in = new java.io.FileInputStream(path); FileOutputStream o = new FileOutputStream(out)) {
            byte[] b = new byte[32768];
            int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            return out.getAbsolutePath();
        } catch (Exception e) { return ""; }
    }

    // ---------------------------------------------------------------- العرض على شاشة الجامع
    /** عرض البطاقة (دعوة المجلس أو النعي) على شاشة الجامع بشاشة كاملة لعدد من الأيام */
    private void tvDialog() {
        if (po.tv) {
            String when = "من " + Ui.gdate(java.time.LocalDate.ofEpochDay(po.tvStart)) + " لمدة " + (po.tvDays == 1 ? "يوم واحد" : po.tvDays == 2 ? "يومين" : MosqueTvActivity.ar(String.valueOf(po.tvDays)) + " أيام");
            new android.app.AlertDialog.Builder(this).setTitle("📺 معروضة على شاشة الجامع").setMessage(MosqueTvActivity.ar(when))
                    .setPositiveButton("تغيير الموعد", (d, w) -> pickTvDate())
                    .setNegativeButton("إيقاف العرض", (d, w) -> { po.tv = false; tvSaved("أُوقف عرض البطاقة على الشاشة."); })
                    .setNeutralButton("رجوع", null).show();
        } else pickTvDate();
    }

    private void pickTvDate() {
        java.time.LocalDate d0 = po.tv ? java.time.LocalDate.ofEpochDay(po.tvStart) : java.time.LocalDate.now();
        android.app.DatePickerDialog dp = new android.app.DatePickerDialog(this, (v, y, m, dd) -> {
            long start = java.time.LocalDate.of(y, m + 1, dd).toEpochDay();
            String[] items = new String[10];
            items[0] = "يوم واحد";
            items[1] = "يومان";
            for (int i = 2; i < items.length; i++) items[i] = MosqueTvActivity.ar(String.valueOf(i + 1)) + " أيام";
            new android.app.AlertDialog.Builder(this).setTitle("كم يوماً تبقى على الشاشة؟")
                    .setItems(items, (d, w) -> {
                        po.tv = true; po.tvStart = start; po.tvDays = w + 1;
                        tvSaved("ستظهر البطاقة على شاشة الجامع بصفحة كاملة ضمن التناوب، بأسطرها وأسماء القرّاء والرواديد.\n"
                                + "لا تُرسل الصور إلى الشاشة توفيراً للإنترنت، وتبقى في الصورة التي تشاركها.");
                    }).setNegativeButton("رجوع", null).show();
        }, d0.getYear(), d0.getMonthValue() - 1, d0.getDayOfMonth());
        dp.setTitle("من أي يوم تظهر على الشاشة؟");
        dp.show();
    }

    private void tvSaved(String msg) {
        Poster.save(this, po);
        render();
        android.content.Context app = getApplicationContext();
        boolean linked = Store.state(this).getLong("tvPubAt", 0) != 0;
        if (linked) new Thread(() -> TvLink.autoPublish(app)).start();
        else msg += "\n\nللشاشة اللاسلكية: اعرض الشاشة أول مرة من «جامعي» ← «عرض الشاشة».";
        Ui.info(this, "شاشة الجامع", msg);
    }

    private void share() {
        try {
            Poster.save(this, po);
            Bitmap b = po.render(this);
            shareBitmap(this, b, "poster.png", Poster.KINDS[po.kind]);
            b.recycle();
        } catch (Throwable e) {
            Ui.info(this, "تعذّرت المشاركة", String.valueOf(e.getMessage()));
        }
    }

    /** مشاركة صورة PNG من مجلد المشاركة المؤقت */
    static void shareBitmap(Activity a, Bitmap b, String name, String title) throws Exception {
        File dir = new File(a.getCacheDir(), "share");
        dir.mkdirs();
        File f = new File(dir, name);
        try (FileOutputStream out = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, out); }
        Uri u = ShareProvider.uriFor(f);
        Intent i = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri(name, u));
        a.startActivity(Intent.createChooser(i, "مشاركة " + title));
    }
}
