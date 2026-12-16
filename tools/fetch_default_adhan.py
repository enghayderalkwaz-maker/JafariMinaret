#!/usr/bin/env python3
"""
يجهّز الأذان الافتراضي داخل التطبيق قبل البناء:
- إن وُضع ملف app/src/main/assets/adhan/default.mp3 يدوياً في المستودع يُستعمل كما هو.
- وإلا يُنزَّل أذان المؤذن المحدد (DEFAULT_ADHAN_ID من catalog.json، الافتراضي أول مؤذن)
  من نسخة الأصوات في إصدار GitHub «audio» (تعمل في العراق)، أو من archive.org احتياطاً.
لا يوقف البناء إذا فشل: يعمل التطبيق حينها بتنزيل المؤذن تلقائياً أثناء الإعداد الأول.
"""
import json, os, sys, urllib.parse, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "adhan")
OUT = os.path.join(OUT_DIR, "default.mp3")
META = os.path.join(OUT_DIR, "default.json")
REPO = os.environ.get("GITHUB_REPOSITORY", "")
WANT = os.environ.get("DEFAULT_ADHAN_ID", "").strip()


def fetch(url, path=None):
    req = urllib.request.Request(url, headers={"User-Agent": "JafariMinaret-build"})
    with urllib.request.urlopen(req, timeout=120) as r:
        data = r.read()
    if path:
        with open(path, "wb") as f:
            f.write(data)
    return data


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    if os.path.exists(OUT) and os.path.getsize(OUT) > 20000:
        print("الأذان الافتراضي موجود في المستودع:", OUT)
        if not os.path.exists(META):
            json.dump({"id": "default", "title": "الأذان الافتراضي"}, open(META, "w", encoding="utf-8"), ensure_ascii=False)
        return
    cat = json.load(open(os.path.join(ROOT, "catalog.json"), encoding="utf-8"))
    mz = cat.get("muezzins", [])
    entry = next((m for m in mz if m.get("id") == WANT), None) or (mz[0] if mz else None)
    if not entry:
        print("لا يوجد مؤذن في الفهرس"); return
    url = entry["url"]
    print("المؤذن الافتراضي:", entry["name"], url)
    candidates = []
    if url.startswith("ia:"):
        src, name = url[3:].split("/", 1)
        if REPO:
            try:
                idx = json.loads(fetch(f"https://github.com/{REPO}/releases/download/audio/audio-index.json"))
                for f in idx.get("files", []):
                    if f.get("src") == src and f.get("name") == name:
                        candidates.append(idx["base"] + f["asset"])
            except Exception as e:
                print("تعذر قراءة فهرس النسخة:", e)
        candidates.append(f"https://archive.org/download/{src}/" + "/".join(urllib.parse.quote(p) for p in name.split("/")))
    else:
        candidates.append(url)
    for u in candidates:
        try:
            print("تنزيل:", u)
            fetch(u, OUT)
            if os.path.getsize(OUT) > 20000:
                json.dump({"id": entry["id"], "title": entry["name"]}, open(META, "w", encoding="utf-8"), ensure_ascii=False)
                print("تم:", os.path.getsize(OUT), "بايت")
                return
        except Exception as e:
            print("  ✗", e)
    if os.path.exists(OUT):
        os.remove(OUT)
    print("⚠ لم يُجهَّز الأذان الافتراضي؛ سيُنزَّل داخل التطبيق أثناء الإعداد الأول.")


if __name__ == "__main__":
    try:
        main()
    except Exception as e:
        print("⚠", e)
    sys.exit(0)
