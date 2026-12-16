package app.earheart;

import org.junit.Test;
import static org.junit.Assert.*;

public class ScreenSamplingTest {
    @Test public void missedScreenBroadcastsDoNotStopChecksOrLoseTheSwipe() {
        ScreenSampling loop = new ScreenSampling();
        VolumeGesture detector = new VolumeGesture(60, 160);
        int matches = 0;
        for (long t = 0; t <= 16000; t += loop.delay()) {
            // No invalidate() calls. Lock at 0.5s, unlock at 12s. Observed swipe lasted 460 ms.
            if (loop.due(t)) loop.checked(t, t < 500 || t >= 12000, true, true);
            if (loop.sampling()) {
                int volume = t >= 10000 && t < 10460 ? 71 : 60;
                if (detector.change(volume, t) == Rules.UP_DOWN) matches++;
            }
        }
        assertEquals(1, matches);
        assertFalse(loop.sampling());
        assertEquals(ScreenSampling.CHECK_MS, loop.delay());
    }

    @Test public void screenOnPauseAndDisconnectUseOnlySlowChecks() {
        ScreenSampling loop = new ScreenSampling();
        loop.checked(0, true, true, true);
        assertFalse(loop.sampling());
        loop.checked(1500, false, false, true);
        assertFalse(loop.sampling());
        loop.checked(3000, false, true, false);
        assertFalse(loop.sampling());
        loop.checked(4500, false, true, true);
        assertTrue(loop.sampling());
        assertEquals(VolumeGesture.SCREEN_OFF_SAMPLE_MS, loop.delay());
        assertFalse(loop.due(4600));
        loop.invalidate();
        assertTrue(loop.due(4600));
    }
}
