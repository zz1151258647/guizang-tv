package io.github.op7418.guizangtv;

import org.junit.Test;
import static org.junit.Assert.*;

public class HomeGuardPolicyTest {
    @Test public void disabledGuardNeverRedirects() {
        assertFalse(HomeGuardPolicy.shouldRedirect(
                false, false, "com.mitv.tvhome", "com.mitv.tvhome.MainActivity", 5000L, -1L, -1L));
    }

    @Test public void redirectsOnlyStockHomeMainActivities() {
        assertTrue(HomeGuardPolicy.shouldRedirect(
                true, false, "com.mitv.tvhome", "com.mitv.tvhome.MainActivity", 5000L, -1L, -1L));
        assertTrue(HomeGuardPolicy.shouldRedirect(
                true, false, "com.mitv.tvhome", "com.mitv.tvhome.ui.MainActivityUserMode", 5000L, -1L, -1L));
    }

    @Test public void ignoresSubActivitiesAndOtherApps() {
        assertFalse(HomeGuardPolicy.shouldRedirect(
                true, false, "com.mitv.tvhome", "com.mitv.tvhome.SearchActivity", 5000L, -1L, -1L));
        assertFalse(HomeGuardPolicy.shouldRedirect(
                true, false, "com.xiaomi.mitv.settings", "com.xiaomi.mitv.settings.entry.MainActivity", 5000L, -1L, -1L));
        assertFalse(HomeGuardPolicy.shouldRedirect(
                true, false, null, "com.mitv.tvhome.MainActivity", 5000L, -1L, -1L));
        assertFalse(HomeGuardPolicy.shouldRedirect(
                true, false, "com.mitv.tvhome", null, 5000L, -1L, -1L));
    }

    @Test public void allowsStockHomeWhenExplicitlyOpenedAndDuringGraceWindow() {
        assertFalse(HomeGuardPolicy.shouldRedirect(
                true, true, "com.mitv.tvhome", "com.mitv.tvhome.MainActivity", 5000L, -1L, 1000L));
        assertFalse(HomeGuardPolicy.shouldRedirect(
                true, false, "com.mitv.tvhome", "com.mitv.tvhome.MainActivity", 2500L, -1L, 1000L));
        assertTrue(HomeGuardPolicy.shouldRedirect(
                true, false, "com.mitv.tvhome", "com.mitv.tvhome.MainActivity", 3000L, -1L, 1000L));
    }

    @Test public void enforcesRedirectCooldown() {
        assertFalse(HomeGuardPolicy.shouldRedirect(
                true, false, "com.mitv.tvhome", "com.mitv.tvhome.MainActivity", 1799L, 1000L, -1L));
        assertTrue(HomeGuardPolicy.shouldRedirect(
                true, false, "com.mitv.tvhome", "com.mitv.tvhome.MainActivity", 1800L, 1000L, -1L));
    }

    @Test public void handlesOnlyHomeKeyWhenGuardEnabled() {
        assertTrue(HomeGuardPolicy.shouldHandleHomeKey(true, HomeGuardPolicy.KEYCODE_HOME));
        assertFalse(HomeGuardPolicy.shouldHandleHomeKey(false, HomeGuardPolicy.KEYCODE_HOME));
        assertFalse(HomeGuardPolicy.shouldHandleHomeKey(true, HomeGuardPolicy.KEYCODE_BACK));
        assertFalse(HomeGuardPolicy.shouldHandleHomeKey(true, 23));
    }

    @Test public void backKeyRedirectsOnlyOnAllowedStockHomeRoot() {
        assertTrue(HomeGuardPolicy.shouldRedirectOnKey(
                true, true, HomeGuardPolicy.KEYCODE_BACK,
                "com.mitv.tvhome", "com.mitv.tvhome.MainActivity", 5000L, -1L));
        assertTrue(HomeGuardPolicy.shouldRedirectOnKey(
                true, true, HomeGuardPolicy.KEYCODE_BACK,
                "com.mitv.tvhome", "com.mitv.tvhome.ui.MainActivityUserMode", 5000L, -1L));
        assertFalse(HomeGuardPolicy.shouldRedirectOnKey(
                true, false, HomeGuardPolicy.KEYCODE_BACK,
                "com.mitv.tvhome", "com.mitv.tvhome.MainActivity", 5000L, -1L));
    }

    @Test public void backKeyDoesNotInterceptStockSubPagesOrOtherApps() {
        assertFalse(HomeGuardPolicy.shouldRedirectOnKey(
                true, true, HomeGuardPolicy.KEYCODE_BACK,
                "com.mitv.tvhome", "com.mitv.tvhome.DetailsActivity", 5000L, -1L));
        assertFalse(HomeGuardPolicy.shouldRedirectOnKey(
                true, true, HomeGuardPolicy.KEYCODE_BACK,
                "com.mitv.tvhome", "com.mitv.tvhome.SearchActivity", 5000L, -1L));
        assertFalse(HomeGuardPolicy.shouldRedirectOnKey(
                true, true, HomeGuardPolicy.KEYCODE_BACK,
                "dev.frost819.newbv", "dev.frost819.newbv.app.MainActivity", 5000L, -1L));
    }

    @Test public void homeKeyRedirectsAndRespectsCooldown() {
        assertTrue(HomeGuardPolicy.shouldRedirectOnKey(
                true, true, HomeGuardPolicy.KEYCODE_HOME,
                "com.mitv.tvhome", "com.mitv.tvhome.DetailsActivity", 5000L, -1L));
        assertFalse(HomeGuardPolicy.shouldRedirectOnKey(
                true, true, HomeGuardPolicy.KEYCODE_HOME,
                "com.mitv.tvhome", "com.mitv.tvhome.MainActivity", 5799L, 5000L));
        assertTrue(HomeGuardPolicy.shouldRedirectOnKey(
                true, true, HomeGuardPolicy.KEYCODE_HOME,
                "com.mitv.tvhome", "com.mitv.tvhome.MainActivity", 5800L, 5000L));
    }

    @Test public void filtersNonActivityWindowClasses() {
        assertTrue(HomeGuardPolicy.isTrackableActivityClass("com.mitv.tvhome", "com.mitv.tvhome.MainActivity"));
        assertTrue(HomeGuardPolicy.isTrackableActivityClass("com.mitv.tvhome", "com.mitv.tvhome.DetailsActivity"));
        assertFalse(HomeGuardPolicy.isTrackableActivityClass("com.mitv.tvhome", "android.widget.Toast"));
        assertFalse(HomeGuardPolicy.isTrackableActivityClass("com.mitv.tvhome", "android.widget.PopupWindow$PopupDecorView"));
        assertFalse(HomeGuardPolicy.isTrackableActivityClass("com.mitv.tvhome", "android.widget.ProgressBar"));
    }

    @Test public void homeKeyTrackerHandlesShortDoubleLongAndCancel() {
        HomeGuardPolicy.HomeKeyTracker tracker = new HomeGuardPolicy.HomeKeyTracker();

        // Short press 1
        assertEquals(HomeGuardPolicy.ACTION_START_LONG_PRESS_TIMER, tracker.onDown(true, 0));
        assertEquals(HomeGuardPolicy.ACTION_REDIRECT_HOME, tracker.onUpOrCancel(true, false));

        // Immediate rapid second press must also redirect (no cooldown block)
        assertEquals(HomeGuardPolicy.ACTION_START_LONG_PRESS_TIMER, tracker.onDown(true, 0));
        assertEquals(HomeGuardPolicy.ACTION_REDIRECT_HOME, tracker.onUpOrCancel(true, false));

        // Repeat ACTION_DOWN is consumed without resetting timer; long press opens recents and UP does not redirect
        assertEquals(HomeGuardPolicy.ACTION_START_LONG_PRESS_TIMER, tracker.onDown(true, 0));
        assertEquals(HomeGuardPolicy.ACTION_CONSUME, tracker.onDown(true, 1));
        assertEquals(HomeGuardPolicy.ACTION_OPEN_RECENTS, tracker.onLongPressTimeout(true));
        assertEquals(HomeGuardPolicy.ACTION_CONSUME, tracker.onUpOrCancel(true, false));

        // Cancel stops without redirecting
        assertEquals(HomeGuardPolicy.ACTION_START_LONG_PRESS_TIMER, tracker.onDown(true, 0));
        assertEquals(HomeGuardPolicy.ACTION_CONSUME, tracker.onUpOrCancel(true, true));
        assertEquals(HomeGuardPolicy.ACTION_PASS_THROUGH, tracker.onLongPressTimeout(true));
    }

    @Test public void dismissesInputsPopupOnHomeWithoutAffectingFullSettings() {
        assertTrue(HomeGuardPolicy.shouldDismissPopupOnHome(
                "io.github.op7418.guizangtv", "FrameHomeActivity", 5000L, 1000L));
        assertFalse(HomeGuardPolicy.shouldDismissPopupOnHome(
                "io.github.op7418.guizangtv", "FrameHomeActivity", 20_000L, 1000L));
        assertFalse(HomeGuardPolicy.shouldDismissPopupOnHome(
                "com.xiaomi.mitv.settings", "com.xiaomi.mitv.settings.entry.MainActivity", 5000L, 1000L));
        assertFalse(HomeGuardPolicy.shouldDismissPopupOnHome(
                "com.xiaomi.mitv.settings", "com.xiaomi.mitv.settings.wifi.MitvWifiActivity", 5000L, 1000L));
        assertTrue(HomeGuardPolicy.shouldDismissPopupOnHome(
                "com.xiaomi.mitv.settings", "com.xiaomi.mitv.settings.InputSourceActivity", 20_000L, -1L));
    }

    @Test public void disabledGuardDisablesKeyEventFilteringEverywhere() {
        assertFalse(HomeGuardPolicy.shouldFilterKeyEvents(false, false, null));
        assertFalse(HomeGuardPolicy.shouldFilterKeyEvents(false, false, "io.github.op7418.guizangtv"));
        assertFalse(HomeGuardPolicy.shouldFilterKeyEvents(false, true, "com.mitv.tvhome"));
        assertFalse(HomeGuardPolicy.shouldFilterKeyEvents(false, false, "dev.frost819.newbv"));
    }

    @Test public void disablesKeyEventFilteringInAllowedStockHomeAndInternalPages() {
        String fg = HomeGuardPolicy.resolveForegroundPackage(
                "io.github.op7418.guizangtv", "com.mitv.tvhome", "com.mitv.tvhome.ui.MainActivityUserMode");
        assertEquals("com.mitv.tvhome", fg);
        assertFalse(HomeGuardPolicy.shouldFilterKeyEvents(true, true, fg));

        fg = HomeGuardPolicy.resolveForegroundPackage(fg, "com.mitv.tvhome", "com.mitv.tvhome.DetailsActivity");
        assertEquals("com.mitv.tvhome", fg);
        assertFalse(HomeGuardPolicy.shouldFilterKeyEvents(true, true, fg));
    }

    @Test public void keepsStockHomeFilteringDisabledAcrossTransientOverlays() {
        String fg = "com.mitv.tvhome";
        assertEquals(fg, HomeGuardPolicy.resolveForegroundPackage(fg, null, "com.android.systemui.VolumeDialog"));
        assertEquals(fg, HomeGuardPolicy.resolveForegroundPackage(fg, "", ""));
        assertEquals(fg, HomeGuardPolicy.resolveForegroundPackage(
                fg, "com.android.systemui", "com.android.systemui.usb.UsbPermissionActivity"));
        assertEquals(fg, HomeGuardPolicy.resolveForegroundPackage(
                fg, "com.xiaomi.mitv.systemui", "com.xiaomi.mitv.systemui.VolumeActivity"));
        assertEquals(fg, HomeGuardPolicy.resolveForegroundPackage(
                fg, "com.sohu.inputmethod.sogou.xiaomi", "com.sohu.inputmethod.sogou.SogouIMEActivity"));
        assertEquals(fg, HomeGuardPolicy.resolveForegroundPackage(
                fg, "com.google.android.inputmethod.latin", "com.android.inputmethod.latin.LatinIME"));
        assertEquals(fg, HomeGuardPolicy.resolveForegroundPackage(
                fg, "com.mitv.tvhome", "android.widget.Toast"));
        assertEquals(fg, HomeGuardPolicy.resolveForegroundPackage(
                fg, "com.mitv.tvhome", "android.app.Dialog"));
        assertFalse(HomeGuardPolicy.shouldFilterKeyEvents(true, true, fg));
    }

    @Test public void keepsKeyEventFilteringEnabledWhenStockHomeNotAllowed() {
        assertTrue(HomeGuardPolicy.shouldFilterKeyEvents(true, false, "com.mitv.tvhome"));
        assertTrue(HomeGuardPolicy.shouldRedirect(
                true, false, "com.mitv.tvhome", "com.mitv.tvhome.MainActivity", 5000L, -1L, -1L));
    }

    @Test public void restoresKeyEventFilteringWhenSwitchingToAppOrGuiZang() {
        String fg = HomeGuardPolicy.resolveForegroundPackage(
                "com.mitv.tvhome", "dev.frost819.newbv", "dev.frost819.newbv.app.MainActivity");
        assertEquals("dev.frost819.newbv", fg);
        assertTrue(HomeGuardPolicy.shouldFilterKeyEvents(true, true, fg));

        fg = HomeGuardPolicy.resolveForegroundPackage(
                "com.mitv.tvhome", "io.github.op7418.guizangtv", "io.github.op7418.guizangtv.FrameHomeActivity");
        assertEquals("io.github.op7418.guizangtv", fg);
        assertTrue(HomeGuardPolicy.shouldFilterKeyEvents(true, false, fg));
    }

    @Test public void handlesPreLaunchAllowStockHomeAndUnknownForegroundConservatively() {
        // Still on GuiZang right after clicking Stock Home (before com.mitv.tvhome window arrives)
        assertTrue(HomeGuardPolicy.shouldFilterKeyEvents(true, true, "io.github.op7418.guizangtv"));
        // Service reconnected with unknown foreground package
        assertTrue(HomeGuardPolicy.shouldFilterKeyEvents(true, true, null));
        // Transitions to false once com.mitv.tvhome window is observed
        assertFalse(HomeGuardPolicy.shouldFilterKeyEvents(true, true, "com.mitv.tvhome"));
    }
}
