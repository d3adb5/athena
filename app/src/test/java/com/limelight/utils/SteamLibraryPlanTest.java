package com.limelight.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.StringReader;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Syncs against a folder held in a map. */
@RunWith(RobolectricTestRunner.class)
public class SteamLibraryPlanTest {
    private static final Set<String> NONE = Collections.emptySet();

    private final Map<String, String> folder = new LinkedHashMap<>();
    private SteamLibraryPlan.State state = SteamLibraryPlan.State.NONE;

    private static String app(String title, String steamAppId) {
        return "<App><AppTitle>" + title + "</AppTitle><UUID>UUID-" + title + "</UUID><IDX>1</IDX><ID>7</ID>"
                + (steamAppId == null ? "" : "<SteamAppId>" + steamAppId + "</SteamAppId>") + "</App>";
    }

    private static Map<String, String> files(String... apps) throws Exception {
        List<NvApp> list = NvHTTP.getAppListByReader(new StringReader(
                "<root status_code=\"200\">" + String.join("", apps) + "</root>"));
        return SteamLibraryExport.files("HOST", "host", list);
    }

    private SteamLibraryPlan sync(Map<String, String> files, Set<String> failed, boolean cached) {
        SteamLibraryPlan plan = new SteamLibraryPlan(state, "sig " + files.hashCode(), files, folder, cached);
        for (Map.Entry<String, String> write : plan.writes.entrySet()) {
            if (!failed.contains(write.getKey())) {
                folder.put(write.getKey(), write.getValue());
            }
        }
        for (String name : plan.deletes) {
            if (!failed.contains(name)) {
                folder.remove(name);
            }
        }
        state = plan.next(failed);
        return plan;
    }

    private SteamLibraryPlan sync(Map<String, String> files) {
        return sync(files, NONE, false);
    }

    private static final String PORTAL = app("Portal 2", "620"), HADES = app("Hades", "1145360");

    private static Set<String> names(String... names) {
        return new HashSet<>(Arrays.asList(names));
    }

    private void assertNothingLost(Map<String, String> shortList) {
        assertTrue(shortList.isEmpty());
        for (int i = 0; i < 4; i++) {
            SteamLibraryPlan plan = sync(shortList);
            assertTrue(plan.deletes.isEmpty() && plan.writes.isEmpty());
        }
        assertEquals(names("Portal 2.art", "Hades.art"), folder.keySet());
        assertEquals(folder.keySet(), state.files);
    }

    @Test
    public void anEmptyListDeletesNothing() throws Exception {
        sync(files(PORTAL, HADES));
        assertNothingLost(files());
    }

    @Test
    public void aListWithoutSteamGamesDeletesNothing() throws Exception {
        sync(files(PORTAL, HADES));
        assertNothingLost(files(app("Steam", null), app("Desktop", null)));
    }

    @Test
    public void aPermissionDeniedListDeletesNothing() throws Exception {
        sync(files(PORTAL, HADES));
        assertNothingLost(files(app("Permission Denied", null)));
    }

    @Test
    public void aGameMissingOnceIsKept() throws Exception {
        sync(files(PORTAL, HADES));
        assertTrue(sync(files(PORTAL)).deletes.isEmpty());
        assertTrue(folder.containsKey("Hades.art"));
        assertNull("the same list must be looked at again", state.signature);

        sync(files(PORTAL, HADES));
        assertTrue(state.missing.isEmpty());
        assertNotNull(state.signature);
        assertTrue("back in between: counted from the start", sync(files(PORTAL)).deletes.isEmpty());
    }

    @Test
    public void aGameMissingTwiceIsDeleted() throws Exception {
        sync(files(PORTAL, HADES));
        sync(files(PORTAL));
        assertEquals(Collections.singletonList("Hades.art"), sync(files(PORTAL)).deletes);
        assertEquals(names("Portal 2.art"), folder.keySet());
        assertEquals(names("Portal 2.art"), state.files);
        assertNotNull(state.signature);
    }

    @Test
    public void aListWithoutGamesInBetweenStartsTheCountAgain() throws Exception {
        sync(files(PORTAL, HADES));
        sync(files(PORTAL));
        sync(files());
        assertTrue(sync(files(PORTAL)).deletes.isEmpty());
        assertEquals(1, sync(files(PORTAL)).deletes.size());
    }

    @Test
    public void aCachedListIsNoEvidence() throws Exception {
        sync(files(PORTAL, HADES));
        sync(files(PORTAL));
        for (int i = 0; i < 3; i++) {
            assertTrue(sync(files(PORTAL), NONE, true).deletes.isEmpty());
        }
        assertEquals(1, sync(files(PORTAL)).deletes.size());
    }

    @Test
    public void aCachedListLeavesItsLostGamesToTheNextFetch() throws Exception {
        sync(files(PORTAL, HADES));
        sync(files(PORTAL), NONE, true);
        assertNull("the same list, fetched, must still be looked at", state.signature);
        sync(files(PORTAL));
        assertEquals(1, sync(files(PORTAL)).deletes.size());
        assertNotNull(state.signature);
    }

    @Test
    public void aFailedCreateIsRetried() throws Exception {
        sync(files(PORTAL, HADES), names("Hades.art"), false);
        assertNull(state.signature);
        assertEquals(names("Portal 2.art"), state.files);

        assertEquals(names("Hades.art"), sync(files(PORTAL, HADES)).writes.keySet());
        assertEquals(folder.keySet(), state.files);
        assertNotNull(state.signature);
    }

    @Test
    public void aFailedDeleteIsRetried() throws Exception {
        sync(files(PORTAL, HADES));
        sync(files(PORTAL));
        sync(files(PORTAL), names("Hades.art"), false);
        assertNull(state.signature);
        assertEquals(Collections.singletonList("Hades.art"), sync(files(PORTAL)).deletes);
    }

    @Test
    public void onlyChangedFilesAreWritten() throws Exception {
        sync(files(PORTAL, HADES));
        assertTrue(sync(files(PORTAL, HADES)).writes.isEmpty());
        assertEquals(names("Celeste.art"), sync(files(PORTAL, HADES, app("Celeste", "504230"))).writes.keySet());
        assertEquals(names("Portal 2.art"),
                sync(files(app("Portal 2", "621"), HADES, app("Celeste", "504230"))).writes.keySet());
    }

    @Test
    public void theUsersFilesAreNeverTouched() throws Exception {
        folder.put("Mine.art", "[app_name] Mine\n");
        folder.put("Hades.art", "[app_name] my own Hades\n");
        sync(files(PORTAL, HADES));
        assertEquals("[app_name] my own Hades\n", folder.get("Hades.art"));
        assertEquals(names("Portal 2.art"), state.files);

        // One of ours replaced by the user's
        folder.put("Portal 2.art", "[app_name] my own Portal\n");
        for (int i = 0; i < 3; i++) {
            sync(files(app("Celeste", "504230")));
        }
        assertEquals(names("Mine.art", "Hades.art", "Portal 2.art", "Celeste.art"), folder.keySet());
    }

    @Test
    public void filesOfALostStateAreTakenOver() throws Exception {
        sync(files(PORTAL, HADES));
        state = SteamLibraryPlan.State.NONE;
        assertEquals(names("Hades.art"), sync(files(PORTAL, app("Hades", "2"))).writes.keySet());
        assertEquals(folder.keySet(), state.files);
    }

    @Test
    public void aTitleInOtherCaseKeepsItsFile() throws Exception {
        sync(files(app("DOOM", "379720")));
        for (int i = 0; i < 3; i++) {
            sync(files(app("Doom", "379720")));
        }
        assertEquals(names("DOOM.art"), folder.keySet());
        assertTrue(folder.get("DOOM.art").contains("[app_name] Doom\n"));
        assertNotNull(state.signature);
    }
}
