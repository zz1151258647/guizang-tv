package io.github.op7418.guizangtv;

import org.junit.Test;
import static org.junit.Assert.*;

public class SystemSetupHelperTest {
    private static final String TARGET =
            "io.github.op7418.guizangtv/io.github.op7418.guizangtv.HomeGuardService";
    private static final String XIAOAI =
            "com.xiaomi.voicecontrol/.VoiceAccessibilityService";

    @Test public void mergesWithoutDroppingXiaoAiOrDuplicating() {
        assertEquals(TARGET, SystemSetupHelper.mergeAccessibilityService(null, TARGET));
        assertEquals(TARGET, SystemSetupHelper.mergeAccessibilityService("", TARGET));
        assertEquals(TARGET, SystemSetupHelper.mergeAccessibilityService("null", TARGET));

        String merged = SystemSetupHelper.mergeAccessibilityService(XIAOAI, TARGET);
        assertEquals(XIAOAI + ":" + TARGET, merged);

        // Dedupes short-hand vs full-name target while preserving existing XiaoAi short-hand
        String withShortSelf = XIAOAI + ":io.github.op7418.guizangtv/.HomeGuardService";
        assertEquals(withShortSelf, SystemSetupHelper.mergeAccessibilityService(withShortSelf, TARGET));
    }

    @Test public void removesOnlySelfAndPreservesXiaoAi() {
        String both = XIAOAI + ":" + TARGET;
        assertEquals(XIAOAI, SystemSetupHelper.removeAccessibilityService(both, TARGET));
        assertEquals(XIAOAI, SystemSetupHelper.removeAccessibilityService(
                XIAOAI + ":io.github.op7418.guizangtv/.HomeGuardService", TARGET));
        assertEquals("", SystemSetupHelper.removeAccessibilityService(TARGET, TARGET));
    }

    @Test public void autoHealRespectsToggleFeatureAndPermission() {
        assertTrue(SystemSetupHelper.shouldAutoHeal(true, true, true));
        assertFalse(SystemSetupHelper.shouldAutoHeal(false, true, true));
        assertFalse(SystemSetupHelper.shouldAutoHeal(true, false, true));
        assertFalse(SystemSetupHelper.shouldAutoHeal(true, true, false));
    }
}
