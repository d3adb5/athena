package com.limelight.utils;

import com.limelight.nvstream.http.NvApp;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The .art launcher files of a host's Steam library games (Ares sends SteamAppId on those apps).
 * Launchers open them with ShortcutTrampoline; [steamappid] lets them fetch Steam's artwork.
 */
public final class SteamLibraryExport {
    public static final String EXTENSION = ".art";
    private static final String HEADER = "# Athena: a Steam game through Ares\n";

    /** Ares' "terminate" entry: listed only while it hides every app but the running one (its input-only mode). */
    private static final String TERMINATE_UUID = "E16CBE1B-295D-4632-9A76-EC4180C857D3";

    private SteamLibraryExport() {}

    /** Whether the host held apps back from this list: the games it lacks may still be installed. */
    static boolean isPartial(List<NvApp> apps) {
        for (NvApp app : apps) {
            if (TERMINATE_UUID.equalsIgnoreCase(app.getAppUUID())) {
                return true;
            }
        }
        return false;
    }

    /** File name -> contents, one per Steam library game, in the app list's order. */
    public static Map<String, String> files(String hostUuid, String hostName, List<NvApp> apps) {
        Map<String, String> files = new LinkedHashMap<>();
        Set<String> lowerNames = new HashSet<>();
        for (NvApp app : apps) {
            if (!app.isSteamLibraryGame() || app.getAppUUID() == null || app.getAppUUID().isEmpty()) {
                continue;
            }
            String base = fileBase(app.getAppName());
            String name = base + EXTENSION;
            if (base.isEmpty() || !lowerNames.add(name.toLowerCase(Locale.ROOT))) {
                name = (base.isEmpty() ? "Steam" : base) + " (" + app.getSteamAppId() + ")" + EXTENSION;
                lowerNames.add(name.toLowerCase(Locale.ROOT));
            }
            files.put(name, contents(hostUuid, hostName, app));
        }
        return files;
    }

    /** Whether this export made a file of these contents (empty: its write was cut short). */
    static boolean isExported(String contents) {
        return contents != null && (contents.isEmpty() || contents.startsWith(HEADER));
    }

    /** The file the folder holds for the app {@code appUuid}, or null (not a Steam library game). */
    public static String fileFor(String hostUuid, String hostName, List<NvApp> apps, String appUuid) {
        if (appUuid == null || appUuid.isEmpty()) {
            return null;
        }
        String line = "[app_uuid] " + appUuid + "\n";
        for (Map.Entry<String, String> file : files(hostUuid, hostName, apps).entrySet()) {
            if (file.getValue().contains(line)) {
                return file.getKey();
            }
        }
        return null;
    }

    /**
     * [steamappid] first: launchers match the first app id line, and no [app_id] (Ares' id) at all. None for a non-Steam
     * game: its shortcut id would fetch some other app's artwork, so launchers scrape it by name.
     */
    static String contents(String hostUuid, String hostName, NvApp app) {
        return HEADER +
                (app.isSteamShortcut() ? "" : "[steamappid] " + app.getSteamAppId() + "\n") +
                "[host_uuid] " + hostUuid + "\n" +
                "[host_name] " + oneLine(hostName) + "\n" +
                "[app_uuid] " + app.getAppUUID() + "\n" +
                "[app_name] " + oneLine(app.getAppName()) + "\n";
    }

    /** A file name launchers show as the title: characters storage refuses dropped, trimmed. */
    static String fileBase(String title) {
        String name = oneLine(title).replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "").replaceAll("\\s+", " ").trim();
        while (name.endsWith(".")) {
            name = name.substring(0, name.length() - 1).trim();
        }
        return name.length() > 120 ? name.substring(0, 120).trim() : name;
    }

    private static String oneLine(String text) {
        return text == null ? "" : text.replace('\n', ' ').replace('\r', ' ').trim();
    }
}
