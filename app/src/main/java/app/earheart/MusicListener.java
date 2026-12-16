package app.earheart;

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
import android.service.notification.NotificationListenerService;
import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.util.function.Consumer;

// System binding grants access to media sessions. No notification contents are read.
public final class MusicListener extends NotificationListenerService {
    // Extra signal on devices where Settings changes are delayed or coalesced.
    // Never trust broadcast extras. Read the actual STREAM_MUSIC level on either signal.
    private static final String VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    private static MusicListener connected;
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
    private final SharedPreferences.OnSharedPreferenceChangeListener changes = (pref, key) -> {
        if ("enabled".equals(key) || (key != null && key.startsWith("input."))) watch();
    };

    @Override public void onListenerConnected() {
        connected = this;
        Shortcut.prefs(this).registerOnSharedPreferenceChangeListener(changes);
        watch();
    }

    static boolean startPreview(Consumer<String> callback) {
        if (connected == null) return false;
        connected.preview = callback;
        connected.watch();
        return true;
    }

    static void endPreview() {
        if (connected == null || connected.preview == null) return;
        connected.preview = null;
        connected.watch();
    }

    static String volumeStatus() {
        if (connected == null) return "音量监听未连接，请检查通知使用权";
        if (connected.volume == null) return "音量监听未开启";
        return connected.lastChange.isEmpty() ? "正在监听，等待媒体音量变化" : connected.lastChange;
    }

    // The service, observer and broadcast receiver all run on the main thread.
    // Feed one detector so the same volume change cannot be counted twice.
    static void sampleScreenOff() {
        if (connected != null) connected.sample("screenOff");
    }

    private void sample(String source) {
        if (volume == null) return;
        int level = getSystemService(AudioManager.class).getStreamVolume(AudioManager.STREAM_MUSIC);
        if (level == last) return;
        int code = volume.change(level, SystemClock.elapsedRealtime());
        lastChange = "音量 " + last + " → " + level + "  ·  " + Shortcut.time();
        last = level;
        if (code != 0) {
            lastMatch = Shortcut.label(code) + "  ·  " + Shortcut.time();
            matchSource = source;
        }
        if (preview != null) {
            preview.accept(previewText());
        } else if (code != 0) {
            Shortcut.handle(this, code);
        }
    }

    private String previewText() {
        String level = lastChange.isEmpty() ? "当前音乐音量 " + last + " / " + maximum : lastChange;
        String match = lastMatch.isEmpty() ? "等待两次相反的音量变化" : "已识别  " + lastMatch;
        return "用耳机将媒体音量调高或调低一格，在 1.8 秒内调回原音量。\n\n" + level
                + "\n" + match + "\n\n这里只检测音量组合，不执行绑定的动作。";
    }

    private void watch() {
        stopWatching();
        SharedPreferences p = Shortcut.prefs(this);
        if (preview != null || (p.getBoolean("enabled", false) && new Rules(p).usesVolume())) {
            AudioManager audio = getSystemService(AudioManager.class);
            last = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
            maximum = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            volume = new VolumeGesture(last, maximum);
            lastChange = lastMatch = matchSource = "";
            IntentFilter filter = new IntentFilter(VOLUME_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED);
            else registerReceiver(receiver, filter);
            getContentResolver().registerContentObserver(Settings.System.CONTENT_URI, true, observer);
            if (preview != null) preview.accept(previewText());
        }
    }

    private void stopWatching() {
        if (volume == null) return;
        volume = null;
        unregisterReceiver(receiver);
        getContentResolver().unregisterContentObserver(observer);
    }

    @Override public void onListenerDisconnected() {
        if (connected == this) connected = null;
        if (preview != null) preview.accept("音量监听已断开，请重新开启通知使用权。");
        preview = null;
        Shortcut.prefs(this).unregisterOnSharedPreferenceChangeListener(changes);
        stopWatching();
    }

    @Override public void onDestroy() {
        onListenerDisconnected();
        super.onDestroy();
    }

    @Override protected void dump(FileDescriptor fd, PrintWriter out, String[] args) {
        SharedPreferences p = Shortcut.prefs(this);
        Rules rules = new Rules(p);
        out.println("enabled=" + p.getBoolean("enabled", false) + " upDown=" + (rules.find(Rules.UP_DOWN) >= 0)
                + " downUp=" + (rules.find(Rules.DOWN_UP) >= 0) + " preview=" + (preview != null));
        out.println("watching=" + (volume != null) + " level=" + last + "/" + maximum);
        out.println("change=" + lastChange + " match=" + lastMatch + " source=" + matchSource);
        out.println("tone=" + p.getBoolean("tone", true) + " chime=" + Chime.diagnostic);
    }
}
