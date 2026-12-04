package lol.purple.samsa;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Фон с текстурой: плитка BitmapShader + скругление + подложка цветом + обводка. */
public class TexBg extends Drawable {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint overlay = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokeP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float rad;

    public TexBg(Bitmap bmp, float radiusPx, int fillColor, int fillAlpha, int strokeColor, float strokePx) {
        BitmapShader sh = new BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        android.graphics.Matrix mtx = new android.graphics.Matrix();
        mtx.setScale(1.5f, 1.5f);
        sh.setLocalMatrix(mtx);
        p.setShader(sh);
        rad = radiusPx;
        overlay.setColor(fillColor);
        overlay.setAlpha(Math.max(0, Math.min(255, fillAlpha)));
        if (strokePx > 0) {
            strokeP.setStyle(Paint.Style.STROKE);
            strokeP.setStrokeWidth(strokePx);
            strokeP.setColor(strokeColor);
        }
    }

    @Override
    protected void onBoundsChange(Rect b) {
        super.onBoundsChange(b);
        rect.set(b);
    }

    @Override
    public void draw(Canvas c) {
        c.drawRoundRect(rect, rad, rad, p);
        if (overlay.getAlpha() > 0) c.drawRoundRect(rect, rad, rad, overlay);
        if (strokeP.getStrokeWidth() > 0) {
            float h = strokeP.getStrokeWidth() / 2f;
            c.drawRoundRect(new RectF(rect.left + h, rect.top + h, rect.right - h, rect.bottom - h), rad, rad, strokeP);
        }
    }

    @Override
    public void setAlpha(int a) {
        p.setAlpha(a);
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        p.setColorFilter(cf);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
