package lol.purple.samsa;

import android.opengl.GLES30;
import android.opengl.GLSurfaceView;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.List;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class Renderer implements GLSurfaceView.Renderer {

    public Game game;

    int progLit, progSky, progPoint, progVig;
    static int progCurrent;

    int vaoCube, vaoDisc, vaoSamsa, vaoSphere, vaoCyl, vaoQuad;
    int cubeN, discN, samsaN, sphereN, cylN;
    int pointVao, pointVbo;
    FloatBuffer pointData;
    static final int MAX_PARTS = 900;

    float[] proj = new float[16];
    float[] view = new float[16];

    // текстуры (assets/textures)
    static android.content.res.AssetManager assets;
    int progTex;
    int texWhite, texFloor, texWall, texSky, texSamsa;
    int texMetal, texGold, texNeon, texIce, texFire;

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

        android.graphics.Bitmap wb = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888);
        wb.setPixel(0, 0, 0xFFFFFFFF);
        texWhite = makeTex(wb, false);
        wb.recycle();
        texFloor = loadTex("floor.png", true);
        texWall = loadTex("wall.png", true);
        texSky = loadTex("sky.png", false);
        texSamsa = loadTex("samsa.png", true);
        texMetal = loadTex("metal.png", true);
        texGold = loadTex("gold.png", true);
        texNeon = loadTex("neon.png", true);
        texIce = loadTex("ice.png", true);
        texFire = loadTex("fire.png", true);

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
        float[] cy = cylVerts(28);
        vaoCyl = buildMesh(cy);
        cylN = cy.length / 9;
        float[] q = quadVerts();
        vaoQuad = buildMesh(q);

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
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        GLES30.glViewport(0, 0, w, h);
        perspective(proj, 68f, (float) w / Math.max(1, h), 0.08f, 140f);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        if (game != null) game.update(0.016f);

        // камера от первого лица
        float bob = game != null ? (float) Math.sin(game.bobPhase) * 0.045f : 0;
        float shake = game != null ? game.shake : 0;
        float ex = game.px + (float) Math.sin(System.currentTimeMillis() * 0.05) * shake * 0.22f;
        float ey = (game != null ? game.eyeY : 1.62f) + bob;
        float ez = game.pz + (float) Math.cos(System.currentTimeMillis() * 0.043) * shake * 0.22f;
        float yaw = game != null ? game.yaw : 0;
        float pitch = game != null ? game.pitch : 0;
        float cp = (float) Math.cos(pitch);
        float fx = (float) Math.sin(yaw) * cp;
        float fy = (float) Math.sin(pitch);
        float fz = (float) Math.cos(yaw) * cp;
        lookAt(view, ex, ey, ez, ex + fx, ey + fy, ez + fz, 0, 1, 0);

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
        drawSky();

        float[] vp = multiply(proj, view);

        // пол арены
        setLit(vp);
        float[] floor = identity();
        scale(floor, 15.4f, 1, 15.4f);
        drawMeshTex(vaoDisc, discN, vp, floor, 1, 1, 1, 0, 0, 0.15f, texFloor, ex, ey, ez);

        // стена по кругу
        float[] wall = trs(0, 1.7f, 0, 0, 1);
        scale(wall, 27.6f, 3.4f, 27.6f);
        drawMeshTex(vaoCyl, cylN, vp, wall, 0.94f, 0.92f, 1f, 0.22f, 1, 0.22f, texWall, ex, ey, ez);

        // колонны
        for (int ci = 0; ci < 8; ci++) {
            double ca = Math.PI * 2 * ci / 8 + 0.39;
            float[] pm = trs((float) Math.cos(ca) * 9.7f, 1.75f, (float) Math.sin(ca) * 9.7f, 0, 1);
            scale(pm, 1.55f, 3.5f, 1.55f);
            drawMeshTex(vaoCyl, cylN, vp, pm, 1, 1, 1, 0.18f, 1, 0.35f, texWall, ex, ey, ez);
        }

        if (game != null) drawWorld(vp, ex, ey, ez);

        drawParticles(vp);
        if (game != null && game.running && !game.dead) drawViewModel();
        drawVignette();
    }

    void setLit(float[] vp) {
        GLES30.glUseProgram(progLit);
        progCurrent = progLit;
    }

    void drawWorld(float[] vp, float ex, float ey, float ez) {
        // тени
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        GLES30.glDepthMask(false);
        drawMesh(vaoDisc, discN, vp, shadowMat(game.px, game.pz, 0.8f), 0.05f, 0.03f, 0.08f, 0, 0, 0, ex, ey, ez);
        for (Game.Samsa s : game.samsas) {
            drawMesh(vaoDisc, discN, vp, shadowMat(s.x, s.z, s.rad * 1.3f), 0.05f, 0.03f, 0.08f, 0, 0, 0, ex, ey, ez);
        }
        GLES30.glDepthMask(true);
        GLES30.glDisable(GLES30.GL_BLEND);

        // самсы
        for (Game.Samsa s : game.samsas) drawSamsa(vp, s, ex, ey, ez);

        // монеты
        for (Game.Coin c : game.coins) {
            float[] m = trs(c.x, c.y, c.z, (float) (System.currentTimeMillis() * 0.003), 0.24f);
            scale(m, 1, 0.3f, 1);
            drawMesh(vaoCyl, cylN, vp, m, 1f, 0.82f, 0.25f, 0.35f, 0, 0, ex, ey, ez);
        }

        // трассеры
        if (!game.tracers.isEmpty()) {
            pointData.clear();
            int n = 0;
            for (Game.Tracer t : game.tracers) {
                for (int i = 0; i < 4 && n < MAX_PARTS; i++, n++) {
                    float f = i / 3f;
                    pointData.put(t.x0 + (t.x1 - t.x0) * f).put(t.y0 + (t.y1 - t.y0) * f).put(t.z0 + (t.z1 - t.z0) * f)
                            .put(1f).put(0.9f).put(0.55f).put(22f * t.life);
                }
            }
            if (n > 0) drawPoints(vp, n);
        }
    }

    float[] shadowMat(float x, float z, float rad) {
        float[] m = trs(x, 0.02f, z, 0, rad);
        return m;
    }

    void drawSamsa(float[] vp, Game.Samsa s, float ex, float ey, float ez) {
        float bounce = (float) Math.abs(Math.sin(s.hop)) * 0.42f;
        float flash = Math.max(0, s.flash);
        float r = 0.93f + flash * 0.5f;
        float g = 0.63f - flash * 0.32f;
        float b = 0.26f - flash * 0.1f;
        if (s.type == 1) { r = 0.95f; g = 0.36f; b = 0.28f; }
        if (s.type == 2) { r = 0.72f; g = 0.5f; b = 0.22f; }
        if (s.type == 3) { r = 1f; g = 0.85f; b = 0.3f; }
        if (s.type == 4) { r = 0.85f; g = 0.3f; b = 0.5f; }
        float[] m = trs(s.x, bounce + s.rad * 0.5f, s.z, s.rot, s.rad);
        scale(m, 1, 0.9f, 1);
        drawMeshTex(vaoSamsa, samsaN, vp, m, r, g, b, s.type == 3 ? 0.35f : 0.04f, 1, 2.4f, texSamsa, ex, ey, ez);
        // глаза (смотрят на игрока)
        float dx = ex - s.x, dz = ez - s.z;
        float dl = (float) Math.sqrt(dx * dx + dz * dz) + 0.001f;
        float ux = dx / dl, uz = dz / dl;
        float sx = -uz, sz = ux;
        for (int side = -1; side <= 1; side += 2) {
            float eX = s.x + ux * s.rad * 0.55f + sx * side * s.rad * 0.34f;
            float eZ = s.z + uz * s.rad * 0.55f + sz * side * s.rad * 0.34f;
            float eY = bounce + s.rad * 1.02f;
            drawMesh(vaoSphere, sphereN, vp, trs(eX, eY, eZ, 0, s.rad * 0.17f), 0.07f, 0.04f, 0.05f, 0, 0, 0, ex, ey, ez);
            drawMesh(vaoSphere, sphereN, vp, trs(eX + ux * s.rad * 0.1f, eY + s.rad * 0.13f, eZ + uz * s.rad * 0.1f, 0, s.rad * 0.05f), 1f, 1f, 1f, 0.4f, 0, 0, ex, ey, ez);
        }
        if (s.type == 4 && s.hp < s.hpMax) {
            float frac = s.hp / s.hpMax;
            float[] bar = trs(s.x, bounce + s.rad * 2.1f, s.z, 0, 1);
            scale(bar, 1.8f * frac, 0.09f, 0.09f);
            drawMesh(vaoCube, cubeN, vp, bar, 0.95f, 0.25f, 0.35f, 0.4f, 0, 0, ex, ey, ez);
        }
    }

    // ---------- вид от первого лица: оружие в руках ----------

    void drawViewModel() {
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT);
        float[] pvm = new float[16];
        float aspect = proj[5] / proj[0];
        perspective(pvm, 58f, Math.max(1.15f, aspect), 0.05f, 20f);
        float[] vv = identity();

        float kick = game.viewKick;
        float sway = (float) Math.sin(game.bobPhase) * 0.012f;
        float swayY = (float) Math.abs(Math.cos(game.bobPhase * 0.5)) * 0.01f;
        float ox = 0.25f + sway, oy = -0.24f + swayY - kick * 0.03f, oz = -0.55f + kick * 0.06f;

        int skin = Game.skinColor(game.wskin);
        float sr = ((skin >> 16) & 0xFF) / 255f;
        float sg = ((skin >> 8) & 0xFF) / 255f;
        float sb2 = (skin & 0xFF) / 255f;

        float[] vp = multiply(pvm, vv);
        setLit(vp);
        float ex = 0, ey = 0, ez = 0;

        String w = game.weapon;
        int stx = skinTex();
        // рука-держатель
        drawMesh(vaoCyl, cylN, vp, compose(ox + 0.02f, oy - 0.16f, oz + 0.12f, -1.2f, 0.25f, 0.055f, 0.34f, 0.055f),
                0.55f, 0.42f, 0.34f, 0, 0, 0, ex, ey, ez);

        if (w.equals("spoon")) {
            drawMeshTex(vaoCyl, cylN, vp, compose(ox, oy, oz, -1.45f, 0, 0.035f, 0.52f, 0.035f), sr, sg, sb2, 0.12f, 1, 3.2f, stx, ex, ey, ez);
            float[] bowl = compose(ox - 0.03f, oy + 0.19f, oz - 0.16f, -1.45f, 0, 0.085f, 0.16f, 0.11f);
            drawMeshTex(vaoSphere, sphereN, vp, bowl, sr, sg, sb2, 0.18f, 1, 3.2f, stx, ex, ey, ez);
        } else if (w.equals("samsagun")) {
            drawMeshTex(vaoCube, cubeN, vp, compose(ox, oy, oz, 0, 0, 0.13f, 0.12f, 0.34f), sr, sg, sb2, 0.12f, 1, 3.2f, stx, ex, ey, ez);
            drawMesh(vaoCyl, cylN, vp, compose(ox, oy + 0.03f, oz - 0.3f, -1.5708f, 0, 0.05f, 0.3f, 0.05f), 0.35f, 0.32f, 0.38f, 0.1f, 0, 0, ex, ey, ez);
            drawMeshTex(vaoSamsa, samsaN, vp, compose(ox, oy + 0.17f, oz - 0.05f, 0, 1f, 0.11f, 0.11f, 0.11f), 0.93f, 0.63f, 0.26f, 0.15f, 1, 4.0f, texSamsa, ex, ey, ez);
        } else if (w.equals("dough")) {
            drawMeshTex(vaoCyl, cylN, vp, compose(ox, oy, oz, -1.45f, 0, 0.085f, 0.55f, 0.085f), sr, sg, sb2, 0.1f, 1, 3.2f, stx, ex, ey, ez);
            drawMesh(vaoSphere, sphereN, vp, compose(ox + 0.02f, oy + 0.14f, oz + 0.1f, 0, 0, 0.11f, 0.11f, 0.11f), 0.95f, 0.87f, 0.62f, 0.12f, 1, 0, ex, ey, ez);
        } else if (w.equals("minigun")) {
            for (int i = 0; i < 4; i++) {
                double a = Math.PI / 2 * i;
                drawMeshTex(vaoCyl, cylN, vp,
                        compose(ox + (float) Math.cos(a) * 0.055f, oy + 0.04f + (float) Math.sin(a) * 0.055f, oz - 0.22f, -1.5708f, 0, 0.032f, 0.42f, 0.032f),
                        sr, sg, sb2, 0.12f, 1, 3.2f, stx, ex, ey, ez);
            }
            drawMesh(vaoCube, cubeN, vp, compose(ox, oy, oz + 0.12f, 0, 0, 0.14f, 0.13f, 0.2f), 0.3f, 0.3f, 0.36f, 0.08f, 0, 0, ex, ey, ez);
        } else {
            // вилка
            drawMeshTex(vaoCyl, cylN, vp, compose(ox, oy, oz, -1.42f, 0, 0.032f, 0.5f, 0.032f), sr, sg, sb2, 0.14f, 1, 3.2f, stx, ex, ey, ez);
            drawMeshTex(vaoCube, cubeN, vp, compose(ox, oy + 0.155f, oz - 0.115f, -1.42f, 0, 0.075f, 0.028f, 0.1f), sr, sg, sb2, 0.14f, 1, 3.2f, stx, ex, ey, ez);
            for (int i = -1; i <= 1; i++) {
                if (i == 0) continue;
                drawMeshTex(vaoCyl, cylN, vp, compose(ox + i * 0.035f, oy + 0.235f, oz - 0.175f, -1.42f, 0, 0.011f, 0.16f, 0.011f), sr, sg, sb2, 0.2f, 1, 3.2f, stx, ex, ey, ez);
            }
            drawMeshTex(vaoCyl, cylN, vp, compose(ox, oy + 0.235f, oz - 0.175f, -1.42f, 0, 0.011f, 0.16f, 0.011f), sr, sg, sb2, 0.2f, 1, 3.2f, stx, ex, ey, ez);
        }

        // вспышка выстрела
        if (game.muzzleT > 0) {
            float mz = game.muzzleT;
            GLES30.glEnable(GLES30.GL_BLEND);
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE);
            drawMesh(vaoSphere, sphereN, vp, compose(ox, oy + 0.04f, oz - 0.62f, 0, 0, 0.14f * mz + 0.05f, 0.14f * mz + 0.05f, 0.14f * mz + 0.05f), 1f, 0.85f, 0.4f, 0.9f, 0, 0, ex, ey, ez);
            GLES30.glDisable(GLES30.GL_BLEND);
        }
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT);
    }

    static float[] compose(float x, float y, float z, float rotX, float rotY, float sx, float sy, float sz) {
        float[] m = trs(x, y, z, rotY, 1);
        rotateX(m, rotX);
        scale(m, sx, sy, sz);
        return m;
    }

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
        List<Game.Part> parts = game.parts;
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
            "uniform float uSesame; uniform float uPlate; uniform float uTime;\n" +
            "uniform vec3 uFog; uniform float uFogD;\n" +
            "out vec4 frag;\n" +
            "float hash(vec2 p){ return fract(sin(dot(p, vec2(127.1,311.7)))*43758.5453); }\n" +
            "void main(){\n" +
            " vec3 N = normalize(vNor);\n" +
            " vec3 L = normalize(vec3(0.45,0.85,0.35));\n" +
            " vec3 V = normalize(uCam - vWorld);\n" +
            " float diff = max(dot(N,L),0.0);\n" +
            " vec3 H = normalize(L+V);\n" +
            " float spec = pow(max(dot(N,H),0.0), 46.0);\n" +
            " float fres = pow(1.0-max(dot(N,V),0.0), 2.6);\n" +
            " vec3 base = uColor * vCol;\n" +
            " if(uSesame>0.5){\n" +
            "   float h = hash(floor(vWorld.xz*9.0)+floor(vWorld.yy*9.0));\n" +
            "   if(h>0.78) base = mix(base, vec3(0.97,0.93,0.8), 0.9);\n" +
            "   base *= 1.0 + 0.09*sin(vWorld.x*5.0+vWorld.z*4.0);\n" +
            "   base = mix(base, vec3(0.55,0.72,0.3), smoothstep(0.4,0.5,abs(sin(vWorld.y*9.0)))*0.12);\n" +
            " }\n" +
            " if(uPlate>0.5){\n" +
            "   float r = length(vWorld.xz);\n" +
            "   float ring = sin(r*2.4)*0.5+0.5;\n" +
            "   float ang = atan(vWorld.z, vWorld.x);\n" +
            "   float orn = sin(ang*22.0 + sin(r*3.0)*2.0)*0.5+0.5;\n" +
            "   vec3 white = vec3(0.94,0.95,0.99);\n" +
            "   vec3 blue = vec3(0.15,0.36,0.6);\n" +
            "   vec3 green = vec3(0.2,0.52,0.4);\n" +
            "   vec3 pat = white;\n" +
            "   pat = mix(pat, blue, smoothstep(0.72,0.95,orn)*smoothstep(0.35,0.95,ring));\n" +
            "   pat = mix(pat, green, smoothstep(0.45,0.55,abs(sin(r*4.5)))*0.22);\n" +
            "   pat = mix(pat, white, smoothstep(2.6,1.2,r));\n" +
            "   base = pat;\n" +
            "   if(r>10.6) base = mix(pat, vec3(0.22,0.17,0.27), smoothstep(10.6,11.6,r));\n" +
            " }\n" +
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

    // самса: сглаженный треугольный «пирожок» с куполом
    static float[] samsaVerts() {
        int SEG = 56, RINGS = 16;
        float[][][] pos = new float[RINGS + 1][SEG][3];
        float[][][] nor = new float[RINGS + 1][SEG][3];
        for (int r = 0; r <= RINGS; r++) {
            float v = (float) r / RINGS;
            float y = (float) Math.sin(v * Math.PI / 2) * 0.66f;
            float scale = (float) Math.cos(v * Math.PI / 2 * 0.85);
            if (r == RINGS) scale = 0.14f;
            for (int s = 0; s < SEG; s++) {
                double th = Math.PI * 2 * s / SEG;
                float rad = (float) (1.0 - 0.17 * Math.cos(3 * th));
                pos[r][s][0] = (float) Math.cos(th) * rad * scale;
                pos[r][s][1] = y;
                pos[r][s][2] = (float) Math.sin(th) * rad * scale;
            }
        }
        // накопление нормалей по граням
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
        float shade = 0.82f + 0.18f * (ring / 16f);
        out[o++] = shade * 1.02f;
        out[o++] = shade * 0.92f;
        out[o++] = shade * 0.8f;
        return o;
    }

    static float[] cylVerts(int seg) {
        // цилиндр вдоль Y, радиус 0.5, высота 1
        float[] out = new float[seg * 12 * 9];
        int o = 0;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg;
            double a1 = Math.PI * 2 * (i + 1) / seg;
            float x0 = (float) Math.cos(a0) * 0.5f, z0 = (float) Math.sin(a0) * 0.5f;
            float x1 = (float) Math.cos(a1) * 0.5f, z1 = (float) Math.sin(a1) * 0.5f;
            // бок
            o = quad(out, o, new float[]{x0, -0.5f, z0}, new float[]{x1, -0.5f, z1},
                    new float[]{x1, 0.5f, z1}, new float[]{x0, 0.5f, z0});
            // крышки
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
