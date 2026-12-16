package app.earheart;

import org.junit.Test;
import static org.junit.Assert.*;

public class VolumeGestureTest {
    @Test public void screenOffSamplesCatchBothRealSwipesWithoutBroadcasts() {
        // Relative to 15:11:31 on the phone. Both first broadcasts were dropped.
        int interval = VolumeGesture.SCREEN_OFF_SAMPLE_MS;
        for (int offset = 0; offset < interval; offset++) {
            VolumeGesture detector = new VolumeGesture(60, 160);
            int matches = 0;
            for (int t = offset; t < 6000; t += interval) {
                boolean raised = (t >= 706 && t < 1016) || (t >= 4933 && t < 5285);
                int result = detector.change(raised ? 71 : 60, t);
                if (result != 0) {
                    assertEquals(Rules.UP_DOWN, result);
                    matches++;
                }
            }
            assertEquals("sampling offset " + offset, 2, matches);
            assertEquals("late notification must not replay", 0, detector.change(60, 33000));
        }
    }

    @Test public void broadcastAndSamplingShareTheSameGesture() {
        VolumeGesture detector = new VolumeGesture(60, 160);
        assertEquals(0, detector.change(71, 100));
        assertEquals(0, detector.change(71, 180));
        assertEquals(Rules.UP_DOWN, detector.change(60, 420));
        assertEquals(0, detector.change(60, 450));
        assertEquals(0, detector.change(60, 990));
    }

    @Test public void replaysRecordedVolumeStepsOnHighResolutionScale() {
        VolumeGesture v = new VolumeGesture(54, 160);
        // Consecutive STREAM_MUSIC events from the phone, in milliseconds.
        int[][] trace = {
                {28864,60,0}, {31718,71,0}, {32250,60,Rules.UP_DOWN},
                {34513,71,0}, {35078,60,Rules.UP_DOWN},
                {46317,50,0}, {46665,60,Rules.DOWN_UP},
                {48345,50,0}, {48782,60,Rules.DOWN_UP},
                {50832,71,0}, {51341,60,Rules.UP_DOWN}
        };
        for (int[] e : trace) {
            assertEquals("at " + e[0], e[2], v.change(e[1], e[0]));
            assertEquals("duplicate event", 0, v.change(e[1], e[0] + 4));
        }
    }

    @Test public void rejectsDragsIncompleteReturnsAndLongPauses() {
        VolumeGesture v = new VolumeGesture(60, 160);
        assertEquals(0, v.change(130, 200));
        assertEquals(0, v.change(60, 600));
        assertEquals(0, v.change(71, 1200));
        assertEquals(0, v.change(64, 1700));
        assertEquals(0, v.change(71, 4000));
        assertEquals(0, v.change(64, 4020));
    }

    @Test public void onlyTwoOppositeStepsWithinWindowTrigger() {
        VolumeGesture v = new VolumeGesture(4, 15);
        assertEquals(0, v.change(5, 100));
        assertEquals(0, v.change(5, 200));
        assertEquals(Rules.UP_DOWN, v.change(4, 550));
        assertEquals(0, v.change(3, 700));
        assertEquals(Rules.DOWN_UP, v.change(4, 1350));
    }

    @Test public void ignoresLargeJumpsTimeoutAndNoise() {
        VolumeGesture v = new VolumeGesture(5, 15);
        assertEquals(0, v.change(8, 1000));
        assertEquals(0, v.change(5, 1400));
        assertEquals(0, v.change(6, 1800));
        assertEquals(0, v.change(5, 5000));
        assertEquals(0, v.change(6, 5050));
    }
}
