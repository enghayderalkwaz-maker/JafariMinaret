package iq.jafari.mathana;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Planner;

/** تقرير الجامع اليومي: هل رُفعت الأذانات، وحال البطارية والشحن، والختمة والنعي — يُرسل على واتساب */
final class MosqueReport {
    private MosqueReport() {}

    static String build(Context ctx) {
        Config c = Store.get(ctx);
        Planner pl = Store.planner(ctx);
        LocalDate today = LocalDate.now();
        long now = System.currentTimeMillis();
        Set<String> played = Store.played(ctx);
        StringBuilder b = new StringBuilder();
        String mn = MosqueTvActivity.mosqueName(ctx);
        b.append("🕌 تقرير ").append(mn.isEmpty() ? "المئذنة" : mn).append('\n');
        b.append(Ui.weekday(today.getDayOfWeek())).append(' ').append(pl.hijri().of(today)).append(" — ").append(c.city).append("\n\n");

        List<Planner.Slot> adhans = pl.adhans(today);
        int due = 0, ok = 0;
        if (adhans.isEmpty()) b.append("لا يوجد أذان مفعّل في الإعدادات.\n");
        for (Planner.Slot s : adhans) {
            String t = Ui.time(s.start, c.use24h);
            String state;
            if (s.start > now) state = "⏳ لم يحن";
            else {
                due++;
                if (played.contains(s.key)) { ok++; state = "✅ رُفع"; }
                else state = "❌ لم يُسجَّل رفعه";
            }
            b.append(s.title).append(' ').append(t).append(" — ").append(state).append('\n');
        }
        if (due > 0) b.append("الحصيلة: ").append(ok).append(" من ").append(due).append('\n');

        Intent bat = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (bat != null) {
            int lvl = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = bat.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int plug = bat.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
            if (lvl >= 0 && sc > 0) {
                b.append("\n🔋 البطارية ").append(Math.round(lvl * 100f / sc)).append("٪ — ")
                        .append(plug != 0 ? "على الشاحن (الكهرباء أو المولدة واصلة)" : "⚠ بلا شاحن (الكهرباء مقطوعة أو الشاحن مفصول)").append('\n');
            }
        }

        KhatmaActivity.K k = KhatmaActivity.load(ctx);
        if (k.done() + k.taken() > 0)
            b.append("📖 ختمة الجامع: أُنجز ").append(k.done()).append(" من ٣٠، ومحجوز ").append(k.taken()).append('\n');
        for (Naei n : Naei.all(ctx))
            if (n.activeOn(today)) b.append("🕊 الفاتحة: ").append(n.title()).append(n.place.isEmpty() ? "" : " في " + n.place).append('\n');

        long na = pl.nextAdhanAfter(now);
        if (na != Long.MAX_VALUE) {
            for (Planner.Slot s : pl.adhans(today)) if (s.start == na) b.append("\nالأذان القادم: ").append(s.title).append(' ').append(Ui.time(na, c.use24h)).append('\n');
            for (Planner.Slot s : pl.adhans(today.plusDays(1))) if (s.start == na) b.append("\nالأذان القادم: ").append(s.title).append(" غداً ").append(Ui.time(na, c.use24h)).append('\n');
        }
        b.append("\n— تطبيق المئذنة الجعفرية");
        return b.toString();
    }

    /** يفتح واتساب برسالة جاهزة (أو قائمة المشاركة إن لم يكن مثبتاً) */
    static void sendWhatsApp(Activity a, String text) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
        for (String pkg : new String[]{"com.whatsapp", "com.whatsapp.w4b"}) {
            try { a.startActivity(new Intent(i).setPackage(pkg)); return; } catch (Exception ignored) { }
        }
        a.startActivity(Intent.createChooser(i, "إرسال"));
    }
}
