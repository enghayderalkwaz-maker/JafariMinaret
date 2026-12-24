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
                DefaultAdhan.installBundled(c);   // بعد التحديث: الأذان المضمَّن لمن لم يختر مؤذناً
                Scheduler.scheduleNext(c);
                SyncJob.schedule(c);
                String a = intent.getAction();
                // بعد تشغيل الجهاز، وبعد تحديث التطبيق تلقائياً من المتجر: تعود شاشة الجامع وحدها دون تدخل
                boolean boot = a != null && (a.endsWith("BOOT_COMPLETED") || a.endsWith("QUICKBOOT_POWERON")
                        || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a));
                if (boot) MosqueTvActivity.autoStart(c);
            } finally {
                r.finish();
            }
        }).start();
    }
}
