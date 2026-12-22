package com.xlsyn.pillmask;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;

/**
 * 开机自启动：仅当用户在应用内打开「开机自启动」开关时才拉起遮罩服务。
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }
        String action = intent.getAction();
        boolean shouldBoot = Intent.ACTION_BOOT_COMPLETED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action);
        if (!shouldBoot) {
            return;
        }
        SharedPreferences sp = context.getSharedPreferences(Themes.PREFS, Context.MODE_PRIVATE);
        if (!sp.getBoolean("boot_autostart", false)) {
            return;
        }
        if (!Settings.canDrawOverlays(context)) {
            return;
        }
        try {
            Intent svc = new Intent(context, PillMaskService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(svc);
            } else {
                context.startService(svc);
            }
        } catch (Throwable ignored) {
        }
    }
}
