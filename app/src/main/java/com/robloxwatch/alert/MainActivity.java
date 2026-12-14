package com.robloxwatch.alert;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.webkit.CookieManager;

import java.text.DateFormat;
import java.util.Date;

public final class MainActivity extends Activity {
    private static final int BACKGROUND = Color.rgb(14, 20, 24);
    private static final int PANEL = Color.rgb(24, 34, 39);
    private static final int INK = Color.rgb(239, 247, 244);
    private static final int MUTED = Color.rgb(178, 197, 194);
    private static final int MINT = Color.rgb(131, 231, 203);
    private static final int DARK = Color.rgb(16, 35, 34);
    private static final int WARNING = Color.rgb(255, 195, 141);
    private static final int NOTIFICATION_REQUEST = 7;

    private SharedPreferences prefs;
    private AudioManager audio;
    private EditText username;
    private TextView loginStatus;
    private TextView status;
    private TextView checked;
    private TextView start;
    private TextView test;
    private TextView batteryHelp;
    private TextView volumeLabel;
    private SeekBar volume;
    private String pendingAction;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener =
            (settings, key) -> renderState();

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = WatchService.settings(this);
        audio = getSystemService(AudioManager.class);
        setVolumeControlStream(AudioManager.STREAM_ALARM);
        if (saved != null) pendingAction = saved.getString("pending");

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACKGROUND);
        LinearLayout content = vertical();
        scroll.addView(content);
        content.setOnApplyWindowInsetsListener((view, insets) -> {
            int left = 0, top = 0, right = 0, bottom = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                top = bars.top;
                left = bars.left;
                right = bars.right;
                bottom = bars.bottom;
            }
            view.setPadding(left + dp(22), top + dp(22), right + dp(22), bottom + dp(22));
            return insets;
        });
        content.setPadding(dp(22), dp(22), dp(22), dp(22));
        content.setFocusableInTouchMode(true);
        setContentView(scroll);

        TextView title = label("Roblox Watch", 34, INK, true);
        content.addView(title);
        TextView description = label("Disconnect alerts for your Roblox account", 16, MUTED, false);
        add(content, description, 4);
        LinearLayout authPanel = panel();
        add(content, authPanel, 16);
        loginStatus = label("Roblox account not connected", 15, MUTED, false);
        authPanel.addView(loginStatus);
        add(authPanel, button("Sign in with Roblox", true, () ->
                startActivity(new Intent(this, LoginActivity.class))), 10);
        add(authPanel, button("Sign out", false, () -> {
            send(WatchService.STOP);
            SessionStore.clear(this);
            CookieManager.getInstance().removeAllCookies(null);
            CookieManager.getInstance().flush();
            prefs.edit().remove("signed_in_user_id").remove("signed_in_username")
                    .remove("user_id").putString("status", "Roblox account disconnected").apply();
            renderState();
        }), 8);

        LinearLayout statusPanel = panel();
        add(content, statusPanel, 22);
        status = label("", 21, MINT, true);
        statusPanel.addView(status);
        checked = label("", 14, MUTED, false);
        add(statusPanel, checked, 6);

        LinearLayout accountPanel = panel();
        add(content, accountPanel, 16);
        accountPanel.addView(label("Roblox username", 16, INK, true));
        username = new EditText(this);
        username.setId(1001);
        username.setSingleLine(true);
        username.setTextSize(17);
        username.setTextColor(INK);
        username.setHintTextColor(MUTED);
        username.setHint("Your account username");
        username.setContentDescription("Roblox username");
        username.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        username.setFilters(new InputFilter[] { new InputFilter.LengthFilter(20) });
        username.setPadding(dp(13), 0, dp(13), 0);
        username.setBackground(box(BACKGROUND, 10));
        username.setText(prefs.getString("username", ""));
        LinearLayout.LayoutParams field = new LinearLayout.LayoutParams(-1, dp(52));
        field.topMargin = dp(10);
        accountPanel.addView(username, field);

        start = button("Start monitoring", true, this::toggleMonitoring);
        add(accountPanel, start, 12);
        TextView visibility = label(
                "Roblox must let everyone see your online status and current experience.",
                14, MUTED, false);
        add(accountPanel, visibility, 12);

        LinearLayout alarmPanel = panel();
        add(content, alarmPanel, 16);
        alarmPanel.addView(label("Alarm volume", 16, INK, true));
        volumeLabel = label("", 14, MUTED, false);
        add(alarmPanel, volumeLabel, 4);
        volume = new SeekBar(this);
        volume.setContentDescription("Alarm volume");
        volume.setMax(audio.getStreamMaxVolume(AudioManager.STREAM_ALARM));
        add(alarmPanel, volume, 8);
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) { refreshVolume(); }
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser) {
                    try {
                        audio.setStreamVolume(AudioManager.STREAM_ALARM, value, 0);
                    } catch (SecurityException error) {
                        Toast.makeText(MainActivity.this, "Change Alarm volume in Android Settings.",
                                Toast.LENGTH_SHORT).show();
                    }
                }
                showVolume(value);
            }
        });
        test = button("Test sound and vibration", false, this::toggleAlarm);
        add(alarmPanel, test, 10);

        LinearLayout batteryPanel = panel();
        add(content, batteryPanel, 16);
        batteryPanel.addView(label("Screen-off checks", 16, INK, true));
        batteryHelp = label("", 14, MUTED, false);
        add(batteryPanel, batteryHelp, 6);
        add(batteryPanel, button("Open battery settings", false, this::openBattery), 12);

        TextView versionFooter = label("Version 1.2.1", 12, MUTED, false);
        versionFooter.setGravity(Gravity.CENTER);
        add(content, versionFooter, 22);
        content.requestFocus();
        renderState();
    }

    private void toggleMonitoring() {
        if (prefs.getBoolean("watching", false)) {
            send(WatchService.STOP);
            return;
        }
        try {
            if (SessionStore.get(this) == null) {
                Toast.makeText(this, "Sign in with Roblox first.", Toast.LENGTH_LONG).show();
                startActivity(new Intent(this, LoginActivity.class));
                return;
            }
        } catch (Exception error) {
            Toast.makeText(this, "Roblox sign-in needs to be refreshed.", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, LoginActivity.class));
            return;
        }
        String value = username.getText().toString().trim();
        if (!value.matches("[A-Za-z0-9_]{3,20}")) {
            username.setError("Enter your Roblox account username.");
            return;
        }
        SharedPreferences.Editor edit = prefs.edit();
        if (!value.equalsIgnoreCase(prefs.getString("username", ""))) {
            edit.remove("user_id").putBoolean("armed", false).remove("last_check");
        }
        edit.putString("username", value).apply();
        startWithNotifications(WatchService.START);
    }

    private void toggleAlarm() {
        if (prefs.getBoolean("ringing", false)) send(WatchService.SILENCE);
        else startWithNotifications(WatchService.TEST);
    }

    private void startWithNotifications(String action) {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            if (prefs.getBoolean("asked_notifications", false)
                    && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                openNotificationSettings();
                return;
            }
            pendingAction = action;
            prefs.edit().putBoolean("asked_notifications", true).apply();
            requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS },
                    NOTIFICATION_REQUEST);
            return;
        }
        if (!getSystemService(NotificationManager.class).areNotificationsEnabled()) {
            openNotificationSettings();
            return;
        }
        send(action);
    }

    private void openNotificationSettings() {
        Toast.makeText(this, "Allow notifications, then try again.", Toast.LENGTH_LONG).show();
        Intent settings = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        settings.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        startActivity(settings);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(code, permissions, grants);
        if (code != NOTIFICATION_REQUEST) return;
        String action = pendingAction;
        pendingAction = null;
        if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED && action != null) {
            send(action);
        } else {
            Toast.makeText(this, "Allow notifications to start monitoring or test the alarm.",
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("pending", pendingAction);
    }

    private void send(String action) {
        Intent intent = new Intent(this, WatchService.class).setAction(action);
        if (WatchService.START.equals(action) || WatchService.TEST.equals(action)) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
    }

    private void openBattery() {
        try {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        } catch (android.content.ActivityNotFoundException error) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    @Override protected void onStart() {
        super.onStart();
        prefs.registerOnSharedPreferenceChangeListener(listener);
        renderState();
    }

    @Override protected void onResume() {
        super.onResume();
        if (username != null && username.getText().length() == 0) {
            String signedInName = prefs.getString("signed_in_username", "");
            if (!signedInName.isEmpty()) username.setText(signedInName);
        }
        refreshVolume();
        renderState();
        if (prefs.getBoolean("watching", false) && !WatchService.serviceAlive
                && getSystemService(NotificationManager.class).areNotificationsEnabled()) {
            send(WatchService.START);
        }
    }

    @Override protected void onStop() {
        prefs.unregisterOnSharedPreferenceChangeListener(listener);
        super.onStop();
    }

    private void renderState() {
        boolean watching = prefs.getBoolean("watching", false);
        boolean ringing = prefs.getBoolean("ringing", false);
        boolean testAlarm = prefs.getBoolean("test_alarm", false);
        String current = prefs.getString("status", "Monitoring off");
        String signedIn = prefs.getString("signed_in_username", null);
        loginStatus.setText(signedIn == null ? "Roblox account not connected" : "Connected as @" + signedIn);
        status.setText(ringing ? (testAlarm ? "Test alarm is ringing" : "Roblox disconnected") : current);
        status.setTextColor(ringing ? WARNING : MINT);
        long when = prefs.getLong("last_check", 0);
        checked.setText(when == 0 ? "Checks every minute while monitoring"
                : "Last check " + DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(when)));
        start.setText(watching ? "Stop monitoring" : "Start monitoring");
        username.setEnabled(!watching);
        test.setText(ringing ? "Stop alarm" : "Test sound and vibration");
        boolean exempt = getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
        batteryHelp.setText(exempt ? "Battery optimization is off for Roblox Watch."
                : "Set Roblox Watch to Unrestricted or Don't optimize so checks can continue when the phone is idle.");
    }

    private void refreshVolume() {
        int value = audio.getStreamVolume(AudioManager.STREAM_ALARM);
        volume.setProgress(value);
        showVolume(value);
    }

    private void showVolume(int value) {
        volumeLabel.setText(value == 0 ? "Alarm volume is off. Raise it to hear alerts."
                : "Uses Alarm volume, even in Silent mode. Allow alarms in Do Not Disturb.");
        volumeLabel.setTextColor(value == 0 ? WARNING : MUTED);
    }

    private LinearLayout panel() {
        LinearLayout panel = vertical();
        panel.setBackground(box(PANEL, 18));
        panel.setPadding(dp(16), dp(16), dp(16), dp(16));
        return panel;
    }

    private LinearLayout vertical() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView label(String copy, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(copy);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setLineSpacing(dp(2), 1f);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    private TextView button(String copy, boolean primary, Runnable click) {
        TextView view = new android.widget.Button(this);
        view.setText(copy);
        view.setAllCaps(false);
        view.setTextSize(16);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setTextColor(primary ? DARK : INK);
        view.setGravity(Gravity.CENTER);
        view.setMinimumHeight(dp(48));
        view.setPadding(dp(12), dp(9), dp(12), dp(9));
        GradientDrawable shape = box(primary ? MINT : Color.rgb(42, 59, 64), 10);
        view.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x24FFFFFF), shape, null));
        view.setOnClickListener(v -> click.run());
        return view;
    }

    private GradientDrawable box(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private void add(LinearLayout parent, View child, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(margin);
        parent.addView(child, params);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
