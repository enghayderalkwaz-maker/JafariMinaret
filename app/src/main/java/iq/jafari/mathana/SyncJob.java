package iq.jafari.mathana;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/**
 * مزامنة التقويم في الخلفية: يشغّلها النظام فقط عند توفر الإنترنت، كل ساعتين تقريباً
 * (فحص خفيف لإعلان بداية الشهر)، والمزامنة الكاملة كل 12 ساعة.
 * لا علاقة لها بتشغيل الأذان، فالأذان يعمل بدون إنترنت.
 */
public class SyncJob extends JobService {
    private static final int JOB_ID = 42;
    private static final long PERIOD = 2 * 60 * 60 * 1000L, FULL = 12 * 60 * 60 * 1000L;

    public static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js == null) return;
        JobInfo old = js.getPendingJob(JOB_ID);
        if (old != null && old.getIntervalMillis() == PERIOD) return;
        JobInfo ji = new JobInfo.Builder(JOB_ID, new ComponentName(c, SyncJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(PERIOD)
                .setPersisted(true)
                .build();
        try { js.schedule(ji); } catch (Exception e) { e.printStackTrace(); }
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            try {
                Context app = getApplicationContext();
                HijriLive.check(app);                                   // إعلان بداية الشهر من المشرف
                TvLink.autoPublish(app);
                AdminAlert.check(app);                                  // للمشرف فقط: عدد الشاشات مقابل حد الخطة المجانية
                Race.flush(app);                                        // صلوات لم تُرسل بعد                                // مواقيت شاشة الجامع المربوطة لاسلكياً
                long last = Store.state(app).getLong("fullSyncAt", 0);
                if (System.currentTimeMillis() - last < FULL - 10 * 60_000L) return;
                Store.state(app).edit().putLong("fullSyncAt", System.currentTimeMillis()).apply();
                Net.syncHijri(getApplicationContext());
                Net.syncCatalog(getApplicationContext());
                QuranRadioActivity.prefetch(getApplicationContext());   // أجزاء الختمة المسموعة القادمة
                Updater.backgroundCheck(getApplicationContext());       // إشعار إن توفرت نسخة جديدة
            } finally {
                jobFinished(params, false);
            }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
