#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gf.py — компилятор контейнеров .gf (GrapeScript Format v1).
Собирает телеметрию игры (скриншоты, записи, диагностику) + AI-анализ (Gemini,
бесплатный tier) в единый .gf и загружает в GitHub Release «files».

Запуск:  python3 tools/gf.py [--no-ai] [--no-upload] [--limit N]
Ключ Gemini: /home/user/.gemini_key   (только локально, в git не попадает)
"""
import base64, hashlib, json, os, re, struct, sys, time, urllib.request, urllib.error

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from turso44 import run

KEY_PATH = "/home/user/.gemini_key"
OUT_DIR = "/home/user/gf-out"
# Лёгкие/дешёвые модели вперёд — бережём бесплатные лимиты (проектные, на весь проект).
# Обычный .gf = 2-4 вызова lite-модели — это капля в лимитах.
MODELS = ["gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3.6-flash"]
AI_DAILY_BUDGET = 30   # жёсткий потолок вызовов в день, чтобы не выжимать лимиты

def q(s):
    return (s or "").replace("'", "''")

def one(sql):
    try:
        return run([sql])[0][1]
    except Exception:
        return []

# ============ Gemini ============

def gemini_key():
    try:
        return open(KEY_PATH).read().strip()
    except Exception:
        return ""

def gemini(parts, json_mode=True, tries=3, max_tokens=1600):
    """Вызов Gemini API. parts = [{"text":...}|{"inline_data":{...}}]."""
    key = gemini_key()
    if not key:
        return None
    body = {"contents": [{"parts": parts}]}
    if json_mode:
        body["generationConfig"] = {"responseMimeType": "application/json", "maxOutputTokens": max_tokens}
    last = ""
    for model in MODELS[:tries]:
        url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
        req = urllib.request.Request(url, data=json.dumps(body).encode(),
                                     headers={"x-goog-api-key": key, "Content-Type": "application/json"})
        try:
            d = json.load(urllib.request.urlopen(req, timeout=180))
            text = d["candidates"][0]["content"]["parts"][0]["text"]
            try:
                return {"model": model, "data": json.loads(text)}
            except Exception:
                return {"model": model, "data": {"text": text}}
        except urllib.error.HTTPError as e:
            last = f"{model}: HTTP {e.code} {e.read()[:120]}"
            if e.code in (400, 404, 429):
                continue
        except Exception as e:
            last = f"{model}: {e}"
    print("  ai err:", last)
    return None

# ============ Сбор данных ============

def collect(limit):
    d = {}
    d["shots"] = []
    for r in one(f"SELECT id, ts, version, device, reason, meta, img FROM telemetry_shots WHERE COALESCE(done,0)=0 ORDER BY id LIMIT {limit}"):
        d["shots"].append({"id": r[0], "ts": r[1], "version": r[2], "device": r[3],
                           "reason": r[4], "meta": r[5], "img": r[6]})
    d["videos"] = []
    for r in one(f"SELECT id, ts, version, device, meta, dur, size, chunks FROM telemetry_videos WHERE status='new' ORDER BY id LIMIT {limit}"):
        vid, chunks = r[0], int(r[7] or 0)
        blob = b""
        for cr in one(f"SELECT data FROM telemetry_video_chunks WHERE video_id={int(vid)} ORDER BY idx"):
            try:
                blob += base64.b64decode(cr[0])
            except Exception:
                pass
        d["videos"].append({"id": vid, "ts": r[1], "version": r[2], "device": r[3],
                            "meta": r[4], "dur": r[5], "size": r[6], "blob": blob})
    d["telemetry"] = [{"ts": r[0], "version": r[1], "device": r[2], "fps": r[3], "mem": r[4], "q": r[5]}
                      for r in one("SELECT ts, version, device, fps, mem_mb, quality FROM telemetry ORDER BY ts DESC LIMIT 400")]
    d["events"] = [{"ts": r[0], "version": r[1], "device": r[2], "kind": r[3], "meta": r[4]}
                   for r in one("SELECT ts, version, device, kind, meta FROM diag_events ORDER BY id DESC LIMIT 150")]
    d["diag"] = [{"ts": r[0], "version": r[1], "device": r[2], "meta": r[3]}
                 for r in one("SELECT ts, version, device, meta FROM diagnostics ORDER BY id DESC LIMIT 20")]
    d["releases"] = [{"build": r[0], "version": r[1], "channel": r[2]}
                     for r in one("SELECT build, version, channel FROM releases ORDER BY build DESC LIMIT 5")]
    return d

# ============ AI-анализ ============

SHOT_PROMPT = """Ты аналитик производительности мобильной игры Samsa Smash (аркада про самс, top-down).
Ниже несколько кадров игрового экрана (подписаны «КАДР N»). Ответь СТРОГО JSON:
{"shots":[{"id":N,"scene":"что на кадре (1-2 предложения)","load":"нагрузка: эффекты/частицы/враги","issues":["проблемы кадра"],"perf_hints":["оптимизации кадра"]}]}
Кратко, без воды."""

AGG_PROMPT = """Ты — главный инженер оптимизации мобильной игры Samsa Smash.
Ниже собраны: описание кадров (JSON), статистика FPS/памяти/качества, события диагностики (авто-изменения качества, перегревы).
Составь итог СТРОГО JSON:
{"summary":"общая картина сессии (5-8 предложений)",
 "issues":[{"severity":"high|med|low","where":"где проблема","what":"что происходит","evidence":"доказательство из данных"}],
 "optimizations":[{"target":"что менять в игре/коде","change":"конкретное изменение","why":"почему","expected":"ожидаемый эффект"}]}
Оптимизации должны быть конкретными и применимыми (частицы, эффекты, качество, частота кадров, память, логика волн)."""

def ai_budget_ok():
    """Дневной потолок вызовов AI — бережём бесплатные лимиты проекта."""
    os.makedirs(OUT_DIR, exist_ok=True)
    p = os.path.join(OUT_DIR, ".ai_calls")
    today = time.strftime("%Y-%m-%d")
    try:
        d = json.load(open(p))
        if d.get("day") != today:
            d = {"day": today, "n": 0}
    except Exception:
        d = {"day": today, "n": 0}
    return d["n"] < AI_DAILY_BUDGET, d

def ai_call_made(d):
    d["n"] += 1
    try:
        json.dump(d, open(os.path.join(OUT_DIR, ".ai_calls"), "w"))
    except Exception:
        pass

def ai_analyze(data):
    out = {"model": "none", "summary": "", "issues": [], "optimizations": [],
           "shots": {}, "videos": {}}
    if not gemini_key():
        out["summary"] = "Gemini API ключ не задан — AI-анализ пропущен."
        return out
    ok, budget = ai_budget_ok()
    if not ok:
        out["summary"] = "Дневной бюджет AI исчерпан (%d вызовов) — бережём лимиты." % budget["n"]
        return out
    # --- кадры батчами по 4 в один запрос (2 вызова максимум) ---
    imgs = []
    for s in data["shots"]:
        try:
            imgs.append((s["id"], s["reason"], base64.b64decode(s["img"])))
        except Exception:
            pass
    desc_for_agg = []
    IMGS_PER_CALL = 4
    for bi in range(0, min(len(imgs), 8), IMGS_PER_CALL):
        batch = imgs[bi:bi + IMGS_PER_CALL]
        parts = [{"text": SHOT_PROMPT + "\n\n" + "\n".join("КАДР %d (reason=%s):" % (i, r) for i, r, _ in batch)}]
        for i, r, img in batch:
            parts.append({"text": "КАДР %d:" % i})
            parts.append({"inline_data": {"mime_type": "image/jpeg", "data": base64.b64encode(img).decode()}})
        ok, budget = ai_budget_ok()
        if not ok:
            break
        res = gemini(parts, max_tokens=1400)
        ai_call_made(budget)
        time.sleep(2)
        if res:
            out["model"] = res["model"]
            for item in (res["data"].get("shots") or []):
                try:
                    sid = int(item.get("id"))
                except Exception:
                    continue
                out["shots"][f"shots/{sid}.jpg"] = item
                sm = next((x for x in data["shots"] if int(x["id"]) == sid), None)
                desc_for_agg.append({"shot": sid, "reason": sm["reason"] if sm else "",
                                     "meta": sm["meta"] if sm else "", "ai": item})
    # --- записи: только если есть, не больше одной, на лёгкой модели ---
    for v in data["videos"][:1]:
        if not v["blob"] or len(v["blob"]) > 9_000_000:
            continue
        ok, budget = ai_budget_ok()
        if not ok:
            break
        res = gemini([{"text": "Проанализируй запись игрового процесса Samsa Smash. СТРОГО JSON: {\"scene\":\"что происходит\",\"issues\":[\"проблемы\"],\"perf_hints\":[\"оптимизации\"]}"},
                      {"inline_data": {"mime_type": "video/mp4", "data": base64.b64encode(v["blob"]).decode()}}],
                     max_tokens=1200)
        ai_call_made(budget)
        time.sleep(2)
        if res:
            out["model"] = res["model"]
            out["videos"][f"videos/{v['id']}.mp4"] = res["data"]
    # --- один агрегатный вызов ---
    fps = []
    for t in data["telemetry"]:
        try:
            fps.append(float(t["fps"]))
        except Exception:
            pass
    stats = {
        "fps_avg": round(sum(fps) / len(fps), 1) if fps else None,
        "fps_min": round(min(fps), 1) if fps else None,
        "samples": len(fps),
        "quality_changes": [e for e in data["events"] if e["kind"] == "quality"][:15],
        "devices": list({t["device"] for t in data["telemetry"]}),
        "shots_meta": desc_for_agg[:8],
    }
    ok, budget = ai_budget_ok()
    if ok:
        res = gemini([{"text": AGG_PROMPT + "\n\nДАННЫЕ:\n" + json.dumps(stats, ensure_ascii=False)[:24000]}],
                     max_tokens=1800)
        ai_call_made(budget)
        time.sleep(1)
        if res:
            out["model"] = res["model"]
            d = res["data"]
            out["summary"] = d.get("summary", "")
            out["issues"] = d.get("issues", [])
            out["optimizations"] = d.get("optimizations", [])
    out["ai_calls_used"] = budget.get("n", 0)
    return out

# ============ Сборка контейнера ============

def build_gf(data, ai, codename=""):
    os.makedirs(OUT_DIR, exist_ok=True)
    fps = []
    for t in data["telemetry"]:
        try:
            fps.append(float(t["fps"]))
        except Exception:
            pass
    waves = []
    kills = 0
    for s in data["shots"]:
        try:
            m = json.loads(s["meta"] or "{}")
            if "wave" in m and m["wave"] not in waves:
                waves.append(m["wave"])
            kills = max(kills, int(m.get("kills", 0)))
        except Exception:
            pass
    qchanges = []
    for e in data["events"]:
        if e["kind"] == "quality":
            try:
                m = json.loads(e["meta"] or "{}")
                m["ts"] = e["ts"]
                qchanges.append(m)
            except Exception:
                pass
    manifest = {
        "fmt": "gf/1",
        "created": int(time.time() * 1000),
        "codename": codename,
        "game": {
            "version": data["shots"][0]["version"] if data["shots"] else (data["videos"][0]["version"] if data["videos"] else "?"),
            "build": None,
            "device": data["shots"][0]["device"] if data["shots"] else "?",
        },
        "window": {
            "from": min([int(s["ts"]) for s in data["shots"]] or [0]),
            "to": max([int(s["ts"]) for s in data["shots"]] or [0]),
        },
        "stats": {
            "shots": len(data["shots"]),
            "videos": len(data["videos"]),
            "fps_avg": round(sum(fps) / len(fps), 1) if fps else None,
            "fps_min": round(min(fps), 1) if fps else None,
            "fps_samples": len(fps),
            "thermal_max": 0,
            "waves": sorted(waves),
            "kills_max": kills,
            "quality_changes": qchanges[:40],
            "diag_events": data["events"][:60],
            "diagnostics": data["diag"][:10],
            "telemetry_tail": data["telemetry"][:120],
            "releases": data["releases"],
        },
        "ai": ai,
        "entries": [],
    }
    try:
        th = [json.loads(e["meta"] or "{}").get("thermal", 0) for e in data["events"]]
        manifest["stats"]["thermal_max"] = max([int(x) for x in th if x is not None] or [0])
    except Exception:
        pass
    blobs = []
    off = 0

    def add(name, kind, blob, meta=None, ai_ref=None):
        nonlocal off
        manifest["entries"].append({
            "name": name, "kind": kind, "off": off, "len": len(blob),
            "sha1": hashlib.sha1(blob).hexdigest(),
            "meta": meta or {}, "ai_ref": ai_ref,
        })
        blobs.append(blob)
        off += len(blob)

    for s in data["shots"]:
        try:
            img = base64.b64decode(s["img"])
        except Exception:
            continue
        meta = {}
        try:
            meta = json.loads(s["meta"] or "{}")
        except Exception:
            pass
        meta["id"] = s["id"]
        meta["ts"] = s["ts"]
        meta["reason"] = s["reason"]
        add(f"shots/{s['id']}.jpg", "shot", img, meta, f"shots/{s['id']}.jpg")
    for v in data["videos"]:
        if not v["blob"]:
            continue
        meta = {"id": v["id"], "ts": v["ts"], "dur": v["dur"], "size": v["size"]}
        try:
            meta.update(json.loads(v["meta"] or "{}"))
        except Exception:
            pass
        add(f"videos/{v['id']}.mp4", "video", v["blob"], meta, f"videos/{v['id']}.mp4")
    meta_blob = json.dumps({"telemetry": data["telemetry"], "events": data["events"],
                            "diag": data["diag"]}, ensure_ascii=False).encode()
    add("meta/telemetry.json", "meta", meta_blob)

    mbytes = json.dumps(manifest, ensure_ascii=False).encode()
    name = "gf-%s-%s.gf" % (manifest["game"]["version"] or "x", time.strftime("%Y%m%d-%H%M%S"))
    path = os.path.join(OUT_DIR, name)
    with open(path, "wb") as f:
        f.write(b"GRAPEGF1")
        f.write(struct.pack("<I", len(mbytes)))
        f.write(mbytes)
        for b in blobs:
            f.write(b)
    os.makedirs(os.path.join(OUT_DIR, "manifests"), exist_ok=True)
    open(os.path.join(OUT_DIR, "manifests", name + ".json"), "w", encoding="utf-8").write(
        json.dumps(manifest, ensure_ascii=False, indent=1))
    return path, name, manifest

# ============ Загрузка на GitHub «files» ============

def gh_auth():
    try:
        cfg = open("/home/user/samsa/.git/config").read()
        return re.search(r"ghp_[A-Za-z0-9]+", cfg).group(0)
    except Exception:
        return ""

def upload_files(path, name):
    tok = gh_auth()
    if not tok:
        print("  upload: нет GitHub токена")
        return False
    AUTH = {"Authorization": "Bearer " + tok, "User-Agent": "samsa", "Accept": "application/vnd.github+json"}
    try:
        rel = json.load(urllib.request.urlopen(urllib.request.Request(
            "https://api.github.com/repos/GrapeGG-developer/samsa/releases/tags/files", headers=AUTH)))
        rid = rel["id"]
        assets = json.load(urllib.request.urlopen(urllib.request.Request(rel["assets_url"], headers=AUTH)))
        for a in assets:
            if a["name"] == name:
                urllib.request.urlopen(urllib.request.Request(a["url"], headers=AUTH, method="DELETE"))
        data = open(path, "rb").read()
        req = urllib.request.Request(
            f"https://uploads.github.com/repos/GrapeGG-developer/samsa/releases/{rid}/assets?name={name}",
            data=data, headers={**AUTH, "Content-Type": "application/octet-stream"})
        r = json.load(urllib.request.urlopen(req, timeout=600))
        print("  uploaded:", r.get("name"), r.get("size"))
        return True
    except Exception as e:
        print("  upload err:", e)
        return False

# ============ main ============

def main():
    args = sys.argv[1:]
    use_ai = "--no-ai" not in args
    use_upload = "--no-upload" not in args
    limit = 12
    if "--limit" in args:
        try:
            limit = int(args[args.index("--limit") + 1])
        except Exception:
            pass
    data = collect(limit)
    print(f"сбор: {len(data['shots'])} скриншотов, {len(data['videos'])} записей, "
          f"{len(data['telemetry'])} замеров, {len(data['events'])} событий")
    if not data["shots"] and not data["videos"]:
        print("нет новых данных — .gf не нужен")
        return
    ai = ai_analyze(data) if use_ai else {"model": "none", "summary": "AI выключен", "issues": [], "optimizations": [], "shots": {}, "videos": {}}
    print("ai model:", ai.get("model"), "| issues:", len(ai.get("issues", [])), "| opts:", len(ai.get("optimizations", [])))
    path, name, manifest = build_gf(data, ai)
    print(".gf ->", path, os.path.getsize(path), "bytes")
    if use_upload:
        if upload_files(path, name):
            os.remove(path)
            print("локальная копия удалена (тяжёлый файл — только на сервере)")
    # пометить обработанным
    for s in data["shots"]:
        run([f"UPDATE telemetry_shots SET done=1 WHERE id={int(s['id'])}"])
    for v in data["videos"]:
        run([f"UPDATE telemetry_videos SET status='packed' WHERE id={int(v['id'])}"])
    print("Готово:", name)

if __name__ == "__main__":
    main()
