package io.github.op7418.guizangtv;

import android.app.Dialog;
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
import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Full-screen 5-column app grid matching HomeSettings glass aesthetics. */
final class AppLibrary {
    private static final int COLUMNS = 5;

    private final FrameHomeActivity a;
    private Dialog dialog;
    private ImageView backdrop;
    private int backdropRequest;

    AppLibrary(FrameHomeActivity activity) {
        a = activity;
    }

    boolean showing() {
        return dialog != null && dialog.isShowing();
    }

    void show() {
        if (showing()) return;
        a.items.discover();
        List<String> ids = new ArrayList<>(a.items.names.keySet());
        ids.removeIf(id -> id.startsWith("hdmi:") || a.resolveLaunchIntent(id) == null);
        Collator collator = Collator.getInstance(Locale.CHINA);
        ids.sort((x, y) -> collator.compare(a.items.name(x), a.items.name(y)));

        dialog = new Dialog(a) {
            @Override
            public void onBackPressed() {
                close();
            }
        };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setOnDismissListener(d -> {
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

        FrameLayout stage = new FrameLayout(a);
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
        panel.setPadding(a.dp(70), a.dp(36), a.dp(70), a.dp(28));

        LinearLayout header = new LinearLayout(a);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.BOTTOM);
        TextView title = label("全部应用", 28, 0xF2FFFFFF);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView count = label("共 " + ids.size() + " 个应用", 14, 0xBFFFFFFF);
        header.addView(count, new LinearLayout.LayoutParams(-2, -2));
        panel.addView(header, new LinearLayout.LayoutParams(-1, a.dp(52)));

        ScrollView scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);

        LinearLayout rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setClipChildren(false);
        rows.setClipToPadding(false);
        rows.setPadding(a.dp(6), a.dp(14), a.dp(6), a.dp(18));
        scroll.addView(rows, new ScrollView.LayoutParams(-1, -2));

        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, 0, 1);
        scrollParams.topMargin = a.dp(8);
        scrollParams.bottomMargin = a.dp(8);
        panel.addView(scroll, scrollParams);

        List<View> cards = buildGrid(rows, scroll, ids);

        if (ids.isEmpty()) {
            TextView empty = label("未发现可打开的应用", 16, 0xBFFFFFFF);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, a.dp(80), 0, 0);
            rows.addView(empty, new LinearLayout.LayoutParams(-1, -2));
        }

        TextView footer = label("方向键选择  ·  确定打开  ·  返回退出", 13, 0xA6FFFFFF);
        panel.addView(footer, new LinearLayout.LayoutParams(-1, a.dp(26)));

        stage.addView(panel, new FrameLayout.LayoutParams(-1, -1));
        dialog.setContentView(stage);
        loadBackdrop(a.wallpaperDrawable());
        a.updateRotation();

        if (!cards.isEmpty()) {
            cards.get(0).requestFocus();
        }
    }

    void close() {
        backdropRequest++;
        if (dialog != null) {
            dialog.dismiss();
        }
    }

    private List<View> buildGrid(LinearLayout rows, ScrollView scroll, List<String> ids) {
        List<View> cards = new ArrayList<>(ids.size());
        int totalRows = (ids.size() + COLUMNS - 1) / COLUMNS;
        for (int r = 0; r < totalRows; r++) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipChildren(false);
            row.setClipToPadding(false);
            for (int c = 0; c < COLUMNS; c++) {
                int index = r * COLUMNS + c;
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, a.dp(132), 1);
                if (c < COLUMNS - 1) cell.rightMargin = a.dp(16);
                if (index < ids.size()) {
                    View card = createCard(ids.get(index), scroll);
                    row.addView(card, cell);
                    cards.add(card);
                } else {
                    row.addView(new View(a), cell);
                }
            }
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            if (r < totalRows - 1) rowParams.bottomMargin = a.dp(16);
            rows.addView(row, rowParams);
        }

        for (int i = 0; i < cards.size(); i++) {
            View v = cards.get(i);
            int r = i / COLUMNS;
            int c = i % COLUMNS;
            int left = Math.max(0, i - 1);
            int right = Math.min(cards.size() - 1, i + 1);
            int up = r > 0 ? (r - 1) * COLUMNS + c : i;
            int down = r + 1 < totalRows ? Math.min(cards.size() - 1, (r + 1) * COLUMNS + c) : i;
            v.setNextFocusLeftId(cards.get(left).getId());
            v.setNextFocusRightId(cards.get(right).getId());
            v.setNextFocusUpId(cards.get(up).getId());
            v.setNextFocusDownId(cards.get(down).getId());
        }
        return cards;
    }

    private View createCard(String id, ScrollView scroll) {
        LinearLayout card = new LinearLayout(a);
        card.setId(View.generateViewId());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(a.dp(12), a.dp(14), a.dp(12), a.dp(12));
        card.setFocusable(true);
        card.setFocusableInTouchMode(true);
        card.setClickable(true);

        ImageView icon = new ImageView(a);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImageDrawable(loadIcon(id));
        icon.setBackground(WallpaperMaterial.rounded(0x18FFFFFF, a.dp(14)));
        icon.setClipToOutline(true);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(a.dp(56), a.dp(56));
        iconParams.bottomMargin = a.dp(12);
        card.addView(icon, iconParams);

        TextView name = label(a.items.name(id), 14, 0xEBFFFFFF);
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setMaxLines(1);
        name.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(name, new LinearLayout.LayoutParams(-1, -2));

        card.setContentDescription(a.items.name(id));
        decorateCard(card, name, false, false);

        card.setOnFocusChangeListener((v, focus) -> {
            decorateCard(card, name, focus, true);
            if (focus) {
                ensureVisible(scroll, card);
            }
        });
        card.setOnClickListener(v -> {
            close();
            a.open(id);
        });
        card.setOnKeyListener((v, keyCode, event) ->
                (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER)
                        && event.getAction() == KeyEvent.ACTION_DOWN
                        && event.getRepeatCount() > 0);
        return card;
    }

    private void decorateCard(LinearLayout card, TextView name, boolean focus, boolean animate) {
        card.setBackground(WallpaperMaterial.rounded(focus ? 0xF5F5F4EF : 0x24FFFFFF, a.dp(16)));
        name.setTextColor(focus ? 0xFF202321 : 0xEBFFFFFF);
        float scale = focus ? 1.06f : 1.0f;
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

    private void ensureVisible(ScrollView scroll, View card) {
        scroll.post(() -> {
            Rect rect = new Rect();
            card.getDrawingRect(rect);
            scroll.offsetDescendantRectToMyCoords(card, rect);
            int pad = a.dp(16);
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
