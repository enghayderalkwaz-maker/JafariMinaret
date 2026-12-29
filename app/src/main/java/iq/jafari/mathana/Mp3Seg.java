package iq.jafari.mathana;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * بدايات المقاطع داخل ملف MP3 مكوَّن بوصل ملفات عدة (مثل أجزاء القرآن من ملفات الآيات):
 * كل ملف آية من everyayah يبدأ بإطار معلومات (Info/Xing من LAME) لا صوت فيه،
 * فيُمشى على الإطارات واحداً بعد آخر ويُحسب الزمن بعدد العيّنات، وكل إطار معلومات = بداية آية.
 * النتيجة دقيقة بالملي ثانية، بلا فكّ ترميز ولا اتصال. صنف خالص (بلا أندرويد) ليُختبر على الحاسبة.
 */
final class Mp3Seg {
    private Mp3Seg() { }

    private static final int[] BR1 = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0};
    private static final int[] BR2 = {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0};
    private static final int[] SR1 = {44100, 48000, 32000, 0};

    /** {طول الإطار، العيّنات، معدل العيّنات، موضع وسم Info} أو null إن لم يكن رأس إطار صالحاً */
    static int[] header(byte[] b, int i, int n) {
        if (i + 4 > n) return null;
        int b0 = b[i] & 0xFF, b1 = b[i + 1] & 0xFF, b2 = b[i + 2] & 0xFF, b3 = b[i + 3] & 0xFF;
        if (b0 != 0xFF || (b1 & 0xE0) != 0xE0) return null;
        int ver = (b1 >> 3) & 3, layer = (b1 >> 1) & 3;
        if (ver == 1 || layer != 1) return null;               // Layer III فقط
        int bri = (b2 >> 4) & 15, sri = (b2 >> 2) & 3, pad = (b2 >> 1) & 1;
        if (bri == 0 || bri == 15 || sri == 3) return null;
        boolean v1 = ver == 3;
        int sr = SR1[sri] >> (v1 ? 0 : ver == 2 ? 1 : 2);
        int br = (v1 ? BR1 : BR2)[bri] * 1000;
        int len = (v1 ? 144 : 72) * br / sr + pad;
        if (len < 24) return null;
        boolean mono = ((b3 >> 6) & 3) == 3;
        int side = v1 ? (mono ? 17 : 32) : (mono ? 9 : 17);
        return new int[]{len, v1 ? 1152 : 576, sr, 4 + side};
    }

    private static boolean tagAt(byte[] b, int p, int n) {
        if (p + 4 > n) return false;
        return (b[p] == 'I' && b[p + 1] == 'n' && b[p + 2] == 'f' && b[p + 3] == 'o')
                || (b[p] == 'X' && b[p + 1] == 'i' && b[p + 2] == 'n' && b[p + 3] == 'g');
    }

    /** بدايات المقاطع بالثواني، وآخر عنصر = طول الملف كله. null عند الفشل. */
    static double[] starts(File f) {
        long size = f.length();
        if (size <= 0 || size > 600L * 1024 * 1024) return null;
        try (InputStream in = new BufferedInputStream(new FileInputStream(f), 1 << 16)) {
            byte[] b = new byte[(int) size];
            int off = 0, r;
            while (off < b.length && (r = in.read(b, off, b.length - off)) > 0) off += r;
            return starts(b, off);
        } catch (Throwable e) {
            return null;
        }
    }

    static double[] starts(byte[] b, int n) {
        List<Double> out = new ArrayList<>();
        double t = 0;
        int i = 0;
        while (i < n - 4) {
            int[] h = header(b, i, n);
            // تأكيد أن ما بعده رأس إطار أيضاً (أو نهاية الملف) حتى لا يُخدع ببايتات عابرة
            if (h == null || (i + h[0] < n - 4 && header(b, i + h[0], n) == null && !tagV1(b, i + h[0], n))) { i++; continue; }
            if (tagAt(b, i + h[3], n)) out.add(t);              // إطار معلومات = بداية ملف آية (لا صوت فيه)
            else t += (double) h[1] / h[2];
            i += h[0];
        }
        if (out.isEmpty()) return null;
        double[] r = new double[out.size() + 1];
        for (int k = 0; k < out.size(); k++) r[k] = out.get(k);
        r[out.size()] = t;
        return r;
    }

    /** مدة ملف MP3 واحد بالثواني من عدّ إطاراته الصوتية (بلا اعتماد على المعدّل المعلن)؛ ٠ عند الفشل */
    static double duration(byte[] b) {
        if (b == null) return 0;
        int n = b.length, i = 0, frames = 0;
        double t = 0;
        while (i < n - 4) {
            int[] h = header(b, i, n);
            if (h == null || (i + h[0] < n - 4 && header(b, i + h[0], n) == null && !tagV1(b, i + h[0], n))) { i++; continue; }
            if (!tagAt(b, i + h[3], n)) { t += (double) h[1] / h[2]; frames++; }
            i += h[0];
        }
        return frames > 0 ? t : 0;
    }

    /** وسم ID3v1 («TAG» ١٢٨ بايت) في آخر بعض الملفات */
    private static boolean tagV1(byte[] b, int p, int n) {
        return p + 3 <= n && b[p] == 'T' && b[p + 1] == 'A' && b[p + 2] == 'G';
    }
}
