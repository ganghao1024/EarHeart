package app.earheart;

import org.junit.Test;
import static org.junit.Assert.*;

public class ScreenSamplingTest {
    @Test public void missedScreenBroadcastsDoNotStopChecksOrLoseTheSwipe() {
        ScreenSampling loop = new ScreenSampling();
        VolumeGesture detector = new VolumeGesture(60);
        int matches = 0;
        for (long t = 0; t <= 16000; t += loop.delay()) {
            // No invalidate() calls. Lock at 0.5s, unlock at 12s. Observed swipe lasted 460 ms.
            if (loop.due(t)) loop.checked(t, true, true);
            if (loop.sampling()) {
                int volume = t >= 10000 && t < 10460 ? 71 : 60;
                if (detector.change(volume, t) == Rules.UP_DOWN) matches++;
            }
        }
        assertEquals(1, matches);
        assertTrue(loop.sampling());
        assertEquals(ScreenSampling.SAMPLE_MS, loop.delay());
    }

    @Test public void replaysAllEightBluetoothPairsAcrossLockAndUnlockWithoutBroadcasts() {
        // OPPO audio service times relative to 14:24:40. Screen off at 8648, on at 23253.
        int[][] raised = {{1590, 2167}, {15988, 16527}, {38058, 38523}, {43285, 44048},
                {49165, 49638}, {55324, 55790}, {60547, 61004}, {64140, 64875}};
        for (int offset = 0; offset < ScreenSampling.SAMPLE_MS; offset++) {
            ScreenSampling loop = new ScreenSampling();
            VolumeGesture detector = new VolumeGesture(60);
            int matches = 0;
            boolean screenOn = true;
            for (int t = offset; t < 66000; t += loop.delay()) {
                boolean interactive = t < 8648 || t >= 23253;
                if (interactive != screenOn) {
                    screenOn = interactive;
                    loop.invalidate();
                }
                if (loop.due(t)) loop.checked(t, true, true);
                if (!loop.sampling()) continue;
                int level = 60;
                for (int[] pair : raised) {
                    if (t >= pair[0] && t < pair[1]) level = 71;
                }
                int code = detector.change(level, t);
                if (code != 0) {
                    assertEquals(Rules.UP_DOWN, code);
                    matches++;
                }
                assertEquals(0, detector.change(level, t + 1));
            }
            assertEquals("offset " + offset, raised.length, matches);
        }
    }

    @Test public void pauseAndDisconnectUseOnlySlowChecks() {
        ScreenSampling loop = new ScreenSampling();
        loop.checked(0, true, true);
        assertTrue(loop.sampling());
        loop.checked(1500, false, true);
        assertFalse(loop.sampling());
        assertEquals(ScreenSampling.CHECK_MS, loop.delay());
        loop.checked(3000, true, false);
        assertFalse(loop.sampling());
        assertEquals(ScreenSampling.CHECK_MS, loop.delay());
        loop.checked(4500, true, true);
        assertTrue(loop.sampling());
        assertEquals(ScreenSampling.SAMPLE_MS, loop.delay());
        assertFalse(loop.due(4600));
        loop.invalidate();
        assertTrue(loop.due(4600));
    }
}
