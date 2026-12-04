package lol.purple.samsa;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

public class JoystickView extends View {
    public Game game;

    float lcx, lcy, rcx, rcy, rad;
    float ltx, lty, rtx, rty;
    int lId = -1, rId = -1;
    boolean lAct = false, rAct = false;
    float smInX, smInZ, smAimX, smAimZ; // сглаженный ввод
    long lastTouch = 0;

    Paint pRing, pBase, pThumb, pGlow, pIcon;
    final RadialGradient[] shCache = new RadialGradient[2];
    final float[] shX = new float[2], shY = new float[2], shR = new float[2];
    final int[] shCol = new int[2];
    public static int leftColor = 0xFF3FA9FF, rightColor = 0xFFFF7043;

    public JoystickView(Context c, Game g) {
        super(c);
        game = g;
        pRing = new Paint(Paint.ANTI_ALIAS_FLAG);
        pRing.setStyle(Paint.Style.STROKE);
        pBase = new Paint(Paint.ANTI_ALIAS_FLAG);
        pThumb = new Paint(Paint.ANTI_ALIAS_FLAG);
        pGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        pIcon = new Paint(Paint.ANTI_ALIAS_FLAG);
        pIcon.setTextAlign(Paint.Align.CENTER);
        setClickable(true);
    }

    float dpx(float v) { return v * getResources().getDisplayMetrics().density; }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        rad = Math.min(w * 0.172f, h * 0.098f);
        lcx = w * 0.225f;
        rcx = w * 0.775f;
        lcy = rcy = h - rad - dpx(64);
        ltx = lcx; lty = lcy; rtx = rcx; rty = rcy;
    }

    boolean active() {
        return game != null && game.running && !game.paused && !game.dead;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!active()) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int i = e.getActionIndex();
                float x = e.getX(i), y = e.getY(i);
                int id = e.getPointerId(i);
                if (x < getWidth() / 2f && lId == -1) {
                    lId = id; lAct = true;
                    moveThumb(x, y, true);
                } else if (x >= getWidth() / 2f && rId == -1) {
                    rId = id; rAct = true;
                    moveThumb(x, y, false);
                }
                pushGame();
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                for (int i = 0; i < e.getPointerCount(); i++) {
                    int id = e.getPointerId(i);
                    if (id == lId) moveThumb(e.getX(i), e.getY(i), true);
                    else if (id == rId) moveThumb(e.getX(i), e.getY(i), false);
                }
                pushGame();
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                int id = e.getPointerId(e.getActionIndex());
                if (id == lId) { lId = -1; lAct = false; }
                if (id == rId) { rId = -1; rAct = false; }
                pushGame();
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                lId = rId = -1;
                lAct = rAct = false;
                pushGame();
                invalidate();
                return true;
            }
        }
        return super.onTouchEvent(e);
    }

    void moveThumb(float x, float y, boolean left) {
        float cx = left ? lcx : rcx, cy = left ? lcy : rcy;
        float dx = x - cx, dy = y - cy;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        float max = rad * 1.02f;
        if (d > max) { dx = dx / d * max; dy = dy / d * max; }
        if (left) { ltx = cx + dx; lty = cy + dy; }
        else { rtx = cx + dx; rty = cy + dy; }
        lastTouch = System.currentTimeMillis();
    }

    void pushGame() {
        if (game == null) return;
        float max = rad * 1.02f;
        float tInX = 0, tInZ = 0, tAimX = 0, tAimZ = 0;
        if (lAct) {
            tInX = (ltx - lcx) / max * 1.14f;
            tInZ = (lty - lcy) / max * 1.14f;
        }
        if (rAct) {
            tAimX = (rtx - rcx) / max * 1.14f;
            tAimZ = (rty - rcy) / max * 1.14f;
        }
        // мягкий дедзон: центр не дёргается
        float dz = 0.14f;
        float mI = (float) Math.sqrt(tInX * tInX + tInZ * tInZ);
        if (mI < dz) { tInX = 0; tInZ = 0; }
        else { float kI = (mI - dz) / (1 - dz) / mI; tInX *= kI; tInZ *= kI; }
        float mA = (float) Math.sqrt(tAimX * tAimX + tAimZ * tAimZ);
        if (mA < dz) { tAimX = 0; tAimZ = 0; }
        else { float kA = (mA - dz) / (1 - dz) / mA; tAimX *= kA; tAimZ *= kA; }
        // сглаживание при касании; БЕЗ касания — полный сброс (анти-дрейф)
        float k = 0.5f;
        if (lAct) {
            smInX += (clamp(tInX) - smInX) * k;
            smInZ += (clamp(tInZ) - smInZ) * k;
        } else {
            smInX = 0; smInZ = 0;
        }
        if (rAct) {
            smAimX += (clamp(tAimX) - smAimX) * k;
            smAimZ += (clamp(tAimZ) - smAimZ) * k;
        } else {
            smAimX = 0; smAimZ = 0;
        }
        game.inX = smInX;
        game.inZ = smInZ;
        game.aimX = smAimX;
        game.aimZ = smAimZ;
    }

    static float clamp(float v) {
        return Math.max(-1f, Math.min(1f, v));
    }

    @Override
    protected void onDraw(Canvas cv) {
        super.onDraw(cv);
        long t = System.currentTimeMillis();
        boolean moving = false;
        if (!lAct && (Math.abs(ltx - lcx) > 1 || Math.abs(lty - lcy) > 1)) {
            ltx += (lcx - ltx) * 0.38f;
            lty += (lcy - lty) * 0.38f;
            moving = true;
        }
        if (!rAct && (Math.abs(rtx - rcx) > 1 || Math.abs(rty - rcy) > 1)) {
            rtx += (rcx - rtx) * 0.38f;
            rty += (rcy - rty) * 0.38f;
            moving = true;
        }
        drawStick(cv, lcx, lcy, ltx, lty, lAct, leftColor, t, true);
        drawStick(cv, rcx, rcy, rtx, rty, rAct, rightColor, t, false);
        if (moving || lAct || rAct) postInvalidateOnAnimation();
    }

    void drawStick(Canvas cv, float cx, float cy, float tx, float ty,
                   boolean act, int col, long t, boolean left) {
        float pulse = act ? (float) (Math.sin(t * 0.006) * 0.5 + 0.5) : 0f;
        pGlow.setColor(col);
        pGlow.setAlpha((int) (36 + pulse * 46));
        cv.drawCircle(cx, cy, rad * (1.12f + pulse * 0.07f), pGlow);
        pRing.setColor(col);
        pRing.setAlpha(act ? 235 : 150);
        pRing.setStrokeWidth(dpx(3.2f));
        cv.drawCircle(cx, cy, rad, pRing);
        pBase.setColor(Color.BLACK);
        pBase.setAlpha(act ? 64 : 40);
        cv.drawCircle(cx, cy, rad, pBase);
        pRing.setStrokeWidth(dpx(1.6f));
        pRing.setAlpha(act ? 130 : 70);
        for (int k = 0; k < 8; k++) {
            double a = Math.PI * 2 * k / 8 + Math.PI / 8;
            cv.drawLine((float) (cx + Math.cos(a) * rad * 0.78f),
                    (float) (cy + Math.sin(a) * rad * 0.78f),
                    (float) (cx + Math.cos(a) * rad * 0.97f),
                    (float) (cy + Math.sin(a) * rad * 0.97f),
                    pRing);
        }
        float tr = rad * (act ? 0.46f : 0.42f);
        Shader old = pThumb.getShader();
        int ci = left ? 0 : 1;
        if (shCache[ci] == null || shCol[ci] != col || Math.abs(tx - shX[ci]) > 1.5f
                || Math.abs(ty - shY[ci]) > 1.5f || Math.abs(tr - shR[ci]) > 0.5f) {
            shX[ci] = tx; shY[ci] = ty; shR[ci] = tr; shCol[ci] = col;
            shCache[ci] = new RadialGradient(tx - tr * 0.3f, ty - tr * 0.35f, tr * 1.35f,
                    new int[]{lighten(col), col, darken(col)},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        }
        pThumb.setShader(shCache[ci]);
        cv.drawCircle(tx, ty, tr, pThumb);
        pThumb.setShader(old);
        pIcon.setColor(Color.WHITE);
        pIcon.setAlpha(act ? 235 : 165);
        pIcon.setTextSize(rad * (left ? 0.42f : 0.42f));
        cv.drawText(left ? "\u25B2" : "\u25CE", tx, ty + rad * 0.15f, pIcon);
        pIcon.setTextSize(rad * 0.21f);
        pIcon.setAlpha(act ? 200 : 110);
        cv.drawText(left ? "\u0425\u041E\u0414" : "\u041E\u0413\u041E\u041D\u042C", cx, cy + rad + dpx(13), pIcon);
    }

    static int lighten(int c) {
        int r = Math.min(255, ((c >> 16) & 255) + 70);
        int g = Math.min(255, ((c >> 8) & 255) + 70);
        int b = Math.min(255, (c & 255) + 70);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static int darken(int c) {
        int r = ((c >> 16) & 255) * 6 / 10;
        int g = ((c >> 8) & 255) * 6 / 10;
        int b = (c & 255) * 6 / 10;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
