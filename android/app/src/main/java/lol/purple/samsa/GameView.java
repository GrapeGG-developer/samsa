package lol.purple.samsa;

import android.content.Context;
import android.opengl.GLSurfaceView;

public class GameView extends GLSurfaceView {
    public lol.purple.samsa.Renderer renderer;
    public final Game game;

    public GameView(Context c, Game g) {
        super(c);
        game = g;
        setEGLContextClientVersion(3);
        setEGLConfigChooser(8, 8, 8, 8, 16, 4); // MSAA 4x — сглаживание
        renderer = new lol.purple.samsa.Renderer();
        renderer.game = g;
        lol.purple.samsa.Renderer.assets = c.getAssets();
        setRenderer(renderer);
        setRenderMode(RENDERMODE_CONTINUOUSLY);
    }
}
