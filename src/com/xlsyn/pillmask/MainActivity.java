package com.xlsyn.pillmask;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.content.Intent;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.media.MediaPlayer;
import android.view.Display;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.widget.MediaController;
import android.widget.VideoView;
import android.text.InputType;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * CarPlay Ultra主题 —— iOS 风格主界面：
 *  - 我的主题：列出 Themes.ALL（当前为第 1 个主题「地图主题」，带选中对勾与迷你预览）
 *  - 状态：运行状态 / 显示屏幕（纯状态，不显示运行日志）
 *  - 控制：启动、关闭、悬浮窗权限设置、开机自启动
 */
public class MainActivity extends Activity {

    private static final int REQ_OVERLAY = 1001;

    private static final int C_BG = 0xFFF2F2F7;
    private static final int C_CARD = 0xFFFFFFFF;
    private static final int C_TEXT = 0xFF000000;
    private static final int C_BODY = 0xFF1C1C1E;
    private static final int C_SUB = 0xFF8E8E93;
    private static final int C_HEADER = 0xFF6D6D72;
    private static final int C_BLUE = 0xFF007AFF;
    private static final int C_RED = 0xFFFF3B30;
    private static final int C_GREEN = 0xFF34C759;
    private static final int C_ORANGE = 0xFFFF9500;
    private static final int C_GRAY = 0xFFC7C7CC;
    private static final int C_SEP = 0xFFE5E5EA;
    /** 界面左右两侧额外空白（px），防止其他应用悬浮按钮遮挡 */
    private static final int SIDE_GUARD_PX = 100;

    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView statusText;
    private GradientDrawable statusDotDrawable;
    private TextView displayText;
    private TextView screenValue;
    private TextView notifStatus;
    private IosSwitch bootSwitch;
    private IosSwitch diySwitch;
    private TextView diyShapeValue;
    private final TextView[] diyMarginValues = new TextView[4];
    private TextView diyInnerValue;
    private TextView diyOuterValue;
    private TextView diyGlowColorValue;
    private View diyGlowColorSwatch;
    private IosSwitch diyOuterWallGlowSwitch;
    private final TextView[][] diyWidgetOffsetValues = {new TextView[2], new TextView[2], new TextView[2]};
    private final TextView[] diyWidgetTextValues = new TextView[3];
    private TextView diyVideoStateValue;
    private TextView layerStateValue;
    private IosSwitch layerTouchSwitch;
    private final TextView[] styleSlotViews = new TextView[5];
    private final TextView[] diyWidgetValues = new TextView[3];
    private final TextView[] diyScaleValues = new TextView[3];
    private TextView diyWallpaperValue;
    private IosSwitch diyInnerMapSwitch;
    private IosSwitch diyOuterMapSwitch;
    private IosSwitch diyInnerWallSwitch;
    private IosSwitch diyOuterWallSwitch;
    private IosSwitch diyInnerVideoSwitch;
    private IosSwitch diyOuterVideoSwitch;
    private IosSwitch diyVideoMuteSwitch;
    /** 已上传素材的两行列表容器（图片行 / 视频行），用于上传后自动刷新 */
    private LinearLayout imgMediaList;
    private LinearLayout vidMediaList;
    /** 列表签名（文件名+时间），避免每秒 ticker 都重建缩略图，只有文件变化时才刷新 */
    private String imgMediaSig = "";
    private String vidMediaSig = "";
    private TextView diyGlowValue;
    private TextView diyAppleValue;
    private View diyInnerSwatch;
    private View diyOuterSwatch;
    private View diyAppleSwatch;
    private TextView diySpeedValue;
    private TextView diyGearValue;
    private final List<Themes.Theme> themeItems = new ArrayList<Themes.Theme>();
    private final List<TextView> themeChecks = new ArrayList<TextView>();

    private boolean autoStartDone = false;
    /** refreshDiy 正在程序化设置开关时置位，避免 IosSwitch 回调把用户操作写反 */
    private boolean diySyncing = false;
    /** 最近一次记录的 DIY 开关行屏幕矩形（用于节点点击/兜底触摸命中判断） */
    private final int[] diyModeRect = new int[4];
    private float fbDownX, fbDownY;
    private long fbDownT;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(Themes.PREFS, MODE_PRIVATE);
        styleWindow();
        setContentView(buildUi());
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!autoStartDone) {
                    autoStartDone = true;
                    if (Settings.canDrawOverlays(MainActivity.this) && !PillMaskService.sRunning) {
                        startMask();
                    }
                }
            }
        }, 300L);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    private void styleWindow() {
        Window w = getWindow();
        w.setStatusBarColor(C_BG);
        w.setNavigationBarColor(C_BG);
        View decor = w.getDecorView();
        int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    // ---------------- UI 构建 ----------------

    /** 我的主题上方：投屏屏幕选择（可选自动/具体副屏） */
    private void addScreenPicker(LinearLayout root) {
        addSectionHeader(root, "投屏屏幕");
        LinearLayout card = card();
        LinearLayout row = rowBase();
        row.addView(tv("选择投屏屏幕", 15f, C_BODY, false),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        screenValue = tv(screenLabel(), 13f, C_BLUE, false);
        row.addView(screenValue);
        row.addView(tv("  ▾", 13f, C_BLUE, false));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showScreenPicker(); }
        });
        card.addView(row);
        root.addView(card);
    }

    private Display[] allDisplays() {
        DisplayManager dm = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        if (dm == null) return new Display[0];
        Display[] ds = dm.getDisplays();
        return ds == null ? new Display[0] : ds;
    }

    private static String displayDesc(Display d) {
        if (d == null) return "—";
        String name = d.getName() == null ? "" : d.getName();
        int w = 0, h = 0;
        try {
            Display.Mode m = d.getMode();
            if (m != null) {
                w = m.getPhysicalWidth();
                h = m.getPhysicalHeight();
            }
        } catch (Throwable ignored) {
        }
        if (w <= 0 || h <= 0) {
            try {
                w = d.getWidth();
                h = d.getHeight();
            } catch (Throwable ignored) {
            }
        }
        return name + " · " + w + "×" + h;
    }

    private static boolean isSecondaryName(Display d) {
        String name = d.getName() == null ? "" : d.getName().toLowerCase();
        return name.contains("叠加") || name.contains("overlay") || name.contains("virtual")
                || name.contains("副屏") || name.contains("secondary");
    }

    private Display autoTarget() {
        Display fallback = null;
        for (Display d : allDisplays()) {
            if (d == null || d.getDisplayId() == Display.DEFAULT_DISPLAY) continue;
            if (fallback == null) fallback = d;
            if (isSecondaryName(d)) return d;
        }
        return fallback;
    }

    private String screenLabel() {
        int forced = prefs.getInt("target_display_id", -1);
        if (forced >= 0) {
            for (Display d : allDisplays()) {
                if (d != null && d.getDisplayId() == forced) return displayDesc(d);
            }
            return "屏幕 #" + forced;
        }
        Display auto = autoTarget();
        return auto == null ? "自动（未检测到副屏）" : "自动 · " + displayDesc(auto);
    }

    private void showScreenPicker() {
        final List<Display> options = new ArrayList<Display>();
        final List<String> labels = new ArrayList<String>();
        labels.add("自动（优先副屏/驾驶屏）");
        options.add(null);
        for (Display d : allDisplays()) {
            if (d == null) continue;
            labels.add((d.getDisplayId() == Display.DEFAULT_DISPLAY ? "[主屏] " : "") + displayDesc(d));
            options.add(d);
        }
        int forced = prefs.getInt("target_display_id", -1);
        int checked = 0;
        for (int i = 1; i < options.size(); i++) {
            if (options.get(i).getDisplayId() == forced) {
                checked = i;
                break;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("选择投屏屏幕")
                .setSingleChoiceItems(labels.toArray(new String[0]), checked,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                Display d = options.get(which);
                                int id = d == null ? -1 : d.getDisplayId();
                                Intent i = new Intent(PillMaskService.ACTION_CONFIG);
                                i.setPackage(getPackageName());
                                if (d == null) {
                                    i.putExtra("auto_target", true);
                                } else {
                                    i.putExtra("target_display_id", id);
                                }
                                sendBroadcast(i);
                                prefs.edit().putInt("target_display_id", id).apply();
                                if (screenValue != null) screenValue.setText(screenLabel());
                                dialog.dismiss();
                            }
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(C_BG);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        // 左右两侧各增加 100px 空白，防止其他软件的悬浮按钮遮挡界面内容
        root.setPadding(dp(16) + SIDE_GUARD_PX, dp(10), dp(16) + SIDE_GUARD_PX, dp(28));
        scroll.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        // 大标题
        TextView title = tv("Android Car CarPlayUltra Dashboard Theme", 26f, C_TEXT, true);
        root.addView(title);
        TextView sub = tv("安卓车机CarPlayUltre仪表盘主题 · v4.1", 13f, C_SUB, false);
        sub.setPadding(0, dp(2), 0, dp(2));
        sub.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(sub);
        TextView sub2 = tv("支持所有多屏安卓车机，如可将高德地图显示到驾驶屏的车型", 12f, C_SUB, false);
        sub2.setPadding(0, 0, 0, dp(4));
        root.addView(sub2);

        // ---- 投屏屏幕选择（我的主题上方） ----
        addScreenPicker(root);

        // ---- 我的主题（6 个主题显示在 1 行，上方为 桌面 / 退出 / 保存风格 按钮） ----
        addSectionHeader(root, "我的主题");
        LinearLayout themeCard = card();
        // 顶部按钮行：桌面 / 退出 / 保存风格
        LinearLayout topBtns = new LinearLayout(this);
        topBtns.setOrientation(LinearLayout.HORIZONTAL);
        topBtns.setPadding(dp(10), dp(10), dp(10), dp(0));
        TextView btnDesktop = smallPill("桌面", C_BLUE, 0xFFFFFFFF);
        btnDesktop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { goHome(); }
        });
        TextView btnExit = smallPill("退出", 0xFFF2F2F7, C_RED);
        btnExit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { exitApp(); }
        });
        TextView btnSaveStyle = smallPill("保存风格", 0xFFEAF3FF, C_BLUE);
        btnSaveStyle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showStyleSaveDialog(); }
        });
        LinearLayout.LayoutParams bp1 = new LinearLayout.LayoutParams(0, dp(38), 1f);
        bp1.rightMargin = dp(8);
        topBtns.addView(btnDesktop, bp1);
        LinearLayout.LayoutParams bp2 = new LinearLayout.LayoutParams(0, dp(38), 1f);
        bp2.rightMargin = dp(8);
        topBtns.addView(btnExit, bp2);
        topBtns.addView(btnSaveStyle, new LinearLayout.LayoutParams(0, dp(38), 1f));
        themeCard.addView(topBtns);
        LinearLayout themeRow = new LinearLayout(this);
        themeRow.setOrientation(LinearLayout.HORIZONTAL);
        themeRow.setPadding(dp(4), dp(8), dp(4), dp(8));
        final Themes.Theme current = Themes.current(this);
        for (int i = 0; i < Themes.ALL.length; i++) {
            final Themes.Theme t = Themes.ALL[i];
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(dp(2), dp(3), dp(2), dp(3));
            final LinearLayout thumbWrap = new LinearLayout(this);
            thumbWrap.setOrientation(LinearLayout.VERTICAL);
            thumbWrap.setGravity(Gravity.CENTER);
            ThemeThumbView thumb = new ThemeThumbView(this, t);
            thumbWrap.addView(thumb, new LinearLayout.LayoutParams(dp(50), dp(34)));
            col.addView(thumbWrap);
            TextView name = tv(t.name, 9.5f, C_BODY, false);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(1);
            col.addView(name, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            TextView desc = tv(t.desc, 7.5f, C_SUB, false);
            desc.setGravity(Gravity.CENTER);
            desc.setMaxLines(2);
            desc.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(desc, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            TextView check = tv("✓", 14f, C_BLUE, true);
            check.setGravity(Gravity.CENTER);
            check.setVisibility(t.id.equals(current.id) ? View.VISIBLE : View.INVISIBLE);
            col.addView(check);
            final TextView checkRef = check;
            themeItems.add(t);
            themeChecks.add(check);
            col.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectTheme(t);
                }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            clp.setMargins(dp(2), 0, dp(2), 0);
            themeRow.addView(col, clp);
        }
        themeCard.addView(themeRow);
        root.addView(themeCard);
        TextView themeNote = tv("已安装 " + Themes.ALL.length + " 个主题 · 第 1 行展示全部 6 个", 12f, C_SUB, false);
        themeNote.setPadding(dp(4), dp(7), 0, 0);
        root.addView(themeNote);

        // ---- 风格保存（5 种） ----
        LinearLayout styleCard = card();
        LinearLayout styleRow = new LinearLayout(this);
        styleRow.setOrientation(LinearLayout.HORIZONTAL);
        styleRow.setPadding(dp(10), dp(10), dp(10), dp(10));
        for (int i = 0; i < 5; i++) {
            final int slot = i;
            styleSlotViews[i] = smallPill("风格" + (i + 1), 0xFFEEF1F5, C_BODY);
            styleSlotViews[i].setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            styleSlotViews[i].setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    pickStyleToApply();
                    return true;
                }
            });
            styleSlotViews[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showStyleSaveDialog();
                }
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(38), 1f);
            slp.setMargins(dp(3), 0, dp(3), 0);
            styleRow.addView(styleSlotViews[i], slp);
        }
        styleCard.addView(styleRow);
        root.addView(styleCard);

        // ---- 主题DIY ----
        addDiyUi(root);

        // ---- 投屏层级 ----
        addLayerUi(root);

        // ---- 状态 ----
        addSectionHeader(root, "状态");
        LinearLayout statusCard = card();

        LinearLayout stRow = rowBase();
        stRow.addView(tv("运行状态", 17f, C_BODY, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout stRight = new LinearLayout(this);
        stRight.setOrientation(LinearLayout.HORIZONTAL);
        stRight.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(this);
        statusDotDrawable = new GradientDrawable();
        statusDotDrawable.setShape(GradientDrawable.OVAL);
        statusDotDrawable.setColor(C_GRAY);
        dot.setBackground(statusDotDrawable);
        stRight.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));
        statusText = tv("未运行", 15f, C_BODY, false);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stLp.leftMargin = dp(6);
        stRight.addView(statusText, stLp);
        stRow.addView(stRight);
        statusCard.addView(stRow);
        statusCard.addView(separator());

        LinearLayout dpRow = rowBase();
        dpRow.addView(tv("显示屏幕", 17f, C_BODY, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        displayText = tv("—", 15f, C_SUB, false);
        dpRow.addView(displayText);
        statusCard.addView(dpRow);
        root.addView(statusCard);

        // ---- 控制 ----
        addSectionHeader(root, "控制");
        LinearLayout ctrlCard = card();
        ctrlCard.setPadding(dp(12), dp(12), dp(12), dp(12));

        Button btnStart = flatButton("启动", C_BLUE, 0xFFFFFFFF);
        btnStart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Settings.canDrawOverlays(MainActivity.this)) {
                    Toast.makeText(MainActivity.this, "请先开启悬浮窗权限", Toast.LENGTH_SHORT).show();
                    openOverlaySettings();
                    return;
                }
                startMask();
            }
        });
        ctrlCard.addView(btnStart);

        Button btnStop = flatButton("关闭", 0xFFF2F2F7, C_RED);
        LinearLayout.LayoutParams stopLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(50));
        stopLp.topMargin = dp(10);
        btnStop.setLayoutParams(stopLp);
        btnStop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopMask();
            }
        });
        ctrlCard.addView(btnStop);
        root.addView(ctrlCard);

        // 权限设置 + 开机自启动
        LinearLayout miscCard = card();

        LinearLayout permRow = rowBase();
        permRow.addView(tv("悬浮窗权限设置", 17f, C_BLUE, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        permRow.addView(tv("›", 22f, C_GRAY, false));
        permRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openOverlaySettings();
            }
        });
        miscCard.addView(permRow);
        miscCard.addView(separator());

        LinearLayout notifRow = rowBase();
        LinearLayout notifTexts = new LinearLayout(this);
        notifTexts.setOrientation(LinearLayout.VERTICAL);
        TextView notifTitle = tv("通知使用权", 17f, C_BODY, false);
        TextView notifDesc = tv("读取爱趣听 / QQ音乐 / 汽水音乐 / 网易云 / 酷我 / 酷狗封面", 11f, C_SUB, false);
        notifDesc.setPadding(0, dp(1), 0, 0);
        notifTexts.addView(notifTitle);
        notifTexts.addView(notifDesc);
        notifRow.addView(notifTexts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        notifStatus = tv("未授权", 15f, C_ORANGE, false);
        notifRow.addView(notifStatus);
        notifRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openNotificationListenerSettings();
            }
        });
        miscCard.addView(notifRow);
        miscCard.addView(separator());

        LinearLayout bootRow = rowBase();
        bootRow.addView(tv("开机自启动", 17f, C_BODY, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bootSwitch = new IosSwitch(this);
        bootSwitch.setChecked(prefs.getBoolean("boot_autostart", false), false);
        bootSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                prefs.edit().putBoolean("boot_autostart", checked).apply();
                Toast.makeText(MainActivity.this, checked ? "已开启开机自启动" : "已关闭开机自启动", Toast.LENGTH_SHORT).show();
            }
        });
        bootRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean nv = !bootSwitch.isChecked();
                bootSwitch.setChecked(nv, true);
                prefs.edit().putBoolean("boot_autostart", nv).apply();
                Toast.makeText(MainActivity.this, nv ? "已开启开机自启动" : "已关闭开机自启动", Toast.LENGTH_SHORT).show();
            }
        });
        bootRow.addView(bootSwitch);
        miscCard.addView(bootRow);
        root.addView(miscCard);

        // 兜底：若系统把触摸事件只派发到 DecorView 而未进子视图（部分模拟器/ROM 的异常），
        // 在 Activity 层再兜一层点击检测，命中 DIY 开关行/开关就直接切换。
        scroll.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        fbDownX = e.getRawX(); fbDownY = e.getRawY(); fbDownT = System.currentTimeMillis();
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                        if (Math.hypot(e.getRawX() - fbDownX, e.getRawY() - fbDownY) < 24f
                                && System.currentTimeMillis() - fbDownT < 400L) {
                            onFallbackTap(e.getRawX(), e.getRawY());
                        }
                        break;
                }
                return false;
            }
        });
        return scroll;
    }

    // ----------------主题DIY UI----------------

    /** 记录 DIY 模式行的屏幕矩形（在 onResume/refreshDiy 中调用） */
    private void recordDiyModeRect() {
        if (diySwitch == null) {
            return;
        }
        int[] loc = new int[2];
        diySwitch.getLocationOnScreen(loc);
        int sw = diySwitch.getWidth();
        int sh = diySwitch.getHeight();
        // 整行矩形：行高取开关高度+上下 padding（约 72px@2.0x），宽取整屏
        int rowH = Math.max(sh, dp(52)) + dp(16);
        int screenW = getResources().getDisplayMetrics().widthPixels;
        diyModeRect[0] = 0;
        diyModeRect[1] = loc[1] - (rowH - sh) / 2;
        diyModeRect[2] = screenW;
        diyModeRect[3] = loc[1] + sh + (rowH - sh) / 2;
    }

    /** ScrollView 兜底：点击落在 DIY 模式行内则直接切换（应对部分 ROM 把触摸事件截断在 DecorView 的情况） */
    private void onFallbackTap(float x, float y) {
        recordDiyModeRect();
        if (diyModeRect[3] > diyModeRect[1]
                && x >= diyModeRect[0] && x <= diyModeRect[2]
                && y >= diyModeRect[1] && y <= diyModeRect[3]) {
            toggleDiyMode();
            return;
        }
        // 其它区域：记录日志，便于定位
        android.util.Log.i("PillMask", "scroll tap at " + (int) x + "," + (int) y
                + " diyModeRect=" + diyModeRect[0] + "," + diyModeRect[1] + "," + diyModeRect[2] + "," + diyModeRect[3]);
    }

    /** 切换 DIY 模式：整行点击与开关回调共用，保证可靠 */
    private void toggleDiyMode() {
        DiyConfig d = DiyConfig.get(this);
        d.load(this);
        boolean nv = !d.enabled;
        DiyConfig.saveBool(this, "enabled", nv);
        diySwitch.setChecked(nv, true);
        applyDiy();
        if (nv) {
            syncVideoMutes();
        }
    }

    private void refreshDiy() {
        diySyncing = true;
        try {
            refreshDiyInner();
        } finally {
            diySyncing = false;
        }
    }

    private void refreshDiyInner() {
        DiyConfig d = DiyConfig.get(this);
        d.load(this);
        if (diySwitch != null) diySwitch.setChecked(d.enabled, false);
        if (diyShapeValue != null) diyShapeValue.setText(shapeName(d.shape));
        float[] margins = {d.marginLeft, d.marginTop, d.marginRight, d.marginBottom};
        for (int i = 0; i < 4; i++) {
            if (diyMarginValues[i] != null) diyMarginValues[i].setText(Math.round(margins[i] * 100f) + "%");
        }
        if (diyInnerValue != null) diyInnerValue.setText(colorLabel(d.innerColor, d.innerColor2));
        if (diyOuterValue != null) diyOuterValue.setText(colorLabel(d.outerColor, d.outerColor2));
        if (diyGlowColorValue != null) diyGlowColorValue.setText(d.glowColor == 0 ? "跟随" : hexArgb(d.glowColor));
        if (diyGlowColorSwatch != null) diyGlowColorSwatch.setBackground(makeColorDrawable(d.effectiveGlowColor(), 0));
        if (diyOuterWallGlowSwitch != null) diyOuterWallGlowSwitch.setChecked(d.glowOnOuterWallpaper, false);
        int[] types = {d.leftWidget, d.centerWidget, d.rightWidget};
        float[] scales = {d.leftScale, d.centerScale, d.rightScale};
        for (int i = 0; i < 3; i++) {
            if (diyWidgetValues[i] != null) diyWidgetValues[i].setText(widgetName(types[i]) + " ▾");
            if (diyScaleValues[i] != null) diyScaleValues[i].setText(String.format("%.1fx", scales[i]));
            if (diyWidgetOffsetValues[i][0] != null) diyWidgetOffsetValues[i][0].setText(String.format("%+d%%", Math.round(d.offX(i) * 100f)));
            if (diyWidgetOffsetValues[i][1] != null) diyWidgetOffsetValues[i][1].setText(String.format("%+d%%", Math.round(d.offY(i) * 100f)));
            if (diyWidgetTextValues[i] != null) {
                String t = d.text(i);
                diyWidgetTextValues[i].setText(t == null || t.length() == 0 ? "点此输入" : "文字：" + t);
            }
        }
        if (diyInnerMapSwitch != null) diyInnerMapSwitch.setChecked(d.innerShowMap, false);
        if (diyOuterMapSwitch != null) diyOuterMapSwitch.setChecked(d.outerShowMap, false);
        if (diyInnerWallSwitch != null) diyInnerWallSwitch.setChecked(d.innerShowWallpaper, false);
        if (diyOuterWallSwitch != null) diyOuterWallSwitch.setChecked(d.outerShowWallpaper, false);
        if (diyInnerVideoSwitch != null) diyInnerVideoSwitch.setChecked(d.innerShowVideo, false);
        if (diyOuterVideoSwitch != null) diyOuterVideoSwitch.setChecked(d.outerShowVideo, false);
        if (diyVideoMuteSwitch != null) diyVideoMuteSwitch.setChecked(d.videoMute, false);
        refreshMediaLists();
        if (diyWallpaperValue != null) {
            int imgN = countUploads(false);
            int vidN = countUploads(true);
            diyWallpaperValue.setText("图片 " + imgN + "/5 · 视频 " + vidN + "/5 · 扫码上传");
        }
        if (diySpeedValue != null) diySpeedValue.setText(Math.round(d.speed) + " km/h");
        if (diyGlowValue != null) diyGlowValue.setText(Math.round(d.glowDp) + "dp");
        if (diyAppleValue != null) diyAppleValue.setText(colorLabel(d.appleColor, 0));
        if (diyInnerSwatch != null) diyInnerSwatch.setBackground(makeColorDrawable(d.innerColor, d.innerColor2));
        if (diyOuterSwatch != null) diyOuterSwatch.setBackground(makeColorDrawable(d.outerColor, d.outerColor2));
        if (diyAppleSwatch != null) diyAppleSwatch.setBackground(makeColorDrawable(d.appleColor, 0));
        if (diyGearValue != null) diyGearValue.setText(d.gear == null ? "P" : d.gear);
        if (layerStateValue != null) {
            int lv = prefs.getInt("layer_level", PillMaskService.LAYER_NORMAL);
            layerStateValue.setText(layerLevelName(lv));
        }
        if (layerTouchSwitch != null) {
            layerTouchSwitch.setChecked(prefs.getBoolean("touch_priority", false), false);
        }
        for (int i = 0; i < 5; i++) {
            if (styleSlotViews[i] != null) {
                boolean used = DiyConfig.getStyleDesc(this, i) != null;
                styleSlotViews[i].setBackground(smallPillBg(used ? C_BLUE : 0xFFEEF1F5));
                styleSlotViews[i].setTextColor(used ? 0xFFFFFFFF : C_BODY);
            }
        }
    }

    private int countUploads(boolean video) {
        java.io.File[] fs = new java.io.File(getFilesDir(), "uploads").listFiles();
        int n = 0;
        if (fs != null) {
            for (java.io.File f : fs) {
                String n2 = f.getName().toLowerCase();
                boolean isV = n2.startsWith("video_");
                if (video == isV) {
                    n++;
                }
            }
        }
        return n;
    }

    /** 计算当前上传目录的签名（文件名+大小+修改时间），用于判断列表是否需要重建 */
    private String mediaSignature(boolean video) {
        java.io.File[] fs = listUploads(video);
        StringBuilder sb = new StringBuilder();
        for (java.io.File f : fs) {
            sb.append(f.getName()).append('@').append(f.length()).append(',');
        }
        return sb.toString();
    }

    /** 上传/删除/清空后刷新图片与视频两行列表：签名变化时才重建，避免 ticker 每秒重绘缩略图 */
    private void refreshMediaLists() {
        if (imgMediaList != null) {
            String sig = mediaSignature(false);
            if (!sig.equals(imgMediaSig)) {
                imgMediaSig = sig;
                fillMediaList(imgMediaList, false);
            }
        }
        if (vidMediaList != null) {
            String sig = mediaSignature(true);
            if (!sig.equals(vidMediaSig)) {
                vidMediaSig = sig;
                fillMediaList(vidMediaList, true);
            }
        }
    }

    private static String layerLevelName(int lv) {
        return lv == PillMaskService.LAYER_BOTTOM ? "最底层（壁纸层）"
                : lv == PillMaskService.LAYER_TOP ? "上浮层（遮罩+触摸）" : "标准层（遮罩）";
    }

    private GradientDrawable smallPillBg(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(10));
        return g;
    }

    private TextView smallPill(String text, int bg, int fg) {
        TextView b = tv(text, 14f, fg, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(smallPillBg(bg));
        b.setPadding(dp(4), 0, dp(4), 0);
        return b;
    }

    private void addDiyUi(LinearLayout root) {
        addSectionHeader(root, "主题DIY");
        final DiyConfig d = DiyConfig.get(this);
        d.load(this);
        LinearLayout card = card();

        LinearLayout modeRow = rowBase();
        modeRow.addView(tv("DIY 模式", 17f, C_BODY, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        diySwitch = new IosSwitch(this);
        diySwitch.setChecked(d.enabled, false);
        diySwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                if (diySyncing) {
                    return;
                }
                DiyConfig.saveBool(MainActivity.this, "enabled", checked);
                applyDiy();
                if (checked) {
                    syncVideoMutes();
                }
            }
        });
        // 整行点击：直接切换并保存（不依赖子控件触摸），确保“触摸被拦截/漂移”时按钮仍可用
        modeRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleDiyMode();
            }
        });
        modeRow.setClickable(true);
        modeRow.setFocusable(true);
        modeRow.addView(diySwitch);
        card.addView(modeRow);
        card.addView(separator());

        LinearLayout shapeRow = rowBase();
        shapeRow.addView(tv("遮罩形状", 17f, C_BODY, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        diyShapeValue = tv(shapeName(d.shape), 15f, C_BLUE, false);
        shapeRow.addView(diyShapeValue);
        shapeRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("遮罩形状")
                        .setItems(new String[]{"药丸", "长方形", "全屏", "纯色"}, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                DiyConfig.saveInt(MainActivity.this, "shape", which);
                                diyShapeValue.setText(shapeName(which));
                                applyDiy();
                            }
                        })
                        .show();
            }
        });
        card.addView(shapeRow);
        card.addView(separator());

        addMarginsRow(card, d);
        card.addView(separator());

        addColorsRow(card, d);
        card.addView(separator());

        addWidgetsRow(card, d);
        card.addView(separator());

        addValuesRow(card, d);
        card.addView(separator());

        LinearLayout wpRow = rowBase();
        LinearLayout wpTexts = new LinearLayout(this);
        wpTexts.setOrientation(LinearLayout.VERTICAL);
        wpTexts.addView(tv("扫码上传壁纸（图片 / 视频）", 17f, C_BODY, false));
        diyWallpaperValue = tv(d.wallpaperPath.length() > 0 ? "已设置壁纸" : "未设置 · 扫码上传（图片/视频各 5 个）", 12f, C_SUB, false);
        diyWallpaperValue.setPadding(0, dp(1), 0, 0);
        wpTexts.addView(diyWallpaperValue);
        wpRow.addView(wpTexts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        wpRow.addView(tv("›", 22f, C_GRAY, false));
        wpRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showQrDialog();
            }
        });
        card.addView(wpRow);
        card.addView(separator());

        // 图片 / 视频 两行：列出已上传内容，支持逐个删除、清空
        addMediaRow(card, false, "图片", "img_");
        card.addView(separator());
        addMediaRow(card, true, "视频", "video_");

        root.addView(card);
    }

    /** 一行已上传素材（图片 kind=false / 视频 kind=true）：小缩略图/文件名 + 删除按钮，右侧「清空」 */
    private void addMediaRow(LinearLayout card, final boolean video, String label, String prefix) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        row.addView(tv(label, 15f, C_BODY, false), new LinearLayout.LayoutParams(dp(38), LinearLayout.LayoutParams.WRAP_CONTENT));
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.HORIZONTAL);
        list.setGravity(Gravity.CENTER_VERTICAL);
        fillMediaList(list, video);
        // 保存引用：上传新素材后由 refreshMediaLists 自动刷新
        if (video) {
            vidMediaList = list;
            vidMediaSig = mediaSignature(true);
        } else {
            imgMediaList = list;
            imgMediaSig = mediaSignature(false);
        }
        row.addView(list, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView clear = tv("清空", 12f, C_RED, false);
        clear.setPadding(dp(8), dp(4), dp(4), dp(4));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                clearUploads(video);
                list.removeAllViews();
                fillMediaList(list, video);
                refreshDiy();
            }
        });
        row.addView(clear);
        card.addView(row);
    }

    /** 媒体缩略图边长（dp） */
    private static final int THUMB_DP = 34;

    private void fillMediaList(final LinearLayout list, final boolean video) {
        final java.io.File[] fs = listUploads(video);
        list.removeAllViews();
        if (fs.length == 0) {
            list.addView(tv(video ? "暂无视频（最多 5 个）" : "暂无图片（最多 5 张）", 11f, C_SUB, false));
            return;
        }
        for (int i = 0; i < fs.length; i++) {
            final java.io.File f = fs[i];
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            // 缩略图
            ImageView thumb = new ImageView(this);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            GradientDrawable ph = new GradientDrawable();
            ph.setColor(0xFFDCE3EC);
            ph.setCornerRadius(dp(8));
            thumb.setBackground(ph);
            thumb.setClipToOutline(true);
            final int tpx = dp(THUMB_DP);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(tpx, tpx);
            item.addView(thumb, tlp);
            // 加载缩略图（图片直接解码；视频异步抽帧后回 UI）
            loadMediaThumb(f, video, thumb, tpx);
            // 名称
            TextView name = tv((video ? "视频" : "图") + (idx + 1), 10f, C_BODY, false);
            name.setGravity(Gravity.CENTER);
            name.setPadding(0, dp(2), 0, 0);
            item.addView(name);
            // 整个块点击 = 预览并应用为当前壁纸
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showMediaPreview(f, video);
                }
            });
            item.setClickable(true);
            // 右上角删除按钮（小 ✕ 叠在缩略图上）
            FrameLayout wrap = new FrameLayout(this);
            wrap.addView(item);
            TextView del = tv("✕", 11f, 0xFFFFFFFF, true);
            del.setGravity(Gravity.CENTER);
            GradientDrawable dbg = new GradientDrawable();
            dbg.setShape(GradientDrawable.OVAL);
            dbg.setColor(0xCC000000);
            del.setBackground(dbg);
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dp(16), dp(16));
            dlp.gravity = Gravity.TOP | Gravity.END;
            dlp.topMargin = -dp(2);
            dlp.rightMargin = -dp(2);
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    f.delete();
                    list.removeAllViews();
                    fillMediaList(list, video);
                    refreshDiy();
                    applyDiy();
                    Toast.makeText(MainActivity.this, "已删除", Toast.LENGTH_SHORT).show();
                }
            });
            wrap.addView(del, dlp);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(10);
            list.addView(wrap, lp);
        }
    }

    /** 加载缩略图：图片直接解码缩放；视频用 MediaMetadataRetriever 抽帧（异步线程后回主线程） */
    private void loadMediaThumb(final java.io.File f, final boolean video, final ImageView iv, final int sizePx) {
        if (!video) {
            try {
                Bitmap bmp = decodeThumb(f.getAbsolutePath(), 160, 160);
                if (bmp != null) {
                    iv.setImageBitmap(bmp);
                    return;
                }
            } catch (Throwable ignored) {
            }
        } else {
            final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            new Thread(new Runnable() {
                @Override
                public void run() {
                    android.media.MediaMetadataRetriever mmr = new android.media.MediaMetadataRetriever();
                    Bitmap bmp = null;
                    try {
                        mmr.setDataSource(f.getAbsolutePath());
                        bmp = mmr.getFrameAtTime(500000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                        if (bmp == null) {
                            bmp = mmr.getFrameAtTime(0);
                        }
                    } catch (Throwable ignored) {
                    } finally {
                        try {
                            mmr.release();
                        } catch (Throwable ignored) {
                        }
                    }
                    if (bmp != null) {
                        final Bitmap fin = Bitmap.createScaledBitmap(bmp, sizePx, sizePx, true);
                        if (fin != bmp) {
                            bmp.recycle();
                        }
                        h.post(new Runnable() {
                            @Override
                            public void run() {
                                iv.setImageBitmap(fin);
                            }
                        });
                    }
                }
            }, "thumb-video").start();
        }
    }

    /** 解码图片缩略图（有界采样，避免 OOM） */
    private static Bitmap decodeThumb(String path, int maxW, int maxH) {
        android.graphics.BitmapFactory.Options opt = new android.graphics.BitmapFactory.Options();
        opt.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(path, opt);
        int w = opt.outWidth, h = opt.outHeight;
        int sample = 1;
        if (w > 0 && h > 0) {
            while (w / sample > maxW || h / sample > maxH) {
                sample *= 2;
            }
        }
        opt.inJustDecodeBounds = false;
        opt.inSampleSize = sample;
        try {
            return android.graphics.BitmapFactory.decodeFile(path, opt);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 预览弹窗：图片显示大图；视频用 VideoView 播放（自动循环），底部按钮「设为当前壁纸 / 关闭」 */
    private void showMediaPreview(final java.io.File f, final boolean video) {
        final float density = getResources().getDisplayMetrics().density;
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int previewW = Math.min((int) (screenW * 0.84f), Math.min(screenW, dp(560)));
        int previewH = (int) (screenH * 0.62f);

        FrameLayout box = new FrameLayout(this);
        box.setBackgroundColor(0xFF000000);
        if (video) {
            final VideoView vv = new VideoView(this);
            FrameLayout.LayoutParams vlp = new FrameLayout.LayoutParams(previewW, previewH);
            box.addView(vv, vlp);
            vv.setVideoURI(Uri.fromFile(f));
            vv.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    mp.setLooping(true);
                    mp.setVolume(0f, 0f);
                    vv.start();
                }
            });
            vv.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    Toast.makeText(MainActivity.this, "视频无法播放（可能编码不支持）", Toast.LENGTH_SHORT).show();
                    return true;
                }
            });
            new AlertDialog.Builder(this)
                    .setTitle("视频预览 · " + f.getName())
                    .setView(box)
                    .setPositiveButton("设为当前壁纸", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            applyUploadedAsWallpaper(f, true);
                        }
                    })
                    .setNegativeButton("关闭", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            try {
                                vv.stopPlayback();
                            } catch (Throwable ignored) {
                            }
                        }
                    })
                    .setOnDismissListener(new DialogInterface.OnDismissListener() {
                        @Override
                        public void onDismiss(DialogInterface dialog) {
                            try {
                                vv.stopPlayback();
                            } catch (Throwable ignored) {
                            }
                        }
                    })
                    .show();
        } else {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(previewW, previewH);
            box.addView(iv, ilp);
            try {
                iv.setImageBitmap(decodeThumb(f.getAbsolutePath(), previewW, previewH));
            } catch (Throwable ignored) {
            }
            new AlertDialog.Builder(this)
                    .setTitle("图片预览 · " + f.getName())
                    .setView(box)
                    .setPositiveButton("设为当前壁纸", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            applyUploadedAsWallpaper(f, false);
                        }
                    })
                    .setNegativeButton("关闭", null)
                    .show();
        }
    }

    /** 把点击的素材设为当前壁纸（图片→壁纸显示；视频→内/外显示视频 + 静音默认开），并刷新主界面 */
    private void applyUploadedAsWallpaper(java.io.File f, boolean video) {
        if (video) {
            DiyConfig.saveString(this, "wallpaper_path", f.getAbsolutePath());
            DiyConfig.saveBool(this, "inner_show_video", true);
            DiyConfig.saveBool(this, "outer_show_video", false);
            DiyConfig.saveBool(this, "inner_show_wallpaper", false);
            DiyConfig.saveBool(this, "outer_show_wallpaper", false);
            DiyConfig.saveBool(this, "inner_show_map", false);
            DiyConfig.saveBool(this, "video_mute", true);
            if (!DiyConfig.get(this).enabled) {
                DiyConfig.saveBool(this, "enabled", true);
                if (diySwitch != null) diySwitch.setChecked(true, false);
            }
        } else {
            DiyConfig.saveString(this, "wallpaper_path", f.getAbsolutePath());
            DiyConfig.saveBool(this, "inner_show_wallpaper", true);
            DiyConfig.saveBool(this, "outer_show_wallpaper", false);
            DiyConfig.saveBool(this, "inner_show_video", false);
            DiyConfig.saveBool(this, "outer_show_video", false);
            DiyConfig.saveBool(this, "inner_show_map", false);
            if (!DiyConfig.get(this).enabled) {
                DiyConfig.saveBool(this, "enabled", true);
                if (diySwitch != null) diySwitch.setChecked(true, false);
            }
        }
        applyDiy();
        Toast.makeText(this, "已设为当前壁纸", Toast.LENGTH_SHORT).show();
    }

    private java.io.File[] listUploads(boolean video) {
        java.io.File[] fs = new java.io.File(getFilesDir(), "uploads").listFiles();
        if (fs == null) {
            return new java.io.File[0];
        }
        java.util.Arrays.sort(fs, new java.util.Comparator<java.io.File>() {
            @Override
            public int compare(java.io.File a, java.io.File b) {
                return Long.compare(a.lastModified(), b.lastModified());
            }
        });
        java.util.List<java.io.File> out = new java.util.ArrayList<java.io.File>();
        for (java.io.File f : fs) {
            String n = f.getName().toLowerCase();
            boolean isV = n.startsWith("video_");
            if (video == isV) {
                out.add(f);
            }
        }
        return out.toArray(new java.io.File[0]);
    }

    private void clearUploads(boolean video) {
        for (java.io.File f : listUploads(video)) {
            f.delete();
        }
        DiyConfig d = DiyConfig.get(this);
        d.load(this);
        if (video) {
            DiyConfig.saveString(this, "wallpaper_path", "");
            DiyConfig.saveBool(this, "inner_show_video", false);
            DiyConfig.saveBool(this, "outer_show_video", false);
            DiyConfig.saveBool(this, "inner_show_wallpaper", false);
            DiyConfig.saveBool(this, "outer_show_wallpaper", false);
        } else {
            DiyConfig.saveString(this, "wallpaper_path", "");
            DiyConfig.saveBool(this, "inner_show_wallpaper", false);
            DiyConfig.saveBool(this, "outer_show_wallpaper", false);
        }
        applyDiy();
        Toast.makeText(this, video ? "已清空视频" : "已清空图片", Toast.LENGTH_SHORT).show();
    }

    /** 上下左右边距 + 光晕调节放在同一行：五列，每列「− 数值 +」点击加减 */
    private void addMarginsRow(LinearLayout card, DiyConfig d) {
        final String[] labels = {"左", "上", "右", "下", "光晕"};
        final String[] keys = {"margin_left", "margin_top", "margin_right", "margin_bottom"};
        final float[] vals = {d.marginLeft, d.marginTop, d.marginRight, d.marginBottom};
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(6), dp(8), dp(6), dp(4));
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(2), 0, dp(2), 0);
            TextView lab = tv(labels[i], 13f, i == 4 ? C_BLUE : C_SUB, false);
            lab.setGravity(Gravity.CENTER);
            col.addView(lab, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            if (i < 4) {
                diyMarginValues[i] = tv(Math.round(vals[i] * 100f) + "%", 14f, C_BLUE, false);
                col.addView(stepperRow(diyMarginValues[i], new Runnable() {
                    @Override public void run() { stepMargin(idx, keys[idx], -1); }
                }, new Runnable() {
                    @Override public void run() { stepMargin(idx, keys[idx], 1); }
                }), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            } else {
                diyGlowValue = tv(Math.round(d.glowDp) + "dp", 14f, C_BLUE, false);
                col.addView(stepperRow(diyGlowValue, new Runnable() {
                    @Override public void run() { stepGlow(-1); }
                }, new Runnable() {
                    @Override public void run() { stepGlow(1); }
                }), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            }
            row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        card.addView(row);
    }

    private void stepMargin(int idx, String key, int delta) {
        DiyConfig d = DiyConfig.get(this);
        d.load(this);
        float[] arr = {d.marginLeft, d.marginTop, d.marginRight, d.marginBottom};
        int cur = Math.round(arr[idx] * 100f) + delta;
        cur = Math.max(0, Math.min(45, cur));
        DiyConfig.saveFloat(this, key, cur / 100f);
        diyMarginValues[idx].setText(cur + "%");
        applyDiy();
    }

    private void stepGlow(int delta) {
        DiyConfig d = DiyConfig.get(this);
        d.load(this);
        int cur = Math.max(0, Math.min(30, Math.round(d.glowDp) + delta));
        DiyConfig.saveFloat(this, "glow_dp", (float) cur);
        diyGlowValue.setText(cur + "dp");
        applyDiy();
    }

    private void stepScale(int idx, String key, int delta) {
        DiyConfig d = DiyConfig.get(this);
        d.load(this);
        float[] arr = {d.leftScale, d.centerScale, d.rightScale};
        int cur = Math.round(arr[idx] * 10f) + delta;
        cur = Math.max(4, Math.min(25, cur));
        DiyConfig.saveFloat(this, key, cur / 10f);
        diyScaleValues[idx].setText(String.format("%.1fx", cur / 10f));
        applyDiy();
    }

    private static String keySuffix(int idx) {
        return idx == 0 ? "left" : idx == 1 ? "center" : "right";
    }

    /** 部件偏移步进：±2% 药丸宽/高（X 方向 -45%~45%，Y 方向 -35%~35%） */
    private void stepOffset(int slot, String key, int delta) {
        DiyConfig d = DiyConfig.get(this);
        d.load(this);
        float[] curArr = key.startsWith("offx")
                ? new float[]{d.leftOffX, d.centerOffX, d.rightOffX}
                : new float[]{d.leftOffY, d.centerOffY, d.rightOffY};
        int cur = Math.round(curArr[slot] * 100f) + delta * 2;
        if (key.startsWith("offx")) {
            cur = Math.max(-45, Math.min(45, cur));
        } else {
            cur = Math.max(-35, Math.min(35, cur));
        }
        DiyConfig.saveFloat(this, key, cur / 100f);
        TextView tvRef = diyWidgetOffsetValues[slot][key.startsWith("offx") ? 0 : 1];
        if (tvRef != null) {
            tvRef.setText((cur >= 0 ? "+" : "") + cur + "%");
        }
        applyDiy();
    }

    private void showWidgetTextDialog(final int slot) {
        final String key = "text_" + keySuffix(slot);
        final EditText et = new EditText(this);
        et.setText(DiyConfig.get(this).text(slot));
        et.setHint("输入自定义文字，如 欢迎上路 / 25℃");
        new AlertDialog.Builder(this)
                .setTitle((slot == 0 ? "左部件" : slot == 1 ? "中部件" : "右部件") + "自定义文字")
                .setView(et)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        DiyConfig.saveString(MainActivity.this, key, et.getText().toString());
                        applyDiy();
                    }
                })
                .setNeutralButton("清空", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        DiyConfig.saveString(MainActivity.this, key, "");
                        applyDiy();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---------------- 风格保存（5 种） ----------------
    private static final String[] SAVE_KEYS = {
            "inner_color", "outer_color", "inner_color2", "outer_color2",
            "glow_dp", "glow_color", "glow_on_outer_wallpaper",
            "shape", "margin_left", "margin_top", "margin_right", "margin_bottom",
            "inner_show_map", "outer_show_map", "inner_show_wallpaper", "outer_show_wallpaper",
            "apple_color", "widget_left", "widget_center", "widget_right",
            "scale_left", "scale_center", "scale_right",
            "offx_left", "offy_left", "offx_center", "offy_center", "offx_right", "offy_right",
            "text_left", "text_center", "text_right",
            "use_video_wallpaper", "wallpaper_path"
    };

    private void showStyleSaveDialog() {
        final DiyConfig d = DiyConfig.get(this);
        d.load(this);
        final String[] items = new String[5];
        for (int i = 0; i < 5; i++) {
            String desc = DiyConfig.getStyleDesc(this, i);
            items[i] = "风格" + (i + 1) + (desc == null || desc.length() == 0 ? "（空）" : "：" + desc);
        }
        new AlertDialog.Builder(this)
                .setTitle("保存风格（选一个槽位覆盖保存）")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        final int slot = which;
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("风格" + (slot + 1))
                                .setMessage("「保存」= 用当前配置覆盖该风格；「应用」= 载入该风格；长按风格按钮也可应用")
                                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog2, int which2) {
                                        DiyConfig.saveStyle(MainActivity.this, slot);
                                        refreshDiy();
                                        Toast.makeText(MainActivity.this, "已保存风格" + (slot + 1), Toast.LENGTH_SHORT).show();
                                    }
                                })
                                .setNeutralButton("应用", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog2, int which2) {
                                        if (DiyConfig.getStyleDesc(MainActivity.this, slot) == null) {
                                            Toast.makeText(MainActivity.this, "该槽位为空", Toast.LENGTH_SHORT).show();
                                            return;
                                        }
                                        DiyConfig.applyStyle(MainActivity.this, slot);
                                        DiyConfig.saveBool(MainActivity.this, "enabled", true);
                                        applyDiy();
                                        Toast.makeText(MainActivity.this, "已应用风格" + (slot + 1), Toast.LENGTH_SHORT).show();
                                    }
                                })
                                .setNegativeButton("取消", null)
                                .show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void pickStyleToApply() {
        final String[] items = new String[5];
        for (int i = 0; i < 5; i++) {
            String desc = DiyConfig.getStyleDesc(this, i);
            items[i] = "风格" + (i + 1) + (desc == null || desc.length() == 0 ? "（空）" : "：" + desc);
        }
        final int[] choice = {0};
        new AlertDialog.Builder(this)
                .setTitle("应用风格")
                .setSingleChoiceItems(items, choice[0], new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) { choice[0] = which; }
                })
                .setPositiveButton("应用", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (DiyConfig.getStyleDesc(MainActivity.this, choice[0]) == null) {
                            Toast.makeText(MainActivity.this, "该槽位为空", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        DiyConfig.applyStyle(MainActivity.this, choice[0]);
                        DiyConfig.saveBool(MainActivity.this, "enabled", true);
                        applyDiy();
                        Toast.makeText(MainActivity.this, "已应用风格" + (choice[0] + 1), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---------------- 桌面 / 退出 ----------------
    private void goHome() {
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_HOME);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, "无法返回桌面", Toast.LENGTH_SHORT).show();
        }
    }

    private void exitApp() {
        try {
            stopMask();
        } catch (Throwable ignored) {
        }
        finishAffinity();
        Toast.makeText(this, "已退出（后台悬浮服务已关闭）", Toast.LENGTH_SHORT).show();
    }

    // ---------------- 投屏层级（上浮 / 下沉） ----------------
    private void addLayerUi(LinearLayout root) {
        addSectionHeader(root, "投屏层级");
        LinearLayout card = card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(tv("当前层级", 15f, C_BODY, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        layerStateValue = tv(layerLevelName(prefs.getInt("layer_level", PillMaskService.LAYER_NORMAL)), 13f, C_BLUE, false);
        row.addView(layerStateValue);
        card.addView(row);
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setPadding(dp(12), 0, dp(12), dp(12));
        TextView btnDown = smallPill("↓ 下沉", 0xFFEEF1F5, C_BODY);
        btnDown.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { changeLayer(-1); }
        });
        TextView btnUp = smallPill("↑ 上浮", 0xFFEAF3FF, C_BLUE);
        btnUp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { changeLayer(1); }
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(40), 1f);
        lp1.rightMargin = dp(8);
        btns.addView(btnDown, lp1);
        btns.addView(btnUp, new LinearLayout.LayoutParams(0, dp(40), 1f));
        card.addView(btns);
        LinearLayout touchRow = rowBase();
        touchRow.addView(tv("触摸优先级", 15f, C_BODY, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        layerTouchSwitch = new IosSwitch(this);
        layerTouchSwitch.setChecked(prefs.getBoolean("touch_priority", false), false);
        layerTouchSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                Intent i = new Intent(PillMaskService.ACTION_CONFIG);
                i.setPackage(getPackageName());
                i.putExtra("touch_priority", checked);
                sendBroadcast(i);
            }
        });
        touchRow.addView(layerTouchSwitch);
        card.addView(touchRow);
        root.addView(card);
    }

    private void changeLayer(int dir) {
        int lv = prefs.getInt("layer_level", PillMaskService.LAYER_NORMAL);
        int nl = Math.max(PillMaskService.LAYER_BOTTOM, Math.min(PillMaskService.LAYER_TOP, lv + dir));
        prefs.edit().putInt("layer_level", nl).apply();
        Intent i = new Intent(PillMaskService.ACTION_LAYER);
        i.setPackage(getPackageName());
        i.putExtra("layer_level", nl);
        sendBroadcast(i);
        if (layerStateValue != null) layerStateValue.setText(layerLevelName(nl));
        Toast.makeText(this, "层级：" + layerLevelName(nl), Toast.LENGTH_SHORT).show();
    }

    private View stepBtn(final String text, final Runnable action) {
        TextView b = tv(text, 18f, C_BLUE, true);
        b.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFFEEF1F5);
        g.setCornerRadius(dp(8));
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(32), dp(32));
        b.setLayoutParams(lp);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        return b;
    }

    private LinearLayout stepperRow(final TextView value, final Runnable minus, final Runnable plus) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(stepBtn("−", minus));
        value.setGravity(Gravity.CENTER);
        r.addView(value, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(stepBtn("+", plus));
        return r;
    }

    /** 内部/外部颜色 + 光晕颜色 + 内部/外部显示地图 + 内部/外部显示壁纸 同一行（七列） */
    private void addColorsRow(LinearLayout card, DiyConfig d) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(6), dp(8), dp(6), dp(8));
        row.addView(makeColorCell("内部颜色", 0, d.innerColor, d.innerColor2),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gap(dp(4)));
        row.addView(makeColorCell("外部颜色", 1, d.outerColor, d.outerColor2),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gap(dp(4)));
        row.addView(makeColorCell("光晕颜色", 3, d.effectiveGlowColor(), 0),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gap(dp(4)));
        diyInnerMapSwitch = new IosSwitch(this);
        diyInnerMapSwitch.setChecked(d.innerShowMap, false);
        diyInnerMapSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                DiyConfig.saveBool(MainActivity.this, "inner_show_map", checked);
                applyDiy();
            }
        });
        row.addView(makeMapCell("内部显示地图", diyInnerMapSwitch),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gap(dp(4)));
        diyOuterMapSwitch = new IosSwitch(this);
        diyOuterMapSwitch.setChecked(d.outerShowMap, false);
        diyOuterMapSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                DiyConfig.saveBool(MainActivity.this, "outer_show_map", checked);
                applyDiy();
            }
        });
        row.addView(makeMapCell("外部显示地图", diyOuterMapSwitch),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gap(dp(4)));
        diyInnerWallSwitch = new IosSwitch(this);
        diyInnerWallSwitch.setChecked(d.innerShowWallpaper, false);
        diyInnerWallSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                DiyConfig.saveBool(MainActivity.this, "inner_show_wallpaper", checked);
                applyDiy();
            }
        });
        row.addView(makeMapCell("内部显示壁纸", diyInnerWallSwitch),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gap(dp(4)));
        diyOuterWallSwitch = new IosSwitch(this);
        diyOuterWallSwitch.setChecked(d.outerShowWallpaper, false);
        diyOuterWallSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                DiyConfig.saveBool(MainActivity.this, "outer_show_wallpaper", checked);
                applyDiy();
            }
        });
        row.addView(makeMapCell("外部显示壁纸", diyOuterWallSwitch),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gap(dp(4)));
        diyInnerVideoSwitch = new IosSwitch(this);
        diyInnerVideoSwitch.setChecked(d.innerShowVideo, false);
        diyInnerVideoSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                if (diySyncing) {
                    return;
                }
                if (checked && !DiyConfig.get(MainActivity.this).enabled) {
                    DiyConfig.saveBool(MainActivity.this, "enabled", true);
                    if (diySwitch != null) diySwitch.setChecked(true, false);
                    Toast.makeText(MainActivity.this, "已自动开启 DIY 模式（视频仅 DIY 模式播放）", Toast.LENGTH_SHORT).show();
                }
                DiyConfig.saveBool(MainActivity.this, "inner_show_video", checked);
                applyDiy();
                syncVideoMutes();
            }
        });
        row.addView(makeMapCell("内部显示视频", diyInnerVideoSwitch),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gap(dp(4)));
        diyOuterVideoSwitch = new IosSwitch(this);
        diyOuterVideoSwitch.setChecked(d.outerShowVideo, false);
        diyOuterVideoSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                if (diySyncing) {
                    return;
                }
                if (checked && !DiyConfig.get(MainActivity.this).enabled) {
                    DiyConfig.saveBool(MainActivity.this, "enabled", true);
                    if (diySwitch != null) diySwitch.setChecked(true, false);
                    Toast.makeText(MainActivity.this, "已自动开启 DIY 模式（视频仅 DIY 模式播放）", Toast.LENGTH_SHORT).show();
                }
                DiyConfig.saveBool(MainActivity.this, "outer_show_video", checked);
                applyDiy();
                syncVideoMutes();
            }
        });
        row.addView(makeMapCell("外部显示视频", diyOuterVideoSwitch),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(gap(dp(4)));
        diyVideoMuteSwitch = new IosSwitch(this);
        diyVideoMuteSwitch.setChecked(d.videoMute, false);
        diyVideoMuteSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                if (diySyncing) {
                    return;
                }
                DiyConfig.saveBool(MainActivity.this, "video_mute", checked);
                applyDiy();
            }
        });
        row.addView(makeMapCell("视频静音", diyVideoMuteSwitch),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);
        // 外部壁纸显示后的光晕开关
        LinearLayout glowWallRow = rowBase();
        glowWallRow.addView(tv("外部壁纸光晕", 15f, C_BODY, false),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView glowWallHint = tv("外部显示壁纸时叠加边缘光晕", 11f, C_SUB, false);
        glowWallRow.addView(glowWallHint);
        diyOuterWallGlowSwitch = new IosSwitch(this);
        diyOuterWallGlowSwitch.setChecked(d.glowOnOuterWallpaper, false);
        diyOuterWallGlowSwitch.setOnCheckedChangeListener(new IosSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(IosSwitch v, boolean checked) {
                DiyConfig.saveBool(MainActivity.this, "glow_on_outer_wallpaper", checked);
                applyDiy();
            }
        });
        glowWallRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                diyOuterWallGlowSwitch.setChecked(!diyOuterWallGlowSwitch.isChecked(), true);
                DiyConfig.saveBool(MainActivity.this, "glow_on_outer_wallpaper", diyOuterWallGlowSwitch.isChecked());
                applyDiy();
            }
        });
        glowWallRow.addView(diyOuterWallGlowSwitch);
        card.addView(glowWallRow);
    }

    /** 视频播放前置条件：DIY 模式必须开启；否则把开关关掉，避免“开了却永远不播”的困惑 */
    private void syncVideoMutes() {
        DiyConfig d = DiyConfig.get(this);
        d.load(this);
        if (!d.enabled && (d.innerShowVideo || d.outerShowVideo)) {
            DiyConfig.saveBool(this, "inner_show_video", false);
            DiyConfig.saveBool(this, "outer_show_video", false);
            if (diyInnerVideoSwitch != null) diyInnerVideoSwitch.setChecked(false, false);
            if (diyOuterVideoSwitch != null) diyOuterVideoSwitch.setChecked(false, false);
            applyDiy();
        }
    }

    private LinearLayout makeColorCell(String label, final int mode, int c1, int c2) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        View sw = new View(this);
        sw.setBackground(makeColorDrawable(c1, c2));
        if (mode == 0) diyInnerSwatch = sw;
        else if (mode == 1) diyOuterSwatch = sw;
        else diyGlowColorSwatch = sw;
        col.addView(sw, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(24)));
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setPadding(0, dp(4), 0, 0);
        line.addView(tv(label, 10f, C_BODY, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        String valText = mode == 3 ? (c1 == 0 ? "跟随" : hexArgb(c1)) : colorLabel(c1, c2);
        TextView val = tv(valText, 8.5f, C_BLUE, false);
        if (mode == 0) diyInnerValue = val;
        else if (mode == 1) diyOuterValue = val;
        else diyGlowColorValue = val;
        line.addView(val);
        col.addView(line);
        col.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showColorDialog(mode);
            }
        });
        return col;
    }

    private View gap(int wdp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(wdp), dp(1)));
        return v;
    }

    /** 内部/外部显示地图：标签 + iOS 开关 */
    private LinearLayout makeMapCell(String label, IosSwitch sw) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout labelRow = new LinearLayout(this);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER);
        TextView t = tv(label, 9.5f, C_BODY, false);
        t.setMaxLines(2);
        t.setGravity(Gravity.CENTER);
        labelRow.addView(t);
        col.addView(labelRow, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(28)));
        col.addView(sw);
        return col;
    }

    /** 左中右三个部件 + 图标颜色放在同一行；各列类型可选 无/速度/挡位/音乐/苹果图标 + 缩放加减 */
    private void addWidgetsRow(LinearLayout card, DiyConfig d) {
        final String[] labels = {"左部件", "中部件", "右部件"};
        final int[] types = {d.leftWidget, d.centerWidget, d.rightWidget};
        final float[] scales = {d.leftScale, d.centerScale, d.rightScale};
        final String[] typeKeys = {"widget_left", "widget_center", "widget_right"};
        final String[] scaleKeys = {"scale_left", "scale_center", "scale_right"};
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(6), dp(8), dp(6), dp(6));
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(dp(3), 0, dp(3), 0);
            if (i < 3) {
                col.addView(tv(labels[i], 12f, C_SUB, false));
                diyWidgetValues[i] = tv(widgetName(types[i]) + " ▾", 15f, C_BLUE, false);
                diyWidgetValues[i].setPadding(dp(4), dp(2), dp(4), dp(2));
                diyWidgetValues[i].setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle(labels[idx])
                                .setItems(new String[]{"无", "速度", "挡位", "音乐", "苹果图标", "自定义文字"}, new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        DiyConfig.saveInt(MainActivity.this, typeKeys[idx], which);
                                        diyWidgetValues[idx].setText(widgetName(which) + " ▾");
                                        applyDiy();
                                    }
                                })
                                .show();
                    }
                });
                col.addView(diyWidgetValues[i]);
                diyScaleValues[i] = tv(String.format("%.1fx", scales[i]), 14f, C_BLUE, false);
                col.addView(stepperRow(diyScaleValues[i], new Runnable() {
                    @Override public void run() { stepScale(idx, scaleKeys[idx], -1); }
                }, new Runnable() {
                    @Override public void run() { stepScale(idx, scaleKeys[idx], 1); }
                }), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                // 上下左右偏移（两行：左右 X、上下 Y）
                LinearLayout offRows = new LinearLayout(this);
                offRows.setOrientation(LinearLayout.VERTICAL);
                final String[] offKeys = {"offx_" + keySuffix(idx), "offy_" + keySuffix(idx)};
                diyWidgetOffsetValues[idx][0] = tv("0%", 12f, C_BLUE, false);
                diyWidgetOffsetValues[idx][1] = tv("0%", 12f, C_BLUE, false);
                offRows.addView(stepperRow(diyWidgetOffsetValues[idx][0], new Runnable() {
                    @Override public void run() { stepOffset(idx, offKeys[0], -1); }
                }, new Runnable() {
                    @Override public void run() { stepOffset(idx, offKeys[0], 1); }
                }), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                offRows.addView(stepperRow(diyWidgetOffsetValues[idx][1], new Runnable() {
                    @Override public void run() { stepOffset(idx, offKeys[1], -1); }
                }, new Runnable() {
                    @Override public void run() { stepOffset(idx, offKeys[1], 1); }
                }), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                col.addView(offRows);
                diyWidgetTextValues[idx] = tv("点此输入", 12f, C_BLUE, false);
                diyWidgetTextValues[idx].setPadding(dp(2), dp(4), dp(2), 0);
                diyWidgetTextValues[idx].setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showWidgetTextDialog(idx);
                    }
                });
                col.addView(diyWidgetTextValues[idx]);
            } else {
                col.addView(tv("图标颜色", 12f, C_SUB, false));
                View sw = new View(this);
                sw.setBackground(makeColorDrawable(d.appleColor, 0));
                diyAppleSwatch = sw;
                col.addView(sw, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(24)));
                diyAppleValue = tv(colorLabel(d.appleColor, 0), 11f, C_BLUE, false);
                diyAppleValue.setPadding(0, dp(4), 0, 0);
                col.addView(diyAppleValue);
                col.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { showColorDialog(2); }
                });
            }
            row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        card.addView(row);
    }

    /** 车速、挡位放同一行 */
    private void addValuesRow(LinearLayout card, DiyConfig d) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(16), dp(6), dp(16), dp(6));
        LinearLayout speedBox = new LinearLayout(this);
        speedBox.setOrientation(LinearLayout.HORIZONTAL);
        speedBox.setGravity(Gravity.CENTER_VERTICAL);
        speedBox.addView(tv("车速", 14f, C_BODY, false));
        diySpeedValue = tv(String.valueOf(Math.round(d.speed)) + " km/h", 14f, C_BLUE, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(8);
        speedBox.addView(diySpeedValue, slp);
        speedBox.setPadding(dp(8), dp(10), dp(8), dp(10));
        speedBox.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showValueDialog("车速数值", "speed", String.valueOf(Math.round(DiyConfig.get(MainActivity.this).speed))); }
        });
        row.addView(speedBox, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout gearBox = new LinearLayout(this);
        gearBox.setOrientation(LinearLayout.HORIZONTAL);
        gearBox.setGravity(Gravity.CENTER_VERTICAL);
        gearBox.addView(tv("挡位", 14f, C_BODY, false));
        diyGearValue = tv(d.gear == null ? "P" : d.gear, 14f, C_BLUE, false);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        glp.leftMargin = dp(8);
        gearBox.addView(diyGearValue, glp);
        gearBox.setPadding(dp(8), dp(10), dp(8), dp(10));
        gearBox.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showValueDialog("挡位数值", "gear", DiyConfig.get(MainActivity.this).gear); }
        });
        row.addView(gearBox, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);
    }

    private void showValueDialog(final String title, final String key, String current) {
        final EditText et = new EditText(this);
        et.setText(current);
        et.setInputType(key.equals("speed") ? InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL : InputType.TYPE_CLASS_TEXT);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(et)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        String v = et.getText().toString();
                        Intent i = new Intent(PillMaskService.ACTION_CONFIG);
                        i.setPackage(getPackageName());
                        if (key.equals("speed")) {
                            try { i.putExtra("speed", Float.parseFloat(v)); } catch (Throwable t) { return; }
                        } else {
                            i.putExtra("gear", v);
                        }
                        sendBroadcast(i);
                        Toast.makeText(MainActivity.this, "已设置" + title, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 半透明/透明色在预览与色块上叠一层浅灰底，便于肉眼分辨变化（仅显示用，不改实际 ARGB） */
    private static int previewOverBase(int c) {
        int a = (c >>> 24) & 0xFF;
        if (a == 255) {
            return c;
        }
        final int base = 0xFFE9E9EE;
        int r = (((c >> 16) & 0xFF) * a + ((base >> 16) & 0xFF) * (255 - a)) / 255;
        int g = (((c >> 8) & 0xFF) * a + ((base >> 8) & 0xFF) * (255 - a)) / 255;
        int b = ((c & 0xFF) * a + (base & 0xFF) * (255 - a)) / 255;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private GradientDrawable makeColorDrawable(int c1, int c2) {
        GradientDrawable g = new GradientDrawable();
        if (c2 != 0) {
            g.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
            g.setColors(new int[]{previewOverBase(c1), previewOverBase(c2)});
        } else {
            g.setColor(previewOverBase(c1));
        }
        g.setCornerRadius(dp(7));
        g.setStroke(dp(1), 0x33000000);
        return g;
    }

    private static String colorLabel(int c1, int c2) {
        if (c2 != 0) {
            return "渐变";
        }
        return hexArgb(c1);
    }

    private void applyColorPreview(View preview, TextView text, int c1, int c2) {
        preview.setBackground(makeColorDrawable(c1, c2));
        text.setText("当前：" + hexArgb(c1) + (c2 != 0 ? " → " + hexArgb(c2) : "") + "（" + colorLabel(c1, c2) + "）");
    }

    private void showColorDialog(final int mode) {
        final boolean inner = mode == 0;
        final boolean isApple = mode == 2;
        final boolean isGlow = mode == 3;
        final DiyConfig d = DiyConfig.get(this);
        d.load(this);
        final int startColor = isApple ? d.appleColor : isGlow ? d.effectiveGlowColor()
                : (inner ? d.innerColor : d.outerColor);
        final int startColor2 = (isApple || isGlow) ? 0 : (inner ? d.innerColor2 : d.outerColor2);
        final int[] sel = {startColor, startColor2};
        final boolean[] alphaTouched = {false};
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(10), dp(18), dp(4));

        final View preview = new View(this);
        preview.setBackground(makeColorDrawable(sel[0], sel[1]));
        box.addView(preview, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(30)));
        final TextView previewText = tv("", 12f, C_SUB, false);
        previewText.setPadding(0, dp(4), 0, dp(8));
        box.addView(previewText);
        applyColorPreview(preview, previewText, sel[0], sel[1]);

        final int[] alphaCur = {(startColor >>> 24) & 0xFF};
        final TextView alphaText = tv(String.valueOf(alphaCur[0]), 15f, C_BLUE, false);
        box.addView(tv("色盘（点选）", 12f, C_SUB, false));
        final ColorPaletteView pal = new ColorPaletteView(this);
        pal.setOnColorPickListener(new ColorPaletteView.OnColorPickListener() {
            @Override
            public void onPick(int color) {
                // 初始 alpha=0（透明）且用户未主动调过透明度时，选色盘自动变为不透明，避免“选了颜色看起来没变”
                if (alphaCur[0] == 0 && !alphaTouched[0]) {
                    alphaCur[0] = 255;
                    alphaText.setText("255");
                }
                sel[0] = (alphaCur[0] << 24) | (color & 0xFFFFFF);
                sel[1] = 0;
                applyColorPreview(preview, previewText, sel[0], sel[1]);
            }
        });
        box.addView(pal, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(140)));

        box.addView(tv("透明度（0 透明 / 255 不透明，点 − / + 每次 5）", 12f, C_SUB, false));
        box.addView(stepperRow(alphaText, new Runnable() {
            @Override public void run() { changeDialogAlpha(alphaCur, -5, alphaText, sel, preview, previewText, alphaTouched); }
        }, new Runnable() {
            @Override public void run() { changeDialogAlpha(alphaCur, 5, alphaText, sel, preview, previewText, alphaTouched); }
        }), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        box.addView(tv("常用颜色", 12f, C_SUB, false));
        LinearLayout commonRow = new LinearLayout(this);
        commonRow.setOrientation(LinearLayout.HORIZONTAL);
        final int[] commons = {0xFFFFFFFF, 0xFF000000, 0xFF8E8E93, 0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00,
                0xFF34C759, 0xFF32D5C8, 0xFF007AFF, 0xFFAF52DE, 0xFFFF2D55, 0x00000000};
        for (int i = 0; i < commons.length; i++) {
            final int c = commons[i];
            View sw = new View(this);
            sw.setBackground(makeColorDrawable(c, 0));
            sw.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (c == 0) {
                        alphaCur[0] = 0;
                        alphaText.setText("0");
                        alphaTouched[0] = true;
                        sel[0] = 0x00000000;
                    } else {
                        if (alphaCur[0] == 0 && !alphaTouched[0]) {
                            alphaCur[0] = 255;
                            alphaText.setText("255");
                        }
                        sel[0] = (alphaCur[0] << 24) | (c & 0xFFFFFF);
                    }
                    sel[1] = 0;
                    applyColorPreview(preview, previewText, sel[0], sel[1]);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(26), 1f);
            lp.setMargins(dp(2), dp(3), dp(2), dp(3));
            commonRow.addView(sw, lp);
        }
        box.addView(commonRow);

        final int[][] grads = {
                {0xFF0E7B7E, 0xFF084F54}, {0xFF422D66, 0xFF140E26}, {0xFFF7971E, 0xFFFFD200},
                {0xFF2193B0, 0xFF6DD5ED}, {0xFF8E2DE2, 0xFF4A00E0}, {0xFF11998E, 0xFF38EF7D}
        };
        if (!isApple && !isGlow) {
            box.addView(tv("推荐渐变色", 12f, C_SUB, false));
            for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
                LinearLayout gr = new LinearLayout(this);
                gr.setOrientation(LinearLayout.HORIZONTAL);
                for (int col = 0; col < 3; col++) {
                    final int[] pair = grads[rowIdx * 3 + col];
                    View sw = new View(this);
                    sw.setBackground(makeColorDrawable(pair[0], pair[1]));
                    sw.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            sel[0] = pair[0];
                            sel[1] = pair[1];
                            alphaCur[0] = 255;
                            alphaText.setText("255");
                            alphaTouched[0] = true;
                            applyColorPreview(preview, previewText, sel[0], sel[1]);
                        }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(24), 1f);
                    lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                    gr.addView(sw, lp);
                }
                box.addView(gr);
            }
        }
        scroll.addView(box);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(isApple ? "苹果图标颜色" : isGlow ? "光晕颜色" : (inner ? "内部颜色/透明度" : "外部颜色/透明度"))
                .setView(scroll)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (isApple) {
                            DiyConfig.saveInt(MainActivity.this, "apple_color", sel[0]);
                        } else if (isGlow) {
                            DiyConfig.saveInt(MainActivity.this, "glow_color", 0xFF000000 | (sel[0] & 0xFFFFFF));
                        } else {
                            String key = inner ? "inner_color" : "outer_color";
                            String key2 = inner ? "inner_color2" : "outer_color2";
                            DiyConfig.saveInt(MainActivity.this, key, sel[0]);
                            DiyConfig.saveInt(MainActivity.this, key2, sel[1]);
                        }
                        applyDiy();
                    }
                })
                .setNegativeButton("取消", null);
        if (isGlow) {
            builder.setNeutralButton("跟随内部颜色", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    DiyConfig.saveInt(MainActivity.this, "glow_color", 0);
                    applyDiy();
                }
            });
        }
        builder.show();
    }

    private void changeDialogAlpha(int[] alphaCur, int delta, TextView alphaText, int[] sel,
                                   View preview, TextView previewText, boolean[] alphaTouched) {
        alphaTouched[0] = true;
        alphaCur[0] = Math.max(0, Math.min(255, alphaCur[0] + delta));
        alphaText.setText(String.valueOf(alphaCur[0]));
        int a = alphaCur[0] << 24;
        sel[0] = a | (sel[0] & 0xFFFFFF);
        if (sel[1] != 0) {
            sel[1] = a | (sel[1] & 0xFFFFFF);
        }
        applyColorPreview(preview, previewText, sel[0], sel[1]);
    }

    private void showQrDialog() {
        WallpaperUploadServer server = WallpaperUploadServer.get(this);
        server.start();
        String url = server.getUrl();
        // 适配当前屏幕宽度：二维码边长自适应取 220dp 与屏宽 60% 中较小者，防止弹窗显示不全
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int qrSize = Math.min(dp(220), (int) (screenW * 0.60f));
        Bitmap qr = QrCodec.encode(url, qrSize);
        final ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(12));
        if (qr != null) {
            ImageView iv = new ImageView(this);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setImageBitmap(qr);
            LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            iv.setLayoutParams(qlp);
            box.addView(iv);
        }
        TextView t = tv("手机扫码打开上传页：", 15f, C_BODY, false);
        t.setPadding(0, dp(10), 0, 0);
        box.addView(t);
        TextView u = tv(url, 13f, C_BLUE, false);
        u.setTextIsSelectable(true);
        box.addView(u);
        TextView counts = tv("已上传：图片 " + countUploads(false) + "/5 · 视频 " + countUploads(true) + "/5", 12f, C_SUB, false);
        counts.setPadding(0, dp(8), 0, 0);
        box.addView(counts);
        TextView hint = tv("手机与车机需在同一网络；支持上传图片壁纸（最多 5 张）与视频壁纸（最多 5 个，自动循环播放）", 12f, C_SUB, false);
        hint.setPadding(0, dp(8), 0, 0);
        box.addView(hint);
        scroll.addView(box);
        new AlertDialog.Builder(this)
                .setTitle("扫码上传壁纸")
                .setView(scroll)
                .setPositiveButton("关闭", null)
                .setNeutralButton("清除壁纸", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        DiyConfig.saveString(MainActivity.this, "wallpaper_path", "");
                        DiyConfig.saveBool(MainActivity.this, "use_video_wallpaper", false);
                        refreshDiy();
                        applyDiy();
                    }
                })
                .show();
    }

    private void applyDiy() {
        DiyConfig.reload(this);
        Intent i = new Intent(PillMaskService.ACTION_CONFIG_DIY);
        i.setPackage(getPackageName());
        i.putExtra("diy_reload", true);
        sendBroadcast(i);
        refreshDiy();
    }

    private static String shapeName(int shape) {
        return shape == DiyConfig.SHAPE_RECT ? "长方形" : shape == DiyConfig.SHAPE_FULL ? "全屏"
                : shape == DiyConfig.SHAPE_SOLID ? "纯色" : "药丸";
    }

    private static String widgetName(int type) {
        return type == DiyConfig.W_SPEED ? "速度" : type == DiyConfig.W_GEAR ? "挡位"
                : type == DiyConfig.W_MUSIC ? "音乐" : type == DiyConfig.W_APPLE ? "苹果图标"
                : type == DiyConfig.W_TEXT ? "自定义文字" : "无";
    }

    private static String hexArgb(int argb) {
        return "#" + String.format("%08X", argb);
    }

    private void addSectionHeader(LinearLayout root, String text) {
        TextView t = tv(text, 13f, C_HEADER, false);
        t.setPadding(dp(4), dp(22), 0, 0);
        root.addView(t);
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(C_CARD);
        g.setCornerRadius(dp(14));
        c.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        c.setLayoutParams(lp);
        return c;
    }

    private LinearLayout rowBase() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(54));
        r.setPadding(dp(16), dp(10), dp(16), dp(10));
        r.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return r;
    }

    private View separator() {
        View v = new View(this);
        v.setBackgroundColor(C_SEP);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f)));
        lp.leftMargin = dp(16);
        v.setLayoutParams(lp);
        return v;
    }

    private Button flatButton(String text, int bg, int fg) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        b.setTextColor(fg);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(dp(12));
        b.setBackground(g);
        b.setStateListAnimator(null);
        b.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(50)));
        return b;
    }

    private TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) {
            t.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return t;
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    // ---------------- 行为 ----------------

    private void selectTheme(Themes.Theme t) {
        boolean changed = !t.id.equals(Themes.current(this).id);
        if (!changed) {
            return;
        }
        Themes.select(this, t.id);
        // 选择内置主题时退出 DIY 模式：地图主题/地图音乐主题按原样渲染，不被 DIY 的“内部显示地图/视频壁纸”叠加
        if (DiyConfig.get(this).enabled) {
            DiyConfig.saveBool(this, "enabled", false);
        }
        for (int i = 0; i < themeItems.size(); i++) {
            themeChecks.get(i).setVisibility(themeItems.get(i).id.equals(t.id) ? View.VISIBLE : View.INVISIBLE);
        }
        if (diySwitch != null) diySwitch.setChecked(false, false);
        Intent diy = new Intent(PillMaskService.ACTION_CONFIG_DIY);
        diy.setPackage(getPackageName());
        diy.putExtra("diy_reload", true);
        sendBroadcast(diy);
        if (PillMaskService.sRunning) {
            startMask();
        }
    }

    private void startMask() {
        Intent i = new Intent(this, PillMaskService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(i);
        } else {
            startService(i);
        }
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                refresh();
            }
        }, 400L);
    }

    private void stopMask() {
        stopService(new Intent(this, PillMaskService.class));
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                refresh();
            }
        }, 300L);
    }

    private boolean isNotificationListenerGranted() {
        try {
            String enabled = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
            return enabled != null && enabled.contains(getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    private void openNotificationListenerSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开通知使用权设置", Toast.LENGTH_SHORT).show();
        }
    }

    private void openOverlaySettings() {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
            } catch (Throwable ignored) {
                Toast.makeText(this, "无法打开悬浮窗权限设置", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void refresh() {
        boolean perm = Settings.canDrawOverlays(this);
        String st;
        int dotColor;
        if (!perm) {
            st = "需要悬浮窗权限";
            dotColor = C_ORANGE;
        } else if (PillMaskService.sRunning) {
            st = "运行中";
            dotColor = C_GREEN;
        } else {
            st = "未运行";
            dotColor = C_GRAY;
        }
        if (statusText != null) {
            statusText.setText(st);
        }
        if (screenValue != null) {
            screenValue.setText(screenLabel());
        }
        if (statusDotDrawable != null) {
            statusDotDrawable.setColor(dotColor);
        }
        if (displayText != null) {
            if (PillMaskService.sRunning && PillMaskService.sDisplayDesc != null
                    && PillMaskService.sDisplayDesc.length() > 0) {
                displayText.setText(PillMaskService.sDisplayDesc);
                displayText.setTextColor(C_BODY);
            } else {
                displayText.setText("—");
                displayText.setTextColor(C_SUB);
            }
        }
        if (notifStatus != null) {
            boolean granted = isNotificationListenerGranted();
            notifStatus.setText(granted ? "已授权" : "未授权");
            notifStatus.setTextColor(granted ? C_GREEN : C_ORANGE);
        }
        if (bootSwitch != null) {
            bootSwitch.setChecked(prefs.getBoolean("boot_autostart", false), false);
        }
        refreshDiy();
    }
}
