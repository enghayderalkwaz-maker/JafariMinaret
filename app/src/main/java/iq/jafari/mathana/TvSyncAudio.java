package iq.jafari.mathana;

import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import iq.jafari.mathana.core.Models.AudioItem;

/**
 * توقيت أسطر النص من صوت القارئ نفسه، على هاتف المسؤول (حيث الملفات منزّلة):
 * يفكّ ترميز التسجيل مرة واحدة، ويحسب منحنى العلوّ، ويطابقه بالأسطر عبر {@link TvSync}،
 * ويحفظ النتيجة فلا يُعاد الحساب إلا إن تغيّر الملف أو النص.
 */
final class TvSyncAudio {
    private TvSyncAudio() { }

    private static File dir(Context c) { File d = new File(c.getFilesDir(), "sync"); d.mkdirs(); return d; }

    private static File cacheFile(Context c, AudioItem a, String tx, int n) {
        File f = new File(a.file);
        String key = a.file + "|" + f.length() + "|" + f.lastModified() + "|" + tx + "|" + n + (tx.startsWith("J:") || tx.startsWith("H:") ? "|v2" : tx.startsWith("D:") ? "|v3" : "|v1");   // v3: الأدعية بالمطابقة الآلية   // v2: الأجزاء بالتوقيت الدقيق
        return new File(dir(c), Integer.toHexString(key.hashCode()) + Integer.toHexString(key.length()) + ".txt");
    }

    private static final java.util.LinkedHashMap<String, double[]> W = new java.util.LinkedHashMap<String, double[]>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, double[]> e) { return size() > 24; }
    };

    /** أوزان الأسطر (أو وحدات الأذان) لمفتاح النص — مع ذاكرة صغيرة حتى لا يُقرأ النص نفسه مراراً */
    static synchronized double[] weights(Context c, String tx) {
        if ("A".equals(tx)) return TvSync.adhanUnits();
        double[] w = W.get(tx);
        if (w != null) return w;
        List<String> l = TvProgram.lines(c, tx);
        w = new double[l.size()];
        for (int i = 0; i < w.length; i++) w[i] = TvProgram.weight(l.get(i));
        W.put(tx, w);
        return w;
    }

    /**
     * التوقيت المرمّز للمقطع، أو "" إن لم يتوفر.
     * compute=false: من الذاكرة فقط (لا يُفكّ ترميز في الواجهة الأمامية).
     * out[0] يُعاد فيه عدد الأسطر الذي حُسب عليه التوقيت، وout[1] = 1 إن حُسب الآن (لا من الذاكرة).
     */
    static String timing(Context c, AudioItem a, String tx, boolean compute, int[] out) {
        try {
            if (tx == null || tx.isEmpty() || a.file == null || !new File(a.file).isFile()) return "";
            double[] w = weights(c, tx);
            if (w.length < 2 || w.length > 1500) return "";
            out[0] = w.length;
            File cf = cacheFile(c, a, tx, w.length);
            if (cf.isFile() && cf.length() > 0) return new String(java.nio.file.Files.readAllBytes(cf.toPath()), StandardCharsets.UTF_8).trim();
            // أجزاء القرآن وأحزابه (مكوّنة من ملفات الآيات): توقيت دقيق من حدود ملفات الآيات نفسها، بلا تقدير
            if (tx.startsWith("J:") || tx.startsWith("H:")) {
                String exact = exactParts(a, w.length);
                if (!exact.isEmpty()) {
                    try (FileOutputStream o = new FileOutputStream(cf)) { o.write(exact.getBytes(StandardCharsets.UTF_8)); }
                    return exact;
                }
            }
            // الأدعية من الفهرس: توقيت مستخرج مسبقاً من مطابقة الكلمات مع صوت القارئ (إصدار sync على GitHub)
            if (tx.startsWith("D:") && !a.src.isEmpty() && compute) {
                String al = aligned(c, a, tx, w.length);
                if (!al.isEmpty()) {
                    try (FileOutputStream o = new FileOutputStream(cf)) { o.write(al.getBytes(StandardCharsets.UTF_8)); }
                    return al;
                }
            }
            if (cf.isFile()) return "";
            if (!compute) return "";
            if (out.length > 1) out[1] = 1;
            float[] env = envelope(a.file);
            String enc = "";
            if (env != null) {
                TvSync.Result r = TvSync.align(w, env, 1.5, 0.6);
                if (r != null) enc = TvSync.encode(r);
            }
            // يُحفظ حتى الفشل (نص فارغ) كي لا يُعاد فكّ ترميز ملف لا يصلح كل مرة
            try (FileOutputStream o = new FileOutputStream(cf)) { o.write(enc.getBytes(StandardCharsets.UTF_8)); }
            return enc;
        } catch (Throwable e) {
            return "";
        }
    }

    static final String SYNC_BASE = "https://github.com/enghayderalkwaz-maker/JafariMinaret/releases/download/sync/";

    /**
     * توقيت أسطر الدعاء من ملف المطابقة الآلية (tools/align_duas.py): يُقبل فقط إن كان لنفس التسجيل
     * (رابط المصدر نفسه) ولنفس عدد الأسطر. يُعاد طلبه بعد ٦ ساعات إن لم يوجد بعد.
     */
    static String aligned(Context c, AudioItem a, String tx, int lines) {
        android.content.SharedPreferences sp = c.getSharedPreferences("tvsync", Context.MODE_PRIVATE);
        String miss = "miss_" + tx;
        if (System.currentTimeMillis() - sp.getLong(miss, 0) < 6 * 3600_000L) return "";
        try {
            java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL(SYNC_BASE + tx.substring(2) + ".json").openConnection();
            h.setConnectTimeout(15000);
            h.setReadTimeout(20000);
            h.setInstanceFollowRedirects(true);
            if (h.getResponseCode() != 200) { sp.edit().putLong(miss, System.currentTimeMillis()).apply(); return ""; }
            String body;
            try (java.io.InputStream in = h.getInputStream()) { body = Store.readAll(in); }
            org.json.JSONObject j = new org.json.JSONObject(body);
            org.json.JSONArray st = j.optJSONArray("starts");
            if (!a.src.equals(j.optString("u")) || j.optInt("n") != lines || st == null || st.length() != lines) {
                sp.edit().putLong(miss, System.currentTimeMillis()).apply();
                return "";
            }
            TvSync.Result r = new TvSync.Result();
            r.starts = new double[lines];
            for (int i = 0; i < lines; i++) r.starts[i] = st.getLong(i) / 1000.0;
            r.end = j.optLong("end") / 1000.0;
            if (r.end <= r.starts[lines - 1]) r.end = a.durationMs > 0 ? a.durationMs / 1000.0 : r.starts[lines - 1] + 5;
            return TvSync.encode(r);
        } catch (Exception e) {
            return "";
        }
    }

    /** توقيت الجزء/الحزب من إطارات المعلومات في بداية كل ملف آية (انظر {@link Mp3Seg})، أو "" */
    static String exactParts(AudioItem a, int lines) {
        double[] st = Mp3Seg.starts(new File(a.file));
        if (st == null || st.length - 1 != lines) return "";
        TvSync.Result r = new TvSync.Result();
        r.starts = java.util.Arrays.copyOf(st, lines);
        r.end = st[lines];
        return TvSync.encode(r);
    }

    /** حفظ توقيت معروف مسبقاً (مثل أجزاء القرآن المكوّنة من ملفات الآيات) فيُستعمل بدل التقدير */
    static void store(Context c, AudioItem a, String tx, int n, String enc) {
        try (FileOutputStream o = new FileOutputStream(cacheFile(c, a, tx, n))) { o.write(enc.getBytes(StandardCharsets.UTF_8)); }
        catch (Exception ignored) { }
    }

    /** منحنى العلوّ (ديسيبل لكل ٥٠ ملي ثانية) بفكّ ترميز الملف كاملاً — أسرع من زمن التشغيل بكثير */
    static float[] envelope(String path) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec dec = null;
        try {
            ex.setDataSource(path);
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) { ex.selectTrack(i); fmt = f; break; }
            }
            if (fmt == null) return null;
            int sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE), ch = Math.max(1, fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
            int enc = AudioFormat.ENCODING_PCM_16BIT;
            long durUs = fmt.containsKey(MediaFormat.KEY_DURATION) ? fmt.getLong(MediaFormat.KEY_DURATION) : 0;
            dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
            dec.configure(fmt, null, null, 0);
            dec.start();
            int cap = durUs > 0 ? (int) Math.min(200_000, durUs / 50_000 + 64) : 40_000;
            float[] env = new float[cap];
            int nf = 0;
            double acc = 0;
            long cnt = 0, per = Math.max(1, (long) (sr * TvSync.FR)) * ch;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inEos = false;
            long deadline = System.currentTimeMillis() + 8 * 60_000L;
            while (System.currentTimeMillis() < deadline) {
                if (!inEos) {
                    int ii = dec.dequeueInputBuffer(5000);
                    if (ii >= 0) {
                        ByteBuffer ib = dec.getInputBuffer(ii);
                        int n = ib == null ? -1 : ex.readSampleData(ib, 0);
                        if (n < 0) { dec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inEos = true; }
                        else { dec.queueInputBuffer(ii, 0, n, ex.getSampleTime(), 0); ex.advance(); }
                    }
                }
                int oi = dec.dequeueOutputBuffer(info, 5000);
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = dec.getOutputFormat();
                    sr = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    ch = Math.max(1, of.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
                    if (of.containsKey(MediaFormat.KEY_PCM_ENCODING)) enc = of.getInteger(MediaFormat.KEY_PCM_ENCODING);
                    per = Math.max(1, (long) (sr * TvSync.FR)) * ch;
                } else if (oi >= 0) {
                    ByteBuffer ob = dec.getOutputBuffer(oi);
                    if (ob != null && info.size > 0) {
                        ob.position(info.offset);
                        ob.limit(info.offset + info.size);
                        ob.order(ByteOrder.LITTLE_ENDIAN);
                        boolean flt = enc == AudioFormat.ENCODING_PCM_FLOAT;
                        int samples = flt ? info.size / 4 : info.size / 2;
                        for (int k = 0; k < samples; k++) {
                            double v = flt ? ob.getFloat() * 32767.0 : ob.getShort();
                            acc += v * v;
                            if (++cnt >= per) {
                                if (nf == env.length) env = java.util.Arrays.copyOf(env, env.length * 2);
                                env[nf++] = (float) (20 * Math.log10(Math.sqrt(acc / cnt) + 1));
                                acc = 0;
                                cnt = 0;
                            }
                        }
                    }
                    dec.releaseOutputBuffer(oi, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                }
            }
            return nf < 40 ? null : java.util.Arrays.copyOf(env, nf);
        } finally {
            if (dec != null) { try { dec.stop(); } catch (Exception ignored) { } try { dec.release(); } catch (Exception ignored) { } }
            ex.release();
        }
    }
}
