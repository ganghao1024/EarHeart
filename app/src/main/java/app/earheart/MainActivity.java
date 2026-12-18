package app.earheart;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.Spinner;
import android.widget.ArrayAdapter;

public final class MainActivity extends Activity {
    private static final int INK = 0xff201e2c, MUTED = 0xff676779, RED = 0xffc62c4d,
            ROSE = 0xffffedf1, WHITE = Color.WHITE, GREEN = 0xff10745b;
    private static long learningUntil;
    private static int learnedCode;
    private boolean detecting;
    private static final String ADD_RULE = "＋  添加快捷键";
    private Rules rules;
    private LinearLayout ruleList;
    private SharedPreferences prefs;
    private TextView device, title, artist, status, detected, result, details, guidance, volumeStatus;
    private AlertDialog volumeTest;
    private Button like, notice, keys, learnButton;
    private Switch enabled;
    private Switch screenOff;
    private LinearLayout screenOptions;
    private TextView screenStatus;
    private Button showNotification;
    private Player player;
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            update();
            Shortcut.main.postDelayed(this, 1100);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Shortcut.prefs(this);
        rules = new Rules(prefs);
        ScrollView scroll = new ScrollView(this);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets b = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                v.setPadding(b.left, b.top, b.right, b.bottom);
            }
            return insets;
        });
        LinearLayout root = column();
        root.setPadding(dp(18), dp(20), dp(18), dp(32));
        scroll.addView(root);
        setContentView(scroll);
        LinearLayout header = row(root);
        text(header, "耳边红心", 26, INK, true, 0);
        Button help = button(header, "使用说明", false, v -> help());
        help.setBackgroundColor(Color.TRANSPARENT);
        device = text(root, "", 14, MUTED, false, 3);
        device.setOnClickListener(v -> open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));

        FrameLayout hero = new FrameLayout(this);
        hero.setBackground(shape(0xff262334, 24));
        add(root, hero, 18, -1, -2);
        RecordView disc = new RecordView(this);
        FrameLayout.LayoutParams vinyl = new FrameLayout.LayoutParams(dp(145), dp(145), Gravity.END | Gravity.TOP);
        vinyl.setMargins(0, dp(8), -dp(24), 0);
        hero.addView(disc, vinyl);
        LinearLayout music = column();
        hero.addView(music);
        music.setPadding(dp(20), dp(20), dp(20), dp(18));
        LinearLayout labels = column();
        labels.setPadding(0, 0, dp(104), 0);
        music.addView(labels);
        text(labels, "网易云音乐", 13, 0xffff9aaf, true, 0);
        title = text(labels, "", 21, WHITE, true, 15);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        artist = text(labels, "", 14, 0xffd2cfdc, false, 4);
        artist.setSingleLine();
        status = text(music, "", 14, WHITE, false, 32);
        LinearLayout actions = row(music);
        actions.setPadding(0,dp(10),0,0);
        like = button(actions, "点亮红心", true, v -> {
            Shortcut.like(this, player.track);
            update();
        });
        Button launch = button(actions, "打开网易云", false, v -> {
            Intent intent = getPackageManager().getLaunchIntentForPackage(Player.NETEASE);
            if (intent != null) open(intent);
            else toast("没有找到网易云音乐官方 App");
        });
        launch.setTextColor(WHITE);
        launch.setBackground(ripple(0xff453f56));

        section(root, "耳机快捷键");
        LinearLayout settings = card(root);
        LinearLayout toggle = row(settings);
        text(toggle, "启用快捷键", 17, INK, true, 0);
        enabled = toggle(toggle, "启用快捷键", "enabled", false);
        enabled.setOnCheckedChangeListener((v, checked) -> {
            if (checked && !rules.hasRules()) {
                enabled.setChecked(false);
                choose();
                return;
            }
            prefs.edit().putBoolean("enabled", checked).apply();
            ScreenOffService.sync(this);
            update();
        });
        ruleList = column();
        settings.addView(ruleList);
        drawRules();
        learnButton = button(settings, ADD_RULE, false, v -> {
            if (detecting) stopLearning();
            else choose();
        });
        guidance = text(settings, "", 13, MUTED, false, 10);
        volumeStatus = text(settings, "", 14, GREEN, false, 8);
        detected = text(settings, "", 13, MUTED, false, 6);
        result = text(settings, "", 14, INK, false, 8);
        screenOptions = column();
        settings.addView(screenOptions);
        screenOff = toggle(rowWithLabel(screenOptions, "后台监听（含熄屏）"), "后台监听（含熄屏）", ScreenOffService.PREF, true);
        screenOff.setOnCheckedChangeListener((v, checked) -> {
            prefs.edit().putBoolean(ScreenOffService.PREF, checked).apply();
            ScreenOffService.sync(this);
        });
        screenStatus = text(screenOptions, "", 13, MUTED, false, 0);
        showNotification = button(screenOptions, "允许显示监听通知", false, v -> notificationPermission());
        button(screenOptions, "查看后台耗电设置", false, v -> batteryHelp());
        button(settings, "测试音量组合", false, v -> testVolume());
        button(settings, "打开蓝牙设置", false, v -> headsetSettings());

        section(root, "权限与提示");
        LinearLayout setup = card(root);
        notice = button(rowWithLabel(setup, "通知使用权"), "开启", false, v -> notificationSettings());
        keys = button(rowWithLabel(setup, "无障碍按键服务"), "开启", false, v -> keySettings());
        toggle(rowWithLabel(setup, "成功提示音"), "成功提示音", "tone", true);
        chimeSettings(setup);
        details = text(root, "", 12, MUTED, false, 16);
    }

    @Override protected void onResume() {
        super.onResume();
        ScreenOffService.sync(this);
        refresh.run();
    }

    @Override protected void onPause() {
        Shortcut.main.removeCallbacks(refresh);
        if (volumeTest != null) volumeTest.dismiss();
        stopLearning();
        super.onPause();
    }

    private static boolean learning() {
        return SystemClock.elapsedRealtime() < learningUntil;
    }

    static boolean learn(int key) {
        if (!learning()) return false;
        if (key > 0 && learnedCode == 0) learnedCode = key;
        return true;
    }

    private void stopLearning() {
        learningUntil = 0;
        detecting = false;
        learnedCode = 0;
        learnButton.setText(ADD_RULE);
    }

    private void update() {
        if (detecting && (learnedCode != 0 || !learning())) {
            int code = learnedCode;
            stopLearning();
            if (code != 0) edit(code);
            else new AlertDialog.Builder(this).setTitle("没有收到媒体按键")
                    .setMessage("耳机可能只在本地处理了操作，或系统把按键直接交给了播放器。可换一个按键重试，或改用音量组合。")
                    .setPositiveButton("蓝牙设置", (d,i) -> headsetSettings())
                    .setNeutralButton("重新检测", (d,i) -> detect())
                    .setNegativeButton("关闭", null).show();
        }
        player = Player.read(this);
        boolean access = Player.allowed(this);
        VolumeMonitor monitor = VolumeMonitor.get(this);
        monitor.sync(access);
        String bt = Shortcut.bluetooth(this);
        device.setText(bt.isEmpty() ? "○  未连接蓝牙耳机  ·  去连接" : "●  " + bt + "  ·  已连接");
        device.setTextColor(bt.isEmpty() ? MUTED : GREEN);
        title.setText(player.title.isEmpty() ? "等待播放" : player.title);
        artist.setText(player.artist.isEmpty() ? "耳机快捷控制" : player.artist);
        status.setText(player.status);
        like.setText(player.state == Heart.State.FULL ? "♥  已喜欢" : "♡  点亮红心");
        like.setEnabled(player.ready());
        like.setAlpha(player.ready() ? 1f : 0.65f);
        notice.setText(access ? "已开启" : "去开启");
        keys.setText(KeyService.connected ? "已连接" : "去开启");
        enabled.setChecked(prefs.getBoolean("enabled", false));
        boolean volumeRule = rules.usesVolume();
        screenOptions.setVisibility(volumeRule && enabled.isChecked() && access ? View.VISIBLE : View.GONE);
        screenOff.setChecked(prefs.getBoolean(ScreenOffService.PREF, true));
        screenStatus.setText(screenOff.isChecked() ? ScreenOffService.status() : "已关闭主动检测，退到后台后可能漏掉音量变化。");
        boolean notices = getSystemService(android.app.NotificationManager.class).areNotificationsEnabled();
        showNotification.setVisibility(!notices && screenOff.isChecked() ? View.VISIBLE : View.GONE);
        volumeStatus.setVisibility(volumeRule && enabled.isChecked() ? View.VISIBLE : View.GONE);
        if (volumeStatus.getVisibility() == View.VISIBLE) {
            volumeStatus.setText(monitor.status());
            volumeStatus.setTextColor(access ? GREEN : RED);
        }
        String last = Shortcut.label(prefs.getInt("lastKey", 0));
        detected.setText(last.isEmpty() ? (volumeRule ? "等待识别音量组合" : "还没收到媒体按键") :
                "上次收到  " + last + "  ·  " + prefs.getString("keyTime", ""));
        learnButton.setText(detecting ? "停止检测  ·  " +
                Math.max(1,(learningUntil - SystemClock.elapsedRealtime() + 999)/1000) + "s" : ADD_RULE);
        guidance.setText(learning() ? "请操作一次耳机媒体按键。检测时原来的切歌或暂停仍会执行。" :
                !access ? "先打开下方的通知使用权，播放歌曲后试试点亮红心。" :
                !rules.hasRules() ? "添加音量组合，或检测耳机发给手机的媒体按键。" :
                !enabled.isChecked() ? "快捷键已保存，打开上方开关才会生效。" :
                bt.isEmpty() ? "连接蓝牙音频设备后，快捷键才会生效。" :
                "所有蓝牙耳机共用这组规则。手机或其他设备发出相同指令也可能触发。");
        result.setText(prefs.getString("result", ""));
        result.setVisibility(result.length() == 0 ? View.GONE : View.VISIBLE);
        details.setText(getString(R.string.player_detail, player.details));
    }

    private void testVolume() {
        if (!Player.allowed(this)) {
            notificationSettings();
            return;
        }
        stopLearning();
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("测试音量组合")
                .setMessage("正在连接音量监听…").setPositiveButton("结束测试", null).create();
        volumeTest = dialog;
        VolumeMonitor monitor = VolumeMonitor.get(this);
        dialog.setOnDismissListener(d -> {
            monitor.endPreview();
            volumeTest = null;
        });
        dialog.show();
        monitor.startPreview(dialog::setMessage);
    }

    private void choose() {
        String up = Shortcut.label(Rules.UP_DOWN), down = Shortcut.label(Rules.DOWN_UP);
        boolean assistantAvailable = Build.VERSION.SDK_INT >= 29
                && getSystemService(RoleManager.class).isRoleAvailable(RoleManager.ROLE_ASSISTANT);
        String[] options = assistantAvailable
                ? new String[]{up, down, "检测媒体按键", Shortcut.label(Shortcut.ASSIST)}
                : new String[]{up, down, "检测媒体按键"};
        new AlertDialog.Builder(this).setTitle("选择触发方式")
                .setItems(options, (d, index) -> {
                    switch (index) {
                        case 0 -> edit(Rules.UP_DOWN);
                        case 1 -> edit(Rules.DOWN_UP);
                        case 2 -> detect();
                        case 3 -> edit(Shortcut.ASSIST);
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    private void drawRules() {
        ruleList.removeAllViews();
        for (int i = 0; i < Rules.SLOT_COUNT; i++) {
            int key = rules.input(i);
            if (key == 0) continue;
            LinearLayout line = row(ruleList);
            line.setPadding(0,dp(8),0,dp(8));
            text(line, Shortcut.label(key) + "  →  " + Rules.ACTIONS[rules.action(i)], 15, INK, true, 0);
            button(line, "编辑", false, v -> edit(key));
        }
    }

    private Spinner picker(LinearLayout parent, String[] labels, int index) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(index);
        add(parent, spinner, 0, -1, dp(50));
        return spinner;
    }

    private void edit(int code) {
        int slot = rules.find(code);
        boolean volume = code == Rules.UP_DOWN || code == Rules.DOWN_UP;
        LinearLayout form = column();
        form.setPadding(dp(24), dp(12), dp(24), dp(6));
        String hint = volume ? "两次调节间隔 0.06～2.5 秒，无需回到原音量。反向微调或使用手机音量键也可能触发。" :
                code == Shortcut.ASSIST ? "需将耳边红心设为默认数字助理，会替换原助手。手机唤醒助手也可能触发。" :
                "按手机收到的媒体指令执行，无法区分来自哪只耳机。启用后可能替代原来的按键功能。";
        text(form, hint, 14, MUTED, false, 2);
        text(form, "执行动作", 14, RED, true, 18);
        Spinner action = picker(form, Rules.ACTIONS, slot < 0 ? Rules.LIKE : rules.action(slot));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        String title = (slot < 0 ? "添加快捷键" : "编辑快捷键") + " · " + Shortcut.label(code);
        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle(title)
                .setView(scroll).setNegativeButton("取消", null)
                .setPositiveButton("保存", (d,i) -> {
                    rules.save(code, action.getSelectedItemPosition());
                    refreshRules();
                    if (code == Shortcut.ASSIST) assistant();
                    else if (!volume && !KeyService.connected) keySettings();
                });
        if (slot >= 0) builder.setNeutralButton("删除", (d,i) -> {
            rules.remove(slot);
            refreshRules();
        });
        builder.show();
    }

    private void refreshRules() {
        ScreenOffService.sync(this);
        drawRules();
        update();
    }

    private void detect() {
        if (!KeyService.connected) keySettings();
        else if (Shortcut.bluetooth(this).isEmpty()) toast("请先连接蓝牙耳机");
        else {
            detecting = true;
            learnedCode = 0;
            learningUntil = SystemClock.elapsedRealtime() + 15000;
            update();
        }
    }

    private void headsetSettings() {
        open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    }

    private void notificationSettings() {
        confirm("通知使用权", "系统会允许本应用访问通知。耳边红心只检查播放状态和网易云歌曲，不读取消息正文，不联网。请在设置中选择“耳边红心”。",
                () -> open(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
    }

    private void chimeSettings(LinearLayout setup) {
        int level = prefs.getInt(Chime.LEVEL, Chime.DEFAULT_LEVEL);
        TextView label = text(setup, getString(R.string.tone_level, level), 14, INK, false, 2);
        LinearLayout controls = row(setup);
        SeekBar volume = new SeekBar(this);
        volume.setContentDescription("提示音量");
        volume.setMin(5);
        volume.setMax(100);
        volume.setProgress(level);
        controls.addView(volume, new LinearLayout.LayoutParams(0, dp(48), 1));
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                label.setText(getString(R.string.tone_level, progress));
                if (user) prefs.edit().putInt(Chime.LEVEL, progress).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        button(controls, "试听", false, v -> Chime.play(this, true));
        text(setup, "只调节提示音，不会改变音乐音量。试听不会点红心。", 13, MUTED, false, 5);
    }

    private void notificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED && !prefs.getBoolean("askedNotify", false)) {
            prefs.edit().putBoolean("askedNotify", true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        } else {
            open(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
    }

    private void batteryHelp() {
        confirm("熄屏后无法识别音量组合？",
                "部分手机在锁屏后会暂停应用。可在耳边红心的应用信息里查看耗电管理，允许本应用后台运行。这样可能增加耗电，无需关闭全机省电功能。",
                () -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
    }

    private void keySettings() {
        confirm("无障碍按键服务", "请在已下载的应用中打开“耳边红心”。系统将按键事件交给本应用，只处理媒体按键，不读取屏幕。若手机直接把指令给了网易云，这里可能收不到。",
                () -> open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
    }

    private void assistant() {
        if (Build.VERSION.SDK_INT >= 29 && getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_ASSISTANT)) return;
        confirm("改用唤醒助手", "如果耳机支持唤醒语音助手，请将耳边红心设为默认数字助理，再回到这里启用快捷键。\n\n这会替换原助手，手机上的助手入口也可能触发所选动作。恢复原助手需要回到系统设置。",
                () -> {
                    if (Build.VERSION.SDK_INT >= 29) {
                        RoleManager roles = getSystemService(RoleManager.class);
                        if (roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT)
                                && !roles.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
                            open(roles.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT));
                            return;
                        }
                    }
                    open(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS));
                });
    }

    private void help() {
        new AlertDialog.Builder(this).setTitle("第一次使用")
                .setMessage("1　开启通知使用权，在网易云音乐播放一首未喜欢的歌。点“点亮红心”会将歌曲加入喜欢。\n\n"
                        + "2　连接蓝牙耳机，点“添加快捷键”。选择音量先升后降或先降后升，设置动作并保存，打开“启用快捷键”。可先点“测试音量组合”查看手机能否收到音量变化。\n\n"
                        + "3　若要用媒体按键，开启无障碍按键服务，再选“添加快捷键 → 检测媒体按键”。15 秒内操作一次耳机，收到指令后即可绑定。部分系统不会转发按键。\n\n"
                        + "应用只识别手机收到的指令，无法区分左右耳或点击次数。所有耳机共用规则。手动点红心和控制中心快捷开关无需连接耳机。")
                .setPositiveButton("知道了", null)
                .setNeutralButton("应用信息", (d,i) -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())))).show();
    }

    private void confirm(String title, String message, Runnable next) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setNegativeButton("取消", null).setPositiveButton("去设置", (d,i) -> next.run()).show();
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            toast("无法直接打开，请在系统设置中手动查找");
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private RippleDrawable ripple(int color) {
        return new RippleDrawable(android.content.res.ColorStateList.valueOf(0x24121128), shape(color,14), null);
    }

    private void add(LinearLayout parent, View v, int margin, int width, int height) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, height);
        lp.topMargin = dp(margin);
        parent.addView(v, lp);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        add(parent, row, 0, -1, -2);
        return row;
    }

    private LinearLayout rowWithLabel(LinearLayout root, String label) {
        LinearLayout line = row(root);
        text(line, label, 15, INK, false, 0);
        line.setMinimumHeight(dp(58));
        return line;
    }

    private LinearLayout card(LinearLayout root) {
        LinearLayout card = column();
        card.setPadding(dp(18), dp(12), dp(18), dp(17));
        card.setBackground(shape(WHITE, 20));
        add(root, card, 10, -1, -2);
        return card;
    }

    private void section(LinearLayout root, String name) {
        text(root, name, 18, INK, true, 22);
    }

    private TextView text(LinearLayout parent, String s, int size, int color, boolean bold, int top) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(size);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        if (parent.getOrientation() == LinearLayout.HORIZONTAL)
            parent.addView(t, new LinearLayout.LayoutParams(0,-2,1));
        else add(parent,t,top,-1,-2);
        return t;
    }

    private Button button(LinearLayout parent, String s, boolean primary, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(primary ? WHITE : RED);
        b.setStateListAnimator(null);
        b.setBackground(ripple(primary ? RED : ROSE));
        b.setPadding(dp(13), dp(8), dp(13), dp(8));
        b.setMinimumHeight(dp(48));
        b.setOnClickListener(listener);
        boolean full = parent.getOrientation() == LinearLayout.VERTICAL;
        if (primary || (parent.getChildCount() > 0 && parent.getChildAt(0) instanceof Button)) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,-2,1);
            if (!primary) lp.leftMargin = dp(10);
            parent.addView(b, lp);
        } else add(parent,b,full ? 12 : 0, full ? -1 : -2,-2);
        return b;
    }

    private Switch toggle(LinearLayout parent, String title, String key, boolean initial) {
        Switch s = new Switch(this);
        s.setContentDescription(title);
        s.setMinHeight(dp(48));
        s.setChecked(prefs.getBoolean(key,initial));
        s.setOnCheckedChangeListener((v, checked) -> prefs.edit().putBoolean(key, checked).apply());
        parent.addView(s);
        return s;
    }
}
