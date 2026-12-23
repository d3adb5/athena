package com.limelight.stream;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Build;

/** The stream's Wi-Fi locks (no power save): held while it plays, let go while suspended or paused by the host. */
public final class WifiLocks {
    private final WifiManager manager;
    private WifiManager.WifiLock highPerf;
    private WifiManager.WifiLock lowLatency;

    public WifiLocks(Context context) {
        manager = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
    }

    /** Takes both, or again after a release; nothing for those already held. */
    public void acquire() {
        try {
            if (highPerf == null) {
                highPerf = manager.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Moonlight High Perf Lock");
                highPerf.setReferenceCounted(false);
            }
            if (!highPerf.isHeld()) {
                highPerf.acquire();
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                if (lowLatency == null) {
                    lowLatency = manager.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY,
                            "Moonlight Low Latency Lock");
                    lowLatency.setReferenceCounted(false);
                }
                if (!lowLatency.isHeld()) {
                    lowLatency.acquire();
                }
            }
        } catch (SecurityException e) {
            // Some Samsung Galaxy S10+/S10e devices throw a SecurityException from
            // WifiLock.acquire() even though we have android.permission.WAKE_LOCK in our manifest.
            e.printStackTrace();
        }
    }

    public void release() {
        release(lowLatency);
        release(highPerf);
    }

    private static void release(WifiManager.WifiLock lock) {
        if (lock != null && lock.isHeld()) {
            lock.release();
        }
    }
}
