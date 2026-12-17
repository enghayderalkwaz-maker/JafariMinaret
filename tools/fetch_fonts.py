#!/usr/bin/env python3
"""
تضمين خطوط القراءة العربية في التطبيق أثناء البناء (GitHub Actions).
الخطوط كلها مرخّصة برخصة SIL Open Font License الحرة، وتُنزَّل من مستودع Google Fonts
مع ملف الرخصة لكل خط. أي خط يفشل تنزيله يُتجاوز، والتطبيق يعرض المتوفر فقط.
لا يفشل البناء أبداً بسبب هذا السكربت.
"""
import os
import sys
import urllib.request

BASE = "https://raw.githubusercontent.com/google/fonts/main/ofl/"
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "fonts")

# (الاسم داخل التطبيق، مجلد الخط في المستودع، اسم الملف)
FONTS = [
    ("amiri_quran.ttf", "amiriquran", "AmiriQuran-Regular.ttf"),
    ("amiri.ttf", "amiri", "Amiri-Regular.ttf"),
    ("scheherazade.ttf", "scheherazadenew", "ScheherazadeNew-Regular.ttf"),
    ("naskh.ttf", "notonaskharabic", "NotoNaskhArabic%5Bwght%5D.ttf"),
    ("lateef.ttf", "lateef", "Lateef-Regular.ttf"),
    # خطوط تصميم بطاقات النعي والدعوات
    ("ruqaa.ttf", "arefruqaa", "ArefRuqaa-Bold.ttf"),
    ("kufi.ttf", "reemkufi", "ReemKufi%5Bwght%5D.ttf"),
    ("amiri_bold.ttf", "amiri", "Amiri-Bold.ttf"),
]


def get(url):
    req = urllib.request.Request(url, headers={"User-Agent": "JafariMinaret-build"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()


def main():
    os.makedirs(OUT, exist_ok=True)
    ok = 0
    for name, folder, fname in FONTS:
        dest = os.path.join(OUT, name)
        if os.path.exists(dest) and os.path.getsize(dest) > 20000:
            print("موجود:", name)
            ok += 1
            continue
        try:
            data = get(BASE + folder + "/" + fname)
            # تحقق بسيط أنه ملف خط TrueType/OpenType
            if len(data) < 20000 or data[:4] not in (b"\x00\x01\x00\x00", b"OTTO", b"true"):
                raise ValueError("ليس ملف خط صالحاً")
            with open(dest, "wb") as f:
                f.write(data)
            try:
                lic = get(BASE + folder + "/OFL.txt")
                with open(os.path.join(OUT, "OFL-" + name.replace(".ttf", ".txt")), "wb") as f:
                    f.write(lic)
            except Exception as e:
                print("تحذير: تعذّر تنزيل رخصة", name, e)
            print("تم:", name, len(data) // 1024, "KB")
            ok += 1
        except Exception as e:
            print("تعذّر:", name, e)
            if os.path.exists(dest):
                os.remove(dest)
    print("الخطوط المضمّنة:", ok, "من", len(FONTS))
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as e:  # لا نوقف البناء أبداً
        print("خطأ:", e)
        sys.exit(0)
