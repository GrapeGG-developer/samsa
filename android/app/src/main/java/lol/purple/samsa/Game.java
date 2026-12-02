package lol.purple.samsa;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class Game {
    public static final float ARENA_R = 12.5f;

    public interface Listener {
        void onLevelUp(List<Integer> offers);
        void onDeath();
        void onWave(int wave);
        void onHurt();
        void onCoin();
        void onSound(String name);
    }

    public float inX = 0, inZ = 0;
    public float px = 0, pz = 0, walkPhase = 0;
    public float hp = 100, hpMax = 100;
    public float speed = 4.4f;
    public float fireRate = 1.15f, dmg = 11, fireT = 0;
    public int multishot = 1;
    public float crit = 0.06f, critMul = 2.1f, lifesteal = 0, regen = 0, magnet = 2.6f;
    public float shockCdMax = 7f, shockCd = 0, shockR = 3.2f, shockDmg = 22;
    public float hpRegen = 0;
    public int level = 1, xp = 0, xpNeed = 14;
    public int wave = 0, kills = 0, runCoins = 0;
    public float waveT = 0, spawnT = 0, time = 0;
    public boolean running = false, paused = false, dead = false;
    public float shake = 0;
    public String skin = "purple";

    public final List<Samsa> samsas = new ArrayList<>();
    public final List<Shot> shots = new ArrayList<>();
    public final List<Coin> coins = new ArrayList<>();
    public final List<Part> parts = new ArrayList<>();
    public Random rnd = new Random();
    public Listener listener;

    public static class Samsa {
        public float x, z, hp, hpMax, speed, hop, rot, rad, atkCd, flash;
        public int type;
    }

    public static class Shot {
        public float x, y, z, vx, vz, life, dmg;
    }

    public static class Coin {
        public float x, y, z, vy, t;
        public int value;
    }

    public static class Part {
        public float x, y, z, vx, vy, vz, life, max, size, r, g, b;
    }

    public synchronized void start() {
        samsas.clear();
        shots.clear();
        coins.clear();
        parts.clear();
        px = 0;
        pz = 0;
        hp = 100;
        hpMax = 100;
        speed = 4.4f;
        fireRate = 1.15f;
        dmg = 11;
        fireT = 0;
        multishot = 1;
        crit = 0.06f;
        critMul = 2.1f;
        lifesteal = 0;
        regen = 0;
        magnet = 2.6f;
        shockCdMax = 7f;
        shockCd = 0;
        shockR = 3.2f;
        shockDmg = 22;
        hpRegen = 0;
        level = 1;
        xp = 0;
        xpNeed = 14;
        wave = 1;
        kills = 0;
        runCoins = 0;
        waveT = 0;
        spawnT = 1.2f;
        time = 0;
        dead = false;
        paused = false;
        running = true;
        shake = 0;
    }

    public synchronized void update(float dt) {
        if (!running || paused || dead) return;
        if (dt > 0.05f) dt = 0.05f;
        time += dt;

        // движение
        float ml = (float) Math.sqrt(inX * inX + inZ * inZ);
        if (ml > 1) {
            inX /= ml;
            inZ /= ml;
        }
        px += inX * speed * dt;
        pz += inZ * speed * dt;
        float d = (float) Math.sqrt(px * px + pz * pz);
        if (d > ARENA_R - 0.6f) {
            px *= (ARENA_R - 0.6f) / d;
            pz *= (ARENA_R - 0.6f) / d;
        }
        if (ml > 0.1f) walkPhase += dt * 9;

        // регенерация
        if (hpRegen > 0) hp = Math.min(hpMax, hp + hpRegen * dt);

        // выстрел
        fireT -= dt;
        if (fireT <= 0 && !samsas.isEmpty()) {
            fireT = 1f / fireRate;
            Samsa target = nearest();
            if (target != null) {
                float dx = target.x - px, dz = target.z - pz;
                float len = (float) Math.sqrt(dx * dx + dz * dz);
                dx /= len;
                dz /= len;
                for (int i = 0; i < multishot; i++) {
                    float spread = (i - (multishot - 1) / 2f) * 0.22f;
                    float c = (float) Math.cos(spread), s = (float) Math.sin(spread);
                    Shot sh = new Shot();
                    sh.x = px;
                    sh.z = pz;
                    sh.y = 1.15f;
                    sh.vx = (dx * c - dz * s) * 15f;
                    sh.vz = (dx * s + dz * c) * 15f;
                    sh.life = 1.3f;
                    sh.dmg = dmg;
                    shots.add(sh);
                }
                if (listener != null) listener.onSound("shoot");
            }
        }

        // шок-волна
        shockCd -= dt;

        // волны
        waveT += dt;
        spawnT -= dt;
        float interval = Math.max(0.38f, 2.1f - wave * 0.11f);
        if (spawnT <= 0) {
            spawnT = interval;
            spawn();
            if (wave >= 4 && rnd.nextFloat() < 0.35f) spawn();
        }
        if (waveT > 24) {
            waveT = 0;
            wave++;
            if (listener != null) listener.onWave(wave);
            if (wave % 5 == 0) spawnBoss();
        }

        // самсы
        for (int i = samsas.size() - 1; i >= 0; i--) {
            Samsa s = samsas.get(i);
            float dx = px - s.x, dz = pz - s.z;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            s.hop += dt * (2.6f + s.speed * 0.5f);
            s.rot += dt * 1.2f;
            if (s.flash > 0) s.flash -= dt * 4;
            float hopBoost = Math.max(0.15f, (float) Math.sin(s.hop) * 0.5f + 0.7f);
            if (dist > s.rad + 0.35f) {
                s.x += dx / dist * s.speed * hopBoost * dt;
                s.z += dz / dist * s.speed * hopBoost * dt;
            }
            s.atkCd -= dt;
            if (dist < s.rad + 0.7f && s.atkCd <= 0) {
                s.atkCd = 1.15f;
                float dmgIn = 7 + wave * 0.75f;
                hp -= dmgIn;
                shake = 0.5f;
                px -= dx / dist * 0.45f;
                pz -= dz / dist * 0.45f;
                burst(px, 1f, pz, 8, 0.9f, 0.25f, 0.3f);
                if (listener != null) {
                    listener.onHurt();
                    listener.onSound("hurt");
                }
                if (hp <= 0) {
                    hp = 0;
                    dead = true;
                    running = false;
                    if (listener != null) listener.onDeath();
                    return;
                }
            }
        }

        // снаряды
        for (int i = shots.size() - 1; i >= 0; i--) {
            Shot sh = shots.get(i);
            sh.x += sh.vx * dt;
            sh.z += sh.vz * dt;
            sh.life -= dt;
            boolean hit = false;
            for (int j = samsas.size() - 1; j >= 0; j--) {
                Samsa s = samsas.get(j);
                float dx = s.x - sh.x, dz = s.z - sh.z;
                if (dx * dx + dz * dz < (s.rad + 0.4f) * (s.rad + 0.4f)) {
                    boolean isCrit = rnd.nextFloat() < crit;
                    float d2 = sh.dmg * (isCrit ? critMul : 1);
                    s.hp -= d2;
                    s.flash = 1;
                    hit = true;
                    burst(sh.x, 0.9f, sh.z, 5, 1f, 0.8f, 0.35f);
                    if (lifesteal > 0) hp = Math.min(hpMax, hp + lifesteal * d2);
                    if (s.hp <= 0) {
                        samsas.remove(j);
                        kills++;
                        burst(s.x, 0.8f, s.z, 18, 0.93f, 0.62f, 0.25f);
                        if (listener != null) listener.onSound(s.type == 2 ? "boom" : "hit");
                        Coin c = new Coin();
                        c.x = s.x;
                        c.z = s.z;
                        c.y = 1f;
                        c.vy = 3.2f;
                        c.value = s.type == 3 ? 25 : s.type == 4 ? 60 : s.type == 2 ? 8 : 4;
                        coins.add(c);
                        gainXp(s.type == 4 ? 30 : s.type == 2 ? 12 : 5);
                    }
                    break;
                }
            }
            if (hit || sh.life <= 0) shots.remove(i);
        }

        // монеты
        for (int i = coins.size() - 1; i >= 0; i--) {
            Coin c = coins.get(i);
            c.vy -= 11f * dt;
            c.y += c.vy * dt;
            if (c.y < 0.28f) {
                c.y = 0.28f;
                c.vy = 0;
            }
            float dx = px - c.x, dz = pz - c.z;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            if (dist < magnet) {
                float pull = 8.5f * dt * (1 + (magnet - dist) * 0.4f);
                c.x += dx / Math.max(0.01f, dist) * pull;
                c.z += dz / Math.max(0.01f, dist) * pull;
            }
            if (dist < 0.75f) {
                coins.remove(i);
                runCoins += c.value;
                if (listener != null) listener.onSound("coin");
            }
        }

        // частицы
        for (int i = parts.size() - 1; i >= 0; i--) {
            Part p = parts.get(i);
            p.life -= dt;
            if (p.life <= 0) {
                parts.remove(i);
                continue;
            }
            p.vy -= 9.5f * dt;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.z += p.vz * dt;
            if (p.y < 0.05f) {
                p.y = 0.05f;
                p.vy *= -0.35f;
                p.vx *= 0.7f;
                p.vz *= 0.7f;
            }
        }

        if (shake > 0) shake -= dt * 1.6f;
    }

    public synchronized void tapShock() {
        if (shockCd > 0 || dead || paused || !running) return;
        shockCd = shockCdMax;
        shake = 0.65f;
        if (listener != null) listener.onSound("shock");
        burst(px, 0.6f, pz, 30, 0.66f, 0.45f, 1f);
        for (int i = samsas.size() - 1; i >= 0; i--) {
            Samsa s = samsas.get(i);
            float dx = s.x - px, dz = s.z - pz;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            if (dist < shockR) {
                s.hp -= shockDmg;
                s.flash = 1;
                float kb = 1.6f / Math.max(0.4f, dist);
                s.x += dx * kb;
                s.z += dz * kb;
                if (s.hp <= 0) {
                    samsas.remove(i);
                    kills++;
                    burst(s.x, 0.8f, s.z, 16, 0.93f, 0.62f, 0.25f);
                    Coin c = new Coin();
                    c.x = s.x;
                    c.z = s.z;
                    c.y = 1f;
                    c.vy = 3f;
                    c.value = s.type == 3 ? 25 : 4;
                    coins.add(c);
                    gainXp(5);
                }
            }
        }
    }

    void gainXp(int v) {
        xp += v;
        if (xp >= xpNeed && !dead) {
            xp -= xpNeed;
            level++;
            xpNeed = 12 + level * 6;
            paused = true;
            if (listener != null) listener.onSound("level");
            if (listener != null) listener.onLevelUp(offers());
        }
    }

    public List<Integer> offers() {
        List<Integer> all = new ArrayList<>();
        for (int i = 0; i <= 9; i++) all.add(i);
        List<Integer> out = new ArrayList<>();
        while (out.size() < 3 && !all.isEmpty()) {
            out.add(all.remove(rnd.nextInt(all.size())));
        }
        return out;
    }

    public static String upgName(int id) {
        switch (id) {
            case 0: return "Острый вилочный удар";
            case 1: return "Быстрая рука";
            case 2: return "Желудок героя";
            case 3: return "Регенерация";
            case 4: return "Лёгкие ноги";
            case 5: return "Двойной кусок";
            case 6: return "Критический голод";
            case 7: return "Вампиризм";
            case 8: return "Магнит для монет";
            case 9: return "Ударная волна+";
            default: return "Улучшение";
        }
    }

    public static String upgDesc(int id) {
        switch (id) {
            case 0: return "Урон +25%";
            case 1: return "Скорострельность +18%";
            case 2: return "Здоровье +25 и полное лечение";
            case 3: return "Регенерация +0.7 HP/сек";
            case 4: return "Скорость +12%";
            case 5: return "+1 снаряд за выстрел";
            case 6: return "Шанс крита +7%";
            case 7: return "Вампиризм +2.5%";
            case 8: return "Радиус магнита +1.5";
            case 9: return "Шок-волна: радиус +25%, урон +20%";
            default: return "";
        }
    }

    public synchronized void applyUpgrade(int id) {
        switch (id) {
            case 0: dmg *= 1.25f; break;
            case 1: fireRate *= 1.18f; break;
            case 2: hpMax *= 1.25f; hp = hpMax; break;
            case 3: hpRegen += 0.7f; break;
            case 4: speed *= 1.12f; break;
            case 5: if (multishot < 6) multishot++; else dmg *= 1.12f; break;
            case 6: crit += 0.07f; break;
            case 7: lifesteal += 0.025f; break;
            case 8: magnet += 1.5f; break;
            case 9: shockR *= 1.25f; shockDmg *= 1.2f; shockCdMax *= 0.85f; break;
        }
        paused = false;
    }

    Samsa nearest() {
        Samsa best = null;
        float bd = 1e9f;
        for (Samsa s : samsas) {
            float dx = s.x - px, dz = s.z - pz;
            float d = dx * dx + dz * dz;
            if (d < bd) {
                bd = d;
                best = s;
            }
        }
        return best;
    }

    void spawn() {
        Samsa s = new Samsa();
        double a = rnd.nextDouble() * Math.PI * 2;
        float r = ARENA_R + 1.2f;
        s.x = (float) Math.cos(a) * r;
        s.z = (float) Math.sin(a) * r;
        float diff = 1 + wave * 0.17f;
        float roll = rnd.nextFloat();
        s.type = 0;
        if (wave >= 3 && roll < 0.2f) s.type = 1;
        if (wave >= 5 && roll > 0.87f) s.type = 2;
        if (wave >= 2 && roll > 0.955f && roll <= 0.985f) s.type = 3;
        switch (s.type) {
            case 1: s.hp = 15 * diff; s.speed = 3.1f; s.rad = 0.52f; break;
            case 2: s.hp = 52 * diff; s.speed = 1.45f; s.rad = 0.95f; break;
            case 3: s.hp = 24 * diff; s.speed = 2.2f; s.rad = 0.68f; break;
            default: s.hp = 25 * diff; s.speed = 1.85f; s.rad = 0.7f;
        }
        s.hpMax = s.hp;
        s.rot = rnd.nextFloat() * 6.28f;
        s.atkCd = 0;
        samsas.add(s);
    }

    void spawnBoss() {
        Samsa s = new Samsa();
        s.x = 0;
        s.z = -(ARENA_R + 2f);
        s.type = 4;
        s.hp = 260 * (1 + wave * 0.16f);
        s.hpMax = s.hp;
        s.speed = 1.25f;
        s.rad = 1.55f;
        s.rot = 0;
        samsas.add(s);
    }

    void burst(float x, float y, float z, int n, float r, float g, float b) {
        int cap = qualityCap();
        for (int i = 0; i < n && parts.size() < cap; i++) {
            Part p = new Part();
            p.x = x;
            p.y = y;
            p.z = z;
            float a = rnd.nextFloat() * 6.28f;
            float sp = 1.5f + rnd.nextFloat() * 4f;
            p.vx = (float) Math.cos(a) * sp;
            p.vz = (float) Math.sin(a) * sp;
            p.vy = 1.5f + rnd.nextFloat() * 5f;
            p.life = p.max = 0.5f + rnd.nextFloat() * 0.55f;
            p.size = 26 + rnd.nextFloat() * 36;
            p.r = r;
            p.g = g;
            p.b = b;
            parts.add(p);
        }
    }

    public int qualityCap = 420;

    int qualityCap() { return qualityCap; }
}
