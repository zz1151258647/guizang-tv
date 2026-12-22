package io.github.op7418.guizangtv;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;

/** Local profile verified on MiTV-MTSU0 (OS3.0.119.0.UTSMATV) and adapted for MiTV-MFFU0 (OS4.0.18.0.UFFMATV). */
final class XiaomiControls {
    private XiaomiControls() { }

    static boolean isSupportedModel(String model) {
        return "MiTV-MTSU0".equals(model) || "MiTV-MFFU0".equals(model);
    }

    static boolean isBootStartSupportedModel(String model) {
        return "MiTV-MTSU0".equals(model);
    }

    static boolean enabled() {
        return isSupportedModel(Build.MODEL);
    }

    static boolean bootStartSupported() {
        return isBootStartSupportedModel(Build.MODEL);
    }

    /**
     * Observed on MiTV-MTSU0: source 23 = HDMI 1, source 24 = HDMI 2.
     * MiTV-MFFU0 also exposes ExternalSourceActivity (HW5..HW8); input = 22 + port is pending on-device verification.
     */
    static boolean openHdmi(Context context, int port) {
        if (!enabled() || port < 1 || port > 2) return false;
        ComponentName target = new ComponentName("com.xiaomi.mitv.tvplayer",
                "com.xiaomi.mitv.tvplayer.ExternalSourceActivity");
        try {
            ActivityInfo info = context.getPackageManager().getActivityInfo(target, 0);
            if (!info.enabled || !info.exported) return false;
            if (info.permission != null
                    && context.checkSelfPermission(info.permission) != PackageManager.PERMISSION_GRANTED)
                return false;
            context.startActivity(new Intent("com.xiaomi.mitv.tvplayer.EXTSRC_PLAY")
                    .setComponent(target).putExtra("input", 22 + port)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (PackageManager.NameNotFoundException | RuntimeException unavailable) {
            android.util.Log.w("TvHome.Xiaomi", "HDMI entry unavailable", unavailable);
            return false;
        }
    }

    static Intent settings(Context context, String standardAction) {
        if (!enabled()) return new Intent(standardAction);
        String action, activity;
        if (Settings.ACTION_SETTINGS.equals(standardAction)) {
            action = "com.xiaomi.mitv.settings.SETTINGS";
            activity = ".entry.MainActivity";
        } else if (Settings.ACTION_WIFI_SETTINGS.equals(standardAction)) {
            action = "com.xiaomi.mitv.settings.WIFI_SETTINGS";
            activity = ".wifi.MitvWifiActivity";
        } else return null;
        Intent intent = new Intent(action).setComponent(ComponentName.unflattenFromString(
                "com.xiaomi.mitv.settings/" + activity));
        return intent.resolveActivity(context.getPackageManager()) != null ? intent : null;
    }

    static boolean showInputs(Context context) {
        if (!enabled()) return false;
        ComponentName receiver = new ComponentName("com.xiaomi.mitv.settings",
                "com.xiaomi.mitv.settings.SettingsBroadcastReceiver");
        try {
            ActivityInfo info = context.getPackageManager().getReceiverInfo(receiver, 0);
            if (!info.exported || !info.enabled) return false;
            if (info.permission != null
                    && context.checkSelfPermission(info.permission) != PackageManager.PERMISSION_GRANTED)
                return false;
            context.sendBroadcast(new Intent("com.xiaomi.mitv.settings.INPUTSOURCE_POPUP")
                    .setComponent(receiver));
            return true;
        } catch (PackageManager.NameNotFoundException | SecurityException unavailable) {
            return false;
        }
    }

    static String label(String pkg, String original) {
        if (!enabled()) return original;
        switch (pkg) {
            case "com.xiaodianshi.tv.yst": return "哔哩哔哩";
            case "com.xiaomi.mitv.smartshare": return "小米投屏";
            case "com.mitv.gallery": return "相册";
            case "com.mitv.tvhome": return "小米桌面";
            case "com.visionmpv.tv": return "视界";
            case "dev.frost819.newbv": return "B站";
            case "com.github.mytv.dv": return "抖音";
            case "com.gitv.dvb.live": return "宽带电视";
            case "com.github.metacubex.clash.meta": return "Clash";
            default: return original;
        }
    }

    static boolean startStockHome(Context context, ComponentName component) {
        if (!enabled() || !"com.mitv.tvhome".equals(component.getPackageName())) return false;
        // The public MAIN alias is exported without HOME_STATE. The directly enumerated
        // MainActivityUserMode target requires Xiaomi's signature permission on this firmware.
        ComponentName alias = new ComponentName("com.mitv.tvhome", "com.mitv.tvhome.MainActivity");
        try {
            ActivityInfo info = context.getPackageManager().getActivityInfo(alias, 0);
            if (!info.enabled || !info.exported) return false;
            if (info.permission != null
                    && context.checkSelfPermission(info.permission) != PackageManager.PERMISSION_GRANTED)
                return false;
            context.startActivity(new Intent(Intent.ACTION_MAIN).setComponent(alias)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            return true;
        } catch (PackageManager.NameNotFoundException | RuntimeException unavailable) {
            android.util.Log.w("TvHome.Xiaomi", "Public Xiaomi Home entry unavailable", unavailable);
            return false;
        }
    }
}
