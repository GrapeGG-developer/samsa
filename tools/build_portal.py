#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""GrapeScript Portal — генератор веб-портала grape.gg.
Данные (новости, релизы) тянутся из Turso и запекаются в статичный index.html.
Запуск: python3 tools/build_portal.py  →  /home/user/grape-portal/index.html"""
import sys, os, html
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from turso44 import run

OUT = "/home/user/grape-portal/index.html"

PRODUCTS = [
    ("Samsa Smash", "САМСА", "Аркада про самс: волны врагов, оружие, прокачки, кооп и чат. Флагман GrapeScript.", "Samsa-v1.6.6.3.0-release.apk", "#ffb347", " "),
    ("Arena", "ARENA", "Мультиплеер-арена от GrapeScript.", "Arena-v1.0.0.0.0-release.apk", "#b78bff", "⚔️"),
    ("Eclipse", "ECLIPSE", "Eclipse v2 — инструменты GrapeScript.", "Eclipse-v2.0.1.0.0-release.apk", "#7dd3fc", " ️"),
    ("Purple Hub", "HUB", "Хаб приложений Purple.", "Purple-Hub-v1.2-release.apk", "#ff7eb6", " "),
]

def fetch():
    news = []
    try:
        cols, rows = run(["SELECT id, ts, type, content, url FROM broadcasts ORDER BY id DESC LIMIT 8"])[0]
        for r in rows:
            news.append({"id": r[0], "ts": r[1], "type": r[2], "content": r[3] or "", "url": r[4] or ""})
    except Exception as e:
        print("news err:", e)
    releases = []
    try:
        cols, rows = run(["SELECT build, version, channel, notes, created_at FROM releases ORDER BY build DESC LIMIT 6"])[0]
        for r in rows:
            releases.append({"build": r[0], "version": r[1], "channel": r[2], "notes": r[3] or "", "created_at": r[4]})
    except Exception as e:
        print("rel err:", e)
    return news, releases

def esc(s):
    return html.escape(str(s))

def fmt_ts(ts):
    try:
        import datetime
        d = datetime.datetime.utcfromtimestamp(int(ts) / 1000 if int(ts) > 10**12 else int(ts))
        return d.strftime("%d.%m.%Y")
    except Exception:
        return str(ts)

def build():
    news, releases = fetch()
    stats = {}
    try:
        from portal_server import build_data
        stats = build_data()
    except Exception:
        try:
            import importlib.util
            spec = importlib.util.spec_from_file_location("ps", os.path.join(os.path.dirname(os.path.abspath(__file__)), "portal_server.py"))
            m = importlib.util.module_from_spec(spec)
            spec.loader.exec_module(m)
            stats = m.build_data()
        except Exception as e:
            print("stats err:", e)
    def sv(k, dash="—"):
        return esc(stats.get(k, dash))
    news_html = ""
    for n in news:
        body = esc(n["content"])
        link = f'<a class="news-link" href="{esc(n["url"])}">Скачать →</a>' if n["url"] else ""
        news_html += f'''
    <article class="news">
      <div class="news-head"><span class="pill">новость #{esc(n["id"])}</span><span class="date">{fmt_ts(n["ts"])}</span></div>
      <p>{body}</p>{link}
    </article>'''

    rel_html = ""
    for r in releases:
        notes = esc(r["notes"]).replace("\n", "<br>")
        rel_html += f'''
      <div class="rel">
        <div class="rel-head"><b>V{esc(r["version"])}</b> · Build {esc(r["build"])} <span class="chan chan-{esc(r["channel"])}">{esc(r["channel"])}</span></div>
        <div class="rel-notes">{notes}</div>
      </div>'''

    prod_html = ""
    for name, tag, desc, apk, color, icon in PRODUCTS:
        prod_html += f'''
      <div class="prod">
        <div class="prod-icon" style="background:{color}22; border-color:{color}55">{icon}</div>
        <h3>{esc(name)}</h3>
        <div class="prod-tag" style="color:{color}">{esc(tag)}</div>
        <p>{esc(desc)}</p>
        <a class="dl" style="background:{color}" href="https://github.com/GrapeGG-developer/samsa/releases/download/files/{esc(apk)}">⬇ Скачать APK</a>
      </div>'''

    page = f'''<!DOCTYPE html>
<html lang="ru">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>GrapeScript — игры и инструменты компании</title>
<style>
  * {{ margin:0; padding:0; box-sizing:border-box; }}
  body {{ background:#12081f; color:#fff; font-family:system-ui,-apple-system,sans-serif; line-height:1.6; }}
  .wrap {{ max-width:1080px; margin:0 auto; padding:0 22px; }}
  nav {{ position:sticky; top:0; z-index:50; background:rgba(18,8,31,.82); backdrop-filter:blur(10px);
        border-bottom:1px solid #2b1748; }}
  nav .wrap {{ display:flex; align-items:center; gap:18px; height:62px; }}
  .logo {{ display:flex; align-items:center; gap:10px; font-weight:900; font-size:19px; letter-spacing:.5px; }}
  .logo .gr {{ width:30px; height:30px; }}
  nav a {{ color:#cbb7e8; text-decoration:none; font-size:14px; margin-left:6px; }}
  nav a:hover {{ color:#ffd257; }}
  .nav-sp {{ flex:1; }}
  .hero {{ padding:88px 0 58px; text-align:center;
    background:radial-gradient(900px 460px at 50% -10%, rgba(183,139,255,.28), transparent 68%); }}
  .hero h1 {{ font-size:clamp(38px,7vw,74px); letter-spacing:1px; font-weight:900;
    background:linear-gradient(92deg,#ffd257,#ff8a5c,#b78bff); -webkit-background-clip:text; background-clip:text; color:transparent; }}
  .hero .sub {{ color:#cbb7e8; font-size:clamp(15px,2.6vw,21px); margin-top:14px; }}
  .hero .btns {{ margin-top:30px; display:flex; gap:12px; justify-content:center; flex-wrap:wrap; }}
  .btn {{ padding:13px 30px; border-radius:14px; font-weight:800; text-decoration:none; font-size:15px; }}
  .btn-gold {{ background:#ffd257; color:#1b1026; box-shadow:0 8px 30px rgba(255,210,87,.35); }}
  .btn-ghost {{ border:2px solid #5b3d92; color:#e8dcff; }}
  section {{ padding:54px 0 22px; }}
  h2 {{ font-size:clamp(24px,4vw,36px); margin-bottom:8px; }}
  .lead {{ color:#b9a3e0; margin-bottom:26px; max-width:640px; }}
  .grid {{ display:grid; grid-template-columns:repeat(auto-fill,minmax(235px,1fr)); gap:16px; }}
  .prod {{ background:linear-gradient(165deg,#221238,#2b1748); border:1px solid #3b2564; border-radius:20px;
    padding:22px 18px; display:flex; flex-direction:column; gap:8px; transition:transform .15s, border-color .2s; }}
  .prod:hover {{ transform:translateY(-4px); border-color:#b78bff; }}
  .prod-icon {{ width:58px; height:58px; border-radius:16px; border:1.5px solid; display:flex; align-items:center;
    justify-content:center; font-size:28px; }}
  .prod h3 {{ font-size:19px; }}
  .prod-tag {{ font-size:11px; font-weight:800; letter-spacing:2px; }}
  .prod p {{ color:#cbb7e8; font-size:13.5px; flex:1; }}
  .dl {{ display:inline-block; text-align:center; padding:10px 16px; border-radius:12px; color:#1b1026;
    text-decoration:none; font-weight:800; font-size:14px; }}
  .news {{ background:#1c1030; border:1px solid #3b2564; border-radius:16px; padding:18px 20px; margin-bottom:12px; }}
  .news-head {{ display:flex; justify-content:space-between; align-items:center; margin-bottom:8px; }}
  .pill {{ background:#b78bff22; color:#b78bff; font-size:11px; font-weight:800; padding:3px 10px; border-radius:99px; letter-spacing:1px; }}
  .date {{ color:#7e6aa8; font-size:12px; }}
  .news p {{ font-size:14.5px; color:#e8dcff; }}
  .news-link {{ color:#ffd257; font-weight:700; text-decoration:none; font-size:13.5px; }}
  .rel {{ border-left:3px solid #b78bff; padding:10px 16px; margin-bottom:12px; background:#1c103088; border-radius:0 12px 12px 0; }}
  .rel-head {{ font-size:15px; margin-bottom:4px; }}
  .rel-notes {{ color:#cbb7e8; font-size:13px; }}
  .stat-grid {{ display:grid; grid-template-columns:repeat(auto-fill,minmax(150px,1fr)); gap:12px; margin-top:-18px; }}
  .stat {{ background:#1c1030; border:1px solid #3b2564; border-radius:16px; padding:16px 14px; text-align:center; }}
  .stat b {{ display:block; font-size:24px; color:#ffd257; font-weight:900; }}
  .stat span {{ color:#b9a3e0; font-size:11.5px; }}
  .chan {{ font-size:10.5px; font-weight:900; letter-spacing:1.5px; padding:2px 9px; border-radius:99px; vertical-align:middle; }}
  .chan-stable {{ background:#22c55e22; color:#5dfa8a; }}
  .chan-pilot {{ background:#ffd25722; color:#ffd257; }}
  .chan-tester {{ background:#ff7eb622; color:#ff7eb6; }}
  .id-card {{ background:linear-gradient(120deg,#2b1748,#3a2161); border:1px solid #5b3d92; border-radius:22px;
    padding:30px; display:flex; gap:22px; align-items:center; flex-wrap:wrap; }}
  .id-badge {{ width:74px; height:74px; border-radius:22px; background:#ffd257; color:#1b1026; display:flex;
    align-items:center; justify-content:center; font-size:32px; font-weight:900; }}
  .id-card h3 {{ font-size:21px; margin-bottom:4px; }}
  .id-card p {{ color:#cbb7e8; font-size:14px; max-width:520px; }}
  footer {{ margin-top:56px; border-top:1px solid #2b1748; padding:28px 0 40px; color:#7e6aa8; font-size:13px; }}
  footer .wrap {{ display:flex; justify-content:space-between; flex-wrap:wrap; gap:10px; }}
  footer a {{ color:#b9a3e0; text-decoration:none; }}
</style>
</head>
<body>
<nav><div class="wrap">
  <div class="logo">
    <svg class="gr" viewBox="0 0 32 32"><circle cx="11" cy="12" r="5.2" fill="#b78bff"/><circle cx="21" cy="12" r="5.2" fill="#b78bff"/><circle cx="16" cy="20" r="5.2" fill="#9d6ff0"/><circle cx="16" cy="8" r="4.4" fill="#d2b6ff"/><rect x="15" y="1.5" width="2" height="5" rx="1" fill="#5dfa8a"/></svg>
    GrapeScript
  </div>
  <div class="nav-sp"></div>
  <a href="#products">Продукты</a>
  <a href="#news">Новости</a>
  <a href="#releases">Релизы</a>
  <a href="#id">GrapeScript ID</a>
</div></nav>

<header class="hero"><div class="wrap">
  <h1>Игры и инструменты<br>от GrapeScript</h1>
  <div class="sub">Мы делаем Samsa Smash и всё вокруг него. Один аккаунт, одна компания, много вкуса.</div>
  <div class="btns">
    <a class="btn btn-gold" href="#products">Смотреть продукты</a>
    <a class="btn btn-ghost" href="#news">Что нового</a>
  </div>
</div></header>

<section id="stats" style="padding:0 0 10px"><div class="wrap">
  <div class="stat-grid">
    <div class="stat"><b id="stPlayers">{sv('players_total')}</b><span>игроков всего</span></div>
    <div class="stat"><b id="stOnline">{sv('players_online')}</b><span>сейчас в игре</span></div>
    <div class="stat"><b id="stVer">{sv('latest_version')}</b><span>последняя версия</span></div>
    <div class="stat"><b id="stFps">{sv('avg_fps')}</b><span>средний FPS за сутки</span></div>
    <div class="stat"><b id="stShots">{sv('shots', '0')}</b><span>скриншот-репортов</span></div>
    <div class="stat"><b id="stRecs">{sv('videos', '0')}</b><span>записей экрана</span></div>
    <div class="stat"><b id="stTesters">{sv('testers', '0')}</b><span>тестеров</span></div>
    <div class="stat"><b id="stFeedback">{sv('feedback', '0')}</b><span>фидбеков</span></div>
  </div>
</div></section>

<section id="products"><div class="wrap">
  <h2>Продукты</h2>
  <div class="lead">Всё от компании GrapeScript — скачивай и играй.</div>
  <div class="grid">{prod_html}
  </div>
</div></section>

<section id="news"><div class="wrap">
  <h2>Новости компании</h2>
  <div class="lead">Обновления, анонсы и жизнь GrapeScript.</div>
  {news_html if news_html else '<div class="news"><p>Новостей пока нет.</p></div>'}
</div></section>

<section id="releases"><div class="wrap">
  <h2>Релизы Samsa Smash</h2>
  <div class="lead">История обновлений игры.</div>
  {rel_html}
</div></section>

<section id="id"><div class="wrap">
  <div class="id-card">
    <div class="id-badge">G</div>
    <div>
      <h3>GrapeScript ID</h3>
      <p>Единый профиль для всех продуктов компании: ник, аватар, друзья и покупки — везде одинаково. Уже работает в Samsa Smash, скоро — на портале: вход по коду друга и статистика.</p>
    </div>
  </div>
</div></section>

<footer><div class="wrap">
  <div>© 2026 GrapeScript · Samsa Smash · Arena · Eclipse · Purple Hub</div>
  <div><a href="https://github.com/GrapeGG-developer/samsa/releases/download/files/Samsa-v1.6.6.3.0-release.apk">Последний Samsa Smash</a></div>
</div></footer>
<script>
fetch('data.json').then(function(r){{ return r.json(); }}).then(function(d) {{
  var set = function(id, v) {{ var e = document.getElementById(id); if (e) e.textContent = v; }};
  set('stPlayers', d.players_total); set('stOnline', d.players_online);
  set('stVer', d.latest_version); set('stFps', d.avg_fps);
  set('stShots', d.shots); set('stRecs', d.videos);
  set('stTesters', d.testers); set('stFeedback', d.feedback);
}}).catch(function(){{}});
</script>
</body>
</html>'''
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    open(OUT, "w", encoding="utf-8").write(page)
    print("portal ->", OUT, len(page), "bytes;", len(news), "news,", len(releases), "releases")

if __name__ == "__main__":
    build()
