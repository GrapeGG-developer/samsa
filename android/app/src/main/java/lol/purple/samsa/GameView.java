package lol.purple.samsa;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.view.MotionEvent;

public class GameView extends GLSurfaceView {
    public lol.purple.samsa.Renderer renderer;
    public final Game game;
    float joyBaseX = 0, joyBaseY = 0, lookLastX = 0, lookLastY = 0;
    int joyId = -1, lookId = -1;

    public GameView(Context c, Game g) {
        super(c);
        game = g;
        setEGLContextClientVersion(3);
        renderer = new lol.purple.samsa.Renderer();
        renderer.game = g;
        lol.purple.samsa.Renderer.assets = c.getAssets();
        setRenderer(renderer);
        setRenderMode(RENDERMODE_CONTINUOUSLY);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int idx = e.getActionMasked() == MotionEvent.ACTION_DOWN ? 0 : e.getActionIndex();
                float x = e.getX(idx), y = e.getY(idx);
                int id = e.getPointerId(idx);
                if (x < getWidth() * 0.42f && y > getHeight() * 0.35f && joyId == -1) {
                    joyId = id;
                    joyBaseX = x;
                    joyBaseY = y;
                } else if (lookId == -1) {
                    lookId = id;
                    lookLastX = x;
                    lookLastY = y;
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                for (int i = 0; i < e.getPointerCount(); i++) {
                    int id = e.getPointerId(i);
                    float x = e.getX(i), y = e.getY(i);
                    if (id == joyId) {
                        float dx = (x - joyBaseX) / (getWidth() * 0.17f);
                        float dy = (y - joyBaseY) / (getWidth() * 0.17f);
                        game.inX = clamp(dx);
                        game.inZ = -clamp(dy);
                    } else if (id == lookId) {
                        game.yaw += (x - lookLastX) * 0.0042f;
                        game.pitch -= (y - lookLastY) * 0.0042f;
                        if (game.pitch > 1.15f) game.pitch = 1.15f;
                        if (game.pitch < -1.15f) game.pitch = -1.15f;
                        lookLastX = x;
                        lookLastY = y;
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                int id = e.getPointerId(e.getActionIndex());
                if (id == joyId) {
                    joyId = -1;
                    game.inX = 0;
                    game.inZ = 0;
                }
                if (id == lookId) lookId = -1;
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                joyId = -1;
                lookId = -1;
                game.inX = 0;
                game.inZ = 0;
                return true;
        }
        return super.onTouchEvent(e);
    }

    static float clamp(float v) {
        return Math.max(-1f, Math.min(1f, v));
    }
}
