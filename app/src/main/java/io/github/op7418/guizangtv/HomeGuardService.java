package io.github.op7418.guizangtv;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityEvent;
import java.io.PrintWriter;

/** Minimal, offline, opt-in Home-key guard that returns to GuiZang TV when enabled. */
public final class HomeGuardService extends AccessibilityService {
    private static final String PREFS = "home-guard";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_ALLOW_STOCK_HOME = "allow_stock_home";
    private static final String KEY_LAST_STOCK_HOME_CLICK = "last_stock_home_click";
    private static final String KEY_INPUTS_POPUP_AT = "inputs_popup_at";
    private static final long DEFAULT_LONG_PRESS_MS = 500L;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final HomeGuardPolicy.HomeKeyTracker homeKeyTracker = new HomeGuardPolicy.HomeKeyTracker();
    private long lastWindowRedirectMs = -1L;
    private long lastBackRedirectMs = -1L;
    private String lastPkg;
    private String lastClass;
    private int consumedBackKeyDown = KeyEvent.KEYCODE_UNKNOWN;
    private SharedPreferences prefs;

    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener =
            (sharedPreferences, key) -> {
                if (KEY_ENABLED.equals(key) || KEY_ALLOW_STOCK_HOME.equals(key)) {
                    syncKeyEventFiltering();
                }
            };

    private final Runnable homeLongPressRunnable = () -> {
        int action = homeKeyTracker.onLongPressTimeout(isGuardEnabled(this));
        if (action == HomeGuardPolicy.ACTION_OPEN_RECENTS) {
            performGlobalAction(GLOBAL_ACTION_RECENTS);
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        lastWindowRedirectMs = -1L;
        lastBackRedirectMs = -1L;
        consumedBackKeyDown = KeyEvent.KEYCODE_UNKNOWN;
        homeKeyTracker.active = false;
        homeKeyTracker.longPressTriggered = false;
        mainHandler.removeCallbacks(homeLongPressRunnable);
        if (prefs == null) {
            prefs = prefs(this);
        }
        prefs.unregisterOnSharedPreferenceChangeListener(prefsListener);
        prefs.registerOnSharedPreferenceChangeListener(prefsListener);
        syncKeyEventFiltering();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        unregisterPrefsListener();
        mainHandler.removeCallbacks(homeLongPressRunnable);
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        unregisterPrefsListener();
        mainHandler.removeCallbacks(homeLongPressRunnable);
        super.onDestroy();
    }

    private void unregisterPrefsListener() {
        if (prefs != null) {
            prefs.unregisterOnSharedPreferenceChangeListener(prefsListener);
        }
    }

    private void syncKeyEventFiltering() {
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) return;
        boolean wantFilter = HomeGuardPolicy.shouldFilterKeyEvents(
                isGuardEnabled(this),
                isStockHomeAllowed(this),
                lastPkg);
        boolean hasFilter = (info.flags & AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS) != 0;
        if (wantFilter == hasFilter) return;
        if (wantFilter) {
            info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        } else {
            info.flags &= ~AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        }
        setServiceInfo(info);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (HomeGuardPolicy.shouldTrackForegroundWindow(event.getPackageName(), event.getClassName())) {
            lastPkg = event.getPackageName().toString();
            lastClass = event.getClassName().toString();
            if (!"com.xiaomi.mitv.settings".equals(lastPkg)) {
                clearInputsPopup(this);
            }
        }
        long now = SystemClock.elapsedRealtime();
        if (HomeGuardPolicy.shouldRedirect(
                isGuardEnabled(this),
                isStockHomeAllowed(this),
                event.getPackageName(),
                event.getClassName(),
                now,
                lastWindowRedirectMs,
                lastStockHomeClick(this))) {
            lastWindowRedirectMs = now;
            launchHome();
        }
        syncKeyEventFiltering();
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event == null) return false;
        int keyCode = event.getKeyCode();
        if (keyCode != KeyEvent.KEYCODE_HOME && keyCode != KeyEvent.KEYCODE_BACK) {
            return false;
        }
        int action = event.getAction();
        boolean guardEnabled = isGuardEnabled(this);

        if (keyCode == KeyEvent.KEYCODE_HOME) {
            if (action == KeyEvent.ACTION_DOWN) {
                int decision = homeKeyTracker.onDown(guardEnabled, event.getRepeatCount());
                if (decision == HomeGuardPolicy.ACTION_START_LONG_PRESS_TIMER) {
                    mainHandler.removeCallbacks(homeLongPressRunnable);
                    long timeout = ViewConfiguration.getLongPressTimeout();
                    mainHandler.postDelayed(homeLongPressRunnable, timeout > 0 ? timeout : DEFAULT_LONG_PRESS_MS);
                    return true;
                }
                return decision == HomeGuardPolicy.ACTION_CONSUME;
            }
            if (action == KeyEvent.ACTION_UP) {
                mainHandler.removeCallbacks(homeLongPressRunnable);
                int decision = homeKeyTracker.onUpOrCancel(guardEnabled, event.isCanceled());
                if (decision == HomeGuardPolicy.ACTION_REDIRECT_HOME) {
                    long now = SystemClock.elapsedRealtime();
                    if (HomeGuardPolicy.shouldDismissPopupOnHome(
                            lastPkg, lastClass, now, lastInputsPopupTime(this))) {
                        clearInputsPopup(this);
                        performGlobalAction(GLOBAL_ACTION_BACK);
                    }
                    clearStockHomeAllowance(this);
                    launchHome();
                    return true;
                }
                return decision == HomeGuardPolicy.ACTION_CONSUME;
            }
            return guardEnabled;
        }

        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (action == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() > 0) {
                    return consumedBackKeyDown == keyCode;
                }
                long now = SystemClock.elapsedRealtime();
                if (!HomeGuardPolicy.shouldRedirectOnKey(
                        guardEnabled,
                        isStockHomeAllowed(this),
                        keyCode,
                        lastPkg,
                        lastClass,
                        now,
                        lastBackRedirectMs)) {
                    return false;
                }
                consumedBackKeyDown = keyCode;
                lastBackRedirectMs = now;
                clearStockHomeAllowance(this);
                launchHome();
                return true;
            }
            if (action == KeyEvent.ACTION_UP && consumedBackKeyDown == keyCode) {
                consumedBackKeyDown = KeyEvent.KEYCODE_UNKNOWN;
                return true;
            }
        }
        return false;
    }

    private void launchHome() {
        Intent intent = new Intent(this, FrameHomeActivity.class)
                .putExtra(FrameHomeActivity.EXTRA_RETURN_TO_ROOT, true)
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

    static void markInputsPopupOpened(Context context) {
        prefs(context).edit().putLong(KEY_INPUTS_POPUP_AT, SystemClock.elapsedRealtime()).apply();
    }

    static void clearInputsPopup(Context context) {
        prefs(context).edit().putLong(KEY_INPUTS_POPUP_AT, -1L).apply();
    }

    static long lastInputsPopupTime(Context context) {
        return prefs(context).getLong(KEY_INPUTS_POPUP_AT, -1L);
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
