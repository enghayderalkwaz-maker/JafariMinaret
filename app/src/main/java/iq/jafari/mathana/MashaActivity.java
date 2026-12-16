package iq.jafari.mathana;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

import iq.jafari.mathana.core.PrayerCalc;
import iq.jafari.mathana.core.Qibla;

/**
 * رفيق المشّاية (طريق النجف — كربلاء): رقم العمود التقريبي من GPS أو بإدخاله يدوياً،
 * والمسافة المقطوعة والباقية، ومواقيت الصلاة من موقعك على الطريق، وإرسال موقعك للعائلة. يعمل بلا إنترنت.
 */
public class MashaActivity extends BaseScreen implements LocationListener {
    static final double NAJAF_LAT = 31.9960, NAJAF_LNG = 44.3143, KARB_LAT = 32.6160, KARB_LNG = 44.0324;
    static final int POLES = 1452;          // العدد المتعارف عليه تقريباً
    static final double ROAD_KM = 80;       // طول الطريق التقريبي

    private LocationManager lm;
    private Location last;
    private static final int REQ = 41;

    @Override String screenTitle() { return "رفيق المشّاية"; }

    private SharedPreferences sp() { return getSharedPreferences("masha", MODE_PRIVATE); }

    @Override void render() {
        int pole = currentPole();
        double frac = Math.max(0, Math.min(1, pole / (double) POLES));

        LinearLayout hero = Ui.vbox(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor("#3B1F2B"), Color.parseColor("#7A2E2E"), Color.parseColor("#0F5132")});
        g.setCornerRadius(Ui.dp(this, 18));
        hero.setBackground(g);
        int p = Ui.dp(this, 16);
        hero.setPadding(p, p, p, p);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView t1 = Ui.text(this, pole > 0 ? "أنت عند" : "حدّد موقعك أو أدخل رقم العمود", 14, false, Color.parseColor("#F3DC9A"));
        TextView t2 = Ui.text(this, pole > 0 ? "العمود " + ar(pole) : "—", 40, true, Color.WHITE);
        t1.setGravity(Gravity.CENTER); t2.setGravity(Gravity.CENTER);
        hero.addView(t1); hero.addView(t2);
        LinearLayout bar = Ui.hbox(this);
        android.view.View fill = new android.view.View(this);
        fill.setBackgroundColor(Color.parseColor("#E9C46A"));
        android.view.View rest = new android.view.View(this);
        rest.setBackgroundColor(Color.argb(60, 255, 255, 255));
        bar.addView(rest, new LinearLayout.LayoutParams(0, Ui.dp(this, 10), (float) Math.max(0.001, 1 - frac)));
        bar.addView(fill, new LinearLayout.LayoutParams(0, Ui.dp(this, 10), (float) Math.max(0.001, frac)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 10));
        blp.setMargins(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        hero.addView(bar, blp);
        double done = frac * ROAD_KM;
        TextView t3 = Ui.text(this, String.format(Locale.US, "النجف ← قطعت نحو %.0f كم · باقي نحو %.0f كم → كربلاء", done, ROAD_KM - done), 13, false, Color.WHITE);
        t3.setGravity(Gravity.CENTER);
        hero.addView(t3);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.setMargins(0, 0, 0, Ui.dp(this, 10));
        box.addView(hero, hlp);

        LinearLayout c = Ui.card(this);
        c.addView(Ui.row(this, "رقم العمود الذي تراه", sp().getInt("manual", 0) > 0 ? String.valueOf(sp().getInt("manual", 0)) : "إدخال", v ->
                Ui.input(this, "اكتب رقم العمود المكتوب على الطريق (الأدق)", "", true, s -> {
                    try { sp().edit().putInt("manual", Math.max(0, Math.min(POLES, Integer.parseInt(s.trim())))).putLong("manualAt", System.currentTimeMillis()).apply(); }
                    catch (Exception ignored) { }
                    refresh();
                })));
        String gps = last == null ? "جارٍ تحديد الموقع بالـ GPS…" : String.format(Locale.US, "الموقع: %.4f، %.4f (دقة ±%.0f م)", last.getLatitude(), last.getLongitude(), last.getAccuracy());
        c.addView(Ui.text(this, gps, 12, false, Ui.MUTED));
        box.addView(c);

        // مواقيت الصلاة من الموقع الحالي
        LinearLayout pc = Ui.card(this);
        pc.addView(Ui.title(this, "مواقيت الصلاة على الطريق"));
        double la = last != null ? last.getLatitude() : Store.get(this).lat, ln = last != null ? last.getLongitude() : Store.get(this).lng;
        LocalDate today = LocalDate.now();
        double tz = ZoneId.systemDefault().getRules().getOffset(java.time.Instant.now()).getTotalSeconds() / 3600.0;
        double[] tm = PrayerCalc.compute(today, la, ln, tz, Store.get(this).calcMethod(), 1);
        boolean h24 = Store.get(this).use24h;
        int[] ks = {PrayerCalc.FAJR, PrayerCalc.DHUHR, PrayerCalc.ASR, PrayerCalc.MAGHRIB, PrayerCalc.ISHA};
        StringBuilder b = new StringBuilder();
        for (int k : ks) b.append(PrayerCalc.NAMES[k]).append(' ').append(Ui.hm((int) Math.floor(tm[k] + 1e-9), h24)).append("   ");
        pc.addView(Ui.text(this, b.toString().trim(), 15, true, Ui.INK));
        double qb = Qibla.bearing(la, ln, Qibla.KAABA_LAT, Qibla.KAABA_LNG);
        pc.addView(Ui.text(this, "القبلة من هنا " + Math.round(qb) + "° من الشمال", 13, false, Ui.MUTED));
        pc.addView(Ui.button(this, "🧭 فتح القبلة", v -> startActivity(new Intent(this, QiblaActivity.class))));
        box.addView(pc);

        LinearLayout road = Ui.card(this);
        road.addView(Ui.title(this, "على الطريق"));
        road.addView(Ui.button(this, "زيارة الأربعين", v -> openZiyara()));
        road.addView(Ui.button(this, "زيارة الإمام الحسين (ع)", v -> startActivity(new Intent(this, ReaderActivity.class).putExtra("id", "G54"))));
        road.addView(Ui.button(this, "📍 أرسل موقعي للعائلة (واتساب)", v -> shareLocation(pole)));
        box.addView(road);
        LinearLayout n = noteCard();
        n.addView(Ui.text(this, "رقم العمود من الـ GPS تقريبي لأن الطريق ليس مستقيماً؛ إدخال الرقم المكتوب على العمود أدق. "
                + "مجموع الأعمدة بين النجف وكربلاء نحو " + POLES + " عموداً. يعمل بلا إنترنت.", 13, false, Color.parseColor("#5C4410")));
        box.addView(n);
    }

    /** الرقم اليدوي إن أُدخل خلال الساعتين الأخيرتين، وإلا التقدير من الموقع */
    private int currentPole() {
        int manual = sp().getInt("manual", 0);
        long at = sp().getLong("manualAt", 0);
        if (manual > 0 && System.currentTimeMillis() - at < 2 * 3600_000L) return manual;
        if (last == null) return manual;
        double a = Qibla.distanceKm(NAJAF_LAT, NAJAF_LNG, last.getLatitude(), last.getLongitude());
        double b = Qibla.distanceKm(last.getLatitude(), last.getLongitude(), KARB_LAT, KARB_LNG);
        if (a + b > 110) return manual; // بعيد عن الطريق
        return (int) Math.round(POLES * a / (a + b));
    }

    private void openZiyara() {
        startActivity(new Intent(this, ReaderActivity.class).putExtra("id", "G3"));
    }

    private void shareLocation(int pole) {
        StringBuilder s = new StringBuilder("📍 موقعي على طريق المشّاية");
        if (pole > 0) s.append(" — العمود ").append(pole);
        if (last != null) s.append(String.format(Locale.US, "\nhttps://maps.google.com/?q=%.6f,%.6f", last.getLatitude(), last.getLongitude()));
        s.append("\nأُرسلت من تطبيق المأذنة الجعفرية");
        MosqueReport.sendWhatsApp(this, s.toString());
    }

    @Override protected void onResume() {
        super.onResume();
        startGps();
    }

    private void startGps() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            if (!asked) { asked = true; requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ); }
            return;
        }
        lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        try {
            if (lm != null) {
                Location l = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                if (l != null && last == null) { last = l; refresh(); }
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 20_000L, 25f, this);
            }
        } catch (SecurityException | IllegalArgumentException ignored) { }
    }

    private boolean asked = false;

    @Override protected void onPause() {
        super.onPause();
        try { if (lm != null) lm.removeUpdates(this); } catch (Exception ignored) { }
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        if (r == REQ && g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) startGps();
    }

    @Override public void onLocationChanged(Location l) { last = l; refresh(); }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { }
}
