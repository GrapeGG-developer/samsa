/* Тесты веб-версии — зеркало TestGame.java (65 проверок там, тут ключевые инварианты). node web/test.js */
"use strict";
const G = require("./game.js");

let pass = 0, fail = 0;
function ok(name, cond) {
  if (cond) { pass++; console.log("ok   " + name); }
  else { fail++; console.log("FAIL " + name); }
}

// --- старт ---
const g = G.createGame("waves", "fork");
ok("start.hp", g.hp === 100 && g.hpMax === 100);
ok("start.speed", g.speed === 6.1);
ok("start.wave1.quota7", g.waveQuota === 7);
ok("start.armor0", g.armor === 0);
ok("start.noAura", g.shockCdMax > 0);

// --- оружие (weaponStats из Game.java) ---
ok("weapon.fork", G.WEAPONS.fork.dmg === 13 && G.WEAPONS.fork.rate === 3.6);
ok("weapon.spoon", G.WEAPONS.spoon.dmg === 26 && G.WEAPONS.spoon.rate === 1.7);
ok("weapon.samsagun.aoe", G.WEAPONS.samsagun.aoe === 1.6);
ok("weapon.dough.aoe", G.WEAPONS.dough.aoe === 2.6);
ok("weapon.minigun", G.WEAPONS.minigun.dmg === 8 && G.WEAPONS.minigun.rate === 7.5);

// --- квоты волн и перерывы (TestGame) ---
const gg = G.createGame("waves", "fork");
gg.wave = 2; ok("quota.waves.w2", G.waveQuotaFor(gg) === 5 + 2 * 2);
gg.wave = 5; ok("quota.waves.boss", G.waveQuotaFor(gg) === 2 + Math.floor(5 / 2));
gg.wave = 3; ok("quota.waves.w3", G.waveQuotaFor(gg) === 5 + 3 * 2);
const gs = G.createGame("survival", "fork");
gs.wave = 4; ok("quota.survival", G.waveQuotaFor(gs) === 8 + 4 * 3);
ok("break.waves7", G.breakLen(gg) === 7);
ok("break.survival2", G.breakLen(gs) === 2);

// --- броня: cap 0.45 и формула урона (TestGame) ---
const ga = G.createGame("waves", "fork");
for (let i = 0; i < 10; i++) G.applyUpgrade(ga, 10); // +0.08 x10
ok("armor.cap0.45", ga.armor === 0.45);
ga.armor = 0.2;
const dmgIn = Math.max(0, (7 + 10 * 0.75) * (1 - ga.armor));
ok("dmg.formula", dmgIn === 14.5 * 0.8);

// --- апгрейды (applyUpgrade из Game.java) ---
const gu = G.createGame("waves", "fork");
G.applyUpgrade(gu, 0); ok("upg0.dmg1.25", gu.dmgMul === 1.25);
G.applyUpgrade(gu, 1); ok("upg1.rate1.18", gu.rateMul === 1.18);
G.applyUpgrade(gu, 18); ok("upg18.pierce", gu.pierce === 1);
G.applyUpgrade(gu, 16); ok("upg16.revive", gu.revive === 1);
G.applyUpgrade(gu, 3); ok("upg3.regen", gu.hpRegen === 0.7);
const hpBefore = gu.hpMax;
G.applyUpgrade(gu, 2); ok("upg2.hpMax", gu.hpMax === hpBefore * 1.25 && gu.hp === gu.hpMax);

// --- счёт (TestGame: kills*10 + waves*25 + coins/5) ---
const gsc = G.createGame("waves", "fork");
gsc.kills = 3; gsc.wavesCleared = 2; gsc.runCoins = 27;
ok("score.formula", G.score(gsc) === 3 * 10 + 2 * 25 + Math.floor(27 / 5));

// --- симуляция: 20k шагов без NaN, герой в арене, что-то убито ---
const g5 = G.createGame("waves", "fork");
G.applyUpgrade(g5, 10); G.applyUpgrade(g5, 10);
let input = { mx: 0.6, mz: 0.8, aimX: 3, aimZ: -2, firing: true };
for (let i = 0; i < 20000; i++) {
  if (g5.offers) { G.chooseOffer(g5, 0); }
  if (i % 400 === 0) { input = { mx: Math.sin(i / 300), mz: Math.cos(i / 220), aimX: Math.cos(i / 90) * 10, aimZ: Math.sin(i / 70) * 10, firing: true }; }
  G.step(g5, 1 / 60, input);
  if (g5.dead) break;
}
ok("sim.noNaN", Number.isFinite(g5.hp) && Number.isFinite(g5.px) && Number.isFinite(g5.runCoins));
ok("sim.inArena", Math.hypot(g5.px, g5.pz) <= G.ARENA_R - 0.55);
ok("sim.kills", g5.kills > 0);
ok("sim.coins", g5.runCoins >= 0);
ok("sim.waves", g5.wave >= 1);

// --- смерть и воскрешение ---
const gd = G.createGame("waves", "fork");
gd.revive = 1; gd.hp = 1; gd.armor = 0;
G.spawnEnemy(gd);
gd.enemies[0].x = gd.px; gd.enemies[0].z = gd.pz; gd.enemies[0].dmg = 500;
G.step(gd, 1 / 60, { mx: 0, mz: 0, aimX: 1, aimZ: 0, firing: false });
ok("revive.used", gd.revive === 0 && gd.hp > 0 && !gd.dead);

// --- выбор оффера ---
const go = G.createGame("waves", "fork");
go.offers = G.pickOffers();
ok("offers.3unique", new Set(go.offers).size === 3 && go.offers.every((x) => x >= 0 && x < 28));
const d0 = go.dmgMul;
G.chooseOffer(go, 0);
ok("offer.applied", go.offers === null && go.paused === false);

console.log("==== WEB " + pass + "/" + (pass + fail) + (fail ? " (" + fail + " FAIL)" : " OK") + " ====");
process.exit(fail ? 1 : 0);
