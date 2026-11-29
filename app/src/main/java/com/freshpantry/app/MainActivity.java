package com.freshpantry.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

public final class MainActivity extends Activity {
    private static final int PAPER = 0xfff7f4ec;
    private static final int SURFACE = 0xfffefcf7;
    private static final int INK = 0xff302b40;
    private static final int NAVY = 0xff292841;
    private static final int NAVY_LIGHT = 0xff393851;
    private static final int SUB = 0xff625d6d;
    private static final int LINE = 0xffded9cd;
    private static final int PLUM = 0xff5a4268;
    private static final int LILAC = 0xffeee5f1;
    private static final int PEACH = 0xfff7e3d0;
    private static final int APRICOT = 0xffffcb9d;
    private static final int BROWN = 0xff774222;
    private static final int RED = 0xff823c3d;
    private static final int BLUSH = 0xfff4dede;
    private static final int MINT = 0xffe8eee4;
    private static final int GREEN = 0xff435941;
    private static final int WHITE = 0xffffffff;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final int NOTIFICATION_REQUEST = 13;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.SIMPLIFIED_CHINESE);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.SIMPLIFIED_CHINESE);
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("M月d日", Locale.SIMPLIFIED_CHINESE);
    private static final String[] ZONES = {PantryStore.FRIDGE, PantryStore.FREEZER, PantryStore.PANTRY};
    private static final String[] ZONE_NAMES = {"冷藏", "冷冻", "常温"};
    private static final String[] TABS = {"食材", "购物", "设置"};
    private static final String[] NAV_ICONS = {"basket", "list", "gear"};

    private final ExecutorService storage = Executors.newSingleThreadExecutor();
    private PantryStore store;
    private List<PantryStore.Food> foods = Collections.emptyList();
    private List<PantryStore.ShoppingItem> shopping = Collections.emptyList();
    private boolean ready;
    private boolean busy;
    private boolean reminders;
    private int tab;
    private int filter;
    private boolean showSoon;
    private LinearLayout mast;
    private LinearLayout body;
    private LinearLayout nav;
    private ScrollView scroll;
    private String notice;
    private AlertDialog modal;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            tab = Math.max(0, Math.min(2, state.getInt("tab")));
            filter = Math.max(0, Math.min(3, state.getInt("filter")));
            showSoon = state.getBoolean("showSoon");
        }
        shell();
        render(false);
    }

    @Override protected void onResume() {
        super.onResume();
        reload();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("tab", tab);
        state.putInt("filter", filter);
        state.putBoolean("showSoon", showSoon);
    }

    @Override protected void onDestroy() {
        if (modal != null) modal.dismiss();
        storage.shutdown();
        super.onDestroy();
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != NOTIFICATION_REQUEST) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            changeReminders(true);
        } else {
            notice = "通知权限未开启，可在系统设置中修改。";
            render(true);
        }
    }

    private void shell() {
        LinearLayout root = column();
        root.setBackgroundColor(PAPER);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarContrastEnforced(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                Insets keyboard = insets.getInsets(WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, keyboard.bottom));
                return insets;
            });
        } else {
            getWindow().setStatusBarColor(PAPER);
            getWindow().setNavigationBarColor(PAPER);
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }

        mast = row();
        mast.setGravity(Gravity.CENTER_VERTICAL);
        mast.setPadding(dp(18), 0, dp(18), 0);
        root.addView(mast, new LinearLayout.LayoutParams(MATCH, dp(57)));

        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        body = column();
        body.setPadding(dp(18), dp(4), dp(18), dp(18));
        scroll.addView(body, new ScrollView.LayoutParams(MATCH, WRAP));
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));

        View rule = new View(this);
        rule.setBackgroundColor(LINE);
        root.addView(rule, new LinearLayout.LayoutParams(MATCH, dp(1)));
        nav = row();
        nav.setBackgroundColor(SURFACE);
        nav.setPadding(dp(8), dp(5), dp(8), dp(5));
        root.addView(nav, new LinearLayout.LayoutParams(MATCH, WRAP));
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(light, light);
            }
        }
        root.requestApplyInsets();
    }

    private void reload() {
        runStorage(null, null);
    }

    private void change(Supplier<String> write) {
        if (!ready || busy) return;
        busy = true;
        runStorage(write, () -> busy = false);
    }

    private void runStorage(Supplier<String> write, Runnable finished) {
        if (storage.isShutdown()) return;
        storage.execute(() -> {
            try {
                if (store == null) {
                    store = PantryStore.get(getApplicationContext());
                    ReminderReceiver.ensureScheduled(getApplicationContext());
                }
                String result = write == null ? null : write.get();
                List<PantryStore.Food> nextFood = store.foods();
                List<PantryStore.ShoppingItem> nextShopping = store.shopping();
                boolean nextReminder = store.remindersEnabled();
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    if (finished != null) finished.run();
                    foods = nextFood;
                    shopping = nextShopping;
                    reminders = nextReminder;
                    ready = true;
                    if (result != null) notice = result;
                    render(true);
                });
            } catch (RuntimeException error) {
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    if (finished != null) finished.run();
                    notice = "暂时无法读取或保存，请重试。";
                    render(true);
                });
            }
        });
    }

    private void render(boolean keepScroll) {
        final int height = keepScroll ? scroll.getScrollY() : 0;
        mast.removeAllViews();
        nav.removeAllViews();
        body.removeAllViews();
        renderMast();
        renderNav();
        if (notice != null) add(body, info(notice), 0, 10);
        if (!ready) {
            if (notice == null) add(body, text("正在读取本机清单…", 14, SUB, false), 9, 0);
            else add(body, button("重新读取", false, this::reload), 5, 0);
        } else if (tab == 0) {
            renderPantry();
        } else if (tab == 1) {
            renderShopping();
        } else {
            renderSettings();
        }
        scroll.post(() -> scroll.scrollTo(0, height));
    }

    private void renderMast() {
        Icon mark = new Icon("fruit", APRICOT);
        mark.setBackground(shape(NAVY, 11, 0));
        mast.addView(mark, new LinearLayout.LayoutParams(dp(34), dp(34)));
        mast.addView(gap(9));
        TextView brand = text("鲜期", 23, INK, true);
        mast.addView(brand, new LinearLayout.LayoutParams(0, WRAP, 1));
        mast.addView(text(DAY.format(LocalDate.now()), 12, SUB, true), new LinearLayout.LayoutParams(WRAP, WRAP));
    }

    private void renderNav() {
        for (int i = 0; i < TABS.length; i++) {
            int next = i;
            boolean selected = tab == i;
            LinearLayout item = column();
            item.setMinimumHeight(dp(51));
            item.setPadding(0, dp(4), 0, dp(4));
            item.setGravity(Gravity.CENTER);
            item.setBackground(ripple(selected ? LILAC : SURFACE, 13, 0, false));
            item.setContentDescription(TABS[i]);
            item.setSelected(selected);
            item.setFocusable(true);
            item.setOnClickListener(view -> {
                if (tab == next) return;
                tab = next;
                notice = null;
                render(false);
            });
            item.addView(new Icon(NAV_ICONS[i], selected ? PLUM : SUB), new LinearLayout.LayoutParams(dp(26), dp(24)));
            TextView label = text(TABS[i], 11, selected ? PLUM : SUB, selected);
            label.setGravity(Gravity.CENTER);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            item.addView(label, new LinearLayout.LayoutParams(WRAP, WRAP));
            LinearLayout.LayoutParams bounds = new LinearLayout.LayoutParams(0, WRAP, 1);
            if (i > 0) bounds.leftMargin = dp(4);
            nav.addView(item, bounds);
        }
    }

    private void renderPantry() {
        LocalDate today = LocalDate.now();
        int needsReview = 0;
        int overdue = 0;
        for (PantryStore.Food item : foods) {
            long days = item.daysRemaining(today);
            if (days <= 2) needsReview++;
            if (days < 0) overdue++;
        }
        add(body, pantryHero(needsReview, overdue), 5, 0);
        add(body, sectionTitle("我的食材", "添加食材", () -> openFood(null)), 20, 0);
        if (foods.isEmpty()) {
            add(body, emptyPanel("食材清单还是空的", "记下食材名称、存放位置和日期，先处理临期的。", "载入示例",
                    () -> change(() -> store.addSampleFoods() > 0 ? "已载入示例食材。" : "示例已在清单中。")), 10, 0);
            return;
        }
        add(body, filters(), 10, 0);
        int shown = 0;
        for (PantryStore.Food item : foods) {
            if (filter > 0 && !ZONES[filter - 1].equals(item.zone)) continue;
            if (showSoon && item.daysRemaining(today) > 2) continue;
            add(body, foodRow(item, today), 7, 0);
            shown++;
        }
        if (shown == 0) {
            String title = showSoon ? "这里暂无临期食材" : "这里暂无食材";
            String detail = showSoon ? "可恢复全部日期，或切换存放位置。" : "切换存放位置可以查看其他食材。";
            add(body, emptyPanel(title, detail, null, null), 8, 0);
        }
    }

    private View pantryHero(int needsReview, int overdue) {
        FrameLayout holder = new FrameLayout(this);
        holder.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {NAVY, NAVY_LIGHT}));
        GradientDrawable background = (GradientDrawable) holder.getBackground();
        background.setCornerRadius(dp(19));
        holder.setClipToOutline(true);

        Art poster = new Art();
        FrameLayout.LayoutParams art = new FrameLayout.LayoutParams(dp(133), dp(131), Gravity.END | Gravity.BOTTOM);
        holder.addView(poster, art);
        LinearLayout words = column();
        words.setPadding(dp(17), dp(16), dp(111), dp(14));
        words.setMinimumHeight(dp(156));
        holder.addView(words, new FrameLayout.LayoutParams(MATCH, WRAP));
        add(words, text("先用这些", 14, 0xffe7dfec, true), 0, 0);
        LinearLayout metric = row();
        metric.setGravity(Gravity.BOTTOM);
        TextView number = text(String.valueOf(needsReview), 46, APRICOT, true);
        number.setTypeface(Typeface.create("serif", Typeface.BOLD));
        metric.addView(number, new LinearLayout.LayoutParams(WRAP, WRAP));
        TextView unit = text("项需留意", 13, 0xfff4ded1, true);
        LinearLayout.LayoutParams unitFrame = new LinearLayout.LayoutParams(WRAP, WRAP);
        unitFrame.setMargins(dp(7), 0, 0, dp(7));
        metric.addView(unit, unitFrame);
        add(words, metric, 1, 0);
        String summary = overdue == 0 ? "两天内到期" : "含 " + overdue + " 项已过期";
        add(words, text(summary, 12, 0xffeee1d9, false), 2, 0);
        String action = showSoon ? "查看全部日期" : "查看临期食材";
        add(words, text(action + "  ›", 12, APRICOT, true), 7, 0);
        holder.setFocusable(true);
        holder.setSelected(showSoon);
        holder.setContentDescription(action + " · " + needsReview + " 项需留意");
        holder.setOnClickListener(view -> {
            showSoon = !showSoon;
            render(false);
        });
        holder.setForeground(new RippleDrawable(ColorStateList.valueOf(0x27ffffff), null, shape(WHITE, 19, 0)));
        return holder;
    }

    private LinearLayout sectionTitle(String title, String action, Runnable click) {
        LinearLayout row = row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = heading(title, 22);
        row.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1));
        row.addView(button(action, true, click), new LinearLayout.LayoutParams(WRAP, WRAP));
        return row;
    }

    private View filters() {
        LinearLayout group = row();
        String[] options = {"全部", "冷藏", "冷冻", "常温"};
        for (int i = 0; i < options.length; i++) {
            int which = i;
            Button chip = chip(options[i], filter == i, () -> {
                filter = which;
                render(true);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1);
            if (i > 0) p.leftMargin = dp(5);
            group.addView(chip, p);
        }
        return group;
    }

    private View foodRow(PantryStore.Food item, LocalDate today) {
        LinearLayout wrapper = row();
        wrapper.setGravity(Gravity.CENTER_VERTICAL);
        wrapper.setMinimumHeight(dp(76));
        wrapper.setPadding(dp(10), dp(8), dp(9), dp(8));
        wrapper.setBackground(ripple(SURFACE, 12, LINE, false));
        wrapper.setContentDescription("编辑食材 · " + item.name);
        wrapper.setFocusable(true);
        wrapper.setOnClickListener(view -> openFood(item));

        int zone = zoneIndex(item.zone);
        int tileTone = new int[] {LILAC, 0xffe2e8f2, MINT}[zone];
        int iconTone = new int[] {PLUM, 0xff415f85, GREEN}[zone];
        Icon zoneIcon = new Icon(new String[] {"cold", "snow", "jar"}[zone], iconTone);
        zoneIcon.setBackground(shape(tileTone, 10, 0));
        wrapper.addView(zoneIcon, new LinearLayout.LayoutParams(dp(37), dp(37)));
        wrapper.addView(gap(9));
        LinearLayout title = column();
        title.addView(text(item.name, 16, INK, true), new LinearLayout.LayoutParams(MATCH, WRAP));
        String quantity = item.quantity.isEmpty() ? zoneName(item.zone) : item.quantity + " · " + zoneName(item.zone);
        add(title, text(quantity, 12, SUB, false), 3, 0);
        wrapper.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1));

        long days = item.daysRemaining(today);
        LinearLayout dates = column();
        dates.setGravity(Gravity.END);
        String label = days < 0 ? "已过期" : days == 0 ? "今天到期" : days == 1 ? "明天到期" : "还有 " + days + " 天";
        dates.addView(pill(label, days < 0 ? RED : days <= 1 ? BROWN : PLUM, days < 0 ? BLUSH : days <= 1 ? PEACH : LILAC));
        String shortDate = item.expiresOn.getYear() == today.getYear() ? SHORT_DATE.format(item.expiresOn) : DATE.format(item.expiresOn);
        TextView due = text(shortDate, 11, SUB, false);
        due.setGravity(Gravity.END);
        add(dates, due, 3, 0);
        wrapper.addView(gap(5));
        wrapper.addView(dates, new LinearLayout.LayoutParams(WRAP, WRAP));
        return wrapper;
    }

    private View emptyPanel(String title, String detail, String action, Runnable event) {
        LinearLayout panel = panel(14);
        add(panel, heading(title, 17), 0, 0);
        add(panel, text(detail, 13, SUB, false), 4, 0);
        if (action != null) {
            LinearLayout controls = row();
            controls.addView(button(action, false, event));
            add(panel, controls, 8, 0);
        }
        return panel;
    }

    private void renderShopping() {
        long todo = shopping.stream().filter(item -> !item.checked).count();
        int done = shopping.size() - (int) todo;
        add(body, heading("购物清单", 29), 8, 0);
        add(body, text(todo + " 项待买 · " + done + " 项已买", 14, SUB, false), 5, 0);
        add(body, button("添加购物项", true, this::openShopping), 15, 0);
        if (shopping.isEmpty()) {
            add(body, emptyPanel("购物清单是空的", "想起要买的东西就记下来，买到后勾选。", null, null), 13, 0);
            return;
        }
        if (todo > 0) renderShoppingSection("待买", false);
        if (done > 0) renderShoppingSection("已买", true);
    }

    private void renderShoppingSection(String title, boolean checked) {
        add(body, heading(title, 17), 18, 0);
        for (PantryStore.ShoppingItem item : shopping) {
            if (item.checked != checked) continue;
            LinearLayout row = row();
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(shape(SURFACE, 11, LINE));
            row.setPadding(dp(5), dp(3), dp(7), dp(3));
            CheckBox box = new CheckBox(this);
            box.setText(item.name);
            box.setTextColor(item.checked ? SUB : INK);
            box.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            box.setButtonTintList(ColorStateList.valueOf(PLUM));
            box.setMinHeight(dp(49));
            box.setChecked(item.checked);
            box.setContentDescription((item.checked ? "取消已买 · " : "标记已买 · ") + item.name);
            if (item.checked) box.setPaintFlags(box.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            box.setOnClickListener(view -> change(() -> {
                store.setShoppingChecked(item.id, !item.checked);
                return null;
            }));
            row.addView(box, new LinearLayout.LayoutParams(0, WRAP, 1));
            Button remove = button("删除", false, () -> confirmShoppingRemoval(item));
            remove.setContentDescription("删除购物项 · " + item.name);
            row.addView(remove, new LinearLayout.LayoutParams(WRAP, WRAP));
            add(body, row, 6, 0);
        }
    }

    private void renderSettings() {
        add(body, heading("设置", 29), 8, 0);
        LinearLayout preferences = panel(14);
        boolean allowed = hasNotifications();
        LinearLayout reminderRow = row();
        reminderRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout description = column();
        description.addView(heading("到期提醒", 16));
        add(description, text("每天约 19:00 提醒今天、明天到期和已过期的食材。", 13, SUB, false), 5, 0);
        reminderRow.addView(description, new LinearLayout.LayoutParams(0, WRAP, 1));
        Switch toggle = new Switch(this);
        toggle.setContentDescription("到期提醒");
        toggle.setChecked(reminders && allowed);
        toggle.setMinWidth(dp(52));
        toggle.setMinHeight(dp(48));
        toggle.setThumbTintList(new ColorStateList(new int[][] {{android.R.attr.state_checked}, {}}, new int[] {PLUM, 0xff766b7c}));
        toggle.setTrackTintList(new ColorStateList(new int[][] {{android.R.attr.state_checked}, {}}, new int[] {0xffd9c4e0, 0xffded7df}));
        toggle.setOnCheckedChangeListener((view, enabled) -> {
            if (enabled && !hasNotifications() && Build.VERSION.SDK_INT >= 33) {
                requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_REQUEST);
                return;
            }
            changeReminders(enabled);
        });
        reminderRow.addView(toggle, new LinearLayout.LayoutParams(WRAP, WRAP));
        add(preferences, reminderRow, 0, 0);
        add(body, preferences, 13, 0);
        LinearLayout storageBox = panel(14);
        add(storageBox, heading("本机存储", 16), 0, 0);
        add(storageBox, text("食材和购物清单保存在当前设备。离线时也可以添加和修改。", 13, SUB, false), 5, 0);
        add(body, storageBox, 9, 0);
    }

    private boolean hasNotifications() {
        return Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private void changeReminders(boolean value) {
        change(() -> {
            store.setRemindersEnabled(value);
            return value ? "提醒已开启，通常在每天 19:00 附近送达。" : "到期提醒已关闭。";
        });
    }

    private void openFood(PantryStore.Food existing) {
        if (busy) return;
        LocalDate[] expiry = {existing == null ? LocalDate.now().plusDays(2) : existing.expiresOn};
        String[] zone = {existing == null ? (filter == 0 ? PantryStore.FRIDGE : ZONES[filter - 1]) : existing.zone};
        LinearLayout form = column();
        add(form, heading(existing == null ? "添加食材" : "编辑食材", 24), 0, 0);
        EditText name = field(form, "食材名称", existing == null ? "" : existing.name, PantryStore.MAX_NAME_LENGTH);
        EditText quantity = field(form, "数量", existing == null ? "" : existing.quantity, PantryStore.MAX_QUANTITY_LENGTH);
        add(form, text("存放位置", 13, INK, true), 11, 0);
        LinearLayout zones = row();
        Button[] chips = new Button[ZONES.length];
        for (int i = 0; i < ZONES.length; i++) {
            String choice = ZONES[i];
            chips[i] = chip(ZONE_NAMES[i], choice.equals(zone[0]), () -> {
                zone[0] = choice;
                for (int j = 0; j < chips.length; j++) markChip(chips[j], ZONES[j].equals(choice));
            });
            LinearLayout.LayoutParams width = new LinearLayout.LayoutParams(0, WRAP, 1);
            if (i > 0) width.leftMargin = dp(5);
            zones.addView(chips[i], width);
        }
        add(form, zones, 5, 0);
        add(form, text("到期日期", 13, INK, true), 10, 0);
        Button date = button(DATE.format(expiry[0]) + "   ›", false, () -> {});
        date.setContentDescription("选择到期日期");
        if (Build.VERSION.SDK_INT >= 30) date.setStateDescription(DATE.format(expiry[0]));
        date.setOnClickListener(view -> datePicker(expiry, date));
        add(form, date, 5, 0);
        TextView error = text("", 12, RED, true);
        error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        error.setVisibility(View.GONE);
        add(form, error, 6, 0);
        LinearLayout actions = row();
        Button cancel = button("取消", false, () -> modal.dismiss());
        Button save = button("保存食材", true, () -> {
            String label = name.getText().toString().trim();
            String count = quantity.getText().toString().trim();
            if (label.isEmpty()) {
                error.setText("请填写食材名称。");
                error.setVisibility(View.VISIBLE);
                name.requestFocus();
                return;
            }
            LocalDate value = expiry[0];
            String place = zone[0];
            modal.dismiss();
            change(() -> {
                if (existing == null) {
                    store.addFood(label, count, place, value);
                    return "已添加「" + label + "」。";
                }
                return store.updateFood(existing.id, label, count, place, value) ? "已保存「" + label + "」。" : "这项食材已从清单移除。";
            });
        });
        actions.addView(cancel, new LinearLayout.LayoutParams(0, WRAP, 1));
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, WRAP, 1);
        right.leftMargin = dp(7);
        actions.addView(save, right);
        add(form, actions, 13, 0);
        if (existing != null) {
            Button consumed = button("已用完", false, () -> { modal.dismiss(); confirmUsed(existing); });
            consumed.setTextColor(RED);
            add(form, consumed, 7, 0);
        }
        showModal(form);
    }

    private void datePicker(LocalDate[] date, Button field) {
        LocalDate initial = date[0];
        DatePickerDialog picker = new DatePickerDialog(this, R.style.FreshPantryPicker, (view, year, month, day) -> {
            date[0] = LocalDate.of(year, month + 1, day);
            field.setText(DATE.format(date[0]) + "   ›");
            if (Build.VERSION.SDK_INT >= 30) field.setStateDescription(DATE.format(date[0]));
        }, initial.getYear(), initial.getMonthValue() - 1, initial.getDayOfMonth());
        picker.setButton(DatePickerDialog.BUTTON_POSITIVE, "确定", picker);
        picker.setButton(DatePickerDialog.BUTTON_NEGATIVE, "取消", picker);
        picker.show();
    }

    private void openShopping() {
        if (busy) return;
        LinearLayout form = column();
        add(form, heading("添加购物项", 24), 0, 0);
        EditText name = field(form, "购物项名称", "", PantryStore.MAX_NAME_LENGTH);
        TextView error = text("请填写购物项名称。", 12, RED, true);
        error.setVisibility(View.GONE);
        add(form, error, 6, 0);
        LinearLayout actions = row();
        actions.addView(button("取消", false, () -> modal.dismiss()), new LinearLayout.LayoutParams(0, WRAP, 1));
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, WRAP, 1);
        right.leftMargin = dp(7);
        actions.addView(button("加入清单", true, () -> {
            String value = name.getText().toString().trim();
            if (value.isEmpty()) {
                error.setVisibility(View.VISIBLE);
                name.requestFocus();
                return;
            }
            modal.dismiss();
            change(() -> {
                store.addShopping(value);
                return "已加入购物清单。";
            });
        }), right);
        add(form, actions, 12, 0);
        showModal(form);
    }

    private void confirmUsed(PantryStore.Food item) {
        confirm("这项食材已用完？", "确认后，「" + item.name + "」将从食材清单和提醒中移除。", "确认用完", () -> change(() -> {
            store.removeFood(item.id);
            return "已从清单移除「" + item.name + "」。";
        }));
    }

    private void confirmShoppingRemoval(PantryStore.ShoppingItem item) {
        confirm("删除购物项？", "将从购物清单移除「" + item.name + "」。", "确认删除", () -> change(() -> {
            store.removeShopping(item.id);
            return "已删除「" + item.name + "」。";
        }));
    }

    private void confirm(String title, String subtitle, String action, Runnable event) {
        LinearLayout content = column();
        add(content, heading(title, 22), 0, 0);
        add(content, text(subtitle, 14, SUB, false), 7, 0);
        LinearLayout buttons = row();
        buttons.addView(button("取消", false, () -> modal.dismiss()), new LinearLayout.LayoutParams(0, WRAP, 1));
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, WRAP, 1);
        right.leftMargin = dp(7);
        buttons.addView(button(action, true, () -> { modal.dismiss(); event.run(); }), right);
        add(content, buttons, 15, 0);
        showModal(content);
    }

    private void showModal(LinearLayout form) {
        if (modal != null && modal.isShowing()) modal.dismiss();
        form.setPadding(dp(18), dp(17), dp(18), dp(19));
        form.setFocusableInTouchMode(true);
        form.setBackground(shape(SURFACE, 19, LINE));
        ScrollView viewport = new ScrollView(this);
        viewport.setFillViewport(true);
        viewport.setVerticalScrollBarEnabled(false);
        viewport.addView(form, new ScrollView.LayoutParams(MATCH, WRAP));
        AlertDialog active = new AlertDialog.Builder(this).setView(viewport).create();
        modal = active;
        active.setOnDismissListener(dialog -> {
            if (modal == active) modal = null;
        });
        active.show();
        if (active.getWindow() != null) {
            int device = getResources().getDisplayMetrics().widthPixels;
            active.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            active.getWindow().setLayout(Math.min(device - dp(24), dp(460)), WRAP);
            active.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }
        form.requestFocus();
    }

    private EditText field(LinearLayout form, String label, String value, int limit) {
        add(form, text(label, 13, INK, true), 11, 0);
        EditText entry = new EditText(this);
        entry.setSingleLine(true);
        entry.setMinimumHeight(dp(44));
        entry.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        entry.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        entry.setTextColor(INK);
        entry.setHintTextColor(SUB);
        entry.setHint(label);
        entry.setContentDescription(label);
        entry.setText(value);
        entry.setFilters(new InputFilter[] {new InputFilter.LengthFilter(limit)});
        entry.setPadding(dp(10), dp(5), dp(10), dp(5));
        entry.setBackground(shape(PAPER, 8, LINE));
        entry.setOnFocusChangeListener((view, focused) -> entry.setBackground(shape(PAPER, 8, focused ? PLUM : LINE)));
        add(form, entry, 5, 0);
        return entry;
    }

    private int zoneIndex(String zone) {
        for (int i = 0; i < ZONES.length; i++) if (ZONES[i].equals(zone)) return i;
        return 0;
    }

    private String zoneName(String zone) { return ZONE_NAMES[zoneIndex(zone)]; }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        return col;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private View gap(int width) {
        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(dp(width), 0));
        return spacer;
    }

    private void add(LinearLayout parent, View child, int top, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, WRAP);
        p.setMargins(0, dp(top), 0, dp(bottom));
        parent.addView(child, p);
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        label.setTextColor(color);
        label.setIncludeFontPadding(false);
        label.setLineSpacing(dp(2), 1);
        label.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return label;
    }

    private TextView heading(String value, int size) {
        TextView heading = text(value, size, INK, true);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        return heading;
    }

    private TextView info(String value) {
        TextView message = text(value, 13, PLUM, true);
        message.setBackground(shape(LILAC, 9, 0));
        message.setPadding(dp(11), dp(9), dp(11), dp(9));
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        return message;
    }

    private TextView pill(String value, int fg, int bg) {
        TextView view = text(value, 11, fg, true);
        view.setPadding(dp(6), dp(4), dp(6), dp(4));
        view.setGravity(Gravity.CENTER);
        view.setBackground(shape(bg, 7, 0));
        return view;
    }

    private LinearLayout panel(int padding) {
        LinearLayout panel = column();
        int pad = dp(padding);
        panel.setPadding(pad, pad, pad, pad);
        panel.setBackground(shape(SURFACE, 13, LINE));
        return panel;
    }

    private Button button(String label, boolean primary, Runnable click) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(label);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setMinWidth(0);
        view.setMinimumWidth(0);
        view.setMinHeight(dp(48));
        view.setMinimumHeight(dp(48));
        view.setPadding(dp(10), dp(6), dp(10), dp(6));
        view.setGravity(Gravity.CENTER);
        view.setStateListAnimator(null);
        view.setTextColor(primary ? WHITE : PLUM);
        view.setBackground(ripple(primary ? NAVY : SURFACE, 9, primary ? 0 : LINE, primary));
        view.setOnClickListener(ignored -> click.run());
        return view;
    }

    private Button chip(String label, boolean selected, Runnable click) {
        Button view = button(label, false, click);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        view.setPadding(dp(3), dp(6), dp(3), dp(6));
        markChip(view, selected);
        return view;
    }

    private void markChip(Button chip, boolean selected) {
        chip.setSelected(selected);
        chip.setBackground(ripple(selected ? LILAC : SURFACE, 9, selected ? 0xffbca8c5 : LINE, false));
    }

    private GradientDrawable shape(int fill, int radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radius));
        if (stroke != 0) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private RippleDrawable ripple(int fill, int radius, int stroke, boolean dark) {
        return new RippleDrawable(ColorStateList.valueOf(dark ? 0x31ffffff : 0x235c4270),
                shape(fill, radius, stroke), shape(WHITE, radius, 0));
    }

    private final class Icon extends View {
        private final String kind;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(String kind, int color) {
            super(MainActivity.this);
            this.kind = kind;
            paint.setColor(color);
            paint.setStrokeWidth(1.65f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStyle(Paint.Style.STROKE);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float size = Math.min(Math.min(getWidth(), getHeight()) * .80f, dp(23));
            canvas.save();
            canvas.translate((getWidth() - size) / 2, (getHeight() - size) / 2);
            canvas.scale(size / 24, size / 24);
            switch (kind) {
                case "fruit" -> {
                    canvas.drawRoundRect(4, 8, 20, 22, 7, 7, paint);
                    canvas.drawArc(11, 3, 20, 10, 205, 103, false, paint);
                    canvas.drawLine(12, 8, 14, 5, paint);
                }
                case "basket" -> {
                    outline(canvas, 3, 10, 5, 20, 19, 20, 21, 10, 3, 10);
                    canvas.drawLine(7, 10, 10, 5, paint);
                    canvas.drawLine(14, 5, 17, 10, paint);
                    canvas.drawLine(10, 13, 10, 17, paint);
                    canvas.drawLine(14, 13, 14, 17, paint);
                }
                case "list" -> {
                    canvas.drawRoundRect(5, 4, 19, 21, 3, 3, paint);
                    outline(canvas, 8, 10, 9, 11, 11, 8);
                    outline(canvas, 8, 16, 9, 17, 11, 14);
                    canvas.drawLine(13, 10, 16, 10, paint);
                    canvas.drawLine(13, 16, 16, 16, paint);
                }
                case "gear" -> {
                    canvas.drawLine(4, 6, 20, 6, paint);
                    canvas.drawLine(4, 12, 20, 12, paint);
                    canvas.drawLine(4, 18, 20, 18, paint);
                    canvas.drawRoundRect(7, 4, 10, 8, 1, 1, paint);
                    canvas.drawRoundRect(14, 10, 17, 14, 1, 1, paint);
                    canvas.drawRoundRect(9, 16, 12, 20, 1, 1, paint);
                }
                case "cold" -> {
                    canvas.drawRoundRect(6, 3, 18, 21, 3, 3, paint);
                    canvas.drawLine(6, 10, 18, 10, paint);
                    canvas.drawLine(9, 6, 9, 8, paint);
                    canvas.drawLine(9, 13, 9, 16, paint);
                }
                case "snow" -> {
                    for (int i = 0; i < 3; i++) {
                        canvas.drawLine(12, 3, 12, 21, paint);
                        outline(canvas, 9, 5, 12, 8, 15, 5);
                        outline(canvas, 9, 19, 12, 16, 15, 19);
                        canvas.rotate(60, 12, 12);
                    }
                }
                default -> {
                    canvas.drawRoundRect(6, 7, 18, 21, 3, 3, paint);
                    canvas.drawRoundRect(6, 3, 18, 7, 1, 1, paint);
                    canvas.drawRoundRect(9, 11, 15, 17, 2, 2, paint);
                }
            }
            canvas.restore();
        }

        private void outline(Canvas canvas, float... points) {
            Path path = new Path();
            path.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
            canvas.drawPath(path, paint);
        }
    }

    private final class Art extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Art() {
            super(MainActivity.this);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.scale(getWidth() / 140f, getHeight() / 135f);
            paint.setColor(0xff45425e);
            canvas.drawCircle(99, 81, 55, paint);
            paint.setColor(0xffa57f9a);
            canvas.drawCircle(28, 48, 3, paint);
            canvas.drawCircle(115, 35, 3, paint);
            paint.setColor(0xffedb89d);
            canvas.drawCircle(125, 73, 2.5f, paint);
            paint.setColor(0xffbf95a0);
            canvas.drawOval(new RectF(75, 42, 107, 72), paint);
            canvas.drawOval(new RectF(89, 46, 119, 68), paint);
            paint.setColor(0xffd79584);
            canvas.drawCircle(88, 87, 39, paint);
            paint.setColor(APRICOT);
            canvas.drawCircle(89, 83, 34, paint);
            paint.setColor(0xfffbe3b6);
            canvas.drawCircle(89, 83, 29, paint);
            paint.setColor(0xffdfa388);
            canvas.drawCircle(89, 83, 24, paint);
            paint.setColor(0xfff4c1a5);
            paint.setStrokeWidth(1.8f);
            for (int i = 0; i < 8; i++) {
                double radians = i * Math.PI / 4;
                canvas.drawLine(89, 83, 89 + (float) Math.cos(radians) * 26, 83 + (float) Math.sin(radians) * 26, paint);
            }
            paint.setColor(0xfff9d9bc);
            canvas.drawCircle(89, 83, 3, paint);
            paint.setColor(0xffbc91ac);
            canvas.drawCircle(39, 100, 13, paint);
            canvas.drawCircle(24, 112, 9, paint);
            canvas.drawCircle(48, 119, 10, paint);
            paint.setColor(0xffe0bad1);
            canvas.drawCircle(37, 96, 2, paint);
            canvas.drawCircle(23, 109, 1.5f, paint);
            canvas.restore();
        }
    }
}
