package com.limelight.computers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/** The host list of an older version still moves over, once; without one there is nothing to open. */
@RunWith(RobolectricTestRunner.class)
public class LegacyMigrationTest {
    private final Context context = ApplicationProvider.getApplicationContext();

    @Test
    public void anOldListMovesOverOnce() {
        try (SQLiteDatabase old = context.openOrCreateDatabase("computers3.db", 0, null)) {
            old.execSQL("CREATE TABLE Computers(UUID TEXT PRIMARY KEY, ComputerName TEXT NOT NULL,"
                    + " Addresses TEXT NOT NULL, MacAddress TEXT, ServerCert TEXT)");
            old.execSQL("INSERT INTO Computers VALUES('pc', 'Host', '192.0.2.1;;;', NULL, NULL)");
        }
        for (int start = 0; start < 2; start++) {
            ComputerDatabaseManager manager = new ComputerDatabaseManager(context);
            assertEquals("Host", manager.getComputerByUUID("pc").name);
            manager.close();
            assertFalse(context.getDatabasePath("computers3.db").exists());
        }
    }

    @Test
    public void withoutOldListsThereIsNothingToMove() {
        assertTrue(LegacyDatabaseReader.migrateAllComputers(context).isEmpty());
        assertTrue(LegacyDatabaseReader2.migrateAllComputers(context).isEmpty());
        assertTrue(LegacyDatabaseReader3.migrateAllComputers(context).isEmpty());
    }
}
