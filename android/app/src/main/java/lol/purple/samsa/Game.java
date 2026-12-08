package lol.purple.samsa;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class Game {
    public static final float ARENA_R = 21.5f;

    public interface Listener {
        void onLevelUp(List<Integer> offers);
        void onDeath();
        void onWave(int wave);
        void onWaveCleared(int wave);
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
    public float speed = 6.1f;

    // оружие
    public String weapon = "fork";
    public String wskin = "classic";

    // характеристики боя (модифицируются апгрейдами)
    public float dmgMul = 1, rateMul = 1;
    public float crit = 0.06f, critMul = 2.1f, lifesteal = 0, magnet = 2.6f;
    public float shockCdMax = 7f, shockCd = 0, shockR = 3.2f, shockDmg = 22;
    public float hpRegen = 0;
    public float armor = 0, coinMul = 1, xpMul = 1;
    public int revive = 0;
    public boolean waveActive = true;
    public int waveQuota = 7, spawned = 0;

    // прогресс боя
    public int level = 1, xp = 0, xpNeed = 14;
    public int wave = 1, kills = 0, runCoins = 0;
    public float waveT = 0, spawnT = 0, time = 0, fireT = 0;
    public boolean running = false, paused = false, dead = false;
    public boolean demo = false;
    public int gameMode = 0; // 0 — волны, 1 — выживание, 2 — забег (роглайт)
    public static final int RUN_WAVES = 10;
    public int runMod = -1;
    public boolean runWon = false;
    public long runSeed = 0;
    public float runCoinMul = 1, runEnemySpd = 1, runEnemyHp = 1, runDmgIn = 1, runDmgOut = 1, runXpMul = 1, runQuotaMul = 1;
    public static boolean autoFire = true, aimAssist = true;
    public int classId = 0; // 0 новобранец, 1 берсерк, 2 снайпер, 3 маг, 4 инженер
    public int element = 0, elemLvl = 0; // 0 нет, 1 огонь, 2 лёд, 3 яд, 4 молния
    public boolean runRicho = false, runBombs = false;
    public float petX = 0, petZ = 0, petT = 0, petOrbit = 0, petRateMax = 1.35f;
    public int petLvl = 0;
    public int chapter = 1; // кампания: глава 1 или 2
    public int chapterWaves() { return chapter == 1 ? 5 : 6; }
    public static final String[] CLASS_NAMES = {"Новобранец", "Берсерк", "Снайпер", "Маг", "Инженер"};
    public static final String[] CLASS_DESCS = {
            "без бонусов — чистый вызов",
            "+30 HP, +скорость, +вампиризм",
            "+35% урона, +12% крит, медленнее темп",
            "стартует с огненными пулями, быстрый шок",
            "+броня, +магнит, быстрый шок, +темп",
    };
    public float breakLen() { return gameMode == 1 ? 2f : (gameMode == 2 || gameMode == 3) ? 3.5f : 7f; }

    public static String runModName(int m) {
        switch (m) {
            case 0: return "Разогретые: быстрые враги, x1.5 монет";
            case 1: return "Хрупкие: x1.6 урона по тебе, x1.5 твой";
            case 2: return "Орда: врагов больше, x1.5 опыта";
            case 3: return "Крепкие: враги живучее, крит +10%";
            case 4: return "Богатые: x2 монеты, враги живучее";
            case 5: return "Рикошет: пули пробивают врага насквозь";
            case 6: return "Пули-бомбы: каждая пуля взрывается";
            case 7: return "Стеклянная пушка: x2.2 урона в обе стороны";
            case 8: return "Вампиры: вампиризм +5%, враги живучее";
            case 9: return "Ветер: ты быстрее, враги тоже";
            case 10: return "Хаос: всё и сразу — благословение и проклятие";
        }
        return "Без модификатора";
    }

    void applyRunMod(int m) {
        runMod = m;
        runCoinMul = runEnemySpd = runEnemyHp = runDmgIn = runDmgOut = runXpMul = runQuotaMul = 1;
        runRicho = false;
        runBombs = false;
        switch (m) {
            case 0: runEnemySpd = 1.25f; runCoinMul = 1.5f; break;
            case 1: runDmgIn = 1.6f; runDmgOut = 1.5f; break;
            case 2: runQuotaMul = 1.5f; runXpMul = 1.5f; break;
            case 3: runEnemyHp = 1.35f; crit = 0.16f; break;
            case 4: runCoinMul = 2f; runEnemyHp = 1.2f; break;
            case 5: runRicho = true; runCoinMul = 1.2f; break;
            case 6: runBombs = true; runDmgOut = 0.85f; break;
            case 7: runDmgOut = 2.2f; runDmgIn = 2.2f; break;
            case 8: lifesteal += 0.05f; runEnemyHp = 1.2f; break;
            case 9: speed *= 1.25f; runEnemySpd = 1.15f; runXpMul = 1.2f; break;
            case 10: runCoinMul = 1.4f; runEnemySpd = 1.15f; runDmgOut = 1.35f; runDmgIn = 1.35f;
                     runQuotaMul = 1.25f; runXpMul = 1.3f; runBombs = true; break;
        }
    }

    public int score() { return kills * 10 + wave * 25 + runCoins / 5; }
    float demoT = 0;
    public int pierce = 0;
    public float homing = 0, shotSpd = 1f, bulletSize = 1f;
    public float spawnMult = 1f; // множитель спавна (админ-конфиг)
    public float shake = 0;

    public final List<Samsa> samsas = new ArrayList<>();
    public final List<Coin> coins = new ArrayList<>();
    public final List<Part> parts = new ArrayList<>();
    public final List<Tracer> tracers = new ArrayList<>();
    public final List<Bullet> bullets = new ArrayList<>();
    public final List<DmgNum> dmgNums = new ArrayList<>();
    public final List<Obst> obsts = new ArrayList<>();
    public int mapId = 0;
    public float aimAngle = 0;
    public String mpSession = "";
    public String mpPartnerName = "";
    public static class Ally {
        public String name = "";
        public float x, z;
        public int wave, color;
        public long id;
    }
    public volatile java.util.List<Ally> allies = new java.util.ArrayList<>();
    public float aimX = 0, aimZ = 0; // правый стик — прицел
    public Random rnd = new Random();
    public volatile Audio audio;
    public float diffMult = 1f; // темп спавна: <1 быстрее, >1 медленнее
    public float diffHpMult = 1f, diffCoinMult = 1f; // сложность: хп врагов и монеты
    public static volatile float eventCoinMult = 1f; // ивент от админа: множитель монет
    public static volatile boolean eventChaos = false; // ивент: все забеги с мутатором «Хаос»
    public int hatId = 0; // 0 нет, 1 тюбетейка, 2 каляпуш, 3 калфак
    public String sskin = "classic"; // скин самсы (герой + питомец)

    // скины самсы: id, название, цвет HEX, цена
    public static final String[][] SKINS = {
            {"classic", "Классика", "#E8C48A", "0"},
            {"fire", "Огненный", "#FF7A4D", "300"},
            {"ice", "Ледяной", "#6FC8FF", "300"},
            {"poison", "Ядовитый", "#8CFF6F", "300"},
            {"gold", "Золотой", "#FFD24B", "600"},
            {"neon", "Неоновый", "#E06CFF", "900"},
    };

    public static float[] sskinTint(String id) {
        if ("fire".equals(id)) return new float[]{1.35f, 0.8f, 0.62f};
        if ("ice".equals(id)) return new float[]{0.8f, 1.0f, 1.42f};
        if ("poison".equals(id)) return new float[]{0.78f, 1.3f, 0.78f};
        if ("gold".equals(id)) return new float[]{1.45f, 1.2f, 0.62f};
        if ("neon".equals(id)) return new float[]{1.18f, 0.68f, 1.45f};
        return new float[]{1f, 1f, 1f};
    }
    void sfx(String n) { Audio a = audio; if (a != null) a.play(n); }
    public Listener listener;
    public int qualityCap = 420;

    public static class Samsa {
        float atkT = 0, atkAnim = 0;
        public float x, z, hp, hpMax, speed, hop, rot, rad, atkCd, flash, hpAnim = -1f;
        public float burnT = 0, burnDps = 0, slowT = 0, poisonT = 0, poisonDps = 0, shockT = 0;
        public int bossKind = 0; // 0 обычный босс, 1 Круассан-Тиран, 2 Хачапури-Хозяин
        public float summonT = 0, healT = 0;
        public int type;
        public boolean boss;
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

    public static class Bullet {
        public float x, y, z, vx, vz, dmg, life, size, r, g, b, aoe;
        public boolean crit;
        public int pierce = 0;
    public float homing = 0;
    public int elem = 0;
    }

    public static class DmgNum {
        public float x, y, z, val, life;
        public boolean crit;
    }

    public static class Obst {
        public float x, z, sx, sy, sz;
        public int shape; // 0 = ящик, 1 = колонна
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
        start(mapId);
    }

    public synchronized void start(int map) {
        mapId = map;
        inX = inZ = aimX = aimZ = 0;
        waveActive = true;
        waveQuota = 7;
        spawned = 0;
        merchant = null;
        armor = 0; coinMul = 1; xpMul = 1; revive = 0;
        samsas.clear();
        coins.clear();
        parts.clear();
        tracers.clear();
        bullets.clear();
        dmgNums.clear();
        runWon = false;
        runSeed = 0;
        applyRunMod(-1);
        buildObsts(map);
        px = 0;
        pz = 0;
        yaw = 0;
        pitch = 0;
        hp = 100;
        hpMax = 100;
        speed = 6.1f;
        pierce = 0; homing = 0; shotSpd = 1f; bulletSize = 1f;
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
        petX = px;
        petZ = pz;
        petT = 0.8f;
        petOrbit = 0;
        petLvl = 0;
        petRateMax = 1.35f;
        if (gameMode == 2) {
            runSeed = rnd.nextLong() & Long.MAX_VALUE;
            applyRunMod(eventChaos ? 10 : rnd.nextInt(11));
            buildObsts(map);
        }
        if (classId == 1) { hpMax += 30; hp = hpMax; speed += 0.8f; lifesteal += 0.02f; }
        else if (classId == 2) { dmgMul *= 1.35f; crit += 0.12f; critMul += 0.5f; rateMul *= 0.88f; }
        else if (classId == 3) { element = 1; elemLvl = 1; shockCdMax -= 2f; bulletSize *= 1.1f; }
        else if (classId == 4) { armor = Math.min(0.45f, armor + 0.15f); magnet += 1.5f; shockCdMax -= 1.5f; rateMul *= 1.08f; }
    }

    public synchronized void update(float dt) {
        if (demo && running && !paused && !dead) {
            demoT += dt;
            float wa = demoT * 0.32f;
            float gx = (float) Math.cos(wa) * 6.5f, gz = (float) Math.sin(wa * 0.77f) * 6.5f;
            float dx = gx - px, dz = gz - pz;
            float dl = (float) Math.sqrt(dx * dx + dz * dz);
            if (dl > 0.6f) { inX = dx / dl; inZ = dz / dl; } else { inX = 0; inZ = 0; }
            float bd = 1e9f, bx2 = 0, bz2 = 0;
            for (Samsa s : samsas) {
                float d2 = (s.x - px) * (s.x - px) + (s.z - pz) * (s.z - pz);
                if (d2 < bd) { bd = d2; bx2 = s.x; bz2 = s.z; }
            }
            if (bd < 400f) {
                float ax = bx2 - px, az = bz2 - pz;
                float al = (float) Math.sqrt(ax * ax + az * az);
                if (al > 0.01f) { aimX = ax / al; aimZ = az / al; aimAngle = (float) Math.atan2(ax, az); }
                firing = bd < 260f;
            } else firing = false;
        }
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

        // столкновения с препятствиями (игрок)
        for (Obst o : obsts) {
            float orad = Math.max(o.sx, o.sz) * 0.72f + 0.34f;
            float dx = px - o.x, dz = pz - o.z;
            float dd = (float) Math.sqrt(dx * dx + dz * dz);
            if (dd < orad && dd > 0.001f) {
                px = o.x + dx / dd * orad;
                pz = o.z + dz / dd * orad;
            }
        }

        // правый стик: приоритет прицеливания стиком
        if (aimX * aimX + aimZ * aimZ > 0.06f) {
            float stickA = (float) Math.atan2(aimX, aimZ);
            float dsa = stickA - aimAngle;
            while (dsa > Math.PI) dsa -= 2 * Math.PI;
            while (dsa < -Math.PI) dsa += 2 * Math.PI;
            aimAngle += dsa * Math.min(1, dt * 12);
            // прицел-помощь: мягкое притяжение к врагу в конусе
            if (aimAssist) {
                Samsa best = null;
                float bestD = 24f;
                for (Samsa sm : samsas) {
                    float nbx = sm.x - px, nbz = sm.z - pz;
                    float dist = (float) Math.sqrt(nbx * nbx + nbz * nbz);
                    if (dist > bestD) continue;
                    float ta = (float) Math.atan2(nbx, nbz);
                    float da2 = ta - aimAngle;
                    while (da2 > Math.PI) da2 -= 2 * Math.PI;
                    while (da2 < -Math.PI) da2 += 2 * Math.PI;
                    if (Math.abs(da2) < 0.5f) { best = sm; bestD = dist; }
                }
                if (best != null) {
                    float ta = (float) Math.atan2(best.x - px, best.z - pz);
                    float da2 = ta - aimAngle;
                    while (da2 > Math.PI) da2 -= 2 * Math.PI;
                    while (da2 < -Math.PI) da2 += 2 * Math.PI;
                    aimAngle += da2 * Math.min(1, dt * 9);
                }
            }
        } else
        // поворот к ближайшей цели
        {
            Samsa nb = null;
            float nbD = 30f;
            for (Samsa sm : samsas) {
                float nbx = sm.x - px, nbz = sm.z - pz;
                float distN = (float) Math.sqrt(nbx * nbx + nbz * nbz);
                if (distN < nbD) { nbD = distN; nb = sm; }
            }
            float target = nb != null ? (float) Math.atan2(nb.x - px, nb.z - pz)
                    : (ml > 0.1f ? (float) Math.atan2(mvX, mvZ) : aimAngle);
            float da = target - aimAngle;
            while (da > Math.PI) da -= 2 * Math.PI;
            while (da < -Math.PI) da += 2 * Math.PI;
            aimAngle += da * Math.min(1, dt * 16);
        }

        if (hpRegen > 0) hp = Math.min(hpMax, hp + hpRegen * dt);

        // огонь
        fireT -= dt;
        if (viewKick > 0) viewKick -= dt * 3.2f;
        if (muzzleT > 0) muzzleT -= dt * 9;
        // правый стик — всегда стреляет; автоогонь добавляет стрельбу и без стика
        boolean aimStick = aimX * aimX + aimZ * aimZ > 0.06f;
        boolean wantFire = aimStick;
        if (!wantFire && autoFire) {
            for (Samsa sm : samsas) {
                float sdx = sm.x - px, sdz = sm.z - pz;
                if (sdx * sdx + sdz * sdz < 576f) { wantFire = true; break; }
            }
        }
        if (wantFire && fireT <= 0) fire();

        // питомец-спутник: летает по орбите и стреляет по врагам
        petOrbit += dt * 0.85f;
        float petRad2 = 2.3f;
        float petTx = px + (float) Math.sin(petOrbit) * petRad2;
        float petTz = pz + (float) Math.cos(petOrbit) * petRad2;
        petX += (petTx - petX) * Math.min(1, dt * 3.2f);
        petZ += (petTz - petZ) * Math.min(1, dt * 3.2f);
        petT -= dt;
        if (petT <= 0) {
            Samsa petTgt = null;
            float petBest = 400f;
            for (Samsa sm : samsas) {
                float sdx = sm.x - petX, sdz = sm.z - petZ;
                float d2 = sdx * sdx + sdz * sdz;
                if (d2 < petBest) { petBest = d2; petTgt = sm; }
            }
            if (petTgt != null) {
                petT = Math.max(0.55f, petRateMax * (float) Math.pow(0.87, petLvl));
                Bullet b = new Bullet();
                b.x = petX;
                b.y = 1.1f;
                b.z = petZ;
                float pdx = petTgt.x - petX, pdz = petTgt.z - petZ;
                float pdd = (float) Math.sqrt(pdx * pdx + pdz * pdz) + 0.001f;
                b.vx = pdx / pdd * 13.5f;
                b.vz = pdz / pdd * 13.5f;
                b.dmg = 9f * (1 + 0.6f * petLvl) * Math.max(1f, dmgMul * 0.5f) * runDmgOut;
                b.life = 1.6f;
                b.size = 0.7f;
                b.aoe = 0;
                b.r = 1f;
                b.g = 0.85f;
                b.b = 0.35f;
                bullets.add(b);
            }
        }

        // шок-навык применяется сам, когда готов и рядом враги
        if (shockCd <= 0) {
            for (Samsa sm : samsas) {
                float sdx = sm.x - px, sdz = sm.z - pz;
                if (sdx * sdx + sdz * sdz < 36f) { tapShock(); break; }
            }
        }

        shockCd -= dt;

        // волны: убил всех врагов — волна пройдена; дальше перерыв с торговцем
        if (waveActive) {
            spawnT -= dt;
            float interval = Math.max(0.18f, (1.0f - wave * 0.055f) * spawnMult * diffMult);
            if (spawnT <= 0 && spawned < waveQuota) {
                spawnT = interval;
                int n = 1;
                if (wave >= 3 && rnd.nextFloat() < 0.5f) n++;
                if (wave >= 7) n++;
                if (wave % 5 == 0) n++; // элитная волна — больше самс
                for (int k = 0; k < n && spawned < waveQuota; k++) {
                    sfx("spawn");
                    spawn();
                    spawned++;
                }
            }
            if (spawned >= waveQuota && samsas.isEmpty() && !dead) {
                waveActive = false;
                waveT = 0;
                runCoins = addSat(runCoins, 25 + wave * 6);
                if (gameMode == 0) spawnMerchant();
                if (gameMode == 2 && wave >= RUN_WAVES) runWon = true;
                if (gameMode == 3 && wave >= chapterWaves()) runWon = true;
                if (listener != null) listener.onWaveCleared(wave);
            }
        } else {
            waveT += dt;
            if (waveT > breakLen() && !runWon) {
                waveT = 0;
                wave++;
                sfx("wave");
                if (gameMode != 2) setMap((wave - 1) % 7);
                if (merchant != null && merchant.used) merchant = null;
                waveQuota = gameMode == 1 ? (8 + wave * 3)
                        : gameMode == 2 ? Math.round((6 + wave * 2) * runQuotaMul)
                        : gameMode == 3 ? (chapter == 1 ? 5 + wave * 2 : 7 + wave * 2)
                        : (wave % 5 == 0) ? (2 + wave / 2) : (5 + wave * 2);
                spawned = 0;
                waveActive = true;
                if (gameMode == 3) {
                    if (wave == chapterWaves()) spawnBoss();
                } else if (wave % 10 == 0) spawnMegaBoss();
                else if (wave % 5 == 0) spawnBoss();
                if (listener != null) listener.onWave(wave);
            }
        }

        // самсы бегут к игроку
        for (int i = samsas.size() - 1; i >= 0; i--) {
            Samsa sm = samsas.get(i);
            if (sm.burnT > 0) { sm.burnT -= dt; sm.hp -= sm.burnDps * dt; if (sm.hp <= 0) { killSamsa(i, sm); continue; } }
            if (sm.poisonT > 0) { sm.poisonT -= dt; sm.hp -= sm.poisonDps * dt; if (sm.hp <= 0) { killSamsa(i, sm); continue; } }
            if (sm.slowT > 0) sm.slowT -= dt;
            if (sm.bossKind == 2 && sm.healT > 0) {
                sm.healT -= dt;
                if (sm.healT <= 0) {
                    sm.healT = 6.5f;
                    for (Samsa ally : samsas) {
                        float adx = ally.x - sm.x, adz = ally.z - sm.z;
                        if (adx * adx + adz * adz < 64f) {
                            ally.hp = Math.min(ally.hpMax, ally.hp + ally.hpMax * 0.06f);
                        }
                    }
                    burst(sm.x, 1.2f, sm.z, 14, 1f, 0.88f, 0.55f);
                }
            }
            if (sm.bossKind >= 1 && sm.summonT > 0) {
                sm.summonT -= dt;
                if (sm.summonT <= 0) {
                    sm.summonT = sm.bossKind == 2 ? 8.5f : 7.5f;
                    for (int mk = 0; mk < (sm.bossKind == 2 ? 1 : 2); mk++) {
                        Samsa m = new Samsa();
                        double ma = rnd.nextDouble() * Math.PI * 2;
                        m.x = sm.x + (float) Math.cos(ma) * 2.6f;
                        m.z = sm.z + (float) Math.sin(ma) * 2.6f;
                        float mrr = (float) Math.sqrt(m.x * m.x + m.z * m.z);
                        if (mrr > ARENA_R - 1.2f) { m.x *= (ARENA_R - 1.2f) / mrr; m.z *= (ARENA_R - 1.2f) / mrr; }
                        m.type = 1;
                        m.hp = m.hpMax = 26 * diffHpMult * (1 + wave * 0.12f);
                        m.speed = 5.2f;
                        m.rad = 0.62f;
                        m.rot = rnd.nextFloat() * 6.28f;
                        m.atkCd = 0;
                        samsas.add(m);
                    }
                    sfx("spawn");
                }
            }
            if (sm.shockT > 0) {
                sm.shockT -= dt;
                sm.flash = Math.max(sm.flash, 0.5f);
                continue; // оглушён — стоит на месте
            }
            float dx = px - sm.x, dz = pz - sm.z;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            sm.hop += dt * (2.6f + sm.speed * 0.5f);
            float face = (float) Math.atan2(px - sm.x, pz - sm.z);
            float fa = face - sm.rot;
            while (fa > Math.PI) fa -= 2 * Math.PI;
            while (fa < -Math.PI) fa += 2 * Math.PI;
            sm.rot += fa * Math.min(1, dt * 6);
            for (Obst o : obsts) {
                float orad = Math.max(o.sx, o.sz) * 0.72f + sm.rad * 0.8f;
                float odx = sm.x - o.x, odz = sm.z - o.z;
                float odd = (float) Math.sqrt(odx * odx + odz * odz);
                if (odd < orad && odd > 0.001f) {
                    sm.x = o.x + odx / odd * orad;
                    sm.z = o.z + odz / odd * orad;
                }
            }
            if (sm.flash > 0) sm.flash -= dt * 4;
            float hopBoost = Math.max(0.15f, (float) Math.sin(sm.hop) * 0.5f + 0.7f);
            if (dist > sm.rad + 1.05f) {
                float mvx = dx / dist, mvz = dz / dist;
                // обход препятствий: скольжение вдоль края, чтобы не застревать
                for (Obst o : obsts) {
                    float orad2 = Math.max(o.sx, o.sz) * 0.72f + sm.rad * 0.8f + 1.1f;
                    float odx = sm.x - o.x, odz = sm.z - o.z;
                    float odd = (float) Math.sqrt(odx * odx + odz * odz);
                    if (odd < orad2 && odd > 0.001f) {
                        float txv = -odz / odd, tzv = odx / odd;
                        float dot = txv * mvx + tzv * mvz;
                        if (dot < 0) { txv = -txv; tzv = -tzv; }
                        mvx = mvx * 0.5f + txv * 0.8f;
                        mvz = mvz * 0.5f + tzv * 0.8f;
                    }
                }
                float ml2 = (float) Math.sqrt(mvx * mvx + mvz * mvz);
                if (ml2 > 0.001f) { mvx /= ml2; mvz /= ml2; }
                float slowMul = sm.slowT > 0 ? 0.58f : 1f;
                sm.x += mvx * sm.speed * slowMul * hopBoost * dt;
                sm.z += mvz * sm.speed * slowMul * hopBoost * dt;
            }
            // расталкивание самс, чтобы не слипались
            for (Samsa other : samsas) {
                if (other == sm) continue;
                float sdx = sm.x - other.x, sdz = sm.z - other.z;
                float sd2 = sdx * sdx + sdz * sdz;
                float minD = (sm.rad + other.rad) * 0.92f;
                if (sd2 < minD * minD && sd2 > 0.0001f) {
                    float sd = (float) Math.sqrt(sd2);
                    float push = (minD - sd) * 0.5f;
                    sm.x += sdx / sd * push;
                    sm.z += sdz / sd * push;
                }
            }
            sm.atkCd -= dt;
            if (sm.atkAnim > 0) sm.atkAnim -= dt * 3.2f;
            // ближний бой: замах, удар только вблизи
            if (sm.atkT > 0) {
                sm.atkT -= dt;
                if (sm.atkT <= 0) {
                    sm.atkAnim = 1;
                    float ddx = px - sm.x, ddz = pz - sm.z;
                    float dd2 = (float) Math.sqrt(ddx * ddx + ddz * ddz);
                    if (dd2 < sm.rad + 1.5f) {
                        float dmgIn = Math.max(0f, (7 + wave * 0.75f) * (1 - armor));
                        hp -= dmgIn * runDmgIn;
                        if (dmgIn > 0) sfx("hurt");
                        shake = 0.55f;
                        burst((px + sm.x) / 2, 1.25f, (pz + sm.z) / 2, 7, 1f, 0.55f, 0.25f);
                        if (listener != null) {
                            listener.onHurt();
                            listener.onSound("hurt");
                        }
                        if (hp <= 0) {
                            if (revive > 0) {
                                revive--;
                                hp = hpMax * 0.3f;
                                shake = 1.1f;
                                burst(px, 1.2f, pz, 26, 1f, 0.85f, 0.35f);
                                if (listener != null) listener.onSound("level");
                            } else {
                                if (demo) {
                                    hp = hpMax;
                                } else {
                                    hp = 0;
                                    sfx("death");
        dead = true;
                                    running = false;
                                    if (listener != null) listener.onDeath();
                                    return;
                                }
                            }
                        }
                    }
                }
            } else if (dist < sm.rad + 1.15f && sm.atkCd <= 0) {
                sm.atkT = 0.36f;
                sm.atkCd = 1.25f;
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
                int teamMul = 100;
                for (Ally pp : allies) {
                    float ddx = pp.x - px, ddz = pp.z - pz;
                    if (ddx * ddx + ddz * ddz < 49f) { teamMul = 120; break; }
                }
                runCoins = addSat(runCoins, Math.round(cn.value * teamMul / 100f * coinMul * runCoinMul * diffCoinMult * eventCoinMult));
                if (listener != null) listener.onSound("coin");
            }
        }

        // пули
        for (int i = bullets.size() - 1; i >= 0; i--) {
            Bullet b = bullets.get(i);
            if (b.homing > 0) {
                Samsa nearS = null;
                float nd = 36f;
                for (Samsa sm : samsas) {
                    float hx = sm.x - b.x, hz = sm.z - b.z;
                    float hd = hx * hx + hz * hz;
                    if (hd < nd) { nd = hd; nearS = sm; }
                }
                if (nearS != null) {
                    float hx = nearS.x - b.x, hz = nearS.z - b.z;
                    float hl = (float) Math.sqrt(hx * hx + hz * hz) + 0.001f;
                    b.vx += hx / hl * b.homing * 26f * dt;
                    b.vz += hz / hl * b.homing * 26f * dt;
                }
            }
            b.x += b.vx * dt;
            b.z += b.vz * dt;
            b.life -= dt;
            if (b.life <= 0) {
                bullets.remove(i);
                continue;
            }
            Samsa hit = null;
            for (Samsa sm : samsas) {
                float dx = sm.x - b.x, dz = sm.z - b.z;
                float rr = sm.rad * 1.15f + b.size;
                if (dx * dx + dz * dz < rr * rr) {
                    hit = sm;
                    break;
                }
            }
            if (hit != null) {
                hitSamsa(hit, b);
                if (b.pierce > 0) {
                    b.pierce--;
                    b.dmg *= 0.85f;
                } else {
                    bullets.remove(i);
                }
            }
        }

        // цифры урона
        for (int i = dmgNums.size() - 1; i >= 0; i--) {
            DmgNum dn = dmgNums.get(i);
            dn.life -= dt;
            dn.y += dt * 1.35f;
            if (dn.life <= 0) dmgNums.remove(i);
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
        if (!dead && hp <= 0) {
            if (revive > 0) { revive--; hp = hpMax; }
            else { hp = 0; dead = true; if (listener != null) listener.onDeath(); }
        }
    }

    public synchronized void fire() {
        float[] st = weaponStats(weapon);
        fireT = 1f / (st[1] * rateMul);
        viewKick = 1;
        muzzleT = 1;
        shake = Math.max(shake, weapon.equals("dough") ? 0.35f : 0.12f);
        if (listener != null) listener.onSound(weapon.equals("minigun") ? "shoot" : weapon.equals("dough") ? "boom" : "shoot");

        // пули летят туда, куда смотрит оружие
        float ang = aimAngle;

        float speed = 27f * shotSpd, size = 0.16f * bulletSize;
        float br = 1f, bg = 0.92f, bb = 0.55f;
        if (weapon.equals("spoon")) { speed = 20f; size = 0.26f; br = 0.45f; bg = 0.85f; bb = 1f; }
        else if (weapon.equals("samsagun")) { speed = 17f; size = 0.32f; br = 1f; bg = 0.72f; bb = 0.3f; }
        else if (weapon.equals("dough")) { speed = 15f; size = 0.4f; br = 0.97f; bg = 0.88f; bb = 0.62f; }
        else if (weapon.equals("minigun")) { speed = 33f; size = 0.12f; br = 1f; bg = 0.95f; bb = 0.72f; }

        int pellets = 1; // всегда одна пуля
        for (int pI = 0; pI < pellets; pI++) {
            float a = ang + (rnd.nextFloat() * 2 - 1) * 0.02f;
            Bullet b = new Bullet();
            b.x = px + (float) Math.sin(ang) * 1.05f;
            b.y = 1.15f;
            b.z = pz + (float) Math.cos(ang) * 1.05f;
            b.vx = (float) Math.sin(a) * speed;
            b.vz = (float) Math.cos(a) * speed;
            boolean isCrit = rnd.nextFloat() < crit;
            b.dmg = st[0] * Math.max(1, st[2]) * 0.9f * dmgMul * runDmgOut * (isCrit ? critMul : 1);
            b.crit = isCrit;
            b.life = 2.2f;
            b.size = size;
            b.aoe = st[4];
            b.r = br; b.g = bg; b.b = bb;
            b.pierce = pierce + (runRicho ? 1 : 0);
            b.homing = homing;
            if (runBombs) b.aoe = Math.max(b.aoe, 1.1f);
            b.elem = element;
            if (element == 1) { b.r = b.r * 0.3f + 1f * 0.7f; b.g = b.g * 0.3f + 0.45f * 0.7f; b.b = b.b * 0.3f + 0.15f * 0.7f; }
            else if (element == 2) { b.r = b.r * 0.3f + 0.35f * 0.7f; b.g = b.g * 0.3f + 0.8f * 0.7f; b.b = b.b * 0.3f + 1f * 0.7f; }
            else if (element == 3) { b.r = b.r * 0.3f + 0.4f * 0.7f; b.g = b.g * 0.3f + 1f * 0.7f; b.b = b.b * 0.3f + 0.25f * 0.7f; }
            else if (element == 4) { b.r = b.r * 0.3f + 1f * 0.7f; b.g = b.g * 0.3f + 0.95f * 0.7f; b.b = b.b * 0.3f + 0.35f * 0.7f; }
            bullets.add(b);
        }
    }

    void hitSamsa(Samsa best, Bullet b) {
        best.hp -= b.dmg;
        best.flash = 1;
        applyStatus(best, b);
        DmgNum dn = new DmgNum();
        dn.x = best.x + (rnd.nextFloat() * 0.5f - 0.25f);
        dn.y = best.rad * 2f + 1f;
        dn.z = best.z;
        dn.val = b.dmg;
        dn.life = 0.85f;
        dn.crit = b.crit;
        dmgNums.add(dn);
        burst(b.x, 1.2f, b.z, b.crit ? 10 : 6, 1f, 0.85f, 0.4f);
        if (lifesteal > 0) hp = Math.min(hpMax, hp + lifesteal * b.dmg);
        if (b.aoe > 0) {
            burst(b.x, 1.2f, b.z, 18, 0.95f, 0.7f, 0.3f);
            for (int j = samsas.size() - 1; j >= 0; j--) {
                Samsa sm2 = samsas.get(j);
                if (sm2 == best) continue;
                float ddx = sm2.x - b.x, ddz = sm2.z - b.z;
                if (ddx * ddx + ddz * ddz < b.aoe * b.aoe) {
                    sm2.hp -= b.dmg * 0.55f;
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

    void applyStatus(Samsa s, Bullet b) {
        int e = b.elem;
        if (e == 0) return;
        float k = 1 + 0.35f * Math.max(0, elemLvl - 1);
        if (e == 1) {
            s.burnT = 2.2f;
            s.burnDps = Math.max(s.burnDps, b.dmg * 0.22f * k);
            burst(b.x, 1.2f, b.z, 5, 1f, 0.5f, 0.15f);
        } else if (e == 2) {
            s.slowT = 1.9f;
            burst(b.x, 1.2f, b.z, 5, 0.4f, 0.8f, 1f);
        } else if (e == 3) {
            s.poisonT = 3f;
            s.poisonDps = Math.max(s.poisonDps, b.dmg * 0.2f * k);
            burst(b.x, 1.2f, b.z, 5, 0.45f, 1f, 0.3f);
        } else if (e == 4) {
            s.shockT = 0.32f;
            burst(b.x, 1.2f, b.z, 5, 1f, 0.95f, 0.4f);
        }
    }

    void spawnMegaBoss() {
        spawnBoss();
        if (!samsas.isEmpty()) {
            Samsa sm = samsas.get(samsas.size() - 1);
            sm.hp *= 3f; sm.hpMax *= 3f; sm.rad *= 1.45f; sm.speed *= 0.82f;
            sm.type = 5;
        }
    }

    void killSamsa(int idx, Samsa sm) {
        sfx("kill");
        samsas.remove(idx);
        kills++;
        if (sm.bossKind == 1) {
            runCoins = addSat(runCoins, 150);
            burst(sm.x, 1.4f, sm.z, 46, 1f, 0.82f, 0.3f);
            if (listener != null) listener.onSound("level");
        }
        burst(sm.x, 0.8f, sm.z, 20, 0.93f, 0.62f, 0.25f);
        if (listener != null) listener.onSound(sm.type == 2 ? "boom" : "hit");
        Coin c = new Coin();
        c.x = sm.x;
        c.z = sm.z;
        c.y = 1f;
        c.vy = 3.2f;
        c.value = sm.type == 5 ? 300 : sm.type == 3 ? 50 : sm.type == 4 ? 120 : sm.type == 2 ? 16 : 8;
        coins.add(c);
        gainXp(sm.type == 5 ? 150 : sm.type == 4 ? 60 : sm.type == 2 ? 24 : 10);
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

    public String saveState() {
        try {
            return "px=" + px + ";pz=" + pz + ";hp=" + hp + ";hpMax=" + hpMax
                    + ";speed=" + speed + ";dmgMul=" + dmgMul + ";rateMul=" + rateMul
                    + ";elem=" + element + ";elemLvl=" + elemLvl + ";cls=" + classId
                    + ";crit=" + crit + ";critMul=" + critMul + ";lifesteal=" + lifesteal
                    + ";magnet=" + magnet + ";hpRegen=" + hpRegen + ";armor=" + armor
                    + ";coinMul=" + coinMul + ";xpMul=" + xpMul + ";revive=" + revive
                    + ";level=" + level + ";xp=" + xp + ";xpNeed=" + xpNeed
                    + ";kills=" + kills + ";wave=" + wave + ";waveQuota=" + waveQuota
                    + ";spawned=" + spawned + ";runCoins=" + runCoins
                    + ";mapId=" + mapId + ";weapon=" + weapon + ";wskin=" + wskin
                    + ";pierce=" + pierce + ";homing=" + homing + ";shotSpd=" + shotSpd
                    + ";bulletSize=" + bulletSize + ";shockR=" + shockR
                    + ";shockDmg=" + shockDmg + ";shockCdMax=" + shockCdMax;
        } catch (Exception e) { return ""; }
    }

    public void loadState(String s) {
        try {
            java.util.Map<String, String> kv = new java.util.HashMap<>();
            for (String part : s.split(";")) {
                String[] p2 = part.split("=", 2);
                if (p2.length == 2) kv.put(p2[0], p2[1]);
            }
            element = kv.containsKey("elem") ? Integer.parseInt(kv.get("elem")) : 0;
            elemLvl = kv.containsKey("elemLvl") ? Integer.parseInt(kv.get("elemLvl")) : 0;
            classId = kv.containsKey("cls") ? Integer.parseInt(kv.get("cls")) : 0;
            px = Float.parseFloat(kv.get("px"));
            pz = Float.parseFloat(kv.get("pz"));
            hp = Float.parseFloat(kv.get("hp"));
            hpMax = Float.parseFloat(kv.get("hpMax"));
            speed = Float.parseFloat(kv.get("speed"));
            dmgMul = Float.parseFloat(kv.get("dmgMul"));
            rateMul = Float.parseFloat(kv.get("rateMul"));
            crit = Float.parseFloat(kv.get("crit"));
            critMul = Float.parseFloat(kv.get("critMul"));
            lifesteal = Float.parseFloat(kv.get("lifesteal"));
            magnet = Float.parseFloat(kv.get("magnet"));
            hpRegen = Float.parseFloat(kv.get("hpRegen"));
            armor = Float.parseFloat(kv.get("armor"));
            coinMul = Float.parseFloat(kv.get("coinMul"));
            xpMul = Float.parseFloat(kv.get("xpMul"));
            revive = Integer.parseInt(kv.get("revive"));
            level = Integer.parseInt(kv.get("level"));
            xp = Integer.parseInt(kv.get("xp"));
            xpNeed = Integer.parseInt(kv.get("xpNeed"));
            kills = Integer.parseInt(kv.get("kills"));
            wave = Integer.parseInt(kv.get("wave"));
            waveQuota = Integer.parseInt(kv.get("waveQuota"));
            spawned = Integer.parseInt(kv.get("spawned"));
            runCoins = Integer.parseInt(kv.get("runCoins"));
            String mMap = kv.get("mapId");
            if (mMap != null) mapId = Integer.parseInt(mMap);
            String mWpn = kv.get("weapon");
            if (mWpn != null) weapon = mWpn;
            String mSkin = kv.get("wskin");
            if (mSkin != null) wskin = mSkin;
            String mPc = kv.get("pierce"); if (mPc != null) pierce = Integer.parseInt(mPc);
            String mHm = kv.get("homing"); if (mHm != null) homing = Float.parseFloat(mHm);
            String mSp = kv.get("shotSpd"); if (mSp != null) shotSpd = Float.parseFloat(mSp);
            String mBz = kv.get("bulletSize"); if (mBz != null) bulletSize = Float.parseFloat(mBz);
            String mSr = kv.get("shockR"); if (mSr != null) shockR = Float.parseFloat(mSr);
            String mSd = kv.get("shockDmg"); if (mSd != null) shockDmg = Float.parseFloat(mSd);
            String mSc = kv.get("shockCdMax"); if (mSc != null) shockCdMax = Float.parseFloat(mSc);
        } catch (Exception ignored) {}
    }

    static int addSat(int a, int b) {
        long r = (long) a + b;
        return r > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) r;
    }

    void gainXp(int v) {
        xp = addSat(xp, Math.round(v * xpMul * runXpMul));
        if (xp >= xpNeed && !dead) {
            xp -= xpNeed;
            level++;
            xpNeed = 12 + level * 6;
            if (listener != null) {
                paused = true;
                listener.onSound("level");
                listener.onLevelUp(offers());
            } else {
                List<Integer> off = offers();
                if (!off.isEmpty()) applyUpgrade(off.get(rnd.nextInt(off.size())));
            }
        }
    }

    public synchronized List<Integer> offers() {
        List<Integer> all = new ArrayList<>();
        for (int i = 0; i <= 33; i++) all.add(i);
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
            case 10: return "Броня теста";
            case 11: return "Смертельный крит";
            case 12: return "Тяжёлые снаряды";
            case 13: return "Быстрый шок";
            case 14: return "Пиратский флаг";
            case 15: return "Жажда знаний";
            case 16: return "Второе дыхание";
            case 17: return "Мастер выживания";
            case 18: return "Пробивающие пули";
            case 19: return "Самонаведение";
            case 20: return "Мощные снаряды";
            case 21: return "Скоростные пули";
            case 22: return "Точность";
            case 23: return "Живучесть";
            case 24: return "Учёный";
            case 25: return "Феникс";
            case 26: return "Золотая лихорадка";
            case 27: return "Шок-мастер";
            case 28: return "Огненные пули";
            case 29: return "Ледяные пули";
            case 30: return "Ядовитые пули";
            case 31: return "Разрядные пули";
            case 32: return "Друг-самса";
            case 33: return "Ярость питомца";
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
            case 10: return "Входящий урон -8%";
            case 11: return "Сила крита +0.45 и шанс +3%";
            case 12: return "Урон +15% и сила крита +0.25";
            case 13: return "Шок: откат -25%, радиус +10%";
            case 14: return "Монеты +15%";
            case 15: return "Опыт +20%";
            case 16: return "Одно воскрешение за бой (+30% HP)";
            case 17: return "Здоровье +12% и регенерация +0.3";
            case 18: return "Пуля пробивает ещё одного врага";
            case 19: return "Пули слегка наводятся на врагов";
            case 20: return "Пули крупнее на 35% и урон +8%";
            case 21: return "Скорость пуль +25%";
            case 22: return "Шанс крита +5% и сила крита +0.2";
            case 23: return "Здоровье +15% и броня +4%";
            case 24: return "Опыт +25% и магнит +1";
            case 25: return "Воскрешение +1 и здоровье +20%";
            case 26: return "Монеты +25%";
            case 27: return "Шок-волна: радиус +20%, откат -20%";
            case 28: return "Поджигает врагов — урон со временем (прокачивается повторно)";
            case 29: return "Замедляет врагов (прокачивается повторно)";
            case 30: return "Отравляет врагов — сильный урон со временем (прокачивается повторно)";
            case 31: return "Оглушает врагов разрядом (прокачивается повторно)";
            case 32: return "Питомец бьёт на 60% сильнее (прокачивается повторно)";
            case 33: return "Питомец стреляет быстрее (прокачивается повторно)";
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
            case 10: armor = Math.min(0.45f, armor + 0.08f); break;
            case 11: critMul += 0.45f; crit += 0.03f; break;
            case 12: dmgMul *= 1.15f; critMul += 0.25f; break;
            case 13: shockCdMax *= 0.75f; shockR *= 1.1f; break;
            case 14: coinMul *= 1.15f; break;
            case 15: xpMul *= 1.2f; break;
            case 16: revive++; break;
            case 17: hpMax *= 1.12f; hpRegen += 0.3f; break;
            case 18: pierce += 1; break;
            case 19: homing += 0.5f; break;
            case 20: bulletSize *= 1.35f; dmgMul *= 1.08f; break;
            case 21: shotSpd *= 1.25f; break;
            case 22: crit += 0.05f; critMul += 0.2f; break;
            case 23: hpMax *= 1.15f; armor = Math.min(0.45f, armor + 0.04f); break;
            case 24: xpMul *= 1.25f; magnet += 1f; break;
            case 25: revive++; hpMax *= 1.2f; break;
            case 26: coinMul *= 1.25f; break;
            case 27: shockR *= 1.2f; shockCdMax *= 0.8f; break;
            case 28: if (element != 1) { element = 1; elemLvl = 1; } else elemLvl++; break;
            case 29: if (element != 2) { element = 2; elemLvl = 1; } else elemLvl++; break;
            case 30: if (element != 3) { element = 3; elemLvl = 1; } else elemLvl++; break;
            case 31: if (element != 4) { element = 4; elemLvl = 1; } else elemLvl++; break;
            case 32: petLvl++; break;
            case 33: petRateMax = Math.max(0.5f, petRateMax * 0.85f); break;
        }
        paused = false;
    }

    void spawn() {
        Samsa sm = new Samsa();
        double a = rnd.nextDouble() * Math.PI * 2;
        // спавн внутри арены, чтобы не выходить из стен
        float r = 7.5f + rnd.nextFloat() * 5f;
        float sx2 = px + (float) Math.cos(a) * r;
        float sz2 = pz + (float) Math.sin(a) * r;
        float rr = (float) Math.sqrt(sx2 * sx2 + sz2 * sz2);
        if (rr > ARENA_R - 1.2f) { sx2 *= (ARENA_R - 1.2f) / rr; sz2 *= (ARENA_R - 1.2f) / rr; }
        sm.x = sx2;
        sm.z = sz2;
        float diff = 1.15f + wave * 0.42f;
        float roll = rnd.nextFloat();
        sm.type = 0;
        if (wave >= 3 && roll < 0.2f) sm.type = 1;
        if (wave >= 5 && roll > 0.82f) sm.type = 2;
        if (wave >= 2 && roll > 0.945f && roll <= 0.978f) sm.type = 3;
        if (wave >= 4 && roll > 0.978f && roll <= 0.991f) sm.type = 4;
        if (wave >= 6 && roll > 0.991f) sm.type = 5;
        switch (sm.type) {
            case 1: sm.hp = 24 * diff; sm.speed = 4.88f; sm.rad = 0.68f; break;
            case 2: sm.hp = 82 * diff; sm.speed = 2.31f; sm.rad = 1.24f; break;
            case 3: sm.hp = 38 * diff; sm.speed = 3.41f; sm.rad = 0.9f; break;
            case 4: sm.hp = 58 * diff; sm.speed = 3.85f; sm.rad = 0.85f; break;
            case 5: sm.hp = 125 * diff; sm.speed = 2.05f; sm.rad = 1.42f; break;
            default: sm.hp = 36 * diff; sm.speed = 2.96f; sm.rad = 0.93f;
        }
        sm.hp *= runEnemyHp * diffHpMult;
        sm.speed *= runEnemySpd;
        sm.hpMax = sm.hp;
        sm.rot = rnd.nextFloat() * 6.28f;
        sm.atkCd = 0;
        samsas.add(sm);
    }

    void buildObsts(int map) {
        // в обычных режимах арены чистые; в забеге — процедурная рассадка по сиду
        obsts.clear();
        if (gameMode == 2) {
            java.util.Random rr = new java.util.Random(runSeed);
            int n = 8 + rr.nextInt(6);
            for (int i = 0; i < n; i++) {
                Obst o = new Obst();
                double a = rr.nextDouble() * Math.PI * 2;
                double r = 4.2 + rr.nextDouble() * (ARENA_R - 8);
                o.x = (float) (Math.cos(a) * r);
                o.z = (float) (Math.sin(a) * r);
                o.shape = rr.nextBoolean() ? 0 : 1;
                if (o.shape == 0) {
                    o.sx = 1.1f + rr.nextFloat() * 1.3f;
                    o.sy = 1.0f + rr.nextFloat() * 1.2f;
                    o.sz = 1.1f + rr.nextFloat() * 1.3f;
                } else {
                    o.sx = o.sz = 0.8f + rr.nextFloat() * 0.7f;
                    o.sy = 2.2f + rr.nextFloat() * 2.4f;
                }
                obsts.add(o);
            }
        }
    }

    void setMap(int m) {
        mapId = m;
        buildObsts(m);
    }

    void spawnBoss() {
        int kind;
        if (gameMode == 3) kind = chapter == 1 ? 1 : 2;
        else if (wave % 20 == 15) kind = 2;
        else if (wave % 10 == 5) kind = 1;
        else kind = 0;
        spawnBoss(kind);
    }

    void spawnBoss(int kind) {
        Samsa sm = new Samsa();
        sm.x = 0;
        sm.z = -(ARENA_R - 2.5f);
        sm.type = 4;
        sm.boss = true;
        sm.hp = 420 * (1 + wave * 0.25f) * diffHpMult;
        sm.speed = 1.89f;
        sm.rad = 1.9f;
        sm.bossKind = kind;
        if (kind == 1) {
            // КРУАСАН-ТИРАН: золотой гигант, зовёт подмогу
            sm.hp *= 1.4f;
            sm.speed = 1.62f;
            sm.rad = 2.35f;
            sm.summonT = 6.5f;
        } else if (kind == 2) {
            // ХАЧАПУРИ-ХОЗЯИН: сырный властелин, лечит прислужников
            sm.hp *= 1.55f;
            sm.speed = 1.5f;
            sm.rad = 2.5f;
            sm.summonT = 8f;
            sm.healT = 5.5f;
        }
        sm.hpMax = sm.hp;
        sm.rot = 0;
        samsas.add(sm);
    }

    public static class Merchant {
        public float x, z, hop;
        public int seed;
        public boolean used = false;
    }

    public Merchant merchant;

    void spawnMerchant() {
        if (merchant != null && !merchant.used) return;
        Merchant m = new Merchant();
        m.seed = rnd.nextInt(999999);
        float a = rnd.nextFloat() * 6.28f;
        m.x = px + (float) Math.cos(a) * 5.2f;
        m.z = pz + (float) Math.sin(a) * 5.2f;
        float rr = (float) Math.sqrt(m.x * m.x + m.z * m.z);
        if (rr > ARENA_R - 2.4f) {
            m.x *= (ARENA_R - 2.4f) / rr;
            m.z *= (ARENA_R - 2.4f) / rr;
        }
        m.hop = 0;
        merchant = m;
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
