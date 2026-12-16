package app.earheart;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.util.Log;

final class Player {
    static final String NETEASE = "com.netease.cloudmusic";
    String title = "", artist = "", track = "", status = "请先开启通知使用权";
    String details = "未读取到音乐按钮";
    Heart.State state = Heart.State.OTHER;
    MediaController controller;
    PlaybackState.CustomAction action;
    boolean playing, paused, otherPlaying;

    static boolean allowed(Context c) {
        return c.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(
                new ComponentName(c, MusicListener.class));
    }

    static Player read(Context c) {
        Player result = new Player();
        try {
            if (!allowed(c)) return result;
            result.status = "请用网易云音乐播放一首歌";
            for (MediaController mc : c.getSystemService(MediaSessionManager.class)
                    .getActiveSessions(new ComponentName(c, MusicListener.class))) {
                PlaybackState playback = mc.getPlaybackState();
                if (playback == null) continue;
                if (!NETEASE.equals(mc.getPackageName())) {
                    if (playback.getState() == PlaybackState.STATE_PLAYING) result.otherPlaying = true;
                    continue;
                }
                boolean other = result.otherPlaying;
                result = snapshot(c, mc, playback);
                result.otherPlaying = other;
                if (result.playing) return result;
            }
            return result;
        } catch (SecurityException e) {
            Player denied = new Player();
            denied.status = "无法访问播放器，请检查通知使用权";
            return denied;
        }
    }

    static Player snapshot(Context c, MediaController mc, PlaybackState playback) {
        Player p = new Player();
        p.controller = mc;
        p.playing = playback.getState() == PlaybackState.STATE_PLAYING;
        p.paused = playback.getState() == PlaybackState.STATE_PAUSED;
        MediaMetadata meta = mc.getMetadata();
        if (meta != null) {
            p.title = text(meta, MediaMetadata.METADATA_KEY_TITLE);
            if (p.title.isEmpty()) p.title = text(meta, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
            p.artist = text(meta, MediaMetadata.METADATA_KEY_ARTIST);
            if (!p.title.isEmpty()) p.track = text(meta, MediaMetadata.METADATA_KEY_MEDIA_ID)
                    + "\n" + p.title + "\n" + p.artist + "\n" + meta.getLong(MediaMetadata.METADATA_KEY_DURATION);
        }

        StringBuilder info = new StringBuilder();
        for (PlaybackState.CustomAction a : playback.getCustomActions()) {
            String name = a.getName().toString();
            if (Heart.classify(name, -1, -1) == Heart.State.OTHER) continue;
            Heart.State found = iconState(c, mc.getPackageName(), name, a.getIcon());
            info.append(name).append("  ·  ").append(a.getIcon()).append("\n");
            if (p.action != null) {
                p.state = Heart.State.UNKNOWN;
                break;
            }
            p.action = a;
            p.state = found;
        }
        p.details = info.length() == 0 ? "网易云未提供可识别的喜欢按钮" : info.toString().trim();
        p.status = !p.playing ? "播放已暂停" : p.track.isEmpty() ? "正在获取歌曲信息" :
                switch (p.state) {
                    case EMPTY -> "未喜欢，可以点红心";
                    case FULL -> "已喜欢，不会重复点击";
                    case OTHER -> "未找到喜欢按钮，请试试系统样式通知栏";
                    case UNKNOWN -> "无法确认红心状态，已停止操作";
                };
        return p;
    }

    private static String text(MediaMetadata m, String key) {
        String value = m.getString(key);
        return value == null ? "" : value.trim();
    }

    // Read the current player's resource instead of pinning IDs to a NetEase version.
    private static Heart.State iconState(Context c, String playerPackage, String name, int icon) {
        if (icon <= 0) return Heart.classify(name, -1, -1);
        try {
            Resources res = c.getPackageManager().getResourcesForApplication(playerPackage);
            Drawable drawable = res.getDrawable(icon, null);
            Bitmap bitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
            drawable.setBounds(0, 0, 48, 48);
            drawable.draw(new Canvas(bitmap));
            int center = 0;
            for (int y = 20; y < 28; y++)
                for (int x = 20; x < 28; x++) center += Color.alpha(bitmap.getPixel(x,y));
            int rim = 255;
            for (int dir : new int[]{-1, 1}) {
                int peak = 0;
                for (int i = 6; i < 24; i++)
                    peak = Math.max(peak, Color.alpha(bitmap.getPixel(24 + dir * i, 21)));
                rim = Math.min(rim, peak);
            }
            bitmap.recycle();
            return Heart.classify(name, center / 64, rim);
        } catch (PackageManager.NameNotFoundException | Resources.NotFoundException e) {
            Log.w("EarHeart", "Cannot read player icon", e);
            return Heart.classify(name, -1, -1);
        }
    }

    boolean ready() {
        return playing && !track.isEmpty() && state == Heart.State.EMPTY && action != null;
    }

    boolean sendLike() {
        if (!ready()) return false;
        controller.getTransportControls().sendCustomAction(action, null);
        return true;
    }
}
