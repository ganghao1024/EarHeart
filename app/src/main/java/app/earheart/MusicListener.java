package app.earheart;

import android.content.ComponentName;
import android.content.Context;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.util.Log;
import java.io.FileDescriptor;
import java.io.PrintWriter;

// Notification access grants access to media sessions. No notification contents are read.
public final class MusicListener extends NotificationListenerService {
    private static final long RETRY_MS = 60000;
    private static MusicListener connected;
    private static long nextAttempt;

    static boolean isConnected() {
        return connected != null;
    }

    // Only called for an authorized, active monitor. UI and service share the cooldown.
    static void ensureConnected(Context c) {
        long now = SystemClock.elapsedRealtime();
        if (isConnected() || now < nextAttempt) return;
        nextAttempt = now + RETRY_MS;
        try {
            requestRebind(new ComponentName(c, MusicListener.class));
        } catch (SecurityException | IllegalStateException e) {
            Log.w("EarHeart", "Cannot rebind notification listener", e);
        }
    }

    @Override public void onListenerConnected() {
        connected = this;
        VolumeMonitor.get(this).sync(Player.allowed(this));
    }

    @Override public void onListenerDisconnected() {
        if (connected != this) return;
        connected = null;
        VolumeMonitor.get(this).sync(Player.allowed(this));
    }

    @Override public void onDestroy() {
        onListenerDisconnected();
        super.onDestroy();
    }

    @Override protected void dump(FileDescriptor fd, PrintWriter out, String[] args) {
        VolumeMonitor.get(this).dump(out);
    }
}
