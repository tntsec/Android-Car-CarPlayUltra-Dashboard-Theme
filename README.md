# 安卓车机CarPlayUltre仪表盘主题（com.xlsyn.pillmask）

英文名：Android Car CarPlayUltra Dashboard Theme；版本：v4.1（versionCode 6）。

支持所有多屏安卓车机，如可将高德地图显示到驾驶屏的车型

分屏主题外壳工具：在分屏/副屏上显示「药丸遮罩」——孔外整屏纯黑遮盖，孔内透明透出底层画面（高德地图/投屏内容），孔边缘为细亮线 + 渐变光晕。
![](预览1.jpg)
![](预览2.jpg)
![](哈弗益达偷盗开源CarPlayUltra主题冒充王工倒卖.jpg)
## 产物

- APK：`dist/AndroidCarCarPlayUltra_v4.1.apk`（v4.0 / v3.0 旧包仍保留，minSdk 28，targetSdk 30，签名沿用工程外 keystore（口令与路径不随源码分发））
- 验证截图：`shots/verification_v11.png`、`shots/pill_zoom_v11.png` 等

## 主题机制（可扩展）

`Themes.java` 是主题注册表，一个主题 = 一组「药丸大小 + 边框 + 光晕」参数。当前内置 6 个主题（均为用户设计），并新增「主题DIY」：

**地图主题（id = map，style = STYLE_MAP）** —— 第 1 个主题，参数已锁定：
| 参数 | 值 | 说明 |
|---|---|---|
| wRatio | 0.86 | 药丸宽 / 屏宽 |
| hRatio | 0.80 | 药丸高 / 屏高（1920×720 下高 576px） |
| radiusRatio | 0.5 | 圆角 / 药丸高（两端半圆胶囊形） |
| ringDp | 0.7 | 核心亮线宽度（240dpi 下约 1px 发丝线） |
| ringColor | #1E9AC9 | 核心亮线颜色（深青蓝） |
| glowDp | 7 | 光晕扩散范围（约 10.5px） |
| glowColor | #35C8FF | 光晕颜色 |
| glowAlpha | 60 | 辉光强度系数（alpha = 60×fade + 2，12 层叠加） |
| glowStops / glowFactors | 0/0.25/0.5/0.75/1 → 0.15/0.50/1.00/0.50/0.15 | 纵向渐变：左右两端最亮、上下边最暗 |

**纯白主题（id = white，style = STYLE_WHITE）** —— 第 2 个主题：
- 孔外纯黑、孔内纯白不透明（药丸几何同上：0.86 × 0.80 胶囊形）
- 中间：Apple 标志（SVG 路径绘制，`SvgPath` 解析）+ “CarPlay Ultra” 字样（sans-serif，自动适配宽度与右侧方块互不重叠）
- 右侧：圆角小方块（边长 = 药丸宽 × 0.170，圆角 0.18×边长，中心距药丸右缘 0.155×药丸宽），显示网易云音乐当前封面（center-crop）
- 封面来源：`NowPlaying.refresh()` 通过 `MediaSessionManager.getActiveSessions(MusicListenerService)` 读取包名含 `netease.cloudmusic` 的播放会话 `METADATA_KEY_ALBUM_ART / ART`（设备上实测为 500×500 Bitmap，每 2s 轮询检测一次，切歌后自动刷新）；无会话/未授权时显示蓝色渐变占位块
- 需要授予通知使用权（否则读不到封面，但主题仍正常显示占位块）：
  `adb shell cmd notification allow_listener com.xlsyn.pillmask/com.xlsyn.pillmask.MusicListenerService`
- 缩略图 ThemeThumbView 按样式分别绘制：地图主题=深蓝路网+药丸透明孔；纯白主题=白胶囊+黑 Apple 标+蓝色封面小块

**青绿主题（id = teal，style = STYLE_TEAL）** —— 第 3 个主题：
- 孔外纯黑、孔内青绿不透明（纵向渐变 #0E7B7E → #084F54，色值在 `Themes.TEAL.pillColorTop/Bottom`）
- 去掉 Apple 标志与 “CarPlay Ultra” 字样，药丸内只剩封面
- 药丸边缘增加 2.4dp 青绿细亮线（#5CE5D8）+ 12dp 渐变光晕：左右两端最亮、上下边最淡（0.15/0.50/1.00/0.50/0.15 纵向渐变，强度系数 120；边框/光晕本身再做颜色渐变：顶部暗青 #1C5F63 → 中部亮青 #7CF7E8 → 底部暗青 #1C5F63）
- 右侧封面方块移到药丸正中、边长 = 药丸宽 × 0.230（约 380px @1920p，比纯白主题的 0.170 更大），圆角 0.15×边长；仍走 2s 轮询网易云封面
- 缩略图：青绿胶囊 + 居中蓝色封面小块

**壁纸主题（id = wallpaper，style = STYLE_WALLPAPER）** —— 第 4 个主题：
- 药丸内部铺用户提供的壁纸 `res/drawable-nodpi/wallpaper.jpg`（center-crop 填满胶囊），无 Apple 标志与文字
- 边框/光晕颜色从壁纸采样：运行时在壁纸纵向 5 个位置各取一段横向平均色（并向白色混合 28% 提亮），用作 2.4dp 细线与 12dp 光晕的渐变色，亮度系数 0.15/0.50/1.00/0.50/0.15（左右浓、上下淡）
- 封面方块移到右侧并缩小：边长 = 药丸宽 × 0.130（约 215px @1920p），中心距药丸右缘 0.150×药丸宽，圆角 0.18×边长；仍走 2s 轮询网易云封面
- 缩略图：壁纸胶囊 + 右侧蓝色封面小块

**地图音乐主题（id = mapmusic，style = STYLE_MAP_MUSIC）** —— 第 5 个主题：
- 完全继承地图主题的透明孔 + 细亮线 + 渐变光晕（0.7dp #1E9AC9，7dp 光晕）
- 药丸右侧只显示网易云音乐封面（圆角方块）：边长 = 药丸宽 × 0.180，中心距药丸右缘 0.150×药丸宽，圆角 0.18×边长；无深色卡片、无歌名/歌手文字
- 封面 center-crop，随 NowPlaying 2s 轮询刷新
- 缩略图：地图缩略图 + 右侧迷你封面方块

**紫色心情（id = purple，style = STYLE_PURPLE）** —— 第 6 个主题：
- 药丸底色取自用户参考图 `#422D66`，**斜向渐变**：左上正常 → 右下明显更暗 `#140E26`（`diagonalFill=true`），斜 45° 过渡
- 参考青绿主题：2.4dp 紫色细线 + 12dp 渐变光晕（左右两端亮紫 #B388FF、上下边暗紫 #4C3B7A 并淡出）
- 无标志文字；封面方块放右侧（边长 = 药丸宽 × 0.170，中心距右缘 0.150×药丸宽），2s 轮询网易云封面
- `Themes.Theme.horizontalFill` 控制底色是否横向渐变；缩略图同步紫色横向渐变 + 右侧封面小块

## 主题DIY（v3.0 新增）
- DIY 开关：开启后 DIY 遮罩覆盖当前主题渲染
- 药丸上下左右边距 + 光晕：同一行五列（左/上/右/下/光晕），每列「− 数值 +」点击加减；边距步进 1%（0%~45% 屏宽/屏高），光晕步进 1dp（0~30dp，0=关，左右亮上下淡）
- 光晕颜色：默认「跟随内部颜色」RGB（内部无 RGB 时青蓝 #35C8FF 兜底）；点击「光晕颜色」色块可独立选色（色盘/透明度/常用色），对话框「跟随内部颜色」可恢复自动；广播参数 `diy_glow_color`
- 遮罩形状：药丸 / 长方形 / 全屏 / 纯色（纯色=整屏内部颜色铺满，支持渐变）
- 同一行七列：内部颜色 / 外部颜色 / 光晕颜色 / 内部显示地图 / 外部显示地图 / 内部显示壁纸 / 外部显示壁纸；点颜色打开色盘（12×5 色相明度格）+ 透明度「− 数值 +」点击加减（步进 5）+ 常用颜色 + 6 组推荐渐变色（仅内部/外部颜色），支持两色渐变（inner_color2 / outer_color2）
- 外遮罩只覆盖「药丸之外」的环形区域（EVEN_ODD 挖孔），孔内不被外层颜色/壁纸覆盖；「内部显示地图」= 跳过内部色/壁纸填充，孔内直接透出底层（如高德地图）；「外部显示地图」= 跳过外层环形遮罩，孔外透出底层；「内部/外部显示壁纸」= 对应区域用上传壁纸 center-crop 铺满；同一区域地图优先、其次壁纸、其次颜色/渐变
- 选色交互：透明度初始为 0（透明）且未手动调过透明度时，点色盘/常用色自动置 255 不透明，避免“选了颜色看起来没变”；预览与色块对半透明色叠浅灰底显示；确认后立即刷新主界面色块与文字
- 左中右三部件：每个可选 无 / 速度 / 挡位 / 音乐，并有独立缩放 0.4x~2.5x；车速/挡位可在界面设置，音乐部件显示当前播放封面
- 扫码上传壁纸：点击后生成二维码并启动本地 HTTP 服务（http://<设备IP>:8899/），手机同网扫码上传图片，自动保存为 DIY 壁纸；可清除壁纸
- 配置存储：SharedPreferences `pillmask_diy`；广播 `com.xlsyn.pillmask.action.CONFIG` 支持 `diy_*` 参数即时更新

## 音乐封面（v3.0 扩展）
支持爱趣听（`com.tencent.wecarflow`）、QQ音乐（`com.tencent.qqmusic`）、汽水音乐（`com.luna.music`）、网易云音乐（`com.netease.cloudmusic` / `.iot`）、酷我音乐（`cn.kuwo.player` / `cn.kuwo.kwmusiccar`）、酷狗音乐（`com.kugou.android` / `.lite`）。
优先读取 MediaSession 元数据封面/URI，失败时扫描对应 App 的本地图片缓存（需“所有文件访问权限”）。

新增主题：在 `Themes.ALL` 追加一个 `Themes.Theme` 即可，主界面「我的主题」卡片会自动多出一行（带迷你缩略图与蓝色 ✓）。选中主题保存在 prefs `theme_id`；切换主题时会清掉临时调参覆盖值。

## 界面（iOS 风格，无运行日志）

- 大标题 `CarPlay Ultra主题` + 分组圆角卡片（#F2F2F7 背景 / 白色卡片 / #007AFF 主色）
- **我的主题**：地图主题（缩略图 + 名称 + 描述 + ✓）
- **状态**：运行状态（橙点 需要悬浮窗权限 / 绿点 运行中 / 灰点 未运行）、显示屏幕（如 `叠加视图 #1 · 1920×720`）
- **控制**：`启动`（蓝底白字）、`关闭`（红字）、`悬浮窗权限设置`（› 跳系统页）、`通知使用权`（读取网易云音乐封面，右侧实时显示 已授权/未授权，点击跳系统"通知使用权"设置页）、`开机自启动`（iOS 风格开关）
- 授权检测：`Settings.Secure "enabled_notification_listeners"` 包含本包名即视为已授权，1s 刷新一次；授权后 NowPlaying 轮询自动恢复读取封面

## v4.0 新增（相对 v3.0）
- 软件改名：中文「安卓车辆CarPlayUltre风格动态壁纸工具」/ 英文「Android Car CarPlayUltra Live Wallpaper Tool」，版本号 4.0（versionCode 5），描述：支持所有多屏安卓车机，比如可以将高德地图显示到驾驶屏的车机
- 「外部壁纸显示」后增加「外部壁纸光晕」开关（`glow_on_outer_wallpaper`）：外部显示壁纸时是否仍叠加边缘光晕
- 小部件增加上下左右调节：每个部件独立 X/Y 偏移（步进 2% 药丸宽/高，X −45%~45%、Y −35%~35%），保存为 `offx_*` / `offy_*`
- 小部件增加「自定义文字」类型（`W_TEXT=5`）：左/中/右各一段文字（`text_left/center/right`），点击部件文字区输入，颜色取「图标颜色」，单行自适应缩放
- 增加视频壁纸功能：上传视频（mp4/webm/3gp，≤5 个）→ 底层壁纸窗口用 TextureView + MediaPlayer 全屏 center-crop 循环播放（多段自动轮换）；开启后内部区域透明透出视频，可选「视频壁纸」开关
- 扫码上传图片/视频各最多 5 个（应用私有目录 `files/uploads/`，超出自动清理旧文件）；二维码弹窗改为 ScrollView 自适应高度、二维码边长 `min(220dp, 屏宽×60%)`
- IP 取值逻辑优先 `WifiManager`（`getConnectionInfo().getIpAddress()`），失败再网卡枚举
- 投屏层级：`投屏层级` 卡片提供「↓ 下沉 / ↑ 上浮」与「触摸优先级」开关；广播 `ACTION_LAYER`（`layer_level` 0/1/2 或 `mode=up|down`）；两个叠加窗口（遮罩层 PillMask + 底层壁纸 PillMaskWallpaper），上浮层时隐藏壁纸层；触摸优先级开启后长按 0.8s 可切换
- 「我的主题」6 个主题横向 1 行显示；上方新增「桌面」「退出」「保存风格」按钮
- 自定义风格保存：5 个槽位（风格1~风格5），点击槽位选槽 → 保存当前全部 DIY 配置 / 应用；长按风格按钮也可选择应用（`DiyConfig.saveStyle/applyStyle`，prefs 键 `style_<slot>_*`）
- 修复：视频层读取 SharedPreferences 用错 key（应为 Context key / 统一走 DiyConfig）；TextureView 子类化导致部分 ROM 不建立 SurfaceTexture → 改为普通 TextureView 实例

## 实现要点

1. `PillMaskService` 前台服务：`DisplayManager.getDisplays()` 找 `displayId != 0` 的副屏（优先名字含 叠加/overlay/virtual/副屏/secondary，或用 `target_display_id` 指定）→ `createDisplayContext(display)` 取该屏 `WindowManager` → 挂全屏 `TYPE_APPLICATION_OVERLAY`(2038) 窗口（`TRANSLUCENT`、`NOT_FOCUSABLE|NOT_TOUCHABLE|NOT_TOUCH_MODAL|LAYOUT_IN_SCREEN|LAYOUT_NO_LIMITS`）。
2. `PillMaskView`：`Path` EVEN_ODD（整屏矩形 - 药丸圆角矩形）画纯黑留透明孔；光晕用 `LinearGradient` 纵向渐变 + 12 层描边；核心亮线整圈均匀。
3. `BootReceiver`：开机广播（BOOT_COMPLETED / QUICKBOOT_POWERON / MY_PACKAGE_REPLACED）时，若 `boot_autostart=true` 且有悬浮窗权限则拉起服务。
4. 仅首次打开应用时自动启动遮罩；之后由「启动 / 关闭」按钮控制。

## 安装与启动

```bash
adb install -r dist/HavalTank_CarPlayUltra_v3.0.apk
adb shell cmd appops set com.xlsyn.pillmask SYSTEM_ALERT_WINDOW allow
adb shell am start -n com.xlsyn.pillmask/.MainActivity
```

## 调试用广播（界面不展示）

```bash
am broadcast -a com.xlsyn.pillmask.action.CONFIG --ef w_ratio 0.86 --ef h_ratio 0.80 --ef ring_dp 0.7 --ef glow_dp 7
am broadcast -a com.xlsyn.pillmask.action.CONFIG --es theme_id map          # 切主题
am broadcast -a com.xlsyn.pillmask.action.CONFIG --ez reset true            # 清临时调参，回到主题默认
am broadcast -a com.xlsyn.pillmask.action.STOP                              # 停止遮罩
```

## 构建

```bash
python build.py
```

纯命令行：`aapt2 compile/link → javac → d8 → zipalign → apksigner`（无需 Gradle；工程目录含中文，脚本先复制到 `%TEMP%\pillmask_build` 再构建；targetSdk≥30 时 resources.arsc 必须 STORED 且 4 字节对齐）。
