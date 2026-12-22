package com.xlsyn.pillmask;

/** 媒体文件类型判断工具 */
public final class MediaUtil {
    private MediaUtil() {
    }

    public static boolean isVideoPath(String path) {
        if (path == null) {
            return false;
        }
        String p = path.toLowerCase();
        return p.endsWith(".mp4") || p.endsWith(".webm") || p.endsWith(".3gp") || p.endsWith(".mkv");
    }

    public static boolean isImagePath(String path) {
        if (path == null) {
            return false;
        }
        String p = path.toLowerCase();
        return p.endsWith(".jpg") || p.endsWith(".jpeg") || p.endsWith(".png")
                || p.endsWith(".webp") || p.endsWith(".bmp") || p.endsWith(".gif");
    }
}
