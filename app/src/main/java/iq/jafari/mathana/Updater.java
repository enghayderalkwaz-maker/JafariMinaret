package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

import com.google.android.play.core.appupdate.AppUpdateInfo;
import com.google.android.play.core.appupdate.AppUpdateManager;
import com.google.android.play.core.appupdate.AppUpdateManagerFactory;
import com.google.android.play.core.appupdate.AppUpdateOptions;
import com.google.android.play.core.install.model.AppUpdateType;
import com.google.android.play.core.install.model.UpdateAvailability;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * التحديث من داخل التطبيق عبر Google Play (In-App Updates):
 * - عند فتح التطبيق: إن وُجدت نسخة أحدث تظهر نافذة «تحديث الآن» فيُحدَّث من داخل التطبيق.
 * - في الخلفية (مع المزامنة الدورية): إشعار «يتوفر تحديث» مرة واحدة لكل نسخة جديدة.
 * يعمل فقط للنسخ المثبّتة من Google Play (ومنها نسخ المختبرين).
 */
final class Updater {
    private Updater() {}

    static final int REQ = 7301;
    static final int NOTIF_ID = 506;

    /** هل ثُبّت التطبيق من متجر Google Play */
    static boolean fromPlay(Context c) {
        try {
            String inst = Build.VERSION.SDK_INT >= 30
                    ? c.getPackageManager().getInstallSourceInfo(c.getPackageName()).getInstallingPackageName()
                    : legacyInstaller(c);
            return "com.android.vending".equals(inst);
        } catch (Exception e) { return false; }
    }

    @SuppressWarnings("deprecation")
    private static String legacyInstaller(Context c) { return c.getPackageManager().getInstallerPackageName(c.getPackageName()); }

    /** عند فتح التطبيق */
    static void check(Activity a) {
        if (!fromPlay(a)) return;
        AppUpdateManager m;
        try { m = AppUpdateManagerFactory.create(a); } catch (Exception e) { return; }
        m.getAppUpdateInfo().addOnSuccessListener(info -> {
            try {
                if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
                    start(m, info, a);   // تحديث بدأ ولم يكتمل: نكمله
                    return;
                }
                if (info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE) return;
                if (!info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) return;
                int code = info.availableVersionCode();
                String key = "updLater" + code;
                long later = Store.state(a).getLong(key, 0);
                if (System.currentTimeMillis() < later) return;   // أجّله المستخدم
                if (a.isFinishing()) return;
                new AlertDialog.Builder(a)
                        .setTitle("🔄 تتوفر نسخة جديدة")
                        .setMessage("نسخة أحدث من «المئذنة الجعفرية» متاحة على Google Play، وفيها إصلاحات وميزات جديدة.\n\n"
                                + "التحديث يستغرق دقيقة، وتبقى إعداداتك والأذان والبرامج كما هي.")
                        .setPositiveButton("تحديث الآن", (d, w) -> start(m, info, a))
                        .setNegativeButton("لاحقاً", (d, w) ->
                                Store.state(a).edit().putLong(key, System.currentTimeMillis() + 24 * 3600_000L).apply())
                        .show();
            } catch (Exception ignored) { }
        });
    }

    private static void start(AppUpdateManager m, AppUpdateInfo info, Activity a) {
        try {
            m.startUpdateFlowForResult(info, a, AppUpdateOptions.defaultOptions(AppUpdateType.IMMEDIATE), REQ);
        } catch (Exception e) {
            openStore(a);
        }
    }

    static void openStore(Context c) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(i); }
        catch (Exception e) {
            c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + c.getPackageName()))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }

    /** في الخلفية (خيط عامل): إشعار مرة واحدة لكل نسخة جديدة */
    static void backgroundCheck(Context c) {
        if (!fromPlay(c)) return;
        try {
            AppUpdateManager m = AppUpdateManagerFactory.create(c);
            final AppUpdateInfo[] res = new AppUpdateInfo[1];
            CountDownLatch latch = new CountDownLatch(1);
            m.getAppUpdateInfo()
                    .addOnSuccessListener(info -> { res[0] = info; latch.countDown(); })
                    .addOnFailureListener(e -> latch.countDown());
            latch.await(30, TimeUnit.SECONDS);
            AppUpdateInfo info = res[0];
            if (info == null || info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE) return;
            int code = info.availableVersionCode();
            if (Store.state(c).getInt("updNotified", 0) >= code) return;
            Store.state(c).edit().putInt("updNotified", code).apply();
            Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + c.getPackageName()));
            Notify.post(c, NOTIF_ID, "🔄 تتوفر نسخة جديدة من المئذنة الجعفرية",
                    "اضغط للتحديث من Google Play، أو افتح التطبيق ليُحدَّث من داخله.", open, false);
        } catch (Exception ignored) { }
    }
}
