package com.limelight.ui;

import android.content.ContentProviderClient;
import android.content.Context;
import android.os.Bundle;
import android.os.RemoteException;

import java.util.Locale;

/**
 * Retroid Tools' notice style (its NOTICE_STYLE.md, version 1): in-stream notices drawn as its pills. Read leniently:
 * unknown keys ignored, bad values keep the default; no Retroid Tools, a failed call or enabled = false: null (Toasts
 * as before).
 */
public final class NoticeStyle {
    private static final String AUTHORITY = "local.retroid.tools.notice";
    private static final int MAX_CHARS = 16 * 1024;

    public int background = 0xFF2B2930;
    /** Percent, at most 92. */
    public int backgroundOpacity = 92;
    public int text = 0xFFE6E1E5;
    public int cornerDp = 16;
    public boolean pill = true;
    /** 14 or 15. */
    public int textSp = 15;
    public int paddingHDp = 16;
    public int paddingVDp = 8;
    public int elevationDp = 6;

    /**
     * Retroid Tools' current style (its notice provider: call "notice_style" returns the file's text), or null: not
     * installed, refused, unreadable or off. Blocking: not on the main thread.
     */
    public static NoticeStyle fetch(Context context) {
        ContentProviderClient client;
        try {
            client = context.getContentResolver().acquireUnstableContentProviderClient(AUTHORITY);
        } catch (RuntimeException e) {
            return null;
        }
        if (client == null) {
            return null;
        }
        try {
            Bundle reply = client.call("notice_style", null, null);
            String style = reply == null ? null : reply.getString("style");
            return style == null || style.length() > MAX_CHARS ? null : parse(style);
        } catch (RemoteException | RuntimeException e) {
            return null;
        } finally {
            client.close();
        }
    }

    /** The style, or null unless it says enabled = true. */
    public static NoticeStyle parse(String content) {
        NoticeStyle s = new NoticeStyle();
        boolean enabled = false;
        for (String raw : content.split("\n")) {
            String line = raw.trim();
            int eq = line.indexOf('=');
            if (line.isEmpty() || line.startsWith("#") || eq <= 0) {
                continue;
            }
            String key = line.substring(0, eq).trim().toLowerCase(Locale.ROOT);
            String value = line.substring(eq + 1).trim();
            if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                value = value.substring(1, value.length() - 1).trim();
            }
            try {
                switch (key) {
                    case "enabled": enabled = bool(value, enabled); break;
                    case "background": s.background = color(value); break;
                    case "background_opacity": s.backgroundOpacity = clamp(Integer.parseInt(value), 0, 92); break;
                    case "text": s.text = color(value); break;
                    case "corner_dp": s.cornerDp = clamp(Integer.parseInt(value), 0, 64); break;
                    case "pill": s.pill = bool(value, s.pill); break;
                    case "text_sp": s.textSp = clamp(Integer.parseInt(value), 14, 15); break;
                    case "padding_h_dp": s.paddingHDp = clamp(Integer.parseInt(value), 0, 48); break;
                    case "padding_v_dp": s.paddingVDp = clamp(Integer.parseInt(value), 0, 32); break;
                    case "elevation_dp": s.elevationDp = clamp(Integer.parseInt(value), 0, 24); break;
                    default: break; // version, text_secondary, accent, and later keys
                }
            } catch (IllegalArgumentException e) {
                // keeps the default
            }
        }
        return enabled ? s : null;
    }

    /** The pill's color with its opacity. */
    public int backgroundArgb() {
        return (Math.round(backgroundOpacity * 255 / 100f) << 24) | (background & 0xFFFFFF);
    }

    private static int color(String value) {
        if (!value.matches("#[0-9A-Fa-f]{6}")) {
            throw new IllegalArgumentException(value);
        }
        return 0xFF000000 | Integer.parseInt(value.substring(1), 16);
    }

    private static boolean bool(String value, boolean fallback) {
        String v = value.toLowerCase(Locale.ROOT);
        if (v.equals("true") || v.equals("1") || v.equals("on")) {
            return true;
        }
        if (v.equals("false") || v.equals("0") || v.equals("off")) {
            return false;
        }
        return fallback;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
