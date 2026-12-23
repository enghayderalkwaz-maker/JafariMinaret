#!/usr/bin/env python3
"""نصوص البرنامج اليومي لصفحة شاشة الجامع في المتصفح (docs/txt).

يولّد لكل دعاء/زيارة ولكل سورة وجزء وحزب ملف JSON فيه أسطر النص كما يعرضها التطبيق،
فتجلب الشاشة نص ما يُشغَّل فقط حين يُشغَّل. يُشغَّل يدوياً عند تغيّر الأدعية أو المصحف:
    python3 tools/tv_texts.py
"""
import json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, 'app', 'src', 'main', 'assets')
OUT = os.path.join(ROOT, 'docs', 'txt')

JUZ = [(1, 1), (2, 142), (2, 253), (3, 93), (4, 24), (4, 148), (5, 82), (6, 111), (7, 88), (8, 41),
       (9, 93), (11, 6), (12, 53), (15, 1), (17, 1), (18, 75), (21, 1), (23, 1), (25, 21), (27, 56),
       (29, 46), (33, 31), (36, 28), (39, 32), (41, 47), (46, 1), (51, 31), (58, 1), (67, 1), (78, 1)]
HIZB = [(1, 1), (2, 75), (2, 142), (2, 203), (2, 253), (3, 15), (3, 93), (3, 171), (4, 24), (4, 88),
        (4, 148), (5, 27), (5, 82), (6, 36), (6, 111), (7, 1), (7, 88), (7, 171), (8, 41), (9, 34),
        (9, 93), (10, 26), (11, 6), (11, 84), (12, 53), (13, 19), (15, 1), (16, 51), (17, 1), (17, 99),
        (18, 75), (20, 1), (21, 1), (22, 1), (23, 1), (24, 21), (25, 21), (26, 111), (27, 56), (28, 51),
        (29, 46), (31, 22), (33, 31), (34, 24), (36, 28), (37, 145), (39, 32), (40, 41), (41, 47), (43, 24),
        (46, 1), (48, 18), (51, 31), (55, 1), (58, 1), (62, 1), (67, 1), (72, 1), (78, 1), (87, 1)]
BASMALA = 'بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ'
AYA_MARK = re.compile('[\uE000-\uF8FF]\u200F?\\(?(\\d+)\\)?')


def ar(s):
    return ''.join(chr(0x0660 + int(ch)) if ch.isdigit() else ch for ch in str(s))


def clean(t):
    if not re.search('[\uE000-\uF8FF]', t):
        return t
    t = AYA_MARK.sub(lambda m: ' ﴿' + ar(m.group(1)) + '﴾', t)
    return re.sub('[\uE000-\uF8FF]', '', t)


def safe(i):
    return re.sub('[^A-Za-z0-9._-]', '_', i)


def write(kind, name, lines):
    d = os.path.join(OUT, kind)
    os.makedirs(d, exist_ok=True)
    with open(os.path.join(d, name + '.json'), 'w', encoding='utf-8') as f:
        json.dump(lines, f, ensure_ascii=False, separators=(',', ':'))


def main():
    duas = json.load(open(os.path.join(ASSETS, 'duas.json'), encoding='utf-8'))
    n = 0
    for it in duas['items']:
        lines = [clean(b[1]).strip() for b in it['b'] if (b[0] or 'a')[0] == 'a' and clean(b[1]).strip()]
        write('D', safe(it['id']), lines)
        n += 1
    surahs = json.load(open(os.path.join(ASSETS, 'surahs.json'), encoding='utf-8'))
    q = [l.strip() for l in open(os.path.join(ASSETS, 'quran-uthmani.txt'), encoding='utf-8') if l.strip() and not l.startswith('#')]
    global BASMALA
    BASMALA = q[0]  # بسملة الفاتحة بنفس ترتيب حركات المصحف
    first, line = [], 0
    for s in surahs:
        first.append(line)
        line += s['ayahs']

    def aya(s, a):
        return q[first[s - 1] + a - 1] + ' ﴿' + ar(a) + '﴾'

    def head(s, a):
        """أسطر الآية مع فصل البسملة في أول السورة (نص Tanzil يضعها في أول الآية الأولى)"""
        t = q[first[s - 1] + a - 1]
        if a != 1 or s in (1, 9):
            return [aya(s, a)]
        rest = t[len(BASMALA):].strip() if t.startswith(BASMALA) else t
        return [BASMALA, rest + ' ﴿' + ar(1) + '﴾']

    for s in surahs:
        lines = []
        for a in range(1, s['ayahs'] + 1):
            lines += head(s['n'], a)
        write('Q', str(s['n']), lines)

    def part(starts, k):
        frm = starts[k - 1]
        to = starts[k] if k < len(starts) else (115, 1)
        s, a, out = frm[0], frm[1], []
        while s < to[0] or (s == to[0] and a < to[1]):
            if s > 114:
                break
            out += head(s, a)
            a += 1
            if a > surahs[s - 1]['ayahs']:
                s, a = s + 1, 1
        return out

    for k in range(1, 31):
        write('J', str(k), part(JUZ, k))
    for k in range(1, 61):
        write('H', str(k), part(HIZB, k))
    print('duas', n, 'surahs', len(surahs))


if __name__ == '__main__':
    sys.exit(main())
