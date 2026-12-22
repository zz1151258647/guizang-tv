package io.github.op7418.guizangtv;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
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

/** Full-screen 5-column app grid with frosted-glass management (reorder & hide). */
final class AppLibrary {
    private static final int COLUMNS = 5;
    private static final String PREFS = "app-library";
    private static final String KEY_ORDER = "order";
    private static final String KEY_HIDDEN = "hidden";

    private final FrameHomeActivity a;
    private Dialog dialog;
    private FrameLayout stage;
    private ImageView backdrop;
    private LinearLayout panel;
    private ScrollView scroll;
    private LinearLayout rows;
    private TextView titleView;
    private TextView countView;
    private TextView manageButton;
    private TextView showHiddenButton;
    private TextView footerView;
    private LinearLayout actionOverlay;

    private int backdropRequest;
    private boolean manageMode;
    private boolean showHidden;
    private String grabbedId;
    private String focusedId;
    private List<String> installedIds = new ArrayList<>();
    private List<String> fullOrder = new ArrayList<>();
    private Set<String> hiddenIds = new LinkedHashSet<>();
    private List<String> visibleIds = new ArrayList<>();
    private final List<View> cards = new ArrayList<>();

    AppLibrary(FrameHomeActivity activity) {
        a = activity;
    }

    boolean showing() {
        return dialog != null && dialog.isShowing();
    }

    void show() {
        if (showing()) return;
        manageMode = false;
        showHidden = false;
        grabbedId = null;
        focusedId = null;
        loadData();

        dialog = new Dialog(a) {
            @Override
            public void onBackPressed() {
                handleBack();
            }

            @Override
            public boolean dispatchKeyEvent(KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_MENU) {
                    if (actionOverlay != null) {
                        closeActionOverlay();
                    } else {
                        toggleManageMode();
                    }
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }
        };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setOnDismissListener(d -> {
            manageMode = false;
            showHidden = false;
            grabbedId = null;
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

        panel = new LinearLayout(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(a.dp(70), a.dp(28), a.dp(70), a.dp(22));

        LinearLayout header = new LinearLayout(a);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        titleView = label("全部应用", 28, 0xF2FFFFFF);
        header.addView(titleView, new LinearLayout.LayoutParams(0, -2, 1));

        countView = label("", 14, 0xBFFFFFFF);
        LinearLayout.LayoutParams countParams = new LinearLayout.LayoutParams(-2, -2);
        countParams.rightMargin = a.dp(14);
        header.addView(countView, countParams);

        showHiddenButton = pillButton("", this::toggleShowHidden);
        LinearLayout.LayoutParams hiddenParams = new LinearLayout.LayoutParams(-2, a.dp(34));
        hiddenParams.rightMargin = a.dp(10);
        header.addView(showHiddenButton, hiddenParams);

        manageButton = pillButton("管理", this::toggleManageMode);
        header.addView(manageButton, new LinearLayout.LayoutParams(-2, a.dp(34)));

        panel.addView(header, new LinearLayout.LayoutParams(-1, a.dp(44)));

        scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(a.dp(18));
        scroll.setClipChildren(true);
        scroll.setClipToPadding(true);

        rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setClipChildren(false);
        rows.setClipToPadding(false);
        rows.setPadding(a.dp(10), a.dp(10), a.dp(10), a.dp(10));
        scroll.addView(rows, new ScrollView.LayoutParams(-1, -2));

        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, 0, 1);
        scrollParams.topMargin = a.dp(8);
        panel.addView(scroll, scrollParams);

        footerView = label("", 13, 0xA6FFFFFF);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(-1, a.dp(28));
        footerParams.topMargin = a.dp(10);
        panel.addView(footerView, footerParams);

        stage.addView(panel, new FrameLayout.LayoutParams(-1, -1));
        dialog.setContentView(stage);
        loadBackdrop(a.wallpaperDrawable());
        a.updateRotation();
        render();
    }

    void close() {
        backdropRequest++;
        if (dialog != null) {
            dialog.dismiss();
        }
    }

    private void handleBack() {
        if (actionOverlay != null) {
            closeActionOverlay();
            return;
        }
        if (grabbedId != null) {
            grabbedId = null;
            render();
            return;
        }
        if (manageMode) {
            manageMode = false;
            showHidden = false;
            render();
            return;
        }
        close();
    }

    private void toggleManageMode() {
        grabbedId = null;
        manageMode = !manageMode;
        if (!manageMode) {
            showHidden = false;
        }
        render();
    }

    private void toggleShowHidden() {
        grabbedId = null;
        showHidden = !showHidden;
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
        visibleIds = AppLibraryPolicy.mergeOrder(fullOrder, installedIds, hiddenIds, manageMode && showHidden);
        int hiddenCount = AppLibraryPolicy.countInstalledHidden(installedIds, hiddenIds);

        titleView.setText(manageMode ? "全部应用 · 管理模式" : "全部应用");
        countView.setText("共 " + visibleIds.size() + " 个应用");
        manageButton.setText(manageMode ? "完成管理" : "管理");

        if (manageMode) {
            showHiddenButton.setVisibility(View.VISIBLE);
            showHiddenButton.setText((showHidden ? "隐藏已隐藏" : "显示已隐藏") + " (" + hiddenCount + ")");
            footerView.setText(grabbedId != null
                    ? "拖动排序中：方向键直接移动位置  ·  确定 / 返回放下"
                    : "方向键选择  ·  确定操作（移动 / 隐藏 / 恢复）  ·  返回退出管理");
        } else {
            showHiddenButton.setVisibility(View.GONE);
            footerView.setText("方向键选择  ·  确定打开  ·  菜单键 / 右上角「管理」排序隐藏  ·  返回退出");
        }

        rows.removeAllViews();
        cards.clear();
        buildGrid();

        if (visibleIds.isEmpty()) {
            TextView empty = label(
                    manageMode ? "当前没有可显示的应用，可开启「显示已隐藏」恢复" : "未发现可打开的应用",
                    16, 0xBFFFFFFF);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, a.dp(80), 0, 0);
            rows.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            manageButton.requestFocus();
            return;
        }

        int focusIndex = 0;
        if (focusedId != null) {
            int found = visibleIds.indexOf(focusedId);
            if (found >= 0) focusIndex = found;
        }
        if (grabbedId != null) {
            int grabbedIndex = visibleIds.indexOf(grabbedId);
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
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, a.dp(116), 1);
                if (c < COLUMNS - 1) cell.rightMargin = a.dp(16);
                if (index < visibleIds.size()) {
                    View card = createCard(visibleIds.get(index));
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

        int topHeaderTarget = manageMode && showHiddenButton.getVisibility() == View.VISIBLE
                ? showHiddenButton.getId()
                : manageButton.getId();
        if (!cards.isEmpty()) {
            manageButton.setNextFocusDownId(cards.get(0).getId());
            showHiddenButton.setNextFocusDownId(cards.get(0).getId());
        }
        manageButton.setNextFocusLeftId(showHiddenButton.getVisibility() == View.VISIBLE
                ? showHiddenButton.getId() : manageButton.getId());
        manageButton.setNextFocusRightId(manageButton.getId());
        showHiddenButton.setNextFocusRightId(manageButton.getId());
        showHiddenButton.setNextFocusLeftId(showHiddenButton.getId());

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
            v.setNextFocusUpId(up >= 0 ? cards.get(up).getId() : (grabbedId != null ? v.getId() : topHeaderTarget));
            v.setNextFocusDownId(cards.get(down).getId());
        }
    }

    private View createCard(String id) {
        boolean isHidden = hiddenIds.contains(id);
        boolean isGrabbed = id.equals(grabbedId);

        LinearLayout card = new LinearLayout(a);
        card.setId(View.generateViewId());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(a.dp(10), a.dp(12), a.dp(10), a.dp(10));
        card.setFocusable(true);
        card.setFocusableInTouchMode(true);
        card.setClickable(true);
        card.setAlpha(isHidden && !isGrabbed ? 0.52f : 1.0f);

        ImageView icon = new ImageView(a);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImageDrawable(loadIcon(id));
        icon.setBackground(WallpaperMaterial.rounded(0x18FFFFFF, a.dp(12)));
        icon.setClipToOutline(true);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(a.dp(48), a.dp(48));
        iconParams.bottomMargin = a.dp(10);
        card.addView(icon, iconParams);

        String display = a.items.name(id);
        if (isGrabbed) display = "⇄ " + display;
        else if (isHidden) display = display + "（已隐藏）";

        TextView name = label(display, 14, 0xEBFFFFFF);
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setMaxLines(1);
        name.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(name, new LinearLayout.LayoutParams(-1, -2));

        card.setContentDescription(display);
        decorateCard(card, name, false, false, isGrabbed);

        card.setOnFocusChangeListener((v, focus) -> {
            if (focus) focusedId = id;
            decorateCard(card, name, focus, true, isGrabbed);
            if (focus) ensureVisible(card);
        });
        card.setOnClickListener(v -> {
            if (grabbedId != null) {
                grabbedId = null;
                render();
            } else if (manageMode) {
                showCardActions(id);
            } else {
                close();
                a.open(id);
            }
        });
        card.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            if ((keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER)
                    && event.getRepeatCount() > 0) {
                return true;
            }
            if (grabbedId != null && grabbedId.equals(id)) {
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
        int index = visibleIds.indexOf(id);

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
        buttons.add(sheetButton("拖动排序（方向键直接移动）", () -> {
            closeActionOverlay();
            grabbedId = id;
            render();
        }));
        if (index > 0) {
            buttons.add(sheetButton("前移一位", () -> {
                closeActionOverlay();
                moveInVisibleOrder(id, -1);
            }));
        }
        if (index >= 0 && index < visibleIds.size() - 1) {
            buttons.add(sheetButton("后移一位", () -> {
                closeActionOverlay();
                moveInVisibleOrder(id, 1);
            }));
        }
        buttons.add(sheetButton(isHidden ? "恢复显示" : "隐藏应用", () -> {
            closeActionOverlay();
            hiddenIds = AppLibraryPolicy.toggleHidden(hiddenIds, id);
            saveState();
            render();
        }));
        buttons.add(sheetButton("取消", this::closeActionOverlay));

        for (int i = 0; i < buttons.size(); i++) {
            View b = buttons.get(i);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(a.dp(320), a.dp(44));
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
            } else {
                manageButton.requestFocus();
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
        TextView v = label(text, 14, 0xEBFFFFFF);
        v.setId(View.generateViewId());
        v.setGravity(Gravity.CENTER);
        v.setPadding(a.dp(16), 0, a.dp(16), 0);
        v.setFocusable(true);
        v.setFocusableInTouchMode(true);
        v.setClickable(true);
        v.setBackground(WallpaperMaterial.rounded(0x28FFFFFF, a.dp(17)));
        v.setOnFocusChangeListener((view, focus) -> {
            v.setBackground(WallpaperMaterial.rounded(focus ? 0xF5F5F4EF : 0x28FFFFFF, a.dp(17)));
            v.setTextColor(focus ? 0xFF202321 : 0xEBFFFFFF);
        });
        v.setOnClickListener(view -> action.run());
        return v;
    }

    private void decorateCard(LinearLayout card, TextView name, boolean focus, boolean animate, boolean grabbed) {
        int bgColor;
        if (grabbed) {
            bgColor = focus ? 0xFFE3F2FD : 0x6690CAF9;
        } else {
            bgColor = focus ? 0xF5F5F4EF : 0x24FFFFFF;
        }
        card.setBackground(WallpaperMaterial.rounded(bgColor, a.dp(16)));
        name.setTextColor(focus ? 0xFF202321 : 0xEBFFFFFF);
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
        scroll.post(() -> {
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
        });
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
            if (request == backdropRequest && showing() && image != null && backdrop != null) {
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
}
