package app.earheart;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.media.AudioManager;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import java.io.PrintWriter;
import java.util.ArrayDeque;
import java.util.function.Consumer;

/** One detector for the whole process, even while Android is rebinding MusicListener. */
final class VolumeMonitor {
    // Extra signal on devices where Settings changes are delayed or coalesced.
    // Never trust broadcast extras. Read the actual STREAM_MUSIC level on either signal.
    private static final String VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    // Main-thread diagnostics only. Never persist song names or notification data.
    private static final ArrayDeque<String> recent = new ArrayDeque<>();
    private static VolumeMonitor instance;
    private final Application app;
    private Consumer<String> preview;
    private VolumeGesture volume;
    private int last, maximum;
    private String lastChange = "";
    private String lastMatch = "";
    private String matchSource = "";
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (VOLUME_CHANGED.equals(intent.getAction())) sample("broadcast");
        }
    };
    private final ContentObserver observer = new ContentObserver(Shortcut.main) {
        @Override public void onChange(boolean selfChange) {
            sample("settings");
        }
    };

    private VolumeMonitor(Application app) {
        this.app = app;
    }

    static VolumeMonitor get(Context c) {
        if (instance == null) instance = new VolumeMonitor((Application) c.getApplicationContext());
        return instance;
    }

    // Called on the main thread by both services and the visible activity. Do not reset
    // a partially completed gesture when a service connects or the screen changes.
    void sync(boolean access) {
        SharedPreferences p = Shortcut.prefs(app);
        boolean enabled = p.getBoolean("enabled", false) && new Rules(p).usesVolume();
        if (!access || (!enabled && preview == null)) {
            if (preview != null) preview.accept("通知使用权已关闭，请重新授权后再测试。");
            preview = null;
            stopWatching();
            return;
        }
        if (volume == null) watch();
        MusicListener.ensureConnected(app);
    }

    void startPreview(Consumer<String> callback) {
        preview = callback;
        stopWatching();
        sync(Player.allowed(app));
    }

    void endPreview() {
        if (preview == null) return;
        preview = null;
        stopWatching();
        sync(Player.allowed(app));
    }

    String status() {
        if (volume == null) return "请开启通知使用权以监听音量";
        return lastChange.isEmpty() ? "正在监听，等待媒体音量变化" : lastChange;
    }

    static void trace(String event) {
        if (recent.size() >= 40) recent.removeFirst();
        recent.addLast(Shortcut.time() + " " + event);
    }

    void samplePlayback() {
        sample("poll");
    }

    private void sample(String source) {
        if (volume == null) return;
        int level = app.getSystemService(AudioManager.class).getStreamVolume(AudioManager.STREAM_MUSIC);
        if (level == last) return;
        if (!Player.allowed(app)) {
            sync(false);
            return;
        }
        int code = volume.change(level, SystemClock.elapsedRealtime());
        trace(source + " " + last + "->" + level + (code == 0 ? "" : " " + Shortcut.label(code))
                + (preview == null ? "" : " preview"));
        lastChange = "音量 " + last + " → " + level + "  ·  " + Shortcut.time();
        last = level;
        if (code != 0) {
            lastMatch = Shortcut.label(code) + "  ·  " + Shortcut.time();
            matchSource = source;
        }
        if (preview != null) {
            preview.accept(previewText());
        } else if (code != 0) {
            Shortcut.handle(app, code);
        }
    }

    private String previewText() {
        String level = lastChange.isEmpty() ? "当前音乐音量 " + last + " / " + maximum : lastChange;
        String match = lastMatch.isEmpty() ? "等待两次相反的音量变化" : "已识别  " + lastMatch;
        return "用耳机先调高再调低，或先调低再调高。间隔 0.06～2.5 秒，无需回到原音量。\n\n" + level
                + "\n" + match + "\n\n这里只检测音量组合，不执行绑定的动作。";
    }

    private void watch() {
        AudioManager audio = app.getSystemService(AudioManager.class);
        last = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        maximum = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        volume = new VolumeGesture(last);
        lastChange = lastMatch = matchSource = "";
        IntentFilter filter = new IntentFilter(VOLUME_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else app.registerReceiver(receiver, filter);
        app.getContentResolver().registerContentObserver(Settings.System.CONTENT_URI, true, observer);
        if (preview != null) preview.accept(previewText());
    }

    private void stopWatching() {
        if (volume == null) return;
        volume = null;
        app.unregisterReceiver(receiver);
        app.getContentResolver().unregisterContentObserver(observer);
    }

    void dump(PrintWriter out) {
        SharedPreferences p = Shortcut.prefs(app);
        Rules rules = new Rules(p);
        out.println("enabled=" + p.getBoolean("enabled", false) + " upDown=" + (rules.find(Rules.UP_DOWN) >= 0)
                + " downUp=" + (rules.find(Rules.DOWN_UP) >= 0) + " preview=" + (preview != null));
        out.println("watching=" + (volume != null) + " level=" + last + "/" + maximum
                + " listenerConnected=" + MusicListener.isConnected() + " access=" + Player.allowed(app));
        out.println("change=" + lastChange + " match=" + lastMatch + " source=" + matchSource);
        out.println("tone=" + p.getBoolean("tone", true) + " chime=" + Chime.diagnostic);
        for (String event : recent) out.println("  " + event);
    }
}
