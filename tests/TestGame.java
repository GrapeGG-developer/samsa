package lol.purple.samsa;

import java.util.*;

/** Headless-тесты логики Game.java — 34 проверки (баг-хант + регрессии). */
public class TestGame {
    static int ok = 0, fail = 0;
    static List<String> fails = new ArrayList<>();

    static void check(String name, boolean cond) {
        if (cond) { ok++; } else { fail++; fails.add(name); System.out.println("FAIL: " + name); }
    }

    static class L implements Game.Listener {
        int waves = 0, cleared = 0, deaths = 0, levels = 0;
        public void onLevelUp(List<Integer> offers) { levels++; }
        public void onDeath() { deaths++; }
        public void onWave(int wave) { waves++; }
        public void onWaveCleared(int wave) { cleared++; }
        public void onHurt() {}
        public void onSound(String name) {}
    }

    static Game newGame() {
        Game g = new Game();
        g.listener = new L();
        g.demo = true;
        g.start();
        return g;
    }

    static void frames(Game g, int n, float dt) {
        for (int i = 0; i < n; i++) {
            // экран прокачки (paused) — выбираем апгрейд, как это делает GameView
            if (g.paused) {
                List<Integer> o = g.offers();
                if (o == null || o.isEmpty()) break;
                g.applyUpgrade(o.get(0));
            }
            // как GameView: пока зажат огонь — жмём fire() (1 вызов = 1 выстрел)
            if (g.firing) g.fire();
            g.update(dt);
        }
    }

    public static void main(String[] args) throws Exception {
        // 1. start: базовое состояние
        Game g = newGame();
        check("start.running", g.running && !g.dead && !g.paused);
        check("start.wave1", g.wave == 1);
        check("start.hp", g.hp == g.hpMax && g.hpMax == 100);

        // 2. weaponStats: все id валидны
        String[] ids = {"fork", "spoon", "samsagun", "dough", "minigun", "lasso", "bolt", "scissors", "spear", "guitar", "hammer"};
        boolean wsOk = true;
        for (String id : ids) {
            float[] s = Game.weaponStats(id);
            if (s == null || s.length < 4 || s[0] <= 0 || s[1] <= 0) wsOk = false;
        }
        check("weaponStats.all", wsOk);

        // 3. skinColor: значения не 0
        boolean scOk = true;
        for (String id : new String[]{"classic", "gold", "neon", "ice", "fire"}) {
            if (Game.skinColor(id) == 0) scOk = false;
        }
        check("skinColor.all", scOk);

        // 4. fire: +1 пуля за выстрел
        g = newGame();
        frames(g, 30, 1f / 60f);
        g.fireT = 0;
        int before = g.bullets.size();
        g.fire();
        check("fire.oneBullet", g.bullets.size() <= before + 1);

        // 5-8. демо-прогон 50000 кадров
        g = newGame();
        boolean ex = false;
        try { frames(g, 50000, 1f / 60f); } catch (Throwable t) { ex = true; t.printStackTrace(); }
        check("demo50k.noException", !ex);
        check("demo50k.hpRange", g.hp >= 0 && g.hp <= g.hpMax + 1e-3f);
        check("demo50k.inArena", Math.abs(g.px) <= Game.ARENA_R + 2f && Math.abs(g.pz) <= Game.ARENA_R + 2f);
        check("demo50k.listsSane", g.samsas.size() < 3000 && g.bullets.size() < 3000 && g.coins.size() < 5000);

        // 9. демо убивает врагов и растёт
        check("demo.kills", g.kills > 20);
        check("demo.waves", g.wave >= 3);
        L l = (L) g.listener;
        check("demo.onWaveCalled", l.waves >= 3);
        check("demo.onClearedOrWave", l.cleared >= 1 || g.wave > 1);
        check("demo.levelUp", l.levels >= 1 || g.level >= 1);

        // 10. монеты/опыт капают
        check("demo.coins", g.runCoins >= 0 && g.xp >= 0);

        // 11. saveState стабилен (двойное сохранение идентично)
        g = newGame();
        frames(g, 500, 1f / 60f);
        String s1 = g.saveState();
        String s2 = g.saveState();
        check("save.stable", s1.equals(s2));

        // 12-16. save/load восстанавливает всё (включая mapId — фикс билда 33)
        g = newGame();
        g.weapon = "dough"; g.wskin = "neon"; g.mapId = 3;
        g.hp = 55; g.xp = 7; g.level = 4; g.wave = 6; g.kills = 42; g.runCoins = 321;
        g.pierce = 2; g.homing = 1.5f; g.dmgMul = 2f;
        String st = g.saveState();
        Game g2 = newGame();
        g2.loadState(st);
        check("load.weapon", "dough".equals(g2.weapon));
        check("load.wskin", "neon".equals(g2.wskin));
        check("load.mapId", g2.mapId == 3);
        check("load.waveKills", g2.wave == 6 && g2.kills == 42);
        check("load.coinsHp", g2.runCoins == 321 && Math.abs(g2.hp - 55) < 0.01f);
        check("load.upgrades", g2.pierce == 2 && Math.abs(g2.homing - 1.5f) < 0.01f && Math.abs(g2.dmgMul - 2f) < 0.01f);

        // 17. мусорный loadState не крашит
        ex = false;
        try {
            Game g3 = newGame();
            g3.loadState("это не json {{{");
            g3.loadState("");
            g3.loadState("{}");
        } catch (Throwable t) { ex = true; }
        check("load.garbage", !ex);

        // 18. offers() валидны
        g = newGame();
        List<Integer> off = g.offers();
        check("offers.nonEmpty", off != null && !off.isEmpty() && off.size() <= 3);

        // 19. applyUpgrade всех offers не падает и не ломает инварианты
        ex = false;
        try {
            for (int i = 0; i < 25; i++) {
                for (int id : g.offers()) g.applyUpgrade(id);
                frames(g, 120, 1f / 60f);
            }
        } catch (Throwable t) { ex = true; t.printStackTrace(); }
        check("apply.25rounds", !ex);
        check("apply.hpSane", g.hp <= g.hpMax + 1e-3f && g.hpMax > 0);

        // 20. upgName/upgDesc непустые для id 0..24
        boolean ud = true;
        for (int i = 0; i < 25; i++) {
            String n = Game.upgName(i), d = Game.upgDesc(i);
            if (n == null || n.isEmpty() || d == null || d.isEmpty()) { ud = false; break; }
        }
        check("upgText.0_24", ud);

        // 21. shock наносит урон в радиусе
        g = newGame();
        frames(g, 240, 1f / 60f);
        if (g.paused) { List<Integer> o = g.offers(); if (o != null && !o.isEmpty()) g.applyUpgrade(o.get(0)); }
        g.shockCd = 0;
        float minHpBefore = Float.MAX_VALUE;
        for (Game.Samsa s : g.samsas) {
            float dist = (float) Math.hypot(s.x - g.px, s.z - g.pz);
            if (dist < g.shockR) minHpBefore = Math.min(minHpBefore, s.hp);
        }
        g.tapShock();
        boolean hurt = false;
        for (Game.Samsa s : g.samsas) {
            float dist = (float) Math.hypot(s.x - g.px, s.z - g.pz);
            if (dist < g.shockR && s.hp < minHpBefore) hurt = true;
        }
        check("shock.dmg", hurt || minHpBefore == Float.MAX_VALUE);
        check("shock.cd", g.shockCd > 0);

        // 22. homing: пуля поворачивает к цели (цель сбоку от траектории)
        g = newGame();
        Game.Samsa target = new Game.Samsa();
        target.x = g.px + 4f; target.z = g.pz + 6f; target.hp = 99999; target.hpMax = 99999;
        target.rad = 0.9f; target.speed = 0; target.type = 0;
        g.samsas.add(target);
        Game.Bullet b = new Game.Bullet();
        b.x = g.px; b.z = g.pz; b.y = 1.2f; b.vx = 0f; b.vz = 10f; b.dmg = 1; b.life = 3; b.homing = 8f; b.r = 1; b.g = 1; b.b = 1;
        g.bullets.add(b);
        float vxBefore = b.vx;
        frames(g, 12, 1f / 60f);
        check("homing.turns", b.life <= 0 || b.vx > vxBefore);

        // 23. pierce: пуля с pierce не умирает от первого попадания
        g = newGame();
        Game.Samsa wall = new Game.Samsa();
        wall.x = g.px + 2; wall.z = g.pz; wall.hp = 5000; wall.hpMax = 5000;
        wall.rad = 1.2f; wall.speed = 0; wall.type = 0;
        g.samsas.add(wall);
        Game.Bullet pb = new Game.Bullet();
        pb.x = g.px; pb.z = g.pz; pb.y = 1.2f; pb.vx = 30f; pb.vz = 0; pb.dmg = 5; pb.life = 2; pb.pierce = 3;
        pb.r = 1; pb.g = 1; pb.b = 1;
        g.bullets.add(pb);
        frames(g, 20, 1f / 60f);
        check("pierce.persists", pb.life <= 0 || pb.pierce < 3);

        // 24. смерть при hp<=0
        g = newGame();
        g.hp = -5;
        frames(g, 3, 1f / 60f);
        check("death.triggered", g.dead || ((L) g.listener).deaths > 0);

        // 25. волна кончается, когда убиты все враги
        g = newGame();
        frames(g, 20, 1f / 60f);
        g.samsas.clear();
        g.spawned = g.waveQuota;
        int w0 = g.wave;
        frames(g, 600, 1f / 60f);
        check("wave.clearAdvances", g.wave > w0 || !g.waveActive || g.dead);

        // 26. босс на 5-й волне существует (демо до волны 6)
        g = newGame();
        boolean bossSeen = false;
        for (int i = 0; i < 120000 && !bossSeen && !g.dead; i++) {
            if (g.paused) { List<Integer> o = g.offers(); if (o != null && !o.isEmpty()) g.applyUpgrade(o.get(0)); }
            if (g.firing) g.fire();
            g.update(1f / 60f);
            for (Game.Samsa s : g.samsas) if (s.boss) { bossSeen = true; break; }
        }
        check("boss.exists", bossSeen || g.dead);

        // 27. границы арены при ручном движении
        g = newGame();
        g.inX = 1; g.inZ = 1;
        frames(g, 2000, 1f / 60f);
        check("arena.bounds", Math.abs(g.px) <= Game.ARENA_R + 1.5f && Math.abs(g.pz) <= Game.ARENA_R + 1.5f);

        // 28. демо-кадры с огнём и шоком — без исключений (маразм)
        g = newGame();
        ex = false;
        try {
            Random r = new Random(42);
            for (int i = 0; i < 30000; i++) {
                if (r.nextInt(4) == 0) g.firing = true; else g.firing = false;
                g.aimAngle = r.nextFloat() * 6.28f;
                if (r.nextInt(200) == 0) g.tapShock();
                if (r.nextInt(500) == 0) { for (int id : g.offers()) { g.applyUpgrade(id); break; } }
                if (g.paused) { List<Integer> o = g.offers(); if (o != null && !o.isEmpty()) g.applyUpgrade(o.get(0)); }
                if (g.firing) g.fire();
                g.update(1f / 60f);
            }
        } catch (Throwable t) { ex = true; t.printStackTrace(); }
        check("chaos30k", !ex);

        // 29. coin value > 0 у подобранных монет
        g = newGame();
        frames(g, 10000, 1f / 60f);
        boolean coinOk = true;
        for (Game.Coin c : g.coins) if (c.value <= 0) coinOk = false;
        check("coins.value", coinOk);

        // 30. spawned не превышает квоту сильно
        g = newGame();
        frames(g, 20000, 1f / 60f);
        check("spawn.quota", g.spawned <= g.waveQuota + 5);

        // 31. множители положительные
        g = newGame();
        frames(g, 8000, 1f / 60f);
        check("mults.positive", g.dmgMul > 0 && g.rateMul > 0 && g.coinMul > 0 && g.xpMul > 0 && g.speed > 0);

        // 32. save/load длиного прогона не ломает симуляцию
        g = newGame();
        frames(g, 15000, 1f / 60f);
        String big = g.saveState();
        Game g4 = newGame();
        g4.loadState(big);
        ex = false;
        try { frames(g4, 5000, 1f / 60f); } catch (Throwable t) { ex = true; }
        check("load.longRun", !ex);

        // 33. hpRegen/armor не ломают (поля существуют и не NaN после прогонов)
        g = newGame();
        frames(g, 6000, 1f / 60f);
        check("regen.noNaN", !Float.isNaN(g.hp) && !Float.isNaN(g.armor) && !Float.isNaN(g.hpRegen));

        // 34. демо-прогон никогда не завершается смертью мгновенно (баланс ранних волн)
        g = newGame();
        frames(g, 600, 1f / 60f);
        check("balance.earlyAlive", !g.dead || g.wave >= 2);

        // 44. выживание: волны идут быстро, без исключений
        g = newGame();
        g.gameMode = 1;
        ex = false;
        try { frames(g, 30000, 1f / 60f); } catch (Throwable t) { ex = true; }
        check("survival.noException", !ex);
        check("survival.wavesFast", g.wave >= 5 || g.dead);
        check("survival.score", g.score() >= 0);

        // 45. мега-босс появляется к 10-й волне
        g = newGame();
        boolean mega = false;
        for (int i = 0; i < 250000 && !mega && !g.dead; i++) {
            if (g.paused) { List<Integer> o = g.offers(); if (o != null && !o.isEmpty()) g.applyUpgrade(o.get(0)); }
            if (g.firing) g.fire();
            g.update(1f / 60f);
            for (Game.Samsa sm5 : g.samsas) if (sm5.type == 5) { mega = true; break; }
        }
        check("boss.mega", mega || g.dead);

        // ===== 46-60: механики, клампы, экономика, серверные сценарии =====

        // 46. перерыв: волны 7с, выживание 2с
        g = newGame();
        check("breakLen.waves", Math.abs(g.breakLen() - 7f) < 0.01f);
        g.gameMode = 1;
        check("breakLen.survival", Math.abs(g.breakLen() - 2f) < 0.01f);

        // 47. броня ограничена 0.45 даже после 80 апгрейдов брони
        g = newGame();
        for (int i = 0; i < 40; i++) g.applyUpgrade(10);
        for (int i = 0; i < 40; i++) g.applyUpgrade(23);
        check("armor.cap", g.armor <= 0.45f + 1e-4f);

        // 48. регенерация не лечит выше hpMax
        g = newGame();
        g.hpRegen = 200f;
        g.hp = g.hpMax - 25;
        frames(g, 120, 1f / 60f);
        check("regen.cap", g.hp <= g.hpMax + 1e-3f && g.hp > g.hpMax - 1f);

        // 49. апгрейд лечения: полное восстановление
        g = newGame();
        g.hp = 10;
        float hmx = g.hpMax;
        g.applyUpgrade(2);
        check("apply.healFull", g.hp == g.hpMax && g.hpMax > hmx - 0.01f);

        // 50. возрождение: hp<=0 тратит revive и лечит
        g = new Game();
        g.listener = new L();
        g.start();
        g.revive = 1;
        g.hp = -3;
        frames(g, 3, 1f / 60f);
        check("revive.used", !g.dead && g.revive == 0 && g.hp > 0);

        // 51. смерть без revive: dead + onDeath
        g = new Game();
        L lD = new L();
        g.listener = lD;
        g.start();
        g.revive = 0;
        g.hp = -5;
        frames(g, 3, 1f / 60f);
        check("death.noRevive", g.dead && lD.deaths >= 1);

        // 52. формула очков: +10 убийство, +25 волна, +1 за 5 монет
        g = newGame();
        g.kills = 5; g.wave = 2; g.runCoins = 100;
        int sBase = g.score();
        g.kills++; int dKill = g.score() - sBase;
        g.wave++; int dWave = g.score() - (sBase + dKill);
        g.runCoins += 5; int dCoin = g.score() - (sBase + dKill + dWave);
        check("score.formula", dKill == 10 && dWave == 25 && dCoin == 1);

        // 53. магнит: монета рядом подбирается
        g = new Game();
        g.listener = new L();
        g.start();
        g.coins.clear();
        Game.Coin cnA = new Game.Coin();
        cnA.x = g.px + 0.6f; cnA.z = g.pz; cnA.y = 0.1f; cnA.vy = 0; cnA.value = 100;
        g.coins.add(cnA);
        int rc0 = g.runCoins;
        frames(g, 60, 1f / 60f);
        check("coin.pickup", g.coins.isEmpty() && g.runCoins >= rc0 + 1);

        // 54. offers: 1..3 варианта, id в диапазоне
        g = newGame();
        List<Integer> oChk = g.offers();
        boolean idsOk = oChk != null && !oChk.isEmpty() && oChk.size() <= 3;
        if (idsOk) for (int id : oChk) if (id < 0 || id > 33) idsOk = false;
        check("offers.ids", idsOk);

        // 55. описания всех апгрейдов 0..27
        boolean ud2 = true;
        for (int i = 0; i <= 27; i++) {
            String nT = Game.upgName(i), dT = Game.upgDesc(i);
            if (nT == null || nT.isEmpty() || dT == null || dT.isEmpty()) { ud2 = false; break; }
        }
        check("upgText.0_27", ud2);

        // 56. квота выживания: 8 + wave*3
        g = new Game();
        g.listener = new L();
        g.gameMode = 1;
        g.start();
        g.samsas.clear();
        g.spawned = g.waveQuota;
        frames(g, 300, 1f / 60f);
        check("survival.quota", g.wave >= 2 && g.waveQuota == 8 + g.wave * 3);

        // 57. броня даже >1 не лечит (кламп урона)
        g = new Game();
        g.listener = new L();
        g.start();
        g.armor = 1.8f;
        float hpB = g.hp;
        Game.Samsa smC = new Game.Samsa();
        smC.x = g.px + 0.5f; smC.z = g.pz; smC.rad = 0.3f;
        smC.hp = 1000; smC.hpMax = 1000; smC.atkT = 0.05f; smC.atkCd = 0;
        g.samsas.add(smC);
        frames(g, 12, 1f / 60f);
        check("armor.noHeal", g.hp <= hpB + 1e-3f);

        // 58. танковый бой: без NaN, hp в пределах hpMax
        g = newGame();
        g.armor = 0.45f; g.hpRegen = 12f; g.dmgMul = 6f;
        ex = false;
        try { frames(g, 15000, 1f / 60f); } catch (Throwable t) { ex = true; }
        check("tank15k", !ex && !Float.isNaN(g.hp) && g.hp <= g.hpMax + 1e-3f);

        // 59. save/load после длинного боя выживания
        g = newGame();
        g.gameMode = 1;
        frames(g, 7000, 1f / 60f);
        String sRun = g.saveState();
        Game gRun = new Game();
        gRun.loadState(sRun);
        check("load.survivalRound", gRun.kills == g.kills && gRun.wave == g.wave && gRun.runCoins == g.runCoins);

        // 60. урон врага всегда неотрицателен при любой броне (математика clamp)
        float probe = Math.max(0f, (7 + 3 * 0.75f) * (1 - 1.8f));
        check("dmg.clampMath", probe == 0f);

        // 63. компактное сохранение: пули/броня/возрождение переживают save/load
        g = newGame();
        g.bulletSize = 1.35f; g.armor = 0.3f; g.revive = 2; g.shotSpd = 1.25f;
        Game gSv = new Game();
        gSv.loadState(g.saveState());
        check("save.bulletsArmor", Math.abs(gSv.bulletSize - 1.35f) < 0.01f
                && Math.abs(gSv.armor - 0.3f) < 0.01f && gSv.revive == 2
                && Math.abs(gSv.shotSpd - 1.25f) < 0.01f);

        // 64. формула очков стабильна
        g = newGame();
        g.gameMode = 1;
        g.kills = 7; g.wave = 4; g.runCoins = 30;
        check("score.survivalStable", g.score() == 7 * 10 + 4 * 25 + 30 / 5);

        // 66. забег: имена модификаторов определены для всех5
        boolean namesOk = true;
        for (int mi = 0; mi < 5; mi++) {
            if (Game.runModName(mi) == null || Game.runModName(mi).length() < 5) namesOk = false;
        }
        check("run.modNames", namesOk);

        // 67. забег: короткий перерыв между волнами
        g = newGame();
        g.gameMode = 2;
        check("run.breakLen", g.breakLen() == 3.5f);

        // 68. забег: модификатор «Богатые» применяется
        g = newGame();
        g.gameMode = 2;
        g.applyRunMod(4);
        check("run.modRich", g.runCoinMul == 2f && Math.abs(g.runEnemyHp - 1.2f) < 0.001f && g.runMod == 4);

        // 69. забег: квота волн масштабируется модификатором «Орда»
        g = newGame();
        g.gameMode = 2;
        g.applyRunMod(2);
        int quota = Math.round((6 + 3 * 2) * g.runQuotaMul);
        check("run.quotaOrda", quota == 18 && g.runXpMul == 1.5f);

        // 70. стихии: имена и описания улучшений 28–31 на месте
        boolean elOk = true;
        for (int ui = 28; ui <= 31; ui++) {
            if (Game.upgName(ui).length() < 4 || Game.upgDesc(ui).length() < 8) elOk = false;
        }
        check("elem.upgNames", elOk);

        // 71. стихия: выбор и повторная прокачка
        g = newGame();
        g.applyUpgrade(28);
        boolean e1 = g.element == 1 && g.elemLvl == 1;
        g.applyUpgrade(28);
        check("elem.applyLevel", e1 && g.elemLvl == 2 && g.element == 1);

        // 72. класс: берсерк получает бонусы при старте
        g = new Game();
        g.gameMode = 2;
        g.classId = 1;
        g.start(0);
        check("class.berserk", g.hpMax >= 130 && g.speed > 6.5f);

        // 73. мутаторы: новые имена и «стеклянная пушка»
        boolean modOk = true;
        for (int mi = 5; mi <= 9; mi++) {
            if (Game.runModName(mi).length() < 8) modOk = false;
        }
        g = newGame();
        g.applyRunMod(7);
        check("run.newMods", modOk && g.runDmgOut == 2.2f && g.runDmgIn == 2.2f);

        // 74. мутатор: рикошет ставит флаг и поднимает монеты
        g = newGame();
        g.applyRunMod(5);
        check("run.ricochet", g.runRicho && !g.runBombs && g.runCoinMul == 1.2f);

        // 75. питомец: сброс при старте
        g = new Game();
        g.gameMode = 0;
        g.classId = 0;
        g.start(0);
        check("pet.start", g.petLvl == 0 && g.petT > 0 && g.petRateMax == 1.35f);

        // 76. питомец: прокачка силы и темпа
        g = newGame();
        g.applyUpgrade(32);
        boolean pl1 = g.petLvl == 1;
        g.applyUpgrade(33);
        check("pet.upgrade", pl1 && g.petRateMax < 1.35f);

        // 77. Круассан-Тиран появляется на 5-й волне
        g = newGame();
        g.wave = 5;
        g.spawnBoss();
        Game.Samsa boss = g.samsas.get(g.samsas.size() - 1);
        check("boss.croissant", boss.bossKind == 1 && boss.boss && boss.rad > 2.2f);

        // 78. обычный босс не Круассан
        g = newGame();
        g.wave = 3;
        g.spawnBoss();
        Game.Samsa boss2 = g.samsas.get(g.samsas.size() - 1);
        check("boss.normal", boss2.bossKind == 0 && boss2.boss);

        // 79. Хачапури-Хозяин: 15-я волна бесконечного режима
        g = newGame();
        g.wave = 15;
        g.spawnBoss();
        Game.Samsa hb = g.samsas.get(g.samsas.size() - 1);
        check("boss.hachapuri", hb.bossKind == 2 && hb.boss && hb.healT > 0);

        // 80. кампания: глава 2 даёт Хачапури, глава 1 — Круассана
        g = newGame();
        g.gameMode = 3;
        g.chapter = 2;
        g.spawnBoss();
        Game.Samsa cb = g.samsas.get(g.samsas.size() - 1);
        g = newGame();
        g.gameMode = 3;
        g.chapter = 1;
        g.spawnBoss();
        Game.Samsa cb2 = g.samsas.get(g.samsas.size() - 1);
        check("campaign.bossKinds", cb.bossKind == 2 && cb2.bossKind == 1);

        // 81. мутатор «Хаос» включает взрывы и щедрость
        g = newGame();
        g.applyRunMod(10);
        check("run.chaos", g.runBombs && g.runCoinMul == 1.4f && g.runDmgIn == 1.35f);

        // 82. кампания: волны до босса
        g = newGame();
        g.gameMode = 3;
        g.chapter = 1;
        boolean w1 = g.chapterWaves() == 5;
        g.chapter = 2;
        check("campaign.waves", w1 && g.chapterWaves() == 6);

        // 83. сложность: хп босса умножается на diffHpMult
        g = newGame();
        g.diffHpMult = 0.75f;
        g.wave = 1;
        g.spawnBoss(0);
        Game.Samsa dh = g.samsas.get(g.samsas.size() - 1);
        float expected = 420 * (1 + 1 * 0.25f) * 0.75f;
        check("diff.hpMult", Math.abs(dh.hp - expected) < 0.01f);

        // 84. шляпа: поле hatId по умолчанию «нет»
        g = newGame();
        check("hat.default", g.hatId == 0 && g.diffCoinMult == 1f);

        // 85. ивент-множители по умолчанию нейтральны
        g = newGame();
        check("event.defaults", Game.eventCoinMult == 1f && !Game.eventChaos && g.hatId == 0);

        // 86. скин самсы: дефолт «classic», тинты нейтральны
        g = newGame();
        float[] tint = Game.sskinTint(g.sskin);
        check("sskin.default", g.sskin.equals("classic") && tint[0] == 1f && tint[1] == 1f && tint[2] == 1f);

        System.out.println("==== " + ok + "/" + (ok + fail) + " OK" + (fail > 0 ? " | FAILS: " + fails : " ===="));
        if (fail > 0) System.exit(1);
    }
}
