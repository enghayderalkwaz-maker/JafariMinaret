package iq.jafari.mathana;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** زرّا الإشعار أثناء التشغيل: «◀ النص متأخر» و«النص متقدم ▶» لتصحيح كتابة الشاشة مع صوت القارئ */
public class TvNudgeReceiver extends BroadcastReceiver {
    static final String ACTION = "iq.jafari.mathana.TV_NUDGE", EXTRA = "d";

    @Override public void onReceive(Context c, Intent i) {
        long d = i.getLongExtra(EXTRA, 0);
        if (d == 0) return;
        TvLive.nudge(c, d);
        Toast.makeText(c, d > 0 ? "قُدّمت الكتابة على الشاشة ثانيتين" : "أُخّرت الكتابة على الشاشة ثانيتين", Toast.LENGTH_SHORT).show();
    }
}
