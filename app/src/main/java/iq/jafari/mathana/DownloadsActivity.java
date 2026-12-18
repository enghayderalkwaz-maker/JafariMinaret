package iq.jafari.mathana;

import android.widget.LinearLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Models.Program;

/** إدارة التنزيلات: المساحة المستعملة، وحذف الملفات، والتنزيل عبر Wi-Fi فقط */
public class DownloadsActivity extends BaseScreen {
    @Override String screenTitle() { return "إدارة التنزيلات"; }

    static long size(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long s = 0;
        File[] l = f.listFiles();
        if (l != null) for (File x : l) s += size(x);
        return s;
    }

    static String mb(long b) { return String.format(Locale.US, "%.1f م.ب", b / 1e6); }

    @Override void render() {
        Config c = Store.get(this);
        long audio = size(new File(getFilesDir(), "audio"));
        long tafsir = size(new File(getFilesDir(), "tafsir"));
        long cache = size(getCacheDir());
        LinearLayout s = Ui.card(this);
        s.addView(Ui.title(this, "المساحة المستعملة: " + mb(audio + tafsir + cache)));
        s.addView(Ui.text(this, "الأصوات: " + mb(audio) + " (" + c.library.size() + " ملفاً)\nالتفاسير: " + mb(tafsir) + "\nملفات مؤقتة: " + mb(cache), 14, false, Ui.INK));
        s.addView(Ui.toggle(this, "التنزيل عبر Wi-Fi فقط", Media.wifiOnly(this), on -> Store.state(this).edit().putBoolean("wifiOnly", on).apply()));
        LinearLayout r = Ui.hbox(this);
        r.addView(Ui.eq(this, Ui.button(this, "🧹 مسح المؤقتة", v -> { deleteTree(getCacheDir()); refresh(); })), Ui.eqLp(this, 50));
        r.addView(Ui.eq(this, Ui.button(this, "🗑 حذف التفاسير", v -> Ui.confirm(this, "حذف كل التفاسير المنزّلة؟ يمكن تنزيلها مرة أخرى.", () -> {
            deleteTree(new File(getFilesDir(), "tafsir")); refresh();
        }))), Ui.eqLp(this, 50));
        s.addView(r);
        box.addView(s);

        box.addView(Ui.title(this, "الملفات الصوتية (الأكبر أولاً)"));
        List<AudioItem> l = new ArrayList<>(c.library);
        l.sort((a, b) -> Long.compare(new File(b.file).length(), new File(a.file).length()));
        for (AudioItem a : l) {
            LinearLayout card = Ui.card(this);
            LinearLayout row = Ui.hbox(this);
            LinearLayout t = Ui.vbox(this);
            t.addView(Ui.text(this, a.title, 15, true, Ui.INK));
            boolean used = inUse(c, a.id);
            t.addView(Ui.text(this, AudioItem.CATEGORIES[a.category] + " · " + mb(new File(a.file).length()) + " · " + Ui.dur(a.durationMs)
                    + (used ? " · مستعمل في الأذان أو البرامج" : ""), 12, false, used ? Ui.GOLD : Ui.MUTED));
            row.addView(t, Ui.weight(1));
            row.addView(Ui.button(this, "حذف", v -> Ui.confirm(this, (used ? "هذا الملف مستعمل في الأذان أو البرامج، وسيتوقف تشغيله.\n" : "") + "حذف «" + a.title + "»؟", () -> {
                c.library.remove(a);
                try { new File(a.file).delete(); } catch (Exception ignored) { }
                Store.save(this);
                Scheduler.scheduleNext(this);
                refresh();
            })));
            card.addView(row);
            box.addView(card);
        }
        if (l.isEmpty()) box.addView(Ui.text(this, "لا توجد ملفات صوتية بعد.", 14, false, Ui.MUTED));
    }

    static boolean inUse(Config c, String id) {
        for (String x : c.adhanAudio) if (id.equals(x)) return true;
        for (Program p : c.programs) if (p.audio.contains(id)) return true;
        return false;
    }

    static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] l = f.listFiles();
        if (l != null) for (File x : l) { if (x.isDirectory()) deleteTree(x); x.delete(); }
    }
}
