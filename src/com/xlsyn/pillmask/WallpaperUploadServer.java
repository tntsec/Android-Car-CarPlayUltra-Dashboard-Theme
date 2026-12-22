package com.xlsyn.pillmask;

import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Enumeration;

/** 本地 HTTP 上传服务：手机扫码后打开页面，上传图片 / 视频壁纸（各最多 5 个）并自动应用 */
public final class WallpaperUploadServer {

    private static final String TAG = "WallpaperUpload";
    private static final int PORT = 8899;
    public static final int MAX_IMAGES = 5;
    public static final int MAX_VIDEOS = 5;
    private static volatile WallpaperUploadServer instance;

    private final Context app;
    private final Handler main;
    private ServerSocket server;
    private Thread thread;
    private volatile boolean running;
    private String ip = "";

    private WallpaperUploadServer(Context context) {
        app = context.getApplicationContext();
        main = new Handler(Looper.getMainLooper());
    }

    public static WallpaperUploadServer get(Context context) {
        if (instance == null) {
            synchronized (WallpaperUploadServer.class) {
                if (instance == null) {
                    instance = new WallpaperUploadServer(context);
                }
            }
        }
        return instance;
    }

    public synchronized void start() {
        if (running) {
            return;
        }
        ip = detectIp(app);
        running = true;
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    server = new ServerSocket(PORT);
                    Log.i(TAG, "listening on " + ip + ":" + PORT);
                    while (running) {
                        Socket s = server.accept();
                        handle(s);
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "server stopped: " + t);
                }
            }
        }, "wallpaper-upload");
        thread.setDaemon(true);
        thread.start();
    }

    public synchronized void stop() {
        running = false;
        try {
            if (server != null) {
                server.close();
            }
        } catch (Throwable ignored) {
        }
        server = null;
        thread = null;
    }

    public String getUrl() {
        if (ip.length() == 0) {
            ip = detectIp(app);
        }
        return "http://" + ip + ":" + PORT + "/";
    }

    /** IP 取值：先 WifiManager，再 NetworkInterface 网卡枚举，最后 127.0.0.1 */
    @SuppressWarnings("deprecation")
    public static String detectIp(Context context) {
        try {
            if (context != null) {
                WifiManager wm = (WifiManager) context.getApplicationContext()
                        .getSystemService(Context.WIFI_SERVICE);
                if (wm != null) {
                    WifiInfo info = wm.getConnectionInfo();
                    if (info != null) {
                        int addr = info.getIpAddress();
                        if (addr != 0) {
                            String s = String.format("%d.%d.%d.%d", addr & 0xFF,
                                    (addr >> 8) & 0xFF, (addr >> 16) & 0xFF, (addr >> 24) & 0xFF);
                            if (!s.startsWith("0.")) {
                                return s;
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en != null && en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                if (ni.isLoopback() || !ni.isUp()) {
                    continue;
                }
                Enumeration<InetAddress> ia = ni.getInetAddresses();
                while (ia.hasMoreElements()) {
                    InetAddress a = ia.nextElement();
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) {
                        String host = a.getHostAddress();
                        if (host != null && !host.startsWith("127.")) {
                            return host;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return "127.0.0.1";
    }

    public static File uploadsDir(Context c) {
        File dir = new File(c.getFilesDir(), "uploads");
        if (!dir.isDirectory()) {
            dir.mkdirs();
        }
        return dir;
    }

    private static boolean isVideoName(String name) {
        String n = name.toLowerCase();
        return n.endsWith(".mp4") || n.endsWith(".webm") || n.endsWith(".3gp") || n.endsWith(".mkv");
    }

    private static boolean isImageName(String name) {
        String n = name.toLowerCase();
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png")
                || n.endsWith(".webp") || n.endsWith(".bmp") || n.endsWith(".gif");
    }

    private static File[] listByType(Context c, boolean video) {
        File[] fs = uploadsDir(c).listFiles();
        if (fs == null) {
            return new File[0];
        }
        Arrays.sort(fs, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(a.lastModified(), b.lastModified());
            }
        });
        java.util.List<File> out = new java.util.ArrayList<File>();
        for (File f : fs) {
            String n = f.getName().toLowerCase();
            boolean isV = n.startsWith("video_");
            if (video == isV) {
                out.add(f);
            }
        }
        return out.toArray(new File[0]);
    }

    /** 清理超过上限的旧上传（各保留最新 MAX_IMAGES / MAX_VIDEOS 个） */
    private static void trimUploads(Context c, boolean video) {
        File[] fs = listByType(c, video);
        int max = video ? MAX_VIDEOS : MAX_IMAGES;
        int remove = fs.length - max;
        for (int i = 0; i < remove; i++) {
            // 删除最旧的
            fs[i].delete();
        }
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(15000);
            InputStream in = s.getInputStream();
            StringBuilder head = new StringBuilder();
            int prev = -1;
            int cur;
            while ((cur = in.read()) != -1) {
                head.append((char) cur);
                if (prev == '\r' && cur == '\n' && head.length() >= 4) {
                    String tail = head.substring(head.length() - 4);
                    if (tail.equals("\r\n\r\n")) {
                        break;
                    }
                }
                prev = cur;
                if (head.length() > 16384) {
                    break;
                }
            }
            String[] headLines = head.toString().split("\r\n");
            String request = headLines.length > 0 ? headLines[0] : "";
            int length = 0;
            String contentType = "";
            for (String line : headLines) {
                String low = line.toLowerCase();
                if (low.startsWith("content-length:")) {
                    length = Integer.parseInt(line.substring(line.indexOf(':') + 1).trim());
                } else if (low.startsWith("content-type:")) {
                    contentType = line.substring(line.indexOf(':') + 1).trim();
                }
            }
            if (request.startsWith("POST /upload")) {
                // 通过 Content-Type 判断图片/视频（前端用 application/octet-stream 并带 ?kind=video|image）
                boolean video = request.contains("kind=video")
                        || contentType.toLowerCase().startsWith("video/");
                if (request.contains("kind=image")) {
                    video = false;
                }
                byte[] body = new byte[length];
                int off = 0;
                while (off < length) {
                    int n = in.read(body, off, length - off);
                    if (n < 0) {
                        break;
                    }
                    off += n;
                }
                File dir = uploadsDir(app);
                String ext = ".jpg";
                if (video) {
                    ext = ".mp4";
                    String low = contentType.toLowerCase();
                    if (low.contains("webm")) ext = ".webm";
                    else if (low.contains("3gp")) ext = ".3gp";
                    else if (low.contains("matroska") || low.contains("mkv")) ext = ".mkv";
                } else {
                    String low = contentType.toLowerCase();
                    if (low.contains("png")) ext = ".png";
                    else if (low.contains("webp")) ext = ".webp";
                }
                String prefix = video ? "video_" : "img_";
                File f = new File(dir, prefix + System.currentTimeMillis() + ext);
                FileOutputStream fos = new FileOutputStream(f);
                fos.write(body, 0, off);
                fos.close();
                trimUploads(app, video);
                String resultPath = f.getAbsolutePath();
                if (video) {
                    // 上传视频 = 开启“内部显示视频”（仅 DIY 模式且开关打开时才播放）；静音默认开
                    DiyConfig.saveString(app, "wallpaper_path", resultPath);
                    DiyConfig.saveBool(app, "inner_show_video", true);
                    DiyConfig.saveBool(app, "inner_show_wallpaper", false);
                    DiyConfig.saveBool(app, "inner_show_map", false);
                    DiyConfig.saveBool(app, "video_mute", true);
                } else {
                    DiyConfig.saveString(app, "wallpaper_path", resultPath);
                    DiyConfig.saveBool(app, "inner_show_wallpaper", true);
                    DiyConfig.saveBool(app, "inner_show_map", false);
                }
                DiyConfig.get(app).load(app);
                send(s, 200, "OK", "text/plain; charset=UTF-8");
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        Intent i = new Intent(PillMaskService.ACTION_CONFIG);
                        i.setPackage(app.getPackageName());
                        i.putExtra("diy_reload", true);
                        app.sendBroadcast(i);
                    }
                });
                Log.i(TAG, (video ? "video" : "image") + " saved " + off + " bytes -> " + f.getAbsolutePath());
            } else if (request.startsWith("GET /upload")) {
                String body = buildPageJson();
                send(s, 200, body, "application/json; charset=UTF-8");
            } else {
                send(s, 200, page(), "text/html; charset=UTF-8");
            }
        } catch (Throwable t) {
            Log.w(TAG, "handle failed: " + t);
        } finally {
            try {
                s.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private String buildPageJson() {
        StringBuilder sb = new StringBuilder();
        File[] imgs = listByType(app, false);
        File[] vids = listByType(app, true);
        sb.append("{\"images\":").append(imgs.length).append(",\"videos\":").append(vids.length)
                .append(",\"maxImages\":").append(MAX_IMAGES).append(",\"maxVideos\":").append(MAX_VIDEOS).append("}");
        return sb.toString();
    }

    private static void send(Socket s, int code, String body, String contentType) throws Exception {
        byte[] b = body.getBytes("UTF-8");
        OutputStream os = s.getOutputStream();
        String status = code == 200 ? "OK" : "ERROR";
        String ctype = contentType != null ? contentType : "text/html; charset=UTF-8";
        String head = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Type: " + ctype + "\r\n"
                + "Content-Length: " + b.length + "\r\n"
                + "Connection: close\r\n\r\n";
        os.write(head.getBytes("UTF-8"));
        os.write(b);
        os.flush();
    }

    private String page() {
        return "<!DOCTYPE html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width'>"
                + "<title>CarPlayUltra 仪表盘主题上传</title><style>"
                + "body{font-family:system-ui;background:#0b0f16;color:#fff;padding:24px;text-align:center}"
                + "h1{font-size:22px;margin-bottom:4px}h2{font-size:15px;font-weight:500;color:#9fb3c8;margin:18px 0 8px}"
                + "input{display:block;margin:12px auto;max-width:320px}"
                + "button{background:#007AFF;color:#fff;border:0;border-radius:12px;padding:12px 28px;font-size:17px;margin-top:6px}"
                + ".box{border:1px solid #223247;border-radius:14px;padding:14px;margin:12px 0}"
                + "#msg{margin-top:20px;color:#9fb3c8}pre{font-size:12px;color:#66788f}</style></head><body>"
                + "<h1>CarPlay Ultra 仪表盘主题</h1><p>Android Car CarPlayUltra Dashboard Theme</p>"
                + "<div class='box'><h2>上传图片壁纸（最多 5 张）</h2>"
                + "<input type='file' id='img' accept='image/*'>"
                + "<button onclick='upImg()'>上传图片</button></div>"
                + "<div class='box'><h2>上传视频壁纸（最多 5 个，循环播放）</h2>"
                + "<input type='file' id='vid' accept='video/*'>"
                + "<button onclick='upVid()'>上传视频</button></div>"
                + "<div id='msg'></div><pre id='cnt'></pre>"
                + "<script>function ref(){fetch('/upload').then(r=>r.text()).then(t=>{document.getElementById('cnt').innerText='已上传 图片'+t+'';});}"
                + "function up(kind){var f=kind=='video'?(document.getElementById('vid').files[0]):document.getElementById('img').files[0];"
                + "if(!f){document.getElementById('msg').innerText='请先选择文件';return;}"
                + "fetch('/upload?kind='+kind,{method:'POST',body:f,headers:{'Content-Type':kind=='video'?'video/mp4':(f.type||'image/jpeg')}}).then(r=>r.text()).then(t=>{"
                + "document.getElementById('msg').innerText='上传成功，'+(kind=='video'?'视频壁纸':'图片壁纸')+'已自动应用';ref();});}"
                + "function upImg(){up('image')}function upVid(){up('video')}ref();"
                + "</script></body></html>";
    }
}
