package com.limelight.stream;

import static org.junit.Assert.assertEquals;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.net.wifi.WifiManager;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = android.app.Application.class)
public class WifiLocksTest {
    private final Context context = ApplicationProvider.getApplicationContext();

    private int held() {
        return shadowOf((WifiManager) context.getSystemService(Context.WIFI_SERVICE)).getActiveLockCount();
    }

    @Test
    public void bothLocksAreTakenReleasedAndTakenAgain() {
        WifiLocks locks = new WifiLocks(context);
        locks.release(); // never taken
        assertEquals(0, held());
        locks.acquire();
        assertEquals(2, held());
        locks.release();
        locks.release(); // paused, then suspended
        assertEquals(0, held());
        locks.acquire();
        locks.acquire();
        assertEquals(2, held());
        locks.release();
        assertEquals(0, held());
    }
}
