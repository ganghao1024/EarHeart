package app.earheart;

import java.util.Locale;

/** A generic "like" action can toggle. Require evidence from its current icon. */
final class Heart {
    enum State { EMPTY, FULL, UNKNOWN, OTHER }

    static State classify(String label, int center, int edge) {
        return switch (label.trim().toLowerCase(Locale.ROOT)) {
            case "取消喜欢", "已喜欢", "取消红心", "unlike", "liked", "remove like" -> State.FULL;
            case "喜欢", "like", "红心", "我喜欢" -> {
                if (center > 190) yield State.FULL;
                if (center < 18 && edge > 120) yield State.EMPTY;
                yield State.UNKNOWN;
            }
            default -> State.OTHER;
        };
    }

    static boolean confirmed(String original, String current, State state) {
        return !original.isEmpty() && original.equals(current) && state == State.FULL;
    }
}
