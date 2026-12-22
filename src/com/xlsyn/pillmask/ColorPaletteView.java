package com.xlsyn.pillmask;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** 简易色盘：12 列色相 × 5 档明度/饱和度，点击选择颜色 */
public class ColorPaletteView extends View {

    public interface OnColorPickListener {
        void onPick(int color);
    }

    private static final int COLS = 12;
    private static final int ROWS = 5;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private OnColorPickListener listener;
    private int selected = Color.WHITE;

    public ColorPaletteView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
    }

    public void setOnColorPickListener(OnColorPickListener l) {
        listener = l;
    }

    public static int colorAt(int col, int row) {
        float h = col * 30f;
        float s;
        float v;
        if (row == 0) { s = 1f; v = 1f; }
        else if (row == 1) { s = 0.72f; v = 1f; }
        else if (row == 2) { s = 0.45f; v = 1f; }
        else if (row == 3) { s = 1f; v = 0.62f; }
        else { s = 0.55f; v = 0.48f; }
        return Color.HSVToColor(new float[]{h, s, v});
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float gap = 3f * density;
        float cw = (w - gap * (COLS - 1)) / COLS;
        float ch = (h - gap * (ROWS - 1)) / ROWS;
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                rect.set(c * (cw + gap), r * (ch + gap), c * (cw + gap) + cw, r * (ch + gap) + ch);
                paint.setColor(colorAt(c, r));
                canvas.drawRoundRect(rect, 4f * density, 4f * density, paint);
                if (colorAt(c, r) == selected) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2f * density);
                    paint.setColor(Color.WHITE);
                    canvas.drawRoundRect(rect, 4f * density, 4f * density, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_MOVE) {
            float w = getWidth();
            float h = getHeight();
            float gap = 3f * density;
            float cw = (w - gap * (COLS - 1)) / COLS;
            float ch = (h - gap * (ROWS - 1)) / ROWS;
            int c = (int) (event.getX() / (cw + gap));
            int r = (int) (event.getY() / (ch + gap));
            if (c >= 0 && c < COLS && r >= 0 && r < ROWS) {
                selected = colorAt(c, r);
                if (listener != null) {
                    listener.onPick(selected);
                }
                invalidate();
            }
            return true;
        }
        return true;
    }
}
