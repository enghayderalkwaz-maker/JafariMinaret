package iq.jafari.mathana;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * التحديث الفوري لشاشة الجامع المربوطة برقم الجامع: اتصال مفتوح مع Firebase (Streaming)
 * على /tvlive/{رمز}، فيصل ما يُقرأ في هاتف المئذنة خلال ثانية بدل السؤال كل دقيقة.
 * إن رفض الخادم الاتصال (مثل بلوغ حد الاتصالات في الخطة المجانية) أو انقطع، تعود الشاشة وحدها للسؤال كل دقيقة.
 *
 * وكل شاشة تكتب كل ربع ساعة «أنا أعمل» في /tvon/{رمز}/{معرّف الجهاز} = {t: الوقت, s: ١ فوري / ٠ كل دقيقة}،
 * فتعدّ مهمة GitHub الشاشات العاملة وتنبّه المشرف قبل بلوغ حد الخطة المجانية.
 */
final class TvStream {
    private TvStream() { }

    static final long BEAT_MS = 15 * 60_000L;

    private static volatile Thread thread;
    private static volatile String code = "";
    private static volatile boolean ok;
    private static volatile JSONObject live;
    private static volatile long beatAt;
    private static volatile boolean beatOk;

    /** هل الاتصال الفوري قائم الآن لهذا الجامع */
    static boolean ok(String c) { return ok && c != null && c.equals(code); }

    static JSONObject live() { return live; }

    static synchronized void start(Context ctx, String c) {
        if (c == null || c.isEmpty()) return;
        if (thread != null && thread.isAlive() && c.equals(code)) return;
        stop();
        final Context app = ctx.getApplicationContext();
        code = c;
        Thread t = new Thread(() -> loop(app, c), "tv-stream");
        t.setDaemon(true);
        thread = t;
        t.start();
    }

    static synchronized void stop() {
        Thread t = thread;
        thread = null;
        ok = false;
        if (t != null) t.interrupt();
    }

    private static void loop(Context app, String c) {
        long wait = 15_000L;
        live = TvLive.fetch(app, c);
        while (thread == Thread.currentThread()) {
            beat(app, c);
            HttpURLConnection h = null;
            try {
                String db = Counter.db(app);
                if (db.isEmpty()) { Thread.sleep(60_000L); continue; }
                h = (HttpURLConnection) new URL(db + "/tvlive/" + c + ".json").openConnection();
                h.setRequestProperty("Accept", "text/event-stream");
                h.setConnectTimeout(20_000);
                h.setReadTimeout(90_000);   // يرسل الخادم «keep-alive» كل ٣٠ ثانية تقريباً
                h.setInstanceFollowRedirects(true);
                int rc = h.getResponseCode();
                if (rc != 200) {
                    ok = false;
                    // رفض الخادم (حد الاتصالات أو غيره): انتظار أطول ثم محاولة جديدة
                    Thread.sleep(5 * 60_000L);
                    continue;
                }
                ok = true;
                wait = 15_000L;
                BufferedReader r = new BufferedReader(new InputStreamReader(h.getInputStream(), StandardCharsets.UTF_8));
                String line, event = "";
                while (thread == Thread.currentThread() && (line = r.readLine()) != null) {
                    if (line.startsWith("event:")) event = line.substring(6).trim();
                    else if (line.startsWith("data:")) {
                        if ("put".equals(event) || "patch".equals(event)) live = TvLive.fetch(app, c);
                        else if ("cancel".equals(event) || "auth_revoked".equals(event)) break;
                    }
                    beat(app, c);
                }
            } catch (InterruptedException e) {
                break;
            } catch (Exception ignored) {
            } finally {
                ok = false;
                if (h != null) try { h.disconnect(); } catch (Exception ignored) { }
            }
            try { Thread.sleep(wait); } catch (InterruptedException e) { break; }
            wait = Math.min(wait * 2, 5 * 60_000L);
        }
        ok = false;
    }

    /** إشارة «أنا أعمل» كل ربع ساعة (طلب صغير جداً) */
    private static void beat(Context app, String c) {
        long now = System.currentTimeMillis();
        // كل ربع ساعة، أو بعد دقيقة إن تغيّرت الحالة (فوري ↔ كل دقيقة)
        if (now - beatAt < BEAT_MS && !(ok != beatOk && now - beatAt > 60_000L)) return;
        beatAt = now;
        beatOk = ok;
        try {
            String body = "{\"t\":{\".sv\":\"timestamp\"},\"s\":" + (ok ? 1 : 0) + "}";
            MosqueNews.http("PUT", Counter.db(app) + "/tvon/" + c + "/" + deviceId(app) + ".json", body);
        } catch (Exception ignored) { }
    }

    static String deviceId(Context c) {
        SharedPreferences sp = c.getSharedPreferences("tvstream", Context.MODE_PRIVATE);
        String id = sp.getString("id", "");
        if (id.isEmpty()) {
            String a = "abcdefghijklmnopqrstuvwxyz0123456789";
            StringBuilder b = new StringBuilder("a");
            java.security.SecureRandom r = new java.security.SecureRandom();
            for (int i = 0; i < 11; i++) b.append(a.charAt(r.nextInt(a.length())));
            id = b.toString();
            sp.edit().putString("id", id).apply();
        }
        return id;
    }
}
