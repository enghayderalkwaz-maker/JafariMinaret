package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * طريقة استخدام التطبيق: مصلٍّ أو مسؤول جامع.
 * لا تمنع أي ميزة: الأذان والبرنامج على الهاتف متاحان للجميع، والفرق في ترتيب الواجهة فقط —
 * فالمسؤول تظهر له في «جامعي» أدوات إدارة الجامع (الشاشة، النعي، الدعوات، الإعلانات، الختمة).
 */
final class Role {
    private Role() { }

    private static final String K = "role";

    /** هل اختار المستخدم طريقته صراحةً؟ */
    static boolean chosen(Context c) { return !Store.state(c).getString(K, "").isEmpty(); }

    /** مسؤول جامع؟ للمستخدم القديم الذي لم يُسأل: من سجّل جامعاً أو أنشأ برامج للمئذنة */
    static boolean manager(Context c) {
        String r = Store.state(c).getString(K, "");
        if (!r.isEmpty()) return "m".equals(r);
        try {
            return !MosqueNews.myCode(c).isEmpty() || !Store.get(c).programs.isEmpty();
        } catch (Exception e) { return false; }
    }

    static void set(Context c, boolean manager) { Store.state(c).edit().putString(K, manager ? "m" : "w").apply(); }

    static String label(Context c) { return manager(c) ? "مسؤول جامع" : "مصلٍّ"; }

    /** سؤال واحد: كيف ستستخدم التطبيق؟ بطاقتان كبيرتان */
    static void ask(Activity a, boolean cancelable, Runnable then) {
        LinearLayout box = Ui.vbox(a);
        int p = Ui.dp(a, 18);
        box.setPadding(p, Ui.dp(a, 6), p, p);
        TextView q = Ui.text(a, "كيف ستستخدم التطبيق؟", 22, true, Ui.INK);
        q.setPadding(0, 0, 0, Ui.dp(a, 12));
        box.addView(q);
        final AlertDialog[] dlg = new AlertDialog[1];
        box.addView(card(a, "🤲", "مصلٍّ", "المواقيت والأذان على هاتفي، والقرآن الكريم والأدعية والزيارات، والقبلة، ومتابعة جامعي.",
                !manager(a), () -> { set(a, false); dlg[0].dismiss(); if (then != null) then.run(); }));
        box.addView(card(a, "🕌", "مسؤول جامع", "كل ما سبق، إضافة إلى تشغيل المئذنة بالمكبّر، وشاشة الجامع، ونشر النعي والدعوات والإعلانات.",
                manager(a), () -> { set(a, true); dlg[0].dismiss(); if (then != null) then.run(); }));
        TextView hint = Ui.text(a, "يمكنك تغيير اختيارك في أي وقت من «الضبط». لا يُخفى عنك أي قسم، وإنما يتغيّر ترتيب الواجهة.", 13, false, Ui.MUTED);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, Ui.dp(a, 6), 0, 0);
        box.addView(hint);
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(box);
        dlg[0] = new AlertDialog.Builder(a).setTitle("أهلاً بك في المئذنة الجعفرية").setView(sv).setCancelable(cancelable).create();
        dlg[0].show();
    }

    private static LinearLayout card(Activity a, String icon, String title, String body, boolean on, Runnable click) {
        LinearLayout c = Ui.vbox(a);
        int p = Ui.dp(a, 16);
        c.setPadding(p, p, p, p);
        c.setBackground(HomeUi.rounded(a, on ? Color.parseColor(Ui.night ? "#1F3A2C" : "#E6F0EA") : Ui.CARD, 20));
        TextView i = Ui.text(a, icon, 32, false, Ui.INK);
        c.addView(i);
        c.addView(Ui.text(a, title, 21, true, Ui.GREEN));
        TextView b = Ui.text(a, body, 15, false, Ui.INK);
        b.setLineSpacing(0, 1.25f);
        c.addView(b);
        c.setClickable(true);
        c.setFocusable(true);
        c.setOnClickListener(v -> click.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, Ui.dp(a, 12));
        c.setLayoutParams(lp);
        c.setElevation(Ui.dp(a, 2));
        return c;
    }
}
