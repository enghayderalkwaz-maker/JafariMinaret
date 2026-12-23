package iq.jafari.mathana;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

import iq.jafari.mathana.core.Models.AudioItem;

/** التنزيل إلى مكتبة الهاتف، وقائمة قرّاء القرآن من mp3quran.net */
public final class Media {
    private Media() {}

    // ================================================================ التنزيل
    /** تنزيل ملف صوتي وحفظه في المكتبة (يُستدعى من خيط الواجهة) */
    public static void download(Activity a, String link, String title, int cat, String ref, Consumer<AudioItem> done) {
        if (wifiOnly(a) && !onWifi(a)) {
            Ui.info(a, "التنزيل عبر Wi-Fi فقط", "أنت غير متصل بشبكة Wi-Fi. اتصل بها أو أطفئ خيار «التنزيل عبر Wi-Fi فقط» من «إدارة التنزيلات».");
            return;
        }
        TextView msg = Ui.text(a, "جاري التنزيل…", 15, false, android.graphics.Color.BLACK);
        int p = Ui.dp(a, 20);
        msg.setPadding(p, p, p, p);
        final boolean[] cancelled = {false};
        AlertDialog dlg = new AlertDialog.Builder(a).setTitle(title).setView(msg)
                .setNegativeButton("إلغاء", (d, w) -> cancelled[0] = true).setCancelable(false).show();
        new Thread(() -> {
            File out = null;
            try {
                HttpURLConnection con = open(resolve(a, link));
                long total = con.getContentLengthLong();
                String path = con.getURL().getPath();
                String ext = path.contains(".") ? path.substring(path.lastIndexOf('.')) : ".mp3";
                if (ext.length() > 6 || ext.contains("/")) ext = ".mp3";
                AudioItem it = new AudioItem();
                it.category = cat;
                it.ref = ref == null ? "" : ref;
                if (link != null && (link.startsWith("http") || link.startsWith("ia:"))) it.src = link;
                String fname = path.substring(path.lastIndexOf('/') + 1);
                it.title = (title == null || title.isEmpty()) ? Uri.decode(fname).replaceAll("\\.[^.]*$", "") : title;
                File dir = new File(a.getFilesDir(), "audio");
                dir.mkdirs();
                out = new File(dir, it.id + ext);
                long got = 0, lastUi = 0;
                try (InputStream in = con.getInputStream(); OutputStream o = new FileOutputStream(out)) {
                    byte[] b = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(b)) > 0) {
                        if (cancelled[0]) throw new Exception("أُلغي التنزيل");
                        o.write(b, 0, n);
                        got += n;
                        long now = System.currentTimeMillis();
                        if (now - lastUi > 400) {
                            lastUi = now;
                            final long g = got;
                            a.runOnUiThread(() -> msg.setText(total > 0
                                    ? String.format(Locale.US, "جاري التنزيل… %d%%  (%.1f من %.1f م.ب)", g * 100 / total, g / 1e6, total / 1e6)
                                    : String.format(Locale.US, "جاري التنزيل… %.1f م.ب", g / 1e6)));
                        }
                    }
                } finally {
                    con.disconnect();
                }
                it.file = out.getAbsolutePath();
                it.durationMs = probe(out);
                if (it.durationMs <= 0) { out.delete(); throw new Exception("الملف ليس صوتاً صالحاً"); }
                a.runOnUiThread(() -> {
                    try { dlg.dismiss(); } catch (Exception ignored) { }
                    Store.get(a).library.add(it);
                    Store.save(a);
                    android.widget.Toast.makeText(a, "تم حفظ «" + it.title + "» في الهاتف", android.widget.Toast.LENGTH_LONG).show();
                    if (done != null) done.accept(it);
                });
            } catch (Exception e) {
                if (out != null) out.delete();
                a.runOnUiThread(() -> {
                    try { dlg.dismiss(); } catch (Exception ignored) { }
                    if (!cancelled[0]) Ui.info(a, "تعذّر التنزيل", String.valueOf(e.getMessage()));
                });
            }
        }).start();
    }

    // ================================================================ روابط أرشيف الإنترنت
    /**
     * رابط بصيغة ia:المعرّف/اسم الملف يُحوَّل إلى رابط تنزيل حقيقي بعد البحث عن الاسم الدقيق
     * في فهرس المجموعة على archive.org (يتحمّل اختلاف الهمزات والمسافات والتاء المربوطة).
     */
    static boolean wifiOnly(Context c) { return Store.state(c).getBoolean("wifiOnly", false); }

    /** هل الاتصال الحالي غير محدود (Wi-Fi أو كيبل) */
    @SuppressWarnings("deprecation")
    static boolean onWifi(Context c) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && (nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
                    || nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET));
        } catch (Exception e) { return true; }
    }

    static String resolve(Context c, String link) throws Exception {
        if (link == null || !link.startsWith("ia:")) return link;
        String rest = link.substring(3);
        int sl = rest.indexOf('/');
        if (sl <= 0) throw new Exception("رابط غير صالح");
        String id = rest.substring(0, sl), want = rest.substring(sl + 1);
        org.json.JSONArray files = iaFiles(c, id, false);
        org.json.JSONObject hit = pick(files, want);
        if (hit == null) { files = iaFiles(c, id, true); hit = pick(files, want); }
        if (hit == null) throw new Exception("الملف «" + want + "» غير موجود حالياً في المصدر.");
        String direct = hit.optString("url", "");
        if (!direct.isEmpty()) return direct;
        StringBuilder enc = new StringBuilder();
        for (String part : hit.optString("name").split("/")) { if (enc.length() > 0) enc.append('/'); enc.append(Uri.encode(part)); }
        return "https://archive.org/download/" + id + "/" + enc;
    }

    /** مجموعات أرشيف الإنترنت التي يُبحث فيها عن أصوات الأدعية والزيارات */
    static final String[] AUDIO_SOURCES = {"shia_islam_audio_collection_aldirajix"};

    /**
     * قائمة ملفات المجموعة: من النسخة المرفوعة على GitHub أولاً (لأن archive.org محجوب في بعض البلدان)،
     * وإلا من فهرس archive.org نفسه. كل عنصر فيه name، وقد يحوي url مباشراً للنسخة على GitHub.
     */
    static org.json.JSONArray iaFiles(Context c, String id, boolean force) throws Exception {
        try {
            org.json.JSONObject idx = mirrorIndex(c, force);
            if (idx != null) {
                String base = idx.optString("base", "");
                org.json.JSONArray all = idx.optJSONArray("files");
                org.json.JSONArray out = new org.json.JSONArray();
                if (all != null) for (int i = 0; i < all.length(); i++) {
                    org.json.JSONObject f = all.optJSONObject(i);
                    if (f == null || !id.equals(f.optString("src"))) continue;
                    out.put(new org.json.JSONObject().put("name", f.optString("name"))
                            .put("url", base + Uri.encode(f.optString("asset"))));
                }
                if (out.length() > 0) return out;
            }
        } catch (Exception ignored) { }
        return archiveFiles(c, id, force);
    }

    /** فهرس النسخة المرفوعة على GitHub (audio-index.json)، يُحفظ يوماً واحداً */
    static org.json.JSONObject mirrorIndex(Context c, boolean force) {
        String url = BuildConfig.AUDIO_INDEX_URL;
        if (url == null || url.isEmpty()) return null;
        File f = new File(c.getFilesDir(), "audio_index.json");
        if (!force && f.exists() && System.currentTimeMillis() - f.lastModified() < 24L * 3600 * 1000) {
            try { return new org.json.JSONObject(Content.readFile(f)); } catch (Exception ignored) { }
        }
        try {
            String js = Net.get(url);
            org.json.JSONObject o = new org.json.JSONObject(js);
            Content.writeFile(f, js);
            return o;
        } catch (Exception e) {
            try { if (f.exists()) return new org.json.JSONObject(Content.readFile(f)); } catch (Exception ignored) { }
            return null;
        }
    }

    private static org.json.JSONArray archiveFiles(Context c, String id, boolean force) throws Exception {
        File f = new File(c.getFilesDir(), "ia_" + id.replaceAll("[^A-Za-z0-9_.-]", "_") + ".json");
        if (!force && f.exists() && System.currentTimeMillis() - f.lastModified() < 7L * 24 * 3600 * 1000) {
            try { return new org.json.JSONObject(Content.readFile(f)).getJSONArray("files"); } catch (Exception ignored) { }
        }
        String js;
        try { js = Net.get("https://archive.org/metadata/" + id + "/files"); }
        catch (Exception e) { throw new Exception("تعذّر الوصول إلى المكتبة الصوتية. تأكد من الإنترنت، وإن استمر فالمصدر قد يكون محجوباً لدى مزود الخدمة."); }
        org.json.JSONObject o = new org.json.JSONObject(js);
        org.json.JSONArray arr = o.optJSONArray("result");
        if (arr == null) arr = o.optJSONArray("files");
        if (arr == null) throw new Exception("تعذّر قراءة فهرس المصدر");
        Content.writeFile(f, new org.json.JSONObject().put("files", arr).toString());
        return arr;
    }

    private static org.json.JSONObject pick(org.json.JSONArray files, String want) {
        String w = norm(want);
        org.json.JSONObject contains = null;
        for (int i = 0; i < files.length(); i++) {
            org.json.JSONObject j = files.optJSONObject(i);
            if (j == null) continue;
            String n = j.optString("name", "");
            if (!isAudio(n)) continue;
            if (n.equals(want)) return j;
            String nn = norm(n.replaceAll("\\.[^./]*$", ""));
            if (nn.equals(w)) return j;
            if (contains == null && nn.contains(w)) contains = j;
        }
        return contains;
    }

    static boolean isAudio(String n) {
        String l = n.toLowerCase(Locale.US);
        return l.endsWith(".mp3") || l.endsWith(".opus") || l.endsWith(".ogg") || l.endsWith(".m4a") || l.endsWith(".aac") || l.endsWith(".wav");
    }

    /** مفتاح البحث من عنوان النص: الجزء قبل «:» أو «—» أو « - »، بلا (ع) و(ص) و(عج) */
    static String titleKey(String t) {
        String s = t;
        for (String sep : new String[]{":", "—", " - ", "–"}) { int i = s.indexOf(sep); if (i > 0) s = s.substring(0, i); }
        s = s.replaceAll("\\((ع|ص|عج|عليه السلام|عليها السلام)\\)", " ");
        return norm(s);
    }

    /** توحيد الكتابة للمقارنة: بلا تشكيل ولا مسافات ولا أقواس، وتوحيد الألف والياء والتاء المربوطة */
    static String norm(String s) {
        StringBuilder b = new StringBuilder();
        String t = s.replaceAll("\\.(mp3|opus|ogg|m4a|aac|wav)$", "");
        for (char ch : t.toCharArray()) {
            if (ch >= '\u064B' && ch <= '\u065F' || ch == '\u0670' || ch == '\u0640') continue;
            if (Character.isWhitespace(ch) || "()[]-_—–.,،".indexOf(ch) >= 0) continue;
            switch (ch) {
                case 'أ': case 'إ': case 'آ': case 'ٱ': ch = 'ا'; break;
                case 'ة': ch = 'ه'; break;
                case 'ى': case 'ی': case 'ئ': ch = 'ي'; break;
                case 'ؤ': ch = 'و'; break;
                case 'ک': ch = 'ك'; break;
            }
            b.append(Character.toLowerCase(ch));
        }
        return b.toString();
    }

    static HttpURLConnection open(String link) throws Exception {
        URL u = new URL(link);
        for (int i = 0; i < 6; i++) {
            HttpURLConnection con = (HttpURLConnection) u.openConnection();
            con.setInstanceFollowRedirects(false);
            con.setConnectTimeout(20000);
            con.setReadTimeout(60000);
            con.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) JafariMinaret");
            int code = con.getResponseCode();
            if (code >= 300 && code < 400) {
                u = new URL(u, con.getHeaderField("Location"));
                con.disconnect();
                continue;
            }
            if (code != 200) { con.disconnect(); throw new Exception("الخادم ردّ بالرمز " + code); }
            return con;
        }
        throw new Exception("تحويلات كثيرة");
    }

    public static long probe(File f) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(f.getAbsolutePath());
            String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (d != null) return Long.parseLong(d);
        } catch (Exception ignored) {
        } finally {
            try { r.release(); } catch (Exception ignored) { }
        }
        MediaPlayer mp = new MediaPlayer();
        try {
            mp.setDataSource(f.getAbsolutePath());
            mp.prepare();
            return mp.getDuration();
        } catch (Exception e) {
            return 0;
        } finally {
            mp.release();
        }
    }

    /** ملفات المكتبة المرتبطة بمحتوى معيّن */
    public static List<AudioItem> linked(Context c, String ref) {
        List<AudioItem> l = new ArrayList<>();
        for (AudioItem a : Store.get(c).library) if (ref.equals(a.ref)) l.add(a);
        return l;
    }

    // ================================================================ قرّاء القرآن (mp3quran.net)
    public static final class Reciter {
        public String key, name, moshaf, server;
        public Set<Integer> surahs = new HashSet<>();
        public String label() { return name + " — " + moshaf; }
        public String url(int n) { return server + String.format(Locale.US, "%03d.mp3", n); }
    }

    private static final String RECITERS_API = "https://www.mp3quran.net/api/v3/reciters?language=ar";

    /** قائمة القرّاء (من النسخة المحفوظة، أو من الإنترنت إذا لم توجد أو مضى أسبوع). يُستدعى من خيط خلفي. */
    public static List<Reciter> reciters(Context c, boolean forceRefresh) throws Exception {
        File f = new File(c.getFilesDir(), "mp3quran_reciters.json");
        long age = System.currentTimeMillis() - f.lastModified();
        String json = null;
        if (forceRefresh || !f.exists() || age > 7L * 86_400_000L) {
            try {
                json = Net.get(RECITERS_API);
                Content.writeFile(f, json);
            } catch (Exception e) {
                if (!f.exists()) throw new Exception("تحتاج اتصالاً بالإنترنت لجلب قائمة القرّاء أول مرة.");
            }
        }
        if (json == null) json = Content.readFile(f);
        JSONArray rs = new JSONObject(json).getJSONArray("reciters");
        List<Reciter> l = new ArrayList<>();
        for (int i = 0; i < rs.length(); i++) {
            JSONObject r = rs.getJSONObject(i);
            JSONArray ms = r.optJSONArray("moshaf");
            if (ms == null) continue;
            for (int k = 0; k < ms.length(); k++) {
                JSONObject m = ms.getJSONObject(k);
                String server = m.optString("server", "");
                if (!server.startsWith("http")) continue;
                if (!server.endsWith("/")) server += "/";
                Reciter x = new Reciter();
                x.key = r.optInt("id") + ":" + m.optInt("id");
                x.name = r.optString("name");
                x.moshaf = m.optString("name");
                x.server = server;
                for (String s : m.optString("surah_list", "").split(",")) {
                    try { x.surahs.add(Integer.parseInt(s.trim())); } catch (Exception ignored) { }
                }
                l.add(x);
            }
        }
        // رواية حفص أولاً، ثم أبجدياً
        l.sort((a, b) -> {
            boolean ha = a.moshaf.contains("حفص"), hb = b.moshaf.contains("حفص");
            if (ha != hb) return ha ? -1 : 1;
            return a.name.compareTo(b.name);
        });
        return l;
    }
}
