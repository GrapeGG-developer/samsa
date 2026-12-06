package lol.purple.samsa;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

public class JoystickView extends View {
    public Game game;

    float lcx, lcy, rcx, rcy, rad;
    float lhx, lhy, rhx, rhy; // домашние позиции центров
    float ltx, lty, rtx, rty;
    int lId = -1, rId = -1;
    boolean lAct = false, rAct = false;
    float smInX, smInZ, smAimX, smAimZ;
    public static float sensMul = 1f; // чувствительность из настроек
    long lastTouch = 0;

    Paint pRing, pBase, pThumb, pGlow, pIcon;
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
        rad = Math.min(w * 0.168f, h * 0.094f); // удобные для больших пальцев
        lhx = lcx = w * 0.235f;
        rhx = rcx = w * 0.765f;
        lhy = rhy = lcy = rcy = h - rad - dpx(58);
        ltx = lcx; lty = lcy; rtx = rcx; rty = rcy;
    }

    boolean active() {
        return game != null && game.running && !game.paused && !game.dead;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!active()) {
            if (lId != -1 || rId != -1 || lAct || rAct) {
                lId = rId = -1; lAct = rAct = false;
                if (game != null) {
                    game.inX = 0; game.inZ = 0; game.aimX = 0; game.aimZ = 0;
                }
                invalidate();
            }
            return false;
        }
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

    // центр прилипает к пальцу — ручка всегда под большим пальцем
    void recenter(boolean left, float x, float y) {
        float w = getWidth(), h = getHeight();
        float minX = rad * 1.05f, maxX = w / 2f - rad * 0.25f;
        float minY = h - rad * 3.4f, maxY = h - rad * 0.85f;
        if (!left) {
            minX = w / 2f + rad * 0.25f;
            maxX = w - rad * 1.05f;
        }
        float nx = Math.max(minX, Math.min(maxX, x));
        float ny = Math.max(minY, Math.min(maxY, y));
        if (left) { lcx = nx; lcy = ny; }
        else { rcx = nx; rcy = ny; }
    }

    void moveThumb(float x, float y, boolean left) {
        float cx = left ? lcx : rcx, cy = left ? lcy : rcy;
        float dx = x - cx, dy = y - cy;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        float max = rad * 1.05f;
        if (d > max) { dx = dx / d * max; dy = dy / d * max; }
        if (left) { ltx = cx + dx; lty = cy + dy; }
        else { rtx = cx + dx; rty = cy + dy; }
        lastTouch = System.currentTimeMillis();
    }

    void pushGame() {
        if (game == null) return;
        float max = rad * 1.05f;
        float tInX = 0, tInZ = 0, tAimX = 0, tAimZ = 0;
        if (lAct) {
            tInX = (ltx - lcx) / max;
            tInZ = (lty - lcy) / max;
        }
        if (rAct) {
            tAimX = (rtx - rcx) / max;
            tAimZ = (rty - rcy) / max;
        }
        tInX *= sensMul; tInZ *= sensMul;
        tAimX *= sensMul; tAimZ *= sensMul;
        // мягкий дедзон: движение — как раньше, прицел — чувствительнее
        float dzI = 0.12f, dzA = 0.085f;
        float mI = (float) Math.sqrt(tInX * tInX + tInZ * tInZ);
        if (mI < dzI) { tInX = 0; tInZ = 0; }
        else {
            float kI = (mI - dzI) / (1 - dzI) / mI;
            tInX *= kI; tInZ *= kI;
        }
        float mA = (float) Math.sqrt(tAimX * tAimX + tAimZ * tAimZ);
        if (mA < dzA) { tAimX = 0; tAimZ = 0; }
        else {
            float kA = (mA - dzA) / (1 - dzA) / mA;
            tAimX *= kA; tAimZ *= kA;
        }
        // плавный разгон: квадратичная кривая — точнее у центра
        tInX = signPow(tInX); tInZ = signPow(tInZ);
        tAimX = signPow(tAimX); tAimZ = signPow(tAimZ);
        float k = 0.68f;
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

    static float signPow(float v) {
        float a = Math.abs(v);
        return Math.signum(v) * (a * 0.62f + a * a * 0.38f);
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
            ltx += (lcx - ltx) * 0.32f;
            lty += (lcy - lty) * 0.32f;
            moving = true;
        }
        if (!rAct && (Math.abs(rtx - rcx) > 1 || Math.abs(rty - rcy) > 1)) {
            rtx += (rcx - rtx) * 0.32f;
            rty += (rcy - rty) * 0.32f;
            moving = true;
        }
        drawStick(cv, lcx, lcy, ltx, lty, lAct, leftColor, t, true);
        drawStick(cv, rcx, rcy, rtx, rty, rAct, rightColor, t, false);
        if (moving || lAct || rAct) postInvalidateOnAnimation();
    }

    void drawStick(Canvas cv, float cx, float cy, float tx, float ty,
                   boolean act, int col, long t, boolean left) {
        float pulse = act ? (float) (Math.sin(t * 0.006) * 0.5 + 0.5) : 0f;
        // мягкое свечение
        pGlow.setColor(col);
        pGlow.setAlpha((int) (30 + pulse * 40));
        cv.drawCircle(cx, cy, rad * (1.14f + pulse * 0.06f), pGlow);
        // полупрозрачная основа
        pBase.setColor(col);
        pBase.setAlpha(act ? 34 : 22);
        cv.drawCircle(cx, cy, rad, pBase);
        // кольцо
        pRing.setColor(col);
        pRing.setAlpha(act ? 210 : 130);
        pRing.setStrokeWidth(dpx(3f));
        cv.drawCircle(cx, cy, rad, pRing);
        // засечки по кругу
        pRing.setStrokeWidth(dpx(2.2f));
        pRing.setAlpha(act ? 120 : 70);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            float x1 = cx + (float) Math.cos(a) * rad * 0.88f;
            float y1 = cy + (float) Math.sin(a) * rad * 0.88f;
            float x2 = cx + (float) Math.cos(a) * rad * 0.99f;
            float y2 = cy + (float) Math.sin(a) * rad * 0.99f;
            cv.drawLine(x1, y1, x2, y2, pRing);
        }
        // ручка
        float tr = rad * (act ? 0.52f : 0.42f);
        pThumb.setColor(col);
        pThumb.setAlpha(act ? 235 : 170);
        cv.drawCircle(tx, ty, tr, pThumb);
        pThumb.setAlpha((int) (90 + pulse * 70));
        cv.drawCircle(tx, ty, tr * 0.62f, pThumb);
        // иконка
        pIcon.setColor(0xFFFFFFFF);
        pIcon.setAlpha(act ? 245 : 195);
        pIcon.setTextSize(rad * 0.5f);
        cv.drawText(left ? "▲" : "◎", tx, ty + rad * 0.175f, pIcon);
    }
}
