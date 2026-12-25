package iq.jafari.mathana;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Toast;

import com.android.installreferrer.api.InstallReferrerClient;
import com.android.installreferrer.api.InstallReferrerStateListener;

/**
 * المتابعة التلقائية بعد التنزيل من رمز QR على شاشة الجامع:
 * صفحة الرمز ترسل إلى Google Play «mosque=رقم الجامع»، فيقرؤه التطبيق مرة واحدة عند أول فتح
 * (خدمة Install Referrer الرسمية) ويتابع ذلك الجامع وحده، فتُحسب صلوات المصلّي له.
 */
final class InstallRef {
    private InstallRef() { }

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("installref", Context.MODE_PRIVATE); }

    static void check(Activity a) {
        Context app = a.getApplicationContext();
        if (sp(app).getBoolean("done", false)) return;
        final InstallReferrerClient client;
        try { client = InstallReferrerClient.newBuilder(app).build(); }
        catch (Throwable t) { done(app); return; }
        try {
            client.startConnection(new InstallReferrerStateListener() {
                @Override public void onInstallReferrerSetupFinished(int code) {
                    String ref = null;
                    if (code == InstallReferrerClient.InstallReferrerResponse.OK) {
                        try { ref = client.getInstallReferrer().getInstallReferrer(); } catch (Throwable ignored) { }
                    }
                    // الخدمة غير متاحة مؤقتاً: يُعاد المحاولة في الفتح القادم
                    if (code == InstallReferrerClient.InstallReferrerResponse.SERVICE_UNAVAILABLE) { end(client); return; }
                    done(app);
                    end(client);
                    String m = mosque(ref);
                    if (m != null) follow(a, m);
                }
                @Override public void onInstallReferrerServiceDisconnected() { }
            });
        } catch (Throwable t) { done(app); }
    }

    private static void end(InstallReferrerClient c) { try { c.endConnection(); } catch (Throwable ignored) { } }

    private static void done(Context c) { sp(c).edit().putBoolean("done", true).apply(); }

    /** يستخرج رقم الجامع من «mosque=123456» (مرمّزاً أو لا) */
    static String mosque(String ref) {
        if (ref == null) return null;
        try { ref = java.net.URLDecoder.decode(ref, "UTF-8"); } catch (Exception ignored) { }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?:^|[&?])mosque=(\\d{6})").matcher(ref);
        return m.find() ? m.group(1) : null;
    }

    private static void follow(Activity a, String code) {
        Context app = a.getApplicationContext();
        if (MosqueNews.followed(app).contains(code) || code.equals(MosqueNews.myCode(app))) return;
        new Thread(() -> {
            MosqueNews.Mosque m = null;
            try { m = MosqueNews.mosque(app, code); } catch (Exception ignored) { }
            if (m == null) return;
            final String name = m.name;
            MosqueNews.follow(app, code);
            a.runOnUiThread(() -> Toast.makeText(app, "تمت متابعة " + name + " ✓", Toast.LENGTH_LONG).show());
        }).start();
    }
}
