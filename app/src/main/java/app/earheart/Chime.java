package app.earheart;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.util.Log;
import android.widget.Toast;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

final class Chime {
    static final String LEVEL = "chimeLevel";
    static final int DEFAULT_LEVEL = 70;
    private static final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private static short[] sound;
    private static AudioTrack active;
    static volatile String diagnostic = "idle";

    static void play(Context context, boolean preview) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = Shortcut.prefs(app);
        if (!preview && !prefs.getBoolean("tone", true)) {
            diagnostic = "disabled";
            return;
        }
        if (app.getSystemService(AudioManager.class).getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
            diagnostic = "media-muted";
            if (preview) Toast.makeText(app, "手机媒体音量已静音", Toast.LENGTH_SHORT).show();
            return;
        }
        int level = prefs.getInt(LEVEL, DEFAULT_LEVEL);
        worker.execute(() -> start(app, level, preview));
    }

    private static void start(Context app, int level, boolean preview) {
        if (active != null) {
            active.release();
            active = null;
        }
        if (sound == null) sound = ChimeWave.render();
        AudioTrack track = null;
        try {
            AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
            AudioFormat format = new AudioFormat.Builder()
                    .setSampleRate(ChimeWave.RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build();
            track = new AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(format)
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(sound.length * 2).build();
            if (track.write(sound, 0, sound.length) != sound.length
                    || track.setVolume(level / 100f) != AudioTrack.SUCCESS) {
                throw new IllegalStateException("Could not prepare confirmation chime");
            }
            track.play();
            active = track;
            diagnostic = (preview ? "preview" : "confirmed") + " level=" + level + " at=" + Shortcut.time();
            AudioTrack playing = track;
            worker.schedule(() -> inspect(playing), 350, TimeUnit.MILLISECONDS);
            worker.schedule(() -> finish(playing), 1600, TimeUnit.MILLISECONDS);
        } catch (IllegalStateException | IllegalArgumentException | UnsupportedOperationException | SecurityException e) {
            if (track != null) track.release();
            active = null;
            diagnostic = "failed=" + e.getClass().getSimpleName();
            Log.w("EarHeart", "Chime failed", e);
            if (preview) Shortcut.main.post(() -> Toast.makeText(app, "播放提示音失败", Toast.LENGTH_SHORT).show());
        }
    }

    private static void inspect(AudioTrack track) {
        if (track != active) return;
        AudioDeviceInfo device = track.getRoutedDevice();
        diagnostic += " outputType=" + (device == null ? "unknown" : device.getType())
                + " progress=" + track.getPlaybackHeadPosition();
    }

    private static void finish(AudioTrack track) {
        if (track != active) return;
        diagnostic += " frames=" + track.getPlaybackHeadPosition() + "/" + sound.length;
        track.release();
        active = null;
    }
}
