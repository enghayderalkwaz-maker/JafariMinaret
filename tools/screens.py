#!/usr/bin/env python3
"""صور واجهات التطبيق الحقيقية على محاكي أندرويد، بتسلسل الدخول إليها.

يعمل داخل GitHub Actions (screens.yml) بعد تثبيت التطبيق على المحاكي:
يفتح التطبيق، ويضغط الأزرار بأسمائها كما يفعل المستخدم، ويصوّر كل شاشة،
ثم يجمع الصور في ملف PDF واحد بالترتيب مع عنوان لكل صورة.
"""
import os, re, subprocess, sys, time, xml.etree.ElementTree as ET

PKG = 'iq.jafari.mathana'
OUT = 'screens'
os.makedirs(OUT, exist_ok=True)
shots = []          # (ملف، عنوان)
log = open(os.path.join(OUT, 'log.txt'), 'w', encoding='utf-8')


def say(*a):
    m = ' '.join(str(x) for x in a)
    print(m, flush=True)
    log.write(m + '\n'); log.flush()


def adb(*a, check=False):
    return subprocess.run(['adb'] + list(a), capture_output=True, check=check)


def sh(cmd):
    return adb('shell', cmd).stdout.decode('utf-8', 'ignore')


def nodes():
    for _ in range(3):
        adb('shell', 'uiautomator', 'dump', '/sdcard/u.xml')
        x = adb('exec-out', 'cat', '/sdcard/u.xml').stdout.decode('utf-8', 'ignore')
        if '<hierarchy' in x:
            break
        time.sleep(1)
    out = []
    try:
        root = ET.fromstring(x[x.index('<hierarchy'):])
    except Exception:
        return out
    for n in root.iter('node'):
        b = re.findall(r'\d+', n.get('bounds', ''))
        if len(b) != 4:
            continue
        x1, y1, x2, y2 = map(int, b)
        out.append({'text': (n.get('text') or '').strip(), 'desc': (n.get('content-desc') or '').strip(),
                    'cx': (x1 + x2) // 2, 'cy': (y1 + y2) // 2, 'y': y1})
    return out


def find(text, exact=True, pick='first'):
    hits = []
    for n in nodes():
        t = n['text'] or n['desc']
        if (t == text) if exact else (text in t):
            hits.append(n)
    if not hits:
        return None
    hits.sort(key=lambda n: n['y'])
    return hits[-1] if pick == 'last' else hits[0]


def wait(text, exact=False, timeout=25):
    end = time.time() + timeout
    while time.time() < end:
        n = find(text, exact)
        if n:
            return n
        time.sleep(1.5)
    say('  ✗ لم يظهر:', text)
    return None


def tap(text, exact=True, pick='first', timeout=20):
    end = time.time() + timeout
    while time.time() < end:
        n = find(text, exact, pick)
        if n:
            adb('shell', 'input', 'tap', str(n['cx']), str(n['cy']))
            time.sleep(2.2)
            return True
        time.sleep(1.5)
    say('  ✗ لم يُعثر على زر:', text)
    return False


def shot(name, title):
    time.sleep(1.8)
    path = os.path.join(OUT, '%02d-%s.png' % (len(shots) + 1, name))
    with open(path, 'wb') as f:
        f.write(adb('exec-out', 'screencap', '-p').stdout)
    shots.append((path, title))
    say('✓', os.path.basename(path), title)


def scroll():
    adb('shell', 'input', 'swipe', '540', '1750', '540', '700', '450')
    time.sleep(1.5)


def top():
    for _ in range(4):
        adb('shell', 'input', 'swipe', '540', '700', '540', '1900', '250')
    time.sleep(1)


def back():
    adb('shell', 'input', 'keyevent', '4')
    time.sleep(1.8)


def nav(label):
    """زر شريط التنقل السفلي (آخر ظهور للنص في الشاشة)"""
    return tap(label, pick='last')


def step(fn):
    try:
        fn()
    except Exception as e:
        say('  ✗ خطأ:', e)


def main():
    adb('wait-for-device')
    sh('pm grant %s android.permission.POST_NOTIFICATIONS' % PKG)
    sh('settings put system time_12_24 12')
    sh('am start -n %s/.MainActivity' % PKG)
    time.sleep(8)

    # ١) أول فتح: سؤال طريقة الاستخدام
    def first():
        wait('كيف ستستخدم التطبيق')
        shot('role', 'أول فتح: كيف ستستخدم التطبيق؟')
        tap('مصلٍّ')
        if wait('أهلاً بك', timeout=8):
            shot('setup', 'بعد الاختيار: إعداد الموقع والمواقيت')
            tap('لاحقاً')
    step(first)

    # ٢) الرئيسية «يومي» للمصلّي
    def home():
        wait('الأذان على هاتفي')
        shot('home', 'الرئيسية «يومي» (مصلٍّ)')
        scroll(); shot('home-2', 'الرئيسية — تكملة الصفحة')
        scroll(); shot('home-3', 'الرئيسية — الأقسام الستة')
    step(home)

    def dua():
        top(); scroll(); scroll()
        if tap('الأدعية والزيارات'):
            shot('dua-menu', 'زر «الأدعية والزيارات»')
            back()
    step(dua)

    def adhan():
        top()
        if tap('الأذان على هاتفي', exact=False):
            shot('adhan', 'سطر «الأذان على هاتفي»')
            back()
            nav('يومي')
    step(adhan)

    # ٣) جامعي للمصلّي
    def jw():
        nav('جامعي')
        shot('jami-w', '«جامعي» للمصلّي')
        scroll(); shot('jami-w-2', '«جامعي» للمصلّي — تكملة')
    step(jw)

    # ٤) المزيد
    def more():
        nav('المزيد')
        shot('more', '«المزيد»')
        scroll(); shot('more-2', '«المزيد» — تكملة')
        scroll(); shot('more-3', '«المزيد» — تكملة')
        scroll(); shot('more-4', '«المزيد» — آخر الصفحة')
    step(more)

    def program():
        top()
        if tap('برنامج التشغيل'):
            shot('program', '«الأذان والبرنامج» على الهاتف')
            back()
    step(program)

    # ٥) الضبط وتغيير طريقة الاستخدام
    def settings():
        nav('الضبط')
        shot('settings', '«الضبط» — طريقة الاستخدام في أعلاها')
        if tap('أستخدم التطبيق بصفتي', exact=False):
            shot('role-change', 'تغيير طريقة الاستخدام')
            tap('مسؤول جامع')
    step(settings)

    # ٦) جامعي للمسؤول
    def jm():
        nav('جامعي')
        shot('jami-m', '«جامعي» لمسؤول الجامع (قبل تسجيل الجامع)')
        scroll(); shot('jami-m-2', '«جامعي» للمسؤول — ماذا تريد أن تفعل؟')
        scroll(); shot('jami-m-3', '«جامعي» للمسؤول — تكملة')
    step(jm)

    def wizard():
        top(); scroll()
        if tap('عرض الشاشة'):
            shot('wizard-1', 'عرض الشاشة على التلفاز — الخطوة ١')
            if tap('تلفاز ذكي'):
                shot('wizard-2', 'الخطوة ٢ (قبل تسجيل الجامع)')
            back()
    step(wizard)

    def cards():
        nav('جامعي'); top(); scroll()
        if tap('بطاقة دعوة'):
            shot('cards', 'بطاقات الدعوة والنعي')
            back()
    step(cards)

    def here():
        nav('جامعي'); scroll(); scroll()
        if tap('عرض شاشة الجامع على هذا الجهاز', exact=False):
            shot('here', 'عرض شاشة الجامع على هذا الجهاز')
            back()
    step(here)

    def mhome():
        nav('يومي'); top()
        shot('home-m', 'الرئيسية «يومي» (مسؤول جامع)')
    step(mhome)

    # ملف PDF واحد بالترتيب
    try:
        from PIL import Image, ImageDraw, ImageFont
        font = None
        for f in ['/usr/share/fonts/truetype/noto/NotoNaskhArabic-Bold.ttf', 'app/src/main/assets/fonts/naskh.ttf',
                  'app/src/main/assets/fonts/amiri_bold.ttf']:
            if os.path.exists(f):
                font = ImageFont.truetype(f, 46)
                break
        pages = []
        for i, (p, t) in enumerate(shots):
            im = Image.open(p).convert('RGB')
            w, h = im.size
            pg = Image.new('RGB', (w, h + 120), (233, 228, 216))
            pg.paste(im, (0, 120))
            d = ImageDraw.Draw(pg)
            label = '%d. %s' % (i + 1, t)
            try:
                import arabic_reshaper
                from bidi.algorithm import get_display
                label = get_display(arabic_reshaper.reshape(label))
            except Exception:
                pass
            d.text((w - 30, 60), label, fill=(15, 81, 50), font=font, anchor='rm')
            pages.append(pg)
        if pages:
            pages[0].save(os.path.join(OUT, 'screens.pdf'), save_all=True, append_images=pages[1:])
            say('PDF:', len(pages), 'صفحة')
    except Exception as e:
        say('PDF ✗', e)


if __name__ == '__main__':
    sys.exit(main())
