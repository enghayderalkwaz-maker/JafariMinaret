package iq.jafari.mathana;

import android.app.Activity;
import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.PrayerCalc;

/**
 * المؤذن الافتراضي: يجعل الأذان يعمل فور التنصيب دون اختيار مؤذن.
 * 1) إن كان في التطبيق أذان مضمَّن (assets/adhan/default.mp3) يُنسخ إلى المكتبة ويُسند لكل صلاة بلا صوت.
 * 2) وإلا يُنزَّل أول مؤذن من الفهرس تلقائياً أثناء الإعداد الأول (يحتاج إنترنت مرة واحدة).
 * لا يغيّر أي مؤذن اختاره المستخدم.
 */
final class DefaultAdhan {
    private DefaultAdhan() {}

    private static final String DONE = "defAdhanV1";
    static final String REF_PREFIX = "M:";

    /** هل توجد صلاة مفعّلة الأذان بلا صوت صالح */
    static boolean missing(Config c) {
        for (int k : MosqueTvActivity.PRAYERS) if (c.adhanOn[k] && c.audio(c.adhanAudio[k]) == null) return true;
        return false;
    }

    /** يُسند صوتاً لكل صلاة ليس لها صوت صالح (الصلوات المفعّلة وغيرها، لتعمل إن فُعّلت لاحقاً) */
    static void assign(Config c, AudioItem a) {
        for (int k = 0; k < PrayerCalc.COUNT; k++)
            if (k != PrayerCalc.SUNRISE && k != PrayerCalc.SUNSET && k != PrayerCalc.MIDNIGHT && c.audio(c.adhanAudio[k]) == null)
                c.adhanAudio[k] = a.id;
    }

    /** نسخ الأذان المضمَّن في التطبيق مرة واحدة (آمن للاستدعاء من الخلفية) */
    static synchronized boolean installBundled(Context ctx) {
        Config c = Store.get(ctx);
        if (!missing(c) && Store.state(ctx).getBoolean(DONE, false)) return true;
        String title = "الأذان الافتراضي", id = "default";
        try (InputStream in = ctx.getAssets().open("adhan/default.json")) {
            byte[] b = new byte[in.available()];
            int n = in.read(b);
            JSONObject j = new JSONObject(new String(b, 0, Math.max(0, n), "UTF-8"));
            title = j.optString("title", title);
            id = j.optString("id", id);
        } catch (Exception ignored) { }
        String ref = REF_PREFIX + id;
        // ربما نُسخ سابقاً
        AudioItem have = null;
        for (AudioItem x : c.library) if (ref.equals(x.ref) && new File(x.file).exists()) { have = x; break; }
        if (have == null) {
            File dir = new File(ctx.getFilesDir(), "audio");
            dir.mkdirs();
            File out = new File(dir, "adhan_default.mp3");
            try (InputStream in = ctx.getAssets().open("adhan/default.mp3"); OutputStream os = new FileOutputStream(out)) {
                byte[] buf = new byte[64 * 1024];
                int r;
                while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
            } catch (Exception e) {
                out.delete();
                return false; // لا يوجد أذان مضمَّن في هذه النسخة
            }
            have = new AudioItem();
            have.title = title;
            have.category = 0;
            have.file = out.getAbsolutePath();
            have.ref = ref;
            have.durationMs = Media.probe(out);
            c.library.add(have);
        }
        assign(c, have);
        Store.save(ctx);
        Store.state(ctx).edit().putBoolean(DONE, true).apply();
        return true;
    }

    /** عند فتح التطبيق: الأذان المضمَّن، وإلا تنزيل أول مؤذن من الفهرس (مرة واحدة، مع رسالة توضيحية) */
    static void ensure(Activity a, Runnable done) {
        if (installBundled(a)) { Scheduler.scheduleNext(a); if (done != null) done.run(); return; }
        Config c = Store.get(a);
        if (!missing(c)) { if (done != null) done.run(); return; }
        // لا يوجد أذان مضمَّن: نستعمل أي مؤذن منزَّل سابقاً
        for (AudioItem x : c.library) if (x.category == 0 && new File(x.file).exists()) {
            assign(c, x); Store.save(a); Scheduler.scheduleNext(a); if (done != null) done.run(); return;
        }
        if (Store.state(a).getBoolean("defAdhanNetTried", false)) { if (done != null) done.run(); return; }
        Store.state(a).edit().putBoolean("defAdhanNetTried", true).apply();
        try {
            Content.CatalogEntry e = null;
            for (Content.CatalogEntry x : Content.catalog(a)) if ("muezzin".equals(x.kind)) { e = x; break; }
            if (e == null) { if (done != null) done.run(); return; }
            Media.download(a, e.url, e.name, 0, REF_PREFIX + e.id, it -> {
                if (it != null) {
                    Config cc = Store.get(a);
                    assign(cc, it);
                    Store.save(a);
                    Scheduler.scheduleNext(a);
                }
                if (done != null) done.run();
            });
        } catch (Exception ex) {
            if (done != null) done.run();
        }
    }
}
