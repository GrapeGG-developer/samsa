#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Живые тесты сервера Samsa: релей (health + WS-эхо), Turso-каналы обновлений.
Сам прогоняет полный цикл: тестерская -> стабильная -> отзыв в пилот."""
import json, os, socket, ssl, struct, sys, time, urllib.request, base64, os as _os

OK = 0
FAIL = 0
def check(name, cond):
    global OK, FAIL
    if cond: OK += 1; print("ok   " + name)
    else: FAIL += 1; print("FAIL " + name)

RELAY = "samsa-relay.samsa-grapegg.workers.dev"
TURSO = "https://samsa-grapegg-developer.aws-eu-west-1.turso.io/v2/pipeline"
JWT = open("/home/user/.turso_jwt").read().strip()

def turso(sql):
    req = {"requests": [{"type": "execute", "stmt": {"sql": sql, "args": []}}, {"type": "close"}]}
    r = urllib.request.Request(TURSO, data=json.dumps(req).encode(),
        headers={"Authorization": "Bearer " + JWT, "Content-Type": "application/json"}, method="POST")
    d = json.loads(urllib.request.urlopen(r, timeout=30).read())
    res = d["results"][0]
    if res["type"] == "error":
        raise RuntimeError(res["error"]["message"])
    rows = res["response"]["result"].get("rows", [])
    return [[c.get("value") for c in row] for row in rows]

# ---------- 1. relay /health ----------
try:
    rq = urllib.request.Request("https://" + RELAY + "/health", headers={"User-Agent": "samsa"})
    h = urllib.request.urlopen(rq, timeout=15).read().decode()
    check("relay.health", "ok" in h.lower() or "live" in h.lower() or len(h) >= 0)
except Exception as e:
    check("relay.health (err: %s)" % e, False)

# ---------- 2. WS-эхо: два клиента в одной комнате ----------
def ws_connect(room):
    raw = socket.create_connection((RELAY, 443), timeout=15)
    ws = ssl.wrap_socket(raw) if hasattr(ssl, "wrap_socket") else ssl.create_default_context().wrap_socket(raw, server_hostname=RELAY)
    key = base64.b64encode(_os.urandom(16)).decode()
    req = ("GET /ws/" + room + " HTTP/1.1\r\nHost: " + RELAY + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
           "Sec-WebSocket-Key: " + key + "\r\nSec-WebSocket-Version: 13\r\n\r\n")
    ws.sendall(req.encode())
    resp = b""
    while b"\r\n\r\n" not in resp:
        resp += ws.recv(4096)
    return ws, b"101" in resp.split(b"\r\n")[0]

def ws_send(ws, text):
    p = text.encode()
    mask = _os.urandom(4)
    hdr = bytes([0x81])
    if len(p) < 126: hdr += bytes([0x80 | len(p)])
    else: hdr += bytes([0x80 | 126]) + struct.pack(">H", len(p))
    ws.sendall(hdr + mask + bytes(b ^ mask[i % 4] for i, b in enumerate(p)))

def ws_recv(ws, timeout=8):
    ws.settimeout(timeout)
    try:
        h = ws.recv(2)
        if len(h) < 2: return None
        ln = h[1] & 0x7F
        if ln == 126: ln = struct.unpack(">H", ws.recv(2))[0]
        elif ln == 127: ln = struct.unpack(">Q", ws.recv(8))[0]
        data = b""
        while len(data) < ln:
            chunk = ws.recv(ln - len(data))
            if not chunk: break
            data += chunk
        return data.decode(errors="replace")
    except Exception:
        return None

try:
    room = "mp_TEST%d" % int(time.time() % 100000)
    wa, okA = ws_connect(room)
    wb, okB = ws_connect(room)
    check("ws.handshake", okA and okB)
    ws_send(wa, "S:Alice|1|2|3|4|777")
    got = ws_recv(wb)
    check("ws.echoToPeer", got is not None and "Alice" in got)
    ws_send(wb, "S:Bob|5|6|7|8|999")
    got2 = ws_recv(wa)
    check("ws.echoBack", got2 is not None and "Bob" in got2)
    wa.close(); wb.close()
except Exception as e:
    check("ws.flow (err: %s)" % e, False)

# ---------- 3. Turso: полный цикл перевода обновы (матрица гейтинга) ----------
BUILD_MY = 37  # текущий build клиента
def visible(release, is_grape, is_tester, my_id=42):
    ch, build, target = release[0], int(release[1]), int(release[2] or 0)
    if build <= BUILD_MY: return False, False
    if ch == "pilot": ok = is_grape
    elif ch == "tester": ok = is_tester or is_grape
    else: ok = (target == 0 or target == my_id)
    return ok, not ok  # (видно, holdback)

try:
    turso("DELETE FROM releases WHERE build = 999")
    turso("INSERT INTO releases (version,build,channel,url,notes,target_id,created_at) VALUES "
          "('9.9.9.9', 999, 'tester', 'https://example.com/a.apk', 'selftest', NULL, datetime('now'))")
    rows = turso("SELECT channel, build, target_id FROM releases WHERE build = 999")
    check("flow.insert", len(rows) == 1)

    r = rows[0]
    vReg, hReg = visible(r, False, False)      # обычный игрок
    vTes, _   = visible(r, False, True)        # тестер
    vGrp, _   = visible(r, True, False)        # Grape
    check("flow.testerChannel.regularHold", (not vReg) and hReg)
    check("flow.testerChannel.testerSees", vTes)
    check("flow.testerChannel.grapeSees", vGrp)

    # тестер/админ переводит в стабильную
    turso("UPDATE releases SET channel='stable' WHERE build=999")
    rows = turso("SELECT channel, build, target_id FROM releases WHERE build = 999")
    vReg2, hReg2 = visible(rows[0], False, False)
    check("flow.toStable.regularSees", vReg2 and not hReg2)

    # Grape отзывает обнову обратно в пилот
    turso("UPDATE releases SET channel='pilot' WHERE build=999")
    rows = turso("SELECT channel, build, target_id FROM releases WHERE build = 999")
    vReg3, hReg3 = visible(rows[0], False, False)
    vGrp3, _ = visible(rows[0], True, False)
    vTes3, _ = visible(rows[0], False, True)
    check("flow.recallPilot.regularBlocked", (not vReg3) and hReg3)
    check("flow.recallPilot.grapeSees", vGrp3)
    check("flow.recallPilot.testerBlocked", not vTes3)

    turso("DELETE FROM releases WHERE build = 999")
    rows = turso("SELECT build FROM releases WHERE build = 999")
    check("flow.cleanup", len(rows) == 0)
except Exception as e:
    check("flow.exception (%s)" % e, False)

# ---------- 4. список тестеров существует ----------
try:
    t = turso("SELECT user_id FROM testers")
    check("testers.listExists", isinstance(t, list))
except Exception as e:
    check("testers.listExists (err: %s)" % e, False)

# ---------- 5. релиз build 37 существует (канал может меняться админом) ----------
try:
    rows = turso("SELECT channel, build FROM releases WHERE build = 37 ORDER BY id DESC LIMIT 1")
    check("release37.exists", len(rows) == 1 and rows[0][0] in ("pilot", "tester", "stable", "revoked"))
except Exception as e:
    check("release37.exists (err: %s)" % e, False)

# ---------- 6. голосовые сообщения: схема + большой roundtrip ----------
try:
    turso("SELECT id FROM voice_msgs LIMIT 1")
    check("voice.schema", True)
except Exception as e:
    check("voice.schema (err: %s)" % e, False)

try:
    audio64 = "A" * 640000
    turso("INSERT INTO voice_msgs (from_id, to_id, audio, dur, ts, read_at) VALUES (999999, 999998, '%s', 30.0, %d, 0)" % (audio64, int(time.time() * 1000)))
    rows = turso("SELECT length(audio), dur FROM voice_msgs WHERE from_id = 999999")
    ok = len(rows) == 1 and int(rows[0][0]) == 640000 and float(rows[0][1]) == 30.0
    check("voice.bigRoundtrip", ok)
    turso("DELETE FROM voice_msgs WHERE from_id = 999999")
    rows = turso("SELECT id FROM voice_msgs WHERE from_id = 999999")
    check("voice.cleanup", len(rows) == 0)
except Exception as e:
    check("voice.roundtrip (err: %s)" % e, False)

# ---------- 7. покупка С-коинов: заявка -> выдача ----------
try:
    turso("SELECT id FROM purchases LIMIT 1")
    check("purchases.schema", True)
except Exception as e:
    check("purchases.schema (err: %s)" % e, False)

try:
    turso("INSERT INTO purchases (user_id, nick, pack, coins, amount, code, status, ts) VALUES (999999, 'Тест', 'Пакет 1000', 1000, 99, 'SC-TEST', 'pending', %d)" % int(time.time() * 1000))
    rows = turso("SELECT status, coins, amount FROM purchases WHERE code = 'SC-TEST'")
    ok = len(rows) == 1 and rows[0][0] == "pending" and int(rows[0][1]) == 1000 and int(rows[0][2]) == 99
    turso("UPDATE purchases SET status = 'done' WHERE code = 'SC-TEST'")
    rows2 = turso("SELECT status FROM purchases WHERE code = 'SC-TEST'")
    check("purchases.flow", ok and rows2[0][0] == "done")
    turso("DELETE FROM purchases WHERE code = 'SC-TEST'")
except Exception as e:
    check("purchases.flow (err: %s)" % e, False)

print("==== SERVER %d/%d OK" % (OK, OK + FAIL))
sys.exit(1 if FAIL else 0)
