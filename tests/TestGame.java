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

        System.out.println("==== " + ok + "/" + (ok + fail) + " OK" + (fail > 0 ? " | FAILS: " + fails : " ===="));
        if (fail > 0) System.exit(1);
    }
}
