#!/usr/bin/env python3
"""
مطابقة كتابة الأدعية والزيارات مع صوت القارئ تلقائياً (Forced Alignment)، مرة واحدة لكل تسجيل في الفهرس.
يعمل داخل GitHub Actions (انظر .github/workflows/align.yml): ينزّل التسجيل من إصدار audio، ويأخذ نصّ الدعاء
من app/src/main/assets/duas.json بالأسطر نفسها التي تعرضها الشاشة، ثم يحدّد نموذجُ تمييز الكلام (MMS) متى
نطق القارئ كل كلمة، فيُستخرج وقت بداية كل سطر. ما يضيفه القارئ مما ليس في النص (كالصلاة على محمد وآل محمد)
يُتجاوز تلقائياً (رموز * بين الكلمات).
الناتج: sync/<المعرّف>.json في إصدار sync، يقرؤه التطبيق ويستعمله بدل التقدير من وقفات القارئ.
"""
import json, os, re, shutil, subprocess, sys, time, unicodedata, urllib.parse, urllib.request

TAG = "sync"
REPO = os.environ["GITHUB_REPOSITORY"]
UA = {"User-Agent": "JafariMinaret-align/1.0"}
ONLY = os.environ.get("ONLY", "").split(",") if os.environ.get("ONLY") else []
FORCE = os.environ.get("FORCE") == "1"
BUDGET = float(os.environ.get("BUDGET_MIN", "300")) * 60   # يتوقف قبل حدّ GitHub، والتشغيل التالي يكمل


def sh(*a, check=True):
    return subprocess.run(a, check=check, capture_output=True, text=True)


def fetch(url, dest=None, tries=4):
    for i in range(tries):
        try:
            req = urllib.request.Request(url, headers=UA)
            with urllib.request.urlopen(req, timeout=180) as r:
                if dest is None:
                    return r.read()
                with open(dest, "wb") as f:
                    while True:
                        b = r.read(1 << 20)
                        if not b:
                            break
                        f.write(b)
                return True
        except Exception as e:
            print(f"  محاولة {i + 1} فشلت: {e}", flush=True)
            time.sleep(5 * (i + 1))
    raise RuntimeError("تعذر التنزيل: " + url)


def lines_of(item):
    """أسطر الدعاء كما تعرضها الشاشة (TvProgram.lines): كتل النص العربي غير الفارغة"""
    return [t.strip() for typ, t in item.get("b", []) if typ in ("a", "") and t and t.strip()]


REPEAT_WORDS = {"عشر مرات": 10, "عشرة مرات": 10, "سبع مرات": 7, "ثلاث مرات": 3, "مئة مرة": 100, "مائة مرة": 100}


def repeats_of(item):
    """كم مرة يُقرأ كل سطر: الأسطر بعد ملاحظة مثل «كرر … عشر مرات» حتى الملاحظة التالية"""
    out, k = [], 1
    for typ, t in item.get("b", []):
        if typ == "n":
            k = 1
            for w, n in REPEAT_WORDS.items():
                if w in (t or "") and ("كرر" in t or "كرّر" in t or "تكرر" in t):
                    k = n
        elif typ in ("a", "") and t and t.strip():
            out.append(k if k <= 12 else 1)
    return out


ARABIC = set(chr(c) for c in range(0x0621, 0x064B)) | set(chr(c) for c in range(0x0671, 0x06D4))


def words_of(line):
    """كلمات السطر التي فيها حرف عربي واحد على الأقل (تُستبعد الرموز والأرقام المنفردة)"""
    return [w for w in line.split() if any(ch in ARABIC for ch in w)]


def clean_word(w):
    """الكلمة بتشكيلها (يعين على النطق) بلا تطويل ولا علامات المصحف"""
    w = unicodedata.normalize("NFC", w)
    return "".join(ch for ch in w if not (ord(ch) == 0x0640 or 0x06D6 <= ord(ch) <= 0x06ED or 0xE000 <= ord(ch) <= 0xF8FF))


def romanize(w):
    from ctc_forced_aligner import text_normalize, get_uroman_tokens
    t = get_uroman_tokens([text_normalize(clean_word(w), "ara")], "ara")
    return t[0].strip() if t else ""


def align_block(em, stride, toks, tok):
    """مطابقة كلمات مقطع (رموزها مفصولة بمسافات) مع جزء من الصوت. يعيد [(بداية، نهاية)] بالثواني لكل كلمة"""
    from ctc_forced_aligner import get_alignments, get_spans, postprocess_results
    tokens = []
    for t in toks:
        tokens += ["<star>", t]          # * قبل كل كلمة: يسمح بما يضيفه القارئ مما ليس في النص
    tokens.append("<star>")              # وفي النهاية: يمتص بقية الصوت بعد آخر كلمة في المقطع
    text = [x if x == "<star>" else "w" for x in tokens]
    if em.shape[0] < need_frames(toks):
        return None                      # الصوت أقصر من النص: المكتبة تنهار (bad_alloc) فلا نستدعيها
    segments, scores, blank = get_alignments(em, tokens, tok)
    spans = get_spans(tokens, segments, blank)
    res = postprocess_results(text, spans, stride, scores)
    return [(r["start"], r["end"], r["score"]) for r in res]


def need_frames(toks):
    """أقل عدد إطارات يكفي لرموز المقطع (حرف لكل إطار + * + فواصل التكرار) مع هامش"""
    n = sum(len(t.split()) for t in toks) + 2 * len(toks) + 1
    return int(n * 1.3) + 20


MAX_WIN = 600.0   # أطول نافذة صوت لمقطع واحد (١٠ دقائق)


def align_lines(em, stride, lines, tok, block=12, log=print):
    """
    مطابقة طويلة على مقاطع متتالية: كل ١٢ سطراً تُطابق مع نافذة صوت تبدأ حيث انتهى المقطع السابق،
    طولها ضعف المدة المتوقعة (وتُوسَّع إن ضاقت). هكذا لا تحتاج الذاكرة لمطابقة ساعة كاملة دفعة واحدة،
    ولا يتراكم الخطأ لأن كل مقطع يبدأ من نهاية فعلية.
    """
    per_line = []
    for l in lines:
        ws = []
        for w in words_of(l):
            r = romanize(w)
            if r:
                ws.append(r)
        per_line.append(ws)
    fps = 1000.0 / stride
    total_frames = em.shape[0]
    total_chars = sum(len(w.replace(" ", "")) for ws in per_line for w in ws) or 1
    sec_per_char = max(0.05, min(0.4, (total_frames / fps) / total_chars))   # تقدير أولي، يُصحَّح من المقاطع
    starts = [None] * len(lines)
    pos = 0                                                                 # الإطار الحالي
    i, ends = 0, 0.0
    while i < len(lines):
        j = min(len(lines), i + block)
        toks = [w for k in range(i, j) for w in per_line[k]]
        if not toks:
            i = j
            continue
        chars = sum(len(t.replace(" ", "")) for t in toks)
        win = min(MAX_WIN, max(45.0, 2.0 * chars * sec_per_char) + 10)
        last = j == len(lines)
        r = None
        for attempt in range(4):
            # النافذة محدودة دائماً (حتى للمقطع الأخير): ذاكرة المطابقة تكبر بطول الصوت × طول النص
            f1 = min(total_frames, pos + max(int(win * fps), need_frames(toks)))
            if f1 - pos < need_frames(toks):
                break                                                      # ما بقي من الصوت لا يتسع لهذا النص
            r = align_block(em[pos:f1], stride, toks, tok)
            used = r[-1][1] if r else 0
            if used < 0.85 * (f1 - pos) / fps or f1 >= total_frames or win >= MAX_WIN:
                break
            win = min(MAX_WIN, win * 1.7)                                  # النافذة ضيّقة: توسيع وإعادة
        if not r:
            break
        off = pos / fps
        w = 0
        got = {}
        for k in range(i, j):
            if per_line[k]:
                got[k] = off + r[w][0]
                w += len(per_line[k])
        end_word = r[-1][1] + off
        dur = end_word - (off + r[0][0])
        if dur > 1:
            sec_per_char = 0.6 * sec_per_char + 0.4 * (dur / chars)
        ends = end_word
        if last:
            for k, v in got.items():
                starts[k] = v
            break
        # تداخل: آخر سطرين في المقطع لا يُعتمدان؛ يبدأ المقطع التالي منهما (قد تلتبس نهاية النافذة بما بعدها)
        keep = max(i + 1, j - 2)
        for k, v in got.items():
            if k < keep:
                starts[k] = v
        nxt = next((got[k] for k in range(keep, j) if k in got), end_word)
        pos = max(pos + 1, int(max(0.0, nxt - 0.5) * fps))
        i = keep
    # أسطر بقيت بلا توقيت في النهاية (النص أطول مما قُرئ): تُوزَّع على ما بقي من الصوت
    audio_end = total_frames / fps
    tail = [k for k in range(len(starts)) if starts[k] is None and any(starts[m] is None for m in range(k, len(starts)))]
    known = [k for k in range(len(starts)) if starts[k] is not None]
    if tail and known and tail[0] > known[-1]:
        a = starts[known[-1]]
        step = max(0.5, (audio_end - a) / (len(starts) - known[-1]))
        for n, k in enumerate(range(known[-1] + 1, len(starts)), 1):
            starts[k] = min(audio_end, a + n * step)
        ends = max(ends, audio_end - 0.3)
    # الأسطر بلا كلمات تأخذ وقت ما قبلها، والتوقيت تصاعدي دائماً
    lastv = 0.0
    for k in range(len(starts)):
        if starts[k] is None:
            starts[k] = lastv
        starts[k] = max(starts[k], lastv)
        lastv = starts[k]
    return [max(0.0, s - 0.12) for s in starts], ends + 0.3


# ================================================================ الأذان
# فصول الأذان بتكرارها (٢٠ وحدة) — بالترتيب نفسه في التطبيق (TvProgram.ADHAN / ADHAN_REP)
ADHAN = ["اللهُ أكبر", "أشهدُ أنْ لا إلهَ إلّا الله", "أشهدُ أنَّ محمّداً رسولُ الله", "أشهدُ أنَّ عليّاً وليُّ الله",
         "حيَّ على الصلاة", "حيَّ على الفلاح", "حيَّ على خيرِ العمل", "اللهُ أكبر", "لا إلهَ إلّا الله"]
ADHAN_REP = [4, 2, 2, 2, 2, 2, 2, 2, 2]

# ما يسبق الأذان عادة في التسجيلات: يُكشف أيّها قيل فعلاً، ويُعرض على الشاشة بتوقيته
PRE = [
    ("أعوذُ باللهِ من الشيطانِ الرجيم", "أعوذ بالله من الشيطان الرجيم"),
    ("بسمِ اللهِ الرحمنِ الرحيم", "بسم الله الرحمن الرحيم"),
    ("إنَّ اللهَ وملائكتَهُ يُصلّونَ على النبيّ، يا أيُّها الذينَ آمنوا صلّوا عليهِ وسلِّموا تسليماً",
     "إن الله وملائكته يصلون على النبي يا أيها الذين آمنوا صلوا عليه وسلموا تسليما"),
    ("اللهمَّ صلِّ على محمّدٍ وآلِ محمّد وعجِّلْ فرجَهم", "اللهم صل على محمد وآل محمد وعجل فرجهم"),
    ("اللهمَّ صلِّ على محمّدٍ وآلِ محمّد", "اللهم صل على محمد وآل محمد"),
    ("وإذا ناديتُم إلى الصلاةِ اتّخذوها هُزُواً ولَعِباً", "وإذا ناديتم إلى الصلاة اتخذوها هزوا ولعبا"),
    ("يا أيُّها الذينَ آمنوا إذا نُوديَ للصلاةِ من يومِ الجمعةِ فاسعَوا إلى ذكرِ الله",
     "يا أيها الذين آمنوا إذا نودي للصلاة من يوم الجمعة فاسعوا إلى ذكر الله"),
    ("سبحانَ اللهِ والحمدُ للهِ ولا إلهَ إلّا اللهُ واللهُ أكبر", "سبحان الله والحمد لله ولا إله إلا الله والله أكبر"),
]



# ---------------------------------------------------------------- مطابقة الأذان بالأنفاس
# المؤذن يمدّ الحروف بالنغم فتضعف المطابقة الحرفية الطويلة. لكن الأذان يُقال نَفَساً نَفَساً:
# كل فصل (أو فصلان من التكبير) في نفس واحد، بينها سكتات واضحة. فنقطّع الصوت إلى أنفاس من شدّته،
# ثم نختار أي فصل يقع في كل نفس بالترتيب، بأن نقيس مدى مطابقة كل فصل لكل نفس على حدة.

def breaths(wav, sr=16000):
    """مقاطع الصوت المسموع (بداية، نهاية) بالثواني"""
    import numpy as np
    hop = sr // 100
    n = len(wav) // hop
    if n < 10:
        return []
    fr = np.asarray(wav[:n * hop], dtype=np.float32).reshape(n, hop)
    db = 20 * np.log10(np.sqrt((fr ** 2).mean(axis=1) + 1e-9) + 1e-6)
    db = np.convolve(db, np.ones(5) / 5, "same")
    best = []
    # التسجيلات ذات الصدى أو الضجيج لا تنزل فيها السكتات كثيراً: يُرفع الحدّ حتى تظهر الأنفاس
    for drop in (25, 20, 16, 12, 9):
        sp = db > np.percentile(db, 95) - drop
        segs, i = [], 0
        while i < n:
            if sp[i]:
                j = i
                while j < n and sp[j]:
                    j += 1
                segs.append([i / 100.0, j / 100.0])
                i = j
            else:
                i += 1
        out = []
        for a, b in segs:
            if out and a - out[-1][1] < 0.25:
                out[-1][1] = b
            else:
                out.append([a, b])
        out = [(a, b) for a, b in out if b - a > 0.3]
        if len(out) > len(best):
            best = out
        if len(out) >= 14:
            break
    return best


def _ids(tok, toks):
    d = {k.lower(): v for k, v in tok.get_vocab().items()}
    return [d[c] for c in " ".join(toks).split(" ") if c in d], d.get("<blank>", tok.pad_token_id)


def phrase_fit(em, stride, a, b, toks, tok, c):
    """كلفة وقوع العبارة (مكررة c مرة) في الصوت بين a و b ثانية: كم تقلّ احتمالية المسار المفروض
    عن أفضل قراءة حرة، لكل إطار. يعيد (الكلفة الكلية، [بداية كل تكرار بالثواني]) أو None"""
    import numpy as np
    from ctc_forced_aligner.ctc_aligner import align_sequences
    fps = 1000.0 / stride
    f0, f1 = max(0, int(a * fps)), min(em.shape[0], int(b * fps))
    ids1, blank = _ids(tok, toks)
    if not ids1:
        return None
    ids = ids1 * c
    lp = np.ascontiguousarray(em[f0:f1, :-1], dtype=np.float32)
    T = lp.shape[0]
    if T < len(ids) * 1.3 + 10:
        return None
    path, _ = align_sequences(lp[None], np.asarray([ids], dtype=np.int64), blank)
    path = path[0]
    forced = float(lp[np.arange(T), path].sum())
    free = float(lp.max(axis=1).sum())
    # أول إطار لكل رمز من رموز الهدف: لمعرفة بداية كل تكرار داخل النفس الواحد
    first, pos, prev = {}, -1, blank
    for f, t in enumerate(path):
        t = int(t)
        if t != blank and t != prev:
            pos += 1
            first.setdefault(pos, f)
        prev = t
    reps = [a] + [f0 / fps + first.get(r * len(ids1), 0) / fps for r in range(1, c)]
    return free - forced, reps


SKIP_EDGE = 1.4   # كلفة الإطار لنفس خارج الأذان (مقدمة أو دعاء بعده)
SKIP_MID = 3.0    # كلفة إطار نفس يُترك وسط الأذان (سعال، صدى…)


def align_adhan(em, stride, wav, tok, log=print):
    """يعيد (بدايات الوحدات العشرين بالثواني، النهاية) أو None إن لم يصلح التقطيع"""
    segs = breaths(wav)
    U = sum(ADHAN_REP)
    unit_ph = [i for i in range(len(ADHAN)) for _ in range(ADHAN_REP[i])]
    if len(segs) < 6:
        log(f"  الأنفاس: {len(segs)} فقط — تُستعمل المطابقة العامة")
        return None
    ph_toks = [[r for r in (romanize(w) for w in words_of(t)) if r] for t in ADHAN]
    fps = 1000.0 / stride
    n = len(segs)
    INF = float("inf")
    cache = {}

    def fit(i, k, p, c):
        key = (i, k, p, c)
        if key not in cache:
            a, b = segs[i][0] - 0.15, segs[i + k - 1][1] + 0.15
            cache[key] = phrase_fit(em, stride, max(0.0, a), b, ph_toks[p], tok, c)
        return cache[key]

    dp = [[INF] * (U + 1) for _ in range(n + 1)]
    bk = [[None] * (U + 1) for _ in range(n + 1)]
    dp[0][0] = 0.0
    for i in range(n):
        ln = (segs[i][1] - segs[i][0]) * fps
        for u in range(U + 1):
            cur = dp[i][u]
            if cur == INF:
                continue
            sk = cur + (SKIP_EDGE if u in (0, U) else SKIP_MID) * ln
            if sk < dp[i + 1][u]:
                dp[i + 1][u], bk[i + 1][u] = sk, (i, u, "skip", None)
            if u == U:
                continue
            p = unit_ph[u]
            left = 0                                   # ما بقي من تكرار هذا الفصل
            for x in unit_ph[u:]:
                if x != p:
                    break
                left += 1
            for k in (1, 2, 3):
                if i + k > n:
                    break
                for c in range(1, min(4, left) + 1):
                    r = fit(i, k, p, c)
                    if r is None:
                        continue
                    cost = cur + r[0] + (k - 1) * 8 + (c - 1) * 4
                    if cost < dp[i + k][u + c]:
                        dp[i + k][u + c], bk[i + k][u + c] = cost, (i, u, "fit", (k, c, r[1]))
    if dp[n][U] == INF:
        log(f"  الأنفاس: تعذّر ترتيب الفصول على {n} نفساً — تُستعمل المطابقة العامة")
        return None
    starts, i, u = [0.0] * U, n, U
    used = []
    while i > 0:
        pi, pu, kind, info = bk[i][u]
        if kind == "fit":
            k, c, reps = info
            for r in range(c):
                starts[pu + r] = max(0.0, reps[r] - (0.05 if r == 0 else 0.1))
            used.append((pi, k, c))
        i, u = pi, pu
    used.reverse()
    log("  الأنفاس: " + " ".join(f"{segs[pi][0]:.1f}" + (f"×{c}" if c > 1 else "") + (f"+{k - 1}" if k > 1 else "")
                               for pi, k, c in used) + f"  (من {n} نفساً)")
    last = used[-1]
    end = segs[last[0] + last[1] - 1][1]
    return starts, end


def adhan_lines():
    return [ADHAN[i] for i in range(len(ADHAN)) for _ in range(ADHAN_REP[i])]


def roman_str(text):
    return "".join(romanize(w).replace(" ", "") for w in words_of(text))


def greedy(em, tok):
    """قراءة تقريبية للصوت (أكثر حرف احتمالاً لكل إطار) بالحروف اللاتينية التي يستعملها النموذج"""
    import numpy as np
    voc = {v: k.lower() for k, v in tok.get_vocab().items()}
    blank = next((i for i, k in voc.items() if k in ("<blank>", "<pad>")), 0)
    ids = np.argmax(em[:, :-1], axis=1)          # العمود الأخير لرمز * (ليس حرفاً)
    out, last = [], -1
    for i in ids:
        i = int(i)
        if i != last and i != blank:
            ch = voc.get(i, "")
            if len(ch) == 1 and ch.isalpha():
                out.append(ch)
        last = i
    return "".join(out)


def find_pre(em, stride, end_s, tok, log=print):
    """أيّ عبارات المقدمة قيلت قبل أول «الله أكبر»، وبأي ترتيب ووقت. يعيد [(النص المعروض، البداية بالثواني)]"""
    import difflib
    fps = 1000.0 / stride
    f1 = int(end_s * fps)
    if end_s < 2.5 or f1 < 50:
        return []
    g = greedy(em[:f1], tok)
    log(f"  المقدمة ({end_s:.1f} ث): {g[:120]}")
    found = []
    for disp, plain in PRE:
        c = roman_str(plain)
        if len(c) < 6 or not g:
            continue
        best, at = 0.0, 0
        L = len(c)
        for i in range(0, max(1, len(g) - L // 2), 2):
            r = difflib.SequenceMatcher(None, c, g[i:i + L]).ratio()
            if r > best:
                best, at = r, i
        if best >= 0.6:
            found.append((best, at, at + L, disp, plain))
    # الأطول أولاً عند التداخل (الصلاة مع «وعجل فرجهم» تغلب الصلاة وحدها)
    found.sort(key=lambda x: (-x[0] * min(1.0, (x[2] - x[1]) / 30.0)))
    keep = []
    for f in found:
        if all(f[2] <= k[1] or f[1] >= k[2] for k in keep):
            keep.append(f)
    keep.sort(key=lambda x: x[1])
    if not keep:
        return []
    log("  وُجد: " + " | ".join(f"{k[4]} ({k[0]:.2f})" for k in keep))
    toks_by = [[r for r in (romanize(w) for w in words_of(k[4])) if r] for k in keep]
    toks = [t for ts in toks_by for t in ts]
    r = align_block(em[:f1], stride, toks, tok)
    if not r:
        return []
    out, w = [], 0
    for k, ts in zip(keep, toks_by):
        out.append((k[3], max(0.0, r[w][0] - 0.12)))
        w += len(ts)
    return out


IA_SEARCH = ("shia_islam_audio_collection_aldirajix",)   # Media.AUDIO_SOURCES في التطبيق


def norm_key(s):
    """مثل Media.norm في التطبيق"""
    t = re.sub(r"\.(mp3|opus|ogg|m4a|aac|wav)$", "", s)
    mp = {"أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا", "ة": "ه", "ى": "ي", "ی": "ي", "ئ": "ي", "ؤ": "و", "ک": "ك"}
    out = []
    for ch in t:
        o = ord(ch)
        if 0x064B <= o <= 0x065F or o in (0x0670, 0x0640):
            continue
        if ch.isspace() or ch in "()[]-_—–.,،":
            continue
        out.append(mp.get(ch, ch).lower())
    return "".join(out)


def title_key(t):
    """مثل Media.titleKey في التطبيق"""
    s = t
    for sep in (":", "—", " - ", "–"):
        i = s.find(sep)
        if i > 0:
            s = s[:i]
    s = re.sub(r"\((ع|ص|عج|عليه السلام|عليها السلام)\)", " ", s)
    return norm_key(s)


def src_hash(url):
    import hashlib
    return hashlib.sha1(url.encode("utf-8")).hexdigest()[:12]


def norm_name(s):
    s = unicodedata.normalize("NFC", s)
    for a, b in (("ی", "ي"), ("ى", "ي"), ("ک", "ك"), ("ة", "ه"), ("أ", "ا"), ("إ", "ا"), ("آ", "ا")):
        s = s.replace(a, b)
    return "".join(s.split()).lower()


def main():
    cat = json.load(open("catalog.json", encoding="utf-8"))
    duas = {it["id"]: it for it in json.load(open("app/src/main/assets/duas.json", encoding="utf-8"))["items"]}
    idx = json.loads(fetch(f"https://github.com/{REPO}/releases/download/audio/audio-index.json"))
    asset_of = {(f["src"], f["name"]): f["asset"] for f in idx["files"]}
    base = idx["base"]
    asset_norm = {(f["src"], norm_name(f["name"])): f["asset"] for f in idx["files"]}
    jobs = []
    for a in cat.get("audio", []):
        if a.get("ref", "").startswith("D:"):
            jobs.append({"id": a.get("id", ""), "url": a.get("url", ""), "name": a.get("name", ""), "ref": a["ref"]})
    for m in cat.get("muezzins", []):   # الأذان: معرّفه M-<المؤذن>
        jobs.append({"id": "M-" + m.get("id", ""), "url": m.get("url", ""), "name": m.get("name", ""), "ref": "A"})
    # تسجيلات المكتبة الصوتية غير المدرجة في الفهرس: يجدها المستخدم بزر «البحث عن تسجيل صوتي» في صفحة الدعاء
    # فيُربط بالدعاء نفسه. تُطابق لكل دعاء يطابق اسمُه اسمَ الملف (بطريقة التطبيق نفسها)، باسم u-<بصمة الرابط>-<الدعاء>
    have = {(a.get("url"), a.get("ref")) for a in cat.get("audio", [])}
    keys = [(title_key(it.get("t", "")), i) for i, it in duas.items() if it.get("t")]
    for f in idx["files"]:
        if f["src"] not in IA_SEARCH:
            continue
        url = "ia:" + f["src"] + "/" + f["name"]
        nn = norm_key(f["name"])
        for key, did in keys:
            if len(key) >= 4 and (key in nn or (len(nn) >= 6 and nn in key)) and (url, "D:" + did) not in have:
                jobs.append({"id": "u-" + src_hash(url) + "-" + did, "url": url, "name": f["name"], "ref": "D:" + did})

    if sh("gh", "release", "view", TAG, check=False).returncode != 0:
        sh("gh", "release", "create", TAG, "--title", "توقيت الأدعية مع الصوت",
           "--notes", "مواضع بداية أسطر الأدعية والزيارات في كل تسجيل، مستخرجة تلقائياً لمطابقة الكتابة مع صوت القارئ.",
           "--latest=false")
    existing = {a["name"] for a in json.loads(sh("gh", "release", "view", TAG, "--json", "assets").stdout)["assets"]}

    os.makedirs("work", exist_ok=True)
    one = sys.argv[2] if len(sys.argv) > 2 and sys.argv[1] == "--one" else None
    if not one:
        # كل تسجيل في عملية مستقلة: إن نفدت الذاكرة في تسجيل واحد يُتجاوز ويكمل الباقي
        t0, done, failed = time.time(), 0, 0
        for a in jobs:
            url, cid = a["url"], a["id"]
            if not cid or not (url.startswith("ia:") or url.startswith("https://")):
                continue
            if ONLY and cid not in ONLY:
                continue
            if f"{cid}.json" in existing and not FORCE:
                continue
            if time.time() - t0 > BUDGET:
                print("انتهى الوقت المخصص؛ شغّل المهمة مرة أخرى لإكمال الباقي.")
                break
            r = subprocess.run([sys.executable, __file__, "--one", cid])
            if r.returncode == 0:
                done += 1
            else:
                failed += 1
                print(f"  ✗ {cid}: انتهت العملية برمز {r.returncode}", flush=True)
        print(f"تم: {done}، فشل {failed}")
        return
    from ctc_forced_aligner import AlignmentSingleton, load_audio, generate_emissions
    aligner = AlignmentSingleton()          # نموذج MMS للمطابقة (ONNX)، يُنزَّل مرة واحدة
    model, tok = aligner.alignment_model, aligner.alignment_tokenizer

    t0, done, failed = time.time(), 0, 0
    for a in jobs:
        ref, url, cid = a["ref"], a["url"], a["id"]
        if cid != one:
            continue
        out_name = f"{cid}.json"
        adhan = ref == "A"
        item = None if adhan else duas.get(ref[2:])
        if not adhan and not item:
            print("لا نص لـ", ref)
            continue
        if url.startswith("ia:"):
            src, name = url[3:].split("/", 1)
            asset = asset_of.get((src, name)) or asset_norm.get((src, norm_name(name)))
            if asset:
                dl = base + urllib.parse.quote(asset)
            else:                               # غير منسوخ إلى GitHub: من الأرشيف مباشرة
                asset = "ia-" + cid + os.path.splitext(name)[1]
                dl = "https://archive.org/download/" + urllib.parse.quote(src) + "/" + urllib.parse.quote(name)
        else:                                   # رابط مباشر، مثل ملف مرفوع إلى إصدار audio على GitHub
            asset = "x-" + cid + os.path.splitext(urllib.parse.urlparse(url).path)[1]
            dl = url
        lines = adhan_lines() if adhan else lines_of(item)
        audio = os.path.join("work", asset)
        print(f"• {a.get('name')} ({cid}) ← {asset} — {len(lines)} سطراً", flush=True)
        try:
            fetch(dl, audio)
            wav = audio + ".wav"
            sh("ffmpeg", "-y", "-loglevel", "error", "-i", audio, "-ac", "1", "-ar", "16000", wav)
            audio_np = load_audio(wav)
            em, stride = generate_emissions(model, audio_np, batch_size=4)
            r = align_adhan(em, stride, audio_np, tok) if adhan else None
            reps = [1] * len(lines) if adhan else repeats_of(item)
            if r:
                st, end = r
            elif any(k > 1 for k in reps) and len(reps) == len(lines):
                # الفقرات المكررة (عشر مرات…): يُطابَق النص مكرراً كما يقرؤه القارئ، ثم يأخذ كل سطر بداية أول تكرار له
                big, first = [], []
                for ln, k in zip(lines, reps):
                    first.append(len(big))
                    big.extend([ln] * k)
                print(f"  بالتكرار: {len(big)} سطراً للمطابقة", flush=True)
                bst, end = align_lines(em, stride, big, tok, block=12)
                st = [bst[i] for i in first]
            else:
                st, end = align_lines(em, stride, lines, tok, block=12)
            score = 0.0
            res = {"v": 1, "id": cid, "u": url, "n": len(lines),
                   "starts": [int(round(x * 1000)) for x in st], "end": int(round(end * 1000)),
                   "score": round(score, 3), "at": time.strftime("%Y-%m-%d")}
            if adhan:
                pre = find_pre(em, stride, st[0], tok)
                res["pre"] = [{"t": t, "s": int(round(x * 1000))} for t, x in pre if x < st[0]]
            path = os.path.join("work", out_name)
            with open(path, "w", encoding="utf-8") as f:
                json.dump(res, f, ensure_ascii=False)
            sh("gh", "release", "upload", TAG, path, "--clobber")
            done += 1
            print(f"  ✓ {len(lines)} سطراً، النهاية {end / 60:.1f} دقيقة، الثقة {score:.2f}", flush=True)
        except Exception as e:
            failed += 1
            print("  ✗", e, flush=True)
            sys.exit(1)
        finally:
            for p in (audio, audio + ".wav"):
                if os.path.exists(p):
                    os.remove(p)
    print(f"تم: {done} تسجيلاً، فشل {failed}")


if __name__ == "__main__":
    main()
