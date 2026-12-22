package com.xlsyn.pillmask;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** 主题列表里的小缩略图：按主题样式与参数实时绘制预览 */
public class ThemeThumbView extends View {

    private static final String APPLE_PATH_D = "M318.7 268.7c-.2-36.7 16.4-64.4 50-84.8-18.8-26.9-47.2-41.7-84.7-44.6-35.5-2.8-74.3 20.7-88.5 20.7-15 0-49.4-19.7-76.4-19.7C63.3 141.2 4 184.8 4 273.5q0 39.3 14.4 81.2c12.8 36.7 59 126.7 107.2 125.2 25.2-.6 43-17.9 75.8-17.9 31.8 0 48.3 17.9 76.4 17.9 48.6-.7 90.4-82.5 102.6-119.3-65.2-30.7-61.7-90-61.7-91.9zm-56.6-164.2c27.3-32.4 24.8-61.9 24-72.5-24.1 1.4-52 16.4-67.9 34.9-17.5 19.8-27.8 44.3-25.6 71.9 26.1 2 49.9-11.4 69.5-34.3z";

    private final Themes.Theme theme;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint whitePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint roadPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint coverPaintThumb = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final android.graphics.Rect srcRectTmp = new android.graphics.Rect();
    private final Path maskPath = new Path();
    private final Path clipPath = new Path();
    private final RectF pill = new RectF();
    private final RectF clip = new RectF();
    private final RectF miniCover = new RectF();
    private final float density;
    private final Bitmap wallpaperBitmap;

    public ThemeThumbView(Context context, Themes.Theme theme) {
        super(context);
        this.theme = theme;
        density = context.getResources().getDisplayMetrics().density;
        maskPaint.setColor(Color.BLACK);
        maskPaint.setStyle(Paint.Style.FILL);
        whitePaint.setColor(Color.WHITE);
        whitePaint.setStyle(Paint.Style.FILL);
        blackPaint.setColor(0xFF111111);
        blackPaint.setStyle(Paint.Style.FILL);
        ringPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStyle(Paint.Style.STROKE);
        roadPaint.setStyle(Paint.Style.STROKE);
        glyphPaint.setStyle(Paint.Style.FILL);
        wallpaperBitmap = theme.wallpaperResId != 0
                ? BitmapFactory.decodeResource(context.getResources(), theme.wallpaperResId) : null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float w = getWidth();
        final float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        final float rad = 10f * density;
        clip.set(0f, 0f, w, h);
        clipPath.reset();
        clipPath.addRoundRect(clip, rad, rad, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clipPath);

        if (theme.style == Themes.STYLE_WHITE) {
            drawWhiteThumb(canvas, w, h);
        } else if (theme.style == Themes.STYLE_TEAL) {
            drawTealThumb(canvas, w, h);
        } else if (theme.style == Themes.STYLE_WALLPAPER) {
            drawWallpaperThumb(canvas, w, h);
        } else if (theme.style == Themes.STYLE_MAP_MUSIC) {
            drawMapMusicThumb(canvas, w, h);
        } else if (theme.style == Themes.STYLE_PURPLE) {
            drawPurpleThumb(canvas, w, h);
        } else {
            drawMapThumb(canvas, w, h);
        }
        canvas.restore();
    }

    private void drawMapThumb(Canvas canvas, float w, float h) {
        bgPaint.setShader(new LinearGradient(0f, 0f, w, h,
                new int[]{0xFF12304A, 0xFF0B1B2B, 0xFF10283E}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, bgPaint);
        bgPaint.setShader(null);
        roadPaint.setStrokeWidth(1.2f * density);
        roadPaint.setColor(0x664FB8FF);
        canvas.drawLine(0f, h * 0.72f, w * 0.55f, h * 0.25f, roadPaint);
        canvas.drawLine(w * 0.42f, h, w * 0.96f, h * 0.15f, roadPaint);
        roadPaint.setColor(0x5535C8FF);
        canvas.drawLine(0f, h * 0.25f, w * 0.45f, h * 0.55f, roadPaint);

        final float pw = w * theme.wRatio;
        final float ph = h * theme.hRatio;
        final float r = ph * theme.radiusRatio;
        pill.set((w - pw) / 2f, (h - ph) / 2f, (w + pw) / 2f, (h + ph) / 2f);
        maskPath.reset();
        maskPath.setFillType(Path.FillType.EVEN_ODD);
        maskPath.addRect(0f, 0f, w, h, Path.Direction.CW);
        maskPath.addRoundRect(pill, r, r, Path.Direction.CCW);
        canvas.drawPath(maskPath, maskPaint);

        glowPaint.setStrokeWidth(3.4f * density);
        glowPaint.setColor(withAlpha(theme.glowColor, 0x50));
        canvas.drawRoundRect(pill, r, r, glowPaint);
        ringPaint.setStrokeWidth(Math.max(1f, 1.1f * density));
        ringPaint.setColor(theme.ringColor);
        canvas.drawRoundRect(pill, r, r, ringPaint);
    }

    private void drawWhiteThumb(Canvas canvas, float w, float h) {
        canvas.drawRect(0f, 0f, w, h, maskPaint); // 纯黑背景
        final float pw = w * theme.wRatio;
        final float ph = h * theme.hRatio;
        final float r = ph * theme.radiusRatio;
        pill.set((w - pw) / 2f, (h - ph) / 2f, (w + pw) / 2f, (h + ph) / 2f);
        canvas.drawRoundRect(pill, r, r, whitePaint);

        // 迷你 Apple 标志
        float logoH = ph * 0.26f;
        Path p = SvgPath.parse(APPLE_PATH_D);
        Matrix m = new Matrix();
        float s = logoH / 512f;
        m.postScale(s, s);
        m.postTranslate(-384f * s / 2f, -512f * s / 2f);
        p.transform(m);
        canvas.save();
        canvas.translate(pill.centerX() - pw * 0.06f, pill.centerY());
        canvas.drawPath(p, blackPaint);
        canvas.restore();

        // 右侧蓝色渐变小方块（代表网易云封面）
        float size = pw * 0.20f;
        miniCover.set(pill.right - pw * 0.12f - size, pill.centerY() - size / 2f,
                pill.right - pw * 0.12f, pill.centerY() + size / 2f);
        bgPaint.setShader(new LinearGradient(miniCover.left, miniCover.top, miniCover.right, miniCover.bottom,
                new int[]{0xFFDCEBFC, 0xFF7FAEEB, 0xFF4C82D6}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(miniCover, size * 0.18f, size * 0.18f, bgPaint);
        bgPaint.setShader(null);
    }

    private void drawTealThumb(Canvas canvas, float w, float h) {
        canvas.drawRect(0f, 0f, w, h, maskPaint); // 纯黑背景
        final float pw = w * theme.wRatio;
        final float ph = h * theme.hRatio;
        final float r = ph * theme.radiusRatio;
        pill.set((w - pw) / 2f, (h - ph) / 2f, (w + pw) / 2f, (h + ph) / 2f);
        whitePaint.setShader(new LinearGradient(pill.left, pill.top, pill.left, pill.bottom,
                new int[]{theme.pillColorTop, theme.pillColorBottom}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(pill, r, r, whitePaint);
        whitePaint.setShader(null);
        ringPaint.setStrokeWidth(Math.max(1f, 1.2f * density));
        ringPaint.setColor(0xFF5CE5D8);
        canvas.drawRoundRect(pill, r, r, ringPaint);
        float size = pw * 0.27f;
        miniCover.set(pill.centerX() - size / 2f, pill.centerY() - size / 2f,
                pill.centerX() + size / 2f, pill.centerY() + size / 2f);
        bgPaint.setShader(new LinearGradient(miniCover.left, miniCover.top, miniCover.right, miniCover.bottom,
                new int[]{0xFFDCEBFC, 0xFF7FAEEB, 0xFF4C82D6}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(miniCover, size * 0.15f, size * 0.15f, bgPaint);
        bgPaint.setShader(null);
    }

    private void drawWallpaperThumb(Canvas canvas, float w, float h) {
        canvas.drawRect(0f, 0f, w, h, maskPaint);
        final float pw = w * theme.wRatio;
        final float ph = h * theme.hRatio;
        final float r = ph * theme.radiusRatio;
        pill.set((w - pw) / 2f, (h - ph) / 2f, (w + pw) / 2f, (h + ph) / 2f);
        clipPath.reset();
        clipPath.addRoundRect(pill, r, r, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clipPath);
        if (wallpaperBitmap != null) {
            float bw = wallpaperBitmap.getWidth(), bh = wallpaperBitmap.getHeight();
            float sc = Math.max(pw / bw, ph / bh);
            float sw = pw / sc, sh = ph / sc;
            RectF tmp = new RectF((bw - sw) / 2f, (bh - sh) / 2f, (bw + sw) / 2f, (bh + sh) / 2f);
            srcRectTmp.set((int) tmp.left, (int) tmp.top, (int) tmp.right, (int) tmp.bottom);
            canvas.drawBitmap(wallpaperBitmap, srcRectTmp, pill, coverPaintThumb);
        } else {
            whitePaint.setColor(theme.pillColorTop);
            canvas.drawRoundRect(pill, r, r, whitePaint);
        }
        canvas.restore();
        float size = pw * 0.15f;
        float coverCx = pill.right - pw * 0.15f;
        miniCover.set(coverCx - size / 2f, pill.centerY() - size / 2f,
                coverCx + size / 2f, pill.centerY() + size / 2f);
        bgPaint.setShader(new LinearGradient(miniCover.left, miniCover.top, miniCover.right, miniCover.bottom,
                new int[]{0xFFDCEBFC, 0xFF7FAEEB, 0xFF4C82D6}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(miniCover, size * 0.18f, size * 0.18f, bgPaint);
        bgPaint.setShader(null);
    }

    private void drawMapMusicThumb(Canvas canvas, float w, float h) {
        drawMapThumb(canvas, w, h);
        // 右侧迷你音乐封面（无卡片/文字）
        float pw = w * theme.wRatio;
        float size = pw * 0.20f;
        float cx = pill.right - pw * 0.15f;
        RectF mini = new RectF(cx - size / 2f, pill.centerY() - size / 2f,
                cx + size / 2f, pill.centerY() + size / 2f);
        bgPaint.setShader(new LinearGradient(mini.left, mini.top, mini.right, mini.bottom,
                new int[]{0xFFDCEBFC, 0xFF7FAEEB, 0xFF4C82D6}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(mini, size * 0.18f, size * 0.18f, bgPaint);
        bgPaint.setShader(null);
    }
    private void drawPurpleThumb(Canvas canvas, float w, float h) {
        canvas.drawRect(0f, 0f, w, h, maskPaint);
        final float pw = w * theme.wRatio;
        final float ph = h * theme.hRatio;
        final float r = ph * theme.radiusRatio;
        pill.set((w - pw) / 2f, (h - ph) / 2f, (w + pw) / 2f, (h + ph) / 2f);
        whitePaint.setShader(new LinearGradient(pill.left, pill.top, pill.right, pill.bottom,
                new int[]{theme.pillColorTop, theme.pillColorBottom}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(pill, r, r, whitePaint);
        whitePaint.setShader(null);
        ringPaint.setStrokeWidth(1.0f * density);
        ringPaint.setColor(0xFFB388FF);
        canvas.drawRoundRect(pill, r, r, ringPaint);
        float size = pw * 0.19f;
        float cx = pill.right - pw * 0.15f;
        RectF mini = new RectF(cx - size / 2f, pill.centerY() - size / 2f,
                cx + size / 2f, pill.centerY() + size / 2f);
        bgPaint.setShader(new LinearGradient(mini.left, mini.top, mini.right, mini.bottom,
                new int[]{0xFFDCEBFC, 0xFF7FAEEB, 0xFF4C82D6}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(mini, size * 0.18f, size * 0.18f, bgPaint);
        bgPaint.setShader(null);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
