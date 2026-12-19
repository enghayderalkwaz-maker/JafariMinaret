package iq.jafari.mathana;

import android.app.AlertDialog;
import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** إعلانات الجوامع: متابعة الجوامع برمزها، ونشر الإعلانات لمسؤول الجامع */
public class MosqueNewsActivity extends BaseScreen {
    private LinearLayout feed, mine;
    private boolean loading;

    @Override String screenTitle() { return "إعلانات الجوامع"; }

    @Override void render() {
        // ---- الجوامع التي أتابعها
        LinearLayout top = Ui.card(this);
        top.addView(Ui.text(this, "تابع جامعك ليصلك كل إعلان منه (فاتحة، مجلس، تغيير موعد…) كإشعار على هاتفك.", 14, false, Ui.INK));
        LinearLayout row = Ui.hbox(this);
        row.addView(Ui.primary(this, "متابعة جامع بالرمز", v -> askFollow()), Ui.weight(1));
        row.addView(Ui.button(this, "تحديث", v -> load()), Ui.weight(1));
        top.addView(row);
        top.addView(Ui.toggle(this, "إشعار عند وصول إعلان جديد", Notify.on(this, "n_mnews"), on -> {
            Store.state(this).edit().putBoolean("n_mnews", on).apply(); }));
        box.addView(top);
        feed = Ui.vbox(this);
        box.addView(feed);

        // ---- جامعي
        mine = Ui.card(this);
        box.addView(mine);
        renderMine();
        load();
    }

    // ---------------------------------------------------------------- المتابَعة
    private void askFollow() {
        Ui.input(this, "رمز الجامع (٦ أرقام، تجده عند مسؤول الجامع)", "", true, s -> {
            String code = s.replaceAll("[^0-9٠-٩]", "");
            StringBuilder b = new StringBuilder();
            for (char ch : code.toCharArray()) b.append(ch >= '٠' && ch <= '٩' ? (char) ('0' + (ch - '٠')) : ch);
            String cd = b.toString();
            if (cd.length() != 6) { Ui.info(this, "متابعة جامع", "الرمز ٦ أرقام."); return; }
            Context app = getApplicationContext();
            new Thread(() -> {
                String err = null; MosqueNews.Mosque m = null;
                try { m = MosqueNews.mosque(app, cd); if (m == null) err = "لا يوجد جامع بهذا الرمز."; }
                catch (Exception e) { err = "تعذّر الاتصال. تحقق من الإنترنت."; }
                String fe = err; MosqueNews.Mosque fm = m;
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    if (fe != null) { Ui.info(this, "متابعة جامع", fe); return; }
                    MosqueNews.follow(this, cd);
                    Ui.info(this, "متابعة جامع", "تتابع الآن: " + fm.name + (fm.city.isEmpty() ? "" : " — " + fm.city));
                    load();
                });
            }).start();
        });
    }

    private void load() {
        if (loading || feed == null) return;
        loading = true;
        feed.removeAllViews();
        List<String> codes = MosqueNews.followed(this);
        if (codes.isEmpty()) { loading = false; feed.addView(Ui.text(this, "لا تتابع أي جامع بعد.", 14, false, Ui.MUTED)); return; }
        feed.addView(Ui.text(this, "جارٍ التحميل…", 14, false, Ui.MUTED));
        Context app = getApplicationContext();
        new Thread(() -> {
            List<Object[]> blocks = new ArrayList<>();
            boolean failed = false;
            for (String code : codes) {
                try {
                    MosqueNews.Mosque m = MosqueNews.mosque(app, code);
                    blocks.add(new Object[]{code, m, MosqueNews.anns(app, code, 15)});
                    MosqueNews.markSeen(app, code);
                } catch (Exception e) { failed = true; blocks.add(new Object[]{code, null, null}); }
            }
            boolean ff = failed;
            runOnUiThread(() -> { loading = false; if (!isFinishing()) showFeed(blocks, ff); });
        }).start();
    }

    @SuppressWarnings("unchecked")
    private void showFeed(List<Object[]> blocks, boolean failed) {
        feed.removeAllViews();
        if (failed) feed.addView(Ui.text(this, "تعذّر تحميل بعض الإعلانات. تحقق من الإنترنت.", 13, false, Ui.RED));
        for (Object[] bl : blocks) {
            String code = (String) bl[0];
            MosqueNews.Mosque m = (MosqueNews.Mosque) bl[1];
            List<MosqueNews.Ann> l = (List<MosqueNews.Ann>) bl[2];
            LinearLayout c = Ui.card(this);
            String name = m != null ? m.name + (m.city.isEmpty() ? "" : " — " + m.city) : MosqueNews.cachedName(this, code);
            TextView h = Ui.text(this, "🕌 " + name, 16, true, Ui.GREEN);
            h.setOnLongClickListener(v -> { Ui.confirm(this, "إلغاء متابعة " + name + "؟", () -> { MosqueNews.unfollow(this, code); load(); }); return true; });
            c.addView(h);
            c.addView(Ui.text(this, "الرمز " + MosqueTvActivity.ar(code) + " · اضغط مطوّلاً على اسم الجامع لإلغاء المتابعة", 11, false, Ui.MUTED));
            if (l == null) { /* فشل */ }
            else if (l.isEmpty()) c.addView(Ui.text(this, "لا توجد إعلانات.", 14, false, Ui.MUTED));
            else for (MosqueNews.Ann a : l) c.addView(annView(a, false));
            feed.addView(c);
        }
    }

    private LinearLayout annView(MosqueNews.Ann a, boolean own) {
        LinearLayout v = Ui.vbox(this);
        v.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        v.addView(Ui.text(this, a.txt, 15, false, Ui.INK));
        v.addView(Ui.text(this, Ui.dur(Math.max(0, System.currentTimeMillis() - a.t)) + " مضت", 11, false, Ui.MUTED));
        v.setOnClickListener(x -> {
            String[] items = own ? new String[]{"حذف الإعلان"} : new String[]{"إبلاغ عن إعلان غير لائق"};
            new AlertDialog.Builder(this).setItems(items, (d, w) -> {
                Context app = getApplicationContext();
                if (own) Ui.confirm(this, "حذف هذا الإعلان؟", () -> new Thread(() -> {
                    boolean ok; try { ok = MosqueNews.deleteOwn(app, a.id); } catch (Exception e) { ok = false; }
                    boolean fok = ok;
                    runOnUiThread(() -> { if (!fok) Ui.info(this, "الإعلانات", "تعذّر الحذف."); renderMine(); });
                }).start());
                else report(a);
            }).show();
        });
        return v;
    }

    private void report(MosqueNews.Ann a) {
        String target = "a" + a.code + "_" + a.id;
        if (GlobalKhatmaActivity.reported(this, target)) { Ui.info(this, "إبلاغ", "سبق أن أبلغت عن هذا الإعلان. شكراً لك."); return; }
        Ui.confirm(this, "الإبلاغ عن هذا الإعلان لأنه غير لائق؟ سيراجعه مشرف التطبيق.", () -> {
            Context app = getApplicationContext();
            new Thread(() -> {
                boolean ok; try { ok = GlobalKhatmaActivity.report(app, target); } catch (Exception e) { ok = false; }
                boolean fok = ok;
                runOnUiThread(() -> Ui.info(this, "إبلاغ", fok ? "وصل البلاغ، جزاك الله خيراً." : "تعذّر الإرسال. تحقق من الإنترنت."));
            }).start();
        });
    }

    // ---------------------------------------------------------------- جامعي (مسؤول الجامع)
    private void renderMine() {
        mine.removeAllViews();
        mine.addView(Ui.text(this, "لمسؤول الجامع", 16, true, Ui.GREEN));
        String code = MosqueNews.myCode(this);
        if (code.isEmpty()) {
            mine.addView(Ui.text(this, "سجّل جامعك لتحصل على رمز تعطيه للمصلين، ثم انشر إعلاناتك فتصلهم إشعاراً.", 14, false, Ui.INK));
            mine.addView(Ui.primary(this, "تسجيل جامعي", v -> askRegister()));
            return;
        }
        String name = MosqueNews.cachedName(this, code);
        mine.addView(Ui.text(this, name + " — الرمز: " + MosqueTvActivity.ar(code), 16, true, Ui.INK));
        LinearLayout r = Ui.hbox(this);
        r.addView(Ui.primary(this, "نشر إعلان", v -> askPublish()), Ui.weight(1));
        r.addView(Ui.button(this, "مشاركة الرمز", v -> MosqueReport.sendWhatsApp(this,
                "📢 تابعوا إعلانات " + name + " على تطبيق «المئذنة الجعفرية»:\nإعلانات الجوامع ← متابعة جامع بالرمز ← " + code
                        + "\nhttps://play.google.com/store/apps/details?id=iq.jafari.mathana")), Ui.weight(1));
        mine.addView(r);
        mine.addView(Ui.text(this, "هذا الجامع مرتبط بهذا الهاتف. إذا غيّرت الهاتف راسل مطوّر التطبيق لنقله.", 12, false, Ui.MUTED));
        LinearLayout list = Ui.vbox(this);
        mine.addView(list);
        Context app = getApplicationContext();
        new Thread(() -> {
            List<MosqueNews.Ann> l;
            try { MosqueNews.mosque(app, code); l = MosqueNews.anns(app, code, 20); } catch (Exception e) { l = null; }
            List<MosqueNews.Ann> fl = l;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                list.removeAllViews();
                if (fl == null) list.addView(Ui.text(this, "تعذّر التحميل.", 13, false, Ui.RED));
                else if (fl.isEmpty()) list.addView(Ui.text(this, "لم تنشر إعلانات بعد.", 13, false, Ui.MUTED));
                else {
                    list.addView(Ui.text(this, "إعلاناتك (اضغط على الإعلان لحذفه):", 13, true, Ui.MUTED));
                    for (MosqueNews.Ann a : fl) list.addView(annView(a, true));
                }
            });
        }).start();
    }

    private void askRegister() {
        String def = MosqueTvActivity.mosqueName(this);
        Ui.input(this, "اسم الجامع", def, false, n -> {
            String name = GlobalKhatmaActivity.clean(n, 60);
            if (name.length() < 2) return;
            String city = GlobalKhatmaActivity.clean(Store.get(this).city, 40);
            Context app = getApplicationContext();
            AlertDialog wait = new AlertDialog.Builder(this).setMessage("جارٍ التسجيل…").setCancelable(false).show();
            new Thread(() -> {
                String code = null, err = null;
                try { code = MosqueNews.register(app, name, city); }
                catch (Exception e) { err = "noconfig".equals(e.getMessage()) ? "الخدمة غير مهيأة بعد." : "تعذّر التسجيل. تحقق من الإنترنت وحاول مرة أخرى."; }
                String fc = code, fe = err;
                runOnUiThread(() -> {
                    try { wait.dismiss(); } catch (Exception ignored) { }
                    if (isFinishing()) return;
                    if (fe != null) Ui.info(this, "تسجيل الجامع", fe);
                    else { Ui.info(this, "تسجيل الجامع", "تم التسجيل. رمز جامعك: " + MosqueTvActivity.ar(fc) + "\nأعطه للمصلين ليتابعوا إعلاناتك."); refresh(); }
                });
            }).start();
        });
    }

    private void askPublish() {
        EditText e = new EditText(this);
        e.setHint("نص الإعلان (مثال: مجلس فاتحة المرحوم … بعد صلاة المغرب)");
        e.setMinLines(3);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        LinearLayout f = Ui.vbox(this);
        int p = Ui.dp(this, 20);
        f.setPadding(p, Ui.dp(this, 8), p, 0);
        f.addView(e);
        new AlertDialog.Builder(this).setTitle("نشر إعلان لمتابعي الجامع").setView(f)
                .setPositiveButton("نشر", (d, w) -> {
                    String t = e.getText().toString().trim().replaceAll("\\n{3,}", "\n\n");
                    if (t.length() < 2) return;
                    String txt = t.length() > 500 ? t.substring(0, 500) : t;
                    Context app = getApplicationContext();
                    new Thread(() -> {
                        boolean ok; try { ok = MosqueNews.publish(app, txt); } catch (Exception ex) { ok = false; }
                        boolean fok = ok;
                        runOnUiThread(() -> { if (isFinishing()) return; Ui.info(this, "الإعلانات", fok ? "نُشر الإعلان، وسيصل المتابعين خلال ساعة تقريباً." : "تعذّر النشر. تحقق من الإنترنت."); renderMine(); });
                    }).start();
                }).setNegativeButton("إلغاء", null).show();
    }
}
