package app.earheart;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;

public final class AssistActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String action = getIntent().getAction();
        if (state == null && (Intent.ACTION_ASSIST.equals(action) || Intent.ACTION_VOICE_COMMAND.equals(action))
                && Build.VERSION.SDK_INT >= 29 && getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
            Shortcut.handle(this, Shortcut.ASSIST);
        }
        finish();
    }
}
