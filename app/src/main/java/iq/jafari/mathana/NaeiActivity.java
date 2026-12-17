package iq.jafari.mathana;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import iq.jafari.mathana.core.Models.AudioItem;
import iq.jafari.mathana.core.Models.Config;

/** نعي وفاتحة: نموذج جاهز يُعرض على شاشة الجامع، ويُذاع بصوت المسؤول بعد الأذان، ويُشارك صورةً */
public class NaeiActivity extends Activity {
    private static final int REQ_MIC = 31;
    private LinearLayout box;
    private Naei form = new Naei();
    private MediaRecorder rec;
    private MediaPlayer player;
    private File recFile;
    private long recStart;
    private TextView recLabel;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable recTick = new Runnable() {
        @Override public void run() {
            if (rec == null || recLabel == null) return;
            long s = (System.currentTimeMillis() - recStart) / 1000;
            recLabel.setText(String.format(Locale.US, "● جارٍ التسجيل %d:%02d — اضغط «إيقاف» عند الانتهاء", s / 60, s % 60));
            h.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.header(this, "نعي وفاتحة", true);
        root.addView(top);
        ScrollView sc = new ScrollView(this);
        box = Ui.vbox(this);
        int p = Ui.dp(this, 12);
        box.setPadding(p, p, p, p);
        sc.addView(box);
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        Ui.fitSystemBars(root, top, sc);
        Naei.cleanup(this);
        render();
    }

    private void render() {
        box.removeAllViews();
        Config c = Store.get(this);

        // ---------------- التصاميم
        LinearLayout ds = Ui.card(this);
        ds.addView(Ui.title(this, "🎨 تصميم بطاقات النعي ودعوات مجالس العزاء"));
        ds.addView(Ui.text(this, "عدة قوالب حديثة، نصوص حرّة بأحجام تختارها لكل سطر، وصور المتوفى والقرّاء والرواديد.", 13, false, Ui.MUTED));
        ds.addView(Ui.primary(this, "فتح التصاميم (" + Poster.all(this).size() + ")", v -> startActivity(new android.content.Intent(this, PosterListActivity.class))));
        box.addView(ds);

        // ---------------- النموذج
        LinearLayout f = Ui.card(this);
        f.addView(Ui.title(this, form.programs.isEmpty() && !exists(form) ? "نعي جديد" : "تعديل النعي"));
        LinearLayout g = Ui.hbox(this);
        g.addView(choice("المرحوم", !form.female, v -> { form.female = false; render(); }), Ui.weight(1));
        g.addView(choice("المرحومة", form.female, v -> { form.female = true; render(); }), Ui.weight(1));
        f.addView(g);
        f.addView(Ui.row(this, "اسم المتوفى", form.name.isEmpty() ? "اضغط للكتابة" : form.name,
                v -> Ui.input(this, "الاسم الثلاثي", form.name, false, s -> { form.name = s; render(); })));
        f.addView(Ui.row(this, "مكان الفاتحة", form.place.isEmpty() ? "اضغط للكتابة" : form.place,
                v -> Ui.input(this, "الحسينية أو الجامع أو البيت", form.place, false, s -> { form.place = s; render(); })));
        f.addView(Ui.row(this, "المدة", form.daysText(), v -> {
            String[] d = {"يوماً واحداً", "يومين", "ثلاثة أيام", "أربعة أيام", "خمسة أيام", "ستة أيام", "سبعة أيام"};
            Ui.choose(this, "مدة الفاتحة", d, form.days - 1, w -> { form.days = w + 1; render(); });
        }));
        f.addView(Ui.row(this, "الوقت", form.when.isEmpty() ? "—" : form.when, v -> {
            String[] w = {"بعد صلاة المغرب", "بعد صلاة الظهر", "عصراً", "صباحاً ومساءً", "كتابة نص آخر…"};
            Ui.choose(this, "وقت الفاتحة", w, -1, k -> {
                if (k < 4) { form.when = w[k]; render(); }
                else Ui.input(this, "وقت الفاتحة", form.when, false, s -> { form.when = s; render(); });
            });
        }));
        f.addView(Ui.row(this, "البداية", form.start == LocalDate.now().toEpochDay() ? "اليوم" : Ui.gdate(LocalDate.ofEpochDay(form.start)), v -> {
            String[] d = {"اليوم", "غداً", "بعد غد"};
            Ui.choose(this, "يوم بداية الفاتحة", d, -1, k -> { form.start = LocalDate.now().toEpochDay() + k; render(); });
        }));

        // ---------------- الصوت
        LinearLayout au = Ui.vbox(this);
        GradientDrawable ab = new GradientDrawable();
        ab.setColor(Color.parseColor("#FBF3DC"));
        ab.setCornerRadius(Ui.dp(this, 12));
        au.setBackground(ab);
        int pp = Ui.dp(this, 10);
        au.setPadding(pp, pp, pp, pp);
        AudioItem a = c.audio(form.audio);
        recLabel = Ui.text(this, rec != null ? "● جارٍ التسجيل…" : (a == null ? "🎙 النعي بالصوت: لم يُسجَّل بعد" : "🎙 الصوت: " + a.title + " (" + Ui.dur(a.durationMs) + ")"),
                15, true, rec != null ? Ui.RED : Color.parseColor("#5C4410"));
        au.addView(recLabel);
        LinearLayout ar = Ui.hbox(this);
        if (rec == null) {
            ar.addView(Ui.button(this, a == null ? "● تسجيل" : "● إعادة التسجيل", v -> startRec()), Ui.weight(1));
            if (a != null) ar.addView(Ui.button(this, player != null ? "■ إيقاف" : "▶ استماع", v -> togglePlay(a)), Ui.weight(1));
            ar.addView(Ui.button(this, "من المكتبة", v -> Ui.pickAudio(this, c, "اختر ملف النعي", 6, x -> { form.audio = x.id; render(); })), Ui.weight(1));
        } else {
            ar.addView(Ui.primary(this, "■ إيقاف التسجيل", v -> stopRec(true)), Ui.weight(1));
            ar.addView(Ui.button(this, "إلغاء", v -> stopRec(false)), Ui.weight(1));
        }
        au.addView(ar);
        au.addView(Ui.text(this, "اقرأ النعي بصوت واضح قريباً من الهاتف. يُحفظ في الهاتف فقط.", 12, false, Ui.MUTED));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.setMargins(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));
        f.addView(au, alp);

        f.addView(Ui.toggle(this, "عرض على شاشة الجامع طوال أيام الفاتحة", form.onTv, v -> form.onTv = v));
        f.addView(Ui.toggle(this, "إذاعة من المكبّر بعد أذان الظهر", form.afterDhuhr, v -> form.afterDhuhr = v));
        f.addView(Ui.toggle(this, "إذاعة من المكبّر بعد أذان المغرب", form.afterMaghrib, v -> form.afterMaghrib = v));
        box.addView(f);

        // ---------------- المعاينة
        LinearLayout pv = Ui.vbox(this);
        GradientDrawable pb = new GradientDrawable();
        pb.setColor(Color.parseColor("#0B3324"));
        pb.setCornerRadius(Ui.dp(this, 14));
        pv.setBackground(pb);
        int q = Ui.dp(this, 16);
        pv.setPadding(q, q, q, q);
        TextView t1 = Ui.text(this, "﴿إِنَّا لِلَّهِ وَإِنَّا إِلَيْهِ رَاجِعُونَ﴾", 19, true, Color.parseColor("#F3DC9A"));
        TextView t2 = Ui.text(this, form.name.isEmpty() ? "(اكتب الاسم لتظهر المعاينة)" : form.fullText(), 15, false, Color.parseColor("#F4EBD3"));
        for (TextView t : new TextView[]{t1, t2}) { t.setGravity(Gravity.CENTER); pv.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)); }
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.setMargins(0, 0, 0, Ui.dp(this, 10));
        box.addView(Ui.title(this, "المعاينة"));
        box.addView(pv, plp);

        LinearLayout btns = Ui.hbox(this);
        btns.addView(Ui.primary(this, exists(form) ? "حفظ التعديل" : "نشر النعي", v -> publish()), Ui.weight(1));
        View gap = new View(this);
        btns.addView(gap, new LinearLayout.LayoutParams(Ui.dp(this, 8), 1));
        btns.addView(Ui.button(this, "مشاركة صورة", v -> share(form)), Ui.weight(1));
        box.addView(btns);
        box.addView(Ui.button(this, "🎨 تصميم بطاقة لهذا النعي (قوالب وصور)", v -> {
            if (form.name.trim().isEmpty()) { Toast.makeText(this, "اكتب اسم المتوفى أولاً", Toast.LENGTH_LONG).show(); return; }
            Poster pst = Poster.naei(form.female, form.name, form.place, form.when, form.daysText(), MosqueTvActivity.mosqueName(this));
            Poster.save(this, pst);
            PosterActivity.open(this, pst.id);
        }));
        if (exists(form)) box.addView(Ui.button(this, "نعي جديد (تفريغ النموذج)", v -> { form = new Naei(); render(); }));

        // ---------------- القائمة
        List<Naei> l = Naei.all(this);
        if (!l.isEmpty()) {
            box.addView(Ui.title(this, "النعي المنشور"));
            for (Naei n : l) box.addView(item(n));
        }
    }

    private View item(Naei n) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, n.title(), 16, true, n.ended() ? Ui.MUTED : Ui.GREEN));
        String state = n.ended() ? "انتهت الفاتحة" : (LocalDate.now().toEpochDay() < n.start ? "تبدأ " + Ui.gdate(LocalDate.ofEpochDay(n.start))
                : "حتى " + Ui.gdate(LocalDate.ofEpochDay(n.until())));
        String radio = n.programs.isEmpty() ? "بلا إذاعة" : "يُذاع بعد أذان " + (n.afterDhuhr && n.afterMaghrib ? "الظهر والمغرب" : n.afterDhuhr ? "الظهر" : "المغرب");
        card.addView(Ui.text(this, state + " · " + radio + (n.onTv ? " · على الشاشة" : ""), 13, false, Ui.MUTED));
        LinearLayout r = Ui.hbox(this);
        r.addView(Ui.button(this, "تعديل", v -> { form = n; render(); }), Ui.weight(1));
        r.addView(Ui.button(this, "صورة", v -> share(n)), Ui.weight(1));
        r.addView(Ui.button(this, "حذف", v -> Ui.confirm(this, "حذف هذا النعي وإيقاف إذاعته؟", () -> {
            Naei.delete(this, n);
            if (form.id.equals(n.id)) form = new Naei();
            render();
        })), Ui.weight(1));
        card.addView(r);
        return card;
    }

    private boolean exists(Naei n) {
        for (Naei x : Naei.all(this)) if (x.id.equals(n.id)) return true;
        return false;
    }

    private Button choice(String s, boolean on, View.OnClickListener l) {
        Button b = on ? Ui.primary(this, s, l) : Ui.button(this, s, l);
        return b;
    }

    private void publish() {
        if (form.name.trim().isEmpty()) { Toast.makeText(this, "اكتب اسم المتوفى أولاً", Toast.LENGTH_LONG).show(); return; }
        Config c = Store.get(this);
        boolean wantsRadio = form.afterDhuhr || form.afterMaghrib;
        if (wantsRadio && c.audio(form.audio) == null) {
            Ui.info(this, "الصوت غير موجود", "لإذاعة النعي من المكبّر سجّل النعي بصوتك أو اختر ملفاً من المكتبة. أو أطفئ خيارَي الإذاعة لعرضه على الشاشة فقط.");
            return;
        }
        Naei.publish(this, form);
        String msg = "نُشر النعي." + (form.onTv ? " سيظهر على شاشة الجامع." : "")
                + (wantsRadio ? " سيُذاع بعد الأذان المختار حتى " + Ui.gdate(LocalDate.ofEpochDay(form.until())) + " ثم يتوقف وحده." : "");
        if (wantsRadio) {
            boolean warn = (form.afterDhuhr && !c.adhanOn[iq.jafari.mathana.core.PrayerCalc.DHUHR])
                    || (form.afterMaghrib && !c.adhanOn[iq.jafari.mathana.core.PrayerCalc.MAGHRIB]);
            if (warn) msg += "\n\nتنبيه: الأذان المختار غير مفعّل، فسيُذاع النعي في وقته دون أذان قبله.";
        }
        Ui.info(this, "تم", msg);
        form = new Naei();
        render();
    }

    private void share(Naei n) {
        if (n.name.trim().isEmpty()) { Toast.makeText(this, "اكتب اسم المتوفى أولاً", Toast.LENGTH_LONG).show(); return; }
        String mn = MosqueTvActivity.mosqueName(this);
        QuranTools.shareImage(this, "﴿إِنَّا لِلَّهِ وَإِنَّا إِلَيْهِ رَاجِعُونَ﴾", n.fullText() + (mn.isEmpty() ? "" : "\n\n" + mn));
    }

    // ---------------------------------------------------------------- التسجيل والاستماع
    private void startRec() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        stopPlay();
        try {
            File dir = new File(getFilesDir(), "audio");
            dir.mkdirs();
            recFile = new File(dir, "naei_" + form.id + "_" + System.currentTimeMillis() + ".m4a");
            rec = android.os.Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(this) : newLegacyRecorder();
            rec.setAudioSource(MediaRecorder.AudioSource.MIC);
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            rec.setAudioEncodingBitRate(96000);
            rec.setAudioSamplingRate(44100);
            rec.setOutputFile(recFile.getAbsolutePath());
            rec.prepare();
            rec.start();
            recStart = System.currentTimeMillis();
            render();
            h.post(recTick);
        } catch (Exception e) {
            rec = null;
            Ui.info(this, "تعذّر التسجيل", String.valueOf(e.getMessage()));
        }
    }

    @SuppressWarnings("deprecation")
    private static MediaRecorder newLegacyRecorder() { return new MediaRecorder(); }

    private void stopRec(boolean keep) {
        h.removeCallbacks(recTick);
        boolean ok = false;
        try { if (rec != null) { rec.stop(); ok = true; } } catch (Exception ignored) { }
        try { if (rec != null) rec.release(); } catch (Exception ignored) { }
        rec = null;
        if (keep && ok && recFile != null && recFile.length() > 0) {
            Config c = Store.get(this);
            AudioItem old = c.audio(form.audio);
            if (old != null && old.title.startsWith("نعي ")) {
                c.library.remove(old);
                try { new File(old.file).delete(); } catch (Exception ignored) { }
            }
            AudioItem a = new AudioItem();
            a.title = "نعي " + (form.name.isEmpty() ? "" : form.title());
            a.category = 6;
            a.file = recFile.getAbsolutePath();
            a.durationMs = Media.probe(recFile);
            c.library.add(a);
            Store.save(this);
            form.audio = a.id;
        } else if (recFile != null) {
            recFile.delete();
        }
        render();
    }

    private void togglePlay(AudioItem a) {
        if (player != null) { stopPlay(); render(); return; }
        try {
            player = new MediaPlayer();
            player.setDataSource(a.file);
            player.setOnCompletionListener(m -> { stopPlay(); render(); });
            player.prepare();
            player.start();
        } catch (Exception e) { stopPlay(); }
        render();
    }

    private void stopPlay() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) { }
            try { player.release(); } catch (Exception ignored) { }
            player = null;
        }
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        if (r == REQ_MIC) {
            if (g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) startRec();
            else Ui.info(this, "إذن الميكروفون", "التسجيل يحتاج إذن الميكروفون. يمكنك بدلاً من ذلك اختيار ملف صوتي من المكتبة.");
        }
    }

    @Override protected void onPause() {
        super.onPause();
        if (rec != null) stopRec(true);
        stopPlay();
    }
}
