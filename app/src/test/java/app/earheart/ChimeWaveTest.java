package app.earheart;

import static org.junit.Assert.*;
import org.junit.Test;

public class ChimeWaveTest {
    @Test public void playsTwoDistinctNotesWithSilenceAndNoClipping() {
        short[] samples = ChimeWave.render();
        assertEquals(32640, samples.length);
        int peak = 0;
        for (short sample : samples) peak = Math.max(peak, Math.abs((int) sample));
        assertTrue(peak > 16000 && peak < 28000);
        assertEquals(0, crossings(samples, 0, 20));
        assertEquals(78, crossings(samples, 50, 150), 2);
        assertEquals(0, crossings(samples, 265, 295));
        assertEquals(117, crossings(samples, 320, 420), 2);
        assertEquals(0, crossings(samples, 655, 680));
        assertEquals(0, samples[samples.length - 1]);
    }

    private static int crossings(short[] samples, int fromMs, int toMs) {
        int count = 0;
        for (int i = fromMs * 48 + 1; i < toMs * 48; i++) {
            if (samples[i - 1] <= 0 && samples[i] > 0) count++;
        }
        return count;
    }
}
