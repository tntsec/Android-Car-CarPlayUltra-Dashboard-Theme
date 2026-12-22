package com.xlsyn.pillmask;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.util.Log;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 音乐封面/歌名读取：MediaSession 优先，失败回退扫描音乐 App 本地图片缓存。
 * 支持爱趣听、QQ音乐、汽水音乐、网易云音乐、酷我音乐、酷狗音乐。
 */
public final class NowPlaying {

    private static final String TAG = "NowPlaying";

    /** 支持的应用包名（含车机版/精简版） */
    private static final String[] MUSIC_PACKAGES = {
            "com.tencent.wecarflow",       // 爱趣听（腾讯车机版）
            "com.tencent.qqmusic",         // QQ音乐
            "com.luna.music",              // 汽水音乐
            "com.netease.cloudmusic",      // 网易云音乐
            "com.netease.cloudmusic.iot",  // 网易云音乐车机版
            "cn.kuwo.player",              // 酷我音乐
            "cn.kuwo.kwmusiccar",          // 酷我音乐车机版
            "com.kugou.android",           // 酷狗音乐
            "com.kugou.android.lite"       // 酷狗音乐概念版
    };

    public static volatile Bitmap cover = null;
    public static volatile String title = "";
    public static volatile String artist = "";
    public static volatile String appName = "";
    public static volatile String lastKey = "";
    private static String cacheSig = null;

    private NowPlaying() {
    }

    public static synchronized void refresh(Context context) {
        if (context == null) {
            return;
        }
        Context app = context.getApplicationContext();
        if (app == null) {
            app = context;
        }
        try {
            MediaSessionManager msm = (MediaSessionManager) app.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm == null) {
                return;
            }
            ComponentName cn = new ComponentName(app, MusicListenerService.class);
            List<MediaController> list = msm.getActiveSessions(cn);
            MediaController target = null;
            int bestScore = -1;
            if (list != null) {
                for (MediaController c : list) {
                    String pkg = c.getPackageName();
                    if (pkg == null) {
                        continue;
                    }
                    MediaMetadata md = c.getMetadata();
                    PlaybackState ps = c.getPlaybackState();
                    boolean playing = ps != null && ps.getState() == PlaybackState.STATE_PLAYING;
                    boolean known = isMusicPackage(pkg);
                    boolean hasMeta = md != null && md.getString(MediaMetadata.METADATA_KEY_TITLE) != null;
                    int score = (known ? 100 : 0) + (playing ? 10 : 0) + (hasMeta ? 1 : 0);
                    if (score > bestScore) {
                        bestScore = score;
                        target = c;
                    }
                }
            }
            if (target == null) {
                clearAll();
                return;
            }
            String pkg = target.getPackageName();
            MediaMetadata md = target.getMetadata();
            String t = md == null ? null : md.getString(MediaMetadata.METADATA_KEY_TITLE);
            String a = md == null ? null : md.getString(MediaMetadata.METADATA_KEY_ARTIST);
            String al = md == null ? null : md.getString(MediaMetadata.METADATA_KEY_ALBUM);
            String key = (pkg == null ? "unknown" : pkg) + "|" + t + "|" + a + "|" + al;

            Bitmap bmp = null;
            if (md != null) {
                bmp = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (bmp == null) {
                    bmp = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
                }
                if (bmp == null && md.getDescription() != null) {
                    bmp = md.getDescription().getIconBitmap();
                }
                if (bmp == null) {
                    String uri = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI);
                    if (uri == null) {
                        uri = md.getString(MediaMetadata.METADATA_KEY_ART_URI);
                    }
                    if (uri != null) {
                        try (InputStream is = app.getContentResolver().openInputStream(Uri.parse(uri))) {
                            if (is != null) {
                                bmp = BitmapFactory.decodeStream(is);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            if (bmp == null) {
                bmp = latestCoverFromCache(app, pkg);
            }
            if (key.equals(lastKey) && cover != null && bmp == null) {
                return;
            }
            lastKey = key;
            cover = bmp;
            title = t == null ? "" : t;
            artist = a == null ? "" : a;
            appName = labelForPackage(pkg);
            Log.i(TAG, "now playing " + appName + " key=" + key
                    + " cover=" + (bmp != null ? (bmp.getWidth() + "x" + bmp.getHeight()) : "null"));
        } catch (SecurityException e) {
            if (!"none".equals(lastKey)) {
                clearAll();
                Log.w(TAG, "refresh needs notification listener permission: " + e);
            }
        } catch (Throwable t) {
            Log.w(TAG, "refresh failed: " + t);
        }
    }

    private static void clearAll() {
        lastKey = "none";
        cover = null;
        title = "";
        artist = "";
        appName = "";
        cacheSig = null;
    }

    private static boolean isMusicPackage(String pkg) {
        if (pkg == null) {
            return false;
        }
        for (String p : MUSIC_PACKAGES) {
            if (pkg.equals(p) || pkg.startsWith(p)) {
                return true;
            }
        }
        return false;
    }

    private static String labelForPackage(String pkg) {
        if (pkg == null) {
            return "音乐";
        }
        if (pkg.contains("wecarflow")) return "爱趣听";
        if (pkg.contains("qqmusic")) return "QQ音乐";
        if (pkg.contains("luna.music")) return "汽水音乐";
        if (pkg.contains("netease")) return "网易云音乐";
        if (pkg.contains("kuwo")) return "酷我音乐";
        if (pkg.contains("kugou")) return "酷狗音乐";
        return "音乐";
    }

    /** 扫描音乐 App 本地图片缓存，取最新修改的图片解码为封面（.cnt 可能是 WebP/JPEG） */
    private static Bitmap latestCoverFromCache(Context app, String pkg) {
        try {
            List<File> roots = new ArrayList<File>();
            if (pkg != null && pkg.length() > 0) {
                roots.add(new File("/sdcard/Android/data/" + pkg + "/cache"));
                roots.add(new File("/sdcard/Android/data/" + pkg + "/files"));
            }
            if (roots.isEmpty()) {
                for (String p : MUSIC_PACKAGES) {
                    roots.add(new File("/sdcard/Android/data/" + p + "/cache"));
                }
            }
            List<File> files = new ArrayList<File>();
            for (File r : roots) {
                collectImages(r, files, 0);
            }
            if (files.isEmpty()) {
                return null;
            }
            Collections.sort(files, new java.util.Comparator<File>() {
                @Override
                public int compare(File a, File b) {
                    long diff = b.lastModified() - a.lastModified();
                    return diff > 0 ? 1 : (diff < 0 ? -1 : 0);
                }
            });
            for (int i = 0; i < Math.min(8, files.size()); i++) {
                File f = files.get(i);
                if (f.length() < 100) {
                    continue;
                }
                String sig = f.getAbsolutePath() + "|" + f.lastModified() + "|" + f.length();
                if (sig.equals(cacheSig)) {
                    return cover;
                }
                Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
                if (b != null) {
                    cacheSig = sig;
                    return b;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void collectImages(File dir, List<File> out, int depth) {
        if (dir == null || depth > 7 || out.size() > 8000) {
            return;
        }
        File[] list = dir.listFiles();
        if (list == null) {
            return;
        }
        for (File f : list) {
            if (f.isDirectory()) {
                collectImages(f, out, depth + 1);
            } else {
                String n = f.getName().toLowerCase();
                if (n.endsWith(".cnt") || n.endsWith(".jpg") || n.endsWith(".jpeg")
                        || n.endsWith(".png") || n.endsWith(".webp")) {
                    out.add(f);
                }
            }
        }
    }
}
