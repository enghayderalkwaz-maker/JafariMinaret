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


def open_tab(tab, role=None, dlg=None, wait_s=4):
    """يفتح صفحة من صفحات الرئيسية مباشرة (نسخة التجربة فقط) بلا حاجة لقراءة الأزرار"""
    cmd = 'am start -n %s/.MainActivity --ei shotTab %d' % (PKG, tab)
    if role:
        cmd += ' --es shotRole ' + role
    if dlg:
        cmd += ' --es shotDlg ' + dlg
    sh(cmd)
    time.sleep(wait_s)


def open_act(name, extra=''):
    sh('am start -n %s/.%s %s' % (PKG, name, extra))
    time.sleep(4)


def shot_safe(name, title):
    """تصوير مع التأكد أن الصورة ليست فارغة (إعادة المحاولة إن انقطع الاتصال بالمحاكي)"""
    for _ in range(3):
        before = len(shots)
        shot(name, title)
        p = shots[-1][0]
        if os.path.getsize(p) > 1000:
            return
        shots.pop()
        say('  ↻ صورة فارغة، إعادة المحاولة')
        adb('wait-for-device')
        time.sleep(3)


def main():
    adb('wait-for-device')
    sh('pm grant %s android.permission.POST_NOTIFICATIONS' % PKG)
    sh('am start -n %s/.MainActivity' % PKG)
    time.sleep(9)

    # ١) أول فتح: النافذتان (هنا فقط تُقرأ الأزرار، والرئيسية خلف النافذة)
    def first():
        wait('كيف ستستخدم التطبيق')
        shot_safe('role', 'أول فتح: كيف ستستخدم التطبيق؟')
        tap('مصلٍّ')
        if wait('أهلاً بك', timeout=8):
            shot_safe('setup', 'بعد الاختيار: إعداد الموقع والمواقيت')
            tap('لاحقاً')
    step(first)

    W = 'w'
    M = 'm'
    # ٢) الرئيسية «يومي» للمصلّي
    def home():
        open_tab(0, W)
        shot_safe('home', 'الرئيسية «يومي» (مصلٍّ): الصور والشمس والمواقيت')
        scroll(); shot_safe('home-2', 'الرئيسية — اليوم وسطر «الأذان على هاتفي»')
        scroll(); shot_safe('home-3', 'الرئيسية — الأقسام الستة')
        open_tab(0, W, 'dua')
        shot_safe('dua-menu', 'زر «الأدعية والزيارات»')
        back()
    step(home)

    # ٣) جامعي للمصلّي
    def jw():
        open_tab(1, W)
        shot_safe('jami-w', '«جامعي» للمصلّي')
        scroll(); shot_safe('jami-w-2', '«جامعي» للمصلّي — تكملة')
    step(jw)

    # ٤) المزيد
    def more():
        open_tab(2, W)
        shot_safe('more', '«المزيد» — الأذان والبرنامج والقرآن')
        scroll(); shot_safe('more-2', '«المزيد» — الأدعية والذكر')
        scroll(); shot_safe('more-3', '«المزيد» — المواقيت والعبادات')
        scroll(); shot_safe('more-4', '«المزيد» — آخر الصفحة')
    step(more)

    def program():
        open_tab(6, W)
        shot_safe('program', '«الأذان والبرنامج» على هاتفي')
        scroll(); shot_safe('program-2', '«الأذان والبرنامج» — البرامج')
    step(program)

    def sounds():
        open_tab(5, W)
        shot_safe('sounds', '«الأصوات والمؤذنون»')
    step(sounds)

    # ٥) الضبط وتغيير طريقة الاستخدام
    def settings():
        open_tab(3, W)
        shot_safe('settings', '«الضبط» — طريقة الاستخدام في أعلاها')
        open_tab(3, W, 'role')
        shot_safe('role-change', 'تغيير طريقة الاستخدام')
        back()
    step(settings)

    # ٦) جامعي للمسؤول
    def jm():
        open_tab(1, M)
        shot_safe('jami-m', '«جامعي» لمسؤول الجامع (قبل تسجيل الجامع)')
        scroll(); shot_safe('jami-m-2', '«جامعي» للمسؤول — ماذا تريد أن تفعل؟')
        scroll(); shot_safe('jami-m-3', '«جامعي» للمسؤول — تكملة')
    step(jm)

    def wizard():
        open_act('TvWizardActivity')
        shot_safe('wizard-1', 'عرض الشاشة على التلفاز — الخطوة ١')
        if tap('تلفاز ذكي', timeout=10):
            shot_safe('wizard-2', 'الخطوة ٢ (قبل تسجيل الجامع)')
        back(); back()
        open_act('TvWizardActivity', '--ez here true')
        shot_safe('here', 'عرض شاشة الجامع على هذا الجهاز (برقم الجامع)')
        back()
    step(wizard)

    def cards():
        open_act('PosterListActivity')
        shot_safe('cards', 'بطاقات الدعوة والنعي')
        back()
    step(cards)

    def mhome():
        open_tab(0, M)
        shot_safe('home-m', 'الرئيسية «يومي» (مسؤول جامع)')
        scroll(); scroll(); shot_safe('home-m-2', 'الرئيسية للمسؤول — الأقسام')
    step(mhome)

    def tvscreen():
        open_act('MosqueTvActivity')
        time.sleep(4)
        shot_safe('tv', 'شاشة الجامع على هذا الجهاز')
        back()
    step(tvscreen)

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
        shots[:] = [x for x in shots if os.path.getsize(x[0]) > 1000]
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
