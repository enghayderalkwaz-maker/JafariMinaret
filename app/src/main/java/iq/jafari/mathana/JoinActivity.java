package iq.jafari.mathana;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

/**
 * يفتحه رابط jafari://join?c=رقم_الجامع (من صفحة رمز QR على شاشة الجامع):
 * يتابع الجامع ويفتح «جامعي». لا واجهة له.
 */
public class JoinActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Uri u = getIntent() == null ? null : getIntent().getData();
        String code = u == null ? null : u.getQueryParameter("c");
        if (code == null || !code.matches("\\d{6}")) { finish(); return; }
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            MosqueNews.Mosque m = null;
            try { m = MosqueNews.mosque(app, code); } catch (Exception ignored) { }
            final MosqueNews.Mosque fm = m;
            runOnUiThread(() -> {
                if (fm == null) {
                    Toast.makeText(app, "تعذّر العثور على الجامع " + code + ". تحقق من الإنترنت.", Toast.LENGTH_LONG).show();
                } else {
                    MosqueNews.follow(app, code);
                    Toast.makeText(app, "تمت متابعة " + fm.name + " ✓", Toast.LENGTH_LONG).show();
                }
                startActivity(new Intent(this, MainActivity.class).putExtra("tab", 1)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
                finish();
            });
        }).start();
    }
}
