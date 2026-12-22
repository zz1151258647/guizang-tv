package io.github.op7418.guizangtv;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Pure ordering, hiding, uninstall eligibility, and 3-state mode rules for AppLibrary. */
final class AppLibraryPolicy {
    static final int MODE_BROWSE = 0;
    static final int MODE_EDIT = 1;
    static final int MODE_DRAG = 2;

    static final int OK_PASS_THROUGH = 0;
    static final int OK_CONSUME = 1;
    static final int OK_START_TIMER = 2;
    static final int OK_LONG_PRESS_TRIGGER = 3;
    static final int OK_SHORT_PRESS = 4;

    private AppLibraryPolicy() { }

    static final class OkKeyState {
        boolean tracking;
        int keyCode;
        boolean longPressConsumed;

        int onDown(int code, int repeatCount) {
            if (longPressConsumed && code == keyCode) {
                return OK_CONSUME;
            }
            if (repeatCount > 0) {
                return tracking && code == keyCode ? OK_CONSUME : OK_PASS_THROUGH;
            }
            tracking = true;
            keyCode = code;
            longPressConsumed = false;
            return OK_START_TIMER;
        }

        int onLongPressTimeout() {
            if (!tracking || longPressConsumed) {
                return OK_PASS_THROUGH;
            }
            longPressConsumed = true;
            return OK_LONG_PRESS_TRIGGER;
        }

        int onUp(int code, boolean canceled) {
            if (!tracking || code != keyCode) {
                return OK_PASS_THROUGH;
            }
            boolean wasLongPress = longPressConsumed;
            tracking = false;
            longPressConsumed = false;
            keyCode = 0;
            if (canceled || wasLongPress) {
                return OK_CONSUME;
            }
            return OK_SHORT_PRESS;
        }

        void reset() {
            tracking = false;
            longPressConsumed = false;
            keyCode = 0;
        }
    }

    static boolean canMoveLeft(int index) {
        return index > 0;
    }

    static boolean canMoveRight(int index, int size) {
        return index >= 0 && index < size - 1;
    }

    static boolean canMoveUp(int index, int columns) {
        return columns > 0 && index >= columns;
    }

    static boolean canMoveDown(int index, int size, int columns) {
        if (columns <= 0 || index < 0 || index >= size) return false;
        int row = index / columns;
        int lastRow = (size - 1) / columns;
        return row < lastRow;
    }

    static final class ModeState {
        int mode = MODE_BROWSE;
        String grabbedId;

        void enterEdit() {
            mode = MODE_EDIT;
            grabbedId = null;
        }

        void enterDrag(String id) {
            if (id == null || id.isEmpty()) return;
            mode = MODE_DRAG;
            grabbedId = id;
        }

        void dropToEdit() {
            mode = MODE_EDIT;
            grabbedId = null;
        }

        boolean onBack() {
            if (mode == MODE_DRAG) {
                dropToEdit();
                return true;
            }
            if (mode == MODE_EDIT) {
                mode = MODE_BROWSE;
                grabbedId = null;
                return true;
            }
            return false;
        }
    }

    static boolean shouldShowHiddenToggle(int mode, int hiddenCount) {
        return mode != MODE_BROWSE || hiddenCount > 0;
    }

    static boolean canUninstall(String id, String selfPackage) {
        return id != null && !id.isEmpty() && !id.startsWith("hdmi:") && !id.equals(selfPackage);
    }

    static boolean isCallbackValid(boolean active, int currentGeneration, int scheduledGeneration) {
        return active && currentGeneration == scheduledGeneration;
    }

    static List<String> mergeOrder(
            List<String> savedOrder,
            List<String> installedIds,
            Set<String> hiddenIds,
            boolean includeHidden) {
        Set<String> installedSet = new LinkedHashSet<>(installedIds);
        Set<String> seen = new LinkedHashSet<>();
        List<String> result = new ArrayList<>();

        if (savedOrder != null) {
            for (String id : savedOrder) {
                if (installedSet.contains(id) && !seen.contains(id)) {
                    seen.add(id);
                    if (includeHidden || hiddenIds == null || !hiddenIds.contains(id)) {
                        result.add(id);
                    }
                }
            }
        }
        for (String id : installedIds) {
            if (!seen.contains(id)) {
                seen.add(id);
                if (includeHidden || hiddenIds == null || !hiddenIds.contains(id)) {
                    result.add(id);
                }
            }
        }
        return result;
    }

    static List<String> moveItem(List<String> order, String id, int delta) {
        List<String> next = new ArrayList<>(order);
        int index = next.indexOf(id);
        if (index < 0 || delta == 0) return next;
        int target = Math.max(0, Math.min(next.size() - 1, index + delta));
        if (target == index) return next;
        if (Math.abs(delta) == 1) {
            Collections.swap(next, index, target);
        } else {
            next.remove(index);
            next.add(target, id);
        }
        return next;
    }

    static Set<String> toggleHidden(Set<String> hiddenIds, String id) {
        Set<String> next = new LinkedHashSet<>(hiddenIds == null ? Collections.emptySet() : hiddenIds);
        if (next.contains(id)) {
            next.remove(id);
        } else {
            next.add(id);
        }
        return next;
    }

    static int countInstalledHidden(List<String> installedIds, Set<String> hiddenIds) {
        if (installedIds == null || hiddenIds == null || hiddenIds.isEmpty()) return 0;
        int count = 0;
        for (String id : installedIds) {
            if (hiddenIds.contains(id)) count++;
        }
        return count;
    }
}
