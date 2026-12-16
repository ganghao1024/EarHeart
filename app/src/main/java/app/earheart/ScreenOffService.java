package app.earheart;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import java.io.FileDescriptor;
import java.io.PrintWriter;

/** User-visible, stoppable monitoring. The phone can still sleep; no wake lock or alarm. */
public final class ScreenOffService extends Service {
    static final String PREF = "screenOff";
    private static final String CHANNEL = "volume_shortcuts";
    private static final String STOP = "app.earheart.STOP_SCREEN_OFF";
    private static boolean running;
    private static String failure;
    private boolean registered;
    private final ScreenSampling schedule = new ScreenSampling();
    private String state = "starting";
    private long lastCheck;
    private long samples;

    static boolean wanted(SharedPreferences p) {
        return p.getBoolean("enabled", false) && p.getBoolean(PREF, true) && new Rules(p).usesVolume();
    }

    // Start only in response to the visible Activity, never a background broadcast.
    static void sync(Context c) {
        Intent intent = new Intent(c, ScreenOffService.class);
        if (!wanted(Shortcut.prefs(c)) || !Player.allowed(c)) {
            c.stopService(intent);
            failure = null;
        } else if (!running) {
            failure = null;
            try {
                c.startForegroundService(intent);
            } catch (IllegalStateException | SecurityException e) {
                failed(e);
            }
        }
    }

    static String status() {
        if (running) return "熄屏监听已启动 · 熄屏用蓝牙听网易云时会更频繁地检查音量，耗电会增加。";
        return failure == null ? "正在启动熄屏监听…" : failure;
    }

    private static void failed(RuntimeException e) {
        failure = "系统限制了后台启动，请检查应用耗电管理后重新打开熄屏监听。";
        Log.w("EarHeart", "Screen-off monitoring unavailable", e);
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            Shortcut.prefs(this).edit().putBoolean(PREF, false).apply();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!wanted(Shortcut.prefs(this)) || !Player.allowed(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!running) {
            try {
                startForeground(12, notification());
            } catch (IllegalStateException | SecurityException e) {
                failed(e);
                stopSelf();
                return START_NOT_STICKY;
            }
            running = true;
            IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(screen, filter, RECEIVER_NOT_EXPORTED);
            else registerReceiver(screen, filter);
            registered = true;
            updateScreen();
        }
        return START_STICKY;
    }

    private Notification notification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL, "熄屏音量监听", NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, ScreenOffService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle("耳边红心 · 熄屏监听")
                .setContentText("连接蓝牙听网易云时，识别音量组合")
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .addAction(new Notification.Action.Builder(
                        android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_tile),
                        "关闭熄屏监听", stop).build());
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { updateScreen(); }
    };

    private void updateScreen() {
        Shortcut.main.removeCallbacks(tick);
        schedule.invalidate();
        Shortcut.main.post(tick);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            long now = SystemClock.elapsedRealtime();
            if (schedule.due(now)) {
                if (!wanted(Shortcut.prefs(ScreenOffService.this)) || !Player.allowed(ScreenOffService.this)) {
                    stopSelf();
                    return;
                }
                lastCheck = now;
                boolean interactive = getSystemService(PowerManager.class).isInteractive();
                boolean bluetooth = !interactive && !Shortcut.bluetooth(ScreenOffService.this).isEmpty();
                boolean playing = bluetooth && playingMusic();
                schedule.checked(now, interactive, bluetooth, playing);
                state = interactive ? "screen-on" : !bluetooth ? "no-bluetooth" : playing ? "playing" : "paused";
            }
            if (schedule.sampling()) {
                MusicListener.sampleScreenOff();
                samples++;
            }
            // Some systems skip SCREEN_OFF even when the user allows background activity.
            // Keep the slow check scheduled on both sides of every screen transition.
            Shortcut.main.postDelayed(this, schedule.delay());
        }
    };

    private boolean playingMusic() {
        try {
            for (MediaController mc : getSystemService(MediaSessionManager.class)
                    .getActiveSessions(new ComponentName(this, MusicListener.class))) {
                if (!Player.NETEASE.equals(mc.getPackageName())) continue;
                PlaybackState state = mc.getPlaybackState();
                if (state != null && state.getState() == PlaybackState.STATE_PLAYING) return true;
            }
        } catch (SecurityException e) {
            Log.w("EarHeart", "Cannot query playback", e);
        }
        return false;
    }

    @Override public void onDestroy() {
        Shortcut.main.removeCallbacks(tick);
        if (registered) unregisterReceiver(screen);
        running = false;
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override protected void dump(FileDescriptor fd, PrintWriter out, String[] args) {
        out.println("foreground=" + running + " sampling=" + schedule.sampling() + " samples=" + samples
                + " state=" + state + " checkAgeMs=" + (SystemClock.elapsedRealtime() - lastCheck));
    }
}
