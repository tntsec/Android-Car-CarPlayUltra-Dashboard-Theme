package com.xlsyn.pillmask;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.util.Log;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * 悬浮窗根视图（v4.1 改名 Android Car CarPlayUltra Dashboard Theme）：
 *  - 内部用 ContentView 负责主题 / DIY 遮罩绘制；VideoLayer 负责视频壁纸（TextureView + MediaPlayer）；
 *  - 根视图 isWallpaperLayer=true 时承载透明壁纸层窗口（"壁纸层级/最底层"），否则承载遮罩层；
 *  - 投屏层级：PillMaskService 用两个叠加窗口实现，底窗口（壁纸）永远在顶窗口（遮罩）之下；
 *  - 触摸长按 0.8s 触发触摸优先级回调，避免悬浮窗抢走底层应用事件。
 */
public class PillMaskView extends FrameLayout {

    private static final int GLOW_PASSES = 12;
    private static final String APPLE_PATH_D = "M318.7 268.7c-.2-36.7 16.4-64.4 50-84.8-18.8-26.9-47.2-41.7-84.7-44.6-35.5-2.8-74.3 20.7-88.5 20.7-15 0-49.4-19.7-76.4-19.7C63.3 141.2 4 184.8 4 273.5q0 39.3 14.4 81.2c12.8 36.7 59 126.7 107.2 125.2 25.2-.6 43-17.9 75.8-17.9 31.8 0 48.3 17.9 76.4 17.9 48.6-.7 90.4-82.5 102.6-119.3-65.2-30.7-61.7-90-61.7-91.9zm-56.6-164.2c27.3-32.4 24.8-61.9 24-72.5-24.1 1.4-52 16.4-67.9 34.9-17.5 19.8-27.8 44.3-25.6 71.9 26.1 2 49.9-11.4 69.5-34.3z";

    public interface OnTouchPriorityListener {
        void onRequestTouchPriority(boolean current);
    }

    /** 根窗口类型：false=遮罩层；true=壁纸层（窗口放置在最底层） */
    public volatile boolean isWallpaperLayer = false;

    private final Context appContext;
    private final Themes.Theme theme;
    private final float density;
    private final ContentView content;
    private final VideoLayer videoLayer;
    private OnTouchPriorityListener touchPriorityListener;
    private float downX, downY;
    private long downTime;

    public PillMaskView(Context context, Themes.Theme theme, SharedPreferences sp) {
        super(context);
        this.appContext = context.getApplicationContext();
        this.theme = theme;
        this.density = context.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        content = new ContentView(context, theme);
        videoLayer = new VideoLayer(context);
        addView(videoLayer.getView(), new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        addView(content, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        applyPrefs(sp);
    }

    public void setTouchPriorityListener(OnTouchPriorityListener l) {
        touchPriorityListener = l;
    }

    /** 投屏层级：是否作为“壁纸层”放在底层窗口 */
    public void setWallpaperLayer(boolean wallpaper) {
        isWallpaperLayer = wallpaper;
        videoLayer.setLayerMode(wallpaper);
        content.setLayerMode(wallpaper);
    }

    /** 设置是否允许触摸（触摸优先级开启时窗口才能接收事件） */
    public void setTouchEnabled(boolean enabled) {
        if (enabled) {
            setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    return handleTouch(event);
                }
            });
        } else {
            setOnTouchListener(null);
        }
    }

    private boolean handleTouch(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getRawX();
                downY = event.getRawY();
                downTime = System.currentTimeMillis();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(event.getRawX() - downX, event.getRawY() - downY) > 24f * density
                        && System.currentTimeMillis() - downTime < 800L) {
                    downTime = 0L;
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (downTime > 0L && System.currentTimeMillis() - downTime >= 800L) {
                    if (touchPriorityListener != null) {
                        touchPriorityListener.onRequestTouchPriority(!isWallpaperLayer);
                    }
                }
                downTime = 0L;
                return true;
        }
        return true;
    }

    public void applyPrefs(SharedPreferences sp) {
        content.applyPrefs(sp);
        // 视频只在 DIY 模式且「内部显示视频 / 外部显示视频」至少一个打开时播放；
        // 6 个内置主题（含地图/地图音乐）永不叠加视频
        DiyConfig d = DiyConfig.get(appContext);
        d.load(appContext);
        boolean diyVideo = d.enabled && (d.innerShowVideo || d.outerShowVideo);
        Log.i("PillMask", "applyPrefs: layer=" + (isWallpaperLayer ? "wallpaper" : "mask")
                + " enabled=" + d.enabled + " innerVideo=" + d.innerShowVideo
                + " outerVideo=" + d.outerShowVideo + " -> diyVideo=" + diyVideo);
        if (isWallpaperLayer) {
            if (diyVideo) {
                videoLayer.applyPrefs(sp);
            } else {
                videoLayer.applyPrefs(null);
            }
        } else {
            videoLayer.applyPrefs(null);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        if (w <= 0 || h <= 0) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }
        int ws = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY);
        int hs = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(ws, hs);
        }
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int w = right - left;
        int h = bottom - top;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            child.layout(0, 0, w, h);
        }
    }

    /** 画布内容层：主题 / DIY 遮罩 / 光晕 / 部件 / 封面 */
    public class ContentView extends View {
        private final Paint maskPaint = new Paint();
        private final Paint whitePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint blackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint logoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint coverPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint placeholderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.text.TextPaint musicTitlePaint = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final android.text.TextPaint musicArtistPaint = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Path maskPath = new Path();
        private final Path coverClip = new Path();
        private final Path pillPath = new Path();
        private final RectF pillRect = new RectF();
        private final Rect srcRect = new Rect();

        private final Themes.Theme theme;
        private float wRatio, hRatio, radiusRatio;
        private float ringDp, glowDp, glowAlpha;
        private int ringColor, glowColor;
        private float[] glowStops, glowFactors;
        private DiyConfig diy;
        private Bitmap diyWallpaper;
        private String diyWallpaperPath = "";
        private Bitmap wallpaperBitmap;
        private int[] wallpaperGlowColors;
        private boolean wallpaperLayerMode = false;
        private boolean videoPlaying;
        /** 真正允许视频壁纸生效：仅 DIY 开启 + 视频壁纸开关 + 底层视频层已就绪 */
        private boolean videoActive = false;

        private Path applePath;
        private float appleH = -1f;

        private volatile boolean polling;
        private Thread pollThread;

        public ContentView(Context context, Themes.Theme theme) {
            super(context);
            this.theme = theme;
            maskPaint.setColor(Color.BLACK);
            maskPaint.setStyle(Paint.Style.FILL);
            whitePaint.setColor(Color.WHITE);
            whitePaint.setStyle(Paint.Style.FILL);
            blackPaint.setColor(Color.BLACK);
            blackPaint.setStyle(Paint.Style.FILL);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeJoin(Paint.Join.ROUND);
            glowPaint.setStyle(Paint.Style.STROKE);
            glowPaint.setStrokeJoin(Paint.Join.ROUND);
            logoPaint.setColor(0xFF111111);
            logoPaint.setStyle(Paint.Style.FILL);
            textPaint.setColor(0xFF1C1C1E);
            textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            textPaint.setLetterSpacing(-0.01f);
            placeholderPaint.setAntiAlias(true);
            musicTitlePaint.setColor(Color.WHITE);
            musicTitlePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            musicArtistPaint.setColor(0xC8C8D0);
            if (theme.wallpaperResId != 0) {
                wallpaperBitmap = BitmapFactory.decodeResource(getResources(), theme.wallpaperResId);
                wallpaperGlowColors = sampleWallpaperColors(wallpaperBitmap);
            }
        }

        public void setLayerMode(boolean wallpaper) {
            wallpaperLayerMode = wallpaper;
            invalidate();
        }

        public void applyPrefs(SharedPreferences sp) {
            wRatio = clamp(sp.getFloat("w_ratio", theme.wRatio), 0.20f, 1.00f);
            hRatio = clamp(sp.getFloat("h_ratio", theme.hRatio), 0.20f, 1.00f);
            radiusRatio = clamp(sp.getFloat("radius_ratio", theme.radiusRatio), 0.0f, 0.5f);
            ringDp = clamp(sp.getFloat("ring_dp", theme.ringDp), 0.0f, 30.0f);
            glowDp = clamp(sp.getFloat("glow_dp", theme.glowDp), 0.0f, 80.0f);
            ringColor = sp.getInt("ring_color", theme.ringColor);
            glowColor = sp.getInt("glow_color", theme.glowColor);
            glowAlpha = clamp(sp.getFloat("glow_alpha", theme.glowAlpha), 0.0f, 255.0f);
            glowStops = theme.glowStops;
            glowFactors = theme.glowFactors;
            Context ctx = getContext().getApplicationContext();
            diy = DiyConfig.get(ctx);
            diy.load(ctx);
            if (diy.wallpaperPath != null && !diy.wallpaperPath.equals(diyWallpaperPath)) {
                diyWallpaperPath = diy.wallpaperPath;
                diyWallpaper = null;
                // 视频文件（mp4/webm/3gp/mkv）由视频层播放，不能当图片解码（解码失败也会返回 null，但明确跳过更稳）
                if (diyWallpaperPath.length() > 0 && !MediaUtil.isVideoPath(diyWallpaperPath)) {
                    try {
                        diyWallpaper = BitmapFactory.decodeFile(diyWallpaperPath);
                    } catch (Throwable ignored) {
                    }
                }

            }
            // 仅 DIY 模式且「内部显示视频 / 外部显示视频」时视频层才播放
            videoActive = diy.enabled && (diy.innerShowVideo || diy.outerShowVideo) && videoPlaying;
            if (videoPlaying && !(diy.enabled && (diy.innerShowVideo || diy.outerShowVideo))) {
                post(new Runnable() {
                    @Override public void run() { videoLayer.applyPrefs(null); }
                });
            }
            invalidate();
        }

        private float clamp(float v, float lo, float hi) {
            return Math.max(lo, Math.min(hi, v));
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (theme.style == Themes.STYLE_WHITE || theme.style == Themes.STYLE_TEAL
                    || theme.style == Themes.STYLE_WALLPAPER || theme.style == Themes.STYLE_MAP_MUSIC
                    || theme.style == Themes.STYLE_PURPLE) {
                startPolling();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            stopPolling();
            super.onDetachedFromWindow();
        }

        private void startPolling() {
            if (polling) {
                return;
            }
            polling = true;
            final Context app = getContext().getApplicationContext();
            pollThread = new Thread(new Runnable() {
                @Override
                public void run() {
                    while (polling) {
                        String keyBefore = NowPlaying.lastKey;
                        Bitmap coverBefore = NowPlaying.cover;
                        NowPlaying.refresh(app);
                        if (coverBefore != NowPlaying.cover || !keyBefore.equals(NowPlaying.lastKey)) {
                            postInvalidate();
                        }
                        try {
                            Thread.sleep(2000L);
                        } catch (InterruptedException e) {
                            break;
                        }
                    }
                }
            }, "nowplaying-poll");
            pollThread.setDaemon(true);
            pollThread.start();
        }

        private void stopPolling() {
            polling = false;
            pollThread = null;
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            appleH = -1f;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final int W = getWidth();
            final int H = getHeight();
            if (W <= 0 || H <= 0) {
                return;
            }
            // 底层壁纸窗口只承载视频画面（TextureView 是子视图），自身内容层不画遮罩/壁纸
            if (wallpaperLayerMode) {
                return;
            }
            // DIY 开启时始终走 DIY 绘制（内置主题只是“主题选择”的初始参数，DIY 可覆盖它）
            boolean diyActive = diy != null && diy.enabled;
            if (diyActive) {
                drawDiy(canvas, W, H);
            } else if (theme.style == Themes.STYLE_MAP || theme.style == Themes.STYLE_MAP_MUSIC) {
                drawMap(canvas, W, H);
            } else {
                drawSolid(canvas, W, H);
            }
        }

        // ---------------- 地图主题 ----------------

        private void drawMap(Canvas canvas, int W, int H) {
            final float pw = W * wRatio;
            final float ph = H * hRatio;
            final float radius = ph * radiusRatio;
            pillRect.set((W - pw) / 2f, (H - ph) / 2f, (W + pw) / 2f, (H + ph) / 2f);

            maskPath.reset();
            maskPath.setFillType(Path.FillType.EVEN_ODD);
            maskPath.addRect(0f, 0f, (float) W, (float) H, Path.Direction.CW);
            maskPath.addRoundRect(pillRect, radius, radius, Path.Direction.CCW);
            canvas.drawPath(maskPath, maskPaint);

            final float ringPx = ringDp * density;
            final float glowPx = glowDp * density;
            if (glowPx > 0f && glowStops != null && glowFactors != null) {
                final int n = Math.min(glowStops.length, glowFactors.length);
                for (int i = 0; i < GLOW_PASSES; i++) {
                    float t = (i + 1f) / GLOW_PASSES;
                    float sw = ringPx + glowPx * t;
                    float fade = (1f - t) * (1f - t);
                    int baseA = (int) (glowAlpha * fade) + 2;
                    int[] colors = new int[n];
                    for (int k = 0; k < n; k++) {
                        int a = Math.max(1, Math.min(255, (int) (baseA * glowFactors[k])));
                        int src = glowColorAt(k);
                        colors[k] = Color.argb(a, Color.red(src), Color.green(src), Color.blue(src));
                    }
                    LinearGradient grad = new LinearGradient(0f, pillRect.top, 0f, pillRect.bottom,
                            colors, glowStops, Shader.TileMode.CLAMP);
                    glowPaint.setStrokeWidth(Math.max(sw, 1f));
                    glowPaint.setShader(grad);
                    glowPaint.setColor(Color.WHITE);
                    canvas.drawRoundRect(pillRect, radius, radius, glowPaint);
                }
                glowPaint.setShader(null);
            }
            if (ringPx > 0f) {
                ringPaint.setStrokeWidth(ringPx);
                ringPaint.setColor(ringColor);
                canvas.drawRoundRect(pillRect, radius, radius, ringPaint);
            }
            if (theme.style == Themes.STYLE_MAP_MUSIC) {
                drawMusicCard(canvas, pw, ph);
            }
        }

        private void drawMusicCard(Canvas canvas, float pw, float ph) {
            final float coverSize = pw * 0.180f;
            final float coverCx = pillRect.right - pw * 0.150f;
            final RectF dst = new RectF(coverCx - coverSize / 2f, pillRect.centerY() - coverSize / 2f,
                    coverCx + coverSize / 2f, pillRect.centerY() + coverSize / 2f);
            drawCover(canvas, dst, coverSize * 0.18f);
        }

        private int[] sampleWallpaperColors(Bitmap bmp) {
            if (bmp == null || bmp.isRecycled()) {
                return null;
            }
            final int bw = bmp.getWidth();
            final int bh = bmp.getHeight();
            if (bw <= 0 || bh <= 0) {
                return null;
            }
            final float[] fr = {0f, 0.25f, 0.5f, 0.75f, 1f};
            int[] out = new int[fr.length];
            for (int k = 0; k < fr.length; k++) {
                long r = 0, g = 0, b = 0;
                int cnt = 0;
                int y0 = Math.max(0, Math.min(bh - 1, (int) (bh * fr[k])));
                int step = Math.max(1, bw / 40);
                for (int x = Math.max(0, bw / 4); x < bw * 3 / 4; x += step) {
                    for (int dy = -2; dy <= 2; dy++) {
                        int y = Math.max(0, Math.min(bh - 1, y0 + dy));
                        int c = bmp.getPixel(x, y);
                        r += Color.red(c);
                        g += Color.green(c);
                        b += Color.blue(c);
                        cnt++;
                    }
                }
                if (cnt > 0) {
                    out[k] = brighten(Color.rgb((int) (r / cnt), (int) (g / cnt), (int) (b / cnt)));
                } else {
                    out[k] = 0xFF888888;
                }
            }
            return out;
        }

        private int brighten(int c) {
            int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
            r = (int) (r + (255 - r) * 0.28f);
            g = (int) (g + (255 - g) * 0.28f);
            b = (int) (b + (255 - b) * 0.28f);
            return Color.rgb(r, g, b);
        }

        private int glowColorAt(int k) {
            if (theme.glowFromWallpaper && wallpaperGlowColors != null && k < wallpaperGlowColors.length) {
                return wallpaperGlowColors[k];
            }
            if (theme.gradientColors != null && k < theme.gradientColors.length) {
                return theme.gradientColors[k];
            }
            return glowColor;
        }

        // ---------------- 纯色主题（纯白 / 青绿 / 壁纸 / 紫色心情） ----------------

        private void drawSolid(Canvas canvas, int W, int H) {
            final float pw = W * wRatio;
            final float ph = H * hRatio;
            final float radius = ph * radiusRatio;
            pillRect.set((W - pw) / 2f, (H - ph) / 2f, (W + pw) / 2f, (H + ph) / 2f);

            // 孔外纯黑，孔内不透明底色
            canvas.drawRect(0f, 0f, (float) W, (float) H, blackPaint);

            if ((theme.style == Themes.STYLE_TEAL || theme.style == Themes.STYLE_WALLPAPER
                    || theme.style == Themes.STYLE_PURPLE)
                    && glowDp > 0f && glowStops != null && glowFactors != null) {
                final float ringPx = ringDp * density;
                final float glowPx = glowDp * density;
                final int n = Math.min(glowStops.length, glowFactors.length);
                for (int i = 0; i < GLOW_PASSES; i++) {
                    float t = (i + 1f) / GLOW_PASSES;
                    float sw = ringPx + glowPx * t;
                    float fade = (1f - t) * (1f - t);
                    int baseA = (int) (glowAlpha * fade) + 2;
                    int[] colors = new int[n];
                    for (int k = 0; k < n; k++) {
                        int a = Math.max(1, Math.min(255, (int) (baseA * glowFactors[k])));
                        int src = glowColorAt(k);
                        colors[k] = Color.argb(a, Color.red(src), Color.green(src), Color.blue(src));
                    }
                    LinearGradient grad = new LinearGradient(0f, pillRect.top, 0f, pillRect.bottom,
                            colors, glowStops, Shader.TileMode.CLAMP);
                    glowPaint.setStrokeWidth(Math.max(sw, 1f));
                    glowPaint.setShader(grad);
                    glowPaint.setColor(Color.WHITE);
                    canvas.drawRoundRect(pillRect, radius, radius, glowPaint);
                }
                glowPaint.setShader(null);
            }

            if (theme.wallpaperResId != 0 && wallpaperBitmap != null) {
                // 壁纸主题：药丸内部铺壁纸（center-crop 填满胶囊）
                pillPath.reset();
                pillPath.addRoundRect(pillRect, radius, radius, Path.Direction.CW);
                canvas.save();
                canvas.clipPath(pillPath);
                drawCoverBitmap(canvas, wallpaperBitmap, pillRect);
                canvas.restore();
            } else if (theme.style == Themes.STYLE_TEAL || theme.style == Themes.STYLE_PURPLE
                    || theme.style == Themes.STYLE_WALLPAPER) {
                Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
                if (theme.pillColorTop == theme.pillColorBottom) {
                    fill.setColor(theme.pillColorTop);
                } else if (theme.diagonalFill) {
                    fill.setShader(new LinearGradient(pillRect.left, pillRect.top, pillRect.right, pillRect.bottom,
                            new int[]{theme.pillColorTop, theme.pillColorBottom}, null, Shader.TileMode.CLAMP));
                } else if (theme.horizontalFill) {
                    fill.setShader(new LinearGradient(pillRect.left, 0f, pillRect.right, 0f,
                            new int[]{theme.pillColorTop, theme.pillColorBottom}, null, Shader.TileMode.CLAMP));
                } else {
                    fill.setShader(new LinearGradient(0f, pillRect.top, 0f, pillRect.bottom,
                            new int[]{theme.pillColorTop, theme.pillColorBottom}, null, Shader.TileMode.CLAMP));
                }
                canvas.drawRoundRect(pillRect, radius, radius, fill);
            } else {
                Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
                fill.setColor(theme.pillColorTop);
                canvas.drawRoundRect(pillRect, radius, radius, fill);
            }

            if ((theme.style == Themes.STYLE_TEAL || theme.style == Themes.STYLE_WALLPAPER
                    || theme.style == Themes.STYLE_PURPLE) && ringDp > 0f) {
                ringPaint.setStrokeWidth(ringDp * density);
                if (glowStops != null && glowFactors != null
                        && (theme.gradientColors != null || wallpaperGlowColors != null)) {
                    int n = Math.min(glowStops.length, glowFactors.length);
                    int[] rim = new int[n];
                    for (int k = 0; k < n; k++) {
                        int src = glowColorAt(k);
                        int a = Math.max(20, Math.min(255, (int) (255f * glowFactors[k])));
                        rim[k] = Color.argb(a, Color.red(src), Color.green(src), Color.blue(src));
                    }
                    ringPaint.setShader(new LinearGradient(0f, pillRect.top, 0f, pillRect.bottom,
                            rim, glowStops, Shader.TileMode.CLAMP));
                } else {
                    ringPaint.setColor(ringColor);
                }
                canvas.drawRoundRect(pillRect, radius, radius, ringPaint);
                ringPaint.setShader(null);
            }

            if (theme.style == Themes.STYLE_WHITE) {
                drawLogoAndText(canvas, pw, ph);
                final float coverSize = pw * 0.170f;
                final float coverCx = pillRect.right - pw * 0.155f;
                final RectF dst = new RectF(coverCx - coverSize / 2f, pillRect.centerY() - coverSize / 2f,
                        coverCx + coverSize / 2f, pillRect.centerY() + coverSize / 2f);
                drawCover(canvas, dst, coverSize * 0.18f);
            } else if (theme.style == Themes.STYLE_TEAL) {
                final float coverSize = pw * 0.230f;
                final RectF dst = new RectF(pillRect.centerX() - coverSize / 2f, pillRect.centerY() - coverSize / 2f,
                        pillRect.centerX() + coverSize / 2f, pillRect.centerY() + coverSize / 2f);
                drawCover(canvas, dst, coverSize * 0.15f);
            } else if (theme.style == Themes.STYLE_PURPLE) {
                final float coverSize = pw * 0.170f;
                final float coverCx = pillRect.right - pw * 0.150f;
                final RectF dst = new RectF(coverCx - coverSize / 2f, pillRect.centerY() - coverSize / 2f,
                        coverCx + coverSize / 2f, pillRect.centerY() + coverSize / 2f);
                drawCover(canvas, dst, coverSize * 0.18f);
            } else if (theme.style == Themes.STYLE_WALLPAPER) {
                final float coverSize = pw * 0.130f;
                final float coverCx = pillRect.right - pw * 0.150f;
                final RectF dst = new RectF(coverCx - coverSize / 2f, pillRect.centerY() - coverSize / 2f,
                        coverCx + coverSize / 2f, pillRect.centerY() + coverSize / 2f);
                drawCover(canvas, dst, coverSize * 0.18f);
            }
        }

        private void drawLogoAndText(Canvas canvas, float pw, float ph) {
            float logoH = ph * 0.160f;
            float logoW = logoH * 384f / 512f;
            textPaint.setTextSize(ph * 0.130f);
            final String label = "CarPlay Ultra";
            float tw = textPaint.measureText(label);
            float gap = ph * 0.040f;
            float total = logoW + gap + tw;
            float maxTotal = pw * 0.55f;
            if (total > maxTotal) {
                float k = maxTotal / total;
                logoH *= k;
                logoW *= k;
                textPaint.setTextSize(textPaint.getTextSize() * k);
                tw *= k;
                gap *= k;
                total = logoW + gap + tw;
            }
            if (applePath == null || Math.abs(appleH - logoH) > 0.01f) {
                applePath = SvgPath.parse(APPLE_PATH_D);
                Matrix m = new Matrix();
                float s = logoH / 512f;
                m.postScale(s, s);
                m.postTranslate(-384f * s / 2f, -512f * s / 2f);
                applePath.transform(m);
                appleH = logoH;
            }
            final float groupCx = pillRect.centerX() - pw * 0.01f;
            final float startX = groupCx - total / 2f;
            canvas.save();
            canvas.translate(startX + logoW / 2f, pillRect.centerY());
            canvas.drawPath(applePath, logoPaint);
            canvas.restore();
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float baseline = pillRect.centerY() - (fm.ascent + fm.descent) / 2f;
            canvas.drawText(label, startX + logoW + gap, baseline, textPaint);
        }

        private void drawCover(Canvas canvas, RectF dst, float cornerRadius) {
            coverClip.reset();
            coverClip.addRoundRect(dst, cornerRadius, cornerRadius, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(coverClip);
            Bitmap bmp = NowPlaying.cover;
            if (bmp != null && !bmp.isRecycled()) {
                drawCoverBitmap(canvas, bmp, dst);
            } else {
                placeholderPaint.setShader(new LinearGradient(dst.left, dst.top, dst.right, dst.bottom,
                        new int[]{0xFFDCEBFC, 0xFFB4D2F6, 0xFF7FAEEB, 0xFF5589D9}, null, Shader.TileMode.CLAMP));
                canvas.drawRect(dst, placeholderPaint);
                placeholderPaint.setShader(null);
            }
            canvas.restore();
        }

        /**
         * 等比填充（center-crop）：保持图片原始宽高比，按“短边铺满目标区域”的方式裁切居中显示，
         * 不拉伸变形、不出现空白条；适用于图片壁纸（内部/外部）与封面等所有位图绘制。
         */
        private void drawCoverBitmap(Canvas canvas, Bitmap bmp, RectF dst) {
            float bw = bmp.getWidth();
            float bh = bmp.getHeight();
            if (bw <= 0f || bh <= 0f || dst.width() <= 0f || dst.height() <= 0f) {
                return;
            }
            float sc = Math.max(dst.width() / bw, dst.height() / bh);
            float sw = dst.width() / sc;
            float sh = dst.height() / sc;
            float sx0 = (bw - sw) / 2f;
            float sy0 = (bh - sh) / 2f;
            srcRect.set((int) sx0, (int) sy0, (int) (sx0 + sw), (int) (sy0 + sh));
            canvas.drawBitmap(bmp, srcRect, dst, coverPaint);
        }

        // ---------------- 主题 DIY ----------------

        private void drawDiy(Canvas canvas, int W, int H) {
            if (diy.shape == DiyConfig.SHAPE_SOLID) {
                Paint solid = new Paint(Paint.ANTI_ALIAS_FLAG);
                solid.setStyle(Paint.Style.FILL);
                if (diy.innerColor2 != 0) {
                    solid.setShader(new LinearGradient(0f, 0f, (float) W, (float) H,
                            new int[]{diy.innerColor, diy.innerColor2}, null, Shader.TileMode.CLAMP));
                } else {
                    solid.setColor(diy.innerColor);
                }
                if (!diy.innerShowMap && !(diy.innerShowVideo && videoActive)) {
                    if (diy.innerShowWallpaper && diyWallpaper != null && !diyWallpaper.isRecycled()) {
                        drawDiyWallpaper(canvas, new RectF(0f, 0f, (float) W, (float) H), 0f, false);
                    } else {
                        canvas.drawRect(0f, 0f, (float) W, (float) H, solid);
                    }
                }
                pillRect.set(0f, 0f, (float) W, (float) H);
                final float colW = W / 3f;
                drawDiyWidget(canvas, 0, colW, diy.leftWidget, diy.leftScale, pillRect);
                drawDiyWidget(canvas, 1, colW, diy.centerWidget, diy.centerScale, pillRect);
                drawDiyWidget(canvas, 2, colW, diy.rightWidget, diy.rightScale, pillRect);
                return;
            }
            final float ml = diy.marginLeft * W;
            final float mt = diy.marginTop * H;
            final float mr = diy.marginRight * W;
            final float mb = diy.marginBottom * H;
            float l = ml, t = mt, r = W - mr, b = H - mb;
            if (diy.shape == DiyConfig.SHAPE_FULL) {
                l = 0f; t = 0f; r = (float) W; b = (float) H;
            }
            if (r - l < 10f || b - t < 10f) {
                l = 0f; t = 0f; r = (float) W; b = (float) H;
            }
            pillRect.set(l, t, r, b);

            final float radius = diy.shape == DiyConfig.SHAPE_PILL ? (b - t) / 2f
                    : (diy.shape == DiyConfig.SHAPE_RECT ? 18f * density : 0f);
            // 外遮罩只遮「药丸之外」的环形区域（EVEN_ODD 挖孔）：孔内区域不铺外层颜色，
            // 内部显示地图 / 视频壁纸时直接透出底层；内部不透明色/图片壁纸仍会盖在孔上
            maskPath.reset();
            maskPath.setFillType(Path.FillType.EVEN_ODD);
            maskPath.addRect(0f, 0f, (float) W, (float) H, Path.Direction.CW);
            maskPath.addRoundRect(pillRect, radius, radius, Path.Direction.CCW);

            Paint outer = new Paint(Paint.ANTI_ALIAS_FLAG);
            if (diy.outerColor2 != 0) {
                outer.setShader(new LinearGradient(0f, 0f, 0f, (float) H,
                        new int[]{diy.outerColor, diy.outerColor2}, null, Shader.TileMode.CLAMP));
            } else {
                outer.setColor(diy.outerColor);
            }
            outer.setStyle(Paint.Style.FILL);
            boolean outerVideoClear = diy.outerShowVideo && videoActive;
            if (!diy.outerShowMap && !outerVideoClear) {
                canvas.save();
                canvas.clipPath(maskPath);
                if (diy.outerShowWallpaper && diyWallpaper != null && !diyWallpaper.isRecycled()) {
                    drawDiyWallpaper(canvas, new RectF(0f, 0f, (float) W, (float) H), 0f, false);
                } else {
                    canvas.drawRect(0f, 0f, (float) W, (float) H, outer);
                }
                canvas.restore();
            }

            // DIY 边缘光晕（可调 0~30dp，左右亮上下淡颜色渐变，颜色可选/默认跟随内部颜色；
            // 外部壁纸开启时由“外部壁纸光晕开关”控制是否绘制）
            final boolean outerWallpaperOn = diy.outerShowWallpaper && diyWallpaper != null && !diyWallpaper.isRecycled();
            final boolean drawGlow = diy.glowDp > 0f && !(outerWallpaperOn && !diy.glowOnOuterWallpaper);
            if (drawGlow) {
                final float glowPx = diy.glowDp * density;
                final int gc = diy.effectiveGlowColor();
                final int gr = Color.red(gc), gg = Color.green(gc), gb = Color.blue(gc);
                final float[] gStops = {0f, 0.25f, 0.5f, 0.75f, 1f};
                final float[] gFactors = {0.15f, 0.5f, 1f, 0.5f, 0.15f};
                Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
                glow.setStyle(Paint.Style.STROKE);
                glow.setStrokeJoin(Paint.Join.ROUND);
                final int passes = 12;
                for (int i = 0; i < passes; i++) {
                    float gt = (i + 1f) / passes;
                    float sw = Math.max(glowPx * (0.2f + 1.3f * gt), 1f);
                    float fade = (1f - gt) * (1f - gt);
                    int baseA = (int) (diy.glowDp * 14f * fade) + 2;
                    int[] cols = new int[gStops.length];
                    for (int k = 0; k < cols.length; k++) {
                        int a = Math.max(1, Math.min(255, (int) (baseA * gFactors[k])));
                        cols[k] = Color.argb(a, gr, gg, gb);
                    }
                    glow.setStrokeWidth(sw);
                    glow.setShader(new LinearGradient(0f, pillRect.top, 0f, pillRect.bottom,
                            cols, gStops, Shader.TileMode.CLAMP));
                    glow.setColor(Color.WHITE);
                    canvas.drawRoundRect(pillRect, radius, radius, glow);
                }
                glow.setShader(null);
            }

            // 若配置了图片壁纸但位图缺失（如被回收/加载失败），每帧重试一次解码
            if (diyWallpaper == null && diyWallpaperPath != null && diyWallpaperPath.length() > 0
                    && !MediaUtil.isVideoPath(diyWallpaperPath)) {
                try {
                    Bitmap retry = BitmapFactory.decodeFile(diyWallpaperPath);
                    if (retry != null) {
                        diyWallpaper = retry;
                    }
                } catch (Throwable ignored) {
                }
            }
            Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
            if (diy.innerColor2 != 0) {
                inner.setShader(new LinearGradient(pillRect.left, pillRect.top, pillRect.right, pillRect.bottom,
                        new int[]{diy.innerColor, diy.innerColor2}, null, Shader.TileMode.CLAMP));
            } else {
                inner.setColor(diy.innerColor);
            }
            inner.setStyle(Paint.Style.FILL);
            boolean innerVideoClear = diy.innerShowVideo && videoActive;
            if (!diy.innerShowMap && !innerVideoClear) {
                if (diy.innerShowWallpaper && diyWallpaper != null && !diyWallpaper.isRecycled()) {
                    drawDiyWallpaper(canvas, pillRect, radius, true);
                } else {
                    canvas.drawRoundRect(pillRect, radius, radius, inner);
                }
            }

            final float colW = pillRect.width() / 3f;
            drawDiyWidget(canvas, 0, colW, diy.leftWidget, diy.leftScale, pillRect);
            drawDiyWidget(canvas, 1, colW, diy.centerWidget, diy.centerScale, pillRect);
            drawDiyWidget(canvas, 2, colW, diy.rightWidget, diy.rightScale, pillRect);
        }

        private void drawAppleWidget(Canvas canvas, float colW, float rectH, int color) {
            android.text.TextPaint tp = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
            tp.setColor(color);
            tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            float textSize = Math.min(rectH * 0.10f, colW * 0.075f);
            tp.setTextSize(textSize);
            final String label = "CarPlay Ultra";
            float tw = tp.measureText(label);
            float logoH = Math.min(rectH * 0.14f, colW * 0.11f);
            float logoW = logoH * 384f / 512f;
            float gap = logoH * 0.22f;
            float total = logoW + gap + tw;
            float maxW = colW * 0.86f;
            if (maxW > 0f && total > maxW) {
                float k = maxW / total;
                logoH *= k;
                logoW *= k;
                gap *= k;
                textSize *= k;
                tp.setTextSize(textSize);
                tw *= k;
                total = maxW;
            }
            if (applePath == null || Math.abs(appleH - logoH) > 0.01f) {
                applePath = SvgPath.parse(APPLE_PATH_D);
                Matrix m = new Matrix();
                float sc = logoH / 512f;
                m.postScale(sc, sc);
                m.postTranslate(-384f * sc / 2f, -512f * sc / 2f);
                applePath.transform(m);
                appleH = logoH;
            }
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(color);
            p.setStyle(Paint.Style.FILL);
            float startX = -total / 2f;
            canvas.save();
            canvas.translate(startX + logoW / 2f, 0f);
            canvas.drawPath(applePath, p);
            canvas.restore();
            Paint.FontMetrics fm = tp.getFontMetrics();
            float baseline = -(fm.ascent + fm.descent) / 2f;
            canvas.drawText(label, startX + logoW + gap, baseline, tp);
        }

        private void drawDiyWallpaper(Canvas canvas, RectF dst, float radius, boolean rounded) {
            if (diyWallpaper == null || diyWallpaper.isRecycled()) {
                return;
            }
            if (diyWallpaperPath != null && MediaUtil.isVideoPath(diyWallpaperPath)) {
                return;
            }
            if (rounded) {
                pillPath.reset();
                pillPath.addRoundRect(dst, radius, radius, Path.Direction.CW);
                canvas.save();
                canvas.clipPath(pillPath);
            }
            drawCoverBitmap(canvas, diyWallpaper, dst);
            if (rounded) {
                canvas.restore();
            }
        }

        /** DIY 部件：支持 offset 偏移（相对药丸宽/高比例），以列原点 + 偏移量绘制 */
        private void drawDiyWidget(Canvas canvas, int slot, float colW, int type, float scale, RectF rect) {
            if (type == DiyConfig.W_NONE || colW <= 0f) {
                return;
            }
            final float offX = rect.width() * diy.offX(slot);
            final float offY = rect.height() * diy.offY(slot);
            final float cx = rect.left + colW * (slot + 0.5f) + offX;
            final float cy = rect.centerY() + offY;
            canvas.save();
            canvas.translate(cx, cy);
            canvas.scale(scale, scale);
            if (type == DiyConfig.W_SPEED) {
                android.text.TextPaint p = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(Color.WHITE);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(Math.min(colW * 0.42f, rect.height() * 0.20f));
                p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                String s = String.valueOf(Math.round(diy.speed));
                Paint.FontMetrics fm = p.getFontMetrics();
                canvas.drawText(s, 0f, -(fm.descent + fm.ascent) / 2f, p);
                p.setTextSize(p.getTextSize() * 0.42f);
                Paint.FontMetrics fm2 = p.getFontMetrics();
                canvas.drawText("km/h", 0f, p.getTextSize() * 1.05f - (fm2.descent + fm2.ascent) / 2f, p);
            } else if (type == DiyConfig.W_GEAR) {
                android.text.TextPaint p = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(Color.WHITE);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(Math.min(colW * 0.55f, rect.height() * 0.28f));
                p.setTypeface(Typeface.DEFAULT_BOLD);
                Paint.FontMetrics fm = p.getFontMetrics();
                canvas.drawText(diy.gear == null ? "P" : diy.gear, 0f, -(fm.descent + fm.ascent) / 2f, p);
            } else if (type == DiyConfig.W_MUSIC) {
                float size = Math.min(colW * 0.72f, rect.height() * 0.42f);
                RectF dst = new RectF(-size / 2f, -size / 2f, size / 2f, size / 2f);
                drawCover(canvas, dst, size * 0.16f);
            } else if (type == DiyConfig.W_APPLE) {
                drawAppleWidget(canvas, colW, rect.height(), diy.appleColor);
            } else if (type == DiyConfig.W_TEXT) {
                drawTextWidget(canvas, colW, rect.height(), diy.text(slot), diy.appleColor);
            }
            canvas.restore();
        }

        /** 自定义文字部件：单行自适应宽度，颜色取图标/文字颜色 */
        private void drawTextWidget(Canvas canvas, float colW, float rectH, String text, int color) {
            if (text == null || text.length() == 0) {
                return;
            }
            android.text.TextPaint tp = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
            tp.setColor(color);
            tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tp.setTextAlign(Paint.Align.CENTER);
            float size = Math.min(colW * 0.20f, rectH * 0.22f);
            tp.setTextSize(size);
            float maxW = colW * 0.9f;
            float tw = tp.measureText(text);
            if (maxW > 0f && tw > maxW) {
                tp.setTextSize(size * maxW / tw);
            }
            Paint.FontMetrics fm = tp.getFontMetrics();
            canvas.drawText(text, 0f, -(fm.ascent + fm.descent) / 2f, tp);
        }
    }

    /**
     * 视频壁纸层：TextureView + MediaPlayer 循环播放上传的视频，铺满整屏（center-crop）；
     * 仅当 DIY 开启且启用视频壁纸时显示；播放结束自动切换到下一段视频。
     */
    public class VideoLayer implements TextureView.SurfaceTextureListener {
        private TextureView textureView;
        private final List<String> playList = new ArrayList<String>();
        private String currentPath = "";
        private MediaPlayer player;
        private Surface surface;
        private boolean layerMode = false;
        private int index = 0;
        private volatile boolean videoPlayingFlag = false;

        public VideoLayer(Context context) {
        }

        /** 每次取用时都新建 TextureView（避免子类化 TextureView 在部分 ROM 上导致 SurfaceTexture 不建立） */
        public TextureView getView() {
            textureView = new TextureView(appContext);
            textureView.setOpaque(false);
            textureView.setAlpha(0f);
            textureView.setSurfaceTextureListener(this);
            textureView.setVisibility(View.VISIBLE);
            return textureView;
        }

        public boolean isPlaying() {
            return videoPlayingFlag;
        }

        public void setLayerMode(boolean wallpaper) {
            layerMode = wallpaper;
            updateVisibility();
        }

        public void applyPrefs(SharedPreferences sp) {
            // 必须以 Context 为 key（自定义 View 的 getSharedPreferences 返回名字为 null 的私有文件），
            // 不能直接读 sp；统一从 DiyConfig 取已加载配置。
            Context ctx = getContext().getApplicationContext();
            DiyConfig d = DiyConfig.get(ctx);
            d.load(ctx);
            boolean want = d.enabled && (d.innerShowVideo || d.outerShowVideo);
            rebuildPlaylist();
            Log.i("PillMask", "VideoLayer.applyPrefs want=" + want + " files=" + playList.size()
                    + " surface=" + (surface != null) + " layerMode=" + layerMode + " playing=" + videoPlayingFlag
                    + " wallpaperLayer=" + isWallpaperLayer + " mute=" + d.videoMute);
            if (!want || playList.isEmpty()) {
                releasePlayer();
                videoPlayingFlag = false;
                content.videoPlaying = false;
            } else {
                startPlaybackIfReady();
                applyMute(d.videoMute);
            }
            // 注意：want 由 DiyConfig.enabled && (innerShowVideo || outerShowVideo) 决定（applyPrefs 里已判断）
            updateVisibility();
            content.invalidate();
        }

        /** 是否允许视频画面显示：底层壁纸窗口 + 已播放 + DIY 开启且内/外显示视频开关至少一个打开。
         *  播放前提已由 applyPrefs 的 want=diy.enabled && (innerShowVideo || outerShowVideo) 保证，
         *  此处不再做主题门控（否则地图/地图音乐主题下即使用户开启 DIY+视频，也会出现“只有声音没有画面”）。 */
        private boolean videoAllowed() {
            Context ctx = getContext().getApplicationContext();
            DiyConfig dd = DiyConfig.get(ctx);
            boolean showVideo = dd.enabled && (dd.innerShowVideo || dd.outerShowVideo);
            return layerMode && videoPlayingFlag && showVideo;
        }

        /** 视频静音控制（MediaPlayer 默认有声，需显式 setVolume(0,0)） */
        private void applyMute(boolean mute) {
            if (player != null) {
                try {
                    float v = mute ? 0f : 1f;
                    player.setVolume(v, v);
                } catch (Throwable ignored) {
                }
            }
        }

        private void updateVisibility() {
            // TextureView 始终可见以保持 SurfaceTexture；用 alpha 0/1 控制画面显示
            if (textureView != null) {
                textureView.setAlpha(videoAllowed() ? 1f : 0f);
            }
        }

        private void rebuildPlaylist() {
            playList.clear();
            File up = new File(appContext.getFilesDir(), "uploads");
            if (up.isDirectory()) {
                File[] fs = up.listFiles();
                if (fs != null) {
                    Arrays.sort(fs, new Comparator<File>() {
                        @Override
                        public int compare(File a, File b) {
                            return Long.compare(a.lastModified(), b.lastModified());
                        }
                    });
                    for (File f : fs) {
                        String n = f.getName();
                        if (n.startsWith("video_") && (n.endsWith(".mp4") || n.endsWith(".webm") || n.endsWith(".3gp"))) {
                            playList.add(f.getAbsolutePath());
                        }
                    }
                }
            }
            if (playList.isEmpty()) {
                return;
            }
            if (index >= playList.size()) {
                index = 0;
            }
            if (!playList.contains(currentPath)) {
                currentPath = playList.get(index);
            }
        }

        private void startPlaybackIfReady() {
            if (playList.isEmpty() || surface == null || !surface.isValid()) {
                Log.i("PillMask", "startPlayback blocked: files=" + playList.size() + " surface=" + (surface != null)
                        + (surface != null ? " valid=" + surface.isValid() : ""));
                return;
            }
            if (player != null) {
                try {
                    if (player.isPlaying()) {
                        return;
                    }
                } catch (Throwable ignored) {
                }
            }
            releasePlayer();
            try {
                String path = playList.get(index % playList.size());
                currentPath = path;
                MediaPlayer mp = new MediaPlayer();
                // 音频共存：不申请音频焦点（不打断其他音乐软件），使用引导类用途让系统与音乐混音。
                mp.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build());
                mp.setDataSource(path);
                mp.setSurface(surface);
                mp.setLooping(playList.size() <= 1);
                mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                    @Override
                    public void onCompletion(MediaPlayer m) {
                        if (playList.size() > 1) {
                            index = (index + 1) % playList.size();
                            startPlaybackIfReady();
                        }
                    }
                });
                mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                    @Override
                    public boolean onError(MediaPlayer m, int what, int extra) {
                        videoPlayingFlag = false;
                        content.videoPlaying = false;
                        updateVisibility();
                        return true;
                    }
                });
                // 等比填充（center-crop）：保持视频画面比例不变，放大到铺满整屏并裁掉多余边
                mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
                mp.prepare();
                mp.start();
                player = mp;
                try {
                    Context appCtx = getContext().getApplicationContext();
                    float v = DiyConfig.get(appCtx).videoMute ? 0f : 1f;
                    mp.setVolume(v, v);
                } catch (Throwable ignored) {
                }
                videoPlayingFlag = true;
                content.videoPlaying = true;
                updateVisibility();
                content.invalidate();
            } catch (Throwable t) {
                videoPlayingFlag = false;
                content.videoPlaying = false;
                updateVisibility();
            }
        }

        private void releasePlayer() {
            if (player != null) {
                try {
                    player.stop();
                } catch (Throwable ignored) {
                }
                try {
                    player.release();
                } catch (Throwable ignored) {
                }
                player = null;
            }
            videoPlayingFlag = false;
        }

        @Override
        public void onSurfaceTextureAvailable(SurfaceTexture st, int width, int height) {
            surface = new Surface(st);
            if (player != null) {
                try {
                    player.setSurface(surface);
                } catch (Throwable ignored) {
                }
            }
            startPlaybackIfReady();
        }

        @Override
        public void onSurfaceTextureSizeChanged(SurfaceTexture st, int width, int height) {
            // 布局尺寸变化后重新应用“等比填充裁切”，保证比例不变且铺满
            if (player != null) {
                try {
                    player.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
                } catch (Throwable ignored) {
                }
            }
            if (textureView != null) {
                // 强制重绘一次，避免 SurfaceTexture 尺寸变化后上一帧的缩放状态残留
                textureView.postInvalidate();
            }
        }

        @Override
        public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
            if (player != null) {
                try {
                    player.setSurface(null);
                } catch (Throwable ignored) {
                }
            }
            if (surface != null) {
                try {
                    surface.release();
                } catch (Throwable ignored) {
                }
                surface = null;
            }
            return true;
        }

        @Override
        public void onSurfaceTextureUpdated(SurfaceTexture st) {
        }

    }
}
