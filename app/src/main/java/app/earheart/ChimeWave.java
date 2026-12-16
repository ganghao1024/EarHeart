package app.earheart;

/** Two rising notes with a short attack and a soft tail, mixed into the media stream. */
final class ChimeWave {
    static final int RATE = 48000;
    static final int DURATION_MS = 680;

    static short[] render() {
        short[] pcm = new short[RATE * DURATION_MS / 1000];
        note(pcm, 25, 235, 784);
        note(pcm, 300, 350, 1174.66);
        return pcm;
    }

    private static void note(short[] pcm, int startMs, int durationMs, double hz) {
        int start = RATE * startMs / 1000;
        int length = RATE * durationMs / 1000;
        for (int i = 0; i < length; i++) {
            double t = (double) i / RATE;
            double phase = 2 * Math.PI * hz * t;
            double attack = Math.min(1, t / 0.012);
            double fade = Math.min(1, (length - i) / (0.075 * RATE));
            double wave = Math.sin(phase) + 0.14 * Math.sin(2 * phase) + 0.06 * Math.sin(3 * phase);
            pcm[start + i] = (short) (22500 * attack * fade * Math.exp(-3.0 * t) * wave);
        }
    }
}
