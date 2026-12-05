# .gf — GrapeScript Format (v1)

Фирменный контейнер GrapeScript: максимальные данные об игре для AI-оптимизации.
Собирается `tools/gf.py` из телеметрии игры + анализа нейросети (Gemini),
хранится в GitHub Release **«files»** (тяжёлые файлы — только туда).

## Структура (бинарная, little-endian)

```
смещение 0:  magic  "GRAPEGF1"            8 байт
смещение 8:  manifest_len                 u32 LE
смещение 12: manifest JSON (UTF-8)        manifest_len байт
далее:       блобы подряд                 по оффсетам из manifest.entries
```

## manifest JSON

```json
{
  "fmt": "gf/1",
  "created": 1796481000000,
  "codename": "Авто",
  "game": { "version": "1.6.6.4.0", "build": 47, "device": "2602BPC18G", "api": 37 },
  "window": { "from": 1796470000000, "to": 1796481000000 },
  "stats": {
    "shots": 3, "videos": 1,
    "fps_avg": 113.4, "fps_min": 88.0,
    "mem_avg_mb": 16, "mem_max_mb": 256,
    "thermal_max": 0,
    "waves": [1, 2, 3], "kills_total": 55, "deaths": 1,
    "quality_changes": [{ "ts": 0, "from": 1400, "to": 1280, "reason": "fps_low", "fps": 33.2 }],
    "diag_events": [ ... ],
    "releases": [ { "build": 47, "version": "1.6.6.4.0", "channel": "pilot" } ]
  },
  "ai": {
    "model": "gemini-3.8-flash",
    "summary": "…что происходит в сессии…",
    "issues": [ { "severity": "high|med|low", "where": "…", "what": "…", "evidence": "…" } ],
    "optimizations": [ { "target": "…", "change": "…", "why": "…", "expected": "…" } ],
    "shots": { "shots/1.jpg": "описание кадра", ... },
    "videos": { "videos/1.mp4": "разбор записи", ... }
  },
  "entries": [
    { "name": "shots/1.jpg", "kind": "shot|video|meta", "off": 1234, "len": 5678,
      "sha1": "…", "meta": { …полный metaJson из игры… }, "ai_ref": "shots/1.jpg" }
  ]
}
```

## Принципы

- **Максимум данных**: ничего не выбрасываем — сырые meta-объекты, все кадры,
  записи, события диагностики, тренды FPS, изменения качества.
- **AI-слой**: каждый кадр и запись описаны нейросетью; сверху — сводка, проблемы
  и конкретные предложения по оптимизации (с evidence).
- **Портируемость**: контейнер читается за 50 строк Python (`tools/gf_read.py`).
- **Хранилище**: только GitHub Release «files» (Cloudflare R2/Workers платные — не используем).
