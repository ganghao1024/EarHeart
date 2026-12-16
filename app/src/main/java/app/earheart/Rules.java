package app.earheart;

import android.content.SharedPreferences;

// Keep the 1.4 preference slots so existing bindings survive an upgrade.
final class Rules {
    private static final int MEDIA_SLOTS = 8;
    static final int SLOT_COUNT = MEDIA_SLOTS + 2;
    static final String[] ACTIONS = {"网易云喜欢", "上一首", "下一首", "播放 / 暂停"};
    static final int LIKE = 0, PREVIOUS = 1, NEXT = 2, TOGGLE = 3;
    static final int UP_DOWN = -3, DOWN_UP = -4;

    private final SharedPreferences prefs;

    Rules(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    int input(int slot) {
        return prefs.getInt("input." + slot, 0);
    }

    int action(int slot) {
        return prefs.getInt("action." + slot, LIKE);
    }

    int find(int code) {
        if (code != 0) {
            for (int i = 0; i < SLOT_COUNT; i++) if (input(i) == code) return i;
        }
        return -1;
    }

    boolean hasRules() {
        for (int i = 0; i < SLOT_COUNT; i++) if (input(i) != 0) return true;
        return false;
    }

    boolean usesVolume() {
        return input(MEDIA_SLOTS) == UP_DOWN || input(MEDIA_SLOTS + 1) == DOWN_UP;
    }

    void save(int code, int action) {
        if (Shortcut.label(code).isEmpty() || action < 0 || action >= ACTIONS.length)
            throw new IllegalArgumentException("Invalid binding");
        int slot = find(code);
        if (slot < 0) {
            if (code == UP_DOWN) slot = MEDIA_SLOTS;
            else if (code == DOWN_UP) slot = MEDIA_SLOTS + 1;
            else {
                slot = 0;
                while (slot < MEDIA_SLOTS && input(slot) != 0) slot++;
                if (slot == MEDIA_SLOTS) throw new IllegalStateException("No free media slot");
            }
        }
        prefs.edit().putInt("input." + slot, code).putInt("action." + slot, action).apply();
    }

    void remove(int slot) {
        prefs.edit().remove("input." + slot).remove("action." + slot).apply();
        if (!hasRules()) prefs.edit().putBoolean("enabled", false).apply();
    }
}
