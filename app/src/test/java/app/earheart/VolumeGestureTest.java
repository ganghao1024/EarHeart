package app.earheart;

import org.junit.Test;
import static org.junit.Assert.*;

public class VolumeGestureTest {
    @Test public void screenOffSamplesCatchBothRealSwipesWithoutBroadcasts() {
        // Relative to 15:11:31 on the phone. Both first broadcasts were dropped.
        int interval = ScreenSampling.SAMPLE_MS;
        for (int offset = 0; offset < interval; offset++) {
            VolumeGesture detector = new VolumeGesture(60);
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
        VolumeGesture detector = new VolumeGesture(60);
        assertEquals(0, detector.change(71, 100));
        assertEquals(0, detector.change(71, 180));
        assertEquals(Rules.UP_DOWN, detector.change(60, 420));
        assertEquals(0, detector.change(60, 450));
        assertEquals(0, detector.change(60, 990));
    }

    @Test public void replaysRecordedVolumeStepsOnHighResolutionScale() {
        VolumeGesture v = new VolumeGesture(54);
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

    @Test public void acceptsPartialReturnsAndOvershootsInBothDirections() {
        VolumeGesture v = new VolumeGesture(60);
        assertEquals(0, v.change(71, 200));
        assertEquals(Rules.UP_DOWN, v.change(64, 600));
        assertEquals(0, v.change(50, 1200));
        assertEquals(Rules.DOWN_UP, v.change(55, 1700));
        assertEquals(0, v.change(60, 2000));
        assertEquals(Rules.UP_DOWN, v.change(40, 2300));
        assertEquals(0, v.change(35, 2600));
        assertEquals(Rules.DOWN_UP, v.change(60, 3000));
    }

    @Test public void acceptsReversalOnAdjacentScreenOffSamples() {
        VolumeGesture v = new VolumeGesture(60);
        assertEquals(0, v.change(71, 1000));
        assertEquals(Rules.UP_DOWN, v.change(64, 1000 + ScreenSampling.SAMPLE_MS));
        assertEquals(0, v.change(64, 1200));
        assertEquals(0, v.change(71, 1300));
    }

    @Test public void sameDirectionRefreshesWindowButDuplicateLevelDoesNot() {
        VolumeGesture v = new VolumeGesture(4);
        assertEquals(0, v.change(5, 100));
        assertEquals(0, v.change(6, 2500));
        assertEquals(Rules.UP_DOWN, v.change(5, 3000));
        assertEquals(0, v.change(6, 4000));
        assertEquals(0, v.change(6, 6000));
        assertEquals(0, v.change(5, 6600));
    }

    @Test public void onlyTwoOppositeStepsWithinWindowTrigger() {
        VolumeGesture v = new VolumeGesture(4);
        assertEquals(0, v.change(5, 100));
        assertEquals(0, v.change(5, 200));
        assertEquals(Rules.UP_DOWN, v.change(4, 550));
        assertEquals(0, v.change(3, 700));
        assertEquals(Rules.DOWN_UP, v.change(4, 1350));
    }

    @Test public void includesWindowBoundariesButIgnoresJitterAndTimeout() {
        for (int gap : new int[]{20, 59, 60, 120, 2000, 2500, 2501, 3200}) {
            VolumeGesture v = new VolumeGesture(5);
            assertEquals(0, v.change(7, 1000));
            int expected = gap >= 60 && gap <= 2500 ? Rules.UP_DOWN : 0;
            assertEquals("gap " + gap, expected, v.change(6, 1000 + gap));
        }
    }
}
