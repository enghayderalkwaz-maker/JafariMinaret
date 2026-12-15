#!/usr/bin/env python3
"""
نسخ أصوات المؤذنين والأدعية والزيارات من أرشيف الإنترنت إلى إصدار (Release) باسم audio
في مستودع GitHub نفسه، لأن archive.org محجوب لدى بعض مزودي الإنترنت في العراق.
يعمل داخل GitHub Actions (انظر .github/workflows/mirror-audio.yml).
الناتج: ملفات صوت بأسماء قصيرة + audio-index.json يربط الاسم الأصلي بالملف المنسوخ.
"""
import json, os, re, subprocess, sys, time, urllib.parse, urllib.request

TAG = "audio"
SOURCES = [  # (المعرّف في أرشيف الإنترنت, البادئة)
    ("azan_shia", "a1"),
    ("adhan-collection-aldirajix", "a2"),
    ("shia_islam_audio_collection_aldirajix", "s1"),
]
AUDIO = (".mp3", ".opus", ".ogg", ".m4a", ".aac", ".wav")
REPO = os.environ["GITHUB_REPOSITORY"]
UA = {"User-Agent": "JafariMinaret-mirror/1.0"}


def sh(*a, check=True):
    return subprocess.run(a, check=check, capture_output=True, text=True)


def fetch(url, dest=None, tries=5):
    for i in range(tries):
        try:
            req = urllib.request.Request(url, headers=UA)
            with urllib.request.urlopen(req, timeout=120) as r:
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


def main():
    # 1) الإصدار موجود؟ وإلا ننشئه
    if sh("gh", "release", "view", TAG, check=False).returncode != 0:
        sh("gh", "release", "create", TAG, "--title", "أصوات المأذنة الجعفرية",
           "--notes", "نسخ من تسجيلات منشورة للعامة على أرشيف الإنترنت، لتعمل في البلدان التي يُحجب فيها archive.org. "
                      "تُحذف أي مادة يعترض عليها صاحبها.", "--latest=false")
    assets = json.loads(sh("gh", "release", "view", TAG, "--json", "assets").stdout)["assets"]
    existing = {a["name"] for a in assets}
    print("الملفات الموجودة سابقاً:", len(existing))

    # 2) الفهرس السابق للحفاظ على أسماء ثابتة
    prev = {}
    if "audio-index.json" in existing:
        try:
            old = json.loads(fetch(f"https://github.com/{REPO}/releases/download/{TAG}/audio-index.json"))
            for f in old.get("files", []):
                prev[(f["src"], f["name"])] = f["asset"]
        except Exception as e:
            print("تعذر قراءة الفهرس السابق:", e)

    index = {"v": 1, "updated": time.strftime("%Y-%m-%d"),
             "base": f"https://github.com/{REPO}/releases/download/{TAG}/", "files": []}
    os.makedirs("mirror", exist_ok=True)
    failed = 0
    for src, short in SOURCES:
        meta = json.loads(fetch(f"https://archive.org/metadata/{src}/files"))
        files = meta.get("result") or meta.get("files") or []
        used = [int(m.group(1)) for a in list(prev.values()) + list(existing)
                for m in [re.match(re.escape(short) + r"-(\d+)\.", a)] if m]
        nxt = max(used, default=0) + 1
        for f in files:
            name = f.get("name", "")
            ext = os.path.splitext(name)[1].lower()
            if f.get("source", "original") != "original" or ext not in AUDIO:
                continue
            asset = prev.get((src, name))
            if not asset:
                asset = f"{short}-{nxt:03d}{ext}"
                nxt += 1
            entry = {"src": src, "name": name, "asset": asset, "size": int(f.get("size") or 0)}
            if asset not in existing:
                url = f"https://archive.org/download/{src}/" + "/".join(urllib.parse.quote(p) for p in name.split("/"))
                path = os.path.join("mirror", asset)
                print(f"تنزيل {name} → {asset}", flush=True)
                try:
                    fetch(url, path)
                    sh("gh", "release", "upload", TAG, path, "--clobber")
                    existing.add(asset)
                except Exception as e:
                    print("  ✗", e, flush=True)
                    failed += 1
                    continue
                finally:
                    if os.path.exists(path):
                        os.remove(path)
            index["files"].append(entry)

    with open("mirror/audio-index.json", "w", encoding="utf-8") as fp:
        json.dump(index, fp, ensure_ascii=False)
    sh("gh", "release", "upload", TAG, "mirror/audio-index.json", "--clobber")
    print(f"تم: {len(index['files'])} ملفاً في الفهرس، فشل {failed}")


if __name__ == "__main__":
    main()
