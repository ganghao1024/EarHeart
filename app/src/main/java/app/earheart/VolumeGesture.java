package app.earheart;

/** Match opposite directions regardless of step size. Never change the volume. */
final class VolumeGesture {
    // Accept changes seen on adjacent samples, but filter faster jitter.
    private static final int MIN_GAP_MS = 60;
    private static final int MAX_GAP_MS = 2500;
    private int last;
    private int direction;
    private long changedAt;

    VolumeGesture(int current) {
        last = current;
    }

    int change(int volume, long now) {
        int next = Integer.compare(volume, last);
        if (next == 0) return 0;
        last = volume;
        long elapsed = now - changedAt;
        changedAt = now;
        if (next == -direction && elapsed >= MIN_GAP_MS && elapsed <= MAX_GAP_MS) {
            int code = direction > 0 ? Rules.UP_DOWN : Rules.DOWN_UP;
            direction = 0;
            return code;
        }
        direction = next;
        return 0;
    }
}
