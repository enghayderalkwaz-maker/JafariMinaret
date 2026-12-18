package iq.jafari.mathana;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;

import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Qibla;

/** القبلة: بوصلة بحساسات الهاتف، والقبلة بالشمس، واتجاه المراقد للزيارة من بعيد */
public class QiblaActivity extends Activity implements SensorEventListener {
    private SensorManager sm;
    private Sensor rotation, accel, magnet;
    private final float[] grav = new float[3], geo = new float[3], rm = new float[9], orient = new float[3];
    private boolean haveGrav, haveGeo;
    private float declination = 0, smooth = Float.NaN;
    private int accuracy = -1;
    private boolean aligned = false;

    private CompassView compass;
    private TextView targetTitle, status, info, acc;
    private Button backToQibla;
    private ScrollView scroll;
    private Qibla.Target target = Qibla.KAABA;
    private double lat, lng;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        Config c = Store.get(this);
        lat = c.lat; lng = c.lng;

        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.header(this, "القبلة والاتجاهات", true);
        root.addView(top);
        scroll = new ScrollView(this);
        LinearLayout box = Ui.vbox(this);
        int pad = Ui.dp(this, 12);
        box.setPadding(pad, pad, pad, pad);
        scroll.addView(box);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        Ui.fitSystemBars(root, top, scroll);

        // ---------------- البوصلة
        LinearLayout card = Ui.card(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        targetTitle = Ui.text(this, "", 17, true, Ui.GREEN);
        targetTitle.setGravity(Gravity.CENTER);
        card.addView(targetTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        compass = new CompassView(this);
        int size = Math.min(getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 48), Ui.dp(this, 340));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(size, size);
        clp.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(compass, clp);
        status = Ui.text(this, "", 17, true, Ui.GREEN);
        status.setGravity(Gravity.CENTER);
        status.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        card.addView(status);
        info = Ui.text(this, "", 14, false, Ui.MUTED);
        info.setGravity(Gravity.CENTER);
        card.addView(info, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        backToQibla = Ui.primary(this, "↺ العودة إلى القبلة", v -> setTarget(Qibla.KAABA));
        card.addView(backToQibla, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(card);

        // ---------------- الدقة والمعايرة
        LinearLayout cal = Ui.card(this);
        acc = Ui.text(this, "", 15, true, Color.BLACK);
        cal.addView(acc);
        cal.addView(Ui.text(this, "إذا اضطرب السهم: حرّك الهاتف في الهواء على شكل الرقم ٨ عدة مرات، وأبعده عن الحديد والمغانط "
                + "والأجهزة الكهربائية. ضع الهاتف مستوياً على راحة يدك.", 13, false, Ui.MUTED));
        cal.addView(Ui.button(this, "🗺 التحقق على الخريطة (Google Qibla Finder)", v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://qiblafinder.withgoogle.com/"))); }
            catch (Exception ignored) { }
        }));
        cal.addView(Ui.text(this, "الموقع المعتمد: " + c.city + String.format(Locale.US, " (%.4f، %.4f) — يُغيَّر من الإعدادات.", c.lat, c.lng),
                12, false, Ui.MUTED));
        box.addView(cal);

        // ---------------- القبلة بالشمس
        box.addView(sunCard());

        // ---------------- المراقد
        LinearLayout sh = Ui.card(this);
        sh.addView(Ui.title(this, "اتجاه المراقد — للزيارة من بعيد"));
        boolean first = true;
        for (Qibla.Target t : Qibla.SHRINES) {
            if (!first) sh.addView(Ui.divider(this));
            first = false;
            sh.addView(shrineRow(t));
        }
        box.addView(sh);

        sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sm != null) {
            rotation = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            magnet = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        }
        declination = new GeomagneticField((float) lat, (float) lng, 0f, System.currentTimeMillis()).getDeclination();
        setTarget(Qibla.KAABA);
        updateAccuracyText();
    }

    private View shrineRow(Qibla.Target t) {
        LinearLayout r = Ui.hbox(this);
        r.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        LinearLayout txt = Ui.vbox(this);
        double brg = Qibla.bearing(lat, lng, t.lat, t.lng);
        double km = Qibla.distanceKm(lat, lng, t.lat, t.lng);
        txt.addView(Ui.text(this, t.name, 16, true, Color.BLACK));
        txt.addView(Ui.text(this, t.sub + " · " + Math.round(brg) + "° · " + fmtKm(km), 13, false, Ui.MUTED));
        r.addView(txt, Ui.weight(1));
        Button dir = Ui.button(this, "الاتجاه", v -> { setTarget(t); scroll.smoothScrollTo(0, 0); });
        r.addView(dir);
        if (!t.ziyara.isEmpty()) {
            Button z = Ui.button(this, "الزيارة", v -> startActivity(new Intent(this, ReaderActivity.class).putExtra("id", t.ziyara)));
            r.addView(z);
        }
        return r;
    }

    private LinearLayout sunCard() {
        LinearLayout card = Ui.card(this);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor("#FBF3DC"));
        g.setCornerRadius(Ui.dp(this, 12));
        g.setStroke(Ui.dp(this, 1), Color.parseColor("#EBD9A4"));
        card.setBackground(g);
        card.addView(Ui.title(this, "☀ القبلة بالشمس — بلا أجهزة"));
        card.addView(Ui.text(this, "مرتين في السنة تكون الشمس فوق الكعبة تماماً. في تلك الدقيقة يكون ظل أي عمود قائم أو جدار عمودي "
                + "في الجهة المعاكسة للقبلة، فيمكن للجامع أن يتحقق من محرابه بلا بوصلة.", 14, false, Color.parseColor("#5C4410")));
        List<Instant> next = Qibla.nextSunOverKaaba(Instant.now().minusSeconds(600));
        ZoneId z = ZoneId.systemDefault();
        Config c = Store.get(this);
        for (Instant t : next) {
            ZonedDateTime d = t.atZone(z);
            String line = Ui.weekday(d.getDayOfWeek()) + " " + d.getDayOfMonth() + " " + Ui.GMONTHS[d.getMonthValue() - 1] + " " + d.getYear()
                    + " — الساعة " + Ui.hm(d.getHour() * 60 + d.getMinute(), c.use24h);
            TextView tv = Ui.text(this, "• " + line, 15, true, Color.parseColor("#5C4410"));
            tv.setPadding(0, Ui.dp(this, 4), 0, 0);
            card.addView(tv);
        }
        card.addView(Ui.text(this, "الوقت بتوقيت هاتفك. الظل يفيد حيث تكون الشمس ظاهرة فوق الأفق في تلك الدقيقة (العراق والخليج والشام وإيران ونحوها).",
                12, false, Ui.MUTED));
        return card;
    }

    private void setTarget(Qibla.Target t) {
        target = t;
        double brg = Qibla.bearing(lat, lng, t.lat, t.lng);
        double km = Qibla.distanceKm(lat, lng, t.lat, t.lng);
        compass.setTarget((float) brg);
        boolean isKaaba = t == Qibla.KAABA;
        targetTitle.setText(isKaaba ? "البوصلة تشير إلى القبلة" : "البوصلة تشير إلى " + t.name);
        info.setText((isKaaba ? "القبلة " : "الاتجاه ") + Math.round(brg) + "° من الشمال الحقيقي · "
                + (isKaaba ? "مكة المكرمة" : t.name) + " على بُعد " + fmtKm(km));
        backToQibla.setVisibility(isKaaba ? View.GONE : View.VISIBLE);
        aligned = false;
        updateStatus(Float.NaN);
    }

    private static String fmtKm(double km) {
        return km < 10 ? String.format(Locale.US, "%.1f كم", km) : String.format(Locale.US, "%,d كم", Math.round(km));
    }

    @Override protected void onResume() {
        super.onResume();
        if (sm == null) { updateStatus(Float.NaN); return; }
        if (rotation != null) sm.registerListener(this, rotation, SensorManager.SENSOR_DELAY_UI);
        else {
            if (accel != null) sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI);
            if (magnet != null) sm.registerListener(this, magnet, SensorManager.SENSOR_DELAY_UI);
        }
        if (magnet != null && rotation != null) sm.registerListener(this, magnet, SensorManager.SENSOR_DELAY_NORMAL); // لمعرفة الدقة
    }

    @Override protected void onPause() {
        super.onPause();
        if (sm != null) sm.unregisterListener(this);
    }

    @Override public void onSensorChanged(SensorEvent e) {
        int type = e.sensor.getType();
        float azimuth;
        if (type == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rm, e.values);
        } else if (type == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(e.values, 0, grav, 0, 3); haveGrav = true;
            if (rotation != null || !haveGeo) return;
            if (!SensorManager.getRotationMatrix(rm, null, grav, geo)) return;
        } else if (type == Sensor.TYPE_MAGNETIC_FIELD) {
            System.arraycopy(e.values, 0, geo, 0, 3); haveGeo = true;
            if (e.accuracy != accuracy) { accuracy = e.accuracy; updateAccuracyText(); }
            if (rotation != null || !haveGrav) return;
            if (!SensorManager.getRotationMatrix(rm, null, grav, geo)) return;
        } else return;
        SensorManager.getOrientation(rm, orient);
        azimuth = (float) Math.toDegrees(orient[0]) + declination;
        azimuth = (azimuth + 360) % 360;
        if (Float.isNaN(smooth)) smooth = azimuth;
        else smooth = (float) ((smooth + Qibla.diff(azimuth, smooth) * 0.18 + 360) % 360);
        compass.setHeading(smooth, true);
        updateStatus(smooth);
    }

    @Override public void onAccuracyChanged(Sensor s, int a) {
        if (s.getType() == Sensor.TYPE_MAGNETIC_FIELD && a != accuracy) { accuracy = a; updateAccuracyText(); }
    }

    private void updateStatus(float heading) {
        if (sm == null || (rotation == null && (accel == null || magnet == null))) {
            status.setText("هاتفك لا يحتوي حساس بوصلة — استعمل الخريطة أو القبلة بالشمس أدناه");
            status.setTextColor(Ui.RED);
            return;
        }
        if (Float.isNaN(heading)) { status.setText("حرّك الهاتف قليلاً…"); status.setTextColor(Ui.MUTED); return; }
        double brg = Qibla.bearing(lat, lng, target.lat, target.lng);
        double d = Qibla.diff(brg, heading);
        boolean now = aligned ? Math.abs(d) <= 6 : Math.abs(d) <= 3;   // تخلّف بسيط حتى لا يتكرر الاهتزاز عند الحافة
        if (now && !aligned) { compass.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); Feedback.vibrate(this, new long[]{0, 160, 100, 160}); }
        aligned = now;
        compass.setAligned(now);
        if (now) {
            status.setText(target == Qibla.KAABA ? "✓ أنت باتجاه القبلة" : "✓ أنت باتجاه " + target.name);
            status.setTextColor(Color.parseColor("#1E8E4E"));
        } else {
            status.setText((d > 0 ? "استدر يميناً " : "استدر يساراً ") + Math.round(Math.abs(d)) + "°");
            status.setTextColor(Ui.GREEN);
        }
    }

    private void updateAccuracyText() {
        if (acc == null) return;
        String s;
        int col;
        switch (accuracy) {
            case SensorManager.SENSOR_STATUS_ACCURACY_HIGH: s = "دقة الحساس: عالية ✓"; col = Color.parseColor("#1E8E4E"); break;
            case SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM: s = "دقة الحساس: متوسطة"; col = Ui.GOLD; break;
            case SensorManager.SENSOR_STATUS_ACCURACY_LOW:
            case SensorManager.SENSOR_STATUS_UNRELIABLE: s = "⚠ دقة الحساس ضعيفة — عايره بحركة الرقم ٨"; col = Ui.RED; break;
            default: s = "دقة الحساس: جارٍ القياس…"; col = Ui.MUTED;
        }
        acc.setText(s);
        acc.setTextColor(col);
    }
}
