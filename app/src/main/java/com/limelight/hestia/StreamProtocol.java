package com.limelight.hestia;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The version of the stream protocol between Athena and Ares: Ares' additions to GameStream and the Hestia API as one
 * MAJOR.MINOR.PATCH, apart from the apps' own versions.
 *
 * MAJOR: a change an older peer cannot ignore. MINOR: an addition an older peer ignores. PATCH: no change on the wire.
 * It gates no addition: each keeps its own capability, attribute or parameter. The minors' history and the rule for a
 * new one: retroid-client's docs/CONTRACTS.md. Ares keeps the same number in src/ares_protocol.h.
 */
public final class StreamProtocol {
    public static final String VERSION = "1.6.0";
    /** What a host that announces no version speaks: every Ares and Hermes from before it was announced. */
    static final String UNANNOUNCED = "1.0.0";

    public enum Match { COMPATIBLE, UPDATE_HOST, UPDATE_CLIENT }

    private static final Pattern FORM = Pattern.compile("([0-9]{1,9})\\.[0-9]{1,9}\\.[0-9]{1,9}");

    private StreamProtocol() {}

    /** The version a host's announcement stands for; a missing or malformed one is {@link #UNANNOUNCED}. */
    static String announced(String version) {
        return version != null && FORM.matcher(version).matches() ? version : UNANNOUNCED;
    }

    static Match match(String client, String host) {
        int ours = major(client);
        int theirs = major(host);
        if (ours == theirs) {
            return Match.COMPATIBLE;
        }
        return ours > theirs ? Match.UPDATE_HOST : Match.UPDATE_CLIENT;
    }

    private static int major(String version) {
        Matcher matcher = FORM.matcher(announced(version));
        matcher.matches();
        return Integer.parseInt(matcher.group(1));
    }
}
