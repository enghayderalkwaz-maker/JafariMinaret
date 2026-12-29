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
        String key = a.file + "|" + f.length() + "|" + f.lastModified() + "|" + tx + "|" + n + (tx.startsWith("J:") || tx.startsWith("H:") ? "|v2" : tx.startsWith("D:") ? "|v4" : "A".equals(tx) ? "|v6" : tx.startsWith("Q:") ? "|v5" : "|v1");   // v6: الأذان بمطابقة الأنفاس   // v5: السور بتوقيت mp3quran الدقيق   // v4: الأدعية والأذان بالمطابقة الآلية (والتقدير في ملف منفصل)   // v2: الأجزاء بالتوقيت الدقيق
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
            String alId0 = alignId(a, tx);
            if (cf.isFile() && cf.length() > 0) {
                // التوقيت المطابَق آلياً قد يُحسَّن على GitHub: يُراجَع كل ثلاثة أيام
                if (alId0 != null && compute && !a.src.isEmpty()
                        && System.currentTimeMillis() - cf.lastModified() > 3 * 86_400_000L) {
                    String al = aligned(c, a, alId0, w.length, new File(cf.getPath() + ".pre"));
                    if (!al.isEmpty()) { writeX(cf, al); return al; }
                    cf.setLastModified(System.currentTimeMillis());
                }
                return read(cf);
            }
            // أجزاء القرآن وأحزابه (مكوّنة من ملفات الآيات): توقيت دقيق من حدود ملفات الآيات نفسها، بلا تقدير
            if (tx.startsWith("J:") || tx.startsWith("H:")) {
                String exact = exactParts(a, w.length);
                if (!exact.isEmpty()) {
                    writeX(cf, exact);
                    return exact;
                }
            }
            // الأدعية والأذان من الفهرس: توقيت مستخرج مسبقاً من مطابقة الكلمات مع الصوت (إصدار sync على GitHub)
            String alId = alignId(a, tx);
            if (alId != null && !a.src.isEmpty() && compute) {
                String al = aligned(c, a, alId, w.length, new File(cf.getPath() + ".pre"));
                if (!al.isEmpty()) {
                    writeX(cf, al);
                    return al;
                }
            }
            // السور من mp3quran.net: وقت كل آية منشور في الموقع نفسه لمئات القرّاء
            boolean qx = tx.startsWith("Q:") && QuranTiming.supported(a);
            if (qx && compute) {
                int sn = Integer.parseInt(tx.substring(2));
                String q = QuranTiming.timing(c, a, sn, w.length, Content.surahAyat(c, sn).length);
                if (!q.isEmpty()) {
                    writeX(cf, q);
                    return q;
                }
            }
            // التقدير من وقفات الصوت: في ملف منفصل، فإن ظهر التوقيت الدقيق لاحقاً حلّ محله
            File ef = alId != null || qx ? new File(cf.getPath() + ".e") : cf;
            if (ef.isFile()) return read(ef);
            if (!compute) return "";
            if (out.length > 1) out[1] = 1;
            float[] env = envelope(a.file);
            String enc = "";
            if (env != null) {
                TvSync.Result r = TvSync.align(w, env, 1.5, 0.6);
                if (r != null) enc = TvSync.encode(r);
            }
            // يُحفظ حتى الفشل (نص فارغ) كي لا يُعاد فكّ ترميز ملف لا يصلح كل مرة
            write(ef, enc);
            if (ef == cf) new File(cf.getPath() + ".x").delete();
            return enc;
        } catch (Throwable e) {
            return "";
        }
    }

    /** هل يمكن أن يتوفر لهذا المقطع توقيت دقيق لم يُجلب بعد (مطابقة آلية أو توقيت mp3quran) */
    static boolean mayImprove(Context c, AudioItem a, String tx) {
        try {
            if (tx == null || tx.isEmpty() || a.file == null || !new File(a.file).isFile()) return false;
            if (alignId(a, tx) == null && !(tx.startsWith("Q:") && QuranTiming.supported(a))) return false;
            File cf = cacheFile(c, a, tx, weights(c, tx).length);
            return !(cf.isFile() && cf.length() > 0);
        } catch (Throwable e) {
            return false;
        }
    }

    /** يحفظ توقيتاً دقيقاً (لا تقديراً)، مع علامة تُخفي أزرار التصحيح عند المسؤول */
    private static void writeX(File cf, String s) throws java.io.IOException {
        write(cf, s);
        write(new File(cf.getPath() + ".x"), "1");
    }

    /** هل توقيت هذا المقطع دقيق (من ملفات الآيات، أو mp3quran، أو المطابقة الآلية) فلا حاجة لتصحيحه يدوياً */
    static boolean isExact(Context c, AudioItem a, String tx) {
        try {
            if (tx == null || tx.isEmpty() || a.file == null || !new File(a.file).isFile()) return false;
            File cf = cacheFile(c, a, tx, weights(c, tx).length);
            if (new File(cf.getPath() + ".x").isFile()) return true;
            // الأدعية والأذان والسور: ملف التوقيت الرئيسي لا يحوي إلا الدقيق (التقدير في ملف .e)،
            // ومنها ما حُفظ في 3.0.8 قبل وجود العلامة
            return (alignId(a, tx) != null || (tx.startsWith("Q:") && QuranTiming.supported(a)))
                    && cf.isFile() && cf.length() > 0;
        } catch (Throwable e) {
            return false;
        }
    }

    private static String read(File f) throws java.io.IOException {
        return new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim();
    }

    private static void write(File f, String s) throws java.io.IOException {
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(s.getBytes(StandardCharsets.UTF_8)); }
    }

    /** اسم ملف المطابقة الآلية للمقطع: الدعاء بمعرّفه، والأذان بـ M-<المؤذن>؛ أو null إن لم يكن من الفهرس */
    static String alignId(AudioItem a, String tx) {
        if (tx.startsWith("D:")) return tx.substring(2);
        if ("A".equals(tx) && a.ref != null && a.ref.startsWith("M:") && a.ref.length() > 2) return "M-" + a.ref.substring(2);
        return null;
    }

    /**
     * ما يسبق الأذان في التسجيل (كالصلاة على محمد وآل محمد أو آية) بتوقيته: «ملي ثانية|النص» مفصولة بـ ~،
     * أو "" إن لم يُكشف شيء. يُقرأ مما حفظته المطابقة الآلية.
     */
    static String preamble(Context c, AudioItem a, String tx) {
        try {
            if (!"A".equals(tx) || a.file == null || !new File(a.file).isFile()) return "";
            File f = new File(cacheFile(c, a, tx, TvSync.adhanUnits().length).getPath() + ".pre");
            return f.isFile() ? read(f) : "";
        } catch (Throwable e) {
            return "";
        }
    }

    static final String SYNC_BASE = "https://github.com/enghayderalkwaz-maker/JafariMinaret/releases/download/sync/";

    /**
     * توقيت أسطر الدعاء من ملف المطابقة الآلية (tools/align_duas.py): يُقبل فقط إن كان لنفس التسجيل
     * (رابط المصدر نفسه) ولنفس عدد الأسطر. يُعاد طلبه بعد ٦ ساعات إن لم يوجد بعد.
     */
    static String aligned(Context c, AudioItem a, String id, int lines, File preOut) {
        String r = alignedOne(c, a, id, lines, preOut);
        // تسجيل نُزّل بالبحث في المكتبة الصوتية (ليس في الفهرس): ملف مطابقته باسم مشتق من رابطه
        if (r.isEmpty() && !id.startsWith("M-") && a.src != null && !a.src.isEmpty()) r = alignedOne(c, a, "u-" + srcHash(a.src) + "-" + id, lines, preOut);
        return r;
    }

    /** أول ١٢ حرفاً من SHA-1 لرابط التسجيل (تُحسب بالطريقة نفسها في tools/align_duas.py) */
    static String srcHash(String src) {
        try {
            byte[] d = java.security.MessageDigest.getInstance("SHA-1").digest(src.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 6; i++) b.append(String.format(java.util.Locale.US, "%02x", d[i] & 0xff));
            return b.toString();
        } catch (Exception e) {
            return "0";
        }
    }

    private static String alignedOne(Context c, AudioItem a, String id, int lines, File preOut) {
        android.content.SharedPreferences sp = c.getSharedPreferences("tvsync", Context.MODE_PRIVATE);
        String miss = "miss_" + id;
        if (System.currentTimeMillis() - sp.getLong(miss, 0) < 6 * 3600_000L) return "";
        try {
            java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL(SYNC_BASE + java.net.URLEncoder.encode(id, "UTF-8") + ".json").openConnection();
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
            // مقدمة الأذان (إن وُجدت): تُحفظ بجانب التوقيت
            org.json.JSONArray pre = j.optJSONArray("pre");
            if (preOut != null) {
                StringBuilder b = new StringBuilder();
                for (int i = 0; pre != null && i < pre.length() && i < 6; i++) {
                    org.json.JSONObject p = pre.optJSONObject(i);
                    if (p == null) continue;
                    String t = p.optString("t").replace("~", " ").replace("|", " ").trim();
                    if (t.isEmpty() || t.length() > 120) continue;
                    if (b.length() > 0) b.append('~');
                    b.append(Math.max(0, p.optLong("s"))).append('|').append(t);
                }
                write(preOut, b.toString());
            }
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
        try { writeX(cacheFile(c, a, tx, n), enc); }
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
