package iq.jafari.mathana;

import android.content.Intent;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;

/** الأجزاء والأحزاب: قراءة النص من بداية الجزء، وتنزيل صوته بالقارئ المختار، وتشغيله أو حذفه */
public class QuranPartsActivity extends BaseScreen {
    private char kind = QuranParts.JUZ;

    @Override String screenTitle() { return "الأجزاء والأحزاب"; }

    @Override void render() {
        Config c = Store.get(this);
        int rec = QuranTools.reciter(this);
        String folder = QuranTools.RECITERS[rec][0];

        LinearLayout head = Ui.card(this);
        LinearLayout tabs = Ui.hbox(this);
        tabs.addView(kind == QuranParts.JUZ ? Ui.primary(this, "الأجزاء (٣٠)", v -> {}) : Ui.button(this, "الأجزاء (٣٠)", v -> { kind = QuranParts.JUZ; refresh(); }), Ui.weight(1));
        tabs.addView(kind == QuranParts.HIZB ? Ui.primary(this, "الأحزاب (٦٠)", v -> {}) : Ui.button(this, "الأحزاب (٦٠)", v -> { kind = QuranParts.HIZB; refresh(); }), Ui.weight(1));
        head.addView(tabs);
        String[] names = new String[QuranTools.RECITERS.length];
        for (int i = 0; i < names.length; i++) names[i] = QuranTools.RECITERS[i][1];
        head.addView(Ui.row(this, "القارئ", names[rec], v -> Ui.choose(this, "اختر القارئ", names, rec, w -> { QuranTools.setReciter(this, w); refresh(); })));
        int n = QuranParts.count(kind), have = 0;
        List<Integer> missing = new ArrayList<>();
        for (int i = 1; i <= n; i++) { if (QuranParts.audioFor(c, folder, kind, i) != null) have++; else missing.add(i); }
        head.addView(Ui.text(this, "المنزَّل بصوت هذا القارئ: " + have + " من " + n
                + " · حجم " + QuranParts.kindName(kind) + " نحو " + (kind == QuranParts.JUZ ? "١٥–٢٥" : "٨–١٢") + " م.ب", 13, false, Ui.MUTED));
        if (!missing.isEmpty()) head.addView(Ui.button(this, "⬇ تنزيل كل " + (kind == QuranParts.JUZ ? "الأجزاء" : "الأحزاب") + " الباقية (" + missing.size() + ")",
                v -> Ui.confirm(this, "سيُنزَّل " + missing.size() + " " + (kind == QuranParts.JUZ ? "جزءاً" : "حزباً")
                        + " بصوت " + names[rec] + " (مئات الميغابايت). يُفضَّل الواي فاي. هل تتابع؟", () ->
                        QuranParts.download(this, rec, kind, missing, k -> refresh()))));
        head.addView(Ui.button(this, "🎧 الختمة المسموعة المبرمجة", v -> startActivity(new Intent(this, QuranRadioActivity.class))));
        box.addView(head);

        for (int i = 1; i <= n; i++) {
            final int part = i;
            AudioItem a = QuranParts.audioFor(c, folder, kind, i);
            LinearLayout card = Ui.card(this);
            card.addView(Ui.text(this, QuranParts.kindName(kind) + " " + ar(i) + (a != null ? "  🔊" : ""), 16, true, Ui.GREEN));
            TextView r = Ui.text(this, QuranParts.range(this, kind, i) + (a != null ? " · " + Ui.dur(a.durationMs) : ""), 13, false, Ui.MUTED);
            card.addView(r);
            LinearLayout row = Ui.hbox(this);
            int[] st = QuranParts.starts(kind)[i - 1];
            row.addView(Ui.button(this, "📖 قراءة", v -> startActivity(ReaderActivity.range(this, QuranParts.kindName(kind) + " " + ar(part), QuranParts.starts(kind), part - 1))), Ui.weight(1));
            if (a == null) {
                List<Integer> one = new ArrayList<>();
                one.add(part);
                row.addView(Ui.button(this, "⬇ تنزيل الصوت", v -> QuranParts.download(this, rec, kind, one, k -> refresh())), Ui.weight(1));
            } else {
                row.addView(Ui.button(this, "▶ تشغيل", v -> Ui.choose(this, a.title, new String[]{"▶ تشغيل", "■ إيقاف"}, -1, w -> {
                    if (w == 0) PlayerService.test(this, a.title, a.id); else PlayerService.stop(this);
                })), Ui.weight(1));
                row.addView(Ui.button(this, "حذف", v -> Ui.confirm(this, "حذف صوت " + QuranParts.kindName(kind) + " " + part + "؟", () -> {
                    Config cc = Store.get(this);
                    cc.library.remove(a);
                    try { new File(a.file).delete(); } catch (Exception ignored) { }
                    Store.save(this);
                    refresh();
                })), Ui.weight(0.6f));
            }
            card.addView(row);
            box.addView(card);
        }
    }
}
