#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""GrapeScript Portal — сервер с живой статистикой.
Статика из /home/user/grape-portal + /data.json из Turso (кэш 60 сек).
Запуск: python3 tools/portal_server.py"""
import http.server, socketserver, json, os, sys, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from turso44 import run

ROOT = "/home/user/grape-portal"
CACHE = {"t": 0, "data": None}

def one(sql):
    try:
        return run([sql])[0][1]
    except Exception:
        return []

def build_data():
    d = {}
    try:
        r = one("SELECT COUNT(*), COALESCE(SUM(in_game),0) FROM players")
        d["players_total"] = int(r[0][0]) if r else 0
        d["players_online"] = int(r[0][1]) if r else 0
    except Exception:
        d["players_total"] = d["players_online"] = 0
    try:
        r = one("SELECT version, build FROM releases ORDER BY build DESC LIMIT 1")
        d["latest_version"] = f"V{r[0][0]}-Build {r[0][1]}" if r else "—"
    except Exception:
        d["latest_version"] = "—"
    try:
        r = one("SELECT ROUND(AVG(fps),1) FROM telemetry WHERE ts > (strftime('%s','now')-86400)*1000")
        d["avg_fps"] = str(r[0][0]) if r and r[0][0] is not None else "—"
    except Exception:
        d["avg_fps"] = "—"
    for key, sql in [("shots", "SELECT COUNT(*) FROM telemetry_shots"),
                     ("videos", "SELECT COUNT(*) FROM telemetry_videos"),
                     ("feedback", "SELECT COUNT(*) FROM feedback"),
                     ("testers", "SELECT COUNT(*) FROM testers")]:
        try:
            r = one(sql)
            d[key] = int(r[0][0]) if r else 0
        except Exception:
            d[key] = 0
    return d

class H(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *a, **k):
        super().__init__(*a, directory=ROOT, **k)

    def do_GET(self):
        if self.path.startswith("/data.json"):
            now = time.time()
            if not CACHE["data"] or now - CACHE["t"] > 60:
                CACHE["data"] = build_data()
                CACHE["t"] = now
            b = json.dumps(CACHE["data"], ensure_ascii=False).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Cache-Control", "no-cache")
            self.send_header("Content-Length", str(len(b)))
            self.end_headers()
            self.wfile.write(b)
        else:
            super().do_GET()

    def log_message(self, *a):
        pass

socketserver.TCPServer.allow_reuse_address = True

if __name__ == "__main__":
    with socketserver.TCPServer(("0.0.0.0", 8080), H) as s:
        print("portal server on :8080")
        s.serve_forever()
