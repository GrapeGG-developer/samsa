package lol.purple.samsa;

import android.opengl.GLES30;
import android.opengl.GLSurfaceView;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class Renderer implements GLSurfaceView.Renderer {
    static volatile boolean land = true;

    public Game game;

    int progLit, progSky, progPoint, progVig, progTex, progDigit;
    static int progCurrent;

    int vaoCube, vaoDisc, vaoSamsa, vaoSphere, vaoCyl, vaoTube, vaoQuad, vaoDigit;
    int vaoTorus, torusN;
    int cubeN, discN, samsaN, sphereN, cylN, tubeN;
    int pointVao, pointVbo;
    FloatBuffer pointData;
    static final int MAX_PARTS = 900;

    static android.content.res.AssetManager assets;
    int texWhite, texFloor, texWall, texSky, texSamsa, texCosmos, texSand;
    int texTiles, texStone, texStoneWall;
    int texMetal, texGold, texNeon, texIce, texFire;
    int texDigits;

    float[] proj = new float[16];
    float[] view = new float[16];
    float camX = 0, camZ = 0;

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig cfg) {
        GLES30.glClearColor(0.09f, 0.07f, 0.12f, 1f);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDisable(GLES30.GL_CULL_FACE);
        progLit = compile(V_LIT, F_LIT);
        progSky = compile(V_SKY, F_SKY);
        progPoint = compile(V_POINT, F_POINT);
        progVig = compile(V_SKY, F_VIG);
        progTex = compile(V_LIT, F_TEX);
        progDigit = compile(V_LIT, F_DIGIT);

        float[] c = cubeVerts();
        vaoCube = buildMesh(c);
        cubeN = c.length / 9;
        float[] d = discVerts(128);
        vaoDisc = buildMesh(d);
        discN = d.length / 9;
        float[] s = samsaVerts();
        vaoSamsa = buildMesh(s);
        samsaN = s.length / 9;
        float[] sp = sphereVerts(20, 28);
        vaoSphere = buildMesh(sp);
        sphereN = sp.length / 9;
        float[] tb = tubeVerts(28);
        vaoTube = buildMesh(tb);
        tubeN = tb.length / 9;
        float[] cy = cylVerts(28);
        vaoCyl = buildMesh(cy);
        cylN = cy.length / 9;
        vaoQuad = buildMesh(quadVerts());
        vaoDigit = buildMesh(digitQuadVerts());
        float[] tor = torusVerts(14, 8, 0.5f, 0.22f);
        vaoTorus = buildMesh(tor);
        torusN = tor.length / 9;
        mageParts = loadSam("mage");
        samsaParts = loadSam("samsa");

        pointData = ByteBuffer.allocateDirect(MAX_PARTS * 7 * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        int[] vb = new int[1];
        GLES30.glGenBuffers(1, vb, 0);
        pointVbo = vb[0];
        int[] va = new int[1];
        GLES30.glGenVertexArrays(1, va, 0);
        pointVao = va[0];
        GLES30.glBindVertexArray(pointVao);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, pointVbo);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, MAX_PARTS * 7 * 4, null, GLES30.GL_DYNAMIC_DRAW);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 28, 0);
        GLES30.glEnableVertexAttribArray(1);
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 28, 12);
        GLES30.glEnableVertexAttribArray(2);
        GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, 28, 24);
        GLES30.glBindVertexArray(0);

        android.graphics.Bitmap wb = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888);
        wb.setPixel(0, 0, 0xFFFFFFFF);
        texWhite = makeTex(wb, false);
        wb.recycle();
        texFloor = loadTex("floor.png", true);
        texWall = loadTex("wall.png", true);
        texSky = loadTex("sky.png", false);
        texSamsa = loadTex("samsa.png", true);
        texLabel = loadTex("ui/label_merchant.png", false);
        texTiles = loadTex("tiles.png", true);
        texStone = loadTex("stone_floor.png", true);
        texCosmos = loadTex("floor_cosmos.png", true);
        texSand = loadTex("floor_sand.png", true);
        texStoneWall = loadTex("stone_wall.png", true);
        texMetal = loadTex("metal.png", true);
        texGold = loadTex("gold.png", true);
        texNeon = loadTex("neon.png", true);
        texIce = loadTex("ice.png", true);
        texFire = loadTex("fire.png", true);
        texDigits = makeDigitsAtlas();
    }

    int makeDigitsAtlas() {
        int W = 528, H = 48;
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(W, H, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(bmp);
        android.graphics.Paint pt = new android.graphics.Paint();
        pt.setColor(0xFFFFFFFF);
        pt.setTextSize(40);
        pt.setFakeBoldText(true);
        pt.setAntiAlias(true);
        pt.setTextAlign(android.graphics.Paint.Align.CENTER);
        pt.setShadowLayer(6, 0, 0, 0xFFFFFFFF);
        for (int i = 0; i <= 10; i++) {
            String ch = i == 10 ? "!" : String.valueOf(i);
            cv.drawText(ch, i * 48f + 24f, 38f, pt);
        }
        int id = makeTex(bmp, false);
        bmp.recycle();
        return id;
    }

    int makeTex(android.graphics.Bitmap bmp, boolean repeat) {
        int[] id = new int[1];
        GLES30.glGenTextures(1, id, 0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0]);
        android.opengl.GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0);
        int wrap = repeat ? GLES30.GL_MIRRORED_REPEAT : GLES30.GL_CLAMP_TO_EDGE;
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR);
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D);
        return id[0];
    }

    int loadTex(String name, boolean repeat) {
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inSampleSize = 2;
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeStream(
                    assets.open("textures/" + name), null, o);
            if (bmp == null) return texWhite;
            int id = makeTex(bmp, repeat);
            bmp.recycle();
            return id;
        } catch (Exception e) {
            return texWhite;
        }
    }

    int skinTex() {
        String s = game == null ? "classic" : game.wskin;
        if (s.equals("gold")) return texGold;
        if (s.equals("neon")) return texNeon;
        if (s.equals("ice")) return texIce;
        if (s.equals("fire")) return texFire;
        return texMetal;
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        GLES30.glViewport(0, 0, w, h);
        land = w > h;
        perspective(proj, land ? 63f : 58f, (float) w / Math.max(1, h), 0.5f, 140f);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        frameCount++;
        if (game != null) {
            long nowNs = System.nanoTime();
            float dt = lastFrameNs == 0 ? 0.016f : (nowNs - lastFrameNs) / 1000000000f;
            lastFrameNs = nowNs;
            if (dt > 0.05f) dt = 0.05f;
            if (dt < 0.004f) dt = 0.004f;
            game.update(dt);
            // камера плавно отстаёт от игрока — кинематографичный эффект
            float cf = 1f - (float) Math.exp(-dt * 3.4f);
            camX += (game.px - camX) * cf;
            camZ += (game.pz - camZ) * cf;
        }
        float shake = game != null ? game.shake : 0;
        float ex = camX + (float) Math.sin(System.currentTimeMillis() * 0.05) * shake * 0.3f;
        float ey = land ? 28f : 24.5f;
        float ez = camZ + (land ? 13.2f : 8.8f) + (float) Math.cos(System.currentTimeMillis() * 0.043) * shake * 0.3f;
        lookAt(view, ex, ey, ez, camX, 0, camZ - 1.2f, 0, 1, 0);

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
        drawSky();

        float[] vp = multiply(proj, view);
        setLit(vp);
        drawMap(vp, ex, ey, ez);
        if (game != null) {
            drawWorld(vp, ex, ey, ez);
            drawPlayer(vp, ex, ey, ez);
        }
        drawParticles(vp);
        if (game != null) drawDmgNums(vp, ex, ey, ez);
        drawVignette();
    }

    void setLit(float[] vp) {
        GLES30.glUseProgram(progLit);
        progCurrent = progLit;
    }

    // ---------- карта: пол, стена, препятствия ----------

    void drawMap(float[] vp, float ex, float ey, float ez) {
        int floorTex, wallTex;
        float fr = 1, fg = 1, fb = 1;
        if (game != null && game.mapId == 1) {
            floorTex = texStone;
            wallTex = texStoneWall;
            fr = 0.88f; fg = 0.92f; fb = 1.10f;
        } else if (game != null && game.mapId == 2) {
            floorTex = texFloor;
            wallTex = texWall;
            fr = 1.10f; fg = 0.99f; fb = 0.86f;
        } else if (game != null && game.mapId == 3) {
            floorTex = texCosmos;
            wallTex = texWall;
            fr = 0.72f; fg = 0.78f; fb = 1.45f;
        } else if (game != null && game.mapId == 4) {
            floorTex = texSand;
            wallTex = texWall;
            fr = 1.42f; fg = 1.12f; fb = 0.66f;
        } else if (game != null && game.mapId == 5) {
            floorTex = texTiles;
            wallTex = texWall;
            fr = 0.7f; fg = 1.2f; fb = 0.68f;
        } else if (game != null && game.mapId == 6) {
            floorTex = texSand;
            wallTex = texStoneWall;
            fr = 1.5f; fg = 0.6f; fb = 0.4f;
        } else {
            floorTex = texTiles;
            wallTex = texWall;
            fr = 1.16f; fg = 1.0f; fb = 0.86f;
        }
        fr *= mapTintR; fg *= mapTintG; fb *= mapTintB;
        // земля под ареной + горы + облака = нормальный 3D-фон
        float[] deepG = trs(0, -0.62f, 0, 0, 1);
        scale(deepG, 62f, 1f, 62f);
        drawMesh(vaoDisc, discN, vp, deepG, 0.12f, 0.1f, 0.2f, 0, 0, 0, ex, ey, ez);
        for (int mi = 0; mi < 14; mi++) {
            double a2 = mi * Math.PI / 7 + 0.22;
            float mx = (float) Math.cos(a2) * 33f, mz = (float) Math.sin(a2) * 33f;
            float mh = 5.2f + (mi % 3) * 2.8f;
            drawMesh(vaoSphere, sphereN, vp, compose(mx, mh * 0.3f - 1.35f, mz, 0, 0, 7.8f, mh, 7.8f),
                    0.17f + 0.12f * fr, 0.14f + 0.1f * fg, 0.3f + 0.16f * fb, 0f, 0, 0, ex, ey, ez);
        }
        for (int ci = 0; ci < 7; ci++) {
            double a3 = ci * Math.PI / 3.5 + 0.55;
            float cx2 = (float) Math.cos(a3) * 26f, cz2 = (float) Math.sin(a3) * 26f;
            drawMesh(vaoSphere, sphereN, vp, compose(cx2, 8.6f + (ci % 3) * 1.5f, cz2, 0, 0, 5.4f, 1.4f, 3.6f),
                    0.66f + 0.1f * fr, 0.62f + 0.1f * fg, 0.88f + 0.1f * fb, 0.2f, 0, 0, ex, ey, ez);
        }
        float[] floor = identity();
        scale(floor, 26f, 1, 26f);
        drawMeshTex(vaoDisc, discN, vp, floor, fr, fg, fb, 0, 0, 0.15f, floorTex, ex, ey, ez);

        float[] wall = trs(0, 1.7f, 0, 0, 1);
        scale(wall, 44.5f, 3.4f, 44.5f);
        drawMeshTex(vaoTube, tubeN, vp, wall, 0.92f * mapTintR, 0.9f * mapTintG, 1f * mapTintB, 0.18f, 1, 0.22f, wallTex, ex, ey, ez);

        if (game != null) {
            for (Game.Obst o : game.obsts) drawObstacle(vp, o, ex, ey, ez);
        }
    }

    // нормальные модели: столы с ножками и кастрюлей, ящики с досками, мраморные колонны
    void drawObstacle(float[] vp, Game.Obst o, float ex, float ey, float ez) {
        int map = game == null ? 0 : game.mapId;
        if (map == 2 || o.shape == 1) {
            // мраморная колонна
            float r = o.sx;
            drawMesh(vaoCyl, cylN, vp, compose(o.x, 0.09f, o.z, 0, 0, r * 3.4f, 0.18f, r * 3.4f), 0.86f, 0.84f, 0.92f, 0.12f, 0, 0, ex, ey, ez);
            drawMesh(vaoCyl, cylN, vp, compose(o.x, o.sy / 2, o.z, 0, 0, r * 2, o.sy, r * 2), 0.93f, 0.91f, 0.97f, 0.14f, 0, 0, ex, ey, ez);
            drawMesh(vaoCyl, cylN, vp, compose(o.x, o.sy * 0.33f, o.z, 0, 0, r * 2.25f, 0.07f, r * 2.25f), 0.8f, 0.78f, 0.88f, 0.1f, 0, 0, ex, ey, ez);
            drawMesh(vaoCyl, cylN, vp, compose(o.x, o.sy * 0.66f, o.z, 0, 0, r * 2.25f, 0.07f, r * 2.25f), 0.8f, 0.78f, 0.88f, 0.1f, 0, 0, ex, ey, ez);
            drawMesh(vaoCyl, cylN, vp, compose(o.x, o.sy + 0.08f, o.z, 0, 0, r * 3.2f, 0.2f, r * 3.2f), 0.86f, 0.84f, 0.92f, 0.12f, 0, 0, ex, ey, ez);
        } else if (map == 1) {
            // деревянный ящик с досками
            drawMesh(vaoCube, cubeN, vp, compose(o.x, o.sy / 2, o.z, 0, 0.3f, o.sx, o.sy, o.sz), 0.62f, 0.44f, 0.24f, 0.05f, 0, 0, ex, ey, ez);
            for (int cx = -1; cx <= 1; cx += 2) {
                for (int cz = -1; cz <= 1; cz += 2) {
                    drawMesh(vaoCube, cubeN, vp, compose(o.x + cx * (o.sx / 2 - 0.06f), o.sy / 2, o.z + cz * (o.sz / 2 - 0.06f), 0, 0.3f, 0.12f, o.sy + 0.03f, 0.12f), 0.4f, 0.26f, 0.13f, 0.04f, 0, 0, ex, ey, ez);
                }
            }
            drawMesh(vaoCube, cubeN, vp, compose(o.x, o.sy - 0.13f, o.z, 0, 0.3f, o.sx + 0.05f, 0.11f, o.sz + 0.05f), 0.45f, 0.29f, 0.14f, 0.05f, 0, 0, ex, ey, ez);
            drawMesh(vaoCube, cubeN, vp, compose(o.x, 0.13f, o.z, 0, 0.3f, o.sx + 0.05f, 0.11f, o.sz + 0.05f), 0.45f, 0.29f, 0.14f, 0.05f, 0, 0, ex, ey, ez);
        } else {
            // кухонный стол с ножками и кастрюлей
            drawMesh(vaoCube, cubeN, vp, compose(o.x, o.sy - 0.07f, o.z, 0, 0.25f, o.sx, 0.15f, o.sz), 0.76f, 0.55f, 0.32f, 0.08f, 0, 0, ex, ey, ez);
            for (int cx = -1; cx <= 1; cx += 2) {
                for (int cz = -1; cz <= 1; cz += 2) {
                    drawMesh(vaoCube, cubeN, vp, compose(o.x + cx * (o.sx / 2 - 0.14f), (o.sy - 0.15f) / 2, o.z + cz * (o.sz / 2 - 0.14f), 0, 0.25f, 0.11f, o.sy - 0.15f, 0.11f), 0.5f, 0.34f, 0.18f, 0.05f, 0, 0, ex, ey, ez);
                }
            }
            drawMesh(vaoCyl, cylN, vp, compose(o.x + 0.18f, o.sy + 0.1f, o.z - 0.12f, 0, 0, 0.36f, 0.22f, 0.36f), 0.52f, 0.54f, 0.6f, 0.3f, 0, 0, ex, ey, ez);
            drawMesh(vaoSphere, sphereN, vp, trs(o.x + 0.18f, o.sy + 0.22f, o.z - 0.12f, 0, 0.17f), 0.38f, 0.4f, 0.46f, 0.25f, 0, 0, ex, ey, ez);
            drawMesh(vaoSphere, sphereN, vp, trs(o.x + 0.18f, o.sy + 0.33f, o.z - 0.12f, 0, 0.055f), 0.25f, 0.16f, 0.1f, 0, 0, 0, ex, ey, ez);
        }
    }

    // ---------- мир ----------

    void drawWorld(float[] vp, float ex, float ey, float ez) {

        // монеты: вращение + покачивание
        long t = System.currentTimeMillis();
        int ci = 0;
        for (Game.Coin c : game.coins) {
            float bob = (float) Math.sin(t * 0.004 + ci) * 0.14f;
            float[] m = trs(c.x, c.y + bob, c.z, (float) (t * 0.0025), 0.52f);
            scale(m, 1, 0.3f, 1);
            drawMesh(vaoCyl, cylN, vp, m, 1f, 0.82f, 0.25f, 0.8f, 0, 0, ex, ey, ez);
            ci++;
        }

        // самсы
        for (Game.Samsa s : game.samsas) drawSamsa(vp, s, ex, ey, ez);

        // питомец-спутник: золотой дружок с глазками, смотрит на камеру
        try {
            if (game.running && !game.dead && !cleanHud3D) {
                float phx = game.petX, phz = game.petZ;
                float bob2 = Math.abs((float) Math.sin(System.currentTimeMillis() * 0.0042)) * 0.22f;
                float[] stk = Game.sskinTint(game.sskin);
                drawMesh(vaoSphere, sphereN, vp, trs(phx, 0.62f + bob2, phz, 0, 0.52f), stk[0], stk[1] * 0.82f, stk[2] * 0.3f, 0.35f, 0, 0, ex, ey, ez);
                drawHatAt(vp, ex, ey, ez, phx, phz, 1.16f + bob2, 0.5f);
                float edx = ex - phx, edz = ez - phz;
                float edl = (float) Math.sqrt(edx * edx + edz * edz) + 0.001f;
                edx /= edl; edz /= edl;
                float sxp = -edz, szp = edx;
                drawMesh(vaoSphere, sphereN, vp, trs(phx + sxp * 0.2f + edx * 0.4f, 0.8f + bob2, phz + szp * 0.2f + edz * 0.4f, 0, 0.11f), 0.1f, 0.08f, 0.06f, 0.2f, 0, 0, ex, ey, ez);
                drawMesh(vaoSphere, sphereN, vp, trs(phx - sxp * 0.2f + edx * 0.4f, 0.8f + bob2, phz - szp * 0.2f + edz * 0.4f, 0, 0.11f), 0.1f, 0.08f, 0.06f, 0.2f, 0, 0, ex, ey, ez);
            }
        } catch (Exception ignored) {}

        // торговец между волнами
        if (game.merchant != null) drawMerchant(vp, game.merchant, ex, ey, ez);

        // союзники по мультиплееру — полупрозрачные
        if (game.allies != null && !game.allies.isEmpty()) {
            GLES30.glEnable(GLES30.GL_BLEND);
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
            float[][] pal = {{0.71f, 0.3f, 1f}, {0.49f, 0.85f, 0.34f}, {1f, 0.42f, 0.48f},
                    {1f, 0.76f, 0.29f}, {0.29f, 0.78f, 1f}, {1f, 0.54f, 0.24f}};
            float at = System.currentTimeMillis() * 0.008f;
            for (Game.Ally al : game.allies) {
                float[] pc = pal[Math.abs(al.color) % 6];
                drawMesh(vaoDisc, discN, vp, trs(al.x, 0.03f, al.z, 0, 0.95f), pc[0], pc[1], pc[2], 0.28f, 0, 0, ex, ey, ez);
                float ph = at + al.x * 1.3f + al.z;
                float aw = (float) Math.sin(ph) * 0.5f;
                float ab = (float) Math.abs(Math.sin(ph)) * 0.035f;
                drawMesh(vaoCyl, cylN, vp, compose(al.x - 0.1f, 0.42f + ab, al.z, aw, 0, 0.055f, 0.62f, 0.055f), pc[0], pc[1], pc[2], 0.42f, 0, 0, ex, ey, ez);
                drawMesh(vaoCyl, cylN, vp, compose(al.x + 0.1f, 0.42f + ab, al.z, -aw, 0, 0.055f, 0.62f, 0.055f), pc[0], pc[1], pc[2], 0.42f, 0, 0, ex, ey, ez);
                drawMesh(vaoCyl, cylN, vp, compose(al.x, 1f + ab, al.z, aw * 0.15f, 0, 0.07f, 1.02f, 0.07f), pc[0], pc[1], pc[2], 0.45f, 0, 0, ex, ey, ez);
                drawMesh(vaoCyl, cylN, vp, compose(al.x - 0.28f, 1.04f + ab, al.z, -aw * 0.7f, 0, 0.045f, 0.5f, 0.045f), pc[0], pc[1], pc[2], 0.42f, 0, 0, ex, ey, ez);
                drawMesh(vaoCyl, cylN, vp, compose(al.x + 0.28f, 1.04f + ab, al.z, aw * 0.7f, 0, 0.045f, 0.5f, 0.045f), pc[0], pc[1], pc[2], 0.42f, 0, 0, ex, ey, ez);
                drawMesh(vaoSphere, sphereN, vp, trs(al.x, 1.72f + ab, al.z, 0, 0.32f), pc[0], pc[1], pc[2], 0.5f, 0, 0, ex, ey, ez);
            }
            GLES30.glDisable(GLES30.GL_BLEND);
        }

        // пули
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE);
        int bi = 0;
        for (Game.Bullet b : game.bullets) {
            // магические пули: фиолетовый → голубой → розовый
            float ph2 = (float) ((t * 0.0021 + bi * 0.61) % 3.0);
            float[][] mcols = {{0.72f, 0.42f, 1f}, {0.4f, 0.9f, 1f}, {1f, 0.5f, 0.86f}};
            float[] mc1 = mcols[(int) ph2], mc2 = mcols[((int) ph2 + 1) % 3];
            float mu = ph2 - (int) ph2;
            float mr = mc1[0] + (mc2[0] - mc1[0]) * mu;
            float mgc = mc1[1] + (mc2[1] - mc1[1]) * mu;
            float mb = mc1[2] + (mc2[2] - mc1[2]) * mu;
            float ang = (float) Math.atan2(b.vx, b.vz);
            float[] halo = trs(b.x, b.y, b.z, 0, 1);
            scale(halo, b.size * 2.6f, b.size * 2.6f, b.size * 2.6f);
            drawMesh(vaoSphere, sphereN, vp, halo, mr, mgc, mb, 0.55f, 0, 0, ex, ey, ez);
            float[] m = trs(b.x, b.y, b.z, ang, 1);
            scale(m, b.size * 1.2f, b.size * 1.2f, b.size * 3.2f);
            drawMesh(vaoSphere, sphereN, vp, m, mr, mgc, mb, 1.6f, 0, 0, ex, ey, ez);
            bi++;
        }
        GLES30.glDisable(GLES30.GL_BLEND);
    }

    void drawMerchant(float[] vp, Game.Merchant m, float ex, float ey, float ez) {
        m.hop += 0.03f;
        float bob = (float) Math.abs(Math.sin(m.hop)) * 0.12f;
        float ang = (float) Math.atan2(ex - m.x, ez - m.z);
        // тень
        drawMesh(vaoDisc, discN, vp, trs(m.x, 0.03f, m.z, 0, 1.45f), 0.05f, 0.04f, 0.08f, 0.13f, 0, 0, ex, ey, ez);
        // подпись ТОРГОВЕЦ над головой
        if (texLabel != 0) {
            drawMeshTex(vaoCube, cubeN, vp, compose(m.x, 3.25f, m.z, -0.82f, ang, 1.9f, 0.58f, 0.02f), 1f, 1f, 1f, 0.5f, 1, 1f, texLabel, ex, ey, ez);
        }
        // тело — перекрашенная самса: золотой торговец
        float[] mm = trs(m.x, bob, m.z, ang, 1.25f);
        if (samsaParts == null) samsaParts = loadSam("samsa");
        if (samsaParts != null) {
            drawParts(samsaParts, vp, mm, 1.22f, 0.86f, 0.34f, 0.16f, ex, ey, ez);
        } else {
            drawMeshTex(vaoSamsa, samsaN, vp, mm, 1.4f, 0.98f, 0.52f, 0.16f, 1, 2.2f, texSamsa, ex, ey, ez);
        }
        // глаза — смотрят на игрока
        float fx = (float) Math.sin(ang), fz = (float) Math.cos(ang);
        float eyeY = bob + 1.25f * 0.82f;
        for (int side = -1; side <= 1; side += 2) {
            float eX = m.x + fx * 0.38f + fz * side * 0.21f;
            float eZ = m.z + fz * 0.38f - fx * side * 0.21f;
            drawMesh(vaoSphere, sphereN, vp, trs(eX, eyeY, eZ, 0, 0.21f), 0.99f, 0.98f, 0.96f, 0.15f, 0, 0, ex, ey, ez);
            drawMesh(vaoSphere, sphereN, vp, trs(eX + fx * 0.05f, eyeY + 0.04f, eZ + fz * 0.05f, 0, 0.1f), 0.05f, 0.04f, 0.07f, 0, 0, 0, ex, ey, ez);
        }
    }

    float[] shadowMat(float x, float z, float rad) {
        return trs(x, 0.02f, z, 0, rad);
    }

    void drawSamsa(float[] vp, Game.Samsa s, float ex, float ey, float ez) {
        // прыжок-качание + squash & stretch
        float hopSin = (float) Math.sin(s.hop);
        float bounce = Math.abs(hopSin) * 0.34f;
        float squash = hopSin * 0.08f;
        float flash = Math.max(0, s.flash);
        float r = 1f + flash * 0.45f;
        float g = 1f - flash * 0.32f;
        float b = 1f - flash * 0.12f;
        if (s.type == 1) { r = 0.92f + flash * 0.45f; g = 0.62f - flash * 0.2f; b = 0.52f; }
        if (s.type == 2) { r = 1.08f; g = 0.97f; b = 0.62f; }
        if (s.type == 3) { r = 1.1f; g = 1.05f; b = 0.85f; }
        if (s.type == 4) { r = 1f; g = 0.62f; b = 0.78f; }
        if (s.type == 5) { r = 0.8f; g = 0.62f; b = 1.15f; }

        float lunge = Math.max(0, s.atkAnim) * 0.42f;
        float wind = Math.max(0, s.atkT) * 1.3f;
        float ldx = (float) Math.sin(s.rot) * lunge, ldz = (float) Math.cos(s.rot) * lunge;
        float bx = s.x + ldx, bz = s.z + ldz;
        float[] m = trs(bx, bounce + wind * 0.2f, bz, s.rot, s.rad);
        scale(m, 1 + squash + wind * 0.1f - lunge * 0.16f, 0.92f - squash + wind * 0.2f - lunge * 0.1f, 1 + squash + lunge * 0.3f);
        if (samsaParts == null) samsaParts = loadSam("samsa");
        if (samsaParts != null) {
            // настоящая самса: цельный румяный пирожок с кунжутом
            drawParts(samsaParts, vp, m, r, g, b, s.type == 3 ? 0.3f : 0.05f, ex, ey, ez);
        } else {
            drawMeshTex(vaoSamsa, samsaN, vp, m, r * 1.72f, g * 1.52f, b * 1.05f, s.type == 3 ? 0.35f : 0.04f, 1, 2.2f, texSamsa, ex, ey, ez);
        }

        // босс: корона и зловещее свечение
        if (s.boss) {
            float[] ring = trs(bx, 0.05f, bz, 0, s.rad * 1.7f);
            scale(ring, 1, 1, 1);
            GLES30.glEnable(GLES30.GL_BLEND);
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE);
            drawMesh(vaoDisc, discN, vp, ring, 0.9f, 0.12f, 0.16f, 0.55f, 0, 0, ex, ey, ez);
            GLES30.glDisable(GLES30.GL_BLEND);
            for (int k = 0; k < 5; k++) {
                double ca = s.rot + k * 1.2566;
                drawMesh(vaoCyl, cylN, vp, compose(bx + (float) Math.cos(ca) * s.rad * 0.32f, bounce + s.rad * 1.28f, bz + (float) Math.sin(ca) * s.rad * 0.32f, 0, 0, 0.1f, 0.3f, 0.1f), 1f, 0.84f, 0.28f, 0.5f, 0, 0, ex, ey, ez);
                drawMesh(vaoSphere, sphereN, vp, trs(bx + (float) Math.cos(ca) * s.rad * 0.32f, bounce + s.rad * 1.52f, bz + (float) Math.sin(ca) * s.rad * 0.32f, 0, s.rad * 0.09f), 1f, 0.3f, 0.25f, 0.8f, 0, 0, ex, ey, ez);
            }
        }

        // глаза — самса смотрит на камеру
        float camA = (float) Math.atan2(ex - bx, ez - bz);
        float ux = (float) Math.sin(camA), uz = (float) Math.cos(camA);
        float sx = -uz, sz = ux;
        float eyeY = bounce + s.rad * 0.82f;
        for (int side = -1; side <= 1; side += 2) {
            float eX = bx + ux * s.rad * 0.36f + sx * side * s.rad * 0.21f;
            float eZ = bz + uz * s.rad * 0.36f + sz * side * s.rad * 0.21f;
            drawMesh(vaoSphere, sphereN, vp, trs(eX, eyeY, eZ, 0, s.rad * 0.17f), 0.99f, 0.98f, 0.96f, 0.15f, 0, 0, ex, ey, ez);
            float pX = eX + ux * s.rad * 0.12f - sx * side * s.rad * 0.03f;
            float pZ = eZ + uz * s.rad * 0.12f - sz * side * s.rad * 0.03f;
            drawMesh(vaoSphere, sphereN, vp, trs(pX, eyeY + s.rad * 0.035f, pZ, 0, s.rad * 0.08f), 0.05f, 0.04f, 0.07f, 0, 0, 0, ex, ey, ez);
            drawMesh(vaoSphere, sphereN, vp, trs(pX + sx * side * s.rad * 0.035f + ux * s.rad * 0.03f, eyeY + s.rad * 0.105f, pZ + sz * side * s.rad * 0.035f + uz * s.rad * 0.03f, 0, s.rad * 0.028f), 1f, 1f, 1f, 1f, 0, 0, ex, ey, ez);
        }

        // шкала здоровья: ВЕРХНЯЯ горизонтальная полоска над самсой + число ХП
        if (s.hp > 0 && !cleanHud3D) {
            float topY = s.rad * 2.3f + 0.55f;
            float ddx = ex - bx, ddy = ey - topY, ddz = ez - bz;
            float dist = (float) Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
            if (dist < 0.01f) dist = 0.01f;
            if (perfTier < 2 || dist < 26f) {
                if (s.hpAnim < 0f) s.hpAnim = s.hp;
                s.hpAnim += (s.hp - s.hpAnim) * 0.18f;
                float frac = Math.max(0f, Math.min(1f, s.hpAnim / s.hpMax));
                float u = dist * 0.0042f;
                float yaw = (float) Math.atan2(ddx, ddz);
                float pitch = (float) Math.atan2(ddy, (float) Math.sqrt(ddx * ddx + ddz * ddz));
                GLES30.glEnable(GLES30.GL_BLEND);
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
                GLES30.glDepthMask(false);
                float barW = (s.boss ? 5.6f : 3.5f) * u;
                float barH = (s.boss ? 0.72f : 0.54f) * u;
                // тёмная рамка
                drawMesh(vaoCube, cubeN, vp, compose(bx, topY, bz, 0, yaw, barW + 0.16f * u, barH + 0.16f * u, 0.012f), 0.015f, 0.012f, 0.03f, 1.8f, 0, 0, ex, ey, ez);
                // подложка
                drawMesh(vaoCube, cubeN, vp, compose(bx, topY, bz, 0, yaw, barW, barH, 0.015f), 0.10f, 0.07f, 0.13f, 1.7f, 0, 0, ex, ey, ez);
                if (frac > 0.005f) {
                    float fillW = barW * frac;
                    float shift = (fillW - barW) * 0.5f;
                    float rx = (float) Math.cos(yaw), rz = -(float) Math.sin(yaw);
                    float hr = 0.34f + 1.15f * (1 - frac), hg = 0.30f + 1.02f * frac;
                    drawMesh(vaoCube, cubeN, vp, compose(bx + rx * shift, topY, bz + rz * shift, 0, yaw, fillW, barH * 0.68f, 0.015f), hr, hg, 0.18f, 1.9f, 0, 0, ex, ey, ez);
                    if (perfTier == 0) {
                        // светлая полоска-блик сверху
                        drawMesh(vaoCube, cubeN, vp, compose(bx + rx * shift, topY + barH * 0.22f, bz + rz * shift, 0, yaw, fillW, barH * 0.16f, 0.016f), Math.min(1f, hr * 1.25f), Math.min(1f, hg * 1.25f), 0.55f, 1.5f, 0, 0, ex, ey, ez);
                    }
                }
                GLES30.glDepthMask(true);
                GLES30.glDisable(GLES30.GL_BLEND);
                // число ХП над полоской
                String hps = String.valueOf((int) Math.ceil(s.hpAnim));
                drawDigitString(vp, hps, bx, topY + barH * 1.6f, bz, 1f, 1f, 1f, 0.92f, 1f, ex, ey, ez);
            }
        }

    }

    // ---------- цифры на сцене (ХП над полоской) ----------
    void drawDigitString(float[] vp, String str, float x, float y, float z,
                         float cr, float cg, float cb, float alpha, float pop,
                         float ex, float ey, float ez) {
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        GLES30.glDepthMask(false);
        GLES30.glUseProgram(progDigit);
        progCurrent = progDigit;
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texDigits);
        GLES30.glUniform1i(loc("uDigits"), 0);
        int len = str.length();
        for (int i = 0; i < len; i++) {
            char ch = str.charAt(i);
            int d = ch == '!' ? 10 : ch - '0';
            if (d < 0 || d > 10) continue;
            float ox = (i - (len - 1) / 2f) * 0.42f * pop;
            float[] m = trs(x + ox, y, z, 0, 1);
            rotateX(m, -0.562f);
            scale(m, 0.44f * pop, 1, 0.62f * pop);
            float[] mvp = multiply(vp, m);
            GLES30.glUniformMatrix4fv(loc("uMVP"), 1, false, mvp, 0);
            GLES30.glUniformMatrix4fv(loc("uModel"), 1, false, m, 0);
            GLES30.glUniform3f(loc("uColor"), cr, cg, cb);
            GLES30.glUniform1f(loc("uEmissive"), 0.9f);
            GLES30.glUniform1f(loc("uDigit"), d);
            GLES30.glUniform1f(loc("uAlpha"), alpha);
            GLES30.glUniform3f(loc("uCam"), ex, ey, ez);
            GLES30.glBindVertexArray(vaoDigit);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6);
            GLES30.glBindVertexArray(0);
        }
        GLES30.glDepthMask(true);
        GLES30.glDisable(GLES30.GL_BLEND);
    }

    // ---------- игрок (повар) ----------

    static class SamPart {
        int vao, count;
        float r, g, b;
    }

    SamPart[] mageParts;
    SamPart[] samsaParts;
    public static int glowType = 0;
    public volatile boolean cleanHud3D = false; // скрыть 3D-UI для демо/видео
    public volatile int perfTier = 0; // адаптивная графика: 0 полное, 1 щадящий, 2 экономный
    int texLabel = 0;
    public volatile int frameCount = 0;
    long lastFrameNs = 0;
    public static float mapTintR = 1, mapTintG = 1, mapTintB = 1;

    SamPart[] loadSam(String name) {
        try {
            java.io.InputStream is = assets.open("models/" + name + ".sam");
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while ((n = is.read(buf)) != -1) {
                if (n > 0) bos.write(buf, 0, n);
            }
            is.close();
            byte[] d = bos.toByteArray();
            if (d.length < 8 || d[0] != 'S' || d[1] != 'A' || d[2] != 'M' || d[3] != 'M') return null;
            java.nio.ByteBuffer bb = java.nio.ByteBuffer.wrap(d).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            bb.position(4);
            int np = bb.getInt();
            if (np < 1 || np > 4096) return null;
            // считаем размеры частей и сливаем всё в один меш
            int total = 0;
            int save = bb.position();
            for (int i = 0; i < np; i++) {
                int cnt = bb.getInt();
                bb.getFloat(); bb.getFloat(); bb.getFloat();
                total += cnt;
                bb.position(bb.position() + cnt * 36);
            }
            if (total < 3) return null;
            float[] verts = new float[total * 9];
            int off = 0;
            bb.position(save);
            for (int i = 0; i < np; i++) {
                int cnt = bb.getInt();
                bb.getFloat(); bb.getFloat(); bb.getFloat();
                for (int v = 0; v < cnt * 9; v++) {
                    verts[off++] = bb.getFloat();
                }
            }
            SamPart p = new SamPart();
            p.r = 1f; p.g = 1f; p.b = 1f;
            p.vao = buildMesh(verts);
            p.count = total;
            return new SamPart[]{p};
        } catch (Throwable e) {
            return null;
        }
    }

    void drawParts(SamPart[] parts, float[] vp, float[] model, float tr, float tg, float tb, float glow, float ex, float ey, float ez) {
        if (parts == null) return;
        try {
            for (SamPart p : parts) {
                drawMesh(p.vao, p.count, vp, model, p.r * tr * 1.28f, p.g * tg * 1.28f, p.b * tb * 1.28f, glow, 0, 0, ex, ey, ez);
            }
        } catch (Throwable ignored) {}
    }

    void drawChainRing(float[] vp, float ex, float ey, float ez, float px, float pz,
                       float radius, float yBase, float rot, float cr, float cg, float cb,
                       int links, int type) {
        for (int i = 0; i < links; i++) {
            float a = rot + (float) (Math.PI * 2 * i / links);
            float lx = px + (float) Math.cos(a) * radius;
            float lz = pz + (float) Math.sin(a) * radius;
            float ly = yBase + (float) Math.sin(a * 3f + rot * 2f) * 0.30f;
            float lr = cr, lg = cg, lb = cb;
            if (type == 4) { // радуга: цвет по фазе звена
                lr = (float) (Math.sin(a * 1.7f + rot * 2f) * 0.5 + 0.5);
                lg = (float) (Math.sin(a * 1.7f + rot * 2f + 2.1) * 0.5 + 0.5);
                lb = (float) (Math.sin(a * 1.7f + rot * 2f + 4.2) * 0.5 + 0.5);
            }
            float rx = (i % 2 == 0) ? 1.5708f : 0f; // звенья чередуются как настоящая цепь
            float[] m = compose(lx, ly, lz, rx, a + 1.5708f, 0.42f, 0.42f, 0.42f);
            drawMesh(vaoTorus, torusN, vp, m, lr, lg, lb, 0.34f, 0, 0, ex, ey, ez);
        }
    }

    void drawChainAura(float[] vp, float ex, float ey, float ez) {
        float t = System.currentTimeMillis() * 0.001f;
        float px = game.px, pz = game.pz;
        float c1r = 1f, c1g = 1f, c1b = 1f, c2r = 1f, c2g = 1f, c2b = 1f, sr = 1f, sg = 1f, sb = 1f;
        float sparkUp = 0f;
        if (glowType == 5) { // огонь
            c1r = 1.25f; c1g = 0.42f; c1b = 0.10f;
            c2r = 1.10f; c2g = 0.22f; c2b = 0.06f;
            sr = 1.3f; sg = 0.55f; sb = 0.12f; sparkUp = 1f;
        } else if (glowType == 1) { // неон
            c1r = 0.22f; c1g = 0.95f; c1b = 1.20f;
            c2r = 0.15f; c2g = 0.55f; c2b = 1.25f;
            sr = 0.45f; sg = 1.1f; sb = 1.25f;
        } else if (glowType == 2) { // золото
            c1r = 1.25f; c1g = 0.92f; c1b = 0.24f;
            c2r = 1.15f; c2g = 0.72f; c2b = 0.12f;
            sr = 1.3f; sg = 1.05f; sb = 0.35f;
        } else if (glowType == 3) { // лёд
            c1r = 0.62f; c1g = 0.92f; c1b = 1.30f;
            c2r = 0.80f; c2g = 1.02f; c2b = 1.25f;
            sr = 0.85f; sg = 1.0f; sb = 1.2f;
        }
        // аура: две цепочки крутятся вокруг игрока в разные стороны
        drawChainRing(vp, ex, ey, ez, px, pz, 1.32f, 0.62f, t * 0.85f, c1r, c1g, c1b, 14, glowType);
        drawChainRing(vp, ex, ey, ez, px, pz, 1.10f, 1.22f, -t * 0.62f, c2r, c2g, c2b, 12, glowType);
        // эффекты: искры и частицы кружатся и пульсируют
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE);
        for (int i = 0; i < 12; i++) {
            float ph = i * 0.5236f + t * (0.9f + (i % 3) * 0.22f) * ((i % 2 == 0) ? 1f : -1f);
            float rad = 1.12f + 0.26f * (float) Math.sin(t * 1.7f + i * 1.3f);
            float hy;
            if (sparkUp > 0) {
                hy = 0.30f + ((t * 0.55f + i * 0.173f) % 1.55f); // искры взлетают вверх
            } else {
                hy = 0.35f + 0.85f * ((i % 4) / 3f) + 0.22f * (float) Math.sin(t * 2.3f + i);
            }
            float sc = (0.10f + 0.05f * (float) Math.sin(t * 5.1f + i * 2.2f))
                    * (sparkUp > 0 ? Math.max(0.2f, 1.25f - (hy - 0.3f) * 0.55f) : 1f);
            float pr2 = sr, pg2 = sg, pb2 = sb;
            if (glowType == 4) {
                pr2 = (float) (Math.sin(t * 1.3f + i) * 0.5 + 0.5);
                pg2 = (float) (Math.sin(t * 1.3f + i + 2.1) * 0.5 + 0.5);
                pb2 = (float) (Math.sin(t * 1.3f + i + 4.2) * 0.5 + 0.5);
            } else if (glowType == 1 && (i % 3) == 0) { // неон: стробы
                float fl = 0.55f + 0.45f * (float) Math.sin(t * 11f + i);
                pr2 *= fl; pg2 *= fl; pb2 *= fl;
            }
            float[] m = trs(px + (float) Math.cos(ph) * rad, hy, pz + (float) Math.sin(ph) * rad, 0, sc);
            drawMesh(vaoCube, cubeN, vp, m, pr2, pg2, pb2, 0.9f, 0, 0, ex, ey, ez);
        }
        GLES30.glDisable(GLES30.GL_BLEND);
    }

    // цветное кольцо ауры: переливается цветами выбранной стихии
    void drawAuraRing(float[] vp, float ex, float ey, float ez) {
        float t = frameCount * 0.03f;
        float[][] pal;
        switch (game.element) {
            case 1: pal = new float[][]{{1f, 0.28f, 0.12f}, {1f, 0.62f, 0.15f}, {1f, 0.92f, 0.3f}}; break;
            case 2: pal = new float[][]{{0.35f, 0.85f, 1f}, {0.2f, 0.45f, 1f}, {0.92f, 0.98f, 1f}}; break;
            case 3: pal = new float[][]{{0.35f, 1f, 0.3f}, {0.62f, 1f, 0.2f}, {0.1f, 0.7f, 0.25f}}; break;
            case 4: pal = new float[][]{{1f, 0.95f, 0.3f}, {1f, 1f, 1f}, {1f, 0.8f, 0.15f}}; break;
            default: pal = new float[][]{{1f, 0.3f, 0.5f}, {0.4f, 0.9f, 1f}, {1f, 0.85f, 0.3f}};
        }
        int N = 22;
        for (int i = 0; i < N; i++) {
            float a = i * 6.28318f / N;
            float fx = (t + i * 0.45f) % pal.length;
            int i0 = (int) fx;
            float fr = fx - i0;
            float[] c0 = pal[i0 % pal.length], c1 = pal[(i0 + 1) % pal.length];
            float cr = c0[0] + (c1[0] - c0[0]) * fr;
            float cg = c0[1] + (c1[1] - c0[1]) * fr;
            float cb = c0[2] + (c1[2] - c0[2]) * fr;
            float rx = game.px + (float) Math.cos(a) * 2.35f;
            float rz = game.pz + (float) Math.sin(a) * 2.35f;
            drawMesh(vaoSphere, sphereN, vp, trs(rx, 0.16f, rz, 0, 0.13f), cr, cg, cb, 1.6f, 0, 0, ex, ey, ez);
        }
    }

    // татарские шапки на герое: 1 тюбетейка, 2 каляпуш, 3 калфак
    void drawHat(float[] vp, float ex, float ey, float ez) {
        if (game.hatId <= 0) return;
        float bob = (float) Math.abs(Math.sin(game.bobPhase)) * 0.06f;
        drawHatAt(vp, ex, ey, ez, game.px, game.pz, 2.74f + bob, 1f);
    }

    void drawHatAt(float[] vp, float ex, float ey, float ez, float px, float pz, float hy, float s) {
        if (game.hatId <= 0) return;
        float ang = game.aimAngle;
        if (game.hatId == 1) {
            // тюбетейка: маленькая с яркой вышивкой
            drawMesh(vaoCyl, cylN, vp, compose(px, hy, pz, 0, ang, 0.42f * s, 0.13f * s, 0.42f * s), 0.72f, 0.16f, 0.2f, 0.12f, 0, 0, ex, ey, ez);
            drawMesh(vaoCyl, cylN, vp, compose(px, hy + 0.15f * s, pz, 0, ang, 0.44f * s, 0.03f * s, 0.44f * s), 1f, 0.85f, 0.3f, 0.25f, 0, 0, ex, ey, ez);
            drawMesh(vaoSphere, sphereN, vp, trs(px, hy + 0.22f * s, pz, 0, 0.07f * s), 1f, 0.9f, 0.35f, 0.5f, 0, 0, ex, ey, ez);
        } else if (game.hatId == 2) {
            // каляпуш: высокий белый колпак с алым поясом
            drawMesh(vaoCyl, cylN, vp, compose(px, hy + 0.22f * s, pz, 0, ang, 0.33f * s, 0.32f * s, 0.33f * s), 0.95f, 0.94f, 0.88f, 0.12f, 0, 0, ex, ey, ez);
            drawMesh(vaoCyl, cylN, vp, compose(px, hy + 0.02f * s, pz, 0, ang, 0.37f * s, 0.055f * s, 0.37f * s), 0.72f, 0.12f, 0.16f, 0.18f, 0, 0, ex, ey, ez);
            drawMesh(vaoSphere, sphereN, vp, trs(px, hy + 0.56f * s, pz, 0, 0.09f * s), 0.72f, 0.12f, 0.16f, 0.3f, 0, 0, ex, ey, ez);
        } else {
            // калфак: бархатный с меховой оторочкой и камнем
            drawMesh(vaoCyl, cylN, vp, compose(px, hy + 0.13f * s, pz, 0, ang, 0.4f * s, 0.18f * s, 0.4f * s), 0.42f, 0.1f, 0.5f, 0.12f, 0, 0, ex, ey, ez);
            drawMesh(vaoCyl, cylN, vp, compose(px, hy + 0.01f * s, pz, 0, ang, 0.52f * s, 0.055f * s, 0.52f * s), 0.96f, 0.95f, 0.92f, 0.2f, 0, 0, ex, ey, ez);
            drawMesh(vaoSphere, sphereN, vp, trs(px, hy + 0.34f * s, pz, 0, 0.1f * s), 0.2f, 0.75f, 0.95f, 0.5f, 0, 0, ex, ey, ez);
        }
    }

    void drawPlayer(float[] vp, float ex, float ey, float ez) {
        float ang = game.aimAngle;
        float mlv = (float) Math.sqrt(game.inX * game.inX + game.inZ * game.inZ);
        float walkAmp = Math.min(1f, mlv * 3f);
        float walk = (float) Math.sin(game.bobPhase) * walkAmp;

        // ===== СТИКМЕН: простой, чистый, с красивым лицом =====
        float f2x = (float) Math.sin(ang), f2z = (float) Math.cos(ang);
        float bob = Math.abs(walk) * 0.11f;
        float sway = (float) Math.sin(game.bobPhase * 1.7f) * 0.09f * walkAmp;
        if (mageParts == null) mageParts = loadSam("mage");
        if (mageParts != null) {
            // готовая 3D-модель волшебника (KayKit Mage, CC0), цельная, не рассыпается
            float[] m = compose(game.px, 0.42f + bob, game.pz, walk * 0.18f + sway, ang, 2.55f, 2.55f, 2.55f);
            float[] stk = Game.sskinTint(game.sskin);
            drawParts(mageParts, vp, m, stk[0], stk[1], stk[2], 0.05f, ex, ey, ez);
        } else {
            // запасной вид, если модель не загрузилась
            float hy = 1.3f + bob;
            drawMesh(vaoCyl, cylN, vp, compose(game.px, hy, game.pz, 0, ang, 0.42f, 1.3f, 0.42f), 0.22f, 0.31f, 0.62f, 0.1f, 0, 0, ex, ey, ez);
            drawMesh(vaoSphere, sphereN, vp, trs(game.px, 2.25f + bob, game.pz, 0, 0.36f), 0.36f, 0.24f, 0.18f, 0.1f, 0, 0, ex, ey, ez);
            drawMesh(vaoCyl, cylN, vp, compose(game.px, 2.55f + bob, game.pz, -0.12f, ang, 0.6f, 0.06f, 0.6f), 0.22f, 0.31f, 0.62f, 0.1f, 0, 0, ex, ey, ez);
            drawMesh(vaoCyl, cylN, vp, compose(game.px, 2.9f + bob, game.pz, -0.16f, ang, 0.34f, 0.6f, 0.34f), 0.27f, 0.37f, 0.72f, 0.1f, 0, 0, ex, ey, ez);
        }

        drawHat(vp, ex, ey, ez);

        // ===== АУРА: цепочки + цветное кольцо стихии вокруг героя (0 — без ауры) =====
        if (glowType != 0) {
            drawChainAura(vp, ex, ey, ez);
        }

        // оружие в руках, направлено на цель
        int stx = skinTex();
        String w = game.weapon;
        float wx = game.px + (float) Math.sin(ang) * 1.05f;
        float wz = game.pz + (float) Math.cos(ang) * 1.05f;
        float kick = game.viewKick * 0.1f;
        if (w.equals("spoon")) {
            drawMeshTex(vaoCyl, cylN, vp, compose(wx, 1.32f, wz, -1.5708f, ang, 0.075f, 0.8f + kick, 0.075f), 0.8f, 0.8f, 0.85f, 0.15f, 1, 3f, stx, ex, ey, ez);
            drawMeshTex(vaoSphere, sphereN, vp, compose(wx + (float) Math.sin(ang) * 0.42f, 1.32f, wz + (float) Math.cos(ang) * 0.42f, 0, ang, 0.17f, 0.1f, 0.24f), 0.8f, 0.8f, 0.85f, 0.2f, 1, 3f, stx, ex, ey, ez);
        } else if (w.equals("samsagun")) {
            drawMeshTex(vaoCube, cubeN, vp, compose(wx, 1.32f, wz, 0, ang, 0.2f, 0.2f, 0.62f + kick), 0.8f, 0.8f, 0.85f, 0.15f, 1, 3f, stx, ex, ey, ez);
            drawMeshTex(vaoSamsa, samsaN, vp, compose(wx, 1.58f, wz, 0, ang, 0.16f, 0.16f, 0.16f), 0.93f, 0.63f, 0.26f, 0.2f, 1, 4f, texSamsa, ex, ey, ez);
        } else if (w.equals("dough")) {
            drawMeshTex(vaoCyl, cylN, vp, compose(wx, 1.32f, wz, -1.5708f, ang, 0.13f, 0.7f + kick, 0.13f), 0.8f, 0.8f, 0.85f, 0.15f, 1, 3f, stx, ex, ey, ez);
            drawMesh(vaoSphere, sphereN, vp, compose(wx + (float) Math.sin(ang) * 0.4f, 1.32f, wz + (float) Math.cos(ang) * 0.4f, 0, ang, 0.16f, 0.16f, 0.16f), 0.95f, 0.87f, 0.62f, 0.15f, 1, 0, ex, ey, ez);
        } else if (w.equals("minigun")) {
            for (int i = 0; i < 4; i++) {
                double a = Math.PI / 2 * i;
                drawMeshTex(vaoCyl, cylN, vp,
                        compose(wx + (float) Math.cos(a) * 0.09f, 1.02f + (float) Math.sin(a) * 0.09f, wz, -1.5708f, ang, 0.055f, 0.9f + kick, 0.055f),
                        0.8f, 0.8f, 0.85f, 0.15f, 1, 3f, stx, ex, ey, ez);
            }
        } else {
            // вилка
            drawMeshTex(vaoCyl, cylN, vp, compose(wx, 1.32f, wz, -1.5708f, ang, 0.06f, 0.85f + kick, 0.06f), 0.8f, 0.8f, 0.85f, 0.18f, 1, 3f, stx, ex, ey, ez);
            for (int i = -1; i <= 1; i++) {
                float ox2 = (float) Math.cos(ang) * i * 0.07f;
                float oz2 = -(float) Math.sin(ang) * i * 0.07f;
                drawMeshTex(vaoCyl, cylN, vp, compose(wx + (float) Math.sin(ang) * 0.32f + ox2, 1.32f, wz + (float) Math.cos(ang) * 0.32f + oz2, -1.5708f, ang, 0.023f, 0.3f, 0.023f), 0.8f, 0.8f, 0.85f, 0.25f, 1, 3f, stx, ex, ey, ez);
            }
        }

        // вспышка выстрела
        if (game.muzzleT > 0) {
            float mz = game.muzzleT;
            GLES30.glEnable(GLES30.GL_BLEND);
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE);
            float mx = game.px + (float) Math.sin(ang) * 1.33f;
            float mz2 = game.pz + (float) Math.cos(ang) * 1.33f;
            drawMesh(vaoSphere, sphereN, vp, trs(mx, 1.32f, mz2, 0, 0.26f * mz + 0.07f), 1f, 0.82f, 0.35f, 0.9f, 0, 0, ex, ey, ez);
            drawMesh(vaoSphere, sphereN, vp, trs(mx, 1.32f, mz2, 0, 0.13f * mz + 0.04f), 1f, 1f, 0.95f, 1.2f, 0, 0, ex, ey, ez);
            GLES30.glDisable(GLES30.GL_BLEND);
        }
    }

    static float[] compose(float x, float y, float z, float rotX, float rotY, float sx, float sy, float sz) {
        float[] m = trs(x, y, z, rotY, 1);
        rotateX(m, rotX);
        scale(m, sx, sy, sz);
        return m;
    }

    // ---------- цифры урона (живой 3D UI) ----------

    void drawDmgNums(float[] vp, float ex, float ey, float ez) {
        if (game.dmgNums.isEmpty()) return;
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        GLES30.glDepthMask(false);
        GLES30.glUseProgram(progDigit);
        progCurrent = progDigit;
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texDigits);
        GLES30.glUniform1i(loc("uDigits"), 0);
        for (Game.DmgNum dn : game.dmgNums) {
            String s = ((int) dn.val) + (dn.crit ? "!" : "");
            float alpha = Math.min(1f, dn.life * 2.4f);
            float pop = 1f + Math.max(0, dn.life - 0.72f) * 3.2f;
            int len = s.length();
            for (int i = 0; i < len; i++) {
                char ch = s.charAt(i);
                int d = ch == '!' ? 10 : ch - '0';
                float ox = (i - (len - 1) / 2f) * 0.42f * pop;
                float[] m = trs(dn.x + ox, dn.y, dn.z, 0, 1);
                rotateX(m, -0.562f);
                scale(m, 0.44f * pop, 1, 0.62f * pop);
                float[] mvp = multiply(vp, m);
                GLES30.glUniformMatrix4fv(loc("uMVP"), 1, false, mvp, 0);
                GLES30.glUniformMatrix4fv(loc("uModel"), 1, false, m, 0);
                GLES30.glUniform3f(loc("uColor"), dn.crit ? 1f : 1f, dn.crit ? 0.82f : 1f, dn.crit ? 0.25f : 1f);
                GLES30.glUniform1f(loc("uEmissive"), 0.9f);
                GLES30.glUniform1f(loc("uDigit"), d);
                GLES30.glUniform1f(loc("uAlpha"), alpha);
                GLES30.glUniform3f(loc("uCam"), ex, ey, ez);
                GLES30.glBindVertexArray(vaoDigit);
                GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6);
                GLES30.glBindVertexArray(0);
            }
        }
        GLES30.glDepthMask(true);
        GLES30.glDisable(GLES30.GL_BLEND);
    }

    // ---------- небо, виньетка, частицы ----------

    void drawSky() {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        GLES30.glUseProgram(progSky);
        progCurrent = progSky;
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texSky);
        GLES30.glUniform1i(loc("uTexSky"), 0);
        GLES30.glBindVertexArray(vaoQuad);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6);
        GLES30.glBindVertexArray(0);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
    }

    void drawVignette() {
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        GLES30.glUseProgram(progVig);
        progCurrent = progVig;
        GLES30.glBindVertexArray(vaoQuad);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6);
        GLES30.glBindVertexArray(0);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDisable(GLES30.GL_BLEND);
    }

    void drawParticles(float[] vp) {
        if (game == null || game.parts.isEmpty()) return;
        java.util.List<Game.Part> parts = game.parts;
        int n = Math.min(parts.size(), MAX_PARTS);
        pointData.clear();
        for (int i = 0; i < n; i++) {
            Game.Part p = parts.get(i);
            float a = p.life / p.max;
            pointData.put(p.x).put(p.y).put(p.z).put(p.r).put(p.g).put(p.b).put(p.size * a);
        }
        drawPoints(vp, n);
    }

    void drawPoints(float[] vp, int n) {
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE);
        GLES30.glDepthMask(false);
        GLES30.glUseProgram(progPoint);
        progCurrent = progPoint;
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(progPoint, "uVP"), 1, false, vp, 0);
        GLES30.glBindVertexArray(pointVao);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, pointVbo);
        pointData.flip();
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, n * 28, pointData);
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, n);
        GLES30.glBindVertexArray(0);
        GLES30.glDepthMask(true);
        GLES30.glDisable(GLES30.GL_BLEND);
    }

    // ---------- отрисовка мешей ----------

    void drawMeshTex(int vao, int count, float[] vp, float[] model,
                  float r, float g, float b, float emissive, float uvMode, float uvScale,
                  int texId, float camX, float camY, float camZ) {
        float[] mvp = multiply(vp, model);
        GLES30.glUseProgram(progTex);
        progCurrent = progTex;
        GLES30.glUniformMatrix4fv(loc("uMVP"), 1, false, mvp, 0);
        GLES30.glUniformMatrix4fv(loc("uModel"), 1, false, model, 0);
        GLES30.glUniform3f(loc("uColor"), r, g, b);
        GLES30.glUniform1f(loc("uEmissive"), emissive);
        GLES30.glUniform1f(loc("uUvMode"), uvMode);
        GLES30.glUniform1f(loc("uUvScale"), uvScale);
        GLES30.glUniform3f(loc("uCam"), camX, camY, camZ);
        GLES30.glUniform3f(loc("uFog"), 0.14f, 0.1f, 0.19f);
        GLES30.glUniform1f(loc("uFogD"), 0.006f);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId);
        GLES30.glUniform1i(loc("uTex"), 0);
        GLES30.glBindVertexArray(vao);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, count);
        GLES30.glBindVertexArray(0);
    }

    void drawMesh(int vao, int count, float[] vp, float[] model,
                  float r, float g, float b, float emissive, float sesame, float plate,
                  float camX, float camY, float camZ) {
        float[] mvp = multiply(vp, model);
        GLES30.glUseProgram(progLit);
        progCurrent = progLit;
        GLES30.glUniformMatrix4fv(loc("uMVP"), 1, false, mvp, 0);
        GLES30.glUniformMatrix4fv(loc("uModel"), 1, false, model, 0);
        GLES30.glUniform3f(loc("uColor"), r, g, b);
        GLES30.glUniform1f(loc("uEmissive"), emissive);
        GLES30.glUniform1f(loc("uSesame"), sesame);
        GLES30.glUniform1f(loc("uPlate"), plate);
        GLES30.glUniform3f(loc("uCam"), camX, camY, camZ);
        GLES30.glUniform3f(loc("uFog"), 0.14f, 0.1f, 0.19f);
        GLES30.glUniform1f(loc("uFogD"), plate > 0.5f ? 0.012f : 0.006f);
        GLES30.glBindVertexArray(vao);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, count);
        GLES30.glBindVertexArray(0);
    }

    static int loc(String name) {
        return GLES30.glGetUniformLocation(progCurrent, name);
    }

    // ---------- шейдеры ----------

    static final String V_LIT =
            "#version 300 es\n" +
            "layout(location=0) in vec3 aPos;\n" +
            "layout(location=1) in vec3 aNor;\n" +
            "layout(location=2) in vec3 aCol;\n" +
            "uniform mat4 uMVP; uniform mat4 uModel;\n" +
            "out vec3 vNor; out vec3 vCol; out vec3 vWorld;\n" +
            "void main(){ vec4 w = uModel*vec4(aPos,1.0); vWorld=w.xyz;\n" +
            " vNor = mat3(uModel)*aNor; vCol = aCol;\n" +
            " gl_Position = uMVP*vec4(aPos,1.0); }";

    static final String F_LIT =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "in vec3 vNor; in vec3 vCol; in vec3 vWorld;\n" +
            "uniform vec3 uColor; uniform vec3 uCam; uniform float uEmissive;\n" +
            "uniform float uSesame; uniform float uPlate;\n" +
            "uniform vec3 uFog; uniform float uFogD;\n" +
            "out vec4 frag;\n" +
            "void main(){\n" +
            " vec3 N = normalize(vNor);\n" +
            " vec3 L = normalize(vec3(0.45,0.85,0.35));\n" +
            " vec3 V = normalize(uCam - vWorld);\n" +
            " float diff = max(dot(N,L),0.0);\n" +
            " vec3 H = normalize(L+V);\n" +
            " float spec = pow(max(dot(N,H),0.0), 46.0);\n" +
            " float fres = pow(1.0-max(dot(N,V),0.0), 2.6);\n" +
            " vec3 base = uColor * vCol;\n" +
            " vec3 col = base*(0.36+0.7*diff) + vec3(1.0)*spec*0.5 + vec3(0.72,0.58,1.0)*fres*0.32 + base*uEmissive;\n" +
            " float fog = 1.0 - exp(-uFogD*length(uCam - vWorld));\n" +
            " col = mix(col, uFog, clamp(fog,0.0,0.8));\n" +
            " frag = vec4(col, 1.0);\n" +
            "}";

    static final String F_TEX =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "precision mediump sampler2D;\n" +
            "in vec3 vNor; in vec3 vCol; in vec3 vWorld;\n" +
            "uniform vec3 uColor; uniform vec3 uCam; uniform float uEmissive;\n" +
            "uniform float uUvMode; uniform float uUvScale;\n" +
            "uniform vec3 uFog; uniform float uFogD; uniform sampler2D uTex;\n" +
            "out vec4 frag;\n" +
            "vec4 triplanar(vec3 N){\n" +
            " vec3 an = abs(N);\n" +
            " vec3 w = an / (an.x + an.y + an.z + 0.001);\n" +
            " vec4 t = texture(uTex, vWorld.zy * uUvScale) * w.x\n" +
            "        + texture(uTex, vWorld.xz * uUvScale) * w.y\n" +
            "        + texture(uTex, vWorld.xy * uUvScale) * w.z;\n" +
            " return t;\n" +
            "}\n" +
            "void main(){\n" +
            " vec3 N = normalize(vNor);\n" +
            " vec3 L = normalize(vec3(0.45,0.85,0.35));\n" +
            " vec3 V = normalize(uCam - vWorld);\n" +
            " float diff = max(dot(N,L),0.0);\n" +
            " vec3 H = normalize(L+V);\n" +
            " float spec = pow(max(dot(N,H),0.0), 46.0);\n" +
            " float fres = pow(1.0-max(dot(N,V),0.0), 2.6);\n" +
            " vec4 tex = (uUvMode < 0.5) ? texture(uTex, vWorld.xz * uUvScale) : triplanar(N);\n" +
            " vec3 base = uColor * vCol * tex.rgb;\n" +
            " vec3 col = base*(0.36+0.7*diff) + vec3(1.0)*spec*0.5 + vec3(0.72,0.58,1.0)*fres*0.32 + base*uEmissive;\n" +
            " float fog = 1.0 - exp(-uFogD*length(uCam - vWorld));\n" +
            " col = mix(col, uFog, clamp(fog,0.0,0.8));\n" +
            " frag = vec4(col, 1.0);\n" +
            "}";

    static final String F_DIGIT =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "precision mediump sampler2D;\n" +
            "in vec3 vNor; in vec3 vCol; in vec3 vWorld;\n" +
            "uniform sampler2D uDigits; uniform float uDigit; uniform vec3 uColor;\n" +
            "uniform float uAlpha; uniform float uEmissive; uniform vec3 uCam;\n" +
            "out vec4 frag;\n" +
            "void main(){\n" +
            " vec4 t = texture(uDigits, vec2((vCol.x + uDigit) / 11.0, vCol.y));\n" +
            " if (t.a < 0.03) discard;\n" +
            " frag = vec4(uColor * (0.7 + 0.3 * uEmissive) * t.rgb, t.a * uAlpha);\n" +
            "}";

    static final String V_SKY =
            "#version 300 es\n" +
            "layout(location=0) in vec2 aPos;\n" +
            "out vec2 vUv;\n" +
            "void main(){ vUv = aPos*0.5+0.5; gl_Position = vec4(aPos,0.999,1.0); }";

    static final String F_SKY =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "precision mediump sampler2D;\n" +
            "in vec2 vUv; out vec4 frag;\n" +
            "uniform sampler2D uTexSky;\n" +
            "void main(){\n" +
            " vec3 top = vec3(0.16,0.1,0.26);\n" +
            " vec3 mid = vec3(0.55,0.32,0.5);\n" +
            " vec3 bot = vec3(0.98,0.72,0.45);\n" +
            " vec3 col = mix(bot, mid, smoothstep(0.0,0.55,vUv.y));\n" +
            " col = mix(col, top, smoothstep(0.5,1.0,vUv.y));\n" +
            " float sun = 1.0 - smoothstep(0.0,0.42,distance(vUv, vec2(0.72,0.3)));\n" +
            " col += vec3(1.0,0.8,0.5)*sun*sun*0.55;\n" +
            " vec3 sky = texture(uTexSky, vUv).rgb;\n" +
            " col = mix(col, sky, 0.78);\n" +
            " frag = vec4(col,1.0);\n" +
            "}";

    static final String F_VIG =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "in vec2 vUv; out vec4 frag;\n" +
            "void main(){\n" +
            " float d = distance(vUv, vec2(0.5));\n" +
            " float a = smoothstep(0.42,0.95,d)*0.55;\n" +
            " frag = vec4(0.02,0.0,0.05,a);\n" +
            "}";

    static final String V_POINT =
            "#version 300 es\n" +
            "layout(location=0) in vec3 aPos;\n" +
            "layout(location=1) in vec3 aCol;\n" +
            "layout(location=2) in float aSize;\n" +
            "uniform mat4 uVP;\n" +
            "out vec3 vCol;\n" +
            "void main(){ vCol = aCol;\n" +
            " vec4 p = uVP*vec4(aPos,1.0);\n" +
            " gl_Position = p;\n" +
            " gl_PointSize = aSize*2.4/max(1.0,p.w); }";

    static final String F_POINT =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "in vec3 vCol; out vec4 frag;\n" +
            "void main(){\n" +
            " float d = length(gl_PointCoord - vec2(0.5));\n" +
            " float a = smoothstep(0.5,0.08,d);\n" +
            " frag = vec4(vCol, a*0.85);\n" +
            "}";

    static int compile(String vs, String fs) {
        int v = GLES30.glCreateShader(GLES30.GL_VERTEX_SHADER);
        GLES30.glShaderSource(v, vs);
        GLES30.glCompileShader(v);
        int f = GLES30.glCreateShader(GLES30.GL_FRAGMENT_SHADER);
        GLES30.glShaderSource(f, fs);
        GLES30.glCompileShader(f);
        int p = GLES30.glCreateProgram();
        GLES30.glAttachShader(p, v);
        GLES30.glAttachShader(p, f);
        GLES30.glLinkProgram(p);
        return p;
    }

    int buildMesh(float[] verts) {
        FloatBuffer fb = ByteBuffer.allocateDirect(verts.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        fb.put(verts).flip();
        int[] va = new int[1];
        GLES30.glGenVertexArrays(1, va, 0);
        int[] vb = new int[1];
        GLES30.glGenBuffers(1, vb, 0);
        GLES30.glBindVertexArray(va[0]);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vb[0]);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.length * 4, fb, GLES30.GL_STATIC_DRAW);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 36, 0);
        GLES30.glEnableVertexAttribArray(1);
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 36, 12);
        GLES30.glEnableVertexAttribArray(2);
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, 36, 24);
        GLES30.glBindVertexArray(0);
        return va[0];
    }

    // ---------- меши ----------

    static float[] cubeVerts() {
        float[][][] faces = {
                {{0, 0, 1}, {1, 0, 0}, {0, 1, 0}},
                {{0, 0, -1}, {-1, 0, 0}, {0, 1, 0}},
                {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}},
                {{-1, 0, 0}, {0, 0, 1}, {0, 1, 0}},
                {{0, 1, 0}, {1, 0, 0}, {0, 0, -1}},
                {{0, -1, 0}, {1, 0, 0}, {0, 0, 1}}};
        float[] out = new float[6 * 6 * 9];
        int o = 0;
        for (float[][] f : faces) {
            float[] n = f[0], u = f[1], v = f[2];
            float[][] corners = {
                    {n[0] - u[0] - v[0], n[1] - u[1] - v[1], n[2] - u[2] - v[2]},
                    {n[0] + u[0] - v[0], n[1] + u[1] - v[1], n[2] + u[2] - v[2]},
                    {n[0] + u[0] + v[0], n[1] + u[1] + v[1], n[2] + u[2] + v[2]},
                    {n[0] - u[0] + v[0], n[1] - u[1] + v[1], n[2] - u[2] + v[2]}};
            int[] tri = {0, 1, 2, 0, 2, 3};
            for (int t : tri) {
                float[] c = corners[t];
                o = vert(out, o, c, n);
            }
        }
        return out;
    }

    static float[] discVerts(int seg) {
        float[] out = new float[seg * 3 * 9];
        int o = 0;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg;
            double a1 = Math.PI * 2 * (i + 1) / seg;
            float[][] pts = {{0, 0, 0},
                    {(float) Math.cos(a0), 0, (float) Math.sin(a0)},
                    {(float) Math.cos(a1), 0, (float) Math.sin(a1)}};
            for (float[] p : pts) o = vert(out, o, p, new float[]{0, 1, 0});
        }
        return out;
    }

    // самса: сглаженный треугольный «пирожок»-пирамида
    static float[] samsaVerts() {
        int SEG = 48, RINGS = 18;
        float H = 1.02f;
        float[][][] pos = new float[RINGS + 1][SEG][3];
        float[][][] nor = new float[RINGS + 1][SEG][3];
        for (int r = 0; r <= RINGS; r++) {
            float v = (float) r / RINGS;
            float y = H * (float) Math.pow(v, 0.92);
            float profile = (float) Math.pow(1 - v, 0.6f);
            if (r == RINGS) profile = 0.1f;
            for (int s = 0; s < SEG; s++) {
                double th = Math.PI * 2 * s / SEG;
                float rad = (float) (0.62 + 0.38 * Math.cos(3 * th)) * profile;
                pos[r][s][0] = (float) Math.cos(th) * rad;
                pos[r][s][1] = y;
                pos[r][s][2] = (float) Math.sin(th) * rad;
            }
        }
        for (int r = 0; r < RINGS; r++) {
            for (int s = 0; s < SEG; s++) {
                int s2 = (s + 1) % SEG;
                float[] a = pos[r][s], b = pos[r][s2], c = pos[r + 1][s2], d = pos[r + 1][s];
                float[] n1 = normal(a, b, c);
                float[] n2 = normal(a, c, d);
                addN(nor[r][s], n1); addN(nor[r][s2], n1); addN(nor[r + 1][s2], n1);
                addN(nor[r][s], n2); addN(nor[r + 1][s2], n2); addN(nor[r + 1][s], n2);
            }
        }
        float[] out = new float[RINGS * SEG * 6 * 9];
        int o = 0;
        for (int r = 0; r < RINGS; r++) {
            for (int s = 0; s < SEG; s++) {
                int s2 = (s + 1) % SEG;
                o = vertSmooth(out, o, pos[r][s], nor[r][s], r);
                o = vertSmooth(out, o, pos[r][s2], nor[r][s2], r);
                o = vertSmooth(out, o, pos[r + 1][s2], nor[r + 1][s2], r + 1);
                o = vertSmooth(out, o, pos[r][s], nor[r][s], r);
                o = vertSmooth(out, o, pos[r + 1][s2], nor[r + 1][s2], r + 1);
                o = vertSmooth(out, o, pos[r + 1][s], nor[r + 1][s], r + 1);
            }
        }
        float[] real = new float[o];
        System.arraycopy(out, 0, real, 0, o);
        return real;
    }

    static void addN(float[] acc, float[] n) {
        acc[0] += n[0];
        acc[1] += n[1];
        acc[2] += n[2];
    }

    static int vertSmooth(float[] out, int o, float[] p, float[] nRaw, int ring) {
        float l = (float) Math.sqrt(nRaw[0] * nRaw[0] + nRaw[1] * nRaw[1] + nRaw[2] * nRaw[2]) + 0.0001f;
        out[o++] = p[0];
        out[o++] = p[1];
        out[o++] = p[2];
        out[o++] = nRaw[0] / l;
        out[o++] = nRaw[1] / l;
        out[o++] = nRaw[2] / l;
        float shade = 0.82f + 0.18f * (ring / 18f);
        out[o++] = shade * 1.02f;
        out[o++] = shade * 0.92f;
        out[o++] = shade * 0.8f;
        return o;
    }

    // открытый цилиндр без крышек — для стены арены (иначе крышка закрывает вид сверху)
    static float[] tubeVerts(int seg) {
        float[] out = new float[seg * 6 * 9];
        int o = 0;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg;
            double a1 = Math.PI * 2 * (i + 1) / seg;
            float x0 = (float) Math.cos(a0) * 0.5f, z0 = (float) Math.sin(a0) * 0.5f;
            float x1 = (float) Math.cos(a1) * 0.5f, z1 = (float) Math.sin(a1) * 0.5f;
            o = quad(out, o, new float[]{x0, -0.5f, z0}, new float[]{x1, -0.5f, z1},
                    new float[]{x1, 0.5f, z1}, new float[]{x0, 0.5f, z0});
        }
        return out;
    }

    static float[] cylVerts(int seg) {
        float[] out = new float[seg * 12 * 9];
        int o = 0;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg;
            double a1 = Math.PI * 2 * (i + 1) / seg;
            float x0 = (float) Math.cos(a0) * 0.5f, z0 = (float) Math.sin(a0) * 0.5f;
            float x1 = (float) Math.cos(a1) * 0.5f, z1 = (float) Math.sin(a1) * 0.5f;
            o = quad(out, o, new float[]{x0, -0.5f, z0}, new float[]{x1, -0.5f, z1},
                    new float[]{x1, 0.5f, z1}, new float[]{x0, 0.5f, z0});
            o = tri(out, o, new float[]{0, 0.5f, 0}, new float[]{x1, 0.5f, z1}, new float[]{x0, 0.5f, z0}, new float[]{0, 1, 0});
            o = tri(out, o, new float[]{0, -0.5f, 0}, new float[]{x0, -0.5f, z0}, new float[]{x1, -0.5f, z1}, new float[]{0, -1, 0});
        }
        return out;
    }

    static int quad(float[] out, int o, float[] a, float[] b, float[] c, float[] d) {
        float[] n = normal(a, b, c);
        o = vert(out, o, a, n);
        o = vert(out, o, b, n);
        o = vert(out, o, c, n);
        o = vert(out, o, a, n);
        o = vert(out, o, c, n);
        o = vert(out, o, d, n);
        return o;
    }

    static int tri(float[] out, int o, float[] a, float[] b, float[] c, float[] n) {
        o = vert(out, o, a, n);
        o = vert(out, o, b, n);
        o = vert(out, o, c, n);
        return o;
    }

    static float[] normal(float[] a, float[] b, float[] c) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
        float vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        float nx = uy * vz - uz * vy;
        float ny = uz * vx - ux * vz;
        float nz = ux * vy - uy * vx;
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz) + 0.0001f;
        return new float[]{nx / l, ny / l, nz / l};
    }

    static int vert(float[] out, int o, float[] p, float[] n) {
        out[o++] = p[0];
        out[o++] = p[1];
        out[o++] = p[2];
        out[o++] = n[0];
        out[o++] = n[1];
        out[o++] = n[2];
        out[o++] = 1;
        out[o++] = 1;
        out[o++] = 1;
        return o;
    }

    static float[] torusVerts(int seg, int ring, float R, float r) {
        float[] out = new float[seg * ring * 6 * 9];
        int o = 0;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            for (int j = 0; j < ring; j++) {
                double b0 = Math.PI * 2 * j / ring, b1 = Math.PI * 2 * (j + 1) / ring;
                double[] aa = {a0, a1, a1, a0};
                double[] bb = {b0, b0, b1, b1};
                float[][] p = new float[4][3];
                for (int k = 0; k < 4; k++) {
                    double A = aa[k], B = bb[k];
                    float cx = (float) (Math.cos(A) * R), cz = (float) (Math.sin(A) * R);
                    float nx = (float) (Math.cos(A) * Math.cos(B));
                    float ny = (float) Math.sin(B);
                    float nz = (float) (Math.sin(A) * Math.cos(B));
                    p[k] = new float[]{cx + nx * r, ny * r, cz + nz * r};
                }
                o = quad(out, o, p[0], p[1], p[2], p[3]);
            }
        }
        return out;
    }

    static float[] sphereVerts(int lat, int lon) {
        float[] out = new float[lat * lon * 6 * 9];
        int o = 0;
        for (int i = 0; i < lat; i++) {
            double th0 = Math.PI * i / lat;
            double th1 = Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double ph0 = Math.PI * 2 * j / lon;
                double ph1 = Math.PI * 2 * (j + 1) / lon;
                float[][] p = new float[4][3];
                double[][] sph = {{th0, ph0}, {th0, ph1}, {th1, ph1}, {th1, ph0}};
                for (int k = 0; k < 4; k++) {
                    double th = sph[k][0], ph = sph[k][1];
                    p[k][0] = (float) (Math.sin(th) * Math.cos(ph)) * 0.5f;
                    p[k][1] = (float) Math.cos(th) * 0.5f;
                    p[k][2] = (float) (Math.sin(th) * Math.sin(ph)) * 0.5f;
                }
                o = quadN(out, o, p[0], p[1], p[2], p[3]);
            }
        }
        return out;
    }

    static int quadN(float[] out, int o, float[] a, float[] b, float[] c, float[] d) {
        o = vertN(out, o, a);
        o = vertN(out, o, b);
        o = vertN(out, o, c);
        o = vertN(out, o, a);
        o = vertN(out, o, c);
        o = vertN(out, o, d);
        return o;
    }

    static int vertN(float[] out, int o, float[] p) {
        float l = (float) Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]) + 0.0001f;
        out[o++] = p[0];
        out[o++] = p[1];
        out[o++] = p[2];
        out[o++] = p[0] / l;
        out[o++] = p[1] / l;
        out[o++] = p[2] / l;
        out[o++] = 1;
        out[o++] = 1;
        out[o++] = 1;
        return o;
    }

    static float[] quadVerts() {
        return new float[]{
                -1, -1, 0, 0, 1, 0, 1, 1, 1,
                1, -1, 0, 0, 1, 0, 1, 1, 1,
                1, 1, 0, 0, 1, 0, 1, 1, 1,
                -1, -1, 0, 0, 1, 0, 1, 1, 1,
                1, 1, 0, 0, 1, 0, 1, 1, 1,
                -1, 1, 0, 0, 1, 0, 1, 1, 1};
    }

    static float[] digitQuadVerts() {
        return new float[]{
                -0.5f, 0, -0.5f, 0, 1, 0, 0, 1, 0,
                0.5f, 0, -0.5f, 0, 1, 0, 1, 1, 0,
                0.5f, 0, 0.5f, 0, 1, 0, 1, 0, 0,
                -0.5f, 0, -0.5f, 0, 1, 0, 0, 1, 0,
                0.5f, 0, 0.5f, 0, 1, 0, 1, 0, 0,
                -0.5f, 0, 0.5f, 0, 1, 0, 0, 0, 0};
    }

    // ---------- матрицы ----------

    static float[] identity() {
        float[] m = new float[16];
        m[0] = m[5] = m[10] = m[15] = 1;
        return m;
    }

    static float[] multiply(float[] a, float[] b) {
        float[] r = new float[16];
        for (int i = 0; i < 4; i++)
            for (int j = 0; j < 4; j++)
                r[i * 4 + j] = a[j] * b[i * 4] + a[4 + j] * b[i * 4 + 1] + a[8 + j] * b[i * 4 + 2] + a[12 + j] * b[i * 4 + 3];
        return r;
    }

    static void perspective(float[] m, float fovY, float aspect, float near, float far) {
        float f = (float) (1.0 / Math.tan(Math.toRadians(fovY) / 2));
        for (int i = 0; i < 16; i++) m[i] = 0;
        m[0] = f / aspect;
        m[5] = f;
        m[10] = (far + near) / (near - far);
        m[11] = -1;
        m[14] = 2 * far * near / (near - far);
    }

    static void lookAt(float[] m, float ex, float ey, float ez,
                       float cx, float cy, float cz, float ux, float uy, float uz) {
        float zx = ex - cx, zy = ey - cy, zz = ez - cz;
        float zl = (float) Math.sqrt(zx * zx + zy * zy + zz * zz) + 0.0001f;
        zx /= zl;
        zy /= zl;
        zz /= zl;
        float xx = uy * zz - uz * zy;
        float xy = uz * zx - ux * zz;
        float xz = ux * zy - uy * zx;
        float xl = (float) Math.sqrt(xx * xx + xy * xy + xz * xz) + 0.0001f;
        xx /= xl;
        xy /= xl;
        xz /= xl;
        float yx = zy * xz - zz * xy;
        float yy = zz * xx - zx * xz;
        float yz = zx * xy - zy * xx;
        m[0] = xx;
        m[1] = yx;
        m[2] = zx;
        m[3] = 0;
        m[4] = xy;
        m[5] = yy;
        m[6] = zy;
        m[7] = 0;
        m[8] = xz;
        m[9] = yz;
        m[10] = zz;
        m[11] = 0;
        m[12] = -(xx * ex + xy * ey + xz * ez);
        m[13] = -(yx * ex + yy * ey + yz * ez);
        m[14] = -(zx * ex + zy * ey + zz * ez);
        m[15] = 1;
    }

    static float[] trs(float x, float y, float z, float rotY, float s) {
        float[] m = identity();
        m[12] = x;
        m[13] = y;
        m[14] = z;
        float c = (float) Math.cos(rotY), si = (float) Math.sin(rotY);
        m[0] = c * s;
        m[2] = -si * s;
        m[5] = s;
        m[8] = si * s;
        m[10] = c * s;
        return m;
    }

    static void scale(float[] m, float sx, float sy, float sz) {
        m[0] *= sx;
        m[4] *= sx;
        m[8] *= sx;
        m[1] *= sy;
        m[5] *= sy;
        m[9] *= sy;
        m[2] *= sz;
        m[6] *= sz;
        m[10] *= sz;
    }

    static void rotateX(float[] m, float a) {
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        for (int col = 0; col < 4; col++) {
            float y = m[col * 4 + 1], z = m[col * 4 + 2];
            m[col * 4 + 1] = y * c - z * s;
            m[col * 4 + 2] = y * s + z * c;
        }
    }
}
