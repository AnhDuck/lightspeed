package com.limelight.utils;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.util.Log;

import com.limelight.Game;
import com.limelight.LimeLog;
import com.limelight.nvstream.http.ComputerDetails;

/**
 * A PC has an address on its home network and one on Tailscale, which works from anywhere. Home is quicker,
 * so it is used whenever this phone is on that network.
 */
public final class HomeOrAway {
    private HomeOrAway() {}

    /** Notes both addresses of the PC in what opens its stream. */
    public static void note(Intent stream, ComputerDetails pc) {
        if (pc.localAddress != null && !isTailscale(pc.localAddress.address)) {
            stream.putExtra(Game.EXTRA_HOST_HOME, pc.localAddress.address);
        }
        if (pc.remoteAddress != null && isTailscale(pc.remoteAddress.address)) {
            stream.putExtra(Game.EXTRA_HOST_AWAY, pc.remoteAddress.address);
        }
    }

    /** Points a remembered stream at the address that fits where the phone is now. */
    public static void choose(Context context, Intent stream) {
        String home = stream.getStringExtra(Game.EXTRA_HOST_HOME);
        String away = stream.getStringExtra(Game.EXTRA_HOST_AWAY);
        if (home == null || away == null) {
            return;
        }
        boolean atHome = isOnThisNetwork(context, home);
        LimeLog.info(atHome ? "On the PC's home network" : "Away from the PC's home network");
        stream.putExtra(Game.EXTRA_HOST, atHome ? home : away);
    }

    /**
     * Whether the address is on the Wi-Fi or cable network this phone is connected to. Another network can use the
     * same numbers, so the caller still has to cope with nobody, or somebody else, answering there.
     */
    public static boolean isOnThisNetwork(Context context, String address) {
        if (Log.isLoggable("LSAWAY", Log.DEBUG)) {
            return false; // for tests: adb shell setprop log.tag.LSAWAY DEBUG
        }
        int wanted = parse(address);
        if (wanted == 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            return false;
        }
        ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        for (Network network : manager.getAllNetworks()) {
            NetworkCapabilities kind = manager.getNetworkCapabilities(network);
            LinkProperties link = manager.getLinkProperties(network);
            if (kind == null || link == null || kind.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                    !kind.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !kind.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                continue;
            }
            for (LinkAddress own : link.getLinkAddresses()) {
                if (sameNetwork(parse(own.getAddress().getHostAddress()), wanted, own.getPrefixLength())) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean sameNetwork(int a, int b, int prefixLength) {
        return a != 0 && b != 0 && prefixLength > 0 && prefixLength <= 32 && (a ^ b) >>> (32 - prefixLength) == 0;
    }

    /** Tailscale hands out 100.64.0.0 to 100.127.255.255. */
    public static boolean isTailscale(String address) {
        return sameNetwork(parse(address), parse("100.64.0.0"), 10);
    }

    /** @return the IPv4 address as a number, or 0 if it isn't one */
    static int parse(String address) {
        String[] parts = address == null ? new String[0] : address.split("\\.", -1);
        if (parts.length != 4) {
            return 0;
        }
        int number = 0;
        for (String part : parts) {
            if (!part.matches("\\d{1,3}") || Integer.parseInt(part) > 255) {
                return 0;
            }
            number = number << 8 | Integer.parseInt(part);
        }
        return number;
    }
}
