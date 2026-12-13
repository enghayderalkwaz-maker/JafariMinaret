package iq.jafari.mathana;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** إعادة ضبط الجدول بعد إعادة تشغيل الجهاز أو تغيير الوقت/المنطقة الزمنية أو تحديث التطبيق */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        final PendingResult r = goAsync();
        new Thread(() -> {
            try {
                Scheduler.scheduleNext(c);
                SyncJob.schedule(c);
            } finally {
                r.finish();
            }
        }).start();
    }
}
