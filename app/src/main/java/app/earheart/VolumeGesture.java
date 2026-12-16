package app.earheart;

/** Two opposite small changes returning to the initial volume. Never changes the volume. */
final class VolumeGesture {
    static final int SCREEN_OFF_SAMPLE_MS = 90;
    private final int maxStep;
    private int last;
    private int step;
    private long start;

    VolumeGesture(int current, int maximum) {
        last = current;
        // A headset step can span multiple stream indices on high-resolution volume scales.
        // Allow up to one twelfth of the range, while rejecting large slider jumps.
        maxStep = Math.max(1, (maximum + 11) / 12);
    }

    int change(int volume, long now) {
        int delta = volume - last;
        if (delta == 0) return 0;
        last = volume;
        long elapsed = now - start;
        if (step != 0 && delta == -step && elapsed >= 120 && elapsed <= 1800) {
            int code = step > 0 ? Rules.UP_DOWN : Rules.DOWN_UP;
            step = 0;
            return code;
        }
        step = Math.abs(delta) <= maxStep ? delta : 0;
        start = now;
        return 0;
    }
}
