package lol.purple.samsa;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.view.MotionEvent;

public class GameView extends GLSurfaceView {
    public lol.purple.samsa.Renderer renderer;
    public final Game game;
    float joyBaseX = 0, joyBaseY = 0;
    int joyId = -1;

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
                if (joyId == -1) {
                    int idx = e.getActionMasked() == MotionEvent.ACTION_DOWN ? 0 : e.getActionIndex();
                    joyId = e.getPointerId(idx);
                    joyBaseX = e.getX(idx);
                    joyBaseY = e.getY(idx);
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                for (int i = 0; i < e.getPointerCount(); i++) {
                    if (e.getPointerId(i) == joyId) {
                        float dx = (e.getX(i) - joyBaseX) / (getWidth() * 0.17f);
                        float dy = (e.getY(i) - joyBaseY) / (getWidth() * 0.17f);
                        game.inX = clamp(dx);
                        game.inZ = -clamp(dy);
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                if (e.getPointerId(e.getActionIndex()) == joyId) {
                    joyId = -1;
                    game.inX = 0;
                    game.inZ = 0;
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                joyId = -1;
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
