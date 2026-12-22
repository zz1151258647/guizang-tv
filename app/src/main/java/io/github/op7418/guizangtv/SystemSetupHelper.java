package io.github.op7418.guizangtv;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Safe, non-root settings helpers for Accessibility guard and BootStart recovery. */
final class SystemSetupHelper {
    private static final String PREFS = "system-setup";
    private static final String KEY_AUTO_HEAL = "auto_heal";

    private SystemSetupHelper() { }

    static boolean shouldAutoHeal(boolean autoHealEnabled, boolean featureEnabled, boolean hasPermission) {
        return autoHealEnabled && featureEnabled && hasPermission;
    }

    static boolean isAutoHealEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_HEAL, true);
    }

    static boolean setAutoHealEnabled(Context context, boolean enabled) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_AUTO_HEAL, enabled).commit();
    }

    static String normalizeComponent(String component) {
        if (component == null) return "";
        String trimmed = component.trim();
        int slash = trimmed.indexOf('/');
        if (slash <= 0 || slash >= trimmed.length() - 1) return trimmed;
        String pkg = trimmed.substring(0, slash).trim();
        String cls = trimmed.substring(slash + 1).trim();
        if (cls.startsWith(".")) {
            cls = pkg + cls;
        }
        return pkg + "/" + cls;
    }

    static String mergeAccessibilityService(String existing, String targetComponent) {
        String targetNorm = normalizeComponent(targetComponent);
        List<String> entries = new ArrayList<>();
        Set<String> seenNorm = new LinkedHashSet<>();

        if (existing != null && !existing.isEmpty()) {
            for (String token : existing.split(":")) {
                String trimmed = token.trim();
                if (trimmed.isEmpty() || "null".equalsIgnoreCase(trimmed)) continue;
                String norm = normalizeComponent(trimmed);
                if (!seenNorm.contains(norm)) {
                    seenNorm.add(norm);
                    entries.add(trimmed);
                }
            }
        }
        if (targetComponent != null && !targetComponent.trim().isEmpty() && !seenNorm.contains(targetNorm)) {
            entries.add(targetComponent.trim());
        }
        return String.join(":", entries);
    }

    static String removeAccessibilityService(String existing, String targetComponent) {
        if (existing == null || existing.isEmpty()) return "";
        String targetNorm = normalizeComponent(targetComponent);
        List<String> entries = new ArrayList<>();
        for (String token : existing.split(":")) {
            String trimmed = token.trim();
            if (trimmed.isEmpty() || "null".equalsIgnoreCase(trimmed)) continue;
            if (!normalizeComponent(trimmed).equals(targetNorm)) {
                entries.add(trimmed);
            }
        }
        return String.join(":", entries);
    }

    static String guardComponentName(Context context) {
        return new ComponentName(context, HomeGuardService.class).flattenToString();
    }

    static boolean hasWriteSecureSettings(Context context) {
        return context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    static boolean hasWriteSettings(Context context) {
        return Settings.System.canWrite(context);
    }

    static boolean enableAccessibilityGuard(Context context) {
        if (!hasWriteSecureSettings(context)) return false;
        try {
            String current = Settings.Secure.getString(
                    context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            String merged = mergeAccessibilityService(current, guardComponentName(context));
            boolean okServices = Settings.Secure.putString(
                    context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, merged);
            boolean okEnabled = Settings.Secure.putInt(
                    context.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            return okServices && okEnabled;
        } catch (RuntimeException error) {
            return false;
        }
    }

    static boolean configureBootStart(Context context) {
        if (!hasWriteSettings(context)) return false;
        try {
            boolean okApp = Settings.System.putString(
                    context.getContentResolver(), "start_3rd_app", context.getPackageName());
            boolean okAuto = Settings.System.putInt(
                    context.getContentResolver(), "boot_auto_play", 0);
            return okApp && okAuto;
        } catch (RuntimeException error) {
            return false;
        }
    }

    static String applyRecommendedSetup(Context context) {
        boolean guardOk = enableAccessibilityGuard(context);
        if (guardOk) {
            HomeGuardService.setGuardEnabled(context, true);
        }
        boolean bootOk = XiaomiControls.bootStartSupported() && configureBootStart(context);
        if (bootOk) {
            BootStart.setEnabled(context, true);
        }

        if (guardOk && bootOk) {
            return "已一键开启主页键守护与开机自动进入";
        }
        if (guardOk) {
            return "主页键守护已开启；开机配置需授权 WRITE_SETTINGS";
        }
        if (bootOk) {
            return "开机已配置；主页键守护需先通过 ADB 授予 WRITE_SECURE_SETTINGS";
        }
        return "请先通过 ADB 授予 WRITE_SECURE_SETTINGS / WRITE_SETTINGS 权限";
    }

    static String summaryStatus(Context context) {
        boolean guardReady = HomeGuardService.isGuardEnabled(context)
                && HomeGuardService.isServiceEnabled(context);
        boolean bootReady = !XiaomiControls.bootStartSupported()
                || (BootStart.enabled(context) && context.getPackageName().equals(
                        Settings.System.getString(context.getContentResolver(), "start_3rd_app")));
        if (guardReady && bootReady) return "已就绪";
        if (!hasWriteSecureSettings(context) && !hasWriteSettings(context)) {
            return "需一次性 ADB 授权";
        }
        return "守护或开机未开启，点击一键恢复";
    }

    static void healIfNeeded(Context context) {
        boolean autoHeal = isAutoHealEnabled(context);
        if (shouldAutoHeal(
                autoHeal,
                HomeGuardService.isGuardEnabled(context) && !HomeGuardService.isServiceEnabled(context),
                hasWriteSecureSettings(context))) {
            enableAccessibilityGuard(context);
        }
        if (shouldAutoHeal(
                autoHeal,
                XiaomiControls.bootStartSupported() && BootStart.enabled(context),
                hasWriteSettings(context))) {
            String current = Settings.System.getString(context.getContentResolver(), "start_3rd_app");
            if (!context.getPackageName().equals(current)) {
                try {
                    Settings.System.putString(
                            context.getContentResolver(), "start_3rd_app", context.getPackageName());
                } catch (RuntimeException ignored) {
                }
            }
        }
    }
}
