package com.robloxwatch.alert;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.util.Log;

import org.json.JSONException;

import java.io.IOException;
import java.util.Date;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class WatchService extends Service {
    static final String START = "watch.start";
    static final String STOP = "watch.stop";
    static final String TEST = "watch.test";
    static final String SILENCE = "watch.silence";
    static final int INTERVAL_SECONDS = 60;
    private static final String MONITOR_CHANNEL = "watch_monitor";
    private static final String ALERT_CHANNEL = "watch_alarm";
    private static final int MONITOR_NOTIFICATION = 100;
    private static final int ALARM_NOTIFICATION = 101;
    static boolean serviceAlive;
    private static final AudioAttributes ALARM_AUDIO = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();

    private final Handler main = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private ScheduledExecutorService polling;
    private PowerManager.WakeLock wakeLock;
    private NotificationManager notifications;
    private MediaPlayer player;
    private Vibrator vibrator;
    private WatchState state;
    private boolean watching;
    private boolean ringing;
    private boolean testAlarm;
    private boolean foreground;
    private int generation;

    static SharedPreferences settings(Context context) {
        return context.getSharedPreferences("watch_settings", Context.MODE_PRIVATE);
    }

    @Override public void onCreate() {
        super.onCreate();
        serviceAlive = true;
        prefs = settings(this);
        notifications = getSystemService(NotificationManager.class);
        NotificationChannel monitor = new NotificationChannel(
                MONITOR_CHANNEL, "Background monitoring", NotificationManager.IMPORTANCE_LOW);
        NotificationChannel alarm = new NotificationChannel(
                ALERT_CHANNEL, "Disconnect alarms", NotificationManager.IMPORTANCE_HIGH);
        alarm.setSound(null, null);
        alarm.enableVibration(false);
        alarm.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        notifications.createNotificationChannel(monitor);
        notifications.createNotificationChannel(alarm);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (STOP.equals(action)) {
            stopWatching();
            return START_NOT_STICKY;
        }
        if (SILENCE.equals(action)) {
            boolean restoreMonitoring = prefs.getBoolean("watching", false);
            silenceAlarm();
            if (restoreMonitoring && !watching) beginWatching();
            return watching ? START_STICKY : START_NOT_STICKY;
        }
        if (TEST.equals(action)) {
            if (prefs.getBoolean("watching", false) && !watching) beginWatching();
            if (!ringing) startAlarm(true);
            return watching ? START_STICKY : START_NOT_STICKY;
        }
        if (START.equals(action) || prefs.getBoolean("watching", false)) {
            if (!watching) beginWatching();
            if (watching && !ringing && prefs.getBoolean("ringing", false)) {
                startAlarm(prefs.getBoolean("test_alarm", false));
            }
            return watching ? START_STICKY : START_NOT_STICKY;
        }
        stopSelf();
        return START_NOT_STICKY;
    }

    private void beginWatching() {
        String username = prefs.getString("username", "");
        if (username.isEmpty()) {
            prefs.edit().putBoolean("watching", false).apply();
            stopSelf();
            return;
        }
        watching = true;
        state = new WatchState(prefs.getBoolean("armed", false));
        prefs.edit().putBoolean("watching", true).putString("status", "Checking Roblox…").apply();
        refreshNotification();
        wakeLock = getSystemService(PowerManager.class).newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK, "RobloxWatch:Monitoring");
        wakeLock.setReferenceCounted(false);
        wakeLock.acquire();

        final int run = ++generation;
        long savedId = prefs.getLong("user_id", 0);
        polling = Executors.newSingleThreadScheduledExecutor();
        polling.scheduleAtFixedRate(new Runnable() {
            private long id = savedId;
            @Override public void run() {
                try {
                    if (id == 0) {
                        PresenceApi.Account account = PresenceApi.lookup(username);
                        if (account == null) {
                            main.post(() -> {
                                if (generation == run && watching) {
                                    stopWatching();
                                    prefs.edit().putString("status",
                                            "Username not found. Enter your Roblox account username.").apply();
                                }
                            });
                            return;
                        }
                        id = account.id;
                        main.post(() -> {
                            if (generation == run && watching) {
                                prefs.edit().putLong("user_id", account.id)
                                        .putString("username", account.username).apply();
                            }
                        });
                    }
                    int presence = PresenceApi.check(id);
                    main.post(() -> onPresence(run, presence));
                } catch (IOException | JSONException error) {
                    String detail = error.getMessage() == null ? "Unknown network error" : error.getMessage();
                    main.post(() -> onApiError(run, detail));
                }
            }
        }, 0, INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    private void onApiError(int run, String detail) {
        if (!watching || generation != run) return;
        boolean authRequired = detail.contains("HTTP 401");
        String status = authRequired
                ? "Roblox requires authentication (HTTP 401). Monitoring stopped."
                : "Roblox check failed: " + detail;
        prefs.edit().putBoolean("watching", false)
                .putString("status", status)
                .putLong("last_check", System.currentTimeMillis())
                .apply();
        if (authRequired) {
            watching = false;
            generation++;
            releasePolling();
            removeNotification();
            stopSelf();
        } else {
            refreshNotification();
        }
    }

    private void onPresence(int run, int presence) {
        if (!watching || generation != run) return;
        boolean left = state.observe(presence);
        String status;
        switch (presence) {
            case WatchState.IN_GAME:
                status = "In game · disconnect alarm armed";
                break;
            case 0:
            case 1:
            case 3:
                status = "Waiting to see you in a Roblox game";
                break;
            case 4:
                status = "Roblox status is hidden. Check your visibility settings.";
                break;
            default:
                status = "Could not check Roblox · trying again in one minute";
                break;
        }
        SharedPreferences.Editor edit = prefs.edit().putBoolean("armed", state.wasPlaying)
                .putString("status", status).putLong("last_check", System.currentTimeMillis());
        if (left) edit.putBoolean("ringing", true);
        edit.apply();
        if (left) startAlarm(false);
        else if (ringing) notifications.notify(ALARM_NOTIFICATION, makeNotification());
        else refreshNotification();
    }

    private void startAlarm(boolean test) {
        testAlarm = test;
        if (ringing) {
            prefs.edit().putBoolean("test_alarm", test).apply();
            refreshNotification();
            return;
        }
        ringing = true;
        prefs.edit().putBoolean("ringing", true).putBoolean("test_alarm", test).apply();
        refreshNotification();

        try {
            player = MediaPlayer.create(this, R.raw.wake_alarm, ALARM_AUDIO,
                    AudioManager.AUDIO_SESSION_ID_GENERATE);
            if (player != null) {
                player.setLooping(true);
                player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
                player.start();
            }
        } catch (RuntimeException error) {
            Log.w("RobloxWatch", "Could not start alarm audio", error);
        }

        try {
            vibrator = Build.VERSION.SDK_INT >= 31
                    ? getSystemService(VibratorManager.class).getDefaultVibrator()
                    : getSystemService(Vibrator.class);
            if (vibrator != null && vibrator.hasVibrator()) {
                VibrationEffect effect = VibrationEffect.createWaveform(
                        new long[] {0, 620, 280, 620, 1000}, 0);
                if (Build.VERSION.SDK_INT >= 33) {
                    vibrator.vibrate(effect, VibrationAttributes.createForUsage(
                            VibrationAttributes.USAGE_ALARM));
                } else {
                    vibrator.vibrate(effect, ALARM_AUDIO);
                }
            }
        } catch (RuntimeException error) {
            Log.w("RobloxWatch", "Could not start alarm vibration", error);
        }
    }

    private void silenceAlarm() {
        ringing = false;
        prefs.edit().putBoolean("ringing", false).putBoolean("test_alarm", false).apply();
        releaseAlarm();
        if (watching) {
            refreshNotification();
        } else {
            removeNotification();
            if (!prefs.getBoolean("watching", false)) stopSelf();
        }
    }

    private void releaseAlarm() {
        if (player != null) {
            player.release();
            player = null;
        }
        if (vibrator != null) {
            vibrator.cancel();
            vibrator = null;
        }
    }

    private void stopWatching() {
        watching = false;
        ringing = false;
        testAlarm = false;
        prefs.edit().putBoolean("watching", false).putBoolean("armed", false)
                .putBoolean("ringing", false).putBoolean("test_alarm", false)
                .putString("status", "Monitoring off").remove("last_check").apply();
        generation++;
        releaseAlarm();
        releasePolling();
        removeNotification();
        stopSelf();
    }

    private void refreshNotification() {
        Notification notification = makeNotification();
        int id = ringing ? ALARM_NOTIFICATION : MONITOR_NOTIFICATION;
        if (Build.VERSION.SDK_INT >= 29) {
            int type = Build.VERSION.SDK_INT >= 34
                    ? ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    : ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE;
            if (ringing) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK;
            startForeground(id, notification, type);
        } else {
            startForeground(id, notification);
        }
        notifications.cancel(ringing ? MONITOR_NOTIFICATION : ALARM_NOTIFICATION);
        foreground = true;
    }

    private Notification makeNotification() {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent openApp = PendingIntent.getActivity(this, 1, open, PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(this,
                ringing ? ALERT_CHANNEL : MONITOR_CHANNEL)
                .setSmallIcon(R.drawable.ic_alert)
                .setContentIntent(openApp)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false);
        String detail;
        if (ringing) {
            String title = testAlarm ? "Test alarm" : "Roblox disconnected";
            detail = testAlarm ? "Sound and vibration are active."
                    : "@" + prefs.getString("username", "") + " is out of the game.";
            builder.setContentTitle(title)
                    .setCategory(Notification.CATEGORY_ALARM)
                    .addAction(new Notification.Action.Builder(null, "Stop alarm",
                            serviceAction(SILENCE, 2)).build());
        } else {
            detail = prefs.getString("status", "Checking Roblox…");
            builder.setContentTitle("Roblox Watch")
                    .addAction(new Notification.Action.Builder(null, "Stop monitoring",
                            serviceAction(STOP, 3)).build());
        }
        long lastCheck = prefs.getLong("last_check", 0);
        if (lastCheck > 0) {
            String time = android.text.format.DateFormat.getTimeFormat(this).format(new Date(lastCheck));
            String label = "Last check " + time;
            builder.setContentText(label + " · " + detail)
                    .setStyle(new Notification.BigTextStyle().bigText(label + "\n" + detail));
        } else {
            builder.setContentText(detail);
        }
        return builder.build();
    }

    private PendingIntent serviceAction(String action, int code) {
        return PendingIntent.getService(this, code, new Intent(this, WatchService.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE);
    }

    private void removeNotification() {
        if (foreground) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            foreground = false;
        }
        notifications.cancel(MONITOR_NOTIFICATION);
        notifications.cancel(ALARM_NOTIFICATION);
    }

    private void releasePolling() {
        if (polling != null) {
            polling.shutdownNow();
            polling = null;
        }
        if (wakeLock != null) {
            if (wakeLock.isHeld()) wakeLock.release();
            wakeLock = null;
        }
    }

    @Override public void onDestroy() {
        serviceAlive = false;
        generation++;
        if (testAlarm) {
            prefs.edit().putBoolean("ringing", false).putBoolean("test_alarm", false).apply();
        }
        releaseAlarm();
        releasePolling();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }
}
