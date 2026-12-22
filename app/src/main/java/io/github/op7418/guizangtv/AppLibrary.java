package io.github.op7418.guizangtv;

import android.animation.Animator;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import java.text.Collator;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Full-screen 5-column app grid with 3-state (Browse / Edit / Drag) management. */
final class AppLibrary {
    private static final int COLUMNS = 5;
    private static final long DEFAULT_LONG_PRESS_MS = 500L;
    private static final String PREFS = "app-library";
    private static final String KEY_ORDER = "order";
    private static final String KEY_HIDDEN = "hidden";

    private final FrameHomeActivity a;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AppLibraryPolicy.ModeState state = new AppLibraryPolicy.ModeState();
    private final AppLibraryPolicy.OkKeyState okKeyState = new AppLibraryPolicy.OkKeyState();

    private Dialog dialog;
    private FrameLayout stage;
    private ImageView backdrop;
    private ScrollView scroll;
    private LinearLayout rows;
    private TextView statusBadge;
    private TextView countView;
    private TextView showHiddenButton;
    private LinearLayout actionOverlay;

    private int backdropRequest;
    private int renderGeneration;
    private Runnable pendingEnsureVisible;
    private boolean showHidden;
    private String focusedId;
    private String okTargetId;
    private int okScheduledGeneration;
    private List<String> installedIds = new ArrayList<>();
    private List<String> fullOrder = new ArrayList<>();
    private Set<String> hiddenIds = new LinkedHashSet<>();
    private List<String> visibleIds = new ArrayList<>();
    private final List<View> cards = new ArrayList<>();
    private final List<Animator> jiggleAnimators = new ArrayList<>();

    private final Runnable okLongPressRunnable = () -> {
        if (!AppLibraryPolicy.isCallbackValid(showing(), renderGeneration, okScheduledGeneration)
                || actionOverlay != null || okTargetId == null) {
            return;
        }
        if (okKeyState.onLongPressTimeout() != AppLibraryPolicy.OK_LONG_PRESS_TRIGGER) {
            return;
        }
        String targetId = okTargetId;
        if (state.mode == AppLibraryPolicy.MODE_BROWSE) {
            state.enterDrag(targetId);
            focusedId = targetId;
            render();
        } else if (state.mode == AppLibraryPolicy.MODE_EDIT) {
            showCardActions(targetId);
        }
    };

    AppLibrary(FrameHomeActivity activity) {
        a = activity;
    }

    boolean showing() {
        return dialog != null && dialog.isShowing();
    }

    void show() {
        if (showing()) return;
        state.mode = AppLibraryPolicy.MODE_BROWSE;
        state.grabbedId = null;
        showHidden = false;
        focusedId = null;
        cancelOkTimerAndReset();
        loadData();

        dialog = new Dialog(a) {
            @Override
            public void onBackPressed() {
                handleBack();
            }

            @Override
            public boolean dispatchKeyEvent(KeyEvent event) {
                int keyCode = event.getKeyCode();
                int action = event.getAction();
                if (keyCode == KeyEvent.KEYCODE_MENU && action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    cancelOkTimerAndReset();
                    if (actionOverlay != null) {
                        closeActionOverlay();
                    } else if (state.mode == AppLibraryPolicy.MODE_BROWSE) {
                        state.enterEdit();
                        render();
                    } else if (state.mode == AppLibraryPolicy.MODE_EDIT) {
                        if (focusedId != null && visibleIds.contains(focusedId)) {
                            showCardActions(focusedId);
                        } else {
                            state.onBack();
                            showHidden = false;
                            render();
                        }
                    } else if (state.mode == AppLibraryPolicy.MODE_DRAG) {
                        state.dropToEdit();
                        render();
                    }
                    return true;
                }

                if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                    boolean cardFocused = actionOverlay == null && isAnyCardFocused();
                    if (action == KeyEvent.ACTION_DOWN) {
                        if (!cardFocused) {
                            return okKeyState.longPressConsumed || super.dispatchKeyEvent(event);
                        }
                        int decision = okKeyState.onDown(keyCode, event.getRepeatCount());
                        if (decision == AppLibraryPolicy.OK_START_TIMER) {
                            okTargetId = focusedId;
                            okScheduledGeneration = renderGeneration;
                            mainHandler.removeCallbacks(okLongPressRunnable);
                            if (state.mode != AppLibraryPolicy.MODE_DRAG) {
                                long timeout = ViewConfiguration.getLongPressTimeout();
                                mainHandler.postDelayed(okLongPressRunnable, timeout > 0 ? timeout : DEFAULT_LONG_PRESS_MS);
                            }
                        }
                        return true;
                    }
                    if (action == KeyEvent.ACTION_UP) {
                        if (okKeyState.tracking && okKeyState.keyCode == keyCode) {
                            mainHandler.removeCallbacks(okLongPressRunnable);
                            int decision = okKeyState.onUp(keyCode, event.isCanceled());
                            String targetId = okTargetId != null ? okTargetId : focusedId;
                            okTargetId = null;
                            if (decision == AppLibraryPolicy.OK_SHORT_PRESS && actionOverlay == null && targetId != null) {
                                handleOkShortPress(targetId);
                            }
                            return true;
                        }
                    }
                }
                return super.dispatchKeyEvent(event);
            }
        };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setOnDismissListener(d -> {
            renderGeneration++;
            cancelPendingCallbacks();
            cancelOkTimerAndReset();
            cancelJiggleAnimators();
            state.mode = AppLibraryPolicy.MODE_BROWSE;
            state.grabbedId = null;
            showHidden = false;
            actionOverlay = null;
            a.updateRotation();
            if (a.surface != null && !a.surface.controls.isEmpty()) {
                a.surface.controls.get(0).requestFocus();
            }
        });
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setLayout(-1, -1);
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }

        stage = new FrameLayout(a);
        stage.setBackgroundColor(0xFF121619);
        backdrop = new ImageView(a);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        stage.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        View shade = new View(a);
        shade.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xC2080C0F, 0x7D080C0F}));
        stage.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout panel = new LinearLayout(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(a.dp(70), a.dp(28), a.dp(70), 0);

        LinearLayout header = new LinearLayout(a);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleView = label("全部应用", 28, 0xF2FFFFFF);
        header.addView(titleView, new LinearLayout.LayoutParams(-2, -2));

        statusBadge = label("", 13, 0xF2FFFFFF);
        statusBadge.setPadding(a.dp(12), a.dp(4), a.dp(12), a.dp(4));
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(-2, -2);
        badgeParams.leftMargin = a.dp(14);
        header.addView(statusBadge, badgeParams);

        header.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1));

        countView = label("", 14, 0xBFFFFFFF);
        LinearLayout.LayoutParams countParams = new LinearLayout.LayoutParams(-2, -2);
        countParams.rightMargin = a.dp(14);
        header.addView(countView, countParams);

        showHiddenButton = pillButton("", this::toggleShowHidden);
        header.addView(showHiddenButton, new LinearLayout.LayoutParams(-2, a.dp(32)));

        LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(-1, a.dp(44));
        headerParams.bottomMargin = a.dp(6);
        panel.addView(header, headerParams);

        scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalFadingEdgeEnabled(false);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);

        rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setClipChildren(false);
        rows.setClipToPadding(false);
        rows.setPadding(a.dp(10), a.dp(12), a.dp(10), a.dp(40));
        scroll.addView(rows, new ScrollView.LayoutParams(-1, -2));

        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        stage.addView(panel, new FrameLayout.LayoutParams(-1, -1));
        stage.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { }
            @Override public void onViewDetachedFromWindow(View v) {
                cancelPendingCallbacks();
                cancelOkTimerAndReset();
                cancelJiggleAnimators();
            }
        });
        dialog.setContentView(stage);
        loadBackdrop(a.wallpaperDrawable());
        a.updateRotation();
        render();
    }

    void close() {
        renderGeneration++;
        cancelPendingCallbacks();
        cancelOkTimerAndReset();
        cancelJiggleAnimators();
        backdropRequest++;
        if (dialog != null) {
            dialog.dismiss();
        }
    }

    private void handleOkShortPress(String targetId) {
        if (state.mode == AppLibraryPolicy.MODE_DRAG) {
            state.dropToEdit();
            focusedId = targetId;
            render();
        } else if (state.mode == AppLibraryPolicy.MODE_EDIT) {
            state.enterDrag(targetId);
            focusedId = targetId;
            render();
        } else {
            close();
            a.open(targetId);
        }
    }

    private boolean isAnyCardFocused() {
        if (dialog == null) return false;
        View current = dialog.getCurrentFocus();
        return current != null && cards.contains(current);
    }

    private void cancelPendingCallbacks() {
        cancelEnsureVisible();
        mainHandler.removeCallbacks(okLongPressRunnable);
    }

    private void cancelOkTimerAndReset() {
        mainHandler.removeCallbacks(okLongPressRunnable);
        okKeyState.reset();
        okTargetId = null;
    }

    private void cancelEnsureVisible() {
        if (scroll != null && pendingEnsureVisible != null) {
            scroll.removeCallbacks(pendingEnsureVisible);
        }
        pendingEnsureVisible = null;
    }

    private void cancelJiggleAnimators() {
        for (Animator animator : jiggleAnimators) {
            animator.cancel();
        }
        jiggleAnimators.clear();
    }

    private void handleBack() {
        if (actionOverlay != null) {
            closeActionOverlay();
            return;
        }
        if (state.onBack()) {
            if (state.mode == AppLibraryPolicy.MODE_BROWSE) {
                showHidden = false;
            }
            render();
            return;
        }
        close();
    }

    private void toggleShowHidden() {
        cancelOkTimerAndReset();
        if (state.mode == AppLibraryPolicy.MODE_BROWSE) {
            state.enterEdit();
            showHidden = true;
        } else {
            if (state.mode == AppLibraryPolicy.MODE_DRAG) {
                state.dropToEdit();
            }
            showHidden = !showHidden;
        }
        render();
    }

    private void loadData() {
        a.items.discover();
        installedIds = new ArrayList<>(a.items.names.keySet());
        installedIds.removeIf(id -> id.startsWith("hdmi:") || a.resolveLaunchIntent(id) == null);
        Collator collator = Collator.getInstance(Locale.CHINA);
        installedIds.sort((x, y) -> collator.compare(a.items.name(x), a.items.name(y)));

        SharedPreferences prefs = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        List<String> savedOrder = readJsonList(prefs.getString(KEY_ORDER, "[]"));
        hiddenIds = new LinkedHashSet<>(readJsonList(prefs.getString(KEY_HIDDEN, "[]")));
        fullOrder = AppLibraryPolicy.mergeOrder(savedOrder, installedIds, hiddenIds, true);
    }

    private void saveState() {
        a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_ORDER, new JSONArray(fullOrder).toString())
                .putString(KEY_HIDDEN, new JSONArray(new ArrayList<>(hiddenIds)).toString())
                .apply();
    }

    private List<String> readJsonList(String raw) {
        List<String> list = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                String item = array.optString(i, "");
                if (!item.isEmpty() && !list.contains(item)) {
                    list.add(item);
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private void render() {
        renderGeneration++;
        cancelEnsureVisible();
        cancelJiggleAnimators();
        for (View c : cards) {
            c.animate().cancel();
            c.setRotation(0f);
        }
        boolean includeHidden = state.mode != AppLibraryPolicy.MODE_BROWSE && showHidden;
        visibleIds = AppLibraryPolicy.mergeOrder(fullOrder, installedIds, hiddenIds, includeHidden);
        int hiddenCount = AppLibraryPolicy.countInstalledHidden(installedIds, hiddenIds);

        if (state.mode == AppLibraryPolicy.MODE_DRAG) {
            statusBadge.setVisibility(View.VISIBLE);
            statusBadge.setText("移动中 · 确定放下");
            statusBadge.setBackground(WallpaperMaterial.rounded(0x4D90CAF9, a.dp(12)));
        } else if (state.mode == AppLibraryPolicy.MODE_EDIT) {
            statusBadge.setVisibility(View.VISIBLE);
            statusBadge.setText("编辑模式");
            statusBadge.setBackground(WallpaperMaterial.rounded(0x28FFFFFF, a.dp(12)));
        } else {
            statusBadge.setVisibility(View.GONE);
        }

        countView.setText("共 " + visibleIds.size() + " 个应用");

        if (AppLibraryPolicy.shouldShowHiddenToggle(state.mode, hiddenCount)) {
            showHiddenButton.setVisibility(View.VISIBLE);
            showHiddenButton.setText(includeHidden
                    ? "收起已隐藏 (" + hiddenCount + ")"
                    : "已隐藏 (" + hiddenCount + ")");
        } else {
            showHiddenButton.setVisibility(View.GONE);
        }

        rows.removeAllViews();
        cards.clear();
        buildGrid();

        if (visibleIds.isEmpty()) {
            TextView empty = label(
                    state.mode != AppLibraryPolicy.MODE_BROWSE
                            ? "当前没有可显示的应用，可点右上角「已隐藏」恢复"
                            : "未发现可打开的应用",
                    16, 0xBFFFFFFF);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, a.dp(80), 0, 0);
            rows.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            if (showHiddenButton.getVisibility() == View.VISIBLE) {
                showHiddenButton.requestFocus();
            }
            return;
        }

        int focusIndex = 0;
        if (focusedId != null) {
            int found = visibleIds.indexOf(focusedId);
            if (found >= 0) focusIndex = found;
        }
        if (state.grabbedId != null) {
            int grabbedIndex = visibleIds.indexOf(state.grabbedId);
            if (grabbedIndex >= 0) focusIndex = grabbedIndex;
        }
        cards.get(focusIndex).requestFocus();
    }

    private void buildGrid() {
        int totalRows = (visibleIds.size() + COLUMNS - 1) / COLUMNS;
        for (int r = 0; r < totalRows; r++) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipChildren(false);
            row.setClipToPadding(false);
            for (int c = 0; c < COLUMNS; c++) {
                int index = r * COLUMNS + c;
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, a.dp(120), 1);
                if (c < COLUMNS - 1) cell.rightMargin = a.dp(16);
                if (index < visibleIds.size()) {
                    View card = createCard(visibleIds.get(index), index);
                    row.addView(card, cell);
                    cards.add(card);
                } else {
                    row.addView(new View(a), cell);
                }
            }
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            if (r < totalRows - 1) rowParams.bottomMargin = a.dp(14);
            rows.addView(row, rowParams);
        }

        boolean hasHiddenPill = showHiddenButton.getVisibility() == View.VISIBLE;
        if (!cards.isEmpty() && hasHiddenPill) {
            showHiddenButton.setNextFocusDownId(cards.get(0).getId());
            showHiddenButton.setNextFocusLeftId(showHiddenButton.getId());
            showHiddenButton.setNextFocusRightId(showHiddenButton.getId());
        }

        for (int i = 0; i < cards.size(); i++) {
            View v = cards.get(i);
            int r = i / COLUMNS;
            int c = i % COLUMNS;
            int left = Math.max(0, i - 1);
            int right = Math.min(cards.size() - 1, i + 1);
            int up = r > 0 ? (r - 1) * COLUMNS + c : -1;
            int down = r + 1 < totalRows ? Math.min(cards.size() - 1, (r + 1) * COLUMNS + c) : i;
            v.setNextFocusLeftId(cards.get(left).getId());
            v.setNextFocusRightId(cards.get(right).getId());
            if (up >= 0) {
                v.setNextFocusUpId(cards.get(up).getId());
            } else if (state.mode != AppLibraryPolicy.MODE_DRAG && hasHiddenPill) {
                v.setNextFocusUpId(showHiddenButton.getId());
            } else {
                v.setNextFocusUpId(v.getId());
            }
            v.setNextFocusDownId(cards.get(down).getId());
        }
    }

    private View createCard(String id, int index) {
        boolean isHidden = hiddenIds.contains(id);
        boolean isGrabbed = state.mode == AppLibraryPolicy.MODE_DRAG && id.equals(state.grabbedId);

        FrameLayout card = new FrameLayout(a);
        card.setId(View.generateViewId());
        card.setFocusable(true);
        card.setFocusableInTouchMode(true);
        card.setClickable(true);
        card.setAlpha(isHidden && !isGrabbed ? 0.52f : 1.0f);

        LinearLayout inner = new LinearLayout(a);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER);
        inner.setPadding(a.dp(10), a.dp(12), a.dp(10), a.dp(10));

        ImageView icon = new ImageView(a);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImageDrawable(loadIcon(id));
        icon.setBackground(WallpaperMaterial.rounded(0x18FFFFFF, a.dp(12)));
        icon.setClipToOutline(true);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(a.dp(50), a.dp(50));
        iconParams.bottomMargin = a.dp(10);
        inner.addView(icon, iconParams);

        String display = a.items.name(id);
        if (isHidden && !isGrabbed) display = display + "（已隐藏）";

        TextView name = label(display, 14, 0xEBFFFFFF);
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setMaxLines(1);
        name.setEllipsize(TextUtils.TruncateAt.END);
        inner.addView(name, new LinearLayout.LayoutParams(-1, -2));

        card.addView(inner, new FrameLayout.LayoutParams(-1, -1));

        if (isGrabbed) {
            DragArrowsView arrows = new DragArrowsView(
                    a,
                    AppLibraryPolicy.canMoveUp(index, COLUMNS),
                    AppLibraryPolicy.canMoveDown(index, visibleIds.size(), COLUMNS),
                    AppLibraryPolicy.canMoveLeft(index),
                    AppLibraryPolicy.canMoveRight(index, visibleIds.size()));
            card.addView(arrows, new FrameLayout.LayoutParams(-1, -1));
        }

        card.setContentDescription(display);
        decorateCard(card, name, false, false, isGrabbed);

        if (state.mode == AppLibraryPolicy.MODE_EDIT && ValueAnimator.areAnimatorsEnabled()) {
            startJiggle(card, index);
        }

        card.setOnFocusChangeListener((v, focus) -> {
            if (focus) {
                focusedId = id;
                ensureVisible(card);
            }
            decorateCard(card, name, focus, true, isGrabbed);
        });
        card.setOnClickListener(v -> {
            if (!okKeyState.longPressConsumed) {
                handleOkShortPress(id);
            }
        });
        card.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN
                    && state.mode == AppLibraryPolicy.MODE_DRAG
                    && id.equals(state.grabbedId)) {
                int delta = 0;
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) delta = -1;
                else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) delta = 1;
                else if (keyCode == KeyEvent.KEYCODE_DPAD_UP) delta = -COLUMNS;
                else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) delta = COLUMNS;
                if (delta != 0) {
                    moveInVisibleOrder(id, delta);
                    return true;
                }
            }
            return false;
        });
        return card;
    }

    private void startJiggle(View card, int index) {
        float startAngle = (index % 2 == 0) ? -1.2f : 1.2f;
        card.setRotation(startAngle);
        ObjectAnimator animator = ObjectAnimator.ofFloat(card, View.ROTATION, startAngle, -startAngle);
        animator.setDuration(155);
        animator.setStartDelay((index % COLUMNS) * 35L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        animator.setInterpolator(new LinearInterpolator());
        animator.start();
        jiggleAnimators.add(animator);
    }

    private void moveInVisibleOrder(String id, int delta) {
        int index = visibleIds.indexOf(id);
        if (index < 0) return;
        int targetIndex = Math.max(0, Math.min(visibleIds.size() - 1, index + delta));
        if (targetIndex == index) return;

        if (showHidden) {
            fullOrder = AppLibraryPolicy.moveItem(fullOrder, id, delta);
        } else {
            String targetId = visibleIds.get(targetIndex);
            int fullFrom = fullOrder.indexOf(id);
            int fullTo = fullOrder.indexOf(targetId);
            if (fullFrom >= 0 && fullTo >= 0) {
                fullOrder = AppLibraryPolicy.moveItem(fullOrder, id, fullTo - fullFrom);
            }
        }
        focusedId = id;
        saveState();
        render();
    }

    private void showCardActions(String id) {
        if (actionOverlay != null) closeActionOverlay();
        focusedId = id;
        boolean isHidden = hiddenIds.contains(id);

        actionOverlay = new LinearLayout(a);
        actionOverlay.setOrientation(LinearLayout.VERTICAL);
        actionOverlay.setGravity(Gravity.CENTER);
        actionOverlay.setBackgroundColor(0xA6080C0F);
        actionOverlay.setClickable(true);
        actionOverlay.setOnClickListener(v -> closeActionOverlay());

        LinearLayout sheet = new LinearLayout(a);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(a.dp(24), a.dp(20), a.dp(24), a.dp(20));
        sheet.setBackground(WallpaperMaterial.rounded(0xEB1D242B, a.dp(20)));
        sheet.setClickable(true);

        TextView heading = label(a.items.name(id), 20, 0xF2FFFFFF);
        heading.setPadding(a.dp(8), 0, a.dp(8), a.dp(12));
        sheet.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        List<View> buttons = new ArrayList<>();
        buttons.add(sheetButton(isHidden ? "恢复显示" : "隐藏应用", () -> {
            closeActionOverlay();
            hiddenIds = AppLibraryPolicy.toggleHidden(hiddenIds, id);
            saveState();
            render();
        }));
        if (AppLibraryPolicy.canUninstall(id, a.getPackageName())) {
            buttons.add(sheetButton("卸载应用", () -> {
                closeActionOverlay();
                Intent deleteIntent = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + id));
                try {
                    a.startActivity(deleteIntent);
                } catch (RuntimeException unavailable) {
                    a.message("无法启动卸载界面");
                }
            }));
        }
        buttons.add(sheetButton("取消", this::closeActionOverlay));

        for (int i = 0; i < buttons.size(); i++) {
            View b = buttons.get(i);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(a.dp(300), a.dp(44));
            if (i < buttons.size() - 1) bp.bottomMargin = a.dp(6);
            sheet.addView(b, bp);
            b.setNextFocusUpId(buttons.get(Math.max(0, i - 1)).getId());
            b.setNextFocusDownId(buttons.get(Math.min(buttons.size() - 1, i + 1)).getId());
        }

        actionOverlay.addView(sheet, new LinearLayout.LayoutParams(-2, -2));
        stage.addView(actionOverlay, new FrameLayout.LayoutParams(-1, -1));
        buttons.get(0).requestFocus();
    }

    private void closeActionOverlay() {
        if (actionOverlay != null) {
            stage.removeView(actionOverlay);
            actionOverlay = null;
            int idx = focusedId != null ? visibleIds.indexOf(focusedId) : 0;
            if (idx >= 0 && idx < cards.size()) {
                cards.get(idx).requestFocus();
            } else if (!cards.isEmpty()) {
                cards.get(0).requestFocus();
            } else if (showHiddenButton.getVisibility() == View.VISIBLE) {
                showHiddenButton.requestFocus();
            }
        }
    }

    private TextView sheetButton(String text, Runnable action) {
        TextView v = label(text, 16, 0xEBFFFFFF);
        v.setId(View.generateViewId());
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(a.dp(14), 0, a.dp(14), 0);
        v.setFocusable(true);
        v.setFocusableInTouchMode(true);
        v.setClickable(true);
        v.setBackground(WallpaperMaterial.rounded(0x1AFFFFFF, a.dp(12)));
        v.setOnFocusChangeListener((view, focus) -> {
            v.setBackground(WallpaperMaterial.rounded(focus ? 0xF5F5F4EF : 0x1AFFFFFF, a.dp(12)));
            v.setTextColor(focus ? 0xFF202321 : 0xEBFFFFFF);
        });
        v.setOnClickListener(view -> action.run());
        return v;
    }

    private TextView pillButton(String text, Runnable action) {
        TextView v = label(text, 13, 0xEBFFFFFF);
        v.setId(View.generateViewId());
        v.setGravity(Gravity.CENTER);
        v.setPadding(a.dp(14), 0, a.dp(14), 0);
        v.setFocusable(true);
        v.setFocusableInTouchMode(true);
        v.setClickable(true);
        v.setBackground(WallpaperMaterial.rounded(0x24FFFFFF, a.dp(16)));
        v.setOnFocusChangeListener((view, focus) -> {
            v.setBackground(WallpaperMaterial.rounded(focus ? 0xF5F5F4EF : 0x24FFFFFF, a.dp(16)));
            v.setTextColor(focus ? 0xFF202321 : 0xEBFFFFFF);
        });
        v.setOnClickListener(view -> action.run());
        return v;
    }

    private void decorateCard(View card, TextView name, boolean focus, boolean animate, boolean grabbed) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(a.dp(16));
        if (grabbed) {
            bg.setColor(0xCC1E3A5F);
            bg.setStroke(a.dp(2), 0xFF90CAF9);
            name.setTextColor(0xFFFFFFFF);
        } else if (state.mode == AppLibraryPolicy.MODE_EDIT) {
            bg.setColor(focus ? 0xF5F5F4EF : 0x24FFFFFF);
            bg.setStroke(a.dp(1.5f), focus ? 0xFFFFFFFF : 0x88FFFFFF, a.dp(6), a.dp(4));
            name.setTextColor(focus ? 0xFF202321 : 0xEBFFFFFF);
        } else {
            bg.setColor(focus ? 0xF5F5F4EF : 0x24FFFFFF);
            name.setTextColor(focus ? 0xFF202321 : 0xEBFFFFFF);
        }
        card.setBackground(bg);

        float scale = (focus || grabbed) ? 1.06f : 1.0f;
        card.animate().cancel();
        if (animate) {
            card.animate().scaleX(scale).scaleY(scale)
                    .setDuration(140)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        } else {
            card.setScaleX(scale);
            card.setScaleY(scale);
        }
    }

    private void ensureVisible(View card) {
        cancelEnsureVisible();
        if (scroll == null || card == null) return;
        final int gen = renderGeneration;
        pendingEnsureVisible = () -> {
            pendingEnsureVisible = null;
            if (!AppLibraryPolicy.isCallbackValid(showing(), renderGeneration, gen)) return;
            if (scroll == null || !scroll.isAttachedToWindow() || !card.isAttachedToWindow()) return;
            if (!isDescendantOf(scroll, card)) return;
            Rect rect = new Rect();
            card.getDrawingRect(rect);
            scroll.offsetDescendantRectToMyCoords(card, rect);
            int pad = a.dp(12);
            int top = scroll.getScrollY();
            int height = scroll.getHeight();
            if (rect.top - pad < top) {
                scroll.smoothScrollTo(0, Math.max(0, rect.top - pad));
            } else if (rect.bottom + pad > top + height) {
                scroll.smoothScrollTo(0, rect.bottom + pad - height);
            }
        };
        scroll.post(pendingEnsureVisible);
    }

    static boolean isDescendantOf(ViewGroup ancestor, View target) {
        if (ancestor == null || target == null) return false;
        ViewParent parent = target.getParent();
        while (parent != null) {
            if (parent == ancestor) return true;
            parent = parent.getParent();
        }
        return false;
    }

    private Drawable loadIcon(String id) {
        PackageManager pm = a.getPackageManager();
        try {
            return pm.getApplicationIcon(id);
        } catch (PackageManager.NameNotFoundException ignored) {
            return HomeIcons.get(a, id, 0xF2FFFFFF);
        }
    }

    private void loadBackdrop(Drawable source) {
        int request = ++backdropRequest;
        WallpaperMaterial.request(source, 42, image -> {
            if (request == backdropRequest && showing() && image != null
                    && backdrop != null && backdrop.isAttachedToWindow()) {
                backdrop.setImageBitmap(image);
            }
        });
    }

    private TextView label(String s, int size, int color) {
        TextView v = new TextView(a);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setTypeface(Build.VERSION.SDK_INT >= 28
                ? Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), 300, false)
                : Typeface.create("sans-serif-light", Typeface.NORMAL));
        v.setIncludeFontPadding(false);
        return v;
    }

    /** Crisp vector 4-way edge arrows for the currently grabbed card in Drag mode. */
    private final class DragArrowsView extends View {
        private final boolean up;
        private final boolean down;
        private final boolean left;
        private final boolean right;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        DragArrowsView(Context context, boolean up, boolean down, boolean left, boolean right) {
            super(context);
            this.up = up;
            this.down = down;
            this.left = left;
            this.right = right;
            paint.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            float halfBase = a.dp(4.5f);
            float tipLen = a.dp(5f);
            float inset = a.dp(4.5f);
            float cx = w / 2f;
            float cy = h / 2f;

            drawTriangle(canvas, up, cx, inset, cx - halfBase, inset + tipLen, cx + halfBase, inset + tipLen);
            drawTriangle(canvas, down, cx, h - inset, cx - halfBase, h - inset - tipLen, cx + halfBase, h - inset - tipLen);
            drawTriangle(canvas, left, inset, cy, inset + tipLen, cy - halfBase, inset + tipLen, cy + halfBase);
            drawTriangle(canvas, right, w - inset, cy, w - inset - tipLen, cy - halfBase, w - inset - tipLen, cy + halfBase);
        }

        private void drawTriangle(Canvas canvas, boolean enabled, float x1, float y1, float x2, float y2, float x3, float y3) {
            paint.setColor(enabled ? 0xF2FFFFFF : 0x33FFFFFF);
            path.reset();
            path.moveTo(x1, y1);
            path.lineTo(x2, y2);
            path.lineTo(x3, y3);
            path.close();
            canvas.drawPath(path, paint);
        }
    }
}
