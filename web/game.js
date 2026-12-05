/* Samsa Smash — Web Edition
   Честный порт логики Game.java (Android) на JS + Canvas.
   V1.6.6.1.0-Build 44. Работает и в браузере, и в node (рамка кадров). */
(function (global) {
  "use strict";

  const ARENA_R = 21.5;

  // dmg, rate (выстр/сек), дробь, разброс, AoE-радиус — как weaponStats() в Game.java
  const WEAPONS = {
    fork:     { dmg: 13, rate: 3.6,  spread: 0.012, aoe: 0,   name: "Вилка",       icon: "\uD83D\uDD2A" },
    spoon:    { dmg: 26, rate: 1.7,  spread: 0.01,  aoe: 0,   name: "Ложка",       icon: "\uD83E\uDD44" },
    samsagun: { dmg: 30, rate: 1.25, spread: 0.02,  aoe: 1.6, name: "Самса-ган",   icon: "\uD83D\uDD2B" },
    dough:    { dmg: 58, rate: 0.75, spread: 0.02,  aoe: 2.6, name: "Тестомёт",    icon: "\uD83C\uDF5E" },
    minigun:  { dmg: 8,  rate: 7.5,  spread: 0.07,  aoe: 0,   name: "Миниган",     icon: "\uD83D\uDD29" },
  };

  const UPG_NAMES = ["Точная рука","Скорострельность","Желудок героя","Регенерация","Лёгкие ноги",
    "Дульный разлёт","Критический голод","Вампиризм","Магнит для монет","Ударная волна+","Броня теста",
    "Смертельный крит","Тяжёлые снаряды","Быстрый шок","Пиратский флаг","Жажда знаний","Второе дыхание",
    "Мастер выживания","Пробивающие пули","Самонаведение","Мощные снаряды","Скоростные пули","Точность",
    "Живучесть","Учёный","Феникс","Золотая лихорадка","Шок-мастер"];

  // applyUpgrade() из Game.java — точные множители
  function applyUpgrade(g, id) {
    switch (id) {
      case 0: g.dmgMul *= 1.25; break;
      case 1: g.rateMul *= 1.18; break;
      case 2: g.hpMax *= 1.25; g.hp = g.hpMax; break;
      case 3: g.hpRegen += 0.7; break;
      case 4: g.speed *= 1.12; break;
      case 5: g.dmgMul *= 1.12; g.rateMul *= 1.08; break;
      case 6: g.crit += 0.07; break;
      case 7: g.lifesteal += 0.025; break;
      case 8: g.magnet += 1.5; break;
      case 9: g.shockR *= 1.25; g.shockDmg *= 1.2; g.shockCdMax *= 0.85; break;
      case 10: g.armor = Math.min(0.45, g.armor + 0.08); break;
      case 11: g.critMul += 0.45; g.crit += 0.03; break;
      case 12: g.dmgMul *= 1.15; g.critMul += 0.25; break;
      case 13: g.shockCdMax *= 0.75; g.shockR *= 1.1; break;
      case 14: g.coinMul *= 1.15; break;
      case 15: g.xpMul *= 1.2; break;
      case 16: g.revive++; break;
      case 17: g.hpMax *= 1.12; g.hpRegen += 0.3; break;
      case 18: g.pierce += 1; break;
      case 19: g.homing += 0.5; break;
      case 20: g.bulletSize *= 1.35; g.dmgMul *= 1.08; break;
      case 21: g.shotSpd *= 1.25; break;
      case 22: g.crit += 0.05; g.critMul += 0.2; break;
      case 23: g.hpMax *= 1.15; g.armor = Math.min(0.45, g.armor + 0.04); break;
      case 24: g.xpMul *= 1.25; g.magnet += 1; break;
      case 25: g.revive++; g.hpMax *= 1.2; break;
      case 26: g.coinMul *= 1.25; break;
      case 27: g.shockR *= 1.2; g.shockCdMax *= 0.8; break;
    }
  }

  function rnd(a, b) { return a + Math.random() * (b - a); }

  function createGame(mode, weaponId) {
    const g = {
      mode: mode === "survival" ? 1 : 0,        // 0=волны, 1=выживание
      weapon: WEAPONS[weaponId] ? weaponId : "fork",
      px: 0, pz: 0, hp: 100, hpMax: 100, speed: 6.1,
      dmgMul: 1, rateMul: 1, coinMul: 1, xpMul: 1,
      hpRegen: 0, armor: 0, crit: 0, critMul: 2.0, lifesteal: 0, magnet: 0,
      shockR: 3.2, shockDmg: 18, shockCd: 0, shockCdMax: 3.5,
      pierce: 0, homing: 0, bulletSize: 1, shotSpd: 1, revive: 0,
      wave: 1, waveQuota: 7, spawned: 0, waveT: 0, spawnT: 1.1, breakT: 0,
      kills: 0, wavesCleared: 0, runCoins: 0, xp: 0, level: 1, xpNeed: 25,
      fireT: 0, time: 0, dead: false, paused: false, offers: null,
      enemies: [], bullets: [], coins: [], fx: [], shake: 0,
      flash: 0, dmgFlash: 0, best: 0,
    };
    return g;
  }

  function waveQuotaFor(g) {
    if (g.mode === 1) return 8 + g.wave * 3;
    return (g.wave % 5 === 0) ? (2 + Math.floor(g.wave / 2)) : (5 + g.wave * 2);
  }
  function breakLen(g) { return g.mode === 1 ? 2 : 7; }
  function score(g) { return g.kills * 10 + g.wavesCleared * 25 + Math.floor(g.runCoins / 5); }

  function spawnEnemy(g) {
    const w = g.wave;
    let type = "bun";
    const r = Math.random();
    if (g.mode === 1 && w % 10 === 0 && g.spawned === 0) type = "megaboss";
    else if (g.mode === 0 && w % 5 === 0 && g.spawned === 0) type = "boss";
    else if (r < 0.18 && w > 2) type = "fast";
    else if (r < 0.32 && w > 3) type = "brute";
    const a = rnd(0, Math.PI * 2);
    const d = ARENA_R - 1.2;
    const e = {
      x: Math.cos(a) * d, z: Math.sin(a) * d,
      hp: 22 + w * 7.5, hpMax: 22 + w * 7.5,
      speed: 2.1 + w * 0.05, dmg: 7 + w * 0.75,
      size: 1, type: type, hitT: 0, atkCd: 0, flash: 0,
    };
    if (type === "fast") { e.speed *= 1.75; e.hp *= 0.6; e.hpMax = e.hp; e.size = 0.85; }
    if (type === "brute") { e.speed *= 0.72; e.hp *= 2.6; e.hpMax = e.hp; e.size = 1.35; e.dmg *= 1.5; }
    if (type === "boss") { e.speed *= 0.78; e.hp *= 9; e.hpMax = e.hp; e.size = 2.2; e.dmg *= 2; }
    if (type === "megaboss") { e.speed *= 0.6; e.hp *= 26; e.hpMax = e.hp; e.size = 3; e.dmg *= 2.5; }
    g.enemies.push(e);
  }

  function dropCoin(g, e) {
    const n = e.type === "boss" || e.type === "megaboss" ? 12 : (Math.random() < 0.35 ? 2 : 1);
    for (let i = 0; i < n; i++) {
      g.coins.push({
        x: e.x + rnd(-1, 1), z: e.z + rnd(-1, 1),
        value: (e.type === "megaboss" ? 650 : e.type === "boss" ? 400 : 100 + Math.floor(rnd(0, 120))),
        t: 0,
      });
    }
  }

  function damageEnemy(g, e, dmg, isCrit) {
    e.hp -= dmg; e.flash = 0.15;
    if (g.lifesteal > 0) g.hp = Math.min(g.hpMax, g.hp + dmg * g.lifesteal);
    if (e.hp <= 0) {
      g.kills++;
      g.fx.push({ kind: "pop", x: e.x, z: e.z, t: 0, size: e.size });
      dropCoin(g, e);
      g.xp += (6 + g.wave * 1.4) * g.xpMul;
      if (g.xp >= g.xpNeed) {
        g.xp -= g.xpNeed; g.level++; g.xpNeed = 25 + g.level * 14;
        g.offers = pickOffers(); g.paused = true;
      }
      return true;
    }
    return false;
  }

  function pickOffers() {
    const pool = [];
    for (let i = 0; i < 28; i++) pool.push(i);
    const out = [];
    for (let k = 0; k < 3; k++) out.push(pool.splice(Math.floor(Math.random() * pool.length), 1)[0]);
    return out;
  }

  function fire(g) {
    const st = WEAPONS[g.weapon];
    const base = Math.atan2(g.aimZ - g.pz, g.aimX - g.px) || 0;
    const shots = 1;
    for (let i = 0; i < shots; i++) {
      const a = base + rnd(-st.spread, st.spread);
      g.bullets.push({
        x: g.px + Math.cos(a) * 1.1, z: g.pz + Math.sin(a) * 1.1,
        vx: Math.cos(a) * 27 * g.shotSpd, vz: Math.sin(a) * 27 * g.shotSpd,
        dmg: st.dmg * g.dmgMul, aoe: st.aoe, pierce: g.pierce, life: 2.2,
        size: 0.16 * g.bulletSize * 3.2,
      });
    }
    g.fireT = 1 / (st.rate * g.rateMul);
    g.fx.push({ kind: "muzzle", x: g.px + Math.cos(base) * 1.2, z: g.pz + Math.sin(base) * 1.2, t: 0 });
  }

  // ===== Шаг симуляции =====
  function step(g, dt, input) {
    if (g.dead || g.paused || g.offers) return;
    g.time += dt;
    g.aimX = input.aimX; g.aimZ = input.aimZ;

    // движение
    let mx = input.mx, mz = input.mz;
    const ml = Math.hypot(mx, mz);
    if (ml > 1) { mx /= ml; mz /= ml; }
    g.px += mx * g.speed * dt; g.pz += mz * g.speed * dt;
    const d = Math.hypot(g.px, g.pz);
    if (d > ARENA_R - 0.6) { g.px *= (ARENA_R - 0.6) / d; g.pz *= (ARENA_R - 0.6) / d; }

    if (g.hpRegen > 0) g.hp = Math.min(g.hpMax, g.hp + g.hpRegen * dt);
    if (g.shake > 0) g.shake = Math.max(0, g.shake - dt * 2.4);
    if (g.dmgFlash > 0) g.dmgFlash = Math.max(0, g.dmgFlash - dt * 2);

    // огонь
    g.fireT -= dt;
    if (input.firing && g.fireT <= 0) fire(g);

    // пули
    for (let i = g.bullets.length - 1; i >= 0; i--) {
      const b = g.bullets[i];
      if (g.homing > 0) {
        let best = null, bd = 1e9;
        for (const e of g.enemies) {
          const dd = (e.x - b.x) ** 2 + (e.z - b.z) ** 2;
          if (dd < bd) { bd = dd; best = e; }
        }
        if (best) {
          const want = Math.atan2(best.z - b.z, best.x - b.x);
          const cur = Math.atan2(b.vz, b.vx);
          let da = want - cur;
          while (da > Math.PI) da -= 2 * Math.PI;
          while (da < -Math.PI) da += 2 * Math.PI;
          const turn = Math.max(-1, Math.min(1, da)) * g.homing * 3.2 * dt;
          const sp = Math.hypot(b.vx, b.vz);
          const na = cur + turn;
          b.vx = Math.cos(na) * sp; b.vz = Math.sin(na) * sp;
        }
      }
      b.x += b.vx * dt; b.z += b.vz * dt; b.life -= dt;
      let dead = b.life <= 0 || Math.hypot(b.x, b.z) > ARENA_R + 2;
      if (!dead) {
        for (let j = g.enemies.length - 1; j >= 0; j--) {
          const e = g.enemies[j];
          const rr = 0.95 * e.size + b.size * 0.4;
          if ((e.x - b.x) ** 2 + (e.z - b.z) ** 2 < rr * rr) {
            const isCrit = Math.random() < g.crit;
            let dmg = b.dmg * (isCrit ? g.critMul : 1);
            if (b.aoe > 0) {
              for (const e2 of g.enemies) {
                if ((e2.x - b.x) ** 2 + (e2.z - b.z) ** 2 < b.aoe * b.aoe) {
                  damageEnemy(g, e2, dmg, isCrit);
                }
              }
              g.fx.push({ kind: "boom", x: b.x, z: b.z, t: 0, size: b.aoe });
            } else {
              damageEnemy(g, e, dmg, isCrit);
            }
            if (b.pierce > 0) { b.pierce--; b.dmg *= 0.85; }
            else { dead = true; }
            break;
          }
        }
      }
      if (dead) g.bullets.splice(i, 1);
    }
    // мёртвые от AoE убираем
    for (let i = g.enemies.length - 1; i >= 0; i--) if (g.enemies[i].hp <= 0) g.enemies.splice(i, 1);

    // враги
    for (const e of g.enemies) {
      const dx = g.px - e.x, dz = g.pz - e.z;
      const dd = Math.hypot(dx, dz) || 1;
      e.x += dx / dd * e.speed * dt; e.z += dz / dd * e.speed * dt;
      if (e.flash > 0) e.flash -= dt;
      e.atkCd -= dt;
      const touch = dd < 0.95 * e.size + 0.75;
      if (touch && e.atkCd <= 0) {
        const dmgIn = Math.max(0, e.dmg * (1 - g.armor));
        g.hp -= dmgIn; e.atkCd = 0.9; g.dmgFlash = 1; g.shake = 1;
        g.fx.push({ kind: "hit", x: g.px, z: g.pz, t: 0 });
        if (g.hp <= 0) {
          if (g.revive > 0) { g.revive--; g.hp = g.hpMax; g.fx.push({ kind: "revive", x: g.px, z: g.pz, t: 0 }); }
          else { g.dead = true; g.hp = 0; }
        }
      }
    }

    // монеты
    for (let i = g.coins.length - 1; i >= 0; i--) {
      const c = g.coins[i]; c.t += dt;
      const dx = g.px - c.x, dz = g.pz - c.z;
      const dd = Math.hypot(dx, dz) || 1;
      if (dd < g.magnet + 3.2) { c.x += dx / dd * (6 + (g.magnet * 2)) * dt; c.z += dz / dd * (6 + (g.magnet * 2)) * dt; }
      if (dd < 1.0) {
        g.runCoins += Math.round(c.value / 100 * g.coinMul);
        g.fx.push({ kind: "coin", x: g.px, z: g.pz, t: 0 });
        g.coins.splice(i, 1);
      } else if (c.t > 25) g.coins.splice(i, 1);
    }

    // ударная волна
    g.shockCd -= dt;
    if (g.shockCd <= 0) {
      g.shockCd = g.shockCdMax;
      let hitAny = false;
      for (const e of g.enemies) {
        if ((e.x - g.px) ** 2 + (e.z - g.pz) ** 2 < g.shockR * g.shockR) {
          damageEnemy(g, e, g.shockDmg * g.dmgMul, false); hitAny = true;
        }
      }
      for (let i = g.enemies.length - 1; i >= 0; i--) if (g.enemies[i].hp <= 0) g.enemies.splice(i, 1);
      if (hitAny || true) g.fx.push({ kind: "shock", x: g.px, z: g.pz, t: 0, size: g.shockR });
    }

    // волны
    if (g.breakT > 0) {
      g.breakT -= dt;
      if (g.breakT <= 0) {
        g.waveQuota = waveQuotaFor(g); g.spawned = 0; g.spawnT = 1.1;
      }
    } else {
      g.spawnT -= dt;
      if (g.spawnT <= 0 && g.spawned < g.waveQuota) {
        g.spawnT = Math.max(0.28, 1.15 - g.wave * 0.035);
        const n = 1 + (g.wave > 6 ? 1 : 0) + (g.wave > 14 ? 1 : 0);
        for (let k = 0; k < n && g.spawned < g.waveQuota; k++) { spawnEnemy(g); g.spawned++; }
      }
      if (g.spawned >= g.waveQuota && g.enemies.length === 0) {
        g.wavesCleared++; g.wave++;
        g.breakT = breakLen(g);
        g.hp = Math.min(g.hpMax, g.hp + g.hpMax * 0.18);
      }
    }

    // эффекты
    for (let i = g.fx.length - 1; i >= 0; i--) {
      const f = g.fx[i]; f.t += dt;
      if (f.t > (f.kind === "shock" ? 0.5 : 0.35)) g.fx.splice(i, 1);
    }
    if (g.shake > 0) g.shake = Math.max(0, g.shake - dt);
  }

  function chooseOffer(g, idx) {
    if (!g.offers || idx < 0 || idx > 2) return;
    applyUpgrade(g, g.offers[idx]);
    g.offers = null; g.paused = false;
  }

  // ===== Отрисовка (top-down) =====
  const C = {
    bg: "#140a24", plate: "#221238", plate2: "#2b1748", arena: "#2e1a4e",
    player: "#ffb347", playerDark: "#e08c2a", bun: "#c98a4b", bunDark: "#a06a34",
    fast: "#ff7eb6", brute: "#8a5a34", boss: "#ff5c5c", megaboss: "#b44aff",
    coin: "#ffd257", xp: "#b78bff", bullet: "#ffe9a8", hud: "#fff",
  };

  function draw(ctx, g, cam) {
    const W = cam.w, H = cam.h;
    ctx.globalAlpha = 1;
    ctx.fillStyle = C.bg; ctx.fillRect(0, 0, W, H);
    const S = cam.s;
    const cx = W / 2 + (cam.shake ? rnd(-1, 1) * g.shake * 8 : 0);
    const cy = H / 2 + (cam.shake ? rnd(-1, 1) * g.shake * 8 : 0);
    const tx = (x) => cx + x * S, ty = (z) => cy + z * S;

    // арена
    ctx.fillStyle = C.arena;
    ctx.beginPath(); ctx.arc(cx, cy, ARENA_R * S, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = C.plate2;
    ctx.beginPath(); ctx.arc(cx, cy, ARENA_R * S * 0.985, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = C.arena;
    ctx.beginPath(); ctx.arc(cx, cy, ARENA_R * S * 0.94, 0, Math.PI * 2); ctx.fill();
    // кунжут
    for (let i = 0; i < 64; i++) {
      const a = i * 2.399963, r = (i * 1.61803) % ARENA_R;
      const sx = tx(Math.cos(a) * r), sy = ty(Math.sin(a) * r);
      ctx.fillStyle = i % 3 ? "#3b2564" : "#452b73";
      ctx.beginPath(); ctx.arc(sx, sy, S * 0.14, 0, Math.PI * 2); ctx.fill();
    }

    // монеты
    for (const c of g.coins) {
      ctx.fillStyle = C.coin;
      ctx.beginPath(); ctx.arc(tx(c.x), ty(c.z), S * 0.34, 0, Math.PI * 2); ctx.fill();
      ctx.fillStyle = "#b8860b";
      ctx.beginPath(); ctx.arc(tx(c.x), ty(c.z), S * 0.20, 0, Math.PI * 2); ctx.fill();
    }

    // пули
    for (const b of g.bullets) {
      ctx.fillStyle = C.bullet;
      ctx.beginPath(); ctx.arc(tx(b.x), ty(b.z), S * b.size, 0, Math.PI * 2); ctx.fill();
    }

    // эффекты
    for (const f of g.fx) {
      const k = f.t / 0.35;
      if (f.kind === "boom" || f.kind === "shock") {
        ctx.globalAlpha = Math.max(0, 1 - f.t / (f.kind === "shock" ? 0.5 : 0.35));
        ctx.fillStyle = f.kind === "shock" ? "#7dd3fc" : "#ffb347";
        const r = (f.kind === "shock" ? f.size : f.size) * S * (0.3 + k * 0.9);
        ctx.beginPath(); ctx.arc(tx(f.x), ty(f.z), r, 0, Math.PI * 2); ctx.fill();
        ctx.globalAlpha = 1;
      } else if (f.kind === "pop") {
        ctx.globalAlpha = Math.max(0, 1 - k);
        ctx.fillStyle = "#ffd257";
        ctx.beginPath(); ctx.arc(tx(f.x), ty(f.z), S * f.size * (0.6 + k), 0, Math.PI * 2); ctx.fill();
        ctx.globalAlpha = 1;
      }
    }

    // враги
    for (const e of g.enemies) {
      const x = tx(e.x), y = ty(e.z), r = S * 0.95 * e.size;
      let col = C.bun;
      if (e.type === "fast") col = C.fast;
      else if (e.type === "brute") col = C.brute;
      else if (e.type === "boss") col = C.boss;
      else if (e.type === "megaboss") col = C.megaboss;
      if (e.flash > 0) col = "#ffffff";
      ctx.fillStyle = col;
      ctx.beginPath(); ctx.arc(x, y, r, 0, Math.PI * 2); ctx.fill();
      ctx.fillStyle = "rgba(0,0,0,0.25)";
      ctx.beginPath(); ctx.arc(x + r * 0.25, y + r * 0.3, r * 0.75, 0, Math.PI * 2); ctx.fill();
      // глазки
      ctx.fillStyle = "#fff";
      ctx.beginPath(); ctx.arc(x - r * 0.3, y - r * 0.15, r * 0.18, 0, Math.PI * 2); ctx.fill();
      ctx.beginPath(); ctx.arc(x + r * 0.3, y - r * 0.15, r * 0.18, 0, Math.PI * 2); ctx.fill();
      ctx.fillStyle = "#221233";
      ctx.beginPath(); ctx.arc(x - r * 0.28, y - r * 0.12, r * 0.09, 0, Math.PI * 2); ctx.fill();
      ctx.beginPath(); ctx.arc(x + r * 0.32, y - r * 0.12, r * 0.09, 0, Math.PI * 2); ctx.fill();
      if (e.type === "boss" || e.type === "megaboss") {
        ctx.fillStyle = "#ffd257";
        ctx.beginPath(); ctx.arc(x, y - r * 1.15, r * 0.28, 0, Math.PI * 2); ctx.fill();
      }
      // шкала HP (обязательная фича!)
      const bw = r * 2.1, bh = Math.max(3, S * 0.16);
      const bx = x - bw / 2, by = y - r - bh - S * 0.22;
      ctx.fillStyle = "rgba(0,0,0,0.55)"; ctx.fillRect(bx - 1, by - 1, bw + 2, bh + 2);
      const frac = Math.max(0, e.hp / e.hpMax);
      ctx.fillStyle = frac > 0.55 ? "#5dfa8a" : frac > 0.25 ? "#ffd257" : "#ff5c5c";
      ctx.fillRect(bx, by, bw * frac, bh);
    }

    // игрок
    const px = tx(g.px), py = ty(g.pz), pr = S * 1.05;
    ctx.fillStyle = C.playerDark;
    ctx.beginPath(); ctx.arc(px, py, pr, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = C.player;
    ctx.beginPath(); ctx.arc(px, py - pr * 0.12, pr * 0.92, 0, Math.PI * 2); ctx.fill();
    // оружие к прицелу
    const ang = Math.atan2((g.aimZ || 0) - g.pz, (g.aimX || 0) - g.px);
    ctx.fillStyle = "#e8e8f2";
    ctx.fillRect(px + Math.cos(ang) * pr * 0.5 - S * 0.12, py + Math.sin(ang) * pr * 0.5 - S * 0.12, pr * 1.25, S * 0.3);
    // глаза
    ctx.fillStyle = "#fff";
    ctx.beginPath(); ctx.arc(px - pr * 0.32, py - pr * 0.25, pr * 0.2, 0, Math.PI * 2); ctx.fill();
    ctx.beginPath(); ctx.arc(px + pr * 0.32, py - pr * 0.25, pr * 0.2, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = "#221233";
    ctx.beginPath(); ctx.arc(px - pr * 0.28, py - pr * 0.21, pr * 0.1, 0, Math.PI * 2); ctx.fill();
    ctx.beginPath(); ctx.arc(px + pr * 0.36, py - pr * 0.21, pr * 0.1, 0, Math.PI * 2); ctx.fill();

    if (g.dmgFlash > 0) {
      ctx.globalAlpha = g.dmgFlash * 0.22;
      ctx.fillStyle = "#ff2244"; ctx.fillRect(0, 0, W, H);
      ctx.globalAlpha = 1;
    }
  }

  const api = {
    ARENA_R, WEAPONS, UPG_NAMES,
    createGame, step, draw, applyUpgrade, chooseOffer, waveQuotaFor, breakLen, score, spawnEnemy, pickOffers,
  };
  if (typeof module !== "undefined" && module.exports) module.exports = api;
  global.SamsaGame = api;
})(typeof window !== "undefined" ? window : globalThis);
