package com.xlsyn.pillmask;

import android.content.Context;
import android.content.SharedPreferences;

/** 主题 DIY 配置：边距 / 遮罩形状 / 内外颜色透明度 / 部件 / 文字 / 壁纸 / 视频 / 风格 */
public final class DiyConfig {

    public static final String PREFS = "pillmask_diy";

    // 遮罩形状
    public static final int SHAPE_PILL = 0;
    public static final int SHAPE_RECT = 1;
    public static final int SHAPE_FULL = 2;
    public static final int SHAPE_SOLID = 3;

    // 部件类型
    public static final int W_NONE = 0;
    public static final int W_SPEED = 1;
    public static final int W_GEAR = 2;
    public static final int W_MUSIC = 3;
    public static final int W_APPLE = 4;
    public static final int W_TEXT = 5;

    public boolean enabled = false;
    public int shape = SHAPE_PILL;
    public float marginLeft = 0f;
    public float marginTop = 0f;
    public float marginRight = 0f;
    public float marginBottom = 0f;
    public int innerColor = 0x00000000;   // ARGB：透明，透出底层
    public int outerColor = 0xFF000000;   // ARGB：黑色
    public int innerColor2 = 0;           // 非 0：内渐变第二色
    public int outerColor2 = 0;           // 非 0：外渐变第二色
    public boolean innerShowMap = false;  // 内部区域透明，透出底层地图
    public boolean outerShowMap = false;  // 外部区域透明，透出底层地图
    public boolean innerShowWallpaper = false; // 内部区域显示上传的壁纸
    public boolean outerShowWallpaper = false; // 外部区域显示上传的壁纸
    public float glowDp = 0f;                  // DIY 形状边缘光晕（dp，0=关闭，0~30）
    public int glowColor = 0;                  // 光晕颜色（ARGB，0=跟随内部颜色 RGB）
    public boolean glowOnOuterWallpaper = true; // 外部壁纸开启时是否仍显示光晕开关
    public int appleColor = 0xFFFFFFFF;        // 「苹果图标 CarPlay Ultra」/ 自定义文字颜色，默认白色
    public int leftWidget = W_NONE;
    public int centerWidget = W_NONE;
    public int rightWidget = W_NONE;
    public float leftScale = 1f;
    public float centerScale = 1f;
    public float rightScale = 1f;
    // 部件位置偏移（相对药丸宽/高的比例，-45%~45% / -35%~35%）
    public float leftOffX = 0f, leftOffY = 0f;
    public float centerOffX = 0f, centerOffY = 0f;
    public float rightOffX = 0f, rightOffY = 0f;
    // 自定义文字（W_TEXT 部件）
    public String leftText = "";
    public String centerText = "";
    public String rightText = "";
    public String wallpaperPath = "";
    public boolean useVideoWallpaper = false;  // 兼容旧字段（v4.1 起不再使用，统一由 innerShowVideo/outerShowVideo 控制）
    public boolean innerShowVideo = false;     // 内部区域显示视频（仅 DIY 模式且开关打开时播放）
    public boolean outerShowVideo = false;     // 外部区域显示视频（仅 DIY 模式且开关打开时播放）
    public boolean videoMute = true;           // 视频静音（默认静音）
    public int videoLoopIndex = 0;             // 视频循环索引（用于播放列表轮换）
    public float speed = 0f;
    public String gear = "P";

    private static volatile DiyConfig instance;

    public static DiyConfig get(Context context) {
        if (instance == null) {
            synchronized (DiyConfig.class) {
                if (instance == null) {
                    instance = new DiyConfig();
                    instance.load(context);
                }
            }
        }
        return instance;
    }

    public void load(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        enabled = sp.getBoolean("enabled", false);
        shape = sp.getInt("shape", SHAPE_PILL);
        marginLeft = cl(sp.getFloat("margin_left", 0f), 0f, 0.45f);
        marginTop = cl(sp.getFloat("margin_top", 0f), 0f, 0.45f);
        marginRight = cl(sp.getFloat("margin_right", 0f), 0f, 0.45f);
        marginBottom = cl(sp.getFloat("margin_bottom", 0f), 0f, 0.45f);
        innerColor = sp.getInt("inner_color", 0x00000000);
        outerColor = sp.getInt("outer_color", 0xFF000000);
        innerColor2 = sp.getInt("inner_color2", 0);
        outerColor2 = sp.getInt("outer_color2", 0);
        innerShowMap = sp.getBoolean("inner_show_map", false);
        outerShowMap = sp.getBoolean("outer_show_map", false);
        wallpaperPath = sp.getString("wallpaper_path", "");
        innerShowWallpaper = sp.getBoolean("inner_show_wallpaper", wallpaperPath.length() > 0);
        outerShowWallpaper = sp.getBoolean("outer_show_wallpaper", false);
        glowDp = cl(sp.getFloat("glow_dp", 0f), 0f, 30f);
        glowColor = sp.getInt("glow_color", 0);
        glowOnOuterWallpaper = sp.getBoolean("glow_on_outer_wallpaper", true);
        appleColor = sp.getInt("apple_color", 0xFFFFFFFF);
        leftWidget = sp.getInt("widget_left", W_NONE);
        centerWidget = sp.getInt("widget_center", W_NONE);
        rightWidget = sp.getInt("widget_right", W_NONE);
        leftScale = cl(sp.getFloat("scale_left", 1f), 0.4f, 2.5f);
        centerScale = cl(sp.getFloat("scale_center", 1f), 0.4f, 2.5f);
        rightScale = cl(sp.getFloat("scale_right", 1f), 0.4f, 2.5f);
        leftOffX = cl(sp.getFloat("offx_left", 0f), -0.45f, 0.45f);
        leftOffY = cl(sp.getFloat("offy_left", 0f), -0.35f, 0.35f);
        centerOffX = cl(sp.getFloat("offx_center", 0f), -0.45f, 0.45f);
        centerOffY = cl(sp.getFloat("offy_center", 0f), -0.35f, 0.35f);
        rightOffX = cl(sp.getFloat("offx_right", 0f), -0.45f, 0.45f);
        rightOffY = cl(sp.getFloat("offy_right", 0f), -0.35f, 0.35f);
        leftText = sp.getString("text_left", "");
        centerText = sp.getString("text_center", "");
        rightText = sp.getString("text_right", "");
        innerShowVideo = sp.getBoolean("inner_show_video", false);
        outerShowVideo = sp.getBoolean("outer_show_video", false);
        videoMute = sp.getBoolean("video_mute", true);
        useVideoWallpaper = sp.getBoolean("use_video_wallpaper", false);
        videoLoopIndex = sp.getInt("video_loop_index", 0);
        speed = sp.getFloat("speed", 0f);
        gear = sp.getString("gear", "P");
    }

    public static void saveBool(Context c, String k, boolean v) { sp(c).edit().putBoolean(k, v).apply(); }
    public static void saveInt(Context c, String k, int v) { sp(c).edit().putInt(k, v).apply(); }
    public static void saveFloat(Context c, String k, float v) { sp(c).edit().putFloat(k, v).apply(); }
    public static void saveString(Context c, String k, String v) { sp(c).edit().putString(k, v).apply(); }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void reload(Context c) {
        if (instance != null) {
            instance.load(c);
        }
    }

    // ---------------- 自定义风格（5 种保存槽位） ----------------
    private static final String[] STYLE_KEYS = {
            "inner_color", "outer_color", "inner_color2", "outer_color2",
            "glow_dp", "glow_color", "glow_on_outer_wallpaper",
            "shape", "margin_left", "margin_top", "margin_right", "margin_bottom",
            "inner_show_map", "outer_show_map", "inner_show_wallpaper", "outer_show_wallpaper",
            "apple_color", "widget_left", "widget_center", "widget_right",
            "scale_left", "scale_center", "scale_right",
            "offx_left", "offy_left", "offx_center", "offy_center", "offx_right", "offy_right",
            "text_left", "text_center", "text_right",
            "inner_show_video", "outer_show_video", "video_mute", "wallpaper_path"
    };

    /** 风格描述（未保存返回 null） */
    public static String getStyleDesc(Context c, int slot) {
        return sp(c).getString("style_" + slot + "_desc", null);
    }

    /** 把当前 DIY 全部配置保存到风格槽位 slot（0~4） */
    public static void saveStyle(Context c, int slot) {
        SharedPreferences cur = sp(c);
        SharedPreferences.Editor ed = cur.edit();
        SharedPreferences src = cur;
        for (String k : STYLE_KEYS) {
            Object v = src.getAll().get(k);
            if (v instanceof Boolean) ed.putBoolean("style_" + slot + "_" + k, (Boolean) v);
            else if (v instanceof Integer) ed.putInt("style_" + slot + "_" + k, (Integer) v);
            else if (v instanceof Float) ed.putFloat("style_" + slot + "_" + k, (Float) v);
            else if (v instanceof String) ed.putString("style_" + slot + "_" + k, (String) v);
        }
        ed.putString("style_" + slot + "_desc", "已保存");
        ed.apply();
    }

    /** 把风格槽位 slot 的配置应用回当前 DIY 配置 */
    public static void applyStyle(Context c, int slot) {
        SharedPreferences.Editor ed = sp(c).edit();
        for (String k : STYLE_KEYS) {
            String key = "style_" + slot + "_" + k;
            Object v = sp(c).getAll().get(key);
            if (v instanceof Boolean) ed.putBoolean(k, (Boolean) v);
            else if (v instanceof Integer) ed.putInt(k, (Integer) v);
            else if (v instanceof Float) ed.putFloat(k, (Float) v);
            else if (v instanceof String) ed.putString(k, (String) v);
        }
        ed.apply();
        reload(c);
    }

    public static void reset(Context c) {
        sp(c).edit().clear().apply();
        if (instance != null) {
            instance.load(c);
        }
    }

    public int widget(int slot) {
        return slot == 0 ? leftWidget : slot == 1 ? centerWidget : rightWidget;
    }

    public float offX(int slot) { return slot == 0 ? leftOffX : slot == 1 ? centerOffX : rightOffX; }
    public float offY(int slot) { return slot == 0 ? leftOffY : slot == 1 ? centerOffY : rightOffY; }
    public float scale(int slot) { return slot == 0 ? leftScale : slot == 1 ? centerScale : rightScale; }
    public String text(int slot) {
        String t = slot == 0 ? leftText : slot == 1 ? centerText : rightText;
        return t == null ? "" : t;
    }

    /** 实际生效的 DIY 光晕颜色：未单独设置（glowColor==0）时跟随内部颜色 RGB，内部无 RGB 用青蓝兜底 */
    public int effectiveGlowColor() {
        if (glowColor != 0) {
            return 0xFF000000 | (glowColor & 0xFFFFFF);
        }
        int rgb = innerColor & 0xFFFFFF;
        if (rgb == 0) {
            rgb = 0x35C8FF;
        }
        return 0xFF000000 | rgb;
    }

    private static float cl(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
