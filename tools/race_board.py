#!/usr/bin/env python3
"""
يبني لوحة «سباق الخير بين الجوامع» من Firebase وينشرها ملفاً ثابتاً (board.json) على GitHub Pages.
تشغّله مهمة GitHub كل ربع ساعة، فتقرأ الشاشات والهواتف اللوحة من GitHub دون استهلاك Firebase.

الاستعمال: python3 race_board.py <رابط قاعدة البيانات> <ملف الإخراج>
"""
import json
import sys
import time
import urllib.request

TOP = 10
MONTHS_KEPT = 3


def get(url):
    with urllib.request.urlopen(url, timeout=60) as r:
        return json.loads(r.read().decode('utf-8'))


def mkey(m):
    y, n = m.split('-')
    return int(y) * 12 + int(n)


def build(race, salg):
    race = race or {}
    salg = salg or {}
    months = set()
    for x in race.values():
        if isinstance(x, dict):
            for part in ('k', 's'):
                v = x.get(part)
                if isinstance(v, dict):
                    months.update(v.keys())
                elif isinstance(v, list):  # Firebase يعيد المفاتيح الرقمية أحياناً مصفوفة؛ مفاتيح الأشهر نصية فلا يحدث، احتياطاً
                    pass
    months.update(k for k in salg.keys() if isinstance(k, str))
    months = sorted((m for m in months if '-' in m), key=mkey)[-MONTHS_KEPT:]
    out = {}
    for m in months:
        rows = []
        for code, x in race.items():
            if not isinstance(x, dict):
                continue
            k = (x.get('k') or {}).get(m, 0) if isinstance(x.get('k'), dict) else 0
            s = (x.get('s') or {}).get(m, 0) if isinstance(x.get('s'), dict) else 0
            rows.append({'code': code, 'n': str(x.get('n', ''))[:60], 'c': str(x.get('c', ''))[:40],
                         'k': int(k or 0), 's': int(s or 0)})
        by_k = sorted(rows, key=lambda r: (-r['k'], -r['s'], r['code']))
        by_s = sorted(rows, key=lambda r: (-r['s'], -r['k'], r['code']))
        rank_k = {r['code']: i + 1 for i, r in enumerate(by_k)}
        rank_s = {r['code']: i + 1 for i, r in enumerate(by_s)}
        row = lambda r: [r['code'], r['n'], r['c'], r['k'], r['s']]
        out[m] = {
            'count': len(rows),
            'sk': sum(r['k'] for r in rows),
            'ss': sum(r['s'] for r in rows),
            'salg': int(salg.get(m, 0) or 0),
            'k': [row(r) for r in by_k if r['k'] > 0][:TOP],
            's': [row(r) for r in by_s if r['s'] > 0][:TOP],
            'rk': {r['code']: [rank_k[r['code']], rank_s[r['code']], r['k'], r['s']] for r in rows},
            # كل الجوامع المشاركة (حتى التي لم تُسجّل ختمات أو صلوات بعد) لعرض قائمة المشاركين
            'p': [row(r) for r in by_k][:300],
        }
    return {'t': int(time.time() * 1000), 'months': out}


FRESH_MS = 20 * 60 * 1000   # الشاشة ترسل «أنا أعمل» كل ربع ساعة


def screens(tvon, now_ms):
    """عدد الشاشات العاملة الآن: الكل، والفوري منها (اتصال مفتوح يُحسب على حد الخطة المجانية)."""
    n = live = 0
    for devs in (tvon or {}).values():
        if not isinstance(devs, dict):
            continue
        for d in devs.values():
            if isinstance(d, dict) and isinstance(d.get('t'), (int, float)) and now_ms - d['t'] <= FRESH_MS:
                n += 1
                if d.get('s') == 1:
                    live += 1
    return {'n': n, 'live': live, 'limit': 100}


def main():
    db, path = sys.argv[1].rstrip('/'), sys.argv[2]
    race = get(db + '/race.json')
    salg = get(db + '/salg.json')
    board = build(race, salg)
    try:
        board['scr'] = screens(get(db + '/tvon.json'), board['t'])
    except Exception as e:  # لا تتعطل اللوحة إن لم تُنشر قواعد tvon بعد
        print('tvon:', e)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(board, f, ensure_ascii=False, separators=(',', ':'))
    print('months:', list(board['months'].keys()), 'mosques:', len(race or {}), 'screens:', board.get('scr'))


if __name__ == '__main__':
    main()
