package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.Consumer;

import iq.jafari.mathana.core.Models.AudioItem;

/**
 * شاشة شفافة لإضافة ملف صوتي من ذاكرة الهاتف (مؤذن، دعاء، زيارة، قرآن…)
 * من أي مكان في التطبيق: تفتح منتقي الملفات، تنسخ الملف إلى مكتبة التطبيق،
 * تطلب الاسم والفئة، ثم تُعيد الملف إلى الشاشة التي طلبته.
 */
public class ImportAudioActivity extends Activity {
    private static final int REQ = 7401;
    private static Consumer<AudioItem> pending;

    /** فتح منتقي الملفات؛ cat = الفئة المقترحة (−1 = اسأل المستخدم) */
    static void start(Context c, int cat, Consumer<AudioItem> done) {
        pending = done;
        c.startActivity(new Intent(c, ImportAudioActivity.class).putExtra("cat", cat)
                .addFlags(c instanceof Activity ? 0 : Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        if (b != null) return; // بعد تدوير الشاشة ننتظر نتيجة المنتقي فقط
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("audio/*"), REQ);
        } catch (Exception e) {
            Ui.info(this, "تعذّر فتح الملفات", "لا يوجد تطبيق ملفات على الهاتف لاختيار الملف الصوتي.");
            finishSoon();
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ) return;
        if (res != RESULT_OK || data == null || data.getData() == null) { finish(); return; }
        Uri uri = data.getData();
        TextView msg = Ui.text(this, "جاري نسخ الملف إلى التطبيق…", 15, false, Ui.INK);
        int p = Ui.dp(this, 20);
        msg.setPadding(p, p, p, p);
        AlertDialog wait = new AlertDialog.Builder(this).setView(msg).setCancelable(false).show();
        new Thread(() -> {
            try {
                AudioItem a = MainActivity.importUriStatic(this, uri, Math.max(0, getIntent().getIntExtra("cat", 0)));
                runOnUiThread(() -> { wait.dismiss(); askDetails(a); });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    wait.dismiss();
                    new AlertDialog.Builder(this).setTitle("تعذّر الاستيراد").setMessage(String.valueOf(e.getMessage()))
                            .setPositiveButton("حسناً", null).setOnDismissListener(d -> finish()).show();
                });
            }
        }).start();
    }

    /** الاسم والفئة قبل الحفظ */
    private void askDetails(AudioItem a) {
        LinearLayout f = Ui.vbox(this);
        int p = Ui.dp(this, 20);
        f.setPadding(p, Ui.dp(this, 8), p, 0);
        f.addView(Ui.text(this, "الاسم الذي يظهر في القوائم:", 13, false, Ui.MUTED));
        EditText name = new EditText(this);
        name.setText(a.title);
        name.setSelectAllOnFocus(true);
        f.addView(name);
        int[] cat = {a.category};
        TextView catRow = Ui.text(this, "", 15, true, Ui.GREEN);
        catRow.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 6));
        Runnable showCat = () -> catRow.setText("الفئة: " + AudioItem.CATEGORIES[cat[0]] + "  (اضغط للتغيير)");
        showCat.run();
        catRow.setOnClickListener(v -> Ui.choose(this, "الفئة", AudioItem.CATEGORIES, cat[0], w -> { cat[0] = w; showCat.run(); }));
        f.addView(catRow);
        f.addView(Ui.text(this, "المدة: " + Ui.dur(a.durationMs), 13, false, Ui.MUTED));
        boolean[] saved = {false};
        new AlertDialog.Builder(this).setTitle("إضافة ملف صوتي").setView(f)
                .setPositiveButton("حفظ", (d, w) -> {
                    String t = name.getText().toString().trim();
                    if (!t.isEmpty()) a.title = t;
                    a.category = cat[0];
                    Store.get(this).library.add(a);
                    Store.save(this);
                    saved[0] = true;
                    Consumer<AudioItem> cb = pending;
                    pending = null;
                    if (cb != null) cb.accept(a);
                    android.widget.Toast.makeText(this, "أُضيف «" + a.title + "» إلى المكتبة", android.widget.Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("إلغاء", (d, w) -> new java.io.File(a.file).delete())
                .setOnDismissListener(d -> { if (!saved[0]) new java.io.File(a.file).delete(); finish(); })
                .show();
    }

    private void finishSoon() { getWindow().getDecorView().postDelayed(this::finish, 2500); }
}
