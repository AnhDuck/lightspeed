package com.limelight.utils;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;

import androidx.annotation.RequiresApi;

import java.util.HashSet;
import java.util.Set;

/**
 * Says when a stream over the home network lost it, and when the PC can be reached again. The connection itself
 * only notices after 10 seconds without an answer, and it can't recover: its sockets belong to the Wi-Fi that is gone.
 */
@RequiresApi(Build.VERSION_CODES.LOLLIPOP)
public final class HomeNetwork {
    public interface Listener {
        void lost();

        /** On Wi-Fi again, or on mobile data if the PC can be reached from there. Follows every {@link #lost} once. */
        void reachable();
    }

    private final ConnectivityManager manager;
    private final ConnectivityManager.NetworkCallback wifiWatcher, mobileWatcher;

    /** @param away whether the PC also has an address that works from anywhere */
    public HomeNetwork(Context context, boolean away, Listener listener) {
        manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        State<Network> state = new State<>(away, listener);
        wifiWatcher = watch(state, true, NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.TRANSPORT_ETHERNET);
        mobileWatcher = watch(state, false, NetworkCapabilities.TRANSPORT_CELLULAR);
    }

    private ConnectivityManager.NetworkCallback watch(State<Network> state, boolean home, int... kinds) {
        ConnectivityManager.NetworkCallback watcher = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                state.up(network, home);
            }

            @Override
            public void onLost(Network network) {
                state.down(network, home);
            }
        };
        NetworkRequest.Builder request = new NetworkRequest.Builder();
        for (int kind : kinds) {
            request.addTransportType(kind);
        }
        manager.registerNetworkCallback(request.build(), watcher);
        return watcher;
    }

    public void stopWatching() {
        manager.unregisterNetworkCallback(wifiWatcher);
        manager.unregisterNetworkCallback(mobileWatcher);
    }

    static final class State<N> {
        private final Set<N> home = new HashSet<>(), mobile = new HashSet<>();
        private final boolean away;
        private final Listener listener;
        private boolean lost;

        State(boolean away, Listener listener) {
            this.away = away;
            this.listener = listener;
        }

        synchronized void up(N network, boolean isHome) {
            (isHome ? home : mobile).add(network);
            tell();
        }

        synchronized void down(N network, boolean isHome) {
            if (!(isHome ? home : mobile).remove(network)) {
                return;
            }
            if (isHome && home.isEmpty() && !lost) {
                lost = true;
                listener.lost();
            }
            tell();
        }

        private void tell() {
            if (lost && (!home.isEmpty() || away && !mobile.isEmpty())) {
                lost = false;
                listener.reachable();
            }
        }
    }
}
