package iq.jafari.mathana;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import java.io.File;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Set;

import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Planner;

/**
 * خدمة التشغيل في المقدمة: تشغّل الأذان والبرامج بالترتيب.
 * الأذان له الأولوية دائماً: يوقف أي برنامج جارٍ. وأي برنامج يُوقَف تلقائياً قبل الأذان التالي بهامش الأمان.
 */
public class PlayerService extends Service {
    public static final String ACTION_FIRE = "iq.jafari.mathana.PLAY_DUE";
    public static final String ACTION_STOP = "iq.jafari.mathana.STOP";
    public static final String ACTION_TEST = "iq.jafari.mathana.TEST";
    public static final String EXTRA_AUDIO = "audio";
    public static final String EXTRA_TITLE = "title";
    private static final int TEST_KIND = 9;
    private static final int NOTIF_ID = 7;
    private static final String CHANNEL = "playback";

    public static volatile String nowPlaying = null;

    private Handler h;
    private MediaPlayer mp;
    private Planner.Slot cur;
    private int idx;
    private int pending;
    private final ArrayDeque<Planner.Slot> q = new ArrayDeque<>();
    private PowerManager.WakeLock wl;
    private AudioManager am;
    private AudioFocusRequest focus;
    private int savedVol = -1, stream = AudioManager.STREAM_MUSIC;
    private boolean alarmUsage;

    private final Runnable stopTimer = () -> fadeOut(() -> { stopCurrent(); playNext(); });

    /** إيقاف الأذان بفتح شاشة الهاتف: الافتراضي مفعّل للمصلّي، ومعطّل لمسؤول الجامع (لئلا ينقطع أذان المئذنة) */
    static boolean stopOnScreen(Context c) {
        android.content.SharedPreferences p = Store.state(c);
        return p.contains("scrStop") ? p.getBoolean("scrStop", true) : !Role.manager(c);
    }

    private final android.content.BroadcastReceiver screenOn = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (cur == null || cur.kind != Planner.ADHAN || !stopOnScreen(c)) return;
            // يوقف الأذان وما بعده مباشرةً (كالدعاء بعد الأذان)، ويبقى ما جُدول لاحقاً في موعده
            q.clear();
            stopCurrent();
            if (pending == 0) finish();
            else updateNotif("المئذنة الجعفرية", "أُوقف الأذان");
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        h = new Handler(Looper.getMainLooper());
        am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "تشغيل الأذان والبرامج", NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jafari:player");
        wl.setReferenceCounted(false);
        try { registerReceiver(screenOn, new android.content.IntentFilter(Intent.ACTION_SCREEN_ON)); } catch (Exception ignored) { }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startFg("المئذنة الجعفرية", "جاري التحضير…");
        wl.acquire(3 * 60 * 60 * 1000L);
        String action = intent == null ? ACTION_FIRE : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            q.clear();
            h.removeCallbacksAndMessages(null);
            pending = 0;
            hasText = false;
            stopCurrent();
            finish();
            return START_NOT_STICKY;
        } else if (ACTION_TEST.equals(action)) {
            Planner.Slot s = new Planner.Slot();
            s.kind = TEST_KIND;
            s.title = intent.getStringExtra(EXTRA_TITLE);
            if (s.title == null) s.title = "تجربة";
            String[] ids = intent.getStringArrayExtra(EXTRA_AUDIO);
            if (ids != null) s.audio.addAll(Arrays.asList(ids));
            q.clear();
            stopCurrent();
            enqueue(s);
        } else {
            handleFire();
        }
        if (cur == null && q.isEmpty() && pending == 0) finish();
        return START_NOT_STICKY;
    }

    private void handleFire() {
        try {
            Planner pl = Store.planner(this);
            long now = System.currentTimeMillis();
            Set<String> played = Store.played(this);
            for (Planner.Slot s : pl.range(now - 3 * 60_000L, now + 60_000L)) {
                if (played.contains(s.key)) continue;
                Store.markPlayed(this, s.key);
                long d = s.start - now;
                if (d > 500) {
                    pending++;
                    h.postDelayed(() -> { pending--; enqueue(s); }, d);
                } else {
                    enqueue(s);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        Scheduler.scheduleNext(this);
    }

    private void enqueue(Planner.Slot s) {
        if (s.kind == Planner.ADHAN) {
            if (cur != null && cur.kind != Planner.ADHAN) stopCurrent();
            q.addFirst(s);
        } else {
            q.addLast(s);
        }
        if (cur == null) playNext();
    }

    private void playNext() {
        h.removeCallbacks(stopTimer);
        cur = q.pollFirst();
        if (cur == null) {
            if (pending == 0) finish();
            else updateNotif("المئذنة الجعفرية", "بانتظار الموعد…");
            return;
        }
        if (cur.kind != TEST_KIND && TvProgram.screenPlays(this, cur)) {
            // اختار المسؤول «الصوت من الشاشة»: شاشة الجامع تشغّل هذا البرنامج والهاتف يسكت حتى لا يتكرر الصوت
            updateNotif("المئذنة الجعفرية", "«" + cur.title + "» يُشغَّل من شاشة الجامع");
            cur = null;
            playNext();
            return;
        }
        Config c = Store.get(this);
        long now = System.currentTimeMillis();
        long stop = cur.stopAt;
        if (cur.kind == Planner.PROGRAM) {
            long na = Store.planner(this).nextAdhanAfter(now);
            if (na != Long.MAX_VALUE) {
                long lim = na - c.guardMin * 60_000L;
                if (stop == 0 || lim < stop) stop = lim;
            }
            if (stop > 0 && stop <= now + 5000) { cur = null; playNext(); return; }
        }
        if (stop > 0) h.postDelayed(stopTimer, stop - now);
        prepareOutput(c);
        applySlotVolume(c);
        idx = 0;
        playFile();
    }

    private void playFile() {
        if (cur == null) return;
        if (idx >= cur.audio.size()) {
            TvLive.stopped(this);
            cur = null;
            nowPlaying = null;
            releasePlayer();
            playNext();
            return;
        }
        AudioItem a = Store.get(this).audio(cur.audio.get(idx));
        if (a == null || !new File(a.file).exists()) { idx++; playFile(); return; }
        releasePlayer();
        mp = new MediaPlayer();
        try {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(alarmUsage ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
            mp.setDataSource(a.file);
            mp.setOnCompletionListener(m -> { idx++; playFile(); });
            mp.setOnErrorListener((m, what, extra) -> { idx++; h.post(this::playFile); return true; });
            mp.prepare();
            mp.start();
            hasText = !TvProgram.textKey(a.ref, cur.kind == Planner.ADHAN).isEmpty();
            TvLive.started(this, cur, a, System.currentTimeMillis(), mp.getDuration());
            nowPlaying = cur.title + " — " + a.title;
            updateNotif(cur.title, a.title);
        } catch (Exception e) {
            e.printStackTrace();
            idx++;
            h.post(this::playFile);
        }
    }

    private void fadeOut(Runnable then) {
        final MediaPlayer m = mp;
        if (m == null) { then.run(); return; }
        for (int i = 1; i <= 10; i++) {
            final float v = 1f - i / 10f;
            h.postDelayed(() -> { try { if (m == mp) m.setVolume(v, v); } catch (Exception ignored) { } }, i * 250L);
        }
        h.postDelayed(then, 2600);
    }

    private void prepareOutput(Config c) {
        if (savedVol >= 0 || focus != null) return;
        alarmUsage = c.alarmStream;
        stream = alarmUsage ? AudioManager.STREAM_ALARM : AudioManager.STREAM_MUSIC;
        if (c.setVolume) {
            try {
                savedVol = am.getStreamVolume(stream);
                int max = am.getStreamMaxVolume(stream);
                am.setStreamVolume(stream, Math.max(1, Math.round(max * c.volume / 100f)), 0);
            } catch (Exception e) { savedVol = -1; }
        }
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(alarmUsage ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs).build();
        try { am.requestAudioFocus(focus); } catch (Exception ignored) { }
    }

    /** الصوت الذكي: مستوى خاص لكل أذان (مثلاً الفجر أخفض)، وإلا المستوى العام */
    private void applySlotVolume(Config c) {
        if (!c.setVolume || savedVol < 0 || cur == null) return;
        int v = c.volume;
        if (cur.kind == Planner.ADHAN && cur.prayer >= 0) {
            int pv = prayerVolume(this, cur.prayer);
            if (pv > 0) v = pv;
        }
        try {
            int max = am.getStreamMaxVolume(stream);
            am.setStreamVolume(stream, Math.max(1, Math.round(max * v / 100f)), 0);
        } catch (Exception ignored) { }
    }

    /** مستوى صوت أذان صلاة معيّنة (0 = المستوى العام) */
    static int prayerVolume(Context ctx, int prayer) { return Store.state(ctx).getInt("vol" + prayer, 0); }

    private void stopCurrent() {
        h.removeCallbacks(stopTimer);
        TvLive.stopped(this);
        releasePlayer();
        cur = null;
        nowPlaying = null;
    }

    private void releasePlayer() {
        if (mp != null) {
            try { mp.stop(); } catch (Exception ignored) { }
            try { mp.release(); } catch (Exception ignored) { }
            mp = null;
        }
    }

    private void finish() {
        TvLive.stopped(this);
        releasePlayer();
        nowPlaying = null;
        if (savedVol >= 0) {
            try { am.setStreamVolume(stream, savedVol, 0); } catch (Exception ignored) { }
            savedVol = -1;
        }
        if (focus != null) {
            try { am.abandonAudioFocusRequest(focus); } catch (Exception ignored) { }
            focus = null;
        }
        if (wl.isHeld()) wl.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        try { unregisterReceiver(screenOn); } catch (Exception ignored) { }
        releasePlayer();
        nowPlaying = null;
        if (wl != null && wl.isHeld()) wl.release();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- الإشعار
    private Notification build(String title, String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 3,
                new Intent(this, PlayerService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true);
        // تصحيح كتابة شاشة الجامع مع صوت القارئ (لمسؤول الجامع، حين يكون للمقطع نص)
        if (hasText && !TvLive.exact && Role.manager(this)) {
            b.addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "◀ النص متأخر", nudge(1, TvLive.NUDGE_MS)).build());
            b.addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "النص متقدم ▶", nudge(2, -TvLive.NUDGE_MS)).build());
        }
        b.addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), "إيقاف", stop).build());
        return b.build();
    }

    /** للمقطع الحالي نص يظهر على شاشة الجامع (فتظهر أزرار التصحيح) */
    private volatile boolean hasText;

    private PendingIntent nudge(int req, long d) {
        Intent i = new Intent(this, TvNudgeReceiver.class).setAction(TvNudgeReceiver.ACTION).putExtra(TvNudgeReceiver.EXTRA, d);
        return PendingIntent.getBroadcast(this, 40 + req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void startFg(String title, String text) {
        Notification n = build(title, text);
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    private void updateNotif(String title, String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.notify(NOTIF_ID, build(title, text));
    }

    // ---------------------------------------------------------------- واجهة مختصرة للاستدعاء
    public static void test(Context c, String title, String... ids) {
        Intent i = new Intent(c, PlayerService.class).setAction(ACTION_TEST)
                .putExtra(EXTRA_TITLE, title).putExtra(EXTRA_AUDIO, ids);
        c.startForegroundService(i);
    }

    public static void stop(Context c) {
        Intent i = new Intent(c, PlayerService.class).setAction(ACTION_STOP);
        c.startForegroundService(i);
    }
}
