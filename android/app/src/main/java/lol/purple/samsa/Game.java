package lol.purple.samsa;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class Game {
    public static final float ARENA_R = 13f;

    public interface Listener {
        void onLevelUp(List<Integer> offers);
        void onDeath();
        void onWave(int wave);
        void onHurt();
        void onSound(String name);
    }

    // вид от первого лица
    public float yaw = 0, pitch = 0;
    public float eyeY = 1.62f;
    public float inX = 0, inZ = 0;
    public boolean firing = false;
    public float viewKick = 0, muzzleT = 0, bobPhase = 0;

    // игрок
    public float px = 0, pz = 0;
    public float hp = 100, hpMax = 100;
    public float speed = 4.6f;

    // оружие
    public String weapon = "fork";
    public String wskin = "classic";

    // характеристики боя (модифицируются апгрейдами)
    public float dmgMul = 1, rateMul = 1;
    public float crit = 0.06f, critMul = 2.1f, lifesteal = 0, magnet = 2.6f;
    public float shockCdMax = 7f, shockCd = 0, shockR = 3.2f, shockDmg = 22;
    public float hpRegen = 0;

    // прогресс боя
    public int level = 1, xp = 0, xpNeed = 14;
    public int wave = 1, kills = 0, runCoins = 0;
    public float waveT = 0, spawnT = 0, time = 0, fireT = 0;
    public boolean running = false, paused = false, dead = false;
    public float shake = 0;

    public final List<Samsa> samsas = new ArrayList<>();
    public final List<Coin> coins = new ArrayList<>();
    public final List<Part> parts = new ArrayList<>();
    public final List<Tracer> tracers = new ArrayList<>();
    public Random rnd = new Random();
    public Listener listener;
    public int qualityCap = 420;

    public static class Samsa {
        public float x, z, hp, hpMax, speed, hop, rot, rad, atkCd, flash;
        public int type;
    }

    public static class Coin {
        public float x, y, z, vy, t;
        public int value;
    }

    public static class Part {
        public float x, y, z, vx, vy, vz, life, max, size, r, g, b;
    }

    public static class Tracer {
        public float x0, y0, z0, x1, y1, z1, life;
    }

    // оружие: id, название, описание, цена
    public static final String[][] WEAPONS = {
            {"fork", "Вилка", "Быстрые серебряные вилки", "0"},
            {"spoon", "Ложка-бластер", "Плотные плазменные шары", "300"},
            {"samsagun", "Самса-ган", "Бьёт мини-самсами с разлётом", "600"},
            {"dough", "Тестомёт", "Тяжёлые ядра теста по площади", "900"},
            {"minigun", "Кунжут-миниган", "Шквал кунжутных пуль", "1200"},
    };

    // скины оружия: id, название, цвет HEX, цена
    public static final String[][] WSKINS = {
            {"classic", "Классика", "#C9CDD6", "0"},
            {"gold", "Золото", "#FFD24A", "400"},
            {"neon", "Неон", "#39FF6A", "500"},
            {"ice", "Лёд", "#6BD5FF", "500"},
            {"fire", "Огонь", "#FF7A3D", "700"},
    };

    public static float[] weaponStats(String id) {
        // dmg, rate (выстр/сек), дробь, разброс, AoE-радиус
        switch (id) {
            case "spoon": return new float[]{26, 1.7f, 1, 0.01f, 0};
            case "samsagun": return new float[]{30, 1.25f, 1, 0.02f, 1.6f};
            case "dough": return new float[]{58, 0.75f, 1, 0.02f, 2.6f};
            case "minigun": return new float[]{8, 7.5f, 1, 0.07f, 0};
            default: return new float[]{13, 3.6f, 1, 0.012f, 0};
        }
    }

    public static int skinColor(String id) {
        switch (id) {
            case "gold": return 0xFFFFD24A;
            case "neon": return 0xFF39FF6A;
            case "ice": return 0xFF6BD5FF;
            case "fire": return 0xFFFF7A3D;
            default: return 0xFFC9CDD6;
        }
    }

    public synchronized void start() {
        samsas.clear();
        coins.clear();
        parts.clear();
        tracers.clear();
        px = 0;
        pz = 0;
        yaw = 0;
        pitch = 0;
        hp = 100;
        hpMax = 100;
        speed = 4.6f;
        dmgMul = 1;
        rateMul = 1;
        crit = 0.06f;
        critMul = 2.1f;
        lifesteal = 0;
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
        spawnT = 1.1f;
        time = 0;
        fireT = 0;
        viewKick = 0;
        dead = false;
        paused = false;
        running = true;
        shake = 0;
    }

    public synchronized void update(float dt) {
        if (!running || paused || dead) return;
        if (dt > 0.05f) dt = 0.05f;
        time += dt;

        // движение относительно взгляда
        float ml = (float) Math.sqrt(inX * inX + inZ * inZ);
        if (ml > 1) {
            inX /= ml;
            inZ /= ml;
        }
        float s = (float) Math.sin(yaw), c = (float) Math.cos(yaw);
        float mvX = inX * c + inZ * s;
        float mvZ = -inX * s + inZ * c;
        px += mvX * speed * dt;
        pz += mvZ * speed * dt;
        float d = (float) Math.sqrt(px * px + pz * pz);
        if (d > ARENA_R - 0.6f) {
            px *= (ARENA_R - 0.6f) / d;
            pz *= (ARENA_R - 0.6f) / d;
        }
        if (ml > 0.1f) bobPhase += dt * 9;

        if (hpRegen > 0) hp = Math.min(hpMax, hp + hpRegen * dt);

        // огонь
        fireT -= dt;
        if (viewKick > 0) viewKick -= dt * 3.2f;
        if (muzzleT > 0) muzzleT -= dt * 9;
        if (firing && fireT <= 0) fire();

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

        // самсы бегут к игроку
        for (int i = samsas.size() - 1; i >= 0; i--) {
            Samsa sm = samsas.get(i);
            float dx = px - sm.x, dz = pz - sm.z;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            sm.hop += dt * (2.6f + sm.speed * 0.5f);
            sm.rot += dt * 1.1f;
            if (sm.flash > 0) sm.flash -= dt * 4;
            float hopBoost = Math.max(0.15f, (float) Math.sin(sm.hop) * 0.5f + 0.7f);
            if (dist > sm.rad + 0.5f) {
                sm.x += dx / dist * sm.speed * hopBoost * dt;
                sm.z += dz / dist * sm.speed * hopBoost * dt;
            }
            sm.atkCd -= dt;
            if (dist < sm.rad + 1f && sm.atkCd <= 0) {
                sm.atkCd = 1.15f;
                float dmgIn = 7 + wave * 0.75f;
                hp -= dmgIn;
                shake = 0.55f;
                burst(px, 1.3f, pz, 8, 0.9f, 0.25f, 0.3f);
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

        // монеты
        for (int i = coins.size() - 1; i >= 0; i--) {
            Coin cn = coins.get(i);
            cn.vy -= 11f * dt;
            cn.y += cn.vy * dt;
            if (cn.y < 0.28f) {
                cn.y = 0.28f;
                cn.vy = 0;
            }
            float dx = px - cn.x, dz = pz - cn.z;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            if (dist < magnet) {
                float pull = 8.5f * dt * (1 + (magnet - dist) * 0.4f);
                cn.x += dx / Math.max(0.01f, dist) * pull;
                cn.z += dz / Math.max(0.01f, dist) * pull;
            }
            if (dist < 0.85f) {
                coins.remove(i);
                runCoins += cn.value;
                if (listener != null) listener.onSound("coin");
            }
        }

        // частицы и трассеры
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
        for (int i = tracers.size() - 1; i >= 0; i--) {
            Tracer tr = tracers.get(i);
            tr.life -= dt * 4.5f;
            if (tr.life <= 0) tracers.remove(i);
        }

        if (shake > 0) shake -= dt * 1.6f;
    }

    public synchronized void fire() {
        float[] st = weaponStats(weapon);
        fireT = 1f / (st[1] * rateMul);
        viewKick = 1;
        muzzleT = 1;
        shake = Math.max(shake, weapon.equals("dough") ? 0.35f : 0.12f);
        if (listener != null) listener.onSound(weapon.equals("minigun") ? "shoot" : weapon.equals("dough") ? "boom" : "shoot");

        // направление взгляда
        float cp = (float) Math.cos(pitch);
        float fx = (float) Math.sin(yaw) * cp;
        float fy = (float) Math.sin(pitch);
        float fz = (float) Math.cos(yaw) * cp;

        int pellets = (int) st[2];
        for (int pI = 0; pI < pellets; pI++) {
            float sp = st[3];
            float dx = fx + (rnd.nextFloat() * 2 - 1) * sp;
            float dy = fy + (rnd.nextFloat() * 2 - 1) * sp;
            float dz = fz + (rnd.nextFloat() * 2 - 1) * sp;
            float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            dx /= dl;
            dy /= dl;
            dz /= dl;

            float ox = px, oy = eyeY - 0.12f, oz = pz;
            // ближайшая самса на луче
            Samsa best = null;
            float bestT = 60f;
            float hitY = 0;
            for (Samsa sm : samsas) {
                float cy = sm.rad * 0.62f + (float) Math.abs(Math.sin(sm.hop)) * 0.4f;
                float t = raySphere(ox, oy, oz, dx, dy, dz, sm.x, cy, sm.z, sm.rad * 1.12f);
                if (t > 0 && t < bestT) {
                    bestT = t;
                    best = sm;
                    hitY = cy;
                }
            }
            float endT = best != null ? bestT : 48f;
            Tracer tr = new Tracer();
            tr.x0 = ox + dx * 0.6f;
            tr.y0 = oy + dy * 0.6f;
            tr.z0 = oz + dz * 0.6f;
            tr.x1 = ox + dx * endT;
            tr.y1 = oy + dy * endT;
            tr.z1 = oz + dz * endT;
            tr.life = 1;
            tracers.add(tr);

            if (best != null) {
                boolean isCrit = rnd.nextFloat() < crit;
                float dmg = st[0] * dmgMul * (isCrit ? critMul : 1);
                best.hp -= dmg;
                best.flash = 1;
                burst(tr.x1, hitY, tr.z1, 6, 1f, 0.8f, 0.35f);
                if (lifesteal > 0) hp = Math.min(hpMax, hp + lifesteal * dmg);
                // AoE
                if (st[4] > 0) {
                    burst(tr.x1, hitY, tr.z1, 18, 0.95f, 0.7f, 0.3f);
                    for (int j = samsas.size() - 1; j >= 0; j--) {
                        Samsa sm2 = samsas.get(j);
                        if (sm2 == best) continue;
                        float ddx = sm2.x - tr.x1, ddz = sm2.z - tr.z1;
                        if (ddx * ddx + ddz * ddz < st[4] * st[4]) {
                            sm2.hp -= dmg * 0.55f;
                            sm2.flash = 1;
                            if (sm2.hp <= 0) killSamsa(j, sm2);
                        }
                    }
                }
                if (best.hp <= 0) {
                    int idx = samsas.indexOf(best);
                    if (idx >= 0) killSamsa(idx, best);
                } else if (listener != null) {
                    listener.onSound("hit");
                }
            }
        }
    }

    void killSamsa(int idx, Samsa sm) {
        samsas.remove(idx);
        kills++;
        burst(sm.x, 0.8f, sm.z, 20, 0.93f, 0.62f, 0.25f);
        if (listener != null) listener.onSound(sm.type == 2 ? "boom" : "hit");
        Coin c = new Coin();
        c.x = sm.x;
        c.z = sm.z;
        c.y = 1f;
        c.vy = 3.2f;
        c.value = sm.type == 3 ? 25 : sm.type == 4 ? 60 : sm.type == 2 ? 8 : 4;
        coins.add(c);
        gainXp(sm.type == 4 ? 30 : sm.type == 2 ? 12 : 5);
    }

    static float raySphere(float ox, float oy, float oz, float dx, float dy, float dz,
                           float cx, float cy, float cz, float r) {
        float lx = cx - ox, ly = cy - oy, lz = cz - oz;
        float tca = lx * dx + ly * dy + lz * dz;
        if (tca < 0) return -1;
        float d2 = lx * lx + ly * ly + lz * lz - tca * tca;
        float r2 = r * r;
        if (d2 > r2) return -1;
        return tca - (float) Math.sqrt(r2 - d2);
    }

    public synchronized void tapShock() {
        if (shockCd > 0 || dead || paused || !running) return;
        shockCd = shockCdMax;
        shake = 0.65f;
        if (listener != null) listener.onSound("shock");
        burst(px, 0.6f, pz, 30, 0.66f, 0.45f, 1f);
        for (int i = samsas.size() - 1; i >= 0; i--) {
            Samsa sm = samsas.get(i);
            float dx = sm.x - px, dz = sm.z - pz;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            if (dist < shockR) {
                sm.hp -= shockDmg;
                sm.flash = 1;
                float kb = 1.6f / Math.max(0.4f, dist);
                sm.x += dx * kb;
                sm.z += dz * kb;
                if (sm.hp <= 0) killSamsa(i, sm);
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
            if (listener != null) {
                listener.onSound("level");
                listener.onLevelUp(offers());
            }
        }
    }

    public synchronized List<Integer> offers() {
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
            case 0: return "Точная рука";
            case 1: return "Скорострельность";
            case 2: return "Желудок героя";
            case 3: return "Регенерация";
            case 4: return "Лёгкие ноги";
            case 5: return "Дульный разлёт";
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
            case 1: return "Темп огня +18%";
            case 2: return "Здоровье +25 и полное лечение";
            case 3: return "Регенерация +0.7 HP/сек";
            case 4: return "Скорость +12%";
            case 5: return "Урон +12% и темп +8%";
            case 6: return "Шанс крита +7%";
            case 7: return "Вампиризм +2.5%";
            case 8: return "Радиус магнита +1.5";
            case 9: return "Шок-волна: радиус +25%, урон +20%";
            default: return "";
        }
    }

    public synchronized void applyUpgrade(int id) {
        switch (id) {
            case 0: dmgMul *= 1.25f; break;
            case 1: rateMul *= 1.18f; break;
            case 2: hpMax *= 1.25f; hp = hpMax; break;
            case 3: hpRegen += 0.7f; break;
            case 4: speed *= 1.12f; break;
            case 5: dmgMul *= 1.12f; rateMul *= 1.08f; break;
            case 6: crit += 0.07f; break;
            case 7: lifesteal += 0.025f; break;
            case 8: magnet += 1.5f; break;
            case 9: shockR *= 1.25f; shockDmg *= 1.2f; shockCdMax *= 0.85f; break;
        }
        paused = false;
    }

    void spawn() {
        Samsa sm = new Samsa();
        double a = rnd.nextDouble() * Math.PI * 2;
        float r = ARENA_R + 1.2f;
        sm.x = (float) Math.cos(a) * r;
        sm.z = (float) Math.sin(a) * r;
        float diff = 1 + wave * 0.17f;
        float roll = rnd.nextFloat();
        sm.type = 0;
        if (wave >= 3 && roll < 0.2f) sm.type = 1;
        if (wave >= 5 && roll > 0.87f) sm.type = 2;
        if (wave >= 2 && roll > 0.955f && roll <= 0.985f) sm.type = 3;
        switch (sm.type) {
            case 1: sm.hp = 15 * diff; sm.speed = 3.1f; sm.rad = 0.55f; break;
            case 2: sm.hp = 52 * diff; sm.speed = 1.45f; sm.rad = 1f; break;
            case 3: sm.hp = 24 * diff; sm.speed = 2.2f; sm.rad = 0.72f; break;
            default: sm.hp = 25 * diff; sm.speed = 1.85f; sm.rad = 0.75f;
        }
        sm.hpMax = sm.hp;
        sm.rot = rnd.nextFloat() * 6.28f;
        sm.atkCd = 0;
        samsas.add(sm);
    }

    void spawnBoss() {
        Samsa sm = new Samsa();
        sm.x = 0;
        sm.z = -(ARENA_R + 2f);
        sm.type = 4;
        sm.hp = 260 * (1 + wave * 0.16f);
        sm.hpMax = sm.hp;
        sm.speed = 1.25f;
        sm.rad = 1.7f;
        sm.rot = 0;
        samsas.add(sm);
    }

    void burst(float x, float y, float z, int n, float r, float g, float b) {
        for (int i = 0; i < n && parts.size() < qualityCap; i++) {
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
}
