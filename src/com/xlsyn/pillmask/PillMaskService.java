package com.xlsyn.pillmask;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;

/**
 * 遮罩前台服务：
 *  - 找到分屏/副屏（displayId != 0 的显示设备），用 createDisplayContext(display) 得到该屏幕的 Context；
 *  - 取该屏幕的 WindowManager，挂载两个全屏 TYPE_APPLICATION_OVERLAY 窗口：
 *      1) PillMask（遮罩层）—— 画布遮罩 / 光晕 / 部件；
 *      2) PillMaskWallpaper（壁纸层）—— 视频壁纸 TextureView（窗口放最底层，透明，不抢触摸）；
 *  - 投屏层级：SELECT_LAYER 广播调层级上浮/下沉（BOTTOM=最底层 / NORMAL=顶层 / TOP 提升），
 *    TOUCH_PRIORITY 广播控制触摸优先级（悬浮窗是否接收触摸）；
 *  - 监听显示设备热插拔，分屏重建时自动重新挂载。
 */
public class PillMaskService extends Service {

    private static final String TAG = "PillMask";

    public static final String ACTION_STOP = "com.xlsyn.pillmask.action.STOP";
    public static final String ACTION_CONFIG = "com.xlsyn.pillmask.action.CONFIG";
    public static final String ACTION_LAYER = "com.xlsyn.pillmask.action.LAYER";
    /** Activity 发送的 DIY 变更广播（带 diy_reload 等参数，界面与 adb 均可使用） */
    public static final String ACTION_CONFIG_DIY = "com.xlsyn.pillmask.action.DIY";
    public static final String PREFS = "pillmask";

    /** 层级：0=最底层（壁纸层）/ 1=标准层（遮罩层）/ 2=上浮层（遮罩+触摸） */
    public static final int LAYER_BOTTOM = 0;
    public static final int LAYER_NORMAL = 1;
    public static final int LAYER_TOP = 2;

    private static final String CHANNEL_ID = "pillmask";
    private static final int NOTIF_ID = 0x5049;

    /** 供 Activity 展示的运行状态 */
    public static volatile boolean sRunning = false;
    public static volatile String sStatus = "未启动";
    public static volatile int sDisplayId = -1;
    public static volatile String sDisplayDesc = "";
    private static volatile String sThemeId = "";

    private Handler handler;
    private DisplayManager displayManager;
    private SharedPreferences prefs;
    private WindowManager overlayWm;
    private PillMaskView overlayView;
    private WindowManager.LayoutParams overlayLp;
    private PillMaskView wallpaperView;

    /** 应用内 DIY 广播接收器（onDestroy 需注销） */
    private BroadcastReceiver diyReceiver;

    /** 当前投屏层级（0 底 / 1 标准 / 2 上浮） */
    private int layerLevel = LAYER_NORMAL;
    /** 触摸优先级：true=悬浮窗接收触摸（长按 0.8s 可切换），false=穿透 */
    private boolean touchPriority = false;

    private final Runnable rebuildTask = new Runnable() {
        @Override
        public void run() {
            rebuildOverlay();
        }
    };

    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override
        public void onDisplayAdded(int displayId) {
            scheduleRebuild();
        }

        @Override
        public void onDisplayRemoved(int displayId) {
            scheduleRebuild();
        }

        @Override
        public void onDisplayChanged(int displayId) {
            scheduleRebuild();
        }
    };

    private final BroadcastReceiver configReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) {
                return;
            }
            String action = intent.getAction();
            if (ACTION_STOP.equals(action)) {
                stopSelf();
                return;
            }
            if (ACTION_CONFIG.equals(action)) {
                handleConfig(intent);
                return;
            }
            if (ACTION_LAYER.equals(action)) {
                Bundle b = intent.getExtras();
                if (b != null) {
                    String mode = b.getString("mode", "");
                    if ("up".equals(mode)) {
                        setLayerLevel(Math.min(LAYER_TOP, layerLevel + 1));
                    } else if ("down".equals(mode)) {
                        setLayerLevel(Math.max(LAYER_BOTTOM, layerLevel - 1));
                    } else if (b.containsKey("layer_level")) {
                        setLayerLevel(b.getInt("layer_level", LAYER_NORMAL));
                    }
                    if (b.containsKey("touch_priority")) {
                        setTouchPriority(b.getBoolean("touch_priority", touchPriority));
                    }
                }
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        handler = new Handler(Looper.getMainLooper());
        displayManager = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        layerLevel = prefs.getInt("layer_level", LAYER_NORMAL);
        touchPriority = prefs.getBoolean("touch_priority", false);

        createNotificationChannel();
        startForeground(NOTIF_ID, buildNotification());

        displayManager.registerDisplayListener(displayListener, handler);
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_STOP);
        filter.addAction(ACTION_CONFIG);
        if (true) {
            diyReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent i) {
                    DiyConfig.reload(PillMaskService.this);
                    if (overlayView != null) {
                        overlayView.applyPrefs(prefs);
                    }
                    if (wallpaperView != null) {
                        wallpaperView.applyPrefs(prefs);
                    }
                }
            };
            registerReceiver(diyReceiver, new IntentFilter(ACTION_CONFIG_DIY));
        }
        filter.addAction(ACTION_LAYER);
        registerReceiver(configReceiver, filter);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        rebuildOverlay();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        try {
            displayManager.unregisterDisplayListener(displayListener);
        } catch (Throwable ignored) {
        }
        try {
            unregisterReceiver(configReceiver);
        } catch (Throwable ignored) {
        }
        try {
            if (diyReceiver != null) {
                unregisterReceiver(diyReceiver);
            }
        } catch (Throwable ignored) {
        }
        handler.removeCallbacksAndMessages(null);
        removeOverlay();
        sRunning = false;
        sStatus = "已停止";
        super.onDestroy();
    }

    private void scheduleRebuild() {
        handler.removeCallbacks(rebuildTask);
        handler.postDelayed(rebuildTask, 500L);
    }

    /** 解析 adb 广播 / 界面下发的配置：药丸比例、圈宽、颜色、目标屏、DIY 参数 */
    private void handleConfig(Intent intent) {
        Bundle b = intent.getExtras();
        if (b == null) {
            return;
        }
        SharedPreferences.Editor ed = prefs.edit();
        boolean dirtyView = false;
        boolean dirtyDisplay = false;

        Float f;
        f = getFloat(b, "w_ratio");
        if (f != null) { ed.putFloat("w_ratio", f); dirtyView = true; }
        f = getFloat(b, "h_ratio");
        if (f != null) { ed.putFloat("h_ratio", f); dirtyView = true; }
        f = getFloat(b, "radius_ratio");
        if (f != null) { ed.putFloat("radius_ratio", f); dirtyView = true; }
        f = getFloat(b, "ring_dp");
        if (f != null) { ed.putFloat("ring_dp", f); dirtyView = true; }
        f = getFloat(b, "glow_dp");
        if (f != null) { ed.putFloat("glow_dp", f); dirtyView = true; }
        f = getFloat(b, "glow_alpha");
        if (f != null) { ed.putFloat("glow_alpha", f); dirtyView = true; }

        Integer color = getColor(b, "ring_color");
        if (color != null) { ed.putInt("ring_color", color); dirtyView = true; }
        color = getColor(b, "glow_color");
        if (color != null) { ed.putInt("glow_color", color); dirtyView = true; }

        // DIY 参数：边距、形状、内外颜色透明度、部件与缩放、上传壁纸 / 视频、文字、光晕
        Float df;
        df = getFloat(b, "diy_margin_left");
        if (df != null) { DiyConfig.saveFloat(this, "margin_left", df / 100f); dirtyView = true; }
        df = getFloat(b, "diy_margin_top");
        if (df != null) { DiyConfig.saveFloat(this, "margin_top", df / 100f); dirtyView = true; }
        df = getFloat(b, "diy_margin_right");
        if (df != null) { DiyConfig.saveFloat(this, "margin_right", df / 100f); dirtyView = true; }
        df = getFloat(b, "diy_margin_bottom");
        if (df != null) { DiyConfig.saveFloat(this, "margin_bottom", df / 100f); dirtyView = true; }
        Integer di;
        di = getInt(b, "diy_shape");
        if (di != null) { DiyConfig.saveInt(this, "shape", di); dirtyView = true; }
        Integer dc = getColor(b, "diy_inner_color");
        if (dc != null) { DiyConfig.saveInt(this, "inner_color", dc); dirtyView = true; }
        dc = getColor(b, "diy_outer_color");
        if (dc != null) { DiyConfig.saveInt(this, "outer_color", dc); dirtyView = true; }
        dc = getColor(b, "diy_inner_color2");
        if (dc != null) { DiyConfig.saveInt(this, "inner_color2", dc); dirtyView = true; }
        dc = getColor(b, "diy_outer_color2");
        if (dc != null) { DiyConfig.saveInt(this, "outer_color2", dc); dirtyView = true; }
        di = getInt(b, "diy_widget_left");
        if (di != null) { DiyConfig.saveInt(this, "widget_left", di); dirtyView = true; }
        di = getInt(b, "diy_widget_center");
        if (di != null) { DiyConfig.saveInt(this, "widget_center", di); dirtyView = true; }
        di = getInt(b, "diy_widget_right");
        if (di != null) { DiyConfig.saveInt(this, "widget_right", di); dirtyView = true; }
        df = getFloat(b, "diy_scale_left");
        if (df != null) { DiyConfig.saveFloat(this, "scale_left", df); dirtyView = true; }
        df = getFloat(b, "diy_scale_center");
        if (df != null) { DiyConfig.saveFloat(this, "scale_center", df); dirtyView = true; }
        df = getFloat(b, "diy_scale_right");
        if (df != null) { DiyConfig.saveFloat(this, "scale_right", df); dirtyView = true; }
        df = getFloat(b, "diy_offx_left");
        if (df != null) { DiyConfig.saveFloat(this, "offx_left", df); dirtyView = true; }
        df = getFloat(b, "diy_offy_left");
        if (df != null) { DiyConfig.saveFloat(this, "offy_left", df); dirtyView = true; }
        df = getFloat(b, "diy_offx_center");
        if (df != null) { DiyConfig.saveFloat(this, "offx_center", df); dirtyView = true; }
        df = getFloat(b, "diy_offy_center");
        if (df != null) { DiyConfig.saveFloat(this, "offy_center", df); dirtyView = true; }
        df = getFloat(b, "diy_offx_right");
        if (df != null) { DiyConfig.saveFloat(this, "offx_right", df); dirtyView = true; }
        df = getFloat(b, "diy_offy_right");
        if (df != null) { DiyConfig.saveFloat(this, "offy_right", df); dirtyView = true; }
        String ds;
        ds = b.getString("diy_text_left");
        if (ds != null) { DiyConfig.saveString(this, "text_left", ds); dirtyView = true; }
        ds = b.getString("diy_text_center");
        if (ds != null) { DiyConfig.saveString(this, "text_center", ds); dirtyView = true; }
        ds = b.getString("diy_text_right");
        if (ds != null) { DiyConfig.saveString(this, "text_right", ds); dirtyView = true; }
        if (b.containsKey("diy_wallpaper")) {
            Object wp = b.get("diy_wallpaper");
            if (wp instanceof String) { DiyConfig.saveString(this, "wallpaper_path", (String) wp); dirtyView = true; }
        }
        if (b.containsKey("diy_inner_show_video")) {
            DiyConfig.saveBool(this, "inner_show_video", b.getBoolean("diy_inner_show_video")); dirtyView = true;
        }
        if (b.containsKey("diy_outer_show_video")) {
            DiyConfig.saveBool(this, "outer_show_video", b.getBoolean("diy_outer_show_video")); dirtyView = true;
        }
        if (b.containsKey("diy_video_mute")) {
            DiyConfig.saveBool(this, "video_mute", b.getBoolean("diy_video_mute")); dirtyView = true;
        }
        if (b.containsKey("diy_use_video_wallpaper")) {
            DiyConfig.saveBool(this, "use_video_wallpaper", b.getBoolean("diy_use_video_wallpaper")); dirtyView = true;
        }
        if (b.containsKey("diy_glow_on_outer_wallpaper")) {
            DiyConfig.saveBool(this, "glow_on_outer_wallpaper", b.getBoolean("diy_glow_on_outer_wallpaper")); dirtyView = true;
        }
        if (b.getBoolean("diy_reset", false)) { DiyConfig.reset(this); dirtyView = true; }
        if (b.getBoolean("diy_enabled", false)) { DiyConfig.saveBool(this, "enabled", true); dirtyView = true; }
        if (b.getBoolean("diy_disabled", false)) { DiyConfig.saveBool(this, "enabled", false); dirtyView = true; }
        if (b.containsKey("diy_inner_show_map")) {
            DiyConfig.saveBool(this, "inner_show_map", b.getBoolean("diy_inner_show_map")); dirtyView = true;
        }
        if (b.containsKey("diy_outer_show_map")) {
            DiyConfig.saveBool(this, "outer_show_map", b.getBoolean("diy_outer_show_map")); dirtyView = true;
        }
        if (b.containsKey("diy_inner_show_wallpaper")) {
            DiyConfig.saveBool(this, "inner_show_wallpaper", b.getBoolean("diy_inner_show_wallpaper")); dirtyView = true;
        }
        if (b.containsKey("diy_outer_show_wallpaper")) {
            DiyConfig.saveBool(this, "outer_show_wallpaper", b.getBoolean("diy_outer_show_wallpaper")); dirtyView = true;
        }
        df = getFloat(b, "diy_glow_dp");
        if (df != null) { DiyConfig.saveFloat(this, "glow_dp", df); dirtyView = true; }
        dc = getColor(b, "diy_glow_color");
        if (dc != null) { DiyConfig.saveInt(this, "glow_color", dc); dirtyView = true; }
        dc = getColor(b, "diy_apple_color");
        if (dc != null) { DiyConfig.saveInt(this, "apple_color", dc); dirtyView = true; }
        if (b.getBoolean("diy_reload", false)) { DiyConfig.reload(this); dirtyView = true; }
        df = getFloat(b, "speed");
        if (df != null) { DiyConfig.saveFloat(this, "speed", df); dirtyView = true; }
        String gear = b.getString("gear");
        if (gear != null) { DiyConfig.saveString(this, "gear", gear); dirtyView = true; }

        // 投屏层级 / 触摸优先级 / 桌面按钮
        if (b.containsKey("layer_level")) {
            ed.putInt("layer_level", b.getInt("layer_level", LAYER_NORMAL));
        }
        if (b.containsKey("layer_mode")) {
            String lm = b.getString("layer_mode", "");
            if ("up".equals(lm)) {
                ed.putInt("layer_level", Math.min(LAYER_TOP, layerLevel + 1));
            } else if ("down".equals(lm)) {
                ed.putInt("layer_level", Math.max(LAYER_BOTTOM, layerLevel - 1));
            }
        }
        if (b.containsKey("touch_priority")) {
            ed.putBoolean("touch_priority", b.getBoolean("touch_priority", touchPriority));
        }
        boolean layerChanged = b.containsKey("layer_level") || b.containsKey("layer_mode")
                || b.containsKey("touch_priority");

        Integer forceId = getInt(b, "target_display_id");
        if (forceId != null) { ed.putInt("target_display_id", forceId); dirtyDisplay = true; }
        if (b.getBoolean("auto_target", false)) { ed.putInt("target_display_id", -1); dirtyDisplay = true; }
        if (b.getBoolean("reset", false)) {
            ed.remove("w_ratio"); ed.remove("h_ratio"); ed.remove("radius_ratio");
            ed.remove("ring_dp"); ed.remove("glow_dp"); ed.remove("ring_color");
            ed.remove("glow_color"); ed.remove("glow_alpha"); ed.remove("target_display_id");
            dirtyView = true;
            dirtyDisplay = true;
        }
        if (b.containsKey("theme_id")) {
            Object tid = b.get("theme_id");
            if (tid instanceof String) {
                Themes.select(this, (String) tid);
                dirtyDisplay = true;
            }
        }
        ed.apply();
        layerLevel = prefs.getInt("layer_level", layerLevel);
        touchPriority = prefs.getBoolean("touch_priority", touchPriority);

        Log.i(TAG, "CONFIG applied: dirtyView=" + dirtyView + " dirtyDisplay=" + dirtyDisplay);
        if (dirtyDisplay) {
            scheduleRebuild();
        } else {
            if (layerChanged) {
                applyLayer();
            }
            if (dirtyView && overlayView != null) {
                overlayView.applyPrefs(prefs);
                // 视频壁纸层重建播放
                if (wallpaperView != null) {
                    wallpaperView.applyPrefs(prefs);
                }
            }
        }
    }

    private static Float getFloat(Bundle b, String key) {
        Object o = b.get(key);
        if (o instanceof Number) {
            return ((Number) o).floatValue();
        }
        if (o instanceof String) {
            try {
                return Float.parseFloat((String) o);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Integer getInt(Bundle b, String key) {
        Object o = b.get(key);
        if (o instanceof Number) {
            return ((Number) o).intValue();
        }
        if (o instanceof String) {
            try {
                return Integer.parseInt((String) o);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Integer getColor(Bundle b, String key) {
        Object o = b.get(key);
        if (o instanceof Number) {
            return ((Number) o).intValue();
        }
        if (o instanceof String) {
            try {
                return Color.parseColor((String) o);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** Activity 广播层级的入口（也可被触摸优先级回调调用） */
    public void setLayerLevel(int level) {
        layerLevel = Math.max(LAYER_BOTTOM, Math.min(LAYER_TOP, level));
        prefs.edit().putInt("layer_level", layerLevel).apply();
        applyLayer();
    }

    public void setTouchPriority(boolean on) {
        touchPriority = on;
        prefs.edit().putBoolean("touch_priority", on).apply();
        applyLayer();
    }

    /** 根据当前层级与触摸优先级，更新两个窗口的层级/触摸属性 */
    private void applyLayer() {
        if (overlayWm == null || overlayView == null || overlayLp == null) {
            return;
        }
        try {
            boolean touchable = touchPriority;
            WindowManager.LayoutParams lp = overlayLp;
            if (touchable) {
                lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            } else {
                lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            }
            if (layerLevel == LAYER_TOP) {
                lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
            } else {
                lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
            }
            overlayWm.updateViewLayout(overlayView, lp);
            overlayView.setTouchEnabled(touchable);
            overlayView.setWallpaperLayer(false);
            overlayView.invalidate();
            if (wallpaperView != null) {
                wallpaperView.setWallpaperLayer(true);
                wallpaperView.setVisibility(layerLevel == LAYER_TOP ? View.GONE : View.VISIBLE);
            }
            // 保证 Z 序：壁纸层在下、遮罩层在上；remove+add 会把遮罩窗口提到最上层
            ensureMaskOnTop();
            Log.i(TAG, "layer applied: level=" + layerLevel + " touch=" + touchable);
        } catch (Throwable t) {
            Log.w(TAG, "applyLayer failed", t);
        }
    }

    /** 把遮罩窗口提到最上层（叠加层后添加者在上）；壁纸层保持底部 */
    private void ensureMaskOnTop() {
        if (overlayWm == null || overlayView == null || overlayLp == null) {
            return;
        }
        try {
            overlayWm.updateViewLayout(overlayView, overlayLp);
            overlayView.requestLayout();
        } catch (Throwable t) {
            Log.w(TAG, "ensureMaskOnTop failed: " + t);
        }
    }

    private void rebuildOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            removeOverlay();
            sStatus = "需要悬浮窗权限";
            updateNotification();
            return;
        }
        Display target = pickTargetDisplay();
        if (target == null) {
            removeOverlay();
            sStatus = "未检测到分屏";
            updateNotification();
            return;
        }
        final Themes.Theme theme = Themes.current(this);
        if (overlayView != null && sDisplayId == target.getDisplayId() && theme.id.equals(sThemeId)) {
            overlayView.applyPrefs(prefs);
            if (wallpaperView != null) {
                wallpaperView.applyPrefs(prefs);
                wallpaperView.setVisibility(layerLevel == LAYER_TOP ? View.GONE : View.VISIBLE);
            }
            applyLayer();
            sStatus = "运行中";
            updateNotification();
            return;
        }
        removeOverlay();
        try {
            Context displayContext = createDisplayContext(target);
            WindowManager wm = (WindowManager) displayContext.getSystemService(Context.WINDOW_SERVICE);

            // 壁纸层必须先添加（在叠加层底部），遮罩层后添加（叠在最上方）
            PillMaskView bottom = null;
            try {
                bottom = new PillMaskView(displayContext, theme, prefs);
                bottom.setWallpaperLayer(true);
                WindowManager.LayoutParams blp = buildLayoutParams();
                blp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                blp.setTitle("PillMaskWallpaper");
                wm.addView(bottom, blp);
            } catch (Throwable t) {
                Log.w(TAG, "bottom wallpaper layer failed: " + t);
                bottom = null;
            }
            wallpaperView = bottom;

            // 顶窗口：遮罩层（后加，Z 序在壁纸层之上）
            PillMaskView view = new PillMaskView(displayContext, theme, prefs);
            WindowManager.LayoutParams lp = buildLayoutParams();
            view.setWallpaperLayer(false);
            view.setTouchPriorityListener(new PillMaskView.OnTouchPriorityListener() {
                @Override
                public void onRequestTouchPriority(boolean current) {
                    setTouchPriority(current);
                }
            });
            view.setTouchEnabled(touchPriority);
            if (touchPriority) {
                lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            }
            wm.addView(view, lp);
            overlayWm = wm;
            overlayView = view;
            overlayLp = lp;

            sDisplayId = target.getDisplayId();
            sThemeId = theme.id;
            sDisplayDesc = target.getName() + " · " + target.getWidth() + "×" + target.getHeight();
            sRunning = true;
            sStatus = "运行中";
            applyLayer();
            Log.i(TAG, "overlay attached: displayId=" + sDisplayId + " theme=" + theme.id
                    + " lp=" + lp.width + "x" + lp.height + " type=" + lp.type + " layer=" + layerLevel);
        } catch (Throwable t) {
            removeOverlay();
            sStatus = "挂载失败";
            Log.e(TAG, "addView on secondary display failed", t);
        }
        updateNotification();
    }

    private void removeOverlay() {
        if (overlayWm != null && overlayView != null) {
            try {
                overlayWm.removeViewImmediate(overlayView);
            } catch (Throwable t) {
                Log.w(TAG, "removeView failed: " + t);
            }
        }
        if (overlayWm != null && wallpaperView != null) {
            try {
                overlayWm.removeViewImmediate(wallpaperView);
            } catch (Throwable t) {
                Log.w(TAG, "remove wallpaper view failed: " + t);
            }
        }
        overlayWm = null;
        overlayView = null;
        overlayLp = null;
        wallpaperView = null;
        sDisplayId = -1;
        sThemeId = "";
        sDisplayDesc = "";
        sRunning = false;
    }

    private Display pickTargetDisplay() {
        int forced = prefs.getInt("target_display_id", -1);
        Display[] displays = displayManager.getDisplays();
        Display fallback = null;
        for (Display d : displays) {
            if (d == null) {
                continue;
            }
            int id = d.getDisplayId();
            if (forced >= 0 && id == forced) {
                return d;
            }
            if (id == Display.DEFAULT_DISPLAY) {
                continue;
            }
            if (forced >= 0) {
                continue;
            }
            if (fallback == null) {
                fallback = d;
            }
            String name = d.getName() == null ? "" : d.getName().toLowerCase();
            if (name.contains("叠加") || name.contains("overlay") || name.contains("virtual")
                    || name.contains("副屏") || name.contains("secondary")) {
                return d;
            }
        }
        return forced >= 0 ? null : fallback;
    }

    private WindowManager.LayoutParams buildLayoutParams() {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
        lp.type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        lp.format = PixelFormat.TRANSLUCENT;
        lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
        lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = 0;
        lp.y = 0;
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        lp.alpha = 1f;
        lp.dimAmount = 0f;
        lp.windowAnimations = 0;
        lp.setTitle("PillMask");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            lp.setFitInsetsTypes(0);
        }
        return lp;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "安卓车机CarPlayUltre仪表盘主题", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    private void updateNotification() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            nm.notify(NOTIF_ID, buildNotification());
        } catch (Throwable ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private Notification buildNotification() {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            b = new Notification.Builder(this, CHANNEL_ID);
        } else {
            b = new Notification.Builder(this);
        }
        return b.setSmallIcon(R.drawable.ic_stat_pill)
                .setContentTitle("Android Car CarPlayUltra Dashboard Theme · 运行中")
                .setContentText(sStatus)
                .setOngoing(true)
                .build();
    }
}
