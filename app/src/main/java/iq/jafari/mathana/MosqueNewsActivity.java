package iq.jafari.mathana;

import android.app.AlertDialog;
import android.graphics.Color;
import android.view.View;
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
        row.addView(Ui.primary(this, "متابعة جامع برقمه", v -> askFollow()), Ui.weight(1));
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
        Ui.input(this, "رقم الجامع (٦ أرقام، تجده عند مسؤول الجامع)", "", true, s -> {
            String code = s.replaceAll("[^0-9٠-٩]", "");
            StringBuilder b = new StringBuilder();
            for (char ch : code.toCharArray()) b.append(ch >= '٠' && ch <= '٩' ? (char) ('0' + (ch - '٠')) : ch);
            String cd = b.toString();
            if (cd.length() != 6) { Ui.info(this, "متابعة جامع", "رقم الجامع ٦ خانات."); return; }
            Context app = getApplicationContext();
            new Thread(() -> {
                String err = null; MosqueNews.Mosque m = null;
                try { m = MosqueNews.mosque(app, cd); if (m == null) err = "لا يوجد جامع بهذا الرقم."; }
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
        List<String> codes = new ArrayList<>(MosqueNews.followed(this));
        // جامع المسؤول تظهر إعلاناته مرة واحدة في قسم «لمسؤول الجامع» لا في المتابَعات
        codes.remove(MosqueNews.myCode(this));
        if (codes.isEmpty()) {
            loading = false;
            feed.addView(Ui.text(this, MosqueNews.myCode(this).isEmpty() ? "لا تتابع أي جامع بعد."
                    : "لا تتابع جوامع أخرى. إعلانات جامعك في قسم «لمسؤول الجامع» أدناه.", 14, false, Ui.MUTED));
            return;
        }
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
            c.addView(Ui.text(this, "رقم الجامع " + MosqueTvActivity.ar(code) + " · اضغط مطوّلاً على اسم الجامع لإلغاء المتابعة", 11, false, Ui.MUTED));
            if (l == null) { /* فشل */ }
            else if (l.isEmpty()) c.addView(Ui.text(this, "لا توجد إعلانات.", 14, false, Ui.MUTED));
            else for (MosqueNews.Ann a : l) c.addView(annView(a, code.equals(MosqueNews.myCode(this))));
            feed.addView(c);
        }
    }

    /** «قبل ٥ دقائق»، «قبل ساعتين»، «أمس»، «قبل ٣ أيام»… */
    static String ago(long t) {
        long m = Math.max(0, System.currentTimeMillis() - t) / 60_000L;
        if (m < 1) return "الآن";
        if (m < 60) return "قبل " + count(m, "دقيقة", "دقيقتين", "دقائق");
        long h = m / 60;
        if (h < 24) return "قبل " + count(h, "ساعة", "ساعتين", "ساعات");
        long d = h / 24;
        if (d == 1) return "أمس";
        if (d < 30) return "قبل " + count(d, "يوم", "يومين", "أيام");
        long mo = d / 30;
        if (mo < 12) return "قبل " + count(mo, "شهر", "شهرين", "أشهر");
        return "قبل " + count(mo / 12, "سنة", "سنتين", "سنوات");
    }

    private static String count(long n, String one, String two, String few) {
        if (n == 1) return one;
        if (n == 2) return two;
        return MosqueTvActivity.ar(String.valueOf(n)) + " " + (n <= 10 ? few : one);
    }

    private LinearLayout annView(MosqueNews.Ann a, boolean own) {
        LinearLayout v = Ui.vbox(this);
        v.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        v.addView(Ui.text(this, a.txt, 15, false, Ui.INK));
        v.addView(Ui.text(this, ago(a.t), 11, false, Ui.MUTED));
        v.addView(reactionsRow(a, own));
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

    /** أزرار الرد الثابتة مع عددها؛ مسؤول الجامع يرى العدد فقط */
    private View reactionsRow(MosqueNews.Ann a, boolean own) {
        if (own) {
            // مسؤول الجامع لا تظهر له أزرار الرد، بل الردود التي وصلت فعلاً وعدد كل منها
            String sm = MosqueNews.summary(a);
            TextView t = Ui.text(this, sm.isEmpty() ? "لم تصل ردود من المصلين بعد" : "ردود المصلين:  " + sm,
                    13, !sm.isEmpty(), sm.isEmpty() ? Ui.MUTED : Ui.GREEN);
            t.setPadding(0, Ui.dp(this, 6), 0, 0);
            return t;
        }
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = Ui.hbox(this);
        hs.addView(row);
        for (int i = 0; i < MosqueNews.REACTIONS.length; i++) {
            int fi = i;
            TextView b = Ui.text(this, MosqueNews.REACTIONS[i] + (a.rc[i] > 0 ? "  " + MosqueTvActivity.ar(String.valueOf(a.rc[i])) : ""), 13, a.mine[i], a.mine[i] ? Color.WHITE : Ui.GREEN);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setCornerRadius(Ui.dp(this, 16));
            g.setColor(a.mine[i] ? Ui.GREEN : Color.TRANSPARENT);
            g.setStroke(Ui.dp(this, 1), Ui.GREEN);
            b.setBackground(g);
            int p = Ui.dp(this, 10);
            b.setPadding(p, Ui.dp(this, 5), p, Ui.dp(this, 5));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(Ui.dp(this, 3), Ui.dp(this, 6), Ui.dp(this, 3), 0);
            row.addView(b, lp);
            b.setOnClickListener(x -> {
                boolean on = !a.mine[fi];
                Runnable paint = () -> {
                    b.setText(MosqueNews.REACTIONS[fi] + (a.rc[fi] > 0 ? "  " + MosqueTvActivity.ar(String.valueOf(a.rc[fi])) : ""));
                    b.setTextColor(a.mine[fi] ? Color.WHITE : Ui.GREEN);
                    g.setColor(a.mine[fi] ? Ui.GREEN : Color.TRANSPARENT);
                };
                a.mine[fi] = on;
                a.rc[fi] = Math.max(0, a.rc[fi] + (on ? 1 : -1));
                paint.run();
                Context app = getApplicationContext();
                new Thread(() -> {
                    boolean ok;
                    try { ok = MosqueNews.react(app, a, fi, on); } catch (Exception e) { ok = false; }
                    if (!ok) runOnUiThread(() -> {
                        // لم يصل الرد: نُرجع الزر كما كان ونخبر المستخدم
                        a.mine[fi] = !on;
                        a.rc[fi] = Math.max(0, a.rc[fi] + (on ? -1 : 1));
                        paint.run();
                        android.widget.Toast.makeText(this, "تعذّر إرسال الرد. تحقق من الإنترنت.", android.widget.Toast.LENGTH_SHORT).show();
                    });
                }).start();
            });
        }
        return hs;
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
            mine.addView(Ui.text(this, "سجّل جامعك لتحصل على رقم تعطيه للمصلين، ثم انشر إعلاناتك فتصلهم إشعاراً.", 14, false, Ui.INK));
            mine.addView(Ui.primary(this, "تسجيل جامعي", v -> askRegister()));
            mine.addView(Ui.button(this, "عندي جامع مسجّل: نقله إلى هذا الهاتف", v -> askRecover()));
            return;
        }
        String name = MosqueNews.cachedName(this, code);
        mine.addView(Ui.text(this, name + " — الرقم: " + MosqueTvActivity.ar(code), 16, true, Ui.INK));
        LinearLayout r = Ui.hbox(this);
        r.addView(Ui.primary(this, "نشر إعلان", v -> askPublish()), Ui.weight(1));
        r.addView(Ui.button(this, "مشاركة الرقم", v -> MosqueReport.sendWhatsApp(this,
                "📢 تابعوا إعلانات " + name + " على تطبيق «المئذنة الجعفرية»:\nإعلانات الجوامع ← متابعة جامع برقمه ← " + code
                        + "\nhttps://play.google.com/store/apps/details?id=iq.jafari.mathana")), Ui.weight(1));
        mine.addView(r);
        String rk = MosqueNews.recoveryKey(this);
        LinearLayout keyBox = Ui.card(this);
        if (!rk.isEmpty()) {
            keyBox.addView(Ui.text(this, "🔑 رمز الاسترجاع: " + MosqueNews.pretty(rk), 16, true, Ui.RED));
            keyBox.addView(Ui.text(this, "احفظه في مكان آمن ولا تعطه لأحد. إذا غيّرت هاتفك، تنقل به جامعك إلى الهاتف الجديد من «نقله إلى هذا الهاتف».", 12, false, Ui.MUTED));
            keyBox.addView(Ui.button(this, "حفظ الرقم في رسالة لنفسي", v -> {
                try {
                    android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_TEXT, "رقم " + name + " في تطبيق المئذنة الجعفرية: " + code
                                    + "\nرمز الاسترجاع (سري): " + MosqueNews.pretty(rk));
                    startActivity(android.content.Intent.createChooser(i, "حفظ رمز الاسترجاع"));
                } catch (Exception ignored) { }
            }));
        } else {
            keyBox.addView(Ui.text(this, "لم يُنشأ رمز استرجاع لجامعك بعد. أنشئه لتتمكن من نقل الجامع إذا غيّرت هاتفك.", 13, false, Ui.INK));
            keyBox.addView(Ui.primary(this, "إنشاء رمز الاسترجاع", v -> {
                Context app = getApplicationContext();
                new Thread(() -> {
                    String err = null;
                    try { MosqueNews.makeRecoveryKey(app); }
                    catch (Exception e) { err = "exists".equals(e.getMessage()) ? "يوجد رمز استرجاع لهذا الجامع مسبقاً. إذا فقدته راسل مطوّر التطبيق." : "تعذّر الإنشاء. تحقق من الإنترنت."; }
                    String fe = err;
                    runOnUiThread(() -> { if (isFinishing()) return; if (fe != null) Ui.info(this, "رمز الاسترجاع", fe); renderMine(); });
                }).start();
            }));
        }
        mine.addView(keyBox);
        // بيانات الجامع الخاصة (المسؤول والعنوان): تظهر للمشرفين فقط، وإلزامية قبل النشر والتوثيق
        if (!MosqueInfo.cachedOk(this, code)) {
            mine.addView(Ui.text(this, "⚠ أكمل بيانات الجامع: اسم المسؤول والعنوان (لا يراها إلا المشرفون).", 13, true, Ui.RED));
            mine.addView(Ui.button(this, "إكمال بيانات الجامع", v -> MosqueInfo.ensure(this, this::refresh)));
        } else {
            mine.addView(Ui.button(this, "تعديل بيانات الجامع (المسؤول والعنوان)", v -> {
                Context app = getApplicationContext();
                new Thread(() -> {
                    MosqueInfo.Info i = MosqueInfo.fetch(app, code, null);
                    runOnUiThread(() -> { if (!isFinishing()) MosqueInfo.form(this, code, i, null); });
                }).start();
            }));
        }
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
        LinearLayout form = Ui.vbox(this);
        int p = Ui.dp(this, 20);
        form.setPadding(p, Ui.dp(this, 8), p, 0);
        EditText en = MosqueInfo.field(this, "اسم الجامع", def);
        EditText ea = MosqueInfo.field(this, "عنوان الجامع (المحافظة، المدينة، المنطقة)", "");
        EditText em = MosqueInfo.field(this, "اسم مسؤول الجامع الكامل", "");
        form.addView(en);
        form.addView(ea);
        form.addView(em);
        form.addView(Ui.text(this, "🔒 العنوان واسم المسؤول إلزاميان. هذه البيانات لا يطّلع عليها أحد غير مشرفي التطبيق، فلا تظهر للمصلّين ولا على الشاشة، وهي لإثبات معلومات التسجيل فقط.", 12, false, Ui.MUTED));
        AlertDialog dlg = new AlertDialog.Builder(this).setTitle("تسجيل الجامع").setView(form)
                .setPositiveButton("تسجيل", null).setNegativeButton("إلغاء", null).create();
        dlg.setOnShowListener(x -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = GlobalKhatmaActivity.clean(en.getText().toString(), 60);
            String adr = MosqueInfo.clean(ea.getText().toString(), 120), mgr = MosqueInfo.clean(em.getText().toString(), 60);
            if (name.length() < 2) { Ui.info(this, "تسجيل الجامع", "اكتب اسم الجامع."); return; }
            String bad = MosqueInfo.check(mgr, adr);
            if (bad != null) { Ui.info(this, "تسجيل الجامع", bad); return; }
            dlg.dismiss();
            register(name, adr, mgr);
        }));
        dlg.show();
    }

    private void register(String name, String adr, String mgr) {
        {
            String city = GlobalKhatmaActivity.clean(Store.get(this).city, 40);
            Context app = getApplicationContext();
            AlertDialog wait = new AlertDialog.Builder(this).setMessage("جارٍ التسجيل…").setCancelable(false).show();
            new Thread(() -> {
                String code = null, err = null;
                try { code = MosqueNews.register(app, name, city); MosqueInfo.save(app, code, mgr, adr); }
                catch (Exception e) { err = "noconfig".equals(e.getMessage()) ? "الخدمة غير مهيأة بعد." : "تعذّر التسجيل. تحقق من الإنترنت وحاول مرة أخرى."; }
                String fc = code, fe = err;
                runOnUiThread(() -> {
                    try { wait.dismiss(); } catch (Exception ignored) { }
                    if (isFinishing()) return;
                    if (fe != null) Ui.info(this, "تسجيل الجامع", fe);
                    else {
                        refresh();
                        new AlertDialog.Builder(this).setTitle("تسجيل الجامع")
                                .setMessage("تم التسجيل. رقم جامعك: " + MosqueTvActivity.ar(fc) + "\nأعطه للمصلين ليتابعوا إعلاناتك.\n\n"
                                        + "الخطوة الأخيرة: وثّق رقم هاتفك مسؤولاً عن الجامع برسالة واتساب واحدة، حتى تستطيع نشر الإعلانات والمشاركة في سباق الخير.")
                                .setPositiveButton("توثيق الآن", (d, w) -> startActivity(new android.content.Intent(this, VerifyActivity.class)))
                                .setNegativeButton("لاحقاً", null).show();
                    }
                });
            }).start();
        }
    }

    private void askRecover() {
        EditText c1 = new EditText(this);
        c1.setHint("رقم الجامع (٦ أرقام)");
        c1.setInputType(InputType.TYPE_CLASS_NUMBER);
        c1.setSingleLine(true);
        EditText c2 = new EditText(this);
        c2.setHint("رمز الاسترجاع (١٠ أحرف)");
        c2.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        c2.setSingleLine(true);
        LinearLayout f = Ui.vbox(this);
        int p = Ui.dp(this, 20);
        f.setPadding(p, Ui.dp(this, 8), p, 0);
        f.addView(c1);
        f.addView(c2);
        new AlertDialog.Builder(this).setTitle("نقل جامعي إلى هذا الهاتف").setView(f)
                .setMessage("بعد النقل لا يستطيع الهاتف القديم النشر باسم الجامع.")
                .setPositiveButton("نقل", (d, w) -> {
                    StringBuilder b = new StringBuilder();
                    for (char ch : c1.getText().toString().toCharArray())
                        if (ch >= '٠' && ch <= '٩') b.append((char) ('0' + (ch - '٠'))); else if (ch >= '0' && ch <= '9') b.append(ch);
                    String code = b.toString(), key = c2.getText().toString();
                    AlertDialog wait = new AlertDialog.Builder(this).setMessage("جارٍ النقل…").setCancelable(false).show();
                    Context app = getApplicationContext();
                    new Thread(() -> {
                        String err = MosqueNews.recover(app, code, key);
                        runOnUiThread(() -> {
                            try { wait.dismiss(); } catch (Exception ignored) { }
                            if (isFinishing()) return;
                            if (err != null) Ui.info(this, "نقل الجامع", err);
                            else { Ui.info(this, "نقل الجامع", "تم. صار جامعك مرتبطاً بهذا الهاتف، وتستطيع النشر منه."); refresh(); }
                        });
                    }).start();
                }).setNegativeButton("إلغاء", null).show();
    }

    private void askPublish() {
        Verify.gate(this, this::askPublishNow);   // رقم المسؤول موثّق أولاً
    }

    private void askPublishNow() {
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
                        runOnUiThread(() -> { if (isFinishing()) return; Ui.info(this, "الإعلانات", fok ? "نُشر الإعلان، وسيصل المتابعين خلال ربع ساعة تقريباً." : "تعذّر النشر. تحقق من الإنترنت."); renderMine(); });
                    }).start();
                }).setNegativeButton("إلغاء", null).show();
    }
}
