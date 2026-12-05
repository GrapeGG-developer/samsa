#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Turso helper (v2 pipeline). Использование: python3 tools/turso44.py "SQL" ["SQL" ...]"""
import json, sys, urllib.request, re

JWT = open("/home/user/.turso_jwt").read().strip()
URL = "https://samsa-grapegg-developer.aws-eu-west-1.turso.io/v2/pipeline"

def run(sqls):
    reqs = [{"type": "execute", "stmt": {"sql": s}} for s in sqls] + [{"type": "close"}]
    r = urllib.request.Request(URL, data=json.dumps({"requests": reqs}).encode(),
                               headers={"Authorization": "Bearer " + JWT, "Content-Type": "application/json"})
    d = json.load(urllib.request.urlopen(r, timeout=60))
    out = []
    for i, res in enumerate(d.get("results", [])[:len(sqls)]):
        resp = res.get("response", {})
        rows = resp.get("result", {}).get("rows", [])
        cols = [c["name"] for c in resp.get("result", {}).get("columns", [])]
        out.append((cols, [[c.get("value") for c in row] for row in rows]))
    return out

if __name__ == "__main__":
    for sql in sys.argv[1:]:
        print("SQL:", sql[:100])
        try:
            for cols, rows in run([sql]):
                print("  cols:", cols)
                for row in rows:
                    print("  ", row)
        except Exception as e:
            print("  ERR:", e)
