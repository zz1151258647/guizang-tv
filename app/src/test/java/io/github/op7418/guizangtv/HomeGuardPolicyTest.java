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
        assertFalse(HomeGuardPolicy.shouldHandleHomeKey(true, 4));
        assertFalse(HomeGuardPolicy.shouldHandleHomeKey(true, 23));
    }
}
