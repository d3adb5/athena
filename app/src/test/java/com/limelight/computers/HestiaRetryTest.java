package com.limelight.computers;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.limelight.hestia.HestiaHostStatus;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.IOException;

@RunWith(RobolectricTestRunner.class)
public class HestiaRetryTest {
    private static HestiaHostStatus unreachable() {
        return HestiaHostStatus.probe(path -> {
            throw new IOException("reset");
        }, true);
    }

    @Test
    public void aNewFailureIsTriedAgainFirst() {
        HestiaHostStatus failed = unreachable();
        assertTrue(failed.hasCode(HestiaHostStatus.Code.API_UNREACHABLE));
        assertTrue(ComputerManagerService.newFailure(failed, null, HestiaHostStatus.Code.API_UNREACHABLE));
        assertTrue(ComputerManagerService.newFailure(failed, HestiaHostStatus.legacy(),
                HestiaHostStatus.Code.API_UNREACHABLE));
        // Already shown: published as it is
        assertFalse(ComputerManagerService.newFailure(failed, failed, HestiaHostStatus.Code.API_UNREACHABLE));
        assertFalse(ComputerManagerService.newFailure(HestiaHostStatus.legacy(), null,
                HestiaHostStatus.Code.API_UNREACHABLE, HestiaHostStatus.Code.DIAGNOSTICS_UNAVAILABLE));
    }
}
