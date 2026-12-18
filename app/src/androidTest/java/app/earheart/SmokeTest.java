package app.earheart;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.view.ViewGroup;
import android.view.View;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static org.junit.Assert.*;

public class SmokeTest {
    private final Instrumentation test = InstrumentationRegistry.getInstrumentation();
    private final Context context = test.getTargetContext();

    private boolean contains(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) return true;
        if (v instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++)
                if (contains(group.getChildAt(i), text)) return true;
        }
        return false;
    }

    @Test public void launchesWithoutNotificationOrKeyPermissions() {
        Activity a = test.startActivitySync(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            test.runOnMainSync(() -> {
                View root = a.getWindow().getDecorView();
                assertTrue(contains(root, "耳边红心"));
                assertTrue(contains(root, "＋  添加快捷键"));
                assertTrue(contains(root, "测试音量组合"));
                assertTrue(contains(root, "试听"));
                assertTrue(contains(root, "通知使用权"));
                assertFalse(Shortcut.handle(context, android.view.KeyEvent.KEYCODE_MEDIA_NEXT));
            });
        } finally {
            a.finish();
        }
    }

    @Test public void emulatorPlaysPreviewAndConfirmedChimeButRespectsMuteSwitch() throws Exception {
        // Never generate test audio on a physical device.
        org.junit.Assume.assumeTrue(android.os.Build.HARDWARE.equals("ranchu")
                || android.os.Build.HARDWARE.equals("goldfish"));
        android.content.SharedPreferences p = Shortcut.prefs(context);
        boolean original = p.getBoolean("tone", true);
        try {
            p.edit().putBoolean("tone", false).apply();
            Chime.play(context, false);
            assertEquals("disabled", Chime.diagnostic);
            assertChimePlays(true, "preview");
            p.edit().putBoolean("tone", true).apply();
            assertChimePlays(false, "confirmed");
        } finally {
            p.edit().putBoolean("tone", original).apply();
        }
    }

    private void assertChimePlays(boolean preview, String kind) throws InterruptedException {
        Chime.play(context, preview);
        long deadline = android.os.SystemClock.elapsedRealtime() + 10000;
        String result;
        do {
            Thread.sleep(50);
            result = Chime.diagnostic;
            if (result.startsWith(kind) && result.contains("frames=")) break;
        } while (android.os.SystemClock.elapsedRealtime() < deadline);
        assertTrue(result, result.startsWith(kind));
        assertTrue(result, result.contains("frames=32640/32640"));
    }

    @Test public void legacyBindingsAreUpdatedByCommandWithoutDuplicates() {
        android.content.SharedPreferences prefs = context.getSharedPreferences("testBindings", 0);
        prefs.edit().clear().putInt("input.1", 87).putInt("action.1", Rules.LIKE)
                .putInt("input.8", Rules.UP_DOWN).putInt("action.8", Rules.LIKE).apply();
        Rules rules = new Rules(prefs);
        assertTrue(rules.usesVolume());
        rules.save(87, Rules.PREVIOUS);
        rules.save(88, Rules.NEXT);
        assertEquals(1, new Rules(prefs).find(87));
        assertEquals(Rules.PREVIOUS, rules.action(1));
        assertEquals(Rules.NEXT, rules.action(rules.find(88)));
        assertThrows(IllegalArgumentException.class, () -> rules.save(0, Rules.PREVIOUS));
        rules.remove(1);
        assertEquals(-1, rules.find(87));
        assertTrue(rules.hasRules());
        rules.remove(rules.find(88));
        rules.remove(rules.find(Rules.UP_DOWN));
        assertFalse(rules.hasRules());
    }

    @Test public void authorizedVolumeWatchWorksWithoutBoundServiceAndStopsOnRevocation() {
        org.junit.Assume.assumeTrue(android.os.Build.HARDWARE.equals("ranchu")
                || android.os.Build.HARDWARE.equals("goldfish"));
        android.content.SharedPreferences p = Shortcut.prefs(context);
        boolean enabled = p.getBoolean("enabled", false);
        int input = p.getInt("input.8", 0);
        test.runOnMainSync(() -> {
            VolumeMonitor monitor = VolumeMonitor.get(context);
            try {
                p.edit().putBoolean("enabled", true).putInt("input.8", Rules.UP_DOWN).apply();
                // Simulate granted access on a fresh emulator without a bound listener.
                assertFalse(MusicListener.isConnected());
                monitor.sync(true);
                monitor.sync(true);
                assertTrue(watching(monitor));
                monitor.sync(false);
                assertFalse(watching(monitor));
                monitor.sync(true);
                assertTrue(watching(monitor));
                p.edit().putBoolean("enabled", false).apply();
                monitor.sync(true);
                assertFalse(watching(monitor));
            } finally {
                p.edit().putBoolean("enabled", enabled).putInt("input.8", input).apply();
                monitor.sync(Player.allowed(context));
            }
        });
    }

    private boolean watching(VolumeMonitor monitor) {
        StringWriter text = new StringWriter();
        monitor.dump(new PrintWriter(text));
        return text.toString().contains("watching=true");
    }

    @Test public void unrelatedButtonsCannotLike() {
        test.runOnMainSync(() -> {
            MediaSession session = new MediaSession(context, "TestPlayer");
            try {
                session.setMetadata(new MediaMetadata.Builder()
                        .putString(MediaMetadata.METADATA_KEY_TITLE, "Test").build());
                PlaybackState playback = new PlaybackState.Builder()
                        .setState(PlaybackState.STATE_PLAYING, 100, 1f)
                        .addCustomAction("save", "收藏", 1)
                        .addCustomAction("text", "lyric", 2).build();
                Player p = Player.snapshot(context, session.getController(), playback);
                assertTrue(p.playing);
                assertNull(p.action);
                assertFalse(p.ready());
            } finally {
                session.release();
            }
        });
    }

    @Test public void sendsOnlyTheHeartActionThenStopsAfterItFills() throws Exception {
        LinkedBlockingQueue<String> calls = new LinkedBlockingQueue<>();
        MediaSession session = new MediaSession(context, "FakeMusic");
        try {
            session.setCallback(new MediaSession.Callback() {
                @Override public void onCustomAction(String action, android.os.Bundle extras) {
                    calls.add(action);
                }
            }, new android.os.Handler(android.os.Looper.getMainLooper()));
            session.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, "A").build());
            PlaybackState empty = new PlaybackState.Builder()
                    .setState(PlaybackState.STATE_PLAYING, 100, 1f)
                    .addCustomAction("collect", "收藏", R.drawable.ic_tile)
                    .addCustomAction("actualHeartAction", "like", R.drawable.test_outline).build();
            session.setPlaybackState(empty);
            Player before = Player.snapshot(context, session.getController(), empty);
            assertTrue(before.sendLike());
            assertEquals("actualHeartAction", calls.poll(10, TimeUnit.SECONDS));
            PlaybackState full = new PlaybackState.Builder()
                    .setState(PlaybackState.STATE_PLAYING, 100, 1f)
                    .addCustomAction("actualHeartAction", "like", R.drawable.ic_tile).build();
            session.setPlaybackState(full);
            Player after = Player.snapshot(context, session.getController(), full);
            assertTrue(Heart.confirmed(before.track, after.track, after.state));
            assertFalse(after.sendLike());
            assertTrue(calls.isEmpty());
        } finally {
            session.release();
        }
    }
}
