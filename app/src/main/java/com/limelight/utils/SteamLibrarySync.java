package com.limelight.utils;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import androidx.preference.PreferenceManager;

import com.limelight.LimeLog;
import com.limelight.binding.PlatformBinding;
import com.limelight.computers.ComputerDatabaseManager;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Keeps one .art file per Steam library game of each host in the folder the user picked
 * (e.g. ROMs/moonlight for a frontend), refreshed whenever an app list arrives.
 */
public final class SteamLibrarySync {
    public static final String FOLDER_PREF = "steam_library_folder";
    private static final String STATE = "steam_library_export";
    private static final ScheduledExecutorService EXECUTOR = Executors.newSingleThreadScheduledExecutor();
    /** After a stream: Ares parks its session as the client leaves, then reloads its library (at most every 10 s). */
    private static final long[] AFTER_STREAM_S = {3, 15};

    private SteamLibrarySync() {}

    public static Uri folder(Context context) {
        String uri = PreferenceManager.getDefaultSharedPreferences(context).getString(FOLDER_PREF, "");
        return uri.isEmpty() ? null : Uri.parse(uri);
    }

    /** After an app list arrived from a host; nothing without a folder. */
    public static void syncAsync(Context context, ComputerDetails computer, String rawAppList) {
        final Context app = context.getApplicationContext();
        if (folder(app) == null || computer.uuid == null) {
            return;
        }
        final String uuid = computer.uuid, name = computer.name;
        EXECUTOR.execute(() -> sync(app, uuid, name, rawAppList, false));
    }

    /**
     * As a stream starts, from any launch path (a frontend's shortcut never opens the app grid): the host's current
     * app list, so games installed or uninstalled since show up. Ares rescans its library on this request.
     */
    public static void refreshAsync(Context context, ComputerDetails computer, String uniqueId) {
        final Context app = context.getApplicationContext();
        if (folder(app) == null || computer.uuid == null) {
            return;
        }
        final String uuid = computer.uuid, name = computer.name;
        final NvHTTP http;
        try {
            http = new NvHTTP(ServerHelper.getCurrentAddressFromComputer(computer), computer.httpsPort, uniqueId,
                    computer.serverCert, PlatformBinding.getCryptoProvider(app));
        } catch (Exception e) {
            LimeLog.warning("Steam library: no address for " + name + ": " + e);
            return;
        }
        EXECUTOR.execute(() -> fetch(app, uuid, name, http));
    }

    /** As a stream ends (disconnect or quit): games installed during it show up without another launch. */
    public static void refreshAfterStream(Context context, String uuid, String name, NvHTTP http) {
        final Context app = context.getApplicationContext();
        if (folder(app) == null || uuid == null || http == null) {
            return;
        }
        for (long delay : AFTER_STREAM_S) {
            EXECUTOR.schedule(() -> fetch(app, uuid, name, http), delay, TimeUnit.SECONDS);
        }
    }

    private static void fetch(Context app, String uuid, String name, NvHTTP http) {
        try {
            sync(app, uuid, name, http.getAppListRaw(), false);
        } catch (Exception e) {
            LimeLog.warning("Steam library: app list from " + name + " failed: " + e);
        }
    }

    /** Every paired host, from its cached app list (a newly picked folder). */
    public static void syncAllAsync(Context context) {
        final Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            ComputerDatabaseManager db = new ComputerDatabaseManager(app);
            try {
                for (ComputerDetails computer : db.getAllComputers()) {
                    try {
                        String raw = CacheHelper.readInputStreamToString(
                                CacheHelper.openCacheFileForInput(app.getCacheDir(), "applist", computer.uuid));
                        sync(app, computer.uuid, computer.name, raw, true);
                    } catch (Exception e) {
                        LimeLog.info("Steam library: no app list cached for " + computer.name);
                    }
                }
            } finally {
                db.close();
            }
        });
    }

    /** {@code cached}: the last list again, for a folder just picked. */
    static void sync(Context context, String hostUuid, String hostName, String rawAppList, boolean cached) {
        Uri tree = folder(context);
        if (tree == null) {
            return;
        }
        Map<String, String> files;
        boolean partial;
        try {
            List<NvApp> apps = NvHTTP.getAppListByReader(new StringReader(rawAppList));
            files = SteamLibraryExport.files(hostUuid, hostName, apps);
            partial = SteamLibraryExport.isPartial(apps);
        } catch (Exception e) {
            LimeLog.warning("Steam library: unreadable app list: " + e);
            return;
        }

        SharedPreferences prefs = context.getSharedPreferences(STATE, Context.MODE_PRIVATE);
        SteamLibraryPlan.State state = load(prefs, hostUuid, tree);
        String signature = tree + "\n" + files.hashCode();
        if (!cached && signature.equals(state.signature)) {
            return;
        }
        if (files.isEmpty() && state.files.isEmpty()) {
            return;
        }

        ContentResolver resolver = context.getContentResolver();
        try {
            Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            Map<String, Uri> existing = children(resolver, tree);
            Set<String> read = new HashSet<>(files.keySet());
            read.addAll(state.files);
            SteamLibraryPlan plan = new SteamLibraryPlan(state, signature, files,
                    contents(resolver, existing, read), cached || partial);
            Set<String> failed = new HashSet<>();
            int created = 0;
            for (Map.Entry<String, String> file : plan.writes.entrySet()) {
                Uri document = existing.get(file.getKey());
                if (!write(resolver, parent, document, file.getKey(), file.getValue())) {
                    failed.add(file.getKey());
                } else if (document == null) {
                    created++;
                }
            }
            for (String name : plan.deletes) {
                if (!delete(resolver, existing.get(name))) {
                    failed.add(name);
                }
            }
            SteamLibraryPlan.State next = plan.next(failed);
            save(prefs, hostUuid, tree, next);
            LimeLog.info("Steam library: " + files.size() + " games on " + hostName + ", " + plan.writes.size()
                    + " files to write (" + created + " created), " + plan.deletes.size() + " to delete, "
                    + failed.size() + " failed, " + next.missing.size() + " missing from the list");
            if (created > 0) {
                notifyCocoon(context, tree);
            }
        } catch (Exception e) {
            LimeLog.warning("Steam library: export to " + tree + " failed: " + e);
        }
    }

    /** The host's state in {@code tree}: files made in another folder say nothing about this one's. */
    private static SteamLibraryPlan.State load(SharedPreferences prefs, String hostUuid, Uri tree) {
        String signature = prefs.getString("sig:" + hostUuid, null);
        if (signature == null || !signature.startsWith(tree + "\n")) {
            return SteamLibraryPlan.State.NONE;
        }
        return new SteamLibraryPlan.State(signature,
                new HashSet<>(prefs.getStringSet("files:" + hostUuid, new HashSet<>())),
                new HashSet<>(prefs.getStringSet("missing:" + hostUuid, new HashSet<>())));
    }

    private static void save(SharedPreferences prefs, String hostUuid, Uri tree, SteamLibraryPlan.State state) {
        prefs.edit()
                // The folder alone while work is left: no list's signature equals it
                .putString("sig:" + hostUuid, state.signature != null ? state.signature : tree + "\n")
                .putStringSet("files:" + hostUuid, new HashSet<>(state.files))
                .putStringSet("missing:" + hostUuid, new HashSet<>(state.missing))
                .apply();
    }

    /** Every file of the folder, with the contents of those in {@code names}. */
    private static Map<String, String> contents(ContentResolver resolver, Map<String, Uri> existing,
                                                Set<String> names) {
        Map<String, String> contents = new HashMap<>();
        for (String name : existing.keySet()) {
            contents.put(name, null);
        }
        for (String name : names) {
            String found = SteamLibraryPlan.nameIn(existing.keySet(), name);
            if (found == null) {
                continue;
            }
            try (InputStream in = resolver.openInputStream(existing.get(found))) {
                contents.put(found, CacheHelper.readInputStreamToString(in));
            } catch (Exception e) {
                LimeLog.warning("Steam library: can't read " + found + ": " + e);
            }
        }
        return contents;
    }

    /** Into {@code document}, or a new one if null; one it can't fill is removed again. */
    private static boolean write(ContentResolver resolver, Uri parent, Uri document, String name, String contents) {
        Uri target = document;
        try {
            if (target == null) {
                target = DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name);
            }
            if (target == null) {
                return false;
            }
            try (OutputStream out = resolver.openOutputStream(target, "wt")) {
                out.write(contents.getBytes(StandardCharsets.UTF_8));
            }
            return true;
        } catch (Exception e) {
            LimeLog.warning("Steam library: can't write " + name + ": " + e);
            if (document == null && target != null) {
                delete(resolver, target);
            }
            return false;
        }
    }

    private static boolean delete(ContentResolver resolver, Uri document) {
        try {
            return DocumentsContract.deleteDocument(resolver, document);
        } catch (Exception e) {
            LimeLog.warning("Steam library: can't delete " + document + ": " + e);
            return false;
        }
    }

    /** New games for the frontend: an explicit broadcast, ignored unless the patched Cocoon is installed. */
    private static void notifyCocoon(Context context, Uri tree) {
        for (String cocoon : Cocoon.PACKAGES) {
            context.sendBroadcast(new Intent(Cocoon.LIBRARY_CHANGED)
                    .setPackage(cocoon)
                    .putExtra("folder", tree.toString())
                    .putExtra("source", "Athena"));
        }
    }

    private static Map<String, Uri> children(ContentResolver resolver, Uri tree) throws IOException {
        Map<String, Uri> children = new HashMap<>();
        Uri listing = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        try (Cursor cursor = resolver.query(listing, new String[] {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            if (cursor == null) {
                throw new IOException("folder can't be listed");
            }
            while (cursor.moveToNext()) {
                children.put(cursor.getString(1), DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0)));
            }
        }
        return children;
    }
}
