package app.earheart;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import java.util.HashSet;

public final class KeyService extends AccessibilityService {
    static boolean connected;
    private final HashSet<Long> consumed = new HashSet<>();

    @Override protected void onServiceConnected() {
        connected = true;
    }

    @Override public void onDestroy() {
        connected = false;
        super.onDestroy();
    }

    @Override protected boolean onKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (key <= 0 || Shortcut.label(key).isEmpty()) return false;
        long id = ((long) event.getDeviceId() << 32) | key;
        if (event.getAction() == KeyEvent.ACTION_UP) return consumed.remove(id);
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        if (event.getRepeatCount() != 0) return consumed.contains(id);
        consumed.remove(id);
        if (!Shortcut.handle(this, key)) return false;
        consumed.add(id);
        return true;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
}
