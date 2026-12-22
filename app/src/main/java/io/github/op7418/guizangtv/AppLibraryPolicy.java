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

    private AppLibraryPolicy() { }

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
