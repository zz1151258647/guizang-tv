package io.github.op7418.guizangtv;

/** Pure decision logic for optional Home-key guard without disabling stock launcher. */
final class HomeGuardPolicy {
    static final long REDIRECT_COOLDOWN_MS = 800L;
    static final long STOCK_HOME_GRACE_MS = 2000L;
    static final int KEYCODE_HOME = 3;
    static final int KEYCODE_BACK = 4;

    private HomeGuardPolicy() { }

    static boolean isTrackableActivityClass(CharSequence packageName, CharSequence className) {
        if (packageName == null || className == null) return false;
        String pkg = packageName.toString();
        String cls = className.toString();
        if (pkg.isEmpty() || cls.isEmpty()) return false;
        if (cls.startsWith("android.widget.") || cls.startsWith("android.view.")) return false;
        if (cls.contains("Popup") || cls.contains("Toast") || cls.contains("Dialog") || cls.contains("ProgressBar")) {
            return false;
        }
        return cls.contains("Activity");
    }

    static boolean shouldHandleHomeKey(boolean guardEnabled, int keyCode) {
        return guardEnabled && keyCode == KEYCODE_HOME;
    }

    static boolean shouldRedirectOnKey(
            boolean guardEnabled,
            boolean allowStockHome,
            int keyCode,
            String lastPkg,
            String lastClass,
            long nowMs,
            long lastRedirectMs) {
        if (!guardEnabled) return false;
        if (lastRedirectMs >= 0 && nowMs >= lastRedirectMs
                && nowMs - lastRedirectMs < REDIRECT_COOLDOWN_MS) {
            return false;
        }
        if (keyCode == KEYCODE_HOME) {
            return true;
        }
        if (keyCode == KEYCODE_BACK) {
            return allowStockHome && isStockHomeWindow(lastPkg, lastClass);
        }
        return false;
    }

    static boolean isStockHomeWindow(CharSequence packageName, CharSequence className) {
        if (packageName == null || className == null) return false;
        if (!"com.mitv.tvhome".contentEquals(packageName)) return false;
        String cls = className.toString();
        return cls.contains("MainActivityUserMode") || cls.contains("MainActivity");
    }

    static boolean shouldRedirect(
            boolean guardEnabled,
            boolean allowStockHome,
            CharSequence packageName,
            CharSequence className,
            long nowMs,
            long lastRedirectMs,
            long lastStockHomeClickMs) {
        if (!guardEnabled || allowStockHome) return false;
        if (!isStockHomeWindow(packageName, className)) return false;
        if (lastRedirectMs >= 0 && nowMs >= lastRedirectMs
                && nowMs - lastRedirectMs < REDIRECT_COOLDOWN_MS) {
            return false;
        }
        if (lastStockHomeClickMs >= 0 && nowMs >= lastStockHomeClickMs
                && nowMs - lastStockHomeClickMs < STOCK_HOME_GRACE_MS) {
            return false;
        }
        return true;
    }
}
