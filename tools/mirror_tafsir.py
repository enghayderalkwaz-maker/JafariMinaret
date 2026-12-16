#!/usr/bin/env python3
"""
نسخ قواعد التفاسير الشيعية العربية من مشروع Furqan Apps (github.com/app-furqan/quran-app-data،
رخصة CC BY-ND 4.0) إلى إصدار باسم tafsir في هذا المستودع.
التحويل الوحيد: فك ضغط tar.xz وإعادة الضغط بـ gzip (ليقرأه أندرويد دون مكتبات إضافية). المحتوى لا يُعدَّل.
يطبع بنية كل قاعدة في السجل لتسهيل التشخيص.
ويحوّل أيضاً جداول tafsir-tables/*.xlsx (أو csv) إلى تفاسير: الأعمدة رقم السورة | اسم السورة | من الآية | إلى الآية | … | نص التفسير.
"""
import csv, gzip, io, json, os, shutil, sqlite3, subprocess, tarfile, time, urllib.request

TAG = "tafsir"
REPO = os.environ["GITHUB_REPOSITORY"]
SRC = "https://raw.githubusercontent.com/app-furqan/quran-app-data/main/data/"
BOOKS = [
    # (المعرّف, ملف المصدر, الاسم, المؤلف)
    ("mizan", "tafsir_almizan_ar.db.tar.xz", "تفسير الميزان", "السيد محمد حسين الطباطبائي"),
    ("safi", "tafsir_safi_ar_en_ur.db.tar.xz", "تفسير الصافي", "الفيض الكاشاني"),
]
SOURCE = "مشروع Furqan Apps ‏(github.com/app-furqan/quran-app-data)"
LICENSE = "CC BY-ND 4.0"


def sh(*a, check=True):
    return subprocess.run(a, check=check, capture_output=True, text=True)


def fetch(url):
    for i in range(5):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "JafariMinaret"}), timeout=180) as r:
                return r.read()
        except Exception as e:
            print("  محاولة", i + 1, "فشلت:", e, flush=True)
            time.sleep(5 * (i + 1))
    raise RuntimeError("تعذر التنزيل: " + url)


def describe(path):
    con = sqlite3.connect(path)
    try:
        for (t,) in con.execute("SELECT name FROM sqlite_master WHERE type='table'"):
            cols = [r[1] for r in con.execute(f'PRAGMA table_info("{t}")')]
            n = con.execute(f'SELECT COUNT(*) FROM "{t}"').fetchone()[0]
            print(f"   جدول {t} ({n} صف): {cols}")
            row = con.execute(f'SELECT * FROM "{t}" LIMIT 1').fetchone()
            if row:
                print("     مثال:", [str(v)[:80] for v in row])
    finally:
        con.close()


def main():
    if sh("gh", "release", "view", TAG, check=False).returncode != 0:
        sh("gh", "release", "create", TAG, "--title", "تفاسير المئذنة الجعفرية",
           "--notes", f"قواعد تفاسير منقولة بلا تعديل من {SOURCE}، برخصة {LICENSE}.", "--latest=false")
    os.makedirs("out", exist_ok=True)
    index = {"v": 1, "updated": time.strftime("%Y-%m-%d"),
             "base": f"https://github.com/{REPO}/releases/download/{TAG}/", "books": []}
    assets = {a["name"]: a["size"] for a in json.loads(sh("gh", "release", "view", TAG, "--json", "assets").stdout or '{"assets":[]}')["assets"]}
    for bid, fname, name, author in BOOKS:
        asset = f"tafsir-{bid}.db.gz"
        if asset in assets and os.environ.get("FORCE") != "1":
            print("==", name, "موجود سابقاً، لا حاجة لإعادة النسخ", flush=True)
            index["books"].append({"id": bid, "name": name, "author": author, "asset": asset,
                                   "size": assets[asset], "source": SOURCE, "license": LICENSE})
            continue
        print("==", name, fname, flush=True)
        data = fetch(SRC + fname)
        with tarfile.open(fileobj=io.BytesIO(data), mode="r:xz") as tf:
            members = [m for m in tf.getmembers() if m.isfile()]
            print("   الملفات داخل الأرشيف:", [(m.name, m.size) for m in members])
            m = max(members, key=lambda x: x.size)
            db = os.path.join("out", bid + ".db")
            with tf.extractfile(m) as src, open(db, "wb") as dst:
                shutil.copyfileobj(src, dst)
        describe(db)
        asset = f"tafsir-{bid}.db.gz"
        gz = os.path.join("out", asset)
        with open(db, "rb") as src, gzip.open(gz, "wb", 9) as dst:
            shutil.copyfileobj(src, dst)
        sh("gh", "release", "upload", TAG, gz, "--clobber")
        index["books"].append({"id": bid, "name": name, "author": author, "asset": asset,
                               "size": os.path.getsize(gz), "source": SOURCE, "license": LICENSE})
        print("   ✓ رُفع", asset, os.path.getsize(gz), "بايت", flush=True)
    build_tables(index)
    with open("out/tafsir-index.json", "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False)
    sh("gh", "release", "upload", TAG, "out/tafsir-index.json", "--clobber")
    print("تم:", len(index["books"]), "تفسير")


def read_rows(path):
    """يعيد صفوف الجدول (بلا العنوان) من xlsx أو csv"""
    if path.endswith(".xlsx"):
        import openpyxl
        wb = openpyxl.load_workbook(path, read_only=True, data_only=True)
        ws = wb.worksheets[0]
        rows = [list(r) for r in ws.iter_rows(min_row=2, values_only=True)]
        wb.close()
        return rows
    with open(path, encoding="utf-8-sig", newline="") as f:
        return list(csv.reader(f))[1:]


def build_tables(index):
    meta_path = os.path.join("tafsir-tables", "books.json")
    if not os.path.exists(meta_path):
        return
    for b in json.load(open(meta_path, encoding="utf-8")):
        path = os.path.join("tafsir-tables", b["file"])
        if not os.path.exists(path):
            continue
        rows = read_rows(path)
        data = []
        for r in rows:
            if len(r) < 6 or r[5] is None or str(r[5]).strip() == "":
                continue
            try:
                s, a = int(r[0]), int(r[2])
                e = int(r[3]) if r[3] not in (None, "") else a
            except (TypeError, ValueError):
                continue
            data.append((s, a, max(a, e), str(r[5]).strip()))
        print("== جدول", b["name"], ":", len(data), "صفاً فيه تفسير", flush=True)
        if not data:
            continue
        db = os.path.join("out", b["id"] + ".db")
        if os.path.exists(db):
            os.remove(db)
        con = sqlite3.connect(db)
        con.execute("CREATE TABLE tafsir (sura INTEGER, start_ayah INTEGER, end_ayah INTEGER, text TEXT)")
        con.executemany("INSERT INTO tafsir VALUES (?,?,?,?)", data)
        con.execute("CREATE INDEX ix ON tafsir (sura, start_ayah)")
        con.commit()
        con.close()
        asset = f"tafsir-{b['id']}.db.gz"
        gz = os.path.join("out", asset)
        with open(db, "rb") as src, gzip.open(gz, "wb", 9) as dst:
            shutil.copyfileobj(src, dst)
        sh("gh", "release", "upload", TAG, gz, "--clobber")
        name = b["name"]
        if len(data) < 500:
            name += " (جزئي)"
        index["books"].append({"id": b["id"], "name": name, "author": b.get("author", ""), "asset": asset,
                               "size": os.path.getsize(gz), "source": b.get("source") or "جدول المئذنة الجعفرية",
                               "license": b.get("license", ""), "rows": len(data)})
        print("   ✓ رُفع", asset, flush=True)


if __name__ == "__main__":
    main()
