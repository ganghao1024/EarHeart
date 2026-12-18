package app.earheart;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class Shortcut {
    static final int ASSIST = -2;
    private static final int[] KEYS = {KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE, ASSIST};
    private static final String[] LABELS = {"上一首", "下一首", "播放 / 暂停", "耳机按键", "播放", "暂停", "唤醒助手"};
    static final Handler main = new Handler(Looper.getMainLooper());
    private static boolean pending;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("keys", Context.MODE_PRIVATE);
    }

    static String label(int code) {
        if (code == Rules.UP_DOWN) return "音量先升后降";
        if (code == Rules.DOWN_UP) return "音量先降后升";
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i] == code) return LABELS[i];
        return "";
    }

    static String bluetooth(Context c) {
        for (AudioDeviceInfo device : c.getSystemService(AudioManager.class)
                .getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            int type = device.getType();
            if (type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || type == AudioDeviceInfo.TYPE_BLE_HEADSET
                    || type == AudioDeviceInfo.TYPE_HEARING_AID) {
                CharSequence name = device.getProductName();
                return name == null || name.length() == 0 ? "蓝牙音频设备" : name.toString();
            }
        }
        return "";
    }

    static boolean handle(Context c, int code) {
        SharedPreferences pref = prefs(c);
        if (bluetooth(c).isEmpty()) return false;
        pref.edit().putInt("lastKey", code).putString("keyTime", time()).apply();
        if (MainActivity.learn(code)) return false;
        if (!pref.getBoolean("enabled", false)) return false;
        Rules rules = new Rules(pref);
        int slot = rules.find(code);
        if (slot < 0) return false;
        AudioManager audio = c.getSystemService(AudioManager.class);
        if (audio.getMode() != AudioManager.MODE_NORMAL) return false;
        int action = rules.action(slot);
        if (action == Rules.LIKE) return like(c, "");
        Player p = Player.read(c);
        if (!p.playing && !(action == Rules.TOGGLE && p.paused && !p.otherPlaying)) return false;
        try {
            android.media.session.MediaController.TransportControls controls = p.controller.getTransportControls();
            switch (action) {
                case Rules.PREVIOUS -> controls.skipToPrevious();
                case Rules.NEXT -> controls.skipToNext();
                case Rules.TOGGLE -> {
                    if (p.playing) controls.pause();
                    else controls.play();
                }
                default -> { return false; }
            }
            pref.edit().putString("result", time() + "  已发送 · " + Rules.ACTIONS[action]).apply();
            return true;
        } catch (SecurityException | IllegalStateException e) {
            report(c, "播放器暂不可用");
            return false;
        }
    }

    static String time() {
        return new SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(new Date());
    }

    static void report(Context c, String message) {
        prefs(c).edit().putString("result", time() + "  " + message).apply();
        Toast.makeText(c, message, Toast.LENGTH_SHORT).show();
    }

    // All callers use the main thread. Re-read before dispatch, then wait for the same song to change.
    static boolean like(Context context, String expectedTrack) {
        Context c = context.getApplicationContext();
        if (pending) {
            VolumeMonitor.trace("like: awaiting confirmation");
            return true;
        }
        Player p = Player.read(c);
        VolumeMonitor.trace("like: " + p.status);
        if (!expectedTrack.isEmpty() && !expectedTrack.equals(p.track)) {
            report(c, "歌曲已切换，请重新确认");
            return false;
        }
        if (!p.ready()) {
            if (p.playing || !expectedTrack.isEmpty()) report(c, p.status);
            return p.playing && p.state == Heart.State.FULL;
        }
        SharedPreferences prefs = prefs(c);
        long age = System.currentTimeMillis() - prefs.getLong("sentAt", 0);
        if (p.track.equals(prefs.getString("lastSent", "")) && age >= 0 && age < 30000) {
            VolumeMonitor.trace("like: duplicate blocked");
            report(c, "本首已发送过，请在网易云确认红心");
            return true;
        }
        try {
            if (!p.sendLike()) return false;
        } catch (SecurityException | IllegalStateException e) {
            VolumeMonitor.trace("like: send failed");
            report(c, "发送失败，请检查通知使用权");
            return false;
        }
        pending = true;
        VolumeMonitor.trace("like: sent");
        prefs.edit().putString("lastSent", p.track).putLong("sentAt", System.currentTimeMillis())
                .putString("result", time() + "  已发送，等待网易云确认").apply();
        confirm(c, p.track, SystemClock.elapsedRealtime() + 4500);
        return true;
    }

    private static void confirm(Context c, String track, long deadline) {
        main.postDelayed(() -> {
            Player now = Player.read(c);
            if (Heart.confirmed(track, now.track, now.state)) {
                pending = false;
                VolumeMonitor.trace("like: confirmed");
                prefs(c).edit().remove("lastSent").apply();
                report(c, "已喜欢 · " + now.title);
                Chime.play(c, false);
            } else if (SystemClock.elapsedRealtime() >= deadline) {
                pending = false;
                VolumeMonitor.trace("like: unconfirmed");
                report(c, "未确认结果，请在网易云查看");
            } else {
                confirm(c, track, deadline);
            }
        }, 350);
    }

}
