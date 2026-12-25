package iq.jafari.mathana;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONObject;

/**
 * تنبيه المشرف فقط: عدد شاشات الجوامع العاملة الآن مقارنة بحد الخطة المجانية (١٠٠ اتصال فوري متزامن).
 * العدد تحسبه مهمة GitHub كل ربع ساعة في board.json (scr)، فلا يُستهلك من Firebase شيء.
 * يُرسل الإشعار مرة واحدة في اليوم لكل مستوى.
 */
final class AdminAlert {
    private AdminAlert() { }

    static final int WARN = 80, LIMIT = 100, ID = 530;

    /** {العاملة الآن، الفورية منها، الحد} أو null */
    static int[] screens(JSONObject board) {
        JSONObject s = board == null ? null : board.optJSONObject("scr");
        if (s == null) return null;
        return new int[]{s.optInt("n"), s.optInt("live"), s.optInt("limit", LIMIT)};
    }

    static void check(Context c) {
        if (!Admin.loggedIn(c)) return;
        int[] s;
        try { s = screens(Race.fetchBoard()); } catch (Exception e) { return; }
        if (s == null) return;
        int n = s[0], limit = s[2] > 0 ? s[2] : LIMIT;
        int level = n >= limit ? 2 : n >= WARN * limit / 100 ? 1 : 0;
        if (level == 0) return;
        SharedPreferences sp = c.getSharedPreferences("adminalert", Context.MODE_PRIVATE);
        String key = java.time.LocalDate.now() + "_" + level;
        if (key.equals(sp.getString("last", ""))) return;
        sp.edit().putString("last", key).apply();
        String num = HomeUi.ar(String.valueOf(n)), lim = HomeUi.ar(String.valueOf(limit));
        String title, text;
        if (level == 2) {
            title = "🔴 بلغت الشاشات العاملة حد الخطة المجانية";
            text = "تعمل الآن " + num + " شاشة، والحد المجاني " + lim + ". الشاشات الزائدة تتحدّث كل دقيقة بدل الفوري.\n"
                    + "المطلوب الآن: من Firebase Console اضغط «Upgrade» واختر خطة Blaze، ثم ضع تنبيه ميزانية بمبلغ صغير.";
        } else {
            title = "⚠ اقتربت الشاشات من حد الخطة المجانية";
            text = "تعمل الآن " + num + " شاشة من أصل " + lim + " مسموحة بالتحديث الفوري.\n"
                    + "المطلوب قريباً: من Firebase Console اضغط «Upgrade» واختر خطة Blaze، ثم ضع تنبيه ميزانية بمبلغ صغير.";
        }
        Notify.post(c, ID, title, text, new Intent(c, AdminStatsActivity.class), false);
    }
}
