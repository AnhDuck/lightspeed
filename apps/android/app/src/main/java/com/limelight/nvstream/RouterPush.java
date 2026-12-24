package com.limelight.nvstream;

import android.content.Context;
import android.os.SystemClock;

import com.limelight.LimeLog;
import com.limelight.utils.HomeOrAway;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;

/**
 * Keeps a home router from holding up what the phone and the PC say to each other while they connect.
 *
 * A Wi-Fi router may pass packets on in groups: every 10 ms, or as soon as it has 32. So waves of 32 tiny ones go to the PC
 * until the first picture is there, and the PC answers each with a wave of its own (router_push.cpp), which does the same
 * for the way back. Only on the network the phone is on, and only to PCs that run LightSpeed: no other has a head start.
 */
public final class RouterPush extends Thread {
    private static final int GROUP = 32;
    private static final int EVERY_MS = 5; // more would keep a slow Wi-Fi busy with nothing else
    private static final int LONGEST_MS = 400;
    private static final byte[] ASK = "LSPUSH".getBytes(StandardCharsets.US_ASCII);

    private static volatile RouterPush current;

    private final Context app;
    private final String host;
    private final int port;

    private RouterPush(Context app, String host, int port) {
        super("Router push");
        this.app = app;
        this.host = host;
        this.port = port;
    }

    /** @param port where the PC takes requests; it listens for the waves on the UDP port of the same number */
    static void begin(Context app, String host, int port) {
        if (port != 0) {
            RouterPush it = new RouterPush(app, host, port);
            current = it; // the one before it stops
            it.start();
        }
    }

    /** The first picture is there, or nobody waits for it any more. */
    public static void end() {
        current = null;
    }

    @Override
    public void run() {
        long until = SystemClock.uptimeMillis() + LONGEST_MS;
        if (!HomeOrAway.isOnThisNetwork(app, host)) {
            return;
        }
        try (DatagramSocket socket = new DatagramSocket()) {
            DatagramPacket packet = new DatagramPacket(ASK, ASK.length, InetAddress.getByName(host), port);
            while (current == this && SystemClock.uptimeMillis() < until) {
                for (int i = 0; i < GROUP; i++) {
                    socket.send(packet);
                }
                Thread.sleep(EVERY_MS);
            }
        } catch (IOException | InterruptedException e) {
            LimeLog.info("Router push stopped: " + e); // connecting goes on without it
        }
    }
}
