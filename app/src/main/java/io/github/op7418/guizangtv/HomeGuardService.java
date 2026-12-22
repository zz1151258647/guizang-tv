package io.github.op7418.guizangtv;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import java.io.PrintWriter;

/** Minimal, offline, opt-in Home-key guard that returns to GuiZang TV when enabled. */
public final class HomeGuardService extends AccessibilityService {
    private static final String PREFS = "home-guard";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_ALLOW_STOCK_HOME = "allow_stock_home";
    private static final String KEY_LAST_STOCK_HOME_CLICK = "last_stock_home_click";

    private long lastRedirectMs = -1L;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        long now = SystemClock.elapsedRealtime();
        if (!HomeGuardPolicy.shouldRedirect(
                isGuardEnabled(this),
                isStockHomeAllowed(this),
                event.getPackageName(),
                event.getClassName(),
                now,
                lastRedirectMs,
                lastStockHomeClick(this))) {
            return;
        }
        launchHome(now);
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event == null || !HomeGuardPolicy.shouldHandleHomeKey(isGuardEnabled(this), event.getKeyCode())) {
            return false;
        }
        int action = event.getAction();
        if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            clearStockHomeAllowance(this);
            launchHome(SystemClock.elapsedRealtime());
        } else if (action == KeyEvent.ACTION_UP) {
            clearStockHomeAllowance(this);
        }
        return true;
    }

    private void launchHome(long now) {
        lastRedirectMs = now;
        Intent intent = new Intent(this, FrameHomeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        try {
            startActivity(intent);
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public void onInterrupt() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean isGuardEnabled(Context context) {
        return prefs(context).getBoolean(KEY_ENABLED, false);
    }

    static boolean setGuardEnabled(Context context, boolean enabled) {
        return prefs(context).edit().putBoolean(KEY_ENABLED, enabled).commit();
    }

    static boolean isStockHomeAllowed(Context context) {
        return prefs(context).getBoolean(KEY_ALLOW_STOCK_HOME, false);
    }

    static long lastStockHomeClick(Context context) {
        return prefs(context).getLong(KEY_LAST_STOCK_HOME_CLICK, -1L);
    }

    static void allowStockHome(Context context) {
        prefs(context).edit()
                .putBoolean(KEY_ALLOW_STOCK_HOME, true)
                .putLong(KEY_LAST_STOCK_HOME_CLICK, SystemClock.elapsedRealtime())
                .apply();
    }

    static void clearStockHomeAllowance(Context context) {
        prefs(context).edit().putBoolean(KEY_ALLOW_STOCK_HOME, false).apply();
    }

    static boolean isServiceEnabled(Context context) {
        if (Settings.Secure.getInt(context.getContentResolver(),
                Settings.Secure.ACCESSIBILITY_ENABLED, 0) != 1) {
            return false;
        }
        String enabledServices = Settings.Secure.getString(
                context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(enabledServices)) return false;
        ComponentName self = new ComponentName(context, HomeGuardService.class);
        String full = self.flattenToString();
        String shortName = self.flattenToShortString();
        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(enabledServices);
        while (splitter.hasNext()) {
            String item = splitter.next();
            if (full.equalsIgnoreCase(item) || shortName.equalsIgnoreCase(item)) {
                return true;
            }
        }
        return false;
    }

    static void dump(Context context, PrintWriter out) {
        out.println("HomeGuard: guardEnabled=" + isGuardEnabled(context)
                + " serviceEnabled=" + isServiceEnabled(context)
                + " allowStockHome=" + isStockHomeAllowed(context));
    }
}
