package iq.jafari.mathana;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/**
 * مزامنة التقويم في الخلفية: يشغّلها النظام فقط عند توفر الإنترنت، كل 12 ساعة تقريباً.
 * لا علاقة لها بتشغيل الأذان، فالأذان يعمل بدون إنترنت.
 */
public class SyncJob extends JobService {
    private static final int JOB_ID = 42;

    public static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js == null || js.getPendingJob(JOB_ID) != null) return;
        JobInfo ji = new JobInfo.Builder(JOB_ID, new ComponentName(c, SyncJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(12 * 60 * 60 * 1000L)
                .setPersisted(true)
                .build();
        try { js.schedule(ji); } catch (Exception e) { e.printStackTrace(); }
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            try {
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
