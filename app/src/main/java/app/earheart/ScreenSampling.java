package app.earheart;

/** Volume broadcasts can be delayed even with the screen on and the app in the background. */
final class ScreenSampling {
    static final int CHECK_MS = 1500;
    static final int SAMPLE_MS = 90;
    private long nextCheck;
    private boolean sampling;

    boolean due(long now) {
        return now >= nextCheck;
    }

    void invalidate() {
        nextCheck = 0;
    }

    void checked(long now, boolean bluetooth, boolean playing) {
        sampling = bluetooth && playing;
        nextCheck = now + CHECK_MS;
    }

    boolean sampling() {
        return sampling;
    }

    int delay() {
        return sampling ? SAMPLE_MS : CHECK_MS;
    }
}
