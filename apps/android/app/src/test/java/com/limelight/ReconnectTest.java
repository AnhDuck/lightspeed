package com.limelight;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ReconnectTest {
    private static final int LOST = -1;

    @Test
    public void onlyShortConnectionsLostInARowAreCounted() {
        assertEquals(5, Game.lostInARow(5, LOST, 5_000));
        assertEquals("a connection that held", 0, Game.lostInARow(5, LOST, 31_000));
        assertEquals("Wi-Fi that came back", 0, Game.lostInARow(5, Game.ERROR_WIFI_WAS_LOST, 5_000));
    }
}
