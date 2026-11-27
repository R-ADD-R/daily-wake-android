package org.dailywake.android;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int BACKGROUND = Color.rgb(16, 24, 28);
    private static final int SURFACE = Color.rgb(27, 38, 44);
    private static final int FIELD = Color.rgb(20, 30, 35);
    private static final int OUTLINE = Color.rgb(58, 76, 83);
    private static final int TEXT = Color.rgb(239, 246, 243);
    private static final int SECONDARY = Color.rgb(176, 195, 192);
    private static final int MINT = Color.rgb(166, 231, 190);
    private static final int MINT_INK = Color.rgb(17, 39, 28);
    private static final int WARNING = Color.rgb(255, 194, 162);
    private static final Executor SENDER = Executors.newSingleThreadExecutor();
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.SIMPLIFIED_CHINESE);

    private final SharedPreferences.OnSharedPreferenceChangeListener storeListener =
            (preferences, key) -> renderSchedule();

    private EditText mac;
    private EditText broadcast;
    private EditText port;
    private Button time;
    private Button send;
    private Button pause;
    private TextView status;
    private TextView upcoming;
    private TextView lastRun;
    private TextView feedback;
    private int hour;
    private int minute;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        hour = state == null ? WakeAlarm.savedHour(this) : state.getInt("hour");
        minute = state == null ? WakeAlarm.savedMinute(this) : state.getInt("minute");
        setContentView(buildScreen());
        mac.setText(state == null ? WakeAlarm.savedMac(this) : state.getString("mac"));
        broadcast.setText(state == null ? WakeAlarm.savedBroadcast(this) : state.getString("broadcast"));
        port.setText(state == null ? Integer.toString(WakeAlarm.savedPort(this)) : state.getString("port"));
        renderSchedule();
    }

    @Override protected void onStart() {
        super.onStart();
        WakeAlarm.preferences(this).registerOnSharedPreferenceChangeListener(storeListener);
    }

    @Override protected void onResume() {
        super.onResume();
        long target = WakeAlarm.scheduledAt(this);
        long now = System.currentTimeMillis();
        if (WakeAlarm.isEnabled(this) && (!WakeAlarm.hasExactPermission(this)
                || target == 0 || target > now || DailySchedule.isTooLate(target, now))) {
            // Re-register future alarms after Android has force-stopped the app.
            // Give a just-due alarm time to reach the receiver.
            WakeAlarm.scheduleNext(this);
        }
        renderSchedule();
    }

    @Override protected void onStop() {
        WakeAlarm.preferences(this).unregisterOnSharedPreferenceChangeListener(storeListener);
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("mac", mac.getText().toString());
        state.putString("broadcast", broadcast.getText().toString());
        state.putString("port", port.getText().toString());
        state.putInt("hour", hour);
        state.putInt("minute", minute);
        super.onSaveInstanceState(state);
    }

    private View buildScreen() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BACKGROUND);
        configureInsets(root);

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout content = column();
        content.setFocusableInTouchMode(true);
        content.setPadding(dp(22), dp(24), dp(22), dp(20));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));

        TextView heading = label("每日唤醒", 34, TEXT, true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            heading.setAccessibilityHeading(true);
        }
        add(content, heading, 0);
        add(content, label("用手机为电脑定时开机", 15, SECONDARY, false), 5);

        LinearLayout scheduleCard = card();
        status = label("", 19, MINT, true);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        upcoming = label("", 14, SECONDARY, false);
        lastRun = label("", 14, SECONDARY, false);
        add(scheduleCard, status, 0);
        add(scheduleCard, upcoming, 4);
        add(scheduleCard, lastRun, 9);
        pause = button("暂停定时", FIELD, TEXT, true);
        pause.setOnClickListener(view -> {
            WakeAlarm.pause(this);
            showFeedback("已暂停定时。", false);
        });
        add(scheduleCard, pause, 10);
        add(content, scheduleCard, 19);

        LinearLayout inputs = card();
        mac = addInput(inputs, "电脑的有线 MAC", "12:34:56:78:9A:BC",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, 0);

        LinearLayout networkRow = new LinearLayout(this);
        networkRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout addressColumn = column();
        LinearLayout portColumn = column();
        networkRow.addView(addressColumn, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams portWidth = new LinearLayout.LayoutParams(dp(92), -2);
        portWidth.setMarginStart(dp(10));
        networkRow.addView(portColumn, portWidth);
        broadcast = addInput(addressColumn, "广播地址", "留空自动识别",
                InputType.TYPE_CLASS_PHONE, 0);
        port = addInput(portColumn, "UDP 端口", "9", InputType.TYPE_CLASS_NUMBER, 0);
        add(inputs, networkRow, 12);

        add(inputs, label("每天开机时间", 14, SECONDARY, true), 15);
        time = button(clock(hour, minute) + "   更改时间", FIELD, TEXT, true);
        time.setOnClickListener(view -> chooseTime());
        add(inputs, time, 6);
        add(content, inputs, 12);

        Button save = button("保存并启用定时", MINT, MINT_INK, false);
        save.setOnClickListener(view -> save());
        add(content, save, 14);
        send = button("立即发包测试", SURFACE, TEXT, true);
        send.setOnClickListener(view -> sendNow());
        add(content, send, 8);

        feedback = label("", 14, SECONDARY, false);
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        feedback.setVisibility(View.GONE);
        add(content, feedback, 10);
        add(content, label("到点时手机需连接家里的 Wi-Fi。电脑关机后保持插电和网线连接。", 14, SECONDARY, false), 14);
        content.requestFocus();
        return root;
    }

    private void configureInsets(FrameLayout root) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                Insets keyboard = insets.getInsets(WindowInsets.Type.ime());
                view.setPadding(safe.left, safe.top, safe.right, Math.max(safe.bottom, keyboard.bottom));
            }
            return insets;
        });
    }

    private void chooseTime() {
        hideKeyboard();
        new TimePickerDialog(this, (picker, selectedHour, selectedMinute) -> {
            hour = selectedHour;
            minute = selectedMinute;
            time.setText(clock(hour, minute) + "   更改时间");
        }, hour, minute, true).show();
    }

    private WakeConfig readForm() {
        return WakeConfig.parse(mac.getText().toString(), broadcast.getText().toString(),
                port.getText().toString(), hour, minute);
    }

    private void save() {
        hideKeyboard();
        try {
            WakeConfig config = readForm();
            WakeAlarm.saveAndEnable(this, config);
            mac.setText(config.mac);
            if (WakeAlarm.hasExactPermission(this)) {
                boolean armed = WakeAlarm.scheduledAt(this) > 0;
                showFeedback(armed ? "定时已保存。" : "定时未能注册，请重新保存。", !armed);
            } else {
                showFeedback("请允许「闹钟和提醒」，返回后会启用定时。", false);
                Intent request = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.fromParts("package", getPackageName(), null));
                try {
                    startActivity(request);
                } catch (RuntimeException unavailable) {
                    showFeedback("请在 Android 设置中搜索「闹钟和提醒」，为每日唤醒开启权限。", true);
                }
            }
            renderSchedule();
        } catch (IllegalArgumentException invalid) {
            showFeedback(invalid.getMessage(), true);
        }
    }

    private void sendNow() {
        hideKeyboard();
        WakeConfig config;
        try {
            config = readForm();
        } catch (IllegalArgumentException invalid) {
            showFeedback(invalid.getMessage(), true);
            return;
        }
        send.setEnabled(false);
        showFeedback("正在发送唤醒包…", false);
        Context app = getApplicationContext();
        SENDER.execute(() -> {
            try {
                String result = LanWakeSender.send(app, config);
                runOnUiThread(() -> finishTest(result + "。请看电脑是否开机。", false));
            } catch (IOException | RuntimeException failed) {
                String message = WakeReceiver.failureMessage(failed);
                runOnUiThread(() -> finishTest("发送失败 · " + message, true));
            }
        });
    }

    private void finishTest(String message, boolean error) {
        if (!isDestroyed()) {
            send.setEnabled(true);
            showFeedback(message, error);
        }
    }

    private void showFeedback(String message, boolean error) {
        feedback.setText(message);
        feedback.setTextColor(error ? WARNING : SECONDARY);
        feedback.setVisibility(View.VISIBLE);
    }

    private void renderSchedule() {
        boolean enabled = WakeAlarm.isEnabled(this);
        boolean permitted = WakeAlarm.hasExactPermission(this);
        long next = WakeAlarm.scheduledAt(this);
        pause.setVisibility(enabled ? View.VISIBLE : View.GONE);
        status.setTextColor(enabled && permitted && next > 0 ? MINT : SECONDARY);
        if (!enabled) {
            status.setText("定时未开启");
            upcoming.setText("设置时间后，保存并启用定时。");
        } else if (!permitted) {
            status.setText("等待闹钟权限");
            upcoming.setText("点「保存并启用定时」可打开授权页面。");
        } else if (next > 0) {
            status.setText("每天 " + clock(WakeAlarm.savedHour(this), WakeAlarm.savedMinute(this)));
            upcoming.setText("下次发包  " + formatInstant(next));
        } else {
            status.setText("定时待重新启用");
            upcoming.setText("请再次点「保存并启用定时」。");
        }
        long last = WakeAlarm.lastAt(this);
        lastRun.setVisibility(last == 0 ? View.GONE : View.VISIBLE);
        if (last > 0) {
            lastRun.setText("上次定时  " + formatInstant(last) + "\n" + WakeAlarm.lastMessage(this));
        }
    }

    private void hideKeyboard() {
        View focused = getCurrentFocus();
        if (focused != null) {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(focused.getWindowToken(), 0);
        }
    }

    private EditText addInput(LinearLayout parent, String caption, String hint, int inputType, int top) {
        TextView title = label(caption, 14, SECONDARY, true);
        EditText field = new EditText(this);
        field.setId(View.generateViewId());
        field.setTextColor(TEXT);
        field.setHintTextColor(SECONDARY);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        field.setInputType(inputType);
        field.setSingleLine(true);
        field.setHint(hint);
        field.setSelectAllOnFocus(false);
        field.setMinHeight(dp(50));
        field.setPadding(dp(12), dp(9), dp(12), dp(9));
        field.setBackground(shape(FIELD, 12, OUTLINE));
        title.setLabelFor(field.getId());
        add(parent, title, top);
        add(parent, field, 6);
        return field;
    }

    private LinearLayout card() {
        LinearLayout panel = column();
        panel.setBackground(shape(SURFACE, 19, OUTLINE));
        panel.setPadding(dp(16), dp(14), dp(16), dp(14));
        return panel;
    }

    private LinearLayout column() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        return panel;
    }

    private Button button(String text, int background, int foreground, boolean outline) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setAllCaps(false);
        button.setTextColor(foreground);
        button.setGravity(Gravity.CENTER);
        button.setMinimumHeight(dp(48));
        button.setPadding(dp(9), dp(9), dp(9), dp(9));
        button.setStateListAnimator(null);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x267E9A8C),
                shape(background, 13, outline ? OUTLINE : Color.TRANSPARENT), null));
        return button;
    }

    private TextView label(String text, float size, int color, boolean emphasis) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(color);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        label.setTypeface(Typeface.create(emphasis ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        label.setLineSpacing(dp(2), 1.0f);
        return label;
    }

    private void add(LinearLayout parent, View child, int topDp) {
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.topMargin = dp(topDp);
        parent.addView(child, layout);
    }

    private GradientDrawable shape(int fill, int radius, int border) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(dp(radius));
        if (border != Color.TRANSPARENT) {
            background.setStroke(dp(1), border);
        }
        return background;
    }

    private int dp(float value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    private static String clock(int hour, int minute) {
        return String.format(Locale.ROOT, "%02d:%02d", hour, minute);
    }

    private static String formatInstant(long epochMillis) {
        return STAMP.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()));
    }
}
