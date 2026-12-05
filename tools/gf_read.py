#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gf_read.py — читатель контейнеров .gf (GrapeScript Format v1).
  python3 tools/gf_read.py file.gf              — манифест + AI-сводка
  python3 tools/gf_read.py file.gf --extract D  — распаковать все блобы в D
  python3 tools/gf_read.py file.gf --shots D    — распаковать только скриншоты
"""
import json, os, struct, sys

def parse(path):
    with open(path, "rb") as f:
        raw = f.read()
    assert raw[:8] == b"GRAPEGF1", "не .gf контейнер"
    (mlen,) = struct.unpack("<I", raw[8:12])
    manifest = json.loads(raw[12:12 + mlen].decode("utf-8"))
    base = 12 + mlen
    entries = []
    for e in manifest.get("entries", []):
        blob = raw[base + e["off"]: base + e["off"] + e["len"]]
        entries.append((e, blob))
    return manifest, entries

def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return
    manifest, entries = parse(sys.argv[1])
    st = manifest.get("stats", {})
    ai = manifest.get("ai", {})
    print("== .gf", manifest.get("fmt"), "|", manifest.get("game"), "| codename:", manifest.get("codename"))
    print("окно:", manifest.get("window"))
    print("статы: снимков %s, записей %s, fps_avg %s (min %s), волны %s, quality-изменений %s" % (
        st.get("shots"), st.get("videos"), st.get("fps_avg"), st.get("fps_min"),
        st.get("waves"), len(st.get("quality_changes", []))))
    print("\n== AI (%s) ==" % ai.get("model"))
    print(ai.get("summary", "")[:1500])
    print("\n-- проблемы --")
    for i in ai.get("issues", []):
        print(" [%s] %s: %s | %s" % (i.get("severity"), i.get("where"), i.get("what"), i.get("evidence", "")[:100]))
    print("\n-- оптимизации --")
    for o in ai.get("optimizations", []):
        print(" * %s -> %s (%s)" % (o.get("target"), o.get("change"), o.get("expected", "")))
    print("\n-- кадры --")
    for k, v in (ai.get("shots") or {}).items():
        print(" ", k, ":", json.dumps(v, ensure_ascii=False)[:260])
    for k, v in (ai.get("videos") or {}).items():
        print(" ", k, ":", json.dumps(v, ensure_ascii=False)[:260])
    print("\n== блобы:", len(entries))
    for e, _ in entries:
        print("  %-24s %-5s %8d байт  sha1=%s" % (e["name"], e["kind"], e["len"], e["sha1"][:12]))
    for flag in ("--extract", "--shots"):
        if flag in sys.argv:
            out = sys.argv[sys.argv.index(flag) + 1]
            os.makedirs(out, exist_ok=True)
            n = 0
            for e, blob in entries:
                if flag == "--shots" and e["kind"] != "shot":
                    continue
                p = os.path.join(out, os.path.basename(e["name"]))
                open(p, "wb").write(blob)
                n += 1
            print("распаковано в", out, ":", n, "файлов")

if __name__ == "__main__":
    main()
