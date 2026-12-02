package lol.purple.samsa;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.view.MotionEvent;

public class GameView extends GLSurfaceView {
    public lol.purple.samsa.Renderer renderer;
    public final Game game;
    float joyBaseX = 0, joyBaseY = 0;
    boolean joyActive = false;

    public GameView(Context c, Game g) {
        super(c);
        game = g;
        setEGLContextClientVersion(3);
        renderer = new lol.purple.samsa.Renderer();
        renderer.game = g;
        setRenderer(renderer);
        setRenderMode(RENDERMODE_CONTINUOUSLY);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (x < getWidth() * 0.62f && y > getHeight() * 0.42f) {
                    joyActive = true;
                    joyBaseX = x;
                    joyBaseY = y;
                } else {
                    game.tapShock();
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (joyActive) {
                    float dx = (x - joyBaseX) / (getWidth() * 0.17f);
                    float dy = (y - joyBaseY) / (getWidth() * 0.17f);
                    game.inX = clamp(dx);
                    game.inZ = -clamp(dy);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                joyActive = false;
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
