package com.limelight.utils;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;

/** The sync itself, on a documents provider over a real folder. */
@RunWith(RobolectricTestRunner.class)
public class SteamLibrarySyncTest {
    private static final String AUTHORITY = "test.documents";
    private static File root;
    private static boolean refuseCreates;

    @Rule public final TemporaryFolder temporary = new TemporaryFolder();
    private Context context;

    /** What DocumentsContract asks of a DocumentsProvider (Robolectric can't query a real one). */
    public static final class Provider extends ContentProvider {
        private static File file(Uri document) {
            return new File(root, DocumentsContract.getDocumentId(document));
        }

        @Override public boolean onCreate() {
            return true;
        }

        @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
            MatrixCursor cursor = new MatrixCursor(new String[] {Document.COLUMN_DOCUMENT_ID,
                    Document.COLUMN_DISPLAY_NAME});
            for (String name : root.list()) {
                cursor.addRow(new Object[] {name, name});
            }
            return cursor;
        }

        @Override public Bundle call(String method, String arg, Bundle extras) {
            Uri uri = extras.getParcelable("uri");
            Bundle result = new Bundle();
            if (method.equals("android:deleteDocument")) {
                assertTrue(file(uri).delete());
            } else if (method.equals("android:createDocument") && !refuseCreates) {
                String name = extras.getString(Document.COLUMN_DISPLAY_NAME);
                try {
                    assertTrue(new File(root, name).createNewFile());
                } catch (IOException e) {
                    throw new AssertionError(e);
                }
                result.putParcelable("uri", DocumentsContract.buildDocumentUriUsingTree(uri, name));
            }
            return result;
        }

        @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.parseMode(mode));
        }

        @Override public String getType(Uri uri) {
            return null;
        }

        @Override public Uri insert(Uri uri, ContentValues values) {
            return null;
        }

        @Override public int delete(Uri uri, String selection, String[] args) {
            return 0;
        }

        @Override public int update(Uri uri, ContentValues values, String selection, String[] args) {
            return 0;
        }
    }

    @Before
    public void setUp() throws IOException {
        context = ApplicationProvider.getApplicationContext();
        refuseCreates = false;
        Robolectric.setupContentProvider(Provider.class, AUTHORITY);
        pick(temporary.newFolder());
    }

    private void pick(File folder) {
        root = folder;
        Uri tree = DocumentsContract.buildTreeDocumentUri(AUTHORITY, folder.getName());
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString(SteamLibrarySync.FOLDER_PREF, tree.toString()).commit();
    }

    private void sync(String... titles) {
        sync("S", titles);
    }

    /** {@code firstUuid}: of the list's entry that is no game. */
    private void sync(String firstUuid, String[] titles) {
        StringBuilder list = new StringBuilder("<root status_code=\"200\"><App><AppTitle>Steam</AppTitle>"
                + "<UUID>" + firstUuid + "</UUID><IDX>0</IDX><ID>1</ID></App>");
        for (String title : titles) {
            list.append("<App><AppTitle>").append(title).append("</AppTitle><UUID>U-").append(title)
                    .append("</UUID><IDX>1</IDX><ID>2</ID><SteamAppId>620</SteamAppId></App>");
        }
        SteamLibrarySync.sync(context, "HOST", "host", list + "</root>", false);
    }

    private static void assertFolder(String... names) {
        String[] files = root.list();
        Arrays.sort(files);
        assertArrayEquals(names, files);
    }

    @Test
    public void shortListsKeepTheFilesAndALostGameGoesOnTheSecond() {
        sync("Hades", "Portal 2");
        assertFolder("Hades.art", "Portal 2.art");
        sync();
        sync();
        assertFolder("Hades.art", "Portal 2.art");
        sync("Hades");
        assertFolder("Hades.art", "Portal 2.art");
        sync("Hades");
        assertFolder("Hades.art");
    }

    @Test
    public void aListOfTheRunningGameOnlyDeletesNothing() {
        sync("Hades", "Portal 2");
        String[] running = {"Hades", "Celeste"};
        for (int i = 0; i < 3; i++) {
            sync("e16cbe1b-295d-4632-9a76-ec4180c857d3", running);
        }
        assertFolder("Celeste.art", "Hades.art", "Portal 2.art");
        sync("Hades", "Celeste");
        assertFolder("Celeste.art", "Hades.art", "Portal 2.art");
        sync("Hades", "Celeste");
        assertFolder("Celeste.art", "Hades.art");
    }

    @Test
    public void aRefusedCreateIsRetriedByTheSameList() {
        refuseCreates = true;
        sync("Hades");
        assertFolder();
        refuseCreates = false;
        sync("Hades");
        assertFolder("Hades.art");
    }

    @Test
    public void unchangedFilesAreNotRewritten() throws IOException {
        sync("Hades");
        File hades = new File(root, "Hades.art");
        assertTrue(hades.setLastModified(1_000_000_000_000L));
        sync("Hades", "Portal 2");
        assertFolder("Hades.art", "Portal 2.art");
        assertEquals(1_000_000_000_000L, hades.lastModified());
    }

    @Test
    public void filesOfAnotherFolderSayNothingAboutThisOnes() throws IOException {
        sync("Hades", "Portal 2");
        pick(temporary.newFolder());
        byte[] mine = "[app_name] mine\n".getBytes(StandardCharsets.UTF_8);
        Files.write(new File(root, "Portal 2.art").toPath(), mine);
        sync("Hades");
        sync("Hades");
        assertFolder("Hades.art", "Portal 2.art");
        assertArrayEquals(mine, Files.readAllBytes(new File(root, "Portal 2.art").toPath()));
    }
}
