package app.earheart;

/** Low frequency readiness checks run independently of vendor screen broadcasts. */
final class ScreenSampling {
    static final int CHECK_MS = 1500;
    private long nextCheck;
    private boolean sampling;

    boolean due(long now) {
        return now >= nextCheck;
    }

    void invalidate() {
        nextCheck = 0;
    }

    void checked(long now, boolean interactive, boolean bluetooth, boolean playing) {
        sampling = !interactive && bluetooth && playing;
        nextCheck = now + CHECK_MS;
    }

    boolean sampling() {
        return sampling;
    }

    int delay() {
        return sampling ? VolumeGesture.SCREEN_OFF_SAMPLE_MS : CHECK_MS;
    }
}
