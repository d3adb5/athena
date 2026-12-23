package com.limelight.utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What one sync of the Steam library folder does. A host's list can come back short (its library unreadable for a
 * moment): no list without Steam games deletes anything, and a file goes only once two syncs in a row lacked it.
 */
final class SteamLibraryPlan {
    /** What the export remembers of one host between syncs. */
    static final class State {
        static final State NONE = new State(null, Collections.emptySet(), Collections.emptySet());

        /** Of the last list carried out in full, or null: the same list then has work left. */
        final String signature;
        /** Files this export made: the only ones it may delete. */
        final Set<String> files;
        /** Those of {@link #files} the last sync's list lacked. */
        final Set<String> missing;

        State(String signature, Set<String> files, Set<String> missing) {
            this.signature = signature;
            this.files = files;
            this.missing = missing;
        }
    }

    /** File name -> contents; a name the folder lacks is to be created. */
    final Map<String, String> writes = new LinkedHashMap<>();
    final List<String> deletes = new ArrayList<>();

    private final State previous;
    private final String signature;
    private final boolean noGames;
    private final Set<String> kept = new LinkedHashSet<>();
    private final Set<String> missing = new LinkedHashSet<>();
    /** A file the list lacks was kept unjudged: the same list, fetched anew, has to be looked at. */
    private boolean unjudged;

    /**
     * @param files    the new list's files (SteamLibraryExport.files)
     * @param existing every file in the folder -> its contents; null where unread (only {@code files}' and
     *                 the previous files' matter)
     * @param cached   the list is an old one read again: no evidence that a game is gone
     */
    SteamLibraryPlan(State previous, String signature, Map<String, String> files, Map<String, String> existing,
                     boolean cached) {
        this.previous = previous;
        this.signature = signature;
        this.noGames = files.isEmpty();
        if (noGames) {
            return;
        }

        Set<String> listed = new HashSet<>();
        for (Map.Entry<String, String> file : files.entrySet()) {
            String name = nameIn(existing.keySet(), file.getKey());
            if (name == null) {
                writes.put(file.getKey(), file.getValue());
                continue;
            }
            listed.add(name);
            String contents = existing.get(name);
            if (file.getValue().equals(contents)) {
                kept.add(name);
            } else if (isOurs(name, contents)) {
                writes.put(name, file.getValue());
            }
            // Else the user's own file under a game's name: left alone.
        }
        for (String old : previous.files) {
            if (!existing.containsKey(old) || listed.contains(old) || !isOurs(old, existing.get(old))) {
                continue;
            }
            if (cached) {
                unjudged = true;
                kept.add(old);
                if (previous.missing.contains(old)) {
                    missing.add(old);
                }
            } else if (previous.missing.contains(old)) {
                deletes.add(old);
            } else {
                kept.add(old);
                missing.add(old);
            }
        }
    }

    /** By its contents: the user may have put a file of their own where one of ours was. */
    private boolean isOurs(String name, String contents) {
        return contents != null ? SteamLibraryExport.isExported(contents) : previous.files.contains(name);
    }

    /** The state to remember, {@code failed} being the writes and deletes that didn't work. */
    State next(Set<String> failed) {
        if (noGames) {
            return new State(previous.signature, previous.files, Collections.emptySet());
        }
        Set<String> made = new HashSet<>(kept);
        Set<String> gone = new HashSet<>(missing);
        for (String name : writes.keySet()) {
            if (!failed.contains(name) || previous.files.contains(name)) {
                made.add(name);
            }
        }
        for (String name : deletes) {
            if (failed.contains(name)) {
                made.add(name);
                gone.add(name);
            }
        }
        return new State(failed.isEmpty() && gone.isEmpty() && !unjudged ? signature : null, made, gone);
    }

    /** The folder's name for {@code name}: Android's shared storage ignores case, so a retitled game keeps its file. */
    static String nameIn(Set<String> existing, String name) {
        if (existing.contains(name)) {
            return name;
        }
        for (String other : existing) {
            if (other.equalsIgnoreCase(name)) {
                return other;
            }
        }
        return null;
    }
}
