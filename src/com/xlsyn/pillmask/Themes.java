package com.xlsyn.pillmask;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 主题注册表。每个主题是一组「药丸大小 + 边框/光晕/内容」参数。
 *  - 地图主题（id=map）：第 1 个主题，药丸透明孔透出底层地图 + 细亮线 + 渐变光晕
 *  - 纯白主题（id=white）：第 2 个主题，孔外纯黑、孔内纯白不透明，中间 Apple 标志 + CarPlay Ultra，右侧封面方块
 *  - 青绿主题（id=teal）：第 3 个主题，青绿药丸（无图标/文字），封面方块居中并放大
 * 以后新增主题只需在 ALL 里追加一项，界面主题列表会自动多出一行。
 */
public final class Themes {

    public static final String PREFS = "pillmask";
    public static final String KEY_THEME = "theme_id";

    /** 样式：透明孔 + 亮线 + 光晕（地图主题） */
    public static final int STYLE_MAP = 0;
    /** 样式：不透明纯白药丸 + Apple 标志 + CarPlay Ultra + 封面方块（纯白主题） */
    public static final int STYLE_WHITE = 1;
    /** 样式：青绿药丸 + 居中放大封面（青绿主题） */
    public static final int STYLE_TEAL = 2;
    /** 样式：壁纸药丸 + 右侧缩小封面（壁纸主题） */
    public static final int STYLE_WALLPAPER = 3;
    /** 样式：地图药丸 + 右侧音乐卡片（地图音乐主题） */
    public static final int STYLE_MAP_MUSIC = 4;
    /** 样式：紫色药丸（左亮右暗横向渐变）+ 右侧音乐封面（紫色心情） */
    public static final int STYLE_PURPLE = 5;

    public static final class Theme {
        public final String id;
        public final String name;
        public final String desc;
        public final int style;
        public final int pillColorTop;    // 纯色主题药丸底色（渐变上）
        public final int pillColorBottom; // 纯色主题药丸底色（渐变下）
        public final float wRatio;
        public final float hRatio;
        public final float radiusRatio;
        public final float ringDp;
        public final float glowDp;
        public final int ringColor;
        public final int glowColor;
        public final float glowAlpha;
        public final float[] glowStops;
        public final float[] glowFactors;
        public final int[] gradientColors; // 可选：光晕/边框的颜色渐变（按 glowStops 位置），null 则只用单一 glowColor
        public final int wallpaperResId;   // 可选：药丸内部壁纸资源 ID，0 = 不使用壁纸
        public final boolean glowFromWallpaper; // 光晕颜色是否从壁纸采样
        public final boolean horizontalFill;    // 药丸底色是否横向渐变（左正常右暗）
        public final boolean diagonalFill;      // 药丸底色是否斜向渐变（左上正常、右下更暗）

        public Theme(String id, String name, String desc, int style,
                     int pillColorTop, int pillColorBottom,
                     float wRatio, float hRatio, float radiusRatio,
                     float ringDp, float glowDp, int ringColor, int glowColor,
                     float glowAlpha, float[] glowStops, float[] glowFactors, int[] gradientColors,
                     int wallpaperResId, boolean glowFromWallpaper, boolean horizontalFill,
                     boolean diagonalFill) {
            this.id = id;
            this.name = name;
            this.desc = desc;
            this.style = style;
            this.pillColorTop = pillColorTop;
            this.pillColorBottom = pillColorBottom;
            this.wRatio = wRatio;
            this.hRatio = hRatio;
            this.radiusRatio = radiusRatio;
            this.ringDp = ringDp;
            this.glowDp = glowDp;
            this.ringColor = ringColor;
            this.glowColor = glowColor;
            this.glowAlpha = glowAlpha;
            this.glowStops = glowStops;
            this.glowFactors = glowFactors;
            this.gradientColors = gradientColors;
            this.wallpaperResId = wallpaperResId;
            this.glowFromWallpaper = glowFromWallpaper;
            this.horizontalFill = horizontalFill;
            this.diagonalFill = diagonalFill;
        }
    }

    /** 地图主题（第 1 个主题）：0.86×0.80 胶囊，0.7dp #1E9AC9 细线，7dp 渐变光晕 */
    public static final Theme MAP = new Theme(
            "map", "地图主题", "药丸遮罩 · 左右亮上下暗渐变光晕", STYLE_MAP,
            0x00000000, 0x00000000,
            0.86f, 0.80f, 0.5f,
            0.7f, 7f, 0xFF1E9AC9, 0xFF35C8FF, 60f,
            new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
            new float[]{0.15f, 0.50f, 1.00f, 0.50f, 0.15f}, null, 0, false, false, false);

    /** 纯白主题（第 2 个主题）：纯白不透明药丸 + Apple 标志 + CarPlay Ultra + 右侧网易云封面 */
    public static final Theme WHITE = new Theme(
            "white", "纯白主题", "纯白药丸 · Apple 标志 + 网易云封面", STYLE_WHITE,
            0xFFFFFFFF, 0xFFFFFFFF,
            0.86f, 0.80f, 0.5f,
            0f, 0f, 0x00000000, 0x00000000, 0f,
            new float[]{0f, 1f}, new float[]{1f, 1f}, null, 0, false, false, false);

    /** 青绿主题（第 3 个主题）：青绿药丸，无图标/文字，封面居中放大 */
    public static final Theme TEAL = new Theme(
            "teal", "青绿主题", "青绿药丸 · 青绿渐变光晕 + 居中封面", STYLE_TEAL,
            0xFF0E7B7E, 0xFF084F54,
            0.86f, 0.80f, 0.5f,
            2.4f, 12f, 0xFF5CE5D8, 0xFF5CE5D8, 120f,
            new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
            new float[]{0.15f, 0.50f, 1.00f, 0.50f, 0.15f},
            new int[]{0xFF1C5F63, 0xFF2C8D8E, 0xFF7CF7E8, 0xFF2C8D8E, 0xFF1C5F63}, 0, false, false, false);

    /** 壁纸主题（第 4 个主题）：药丸内部铺用户提供的壁纸，无标志文字，封面缩小移到右侧 */
    public static final Theme WALLPAPER = new Theme(
            "wallpaper", "壁纸主题", "壁纸药丸 · 右侧小封面", STYLE_WALLPAPER,
            0xFF0A1230, 0xFF0A1230,
            0.86f, 0.80f, 0.5f,
            2.4f, 12f, 0xFFFFFFFF, 0xFFFFFFFF, 120f,
            new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
            new float[]{0.15f, 0.50f, 1.00f, 0.50f, 0.15f}, null,
            R.drawable.wallpaper, true, false, false);

    /** 地图音乐主题（第 5 个主题）：在地图主题基础上，药丸右侧叠加网易云音乐卡片 */
    public static final Theme MAP_MUSIC = new Theme(
            "mapmusic", "地图音乐主题", "地图药丸 · 右侧音乐卡片", STYLE_MAP_MUSIC,
            0xFF0A1230, 0xFF0A1230,
            0.86f, 0.80f, 0.5f,
            0.7f, 7f, 0xFF1E9AC9, 0xFF35C8FF, 60f,
            new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
            new float[]{0.15f, 0.50f, 1.00f, 0.50f, 0.15f}, null, 0, false, false, false);

    /** 紫色心情（第 6 个主题）：参考图紫色 #422D66，左正常右暗横向渐变，右侧音乐封面，青绿式左右亮上下淡光晕 */
    public static final Theme PURPLE = new Theme(
            "purple", "紫色心情", "紫色药丸 · 左上正常右下更暗斜渐变 + 右侧封面", STYLE_PURPLE,
            0xFF422D66, 0xFF140E26,
            0.86f, 0.80f, 0.5f,
            2.4f, 12f, 0xFFB388FF, 0xFFB388FF, 120f,
            new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
            new float[]{0.15f, 0.50f, 1.00f, 0.50f, 0.15f},
            new int[]{0xFF4C3B7A, 0xFF6D4FB0, 0xFFB388FF, 0xFF6D4FB0, 0xFF4C3B7A},
            0, false, false, true);

    /** 全部主题（按设计顺序）。后续新主题追加在这里。 */
    public static final Theme[] ALL = new Theme[]{ MAP, WHITE, TEAL, WALLPAPER, MAP_MUSIC, PURPLE };

    public static final Theme DEFAULT = MAP;

    private Themes() {
    }

    public static Theme byId(String id) {
        if (id == null) {
            return null;
        }
        for (Theme t : ALL) {
            if (t.id.equals(id)) {
                return t;
            }
        }
        return null;
    }

    public static Theme current(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Theme t = byId(sp.getString(KEY_THEME, DEFAULT.id));
        return t != null ? t : DEFAULT;
    }

    /** 切换主题：同时清掉临时的调参覆盖值，让主题按设计参数完整呈现 */
    public static void select(Context context, String id) {
        if (byId(id) == null) {
            return;
        }
        SharedPreferences.Editor ed = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        ed.putString(KEY_THEME, id);
        ed.remove("w_ratio"); ed.remove("h_ratio"); ed.remove("radius_ratio");
        ed.remove("ring_dp"); ed.remove("glow_dp"); ed.remove("ring_color");
        ed.remove("glow_color"); ed.remove("glow_alpha"); ed.remove("target_display_id");
        ed.apply();
    }
}
