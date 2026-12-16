package app.earheart;

import android.service.quicksettings.TileService;

public final class HeartTile extends TileService {
    @Override public void onClick() {
        super.onClick();
        if (isLocked()) {
            unlockAndRun(this::send);
        } else {
            send();
        }
    }

    private void send() {
        Player p = Player.read(this);
        if (p.ready()) Shortcut.like(this, p.track);
        else Shortcut.report(this, p.status);
    }
}
