#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""turso_ci.py — CI-хелпер: обновляет строку релиза в Turso (url + mirrors).
Запуск: TURSO_JWT=... python3 tools/turso_ci.py <version> <build> <url> [mirrors]
"""
import json, os, sys, time, urllib.request

URL = "https://samsa-grapegg-developer.aws-eu-west-1.turso.io/v2/pipeline"
JWT = os.environ.get("TURSO_JWT", "")

def run(sqls):
    reqs = [{"type": "execute", "stmt": {"sql": s}} for s in sqls] + [{"type": "close"}]
    r = urllib.request.Request(URL, data=json.dumps({"requests": reqs}).encode(),
                               headers={"Authorization": "Bearer " + JWT, "Content-Type": "application/json"})
    return json.load(urllib.request.urlopen(r, timeout=60))

def scalar(sql):
    d = run([sql])
    rows = d["results"][0]["response"]["result"]["rows"]
    return rows[0][0].get("value")

def main():
    if len(sys.argv) < 4:
        print("usage: turso_ci.py <version> <build> <url> [mirrors]")
        return 1
    ver, build, url = sys.argv[1], sys.argv[2], sys.argv[3]
    mirrors = sys.argv[4] if len(sys.argv) > 4 else ""
    if not JWT:
        print("TURSO_JWT пуст — пропускаю обновление Turso")
        return 0
    q = lambda x: str(x).replace("'", "''")
    now = time.strftime("%Y-%m-%d %H:%M:%S", time.gmtime())
    run([f"UPDATE releases SET url='{q(url)}', mirrors='{q(mirrors)}' WHERE version='{q(ver)}'"])
    cnt = int(scalar(f"SELECT COUNT(*) FROM releases WHERE version='{q(ver)}'") or 0)
    if cnt == 0:
        run([f"INSERT INTO releases (version, build, channel, url, notes, created_at, mirrors) "
             f"VALUES ('{q(ver)}', {int(build)}, 'pilot', '{q(url)}', 'Обновление {q(ver)}', '{now}', '{q(mirrors)}')"])
    run([f"UPDATE versions SET url='{q(url)}' WHERE version='{q(ver)}'"])
    vcnt = int(scalar(f"SELECT COUNT(*) FROM versions WHERE version='{q(ver)}'") or 0)
    if vcnt == 0:
        run([f"INSERT INTO versions (version, build, url, notes, created_at) "
             f"VALUES ('{q(ver)}', {int(build)}, '{q(url)}', 'Обновление {q(ver)}', '{now}')"])
    print("Turso OK:", ver, "| url:", url, "| mirrors:", mirrors or "-")
    return 0

if __name__ == "__main__":
    sys.exit(main())
