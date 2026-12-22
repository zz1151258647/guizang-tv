package io.github.op7418.guizangtv;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import static org.junit.Assert.*;

public class AppLibraryPolicyTest {
    @Test public void mergesSavedOrderWithNewAndUninstalledApps() {
        List<String> saved = Arrays.asList("com.b", "com.uninstalled", "com.a");
        List<String> installed = Arrays.asList("com.a", "com.b", "com.gitv.dvb.live");
        Set<String> hidden = Collections.emptySet();

        assertEquals(
                Arrays.asList("com.b", "com.a", "com.gitv.dvb.live"),
                AppLibraryPolicy.mergeOrder(saved, installed, hidden, false));
    }

    @Test public void filtersHiddenAppsUnlessIncludeHiddenIsTrue() {
        List<String> saved = Arrays.asList("com.a", "com.b", "com.c");
        List<String> installed = Arrays.asList("com.a", "com.b", "com.c");
        Set<String> hidden = new LinkedHashSet<>(Collections.singletonList("com.b"));

        assertEquals(
                Arrays.asList("com.a", "com.c"),
                AppLibraryPolicy.mergeOrder(saved, installed, hidden, false));
        assertEquals(
                Arrays.asList("com.a", "com.b", "com.c"),
                AppLibraryPolicy.mergeOrder(saved, installed, hidden, true));
        assertEquals(1, AppLibraryPolicy.countInstalledHidden(installed, hidden));
    }

    @Test public void movesItemsSafelyWithinBounds() {
        List<String> order = Arrays.asList("a", "b", "c", "d", "e", "f");
        assertEquals(Arrays.asList("b", "a", "c", "d", "e", "f"), AppLibraryPolicy.moveItem(order, "b", -1));
        assertEquals(Arrays.asList("a", "b", "c", "d", "e", "f"), AppLibraryPolicy.moveItem(order, "a", -1));
        assertEquals(Arrays.asList("a", "b", "c", "d", "f", "e"), AppLibraryPolicy.moveItem(order, "e", 1));
        assertEquals(Arrays.asList("a", "b", "c", "d", "e", "f"), AppLibraryPolicy.moveItem(order, "f", 1));
        assertEquals(Arrays.asList("f", "a", "b", "c", "d", "e"), AppLibraryPolicy.moveItem(order, "f", -5));
    }

    @Test public void togglesHiddenAndRestoresItem() {
        Set<String> hidden = new LinkedHashSet<>();
        hidden = AppLibraryPolicy.toggleHidden(hidden, "com.gitv.dvb.live");
        assertTrue(hidden.contains("com.gitv.dvb.live"));
        hidden = AppLibraryPolicy.toggleHidden(hidden, "com.gitv.dvb.live");
        assertFalse(hidden.contains("com.gitv.dvb.live"));
    }

    @Test public void threeStateModeTransitionsAndBackHierarchy() {
        AppLibraryPolicy.ModeState state = new AppLibraryPolicy.ModeState();
        assertEquals(AppLibraryPolicy.MODE_BROWSE, state.mode);
        assertFalse(state.onBack());

        // Long-press OK in Browse -> Drag -> Back drops to Edit -> Back returns to Browse
        state.enterDrag("com.gitv.dvb.live");
        assertEquals(AppLibraryPolicy.MODE_DRAG, state.mode);
        assertEquals("com.gitv.dvb.live", state.grabbedId);

        assertTrue(state.onBack());
        assertEquals(AppLibraryPolicy.MODE_EDIT, state.mode);
        assertNull(state.grabbedId);

        assertTrue(state.onBack());
        assertEquals(AppLibraryPolicy.MODE_BROWSE, state.mode);
        assertFalse(state.onBack());
    }

    @Test public void hiddenToggleAndUninstallVisibilityRules() {
        assertFalse(AppLibraryPolicy.shouldShowHiddenToggle(AppLibraryPolicy.MODE_BROWSE, 0));
        assertTrue(AppLibraryPolicy.shouldShowHiddenToggle(AppLibraryPolicy.MODE_BROWSE, 2));
        assertTrue(AppLibraryPolicy.shouldShowHiddenToggle(AppLibraryPolicy.MODE_EDIT, 0));
        assertTrue(AppLibraryPolicy.shouldShowHiddenToggle(AppLibraryPolicy.MODE_DRAG, 0));

        assertFalse(AppLibraryPolicy.canUninstall("io.github.op7418.guizangtv", "io.github.op7418.guizangtv"));
        assertFalse(AppLibraryPolicy.canUninstall("hdmi:2", "io.github.op7418.guizangtv"));
        assertTrue(AppLibraryPolicy.canUninstall("com.gitv.dvb.live", "io.github.op7418.guizangtv"));
    }

    @Test public void callbackGenerationRejectsStaleOrInactiveCallbacks() {
        assertTrue(AppLibraryPolicy.isCallbackValid(true, 3, 3));
        assertFalse(AppLibraryPolicy.isCallbackValid(true, 4, 3));
        assertFalse(AppLibraryPolicy.isCallbackValid(false, 3, 3));
    }

    @Test public void okKeyStateSwallowsLongPressReleaseAcrossGridRebuild() {
        AppLibraryPolicy.OkKeyState ok = new AppLibraryPolicy.OkKeyState();
        AppLibraryPolicy.ModeState mode = new AppLibraryPolicy.ModeState();

        // Browse: long-press OK -> enters Drag -> ACTION_UP must be consumed and stay in Drag
        assertEquals(AppLibraryPolicy.OK_START_TIMER, ok.onDown(23, 0));
        assertEquals(AppLibraryPolicy.OK_CONSUME, ok.onDown(23, 1));
        assertEquals(AppLibraryPolicy.OK_LONG_PRESS_TRIGGER, ok.onLongPressTimeout());
        mode.enterDrag("com.gitv.dvb.live");
        assertEquals(AppLibraryPolicy.MODE_DRAG, mode.mode);

        // Even after rebuildGrid() happens, releasing OK must return OK_CONSUME (not OK_SHORT_PRESS)
        assertEquals(AppLibraryPolicy.OK_CONSUME, ok.onUp(23, false));
        assertEquals(AppLibraryPolicy.MODE_DRAG, mode.mode);

        // Next short press drops to Edit
        assertEquals(AppLibraryPolicy.OK_START_TIMER, ok.onDown(23, 0));
        assertEquals(AppLibraryPolicy.OK_SHORT_PRESS, ok.onUp(23, false));
        mode.dropToEdit();
        assertEquals(AppLibraryPolicy.MODE_EDIT, mode.mode);

        // Edit: long-press OK -> opens menu -> releasing OK must be consumed without clicking menu
        assertEquals(AppLibraryPolicy.OK_START_TIMER, ok.onDown(66, 0));
        assertEquals(AppLibraryPolicy.OK_LONG_PRESS_TRIGGER, ok.onLongPressTimeout());
        assertEquals(AppLibraryPolicy.OK_CONSUME, ok.onUp(66, false));
    }

    @Test public void dragBoundaryArrowsMatchGridDimensions() {
        // 12 items, 5 columns: row 0 (0..4), row 1 (5..9), row 2 (10..11)
        assertFalse(AppLibraryPolicy.canMoveLeft(0));
        assertFalse(AppLibraryPolicy.canMoveUp(0, 5));
        assertTrue(AppLibraryPolicy.canMoveRight(0, 12));
        assertTrue(AppLibraryPolicy.canMoveDown(0, 12, 5));

        assertTrue(AppLibraryPolicy.canMoveUp(9, 5));
        assertTrue(AppLibraryPolicy.canMoveDown(9, 12, 5)); // row 1 -> last row 2

        assertTrue(AppLibraryPolicy.canMoveLeft(11));
        assertFalse(AppLibraryPolicy.canMoveRight(11, 12));
        assertTrue(AppLibraryPolicy.canMoveUp(11, 5));
        assertFalse(AppLibraryPolicy.canMoveDown(11, 12, 5));
    }
}
