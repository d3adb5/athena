package com.limelight.suspend;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;

import com.limelight.LimeLog;

/**
 * Waits, without a time limit, for a Wi-Fi or Ethernet network with an address: the host is on the LAN, so internet
 * validation doesn't matter. Calls back once on the main thread; cancel() drops it.
 */
public final class NetworkWait {
    private final ConnectivityManager connectivity;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Runnable ready;
    private final ConnectivityManager.NetworkCallback callback = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onLinkPropertiesChanged(Network network, LinkProperties properties) {
            if (routable(properties)) {
                main.post(NetworkWait.this::fire);
            }
        }
    };

    public NetworkWait(Context context) {
        connectivity = (ConnectivityManager) context.getApplicationContext()
                .getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    /** Whether a usable network is there now (no wait needed). */
    public boolean ready() {
        for (Network network : connectivity.getAllNetworks()) {
            NetworkCapabilities caps = connectivity.getNetworkCapabilities(network);
            LinkProperties props = connectivity.getLinkProperties(network);
            if (caps != null && props != null && routable(props)
                    && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) {
                return true;
            }
        }
        return false;
    }

    // An address the host can be reached from: link-local ones come before DHCP and reach nothing
    private static boolean routable(LinkProperties properties) {
        for (LinkAddress address : properties.getLinkAddresses()) {
            if (!address.getAddress().isLinkLocalAddress() && !address.getAddress().isLoopbackAddress()) {
                return true;
            }
        }
        return false;
    }

    public void start(Runnable onReady) {
        ready = onReady;
        NetworkRequest request = new NetworkRequest.Builder()
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .build();
        connectivity.registerNetworkCallback(request, callback);
        LimeLog.info("Resume: waiting for Wi-Fi");
    }

    public void cancel() {
        if (ready != null) {
            ready = null;
            try {
                connectivity.unregisterNetworkCallback(callback);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void fire() {
        Runnable r = ready;
        if (r != null) {
            cancel();
            LimeLog.info("Resume: network ready");
            r.run();
        }
    }
}
