package com.xlsyn.pillmask;

import android.service.notification.NotificationListenerService;

/**
 * 通知监听服务（仅用于获取媒体会话）：让应用可以通过 MediaSessionManager.getActiveSessions()
 * 读取网易云音乐当前播放会话的封面 / 标题。
 * 需在系统「通知使用权」里授权，或 adb：
 *   cmd notification allow_listener com.xlsyn.pillmask/com.xlsyn.pillmask.MusicListenerService
 */
public class MusicListenerService extends NotificationListenerService {
}
